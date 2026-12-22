/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings.ui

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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp

/**
 * The iOS activity wheel: eight bars around a circle, each fading into the next as the ring turns.
 *
 * One shared composable rather than a copy per screen, so the sending state in the feedback sheet
 * and anywhere else that wants it cannot drift apart (v7.32). It draws itself: no image, no
 * dependency, and the colour comes from the caller so it reads on a filled button and on a dark
 * overlay alike.
 */
@Composable
fun BMKActivityIndicator(
    color: Color,
    modifier: Modifier = Modifier.size(20.dp),
    bars: Int = 8,
    periodMs: Int = 900,
) {
    val transition = rememberInfiniteTransition(label = "activity")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(periodMs, easing = LinearEasing), RepeatMode.Restart),
        label = "activity-phase",
    )
    Canvas(modifier) {
        val side = size.minDimension
        if (side <= 0f) return@Canvas
        val barWidth = side * 0.12f
        val barHeight = side * 0.30f
        val orbit = (side - barHeight) / 2f
        for (index in 0 until bars) {
            // A gradient that travels: the head is solid, the tail fades to a quarter.
            val step = ((index.toFloat() / bars) + phase) % 1f
            val alpha = 0.18f + 0.82f * step
            rotate(degrees = 360f / bars * index, pivot = center) {
                drawRoundRect(
                    color = color.copy(alpha = alpha.coerceIn(0f, 1f)),
                    topLeft = Offset(center.x - barWidth / 2f, center.y - orbit - barHeight / 2f),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                )
            }
        }
    }
}
