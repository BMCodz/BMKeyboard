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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.bmcodz.keyboard.audio.AudioHapticFeedback
import com.bmcodz.keyboard.i18n.tr
import kotlin.math.roundToInt

/**
 * Store › Sounds.
 *
 * Get downloads a pack into filesDir/bmkSounds/<id>; Use writes prefs.soundPack,
 * which is the same preference the keyboard already reads on every key press.
 * Neither one touches prefs.soundEnabled: a user who turned keystroke sounds off
 * stays off, and the page says so.
 *
 * Play is its own tap and goes through a throwaway AudioHapticFeedback, so a pack
 * can be heard before it is installed or used.
 */
@Composable
fun BMKSoundsPage(
    packs: List<BMKSoundPack>,
    installedIds: Set<String>,
    activeId: String,
    defaultActive: Boolean,
    soundsEnabled: Boolean,
    volumePercent: Int,
    busyIds: Set<String>,
    loading: Boolean,
    errorMsg: String?,
    dark: Boolean,
    onUseDefault: () -> Unit,
    onInstall: (BMKSoundPack) -> Unit,
    onUninstall: (BMKSoundPack) -> Unit,
    onUse: (BMKSoundPack) -> Unit,
) {
    val context = LocalContext.current
    val textPrimary = if (dark) Color.White else Color.Black
    val textSecondary = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
    // A preview should always be audible, even with the volume slider at zero.
    val previewVolume = if (volumePercent <= 0) 60 else volumePercent
    val player = remember { AudioHapticFeedback(context) }
    val samplePlayer = remember { BMKSoundPreviewPlayer(context) }
    val scope = rememberCoroutineScope()
    DisposableEffect(Unit) { onDispose { player.release(); samplePlayer.bmkRelease() } }
    // The built-in row plays the keyboard's own clicks. Every store card plays the
    // pack's own tap sample instead, installed or not, so Play is the sound Get
    // installs and Use plays: it used to fall back to the built-in click for every
    // pack that wasn't installed yet.
    fun playBuiltIn() {
        player.soundPack = "ios"
        player.preview(sound = true, haptic = false, volumePercent = previewVolume)
    }
    fun playPack(pack: BMKSoundPack) {
        scope.launch {
            samplePlayer.bmkPlay(pack, previewVolume) { msg ->
                android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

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
            // One line, and only in the case that stops a real mistake: a pack that is installed
            // and in use but silent reads as broken unless the page says why. With sounds on, the
            // buttons already say what they do.
            if (!soundsEnabled) {
                Text(
                    tr("Key sounds are off, so packs stay silent."),
                    color = textSecondary, fontSize = 12.sp,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp)
                )
            } else {
                Spacer(Modifier.height(12.dp))
            }
            BMKDefaultSoundRow(
                active = defaultActive,
                dark = dark,
                onPlay = { playBuiltIn() },
                onUse = onUseDefault,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(Modifier.height(14.dp))
            if (packs.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Text(tr("No sound packs in the store yet"), color = textSecondary, fontSize = 15.sp)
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
                        BMKSoundCard(
                            pack = pack,
                            installed = pack.id in installedIds,
                            active = pack.id == activeId,
                            busy = pack.id in busyIds,
                            dark = dark,
                            onPlay = { playPack(pack) },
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
private fun BMKDefaultSoundRow(
    active: Boolean,
    dark: Boolean,
    onPlay: () -> Unit,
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
                .background(if (dark) Color(0xFF2C2C2E) else Color(0xFFF2F2F7))
                .clickable { onPlay() },
            contentAlignment = Alignment.Center
        ) { Text("▶", color = accent, fontSize = 12.sp) }
        Spacer(Modifier.size(10.dp))
        Column(Modifier.weight(1f)) {
            Text(tr("iOS (built-in)"), color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
            Text(tr("The clicks the keyboard ships with"), color = textSecondary, fontSize = 11.sp, maxLines = 1)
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
private fun BMKSoundCard(
    pack: BMKSoundPack,
    installed: Boolean,
    active: Boolean,
    busy: Boolean,
    dark: Boolean,
    onPlay: () -> Unit,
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
                modifier = Modifier.fillMaxSize(),
                onClick = onPlay
            )
            // The waveform itself plays the pack; the label says so.
            Box(
                Modifier.align(Alignment.BottomStart).padding(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (dark) Color.Black.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.85f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    tr("▶ Play"),
                    color = if (dark) Color.White else Color.Black,
                    fontSize = 10.sp, fontWeight = FontWeight.SemiBold
                )
            }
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
