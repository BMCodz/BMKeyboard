/*
 * BMKeyboard - sticker sending
 * Copyright (c) 2026 BMCodz
 * All rights reserved.
 *
 * This file is part of the BMKeyboard project by BMCodz.
 * Unauthorized copying, modification, or distribution is prohibited.
 */
package org.iosclone.keyboard.stickers.send

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import org.iosclone.keyboard.stickers.StickerFormatDetector
import org.iosclone.keyboard.stickers.StickerLimits
import java.io.ByteArrayOutputStream

/**
 * WhatsApp's 512×512 sticker canvas.
 *
 * A sticker sent under `image/webp.wasticker` is only a sticker if it is that
 * square. This makes the derivative copy — letterboxed on a transparent
 * canvas — and never touches the stored original, which stays authoritative
 * and is what every other app receives.
 *
 * Animations are not re-encoded here: an imported WhatsApp animation is
 * already 512×512, and flattening it to one frame would be worse than sending
 * it as it is.
 */
object StickerSquareCopy {

    /** WhatsApp's sticker canvas. */
    const val SIDE = StickerLimits.TARGET_SIZE

    /** WhatsApp's static sticker budget. */
    private const val BUDGET = StickerLimits.TARGET_BYTES

    private val QUALITY_LADDER = intArrayOf(90, 80, 70, 60, 50, 40)

    /**
     * [bytes] as a 512×512 still WebP. Null when they are already that square
     * (nothing to make), animated (never flattened here), or unreadable.
     */
    fun make(bytes: ByteArray): ByteArray? {
        if (bytes.isEmpty() || bytes.size > StickerLimits.MAX_SOURCE_BYTES) return null
        if (StickerFormatDetector.isAnimatedWebp(bytes)) return null
        val bounds = boundsOf(bytes) ?: return null
        val already = bounds.first == SIDE && bounds.second == SIDE &&
            bytes.size <= BUDGET && StickerFormatDetector.isWebp(bytes)
        if (already) return null
        val source = decode(bytes) ?: return null
        val canvas = square(source)
        if (canvas !== source) source.recycle()
        val encoded = encode(canvas)
        canvas.recycle()
        return encoded
    }

    /** Fits [source] inside transparent [SIDE]×[SIDE], preserving its shape. */
    private fun square(source: Bitmap): Bitmap {
        if (source.width == SIDE && source.height == SIDE) return source
        val scale = SIDE.toFloat() / maxOf(source.width, source.height)
        val width = (source.width * scale).toInt().coerceIn(1, SIDE)
        val height = (source.height * scale).toInt().coerceIn(1, SIDE)
        val out = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        val left = (SIDE - width) / 2
        val top = (SIDE - height) / 2
        Canvas(out).drawBitmap(
            source,
            Rect(0, 0, source.width, source.height),
            Rect(left, top, left + width, top + height),
            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG),
        )
        return out
    }

    private fun boundsOf(bytes: ByteArray): Pair<Int, Int>? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        return options.outWidth to options.outHeight
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = boundsOf(bytes) ?: return null
        var sample = 1
        while (maxOf(bounds.first, bounds.second) / sample > SIDE * 2) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private fun encode(bitmap: Bitmap): ByteArray? {
        var best: ByteArray? = null
        for (quality in QUALITY_LADDER) {
            best = encodeAt(bitmap, quality) ?: return best
            if (best.size <= BUDGET) return best
        }
        return best
    }

    private fun encodeAt(bitmap: Bitmap, quality: Int): ByteArray? {
        @Suppress("DEPRECATION")
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }
        val out = ByteArrayOutputStream()
        if (!bitmap.compress(format, quality, out)) return null
        return out.toByteArray()
    }
}
