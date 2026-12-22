/*
 * BMKeyboard - BMK Theme Store
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.store

import com.bmcodz.keyboard.i18n.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.bmcodz.keyboard.settings.KeyboardPreferences
import androidx.compose.foundation.layout.statusBarsPadding
import com.bmcodz.keyboard.settings.ui.BMKStatusBar
import com.bmcodz.keyboard.settings.ui.KeyboardPreview
import com.bmcodz.keyboard.theme.AppearanceStore
import com.bmcodz.keyboard.theme.ThemeColors

@Composable
fun BMKThemeDetailScreen(
    theme: BMKTheme,
    installed: Boolean,
    applied: Boolean,
    onClose: () -> Unit,
    onInstall: (BMKTheme) -> Unit,
    onApply: (BMKTheme) -> Unit,
) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    // A page of its own: its own bar colour and its own icon tint.
    BMKStatusBar(dark)
    val bg = if (dark) Color(0xFF000000) else Color(0xFFF2F2F7)
    val card = if (dark) Color(0xFF1C1C1E) else Color.White
    val textPrimary = if (dark) Color.White else Color.Black
    val textSecondary = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)

    val baseTheme = if (dark) ThemeColors.Dark else ThemeColors.Light
    val resolvedTheme = theme.toThemeColors(baseTheme)
    val prefs = KeyboardPreferences(context)
    val appearance = AppearanceStore(context).load()

    var previewBgBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var previewKeyFaceBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(theme.id) {
        val loaded = withContext(Dispatchers.IO) {
            // The theme passed in comes from the remote catalogue, so an installed copy is
            // the only place that knows the downloaded local file paths.
            val installedTheme = BMKThemeRepository.bmkFindInstalled(context, theme.id)
            val bgLocal = installedTheme?.localBackgroundPath ?: theme.localBackgroundPath
            val keyLocal = installedTheme?.localKeyFacePath ?: theme.localKeyFacePath
            fun localBitmap(path: String?): android.graphics.Bitmap? =
                path?.takeIf { it.isNotBlank() && java.io.File(it).exists() }
                    ?.let { android.graphics.BitmapFactory.decodeFile(it) }
            val bg = localBitmap(bgLocal)
                ?: theme.images?.backgroundUrl?.let { bmkDownloadBitmap(it) }
            val keyFace = localBitmap(keyLocal)
                ?: theme.images?.keyFaceUrl?.let { bmkDownloadBitmap(it) }
            bg to keyFace
        }
        previewBgBitmap = loaded.first
        previewKeyFaceBitmap = loaded.second
    }

    Column(Modifier.fillMaxSize().background(bg).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Back"), tint = textPrimary)
            }
            Text(theme.name, color = textPrimary, fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp, modifier = Modifier.weight(1f))
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(8.dp))
            KeyboardPreview(
                prefs = prefs,
                config = appearance,
                overrideTheme = resolvedTheme,
                overrideBackgroundBitmap = previewBgBitmap,
                overrideKeyFaceBitmap = previewKeyFaceBitmap,
                // A store theme dims its own picture; the custom-background dimming and framing
                // belong to the user's own photo and must not touch a theme preview.
                backgroundOwnedByTheme = true
            )
            Spacer(Modifier.height(20.dp))

            Column(Modifier.padding(horizontal = 20.dp)) {
                Text(theme.name, color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 26.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    tr("v{0} · {1} KB · {2}").replace("{0}", theme.version.toString()).replace("{1}", theme.sizeKb.toString()).replace("{2}", theme.author),
                    color = textSecondary, fontSize = 14.sp
                )
                Spacer(Modifier.height(16.dp))

                // Three states:
                //   !installed           -> "Install" (blue)        calls onInstall
                //   installed && !applied -> "Apply"   (blue)        calls onApply
                //   applied               -> "Applied" (green, off)  no-op
                val primaryLabel = when {
                    applied -> "Applied"
                    installed -> "Apply"
                    else -> "Install"
                }
                val primaryColor = when {
                    applied -> Color(0xFF34C759)          // green, disabled
                    else -> Color(0xFF0A84FF)             // iOS blue
                }
                val primaryEnabled = !applied

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = {
                            if (applied) return@Button
                            if (installed) onApply(theme) else onInstall(theme)
                        },
                        enabled = primaryEnabled,
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = primaryColor,
                            contentColor = Color.White,
                            disabledContainerColor = primaryColor,
                            disabledContentColor = Color.White
                        )
                    ) {
                        Text(primaryLabel, color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {},
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (dark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
                        )
                    ) {
                        Text(tr("Preview"), color = textPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }

                Spacer(Modifier.height(20.dp))
                if (theme.description.isNotBlank()) {
                    Text(theme.description, color = textPrimary, fontSize = 15.sp, lineHeight = 20.sp)
                    Spacer(Modifier.height(20.dp))
                }

                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(card)
                ) {
                    InfoRow("Repository", "BM Keyboard Official", dark)
                    InfoRow("License", theme.license, dark)
                    InfoRow("Tags", theme.tags.joinToString(", ").ifBlank { "—" }, dark)
                }

                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, dark: Boolean) {
    val textPrimary = if (dark) Color.White else Color.Black
    val textSecondary = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = textSecondary, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(value, color = textPrimary, fontSize = 15.sp)
    }
}

/** Small bitmap loader for store previews (this project has no Coil dependency). */
private fun bmkDownloadBitmap(url: String): android.graphics.Bitmap? = runCatching {
    val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        instanceFollowRedirects = true
    }
    try {
        conn.inputStream.use { android.graphics.BitmapFactory.decodeStream(it) }
    } finally {
        runCatching { conn.disconnect() }
    }
}.getOrNull()