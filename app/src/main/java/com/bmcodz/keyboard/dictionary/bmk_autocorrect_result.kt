/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.dictionary

data class AutocorrectResult(
    val centerCandidate: String,
    val leftCandidate: String,
    val rightCandidate: String,
    val isExactMatch: Boolean,
    val rawTypedWord: String,
    val isAutocorrectCandidate: Boolean = false,
    val suggestedEmoji: String? = null,
    val inlinePrediction: String? = null,
    val shortcutReplacement: String? = null
) {
    companion object {
        val Empty = AutocorrectResult(
            centerCandidate = "",
            leftCandidate = "",
            rightCandidate = "",
            isExactMatch = false,
            rawTypedWord = "",
            isAutocorrectCandidate = false,
            suggestedEmoji = null,
            inlinePrediction = null,
            shortcutReplacement = null
        )
    }
}
