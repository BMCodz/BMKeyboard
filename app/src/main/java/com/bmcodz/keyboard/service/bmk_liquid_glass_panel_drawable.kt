/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.service

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable

/**
 * Background of the whole keyboard: the iOS 26 Liquid Glass panel. A frosted fill
 * with large rounded top corners, a soft light sheen at the top and a thin
 * specular rim along the top edge. Cheap to draw (one path, two shaders built on
 * size change only).
 */
class LiquidGlassPanelDrawable(private val density: Float) : Drawable() {
    var fillColor: Int = 0xEDE3E5EA.toInt()
        set(v) { field = v; invalidateSelf() }
    var highlightColor: Int = 0xB3FFFFFF.toInt()
        set(v) { field = v; rebuild(bounds); invalidateSelf() }
    var cornerRadius: Float = 26f * density
    /** Floating keyboard: round the bottom corners too (docked, the bottom sits on the screen edge). */
    var roundAllCorners: Boolean = false
        set(v) { if (field != v) { field = v; rebuild(bounds); invalidateSelf() } }

    /** Your background picture (Settings › Background Image), drawn under a dimming layer. */
    var image: android.graphics.Bitmap? = null
        set(v) { if (field !== v) { field = v; imageShader = null; invalidateSelf() } }
    /** When true, the image is centred and fitted inside the panel instead of centre-cropped. */
    var imageFitCenter: Boolean = false
        set(v) { if (field != v) { field = v; imageShader = null; invalidateSelf() } }
    /** Your picture's framing: 1 = the normal crop, up to 4 = zoomed in (never below 1). */
    var imageZoom: Float = 1f
        set(v) { val c = v.coerceIn(1f, 4f); if (field != c) { field = c; imageShader = null; invalidateSelf() } }
    /** Which part of the zoomed picture shows: -1 = its right/bottom edge, +1 = its left/top edge. */
    var imageOffsetX: Float = 0f
        set(v) { val c = v.coerceIn(-1f, 1f); if (field != c) { field = c; imageShader = null; invalidateSelf() } }
    var imageOffsetY: Float = 0f
        set(v) { val c = v.coerceIn(-1f, 1f); if (field != c) { field = c; imageShader = null; invalidateSelf() } }
    /** How dark (dark theme) or light the layer over the picture is, 0..255. */
    var imageScrim: Int = 0x40000000
        set(v) { field = v; invalidateSelf() }
    private var imageShader: android.graphics.BitmapShader? = null
    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val path = Path()
    private val rimPath = Path()

    override fun onBoundsChange(b: Rect) {
        super.onBoundsChange(b)
        imageShader = null
        rebuild(b)
    }

    /** Centre-crops [image] into the panel. */
    private fun shaderFor(bmp: android.graphics.Bitmap): android.graphics.BitmapShader? {
        val b = bounds
        if (b.isEmpty || bmp.width <= 0 || bmp.height <= 0) return null
        return imageShader ?: android.graphics.BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { sh ->
            val scale = maxOf(b.width().toFloat() / bmp.width, b.height().toFloat() / bmp.height) * imageZoom
            // The slack on each side is how far the picture can slide before a gap would show.
            val slackX = ((bmp.width * scale - b.width()) / 2f).coerceAtLeast(0f)
            val slackY = ((bmp.height * scale - b.height()) / 2f).coerceAtLeast(0f)
            val m = android.graphics.Matrix()
            m.setScale(scale, scale)
            m.postTranslate(
                b.left + (b.width() - bmp.width * scale) / 2f + imageOffsetX * slackX,
                b.top + (b.height() - bmp.height * scale) / 2f + imageOffsetY * slackY
            )
            sh.setLocalMatrix(m)
            imageShader = sh
        }
    }

    private fun rebuild(b: Rect) {
        if (b.isEmpty) return
        val r = cornerRadius
        val bottom = if (roundAllCorners) r else 0f
        val radii = floatArrayOf(r, r, r, r, bottom, bottom, bottom, bottom)
        path.reset()
        path.addRoundRect(RectF(b), radii, Path.Direction.CW)
        rimPath.reset()
        val inset = 0.5f * density
        rimPath.addRoundRect(RectF(b.left + inset, b.top + inset, b.right - inset, if (roundAllCorners) b.bottom - inset else b.bottom + r), radii, Path.Direction.CW)
        sheen.shader = LinearGradient(0f, b.top.toFloat(), 0f, b.top + 56f * density,
            intArrayOf(highlightColor and 0x40FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP)
        rim.shader = LinearGradient(0f, b.top.toFloat(), 0f, b.top + 40f * density,
            intArrayOf(highlightColor, highlightColor and 0x00FFFFFF), null, Shader.TileMode.CLAMP)
    }

    override fun draw(canvas: Canvas) {
        val bmp = image
        val b = bounds
        if (bmp != null && imageFitCenter && !b.isEmpty && bmp.width > 0 && bmp.height > 0) {
            // Fit mode: fill colour around, whole picture centred inside, scrim over the picture only.
            fill.color = fillColor
            canvas.drawPath(path, fill)
            // Fit shows the whole picture; zooming grows it from the middle, and it only slides
            // once it is bigger than the panel.
            val scale = minOf(b.width().toFloat() / bmp.width, b.height().toFloat() / bmp.height) * imageZoom
            val dw = bmp.width * scale
            val dh = bmp.height * scale
            val slackX = ((dw - b.width()) / 2f).coerceAtLeast(0f)
            val slackY = ((dh - b.height()) / 2f).coerceAtLeast(0f)
            val dx = imageOffsetX * slackX
            val dy = imageOffsetY * slackY
            val dst = RectF(
                b.left + (b.width() - dw) / 2f + dx,
                b.top + (b.height() - dh) / 2f + dy,
                b.left + (b.width() + dw) / 2f + dx,
                b.top + (b.height() + dh) / 2f + dy
            )
            imagePaint.shader = null
            canvas.save()
            canvas.clipPath(path)
            canvas.drawBitmap(bmp, null, dst, imagePaint)
            fill.color = imageScrim
            canvas.drawRect(dst, fill)
            canvas.restore()
        } else {
            val sh = bmp?.let { shaderFor(it) }
            if (sh != null) {
                imagePaint.shader = sh
                canvas.drawPath(path, imagePaint)
                fill.color = imageScrim
            } else fill.color = fillColor
            canvas.drawPath(path, fill)
        }
        canvas.drawPath(path, sheen)
        rim.strokeWidth = 1f * density
        canvas.save()
        canvas.clipPath(path)
        canvas.drawPath(rimPath, rim)
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) { fill.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { fill.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun getOutline(outline: android.graphics.Outline) {
        val b = bounds
        outline.setRoundRect(b.left, b.top, b.right, if (roundAllCorners) b.bottom else b.bottom + cornerRadius.toInt(), cornerRadius)
    }
}
