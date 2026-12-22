/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.stickers

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import java.io.ByteArrayOutputStream

/**
 * Turns picked or imported bytes into storable sticker bytes.
 *
 * Still images become WebP in their own shape, scaled down to
 * [StickerLimits.MAX_STILL_SIDE] on the long edge and never up.
 *
 * GIF and animated WebP are stored byte for byte: re-encoding one would cost a
 * generation of quality for nothing.
 *
 * APNG, Telegram `.tgs` and Telegram `.webm` are also stored byte for byte,
 * even when this device has no decoder for them. They are animations with
 * their own container and their own playback path; flattening them here would
 * discard exactly what the user imported. Their format is recorded in the
 * manifest so a later phase can convert or draw them without guessing.
 *
 * A file whose format nothing recognises is [Result.NotAnImage] — the only
 * case where an import is refused for being unrenderable, and even then the
 * caller still has the original file it can report.
 */
object StickerMediaProcessor {

    private val QUALITY_LADDER = intArrayOf(90, 80, 70, 60, 50)

    sealed interface Result {
        data class Ok(val sticker: ProcessedSticker) : Result

        /** Source over [StickerLimits.MAX_SOURCE_BYTES]. */
        data object TooLarge : Result

        /** Not an image, or an image nothing on this device can decode. */
        data object NotAnImage : Result
    }

    fun process(bytes: ByteArray, format: StickerFormat = StickerFormatDetector.detect(bytes)): Result {
        if (bytes.size > StickerLimits.MAX_SOURCE_BYTES) return Result.TooLarge
        if (bytes.isEmpty()) return Result.NotAnImage

        return when (format) {
            StickerFormat.PNG, StickerFormat.JPEG -> {
                val source = decodeStill(bytes, StickerLimits.MAX_STILL_SIDE) ?: return Result.NotAnImage
                val sticker = still(source, format = StickerFormat.WEBP)
                source.recycle()
                if (sticker == null) Result.NotAnImage else Result.Ok(sticker)
            }

            StickerFormat.WEBP -> {
                conforming(bytes)?.let { return Result.Ok(it) }
                val source = decodeStill(bytes, StickerLimits.MAX_STILL_SIDE) ?: return Result.NotAnImage
                val sticker = still(source, format = StickerFormat.WEBP)
                source.recycle()
                if (sticker == null) Result.NotAnImage else Result.Ok(sticker)
            }

            StickerFormat.GIF,
            StickerFormat.ANIMATED_WEBP,
            StickerFormat.APNG,
            StickerFormat.TGS,
            StickerFormat.WEBM,
            -> {
                if (bytes.size > StickerLimits.MAX_SOURCE_BYTES) return Result.TooLarge
                val ratio = when (format) {
                    StickerFormat.TGS, StickerFormat.WEBM -> 1f
                    else -> boundsOf(bytes)?.let { it.first.toFloat() / it.second } ?: 1f
                }
                Result.Ok(
                    ProcessedSticker(
                        bytes = bytes,
                        mime = format.mime,
                        format = format,
                        animated = true,
                        aspectRatio = ratio,
                        flattened = false,
                    )
                )
            }

            StickerFormat.UNKNOWN -> Result.NotAnImage
        }
    }

    /** Encodes an edited bitmap as sticker bytes, in whatever shape it has. */
    fun encodeStill(bitmap: Bitmap): ProcessedSticker? = still(bitmap, format = StickerFormat.WEBP)

    /**
     * Decodes a still for the editor, at up to [maxSide] on its long edge.
     */
    fun decodeForEditing(bytes: ByteArray, maxSide: Int = StickerLimits.MAX_STILL_SIDE): Bitmap? =
        decodeStill(bytes, maxSide)

    /**
     * [bytes] as a sticker if they can be kept as they are — a still WebP no
     * bigger than [StickerLimits.MAX_STILL_SIDE] inside
     * [StickerLimits.STILL_BUDGET_BYTES] — or null when they need re-encoding.
     */
    private fun conforming(bytes: ByteArray): ProcessedSticker? {
        if (bytes.size > StickerLimits.STILL_BUDGET_BYTES) return null
        if (!StickerFormatDetector.isWebp(bytes) || StickerFormatDetector.isAnimatedWebp(bytes)) return null
        val (width, height) = boundsOf(bytes) ?: return null
        if (maxOf(width, height) > StickerLimits.MAX_STILL_SIDE) return null
        return ProcessedSticker(
            bytes = bytes,
            mime = StickerFormat.WEBP.mime,
            format = StickerFormat.WEBP,
            animated = false,
            aspectRatio = width.toFloat() / height,
        )
    }

    /** [source] as a still sticker in its own shape; [source] stays the caller's. */
    private fun still(source: Bitmap, format: StickerFormat): ProcessedSticker? {
        val canvas = fitted(source)
        val encoded = encodeWebp(canvas, StickerLimits.STILL_BUDGET_BYTES)
        val ratio = canvas.width.toFloat() / canvas.height
        if (canvas !== source) canvas.recycle()
        return encoded?.let {
            ProcessedSticker(
                bytes = it,
                mime = format.mime,
                format = format,
                animated = false,
                aspectRatio = ratio,
            )
        }
    }

    private fun boundsOf(bytes: ByteArray): Pair<Int, Int>? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        return options.outWidth to options.outHeight
    }

    /**
     * Decodes a still, downsampling huge sources so a 50-megapixel photo can't
     * blow the heap. [ImageDecoder] is preferred on API 28+ because it applies
     * EXIF rotation; [BitmapFactory] below it does not.
     */
    private fun decodeStill(bytes: ByteArray, maxSide: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val source = ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))
                return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                    val longest = maxOf(info.size.width, info.size.height)
                    if (longest > maxSide) {
                        val scale = maxSide.toFloat() / longest
                        decoder.setTargetSize(
                            (info.size.width * scale).toInt().coerceAtLeast(1),
                            (info.size.height * scale).toInt().coerceAtLeast(1),
                        )
                    }
                }
            }
        }
        val bounds = boundsOf(bytes) ?: return null
        var sample = 1
        while (maxOf(bounds.first, bounds.second) / sample > maxSide * 2) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    /**
     * [source] scaled down to [StickerLimits.MAX_STILL_SIDE] on its long edge,
     * or [source] itself when it already fits. Never scaled up.
     */
    private fun fitted(source: Bitmap): Bitmap {
        val longest = maxOf(source.width, source.height)
        if (longest <= StickerLimits.MAX_STILL_SIDE) return source
        val scale = StickerLimits.MAX_STILL_SIDE.toFloat() / longest
        return Bitmap.createScaledBitmap(
            source,
            (source.width * scale).toInt().coerceAtLeast(1),
            (source.height * scale).toInt().coerceAtLeast(1),
            true,
        )
    }

    private fun encodeWebp(bitmap: Bitmap, budget: Int): ByteArray? {
        var last: ByteArray? = null
        for (quality in QUALITY_LADDER) {
            last = encodeWebpAt(bitmap, quality) ?: return last
            if (last.size <= budget) return last
        }
        return last
    }

    private fun encodeWebpAt(bitmap: Bitmap, quality: Int): ByteArray? {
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
