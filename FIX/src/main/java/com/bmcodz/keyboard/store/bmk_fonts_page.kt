/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.store

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.bmcodz.keyboard.i18n.tr

/**
 * Store › Fonts.
 *
 * Get downloads the font and imports it with CustomFonts, so it becomes an
 * ordinary imported key font. Use puts it on the keys by writing prefs.keyFont;
 * getting a font never does that on its own. The phone's own font, the one the
 * Settings screens are drawn in, stays reachable through the Default row, so a
 * store font is always reversible.
 */
@Composable
fun BMKFontsPage(
    packs: List<BMKFontPack>,
    installed: Map<String, String>,
    activeFontId: String,
    defaultActive: Boolean,
    busyIds: Set<String>,
    loading: Boolean,
    errorMsg: String?,
    dark: Boolean,
    onUseDefault: () -> Unit,
    onInstall: (BMKFontPack) -> Unit,
    onUninstall: (BMKFontPack) -> Unit,
    onUse: (BMKFontPack) -> Unit,
) {
    val textPrimary = if (dark) Color.White else Color.Black
    val textSecondary = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)

    when {
        loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            BMKIosProgress(sizeDp = 30.dp, color = Color(0xFF0A84FF))
        }
        errorMsg != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tr("Could not load the store"), color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Spacer(Modifier.height(6.dp))
                Text(errorMsg, color = textSecondary, fontSize = 14.sp)
            }
        }
        else -> Column(Modifier.fillMaxSize()) {
            // No paragraph here. Get and Use say what they do, and the Default row carries its
            // own one-line description; a third and fourth sentence explaining them was what made
            // the tab read like a manual.
            Spacer(Modifier.height(12.dp))
            BMKDefaultFontRow(
                active = defaultActive,
                dark = dark,
                onUse = onUseDefault,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(Modifier.height(14.dp))
            if (packs.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Text(tr("No fonts in the store yet"), color = textSecondary, fontSize = 15.sp)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(packs, key = { it.id }) { pack ->
                        val fontId = installed[pack.id]
                        BMKFontCard(
                            pack = pack,
                            installed = fontId != null,
                            active = fontId != null && fontId == activeFontId,
                            busy = pack.id in busyIds,
                            dark = dark,
                            onInstall = { onInstall(pack) },
                            onUninstall = { onUninstall(pack) },
                            onUse = { onUse(pack) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BMKDefaultFontRow(
    active: Boolean,
    dark: Boolean,
    onUse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val card = if (dark) Color(0xFF1C1C1E) else Color.White
    val textPrimary = if (dark) Color.White else Color.Black
    val textSecondary = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
    val accent = Color(0xFF0A84FF)
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(card)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(8.dp))
                .background(if (dark) Color(0xFF2C2C2E) else Color(0xFFF2F2F7)),
            contentAlignment = Alignment.Center
        ) { Text("Aa", color = textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
        Spacer(Modifier.size(10.dp))
        Column(Modifier.weight(1f)) {
            Text(tr("Default"), color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
            Text(tr("Your phone's font, same as Settings"), color = textSecondary, fontSize = 11.sp, maxLines = 1)
        }
        Text(
            if (active) tr("In use") else tr("Use"),
            color = if (active) textSecondary else accent,
            fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = !active) { onUse() }
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun BMKFontCard(
    pack: BMKFontPack,
    installed: Boolean,
    active: Boolean,
    busy: Boolean,
    dark: Boolean,
    onInstall: () -> Unit,
    onUninstall: () -> Unit,
    onUse: () -> Unit,
) {
    val card = if (dark) Color(0xFF1C1C1E) else Color.White
    val textPrimary = if (dark) Color.White else Color.Black
    val textSecondary = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
    val borderColor = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.07f)
    val accent = Color(0xFF0A84FF)
    val red = Color(0xFFFF3B30)

    Column(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(card)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
    ) {
        Box(Modifier.fillMaxWidth().height(90.dp)) {
            BMKStorePreview(
                url = pack.previewUrl,
                dark = dark,
                modifier = Modifier.fillMaxSize()
            )
            if (active) Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp)
                    .clip(RoundedCornerShape(50)).background(Color(0xFF34C759))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) { Text(tr("In use"), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold) }
            if (busy) Box(
                Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
            ) { BMKIosProgress(sizeDp = 18.dp, color = Color.White) }
        }
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(pack.name, color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
            Spacer(Modifier.height(1.dp))
            Text(
                buildString {
                    if (pack.license.isNotBlank()) append(pack.license).append(" · ")
                    append(pack.sizeKb.roundToInt()).append(" KB")
                },
                color = textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = when {
                        busy -> tr("Working…")
                        installed -> tr("Remove")
                        else -> tr("Get")
                    },
                    color = if (installed) red else accent,
                    fontWeight = FontWeight.SemiBold, fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !busy) { if (installed) onUninstall() else onInstall() }
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (active) tr("In use") else tr("Use"),
                    color = when {
                        active -> textSecondary
                        installed -> accent
                        else -> textSecondary.copy(alpha = 0.6f)
                    },
                    fontWeight = FontWeight.SemiBold, fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = installed && !active && !busy) { onUse() }
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
        }
    }
}
