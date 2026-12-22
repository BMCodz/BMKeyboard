/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The pieces the first-run flow is built from: one page frame (a title, a single line, one
 * action), the spotlight that shows where to tap in Android's own screens, and the install
 * row that shows a download happening with a real percentage.
 *
 * Everything here draws with the app's [Text], so every label goes through `tr()`.
 */

/** The page frame: progress at the top, one thought in the middle, one action at the bottom. */
@Composable
internal fun OnbPage(
    step: Int,
    total: Int,
    title: String,
    line: String,
    primary: String,
    onPrimary: () -> Unit,
    primaryEnabled: Boolean = true,
    secondary: String? = null,
    onSecondary: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val dark = isSystemInDarkTheme()
    val text = if (dark) BMKDarkText else BMKLightText
    val sub = if (dark) BMKDarkTextSecondary else BMKLightTextSecondary
    Box(Modifier.fillMaxSize()) {
        GlassBackdrop(dark, Modifier.fillMaxSize())
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Four hairlines: where he is, without a label that needs reading.
            Row(
                Modifier.widthIn(max = 440.dp).fillMaxWidth().padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (i in 1..total) {
                    Box(
                        Modifier.weight(1f).height(2.5.dp).clip(RoundedCornerShape(50))
                            .background(if (i <= step) glassAccent(dark) else glassCapsule(dark))
                    )
                }
            }
            Column(
                Modifier.widthIn(max = 440.dp).fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    title, fontSize = 27.sp, fontWeight = FontWeight.Bold, color = text,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    line, fontSize = 15.sp, color = sub, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(26.dp))
                content()
            }
            Column(
                Modifier.widthIn(max = 440.dp).fillMaxWidth().padding(bottom = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                GlassCapsuleButton(
                    primary, onPrimary,
                    Modifier.fillMaxWidth().height(46.dp),
                    prominent = primaryEnabled
                )
                if (secondary != null && onSecondary != null) {
                    Spacer(Modifier.height(6.dp))
                    GlassCapsuleButton(secondary, onSecondary, Modifier.fillMaxWidth().height(38.dp))
                }
            }
        }
    }
}

/**
 * A mock of the Android screen he is about to see, with our row lit up: a pulsing ring on
 * the switch and an arrow beside it. Android does not let an app draw over another app's
 * screen without the overlay permission, so this is the honest version of a spotlight -
 * he sees exactly what to look for, then taps the button that opens the real screen.
 */
@Composable
internal fun OnbSpotlight(
    icon: ImageBitmap?,
    rowTitle: String,
    rowSubtitle: String,
    checked: Boolean,
    hint: String,
) {
    val dark = isSystemInDarkTheme()
    val text = if (dark) BMKDarkText else BMKLightText
    val sub = if (dark) BMKDarkTextSecondary else BMKLightTextSecondary
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(glassCard(dark))
            .border(0.8.dp, glassEdge(dark), RoundedCornerShape(20.dp)).padding(vertical = 10.dp)
    ) {
        Text(
            "Keyboards", fontSize = 12.5.sp, color = sub, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp)
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Image(
                    icon, contentDescription = null,
                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(9.dp))
                )
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(rowTitle, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, color = text, maxLines = 1)
                Text(rowSubtitle, fontSize = 12.5.sp, color = sub, maxLines = 1)
            }
            Spacer(Modifier.width(10.dp))
            if (!checked) {
                Text(
                    hint + " " + (if (rtl) "←" else "→"),
                    fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                    color = glassAccent(dark), maxLines = 1
                )
                Spacer(Modifier.width(8.dp))
            }
            PulsingSwitch(checked)
        }
    }
}

/** The system switch, with a ring that breathes until it is on. */
@Composable
private fun PulsingSwitch(checked: Boolean) {
    val dark = isSystemInDarkTheme()
    val ring = if (checked) BMKGreen else glassAccent(dark)
    val transition = rememberInfiniteTransition(label = "spotlight")
    val pulse by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Restart),
        label = "pulse"
    )
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(58.dp)) {
        if (!checked) {
            Box(
                Modifier.size(40.dp)
                    .scale(1f + 0.42f * pulse)
                    .clip(RoundedCornerShape(50))
                    .background(ring.copy(alpha = 0.30f * (1f - pulse)))
            )
        }
        BMKGlassSwitch(checked = checked)
    }
}

/** Where one thing on the single downloads page stands. */
internal enum class OnbRowState { Idle, Running, Done, Failed }

/**
 * One thing to download: name, why, and a bar that fills while it actually downloads.
 *
 * Every row carries its own state, so one failed file never hides the ones that arrived, and a
 * failed row offers its own Retry instead of asking for the whole page again (v7.15).
 */
@Composable
internal fun OnbInstallRow(
    title: String,
    detail: String,
    state: OnbRowState,
    progress: Int = 0,
    /** A download that cannot report a percentage (ML Kit models): a sliding bar, no number. */
    indeterminate: Boolean = false,
    onRetry: (() -> Unit)? = null,
) {
    val dark = isSystemInDarkTheme()
    val text = if (dark) BMKDarkText else BMKLightText
    val sub = if (dark) BMKDarkTextSecondary else BMKLightTextSecondary
    val running = state == OnbRowState.Running
    val done = state == OnbRowState.Done
    val failed = state == OnbRowState.Failed
    val target = (progress.coerceIn(0, 100)).toFloat() / 100f
    val shown by animateFloatAsState(targetValue = target, animationSpec = tween(240), label = "bar")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(glassCard(dark))
            .border(0.8.dp, glassEdge(dark), RoundedCornerShape(18.dp))
            .padding(horizontal = 15.dp, vertical = 13.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, color = text, maxLines = 1)
                Text(detail, fontSize = 12.5.sp, color = sub, maxLines = 2)
            }
            Spacer(Modifier.width(10.dp))
            val right = when {
                failed -> "Retry"
                done -> "✓"
                running && indeterminate -> "…"
                running -> progress.toString() + "%"
                else -> "Not started"
            }
            val rightColor = when {
                failed -> Color(0xFFFF453A)
                done -> BMKGreen
                running -> glassAccent(dark)
                else -> sub
            }
            if (failed && onRetry != null) {
                Text(
                    right, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = rightColor,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .clickable { onRetry() }
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
            } else {
                Text(right, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = rightColor)
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50))
                .background(glassCapsule(dark))
        ) {
            if (indeterminate && running) {
                // No percentage to show: the bar breathes, so the row still says "working"
                // instead of sitting at 0%.
                val breathe by rememberInfiniteTransition(label = "pack-bar").animateFloat(
                    initialValue = 0.25f, targetValue = 0.85f,
                    animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
                    label = "pack-bar-alpha"
                )
                Box(
                    Modifier.fillMaxWidth().fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(glassAccent(dark).copy(alpha = breathe))
                )
            } else {
                Box(
                    Modifier.fillMaxWidth(if (done) 1f else shown).fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(if (failed) Color(0xFFFF453A) else if (done) BMKGreen else glassAccent(dark))
                )
            }
        }
    }
}
