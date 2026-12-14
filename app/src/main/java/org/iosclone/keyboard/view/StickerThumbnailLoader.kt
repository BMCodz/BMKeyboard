/*
 * BMKeyboard - sticker browser
 * Copyright (c) 2026 BMCodz
 * All rights reserved.
 *
 * This file is part of the BMKeyboard project by BMCodz.
 * Unauthorized copying, modification, or distribution is prohibited.
 */
package org.iosclone.keyboard.view

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import java.io.File
import java.util.concurrent.Executors

/**
 * Decodes sticker thumbnails off the main thread and caches the small bitmaps.
 *
 * A grid holds only a screenful of cells, but scrolling must not read or decode
 * on the main thread: a 200-sticker pack would drop frames. The original file
 * stays the source of truth; these bitmaps are disposable thumbnails.
 */
object StickerThumbnailLoader {

    private const val CACHE_BYTES = 8 * 1024 * 1024

    private val cache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private val executor = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())

    /**
     * Decodes [file] to at most [maxPx] on its long edge and calls [onReady] on
     * the main thread. A null result means "no picture", never an exception.
     */
    fun load(file: File, maxPx: Int, onReady: (Bitmap?) -> Unit) {
        val key = "${file.path}@${file.lastModified()}@$maxPx"
        cache.get(key)?.let { onReady(it); return }
        executor.execute {
            val bitmap = decode(file, maxPx)
            if (bitmap != null) cache.put(key, bitmap)
            main.post { onReady(bitmap) }
        }
    }

    fun clear() = cache.evictAll()

    private fun decode(file: File, maxPx: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxPx * 2) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeFile(file.path, options)
    }.getOrNull()
}
