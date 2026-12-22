/*
 * BMKeyboard - sticker browser
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */
package com.bmcodz.keyboard.view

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

    /**
     * An animated sticker, drawn as it was made (v7.83).
     *
     * The bitmap path below keeps the first frame and nothing else, so a pack of animated WebP
     * stickers looked like a pack of stills. From Android 9 ImageDecoder returns the whole
     * animation as an AnimatedImageDrawable; it is started on the main thread, because that is
     * where it has to run, and looped forever. Below Android 9, or for anything that does not
     * decode as an animation, this falls back to the still frame.
     */
    fun loadAnimated(file: File, maxPx: Int, onReady: (android.graphics.drawable.Drawable?) -> Unit) {
        if (android.os.Build.VERSION.SDK_INT < 28) {
            // Below Android 9 there is no AnimatedImageDrawable, so the still frame is wrapped in
            // a drawable to keep one callback type for both paths.
            load(file, maxPx) { bitmap ->
                onReady(bitmap?.let { android.graphics.drawable.BitmapDrawable(null, it) })
            }
            return
        }
        executor.execute {
            val drawable = runCatching {
                val source = android.graphics.ImageDecoder.createSource(file)
                android.graphics.ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
                    val w = info.size.width
                    val h = info.size.height
                    if (w > 0 && h > 0) {
                        val scale = maxPx.toFloat() / maxOf(w, h).toFloat()
                        if (scale < 1f) {
                            decoder.setTargetSize(
                                (w * scale).toInt().coerceAtLeast(1),
                                (h * scale).toInt().coerceAtLeast(1)
                            )
                        }
                    }
                }
            }.getOrNull()
            main.post {
                (drawable as? android.graphics.drawable.AnimatedImageDrawable)?.let {
                    it.repeatCount = android.graphics.drawable.AnimatedImageDrawable.REPEAT_INFINITE
                    it.start()
                }
                onReady(drawable)
            }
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
