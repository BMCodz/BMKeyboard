/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.bmcodz.keyboard.i18n.tr

/**
 * The resize grabber at the top edge of the keyboard (Tools panel › Resize Keyboard): the same
 * small pill the floating keyboard uses, so nothing new appears on the keyboard itself.
 * Dragging it up or down reports the movement in pixels; the service turns that into the
 * height factor the Settings slider already uses.
 */
class ResizeHandleView(context: Context) : View(context) {
    /** Movement since the last event, in pixels (up is negative). */
    var onResize: ((dy: Float) -> Unit)? = null
    var onFinished: (() -> Unit)? = null
    var dark = false
        set(v) { field = v; invalidate() }

    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pill = RectF()
    private var lastY = 0f

    init { contentDescription = tr("Resize keyboard") }

    override fun onDraw(canvas: Canvas) {
        paint.color = if (dark) 0x99FFFFFF.toInt() else 0x59000000
        val w = 38f * d; val h = 5f * d
        pill.set(width / 2f - w / 2f, height / 2f - h / 2f, width / 2f + w / 2f, height / 2f + h / 2f)
        canvas.drawRoundRect(pill, h / 2f, h / 2f, paint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { lastY = e.rawY; parent?.requestDisallowInterceptTouchEvent(true) }
            MotionEvent.ACTION_MOVE -> {
                onResize?.invoke(e.rawY - lastY)
                lastY = e.rawY
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> onFinished?.invoke()
        }
        return true
    }
}
