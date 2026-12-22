/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.layout

enum class KeyType {
    CHARACTER,
    SHIFT,
    DELETE,
    SWITCH_NUMERIC,
    SWITCH_ALPHA,
    SWITCH_SYMBOL,
    GLOBE,
    SPACE,
    RETURN,
    EMOJI,
    DICTATION,
    ONE_HANDED_LEFT,
    ONE_HANDED_RIGHT,
    ONE_HANDED_EXPAND,
    /** "⋯" button on wide screens: Split / Full keyboard. */
    LAYOUT_MENU
}
