/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.pentas.cache

import android.content.Context
import android.content.pm.PackageManager
import androidx.collection.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cuts the per-second icon resolution in ProcessesMonitorWidget and the
 * repeated icon loads in pickers/docks. O(1) after first hit.
 */
@Singleton
class AppIconCache @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private data class Entry(val pkg: String, val label: String, val icon: ImageBitmap?)

    private val lock = Any()
    private val keysByPkg = HashMap<String, MutableSet<String>>()
    private val labelCache = ConcurrentHashMap<String, String>()

    private val cache = object : LruCache<String, Entry>(4 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Entry): Int =
            (value.icon?.let { it.width * it.height * 4 } ?: 0) + 256

        override fun entryRemoved(
            evicted: Boolean,
            key: String,
            oldValue: Entry,
            newValue: Entry?,
        ) {
            if (newValue == null) {
                synchronized(lock) {
                    keysByPkg[oldValue.pkg]?.let { set ->
                        set.remove(key)
                        if (set.isEmpty()) keysByPkg.remove(oldValue.pkg)
                    }
                }
            }
        }
    }
    private val pm: PackageManager get() = context.packageManager

    /** Resolve app label without decoding a bitmap when only text is needed. */
    fun label(packageName: String): String = labelCache.getOrPut(packageName) {
        try {
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        } catch (_: Exception) {
            packageName
        }
    }

    /** Non-blocking RAM lookup for zero-flicker initial Compose state. */
    fun peekIcon(packageName: String, sizePx: Int = 96): ImageBitmap? =
        cache.get("$packageName:$sizePx")?.icon

    fun icon(packageName: String, sizePx: Int = 96): ImageBitmap? = entry(packageName, sizePx).icon

    fun isApp(packageName: String): Boolean {
        return try { pm.getApplicationInfo(packageName, 0); true }
        catch (_: Exception) { false }
    }

    private fun entry(packageName: String, sizePx: Int): Entry {
        val key = "$packageName:$sizePx"
        cache.get(key)?.let { return it }
        val built = try {
            val appInfo = pm.getApplicationInfo(packageName, 0)
            val label = pm.getApplicationLabel(appInfo).toString()
            labelCache[packageName] = label
            val bmp = pm.getApplicationIcon(appInfo).toBitmap(sizePx, sizePx).asImageBitmap()
            Entry(packageName, label, bmp)
        } catch (_: Exception) {
            Entry(packageName, packageName, null)
        }
        synchronized(lock) {
            keysByPkg.getOrPut(packageName) { HashSet() }.add(key)
        }
        cache.put(key, built)
        return built
    }

    fun invalidate(packageName: String) {
        labelCache.remove(packageName)
        val keys = synchronized(lock) { keysByPkg.remove(packageName)?.toList().orEmpty() }
        keys.forEach { cache.remove(it) }
    }

    fun clear() {
        labelCache.clear()
        synchronized(lock) { keysByPkg.clear() }
        cache.evictAll()
    }
}
