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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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

/**
 * The App Store's download ring (v7.68): a thin blue circle that fills as the file arrives, and
 * turns while the size is still unknown. It sits where the Get button was, so the thing being
 * downloaded never jumps around the card while it downloads.
 */
@Composable
internal fun BMKIosRing(
    progress: Float?,
    sizeDp: Dp = 26.dp,
    color: Color = Color(0xFF0A84FF),
    track: Color = Color(0xFF0A84FF).copy(alpha = 0.22f),
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "ios-ring")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "ios-ring-spin",
    )
    Canvas(modifier.size(sizeDp)) {
        val stroke = size.minDimension * 0.13f
        val d = size.minDimension - stroke
        val topLeft = Offset((size.width - d) / 2f, (size.height - d) / 2f)
        drawArc(
            color = track, startAngle = 0f, sweepAngle = 360f, useCenter = false,
            topLeft = topLeft, size = Size(d, d),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        val fraction = progress
        if (fraction == null) {
            // Unknown size: a quarter of the circle turning, the way iOS shows it.
            drawArc(
                color = color, startAngle = spin - 90f, sweepAngle = 90f, useCenter = false,
                topLeft = topLeft, size = Size(d, d),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        } else if (fraction > 0f) {
            drawArc(
                color = color, startAngle = -90f, sweepAngle = 360f * fraction.coerceIn(0f, 1f),
                useCenter = false, topLeft = topLeft, size = Size(d, d),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    }
}

/**
 * The App Store's blue download line (v7.68): a hairline across the bottom of a card that fills
 * left to right with the download, and slides while the size is still unknown. One line serves
 * every kind of download in the Store, so a font, a theme and a sticker pack all read the same.
 */
@Composable
internal fun BMKIosDownloadLine(
    progress: Float?,
    color: Color = Color(0xFF0A84FF),
    track: Color = Color(0x14000000),
    modifier: Modifier = Modifier,
    thickness: Dp = 3.dp,
) {
    val transition = rememberInfiniteTransition(label = "ios-line")
    val slide by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
        label = "ios-line-slide",
    )
    Canvas(modifier.fillMaxWidth().height(thickness)) {
        drawRect(color = track, size = size)
        val w = size.width
        val fraction = progress
        if (fraction == null) {
            val segment = w * 0.30f
            val x = (w + segment) * slide - segment
            drawRect(color = color, topLeft = Offset(x, 0f), size = Size(segment, size.height))
        } else {
            drawRect(color = color, size = Size(w * fraction.coerceIn(0f, 1f), size.height))
        }
    }
}
