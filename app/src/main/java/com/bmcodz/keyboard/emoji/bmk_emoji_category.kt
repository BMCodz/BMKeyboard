/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.emoji

enum class EmojiCategory(val title: String, val iconResName: String) {
    RECENTS("Frequently Used", "ic_emoji_recents"),
    SMILEYS("Smileys & Emotion", "ic_emoji_smileys"),
    PEOPLE("People & Body", "ic_emoji_people"),
    ANIMALS("Animals & Nature", "ic_emoji_animals"),
    FOOD("Food & Drink", "ic_emoji_food"),
    TRAVEL("Travel & Places", "ic_emoji_travel"),
    ACTIVITIES("Activities", "ic_emoji_activity"),
    OBJECTS("Objects", "ic_emoji_objects"),
    SYMBOLS("Symbols", "ic_emoji_symbols"),
    FLAGS("Flags", "ic_emoji_flags")
}
