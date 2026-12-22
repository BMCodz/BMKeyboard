/*
 * BM Keyboard - Settings entry point
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings.ui

import androidx.compose.runtime.Composable
import com.bmcodz.keyboard.settings.KeyboardPreferences

/**
 * The Settings entry point: the current Settings screen (BMKSettingsEntry in bmk_settings_screen.kt).
 *
 * The 1.x iOS-styled screen that used to live in this file was deleted: nothing called it (the
 * entry point has redirected to BMKSettingsEntry since the new screen landed) and every row it
 * carried exists in the new screen. The two pending flags below stay next to the entry point
 * because the keyboard sets them right before it opens Settings.
 */
@Composable
fun BMKSettingsRedirect(prefs: KeyboardPreferences) {
    BMKSettingsEntry(prefs)
}

/** Settings was opened from the keyboard's emoji long-press button: run the iOS emoji flow. */
object IosEmojiStart { @Volatile var pending = false }

/** Settings was opened from a sticker's "manage" button: scroll to Settings > Stickers. */
object StickerSettingsStart { @Volatile var pending = false }
