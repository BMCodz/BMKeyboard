/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.store

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The store's pictures, decoded once, at the size they are drawn (v7.15).
 *
 * Before this, every card fetched its own preview and decoded it at full size: a 1200×1200 PNG
 * became a 5.7 MB bitmap to fill a 90 dp thumbnail, nothing was kept between scrolls, and coming
 * back up the list downloaded and decoded the same files again. That is what made the Store feel
 * heavy on a phone.
 *
 * Now: one memory cache keyed by picture and size, a bounded download through the store's own
 * guard (so the origin check and the byte cap still apply), and a sampled decode on the IO
 * dispatcher - the long edge is at most twice the size asked for, never the original. Nothing
 * here touches the main thread.
 */
internal object BMKStoreImages {

    /** ~12 MB of decoded thumbnails: a screenful of cards and the sheet above it. */
    private const val CACHE_BYTES = 12 * 1024 * 1024

    private val cache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private fun key(url: String, maxPx: Int) = url + "@" + maxPx

    /** What is already decoded for this picture and size, or null. Cheap: no IO, no decode. */
    fun cached(url: String?, maxPx: Int): Bitmap? {
        if (url.isNullOrBlank()) return null
        return cache.get(key(url, maxPx))
    }

    /**
     * The picture at most [maxPx] on its long edge, from the cache when it is there. Null means
     * "no picture" - never an exception, and never a block on the calling thread.
     */
    suspend fun load(url: String, maxPx: Int): Bitmap? {
        cached(url, maxPx)?.let { return it }
        return withContext(Dispatchers.IO) {
            cache.get(key(url, maxPx)) ?: runCatching {
                val body = BMKStoreHttp.bytes(url, BMKStoreGuard.MAX_PREVIEW_BYTES)
                decode(body, maxPx)?.also { cache.put(key(url, maxPx), it) }
            }.getOrNull()
        }
    }

    /** A picture already on the phone (an installed theme's background), downsampled the same way. */
    fun decodeFile(path: String, maxPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        val target = maxPx.coerceAtLeast(1)
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= target) sample *= 2
        return runCatching {
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull()
    }

    /** Downsampled decode of bytes already in memory, for pictures that arrive inside an archive. */
    fun decodeBytes(body: ByteArray, maxPx: Int): Bitmap? = decode(body, maxPx)

    /** Downsampled decode: the smallest power-of-two sample that still covers [maxPx]. */
    private fun decode(body: ByteArray, maxPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(body, 0, body.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        val target = maxPx.coerceAtLeast(1)
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= target) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(body, 0, body.size, options)
    }

    fun clear() = cache.evictAll()
}
