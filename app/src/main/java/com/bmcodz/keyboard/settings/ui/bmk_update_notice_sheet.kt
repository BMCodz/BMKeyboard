/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bmcodz.keyboard.i18n.tr
import com.bmcodz.keyboard.settings.UpdateNotice

/**
 * The update notice (v7.12): an iOS card with his own words.
 *
 * Mandatory ([onLater] null): one button, no way out, and the back gesture does nothing until
 * the Update button has been tapped. Optional: Later and Update, and Later is remembered for
 * that version so it does not ask again on every launch.
 */
@Composable
fun UpdateNoticeSheet(
    notice: UpdateNotice,
    onUpdate: () -> Unit,
    onLater: (() -> Unit)? = null
) = CompactDialogText {
    val dark = isSystemInDarkTheme()
    val text = if (dark) BMKDarkText else BMKLightText
    val sub = if (dark) BMKDarkTextSecondary else BMKLightTextSecondary
    // Back is taken away for a required notice only. An optional one keeps the back behaviour it
    // always had, and Later is its way out.
    BackHandler(enabled = onLater == null) { }
    // An optional notice closes on Back the way Later does; a required one keeps the press.
    onLater?.let { later -> BMKBackClosesOverlay(later) }

    // The scrim is a layer, not just a colour. Without a gesture handler on it, a tap outside
    // the card went straight through to the Settings page underneath, which is why a notice could
    // be ignored while still on screen. keepTapsInside() consumes the down before the page behind
    // sees it, so nothing under the scrim scrolls, presses or opens. The card is a child and is
    // hit first, so its own buttons still work.
    //
    // The same treatment in both modes, on purpose: the page behind is blurred either way, and a
    // page that is blurred but still live reads as a bug. What stays different is the way out -
    // Later closes an optional card, and a required one has no way out at all.
    Box(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .keepTapsInside()
    ) {
        Column(
            Modifier.align(Alignment.BottomCenter).systemBarsPadding()
                .padding(12.dp).widthIn(max = 420.dp).fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(glassCard(dark).copy(alpha = if (dark) 0.98f else 0.985f))
                .border(0.8.dp, glassEdge(dark), RoundedCornerShape(28.dp))
                .keepTapsInside()
                .padding(20.dp)
        ) {
            androidx.compose.material3.Text(tr(notice.title), fontSize = 21.sp, fontWeight = FontWeight.Bold, color = text)
            Spacer(Modifier.height(4.dp))
            androidx.compose.material3.Text(
                tr("Version {0}").replace("{0}", notice.version),
                fontSize = 12.5.sp, color = sub
            )
            if (notice.message.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                androidx.compose.material3.Text(
                    notice.message,
                    fontSize = 14.sp, color = text,
                    modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())
                )
            }
            if (notice.mandatory) {
                Spacer(Modifier.height(10.dp))
                androidx.compose.material3.Text(
                    tr("This update is required to keep using the app."),
                    fontSize = 12.5.sp, color = sub
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onLater != null) GlassCapsuleButton("Later", onLater, Modifier.weight(1f))
                GlassCapsuleButton("Update Now", onUpdate, Modifier.weight(1f), prominent = true)
            }
        }
    }
}
