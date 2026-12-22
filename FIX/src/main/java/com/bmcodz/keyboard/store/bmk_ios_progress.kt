/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.store

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The iOS activity indicator: twelve bars around a circle, each one a step fainter than the one
 * before it, turning one step at a time. It is what iOS shows while something loads, and it is
 * the look the rest of this app already uses, so the Store stops showing Material's spinner in
 * the middle of an iOS-style page (v7.15).
 *
 * Drawn as twelve short strokes: no images, no allocation per frame, so a busy grid stays light.
 */
@Composable
internal fun BMKIosProgress(
    sizeDp: Dp = 28.dp,
    color: Color = Color(0xFF8E8E93),
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "ios-progress")
    val step by transition.animateFloat(
        initialValue = 0f,
        targetValue = BARS.toFloat(),
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart),
        label = "ios-progress-step",
    )
    val active = step.toInt() % BARS
    Canvas(modifier.size(sizeDp)) {
        val radius = size.minDimension / 2f
        val stroke = radius * 0.18f
        val outer = radius - stroke / 2f
        val inner = outer * 0.42f
        for (i in 0 until BARS) {
            // 0 is the leading bar; the ones behind it fade away.
            val age = ((active - i) + BARS) % BARS
            val alpha = 0.15f + 0.85f * (1f - age / BARS.toFloat())
            rotate(degrees = i * (360f / BARS), pivot = center) {
                drawLine(
                    color = color.copy(alpha = color.alpha * alpha),
                    start = androidx.compose.ui.geometry.Offset(center.x, center.y - inner),
                    end = androidx.compose.ui.geometry.Offset(center.x, center.y - outer),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

private const val BARS = 12
