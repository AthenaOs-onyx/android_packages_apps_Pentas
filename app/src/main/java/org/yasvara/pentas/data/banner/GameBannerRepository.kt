/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.pentas.data.banner

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Game banners: images in `files/banners/<pkg>.<ext>`, index in the "banner_index" prefs. */
@Singleton
class GameBannerRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playStoreProvider: PlayStoreBannerProvider,
) {
    private val gson = Gson()
    private val memCache = ConcurrentHashMap<String, GameBanner>()
    private val negativeCacheMs = ConcurrentHashMap<String, Long>()
    private val inFlightLocks = ConcurrentHashMap<String, Mutex>()

    /** Provider registry. */
    private val providers: Map<BannerSource, GameBannerProvider> = mapOf(
        BannerSource.PLAY_STORE to playStoreProvider,
    )

    private val storageDir: File by lazy {
        File(context.filesDir, "banners").also { it.mkdirs() }
    }

    private val indexPrefs by lazy {
        context.getSharedPreferences("banner_index", Context.MODE_PRIVATE)
    }

    /** Lock-free RAM lookup of a previously resolved banner path. */
    fun peekCachedPath(packageName: String): String? = memCache[packageName]?.localPath

    /** Retrieve cached banner if available. */
    fun getCached(packageName: String): GameBanner? {
        memCache[packageName]?.let { cached ->
            if (cached.localPath?.let { File(it).exists() } == true) return cached
            memCache.remove(packageName)
        }
        val json = indexPrefs.getString(packageName, null) ?: return null
        val parsed = runCatching {
            gson.fromJson(json, GameBanner::class.java)
        }.getOrNull()?.takeIf { it.localPath?.let { p -> File(p).exists() } == true }
        if (parsed != null) memCache[packageName] = parsed
        return parsed
    }

    /**
     * Fetch or retrieve banner for [packageName] using [source].
     * Deduplicates concurrent requests per package and caches negative lookups
     * so sideloaded/offline games do not fire redundant network requests on scroll.
     */
    suspend fun getOrFetch(
        packageName: String,
        source: BannerSource,
        forceRefresh: Boolean = false,
    ): GameBanner? {
        val now = System.currentTimeMillis()
        val cached = getCached(packageName)
        if (!forceRefresh && cached != null && cached.source == source &&
            now - cached.fetchedAtMs < MAX_AGE_MS
        ) {
            return cached
        }
        if (!forceRefresh) {
            val lastMiss = negativeCacheMs[packageName]
            if (lastMiss != null && now - lastMiss < NEGATIVE_TTL_MS) return cached
        }

        val provider = providers[source] ?: return cached
        val lock = inFlightLocks.computeIfAbsent(packageName) { Mutex() }
        return lock.withLock {
            val rechecked = getCached(packageName)
            val ts = System.currentTimeMillis()
            if (!forceRefresh && rechecked != null && rechecked.source == source &&
                ts - rechecked.fetchedAtMs < MAX_AGE_MS
            ) {
                return@withLock rechecked
            }
            if (!forceRefresh) {
                val lastMiss = negativeCacheMs[packageName]
                if (lastMiss != null && ts - lastMiss < NEGATIVE_TTL_MS) return@withLock rechecked
            }

            withContext(Dispatchers.IO) {
                val url = provider.fetchRemoteUrl(packageName)
                if (url == null) {
                    negativeCacheMs[packageName] = System.currentTimeMillis()
                    return@withContext rechecked
                }
                val ext = if (url.contains(".png")) "png" else "jpg"
                val target = File(storageDir, "$packageName.$ext")

                storageDir.listFiles()
                    ?.filter { it.name.startsWith("$packageName.") && it != target }
                    ?.forEach { it.delete() }

                if (!provider.download(url, target)) {
                    negativeCacheMs[packageName] = System.currentTimeMillis()
                    return@withContext rechecked
                }

                val banner = GameBanner(
                    packageName = packageName,
                    localPath = target.absolutePath,
                    remoteUrl = url,
                    source = source,
                    fetchedAtMs = System.currentTimeMillis(),
                )
                negativeCacheMs.remove(packageName)
                memCache[packageName] = banner
                indexPrefs.edit().putString(packageName, gson.toJson(banner)).apply()
                Log.d(TAG, "Banner cached for $packageName from ${source.key}")
                banner
            }
        }
    }

    /** Remove cached banner for a game. */
    fun invalidate(packageName: String) {
        memCache.remove(packageName)
        negativeCacheMs.remove(packageName)
        storageDir.listFiles()?.filter { it.name.startsWith("$packageName.") }
            ?.forEach { it.delete() }
        indexPrefs.edit().remove(packageName).apply()
    }

    fun invalidateAll() {
        memCache.clear()
        negativeCacheMs.clear()
        storageDir.listFiles()?.forEach { it.delete() }
        indexPrefs.edit().clear().apply()
    }

    fun getStorageUsed(): Long =
        storageDir.listFiles()?.sumOf { it.length() } ?: 0L

    companion object {
        private const val TAG = "GameBannerRepo"
        private const val MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000 // 7 days
        private const val NEGATIVE_TTL_MS = 12L * 60 * 60 * 1000 // 12 hours
    }
}
