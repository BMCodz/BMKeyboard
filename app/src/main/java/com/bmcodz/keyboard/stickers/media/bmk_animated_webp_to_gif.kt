/*
 * BM Keyboard - animated WebP to animated GIF
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */
package com.bmcodz.keyboard.stickers.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import java.io.File

/**
 * Turns an animated WebP into an animated GIF, for the apps that do not accept WhatsApp's sticker
 * type.
 *
 * Accepting `image/webp` and playing an animated one are not the same thing, and most chat apps do
 * only the first. There is no way to ask an input field which it does, but a GIF moves everywhere.
 * The picture is worse (see [KotlinGifEncoder]), and it is still the better answer: a sticker
 * chosen for its animation and delivered as a still is the wrong sticker.
 *
 * The frames arrive as stills from [AnimatedWebpReader] and are drawn the way a player would: each
 * onto the canvas at its own offset, blended or not, after clearing the previous frame's rectangle
 * when that frame asked for it. The finished canvas goes to the encoder, scaled down only when it
 * is larger than [MAX_SIDE].
 */
object AnimatedWebpToGif {

    /** Long edge of the GIF: the sticker canvas size, so a sticker leaves at the size it arrived. */
    const val MAX_SIDE = 512

    /** Past this many frames, or this large a canvas, it is not a sticker and is left alone. */
    private const val FRAME_LIMIT = 200
    private const val CANVAS_LIMIT = 2048

    /**
     * Writes [webp] to [target] as a GIF. False, leaving nothing behind, when the file is not an
     * animated WebP or a frame of it will not decode. Blocking, and slow enough (a palette and a
     * compression pass per frame) that it belongs off the main thread.
     */
    fun transcode(webp: File, target: File): Boolean {
        val animation = try {
            AnimatedWebpReader.read(webp.readBytes())
        } catch (_: Exception) {
            null
        } ?: return false
        if (animation.frames.size > FRAME_LIMIT) return false
        if (maxOf(animation.width, animation.height) > CANVAS_LIMIT) return false

        val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(animation.width, animation.height))
        val outWidth = (animation.width * scale).toInt().coerceAtLeast(1)
        val outHeight = (animation.height * scale).toInt().coerceAtLeast(1)

        val canvasBitmap = Bitmap.createBitmap(animation.width, animation.height, Bitmap.Config.ARGB_8888)
        val scaledBitmap = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val part = File(target.parentFile, "${target.name}.part")
        var done = false
        try {
            target.parentFile?.mkdirs()
            val framesWritten = part.outputStream().buffered().use { stream ->
                val encoder = KotlinGifEncoder(stream, outWidth, outHeight)
                val ok = compose(animation, canvasBitmap, scaledBitmap) { pixels, delay ->
                    encoder.addFrame(pixels, delay)
                }
                encoder.finish()
                ok
            }
            done = framesWritten && part.renameTo(target) && target.length() > 0
        } catch (_: Exception) {
            // Silence is right here: the caller falls back to a still, and the half-written file is
            // removed by the finally block below.
        } finally {
            canvasBitmap.recycle()
            scaledBitmap.recycle()
            part.delete()
        }
        return done
    }

    private fun compose(
        animation: AnimatedWebpReader.Animation,
        canvasBitmap: Bitmap,
        scaledBitmap: Bitmap,
        onFrame: (IntArray, Int) -> Unit,
    ): Boolean {
        val canvas = Canvas(canvasBitmap)
        val scaled = Canvas(scaledBitmap)
        val wipe = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        val overwrite = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }
        val shrink = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC)
        }
        val whole = Rect(0, 0, canvasBitmap.width, canvasBitmap.height)
        val frameRect = Rect(0, 0, scaledBitmap.width, scaledBitmap.height)
        val pixels = IntArray(scaledBitmap.width * scaledBitmap.height)

        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        var clearNext: Rect? = null
        for (frame in animation.frames) {
            clearNext?.let { canvas.drawRect(it, wipe) }

            val still = BitmapFactory.decodeByteArray(frame.still, 0, frame.still.size) ?: return false
            val at = Rect(frame.x, frame.y, frame.x + frame.width, frame.y + frame.height)
            canvas.drawBitmap(still, null, at, if (frame.blend) null else overwrite)
            still.recycle()
            clearNext = if (frame.disposeToBackground) at else null

            scaled.drawBitmap(canvasBitmap, whole, frameRect, shrink)
            scaledBitmap.getPixels(
                pixels, 0, scaledBitmap.width,
                0, 0, scaledBitmap.width, scaledBitmap.height
            )
            onFrame(pixels, frame.durationMs)
        }
        return true
    }
}
