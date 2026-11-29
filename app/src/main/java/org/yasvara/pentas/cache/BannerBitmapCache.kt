/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.pentas.cache

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.collection.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Byte-budgeted (24 MB) banner cache; decodes downsampled to RGB_565 off the main thread.
 * Width requests are bucketed into 3 tiers (480 / 720 / 1200) to prevent decoding the same
 * artwork repeatedly across portrait cards, landscape docks, and backdrops.
 */
@Singleton
class BannerBitmapCache @Inject constructor() {

    private data class CachedBanner(
        val path: String,
        val bitmap: Bitmap,
        val imageBitmap: ImageBitmap,
    )

    private val lock = Any()
    private val keysByPath = HashMap<String, MutableSet<String>>()
    private val latestKeyByPath = HashMap<String, String>()

    private val cache = object : LruCache<String, CachedBanner>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: CachedBanner): Int = value.bitmap.allocationByteCount

        override fun entryRemoved(
            evicted: Boolean,
            key: String,
            oldValue: CachedBanner,
            newValue: CachedBanner?,
        ) {
            if (newValue == null) {
                synchronized(lock) {
                    keysByPath[oldValue.path]?.let { set ->
                        set.remove(key)
                        if (set.isEmpty()) keysByPath.remove(oldValue.path)
                    }
                    if (latestKeyByPath[oldValue.path] == key) {
                        latestKeyByPath.remove(oldValue.path)
                    }
                }
            }
        }
    }

    /** Sampled fetch. [reqW] is the max width needed on screen (px). */
    fun get(path: String, reqW: Int = 600): Bitmap? = getEntry(path, reqW)?.bitmap

    /** Sampled fetch returning a cached Compose [ImageBitmap] without reallocating wrappers. */
    fun getImageBitmap(path: String, reqW: Int = 600): ImageBitmap? = getEntry(path, reqW)?.imageBitmap

    /** Non-blocking RAM lookup for zero-flicker initial Compose state. */
    fun peekImageBitmap(path: String, reqW: Int = 600): ImageBitmap? {
        val bucket = bucketWidth(reqW)
        val exactKey = synchronized(lock) {
            keysByPath[path]?.firstOrNull { it.endsWith(":$bucket") }
                ?: latestKeyByPath[path]
        } ?: return null
        return cache.get(exactKey)?.imageBitmap
    }

    private fun getEntry(path: String, reqW: Int): CachedBanner? {
        val f = File(path)
        if (!f.exists()) return null
        val abs = f.absolutePath
        val bucket = bucketWidth(reqW)
        val key = "$abs:${f.lastModified()}:$bucket"
        cache.get(key)?.let { return it }
        val bmp = decodeSampled(abs, bucket) ?: return null
        val entry = CachedBanner(abs, bmp, bmp.asImageBitmap())
        synchronized(lock) {
            keysByPath.getOrPut(abs) { HashSet() }.add(key)
            latestKeyByPath[abs] = key
            if (path != abs) latestKeyByPath[path] = key
        }
        cache.put(key, entry)
        return entry
    }

    fun invalidate(path: String) {
        val abs = File(path).absolutePath
        val keys = synchronized(lock) {
            latestKeyByPath.remove(path)
            latestKeyByPath.remove(abs)
            (keysByPath.remove(path).orEmpty() + keysByPath.remove(abs).orEmpty()).toList()
        }
        keys.forEach { cache.remove(it) }
    }

    fun evictAll() {
        synchronized(lock) {
            keysByPath.clear()
            latestKeyByPath.clear()
        }
        cache.evictAll()
    }

    fun trimToSize(maxBytes: Int) = cache.trimToSize(maxBytes)

    private fun bucketWidth(reqW: Int): Int = when {
        reqW <= 480 -> 480
        reqW <= 720 -> 720
        else -> 1200
    }

    private fun decodeSampled(absPath: String, reqW: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(absPath, bounds)
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) {
                return runCatching { BitmapFactory.decodeFile(absPath) }.getOrNull()
            }
            var sample = 1
            while (w / (sample * 2) >= reqW && h / (sample * 2) >= reqW / 2) sample *= 2
            val exactSample = maxOf(1, minOf(w / reqW.coerceAtLeast(1), h / (reqW / 2).coerceAtLeast(1)))
            if (exactSample > sample) sample = exactSample
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample.coerceAtLeast(1)
                inPreferredConfig = Bitmap.Config.RGB_565
                inJustDecodeBounds = false
            }
            runCatching { BitmapFactory.decodeFile(absPath, opts) }.getOrNull()
                ?: runCatching { BitmapFactory.decodeFile(absPath) }.getOrNull()
        } catch (_: OutOfMemoryError) {
            try { cache.trimToSize(cache.maxSize() / 2) } catch (_: Exception) {}
            null
        } catch (_: Exception) { null }
    }
}
