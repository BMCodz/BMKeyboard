/*
 * BMKeyboard - Settings v6 model
 * Copyright (c) 2026 BMCodz
 * All rights reserved.
 *
 * This file is part of the BMKeyboard project by BMCodz.
 * Unauthorized copying, modification, or distribution is prohibited.
 *
 * The Settings home, as data: which sections, which rows, where each row goes and what
 * value it shows on the right. Every row here opens something that already exists in the
 * app (a subpage, the Store, Customize Keys, or an alert), so this file adds no features.
 * Every summary is read from KeyboardPreferences, so nothing is invented and nothing
 * needs the network.
 */

package org.iosclone.keyboard.settings.ui

import org.iosclone.keyboard.settings.KeyboardPreferences
import org.iosclone.keyboard.settings.SettingSpec
import org.iosclone.keyboard.theme.ThemeMode
import org.iosclone.keyboard.translate.TranslateLanguages

/** Where a home row goes when it is tapped. */
sealed class SettingsHomeAction {
    /** A subpage inside Settings (the route names BMKSubpage already knows). */
    data class Subpage(val id: String) : SettingsHomeAction()
    /** The BM Store, on one of its tabs: 0 themes, 1 fonts, 2 sounds, 3 stickers. */
    data class Store(val tab: Int) : SettingsHomeAction()
    /** The full-screen key editor (remap, hints, long-press). */
    object KeyCustomization : SettingsHomeAction()
    /** A short explanation in an iOS alert. */
    data class Alert(val title: String, val message: String) : SettingsHomeAction()
    /** Read-only text (the version line). No chevron. */
    object ReadOnly : SettingsHomeAction()
}

/**
 * One row on the Settings home.
 *
 * [toggleKey] turns the row into a switch row: the key is read and written through the
 * Settings registry, exactly like the same setting on its subpage. [summary] supplies the
 * grey value on the right for action rows; returning null leaves it empty.
 */
data class SettingsHomeRow(
    val title: String,
    val action: SettingsHomeAction,
    val toggleKey: String? = null,
    val subtitle: String? = null,
    val summary: (KeyboardPreferences) -> String? = { null },
    /**
     * A subtitle read from the preferences, for a row whose value is too long to sit on the
     * right without squeezing the title ("Keyboard Appearance" plus "Match System" does not
     * fit on a 393 dp phone at 16 sp, so the theme name goes under the label instead).
     */
    val subtitleSummary: ((KeyboardPreferences) -> String?)? = null,
)

data class SettingsHomeSection(val header: String, val rows: List<SettingsHomeRow>)

/** One group of settings inside a subpage: a header and the registry keys under it. */
data class SettingsGroupSpec(val header: String, val keys: List<String>)

/**
 * The Settings home in order. [storeThemeName] is the installed store theme's name when
 * one is active (read off the main thread by the screen); without it the Theme row says
 * "Custom Theme", which is what the Appearance page says too.
 */
object SettingsHomeModel {

    fun sections(storeThemeName: String? = null): List<SettingsHomeSection> = listOf(
        SettingsHomeSection(
            header = "KEYBOARD & TYPING",
            rows = listOf(
                SettingsHomeRow("Languages & Layout", SettingsHomeAction.Subpage("languages"), summary = ::languagesSummary),
                SettingsHomeRow("Typing & Corrections", SettingsHomeAction.Subpage("typing"), summary = ::typingSummary),
                SettingsHomeRow("Sound & Haptics", SettingsHomeAction.Subpage("sounds"), summary = ::feedbackSummary),
                SettingsHomeRow("Keyboard Size & Position", SettingsHomeAction.Subpage("keyboard"), summary = ::sizeSummary),
                SettingsHomeRow("Customize Keys", SettingsHomeAction.KeyCustomization, summary = ::customKeysSummary),
            )
        ),
        // One row for the look you are wearing (it opens the editor), and one way into the
        // Store. "Theme" and "Themes" side by side read as the same choice twice, which is
        // exactly the navigation problem Basem flagged: the Store's tabs live inside it.
        SettingsHomeSection(
            header = "LOOK",
            rows = listOf(
                SettingsHomeRow(
                    "Keyboard Appearance",
                    SettingsHomeAction.Subpage("appearance"),
                    subtitleSummary = { themeSummary(it, storeThemeName) },
                ),
                SettingsHomeRow("Emoji & Stickers", SettingsHomeAction.Subpage("emoji"), summary = ::emojiSummary),
            )
        ),
        SettingsHomeSection(
            header = "STORE",
            rows = listOf(
                SettingsHomeRow(
                    "Store",
                    SettingsHomeAction.Store(0),
                    subtitle = "Themes, fonts, sounds and stickers",
                ),
            )
        ),
        SettingsHomeSection(
            header = "TOOLS & FEATURES",
            rows = listOf(
                SettingsHomeRow("Clipboard", SettingsHomeAction.Subpage("clipboard"), summary = ::clipboardSummary),
                SettingsHomeRow("Toolbar & Editing Keys", SettingsHomeAction.Subpage("tools"), summary = ::toolbarSummary),
                SettingsHomeRow("Voice Input", SettingsHomeAction.Subpage("dictation"), summary = ::dictationSummary),
                SettingsHomeRow("Translate", SettingsHomeAction.Subpage("translate"), summary = ::translateSummary),
                SettingsHomeRow("Writing Tools", SettingsHomeAction.Subpage("writing"), summary = ::writingSummary),
                SettingsHomeRow("Text Replacement & Word Lists", SettingsHomeAction.Subpage("words")),
            )
        ),
        SettingsHomeSection(
            header = "PRIVACY & DATA",
            rows = listOf(
                SettingsHomeRow("Incognito Mode", SettingsHomeAction.ReadOnly, toggleKey = "incognitoMode"),
                SettingsHomeRow("Data & Backup", SettingsHomeAction.Subpage("data"), summary = { null }),
                SettingsHomeRow(
                    "Privacy", SettingsHomeAction.Alert(
                        title = "Privacy Guarantee",
                        message = "Typing, learned words and clipboard history stay on your phone. No analytics, no tracking. " +
                            "The only optional network features are Writing Tools (with your own key), the one-time Translate " +
                            "language downloads and update checks, and each can be turned off."
                    )
                ),
            )
        ),
        SettingsHomeSection(
            header = "ABOUT",
            rows = listOf(
                SettingsHomeRow("Software Update", SettingsHomeAction.Subpage("update"), summary = { if (it.autoUpdateEnabled) "Automatic" else null }),
                SettingsHomeRow("Credits", SettingsHomeAction.Alert(
                    title = "Credits",
                    message = "Built by qxmcu.\n\nThe bottom-gap fix, German keyboard, auto-capitalization and settings dialog work come from Coopsec161's fork."
                )),
                SettingsHomeRow("Legal", SettingsHomeAction.Alert(
                    title = "Disclaimer",
                    message = "BM Keyboard is an independent Android keyboard inspired by the iOS keyboard. " +
                        "It is not affiliated with, endorsed by, or connected to Apple Inc. Apple, iOS and iPhone are trademarks of Apple Inc."
                )),
            )
        )
    )

    // ------------------------------------------------------------------ summaries

    /**
     * The keyboard in use, plus how many more are on. Short on purpose: a trailing value that
     * wraps the row title is worse than a smaller truth.
     */
    private fun languagesSummary(prefs: KeyboardPreferences): String? {
        val active = prefs.activeLanguage.shortName
        val more = prefs.enabledLanguages.size - 1
        return when {
            active.isBlank() -> null
            more <= 0 -> active
            // A template, so translations can put the number where their language needs it.
            else -> "{0} +{1}".replace("{0}", active).replace("{1}", more.toString())
        }
    }

    private fun typingSummary(prefs: KeyboardPreferences): String? = countOn(
        prefs.autocorrectEnabled, prefs.autoCapitalizationEnabled,
        prefs.predictiveTextEnabled, prefs.gestureTypingEnabled
    )

    private fun feedbackSummary(prefs: KeyboardPreferences): String? = countOn(
        prefs.soundEnabled, prefs.hapticsEnabled, prefs.keyPopupsEnabled
    )

    private fun sizeSummary(prefs: KeyboardPreferences): String? {
        // The preference is a multiplier (1.0 = 100%), so this row used to read "1%".
        val height = "{0}%".replace("{0}", Math.round(prefs.keyboardHeightFactor * 100f).toString())
        val extra = when {
            prefs.floatingKeyboard -> " · Floating"
            prefs.oneHandedMode.name == "LEFT_DOCKED" -> " · Left"
            prefs.oneHandedMode.name == "RIGHT_DOCKED" -> " · Right"
            prefs.keyboardWidthPercent < 100 ->
                " · " + "{0}%".replace("{0}", prefs.keyboardWidthPercent.toString())
            else -> ""
        }
        return height + extra
    }

    private fun customKeysSummary(prefs: KeyboardPreferences): String? {
        val n = prefs.keyRemap.size + prefs.customHints.size
        return when {
            n <= 0 -> null
            n == 1 -> "1 key changed"
            else -> "{0} keys changed".replace("{0}", n.toString())
        }
    }

    private fun themeSummary(prefs: KeyboardPreferences, storeThemeName: String?): String? = when (prefs.themeMode) {
        ThemeMode.SYSTEM -> "Match System"
        ThemeMode.LIGHT -> "iOS Light"
        ThemeMode.DARK -> "iOS Dark"
        ThemeMode.STORE -> storeThemeName ?: "Custom Theme"
    }

    private fun clipboardSummary(prefs: KeyboardPreferences): String? = when {
        !prefs.clipboardHistoryEnabled -> "Off"
        prefs.clipboardExpiryMinutes <= 0 -> "On"
        prefs.clipboardExpiryMinutes < 60 -> "{0} min".replace("{0}", prefs.clipboardExpiryMinutes.toString())
        prefs.clipboardExpiryMinutes < 1440 -> "{0} h".replace("{0}", (prefs.clipboardExpiryMinutes / 60).toString())
        else -> "{0} d".replace("{0}", (prefs.clipboardExpiryMinutes / 1440).toString())
    }

    private fun toolbarSummary(prefs: KeyboardPreferences): String? {
        val n = prefs.toolbarTools.size
        return when {
            n <= 0 -> null
            n == 1 -> "1 tool"
            else -> "{0} tools".replace("{0}", n.toString())
        }
    }

    private fun dictationSummary(prefs: KeyboardPreferences): String? = when {
        !prefs.dictationEnabled -> "Off"
        else -> when (prefs.dictationEngine.name) {
            "OFFLINE" -> "Offline"
            "GOOGLE" -> "Google"
            else -> "Automatic"
        }
    }

    private fun translateSummary(prefs: KeyboardPreferences): String? = when {
        !prefs.translationEnabled -> "Off"
        prefs.translationTargetLang == "app" -> "App language"
        else -> TranslateLanguages.name(prefs.translationTargetLang)
    }

    private fun writingSummary(prefs: KeyboardPreferences): String? = when {
        !prefs.writingToolsEnabled -> "Off"
        prefs.aiProvider == "custom" -> "Your own server"
        else -> "Gemini"
    }

    private fun emojiSummary(prefs: KeyboardPreferences): String? =
        if (prefs.iosEmojiFont) "iOS emoji" else "Default"

    /** "3 on", or null when none of them are: the iOS way to summarise a page in one word. */
    private fun countOn(vararg on: Boolean): String? {
        val n = on.count { it }
        return when {
            n <= 0 -> null
            n == 1 -> "1 on"
            else -> "{0} on".replace("{0}", n.toString())
        }
    }
}

/**
 * How each subpage is broken into groups, so a page with 20 rows reads as four short
 * cards instead of one wall. Keys that are not listed here still appear: the screen puts
 * them in a last group under the category's own name, so a setting can never go missing.
 */
object SettingsSubpageModel {

    fun groups(id: String): List<SettingsGroupSpec> = when (id) {
        "keyboard" -> listOf(
            SettingsGroupSpec("SIZE", listOf("keyboardHeightFactor", "keyboardWidthPercent", "keyboardHorizontalBias", "originalKeySize", "sidePaddingDp")),
            SettingsGroupSpec("POSITION", listOf("bottomSpacingDp", "spaceBelowPercent", "landscapeHeightFactor", "landscapeSidePaddingDp")),
            SettingsGroupSpec("SHAPE", listOf("oneHandedMode", "splitKeyboard", "floatingKeyboard", "floatingWidthPercent")),
        )
        "sounds" -> listOf(
            SettingsGroupSpec("SOUND", listOf("soundEnabled", "soundVolume", "soundPack")),
            SettingsGroupSpec("HAPTICS", listOf("hapticsEnabled", "hapticsIntensity", "hapticPattern", "hapticCustomMs")),
        )
        "typing" -> listOf(
            SettingsGroupSpec("CORRECTIONS", listOf("autocorrectEnabled", "autoCapitalizationEnabled", "predictiveTextEnabled")),
            SettingsGroupSpec("SPACE BAR & GESTURES", listOf(
                "gestureTypingEnabled", "showGlideTrail", "doubleSpacePeriodEnabled", "spacebarTrackpadEnabled",
                "spaceSwipeCursor", "swipeUndoRedo", "swipeToDeleteWords", "dragSelectedText"
            )),
            SettingsGroupSpec("KEYS & POPUPS", listOf(
                "webKeys", "symbolHints", "popupOrder", "spaceBarText", "customSymbols", "keyRemap", "customLongPress", "customHints"
            )),
            SettingsGroupSpec("TIMING", listOf("longPressDelayMs")),
        )
        "languages" -> listOf(
            SettingsGroupSpec("KEYBOARDS", listOf("activeLanguage", "enabledLanguages", "multilingualTyping")),
            SettingsGroupSpec("LAYOUT", listOf(
                "showNumberRow", "showCommaKey", "showPeriodKey", "gboardSymbols",
                "keysBelowKeyboard", "toolsKey", "emojiKeyInRow", "showMicKey"
            )),
        )
        "clipboard" -> listOf(
            SettingsGroupSpec("HISTORY", listOf("clipboardHistoryEnabled", "clipboardAutoSuggest", "clipboardExpiryMinutes", "showClipboardButton")),
        )
        "dictation" -> listOf(
            SettingsGroupSpec("VOICE INPUT", listOf("dictationEnabled", "dictationEngine", "voskHighAccuracy", "dictationAutoPunctuation")),
        )
        "translate" -> listOf(
            SettingsGroupSpec("TRANSLATE", listOf("translationEnabled", "translationTargetLang", "translationSourceLang", "translateKey")),
        )
        "writing" -> listOf(
            SettingsGroupSpec("WRITING TOOLS", listOf("writingToolsEnabled")),
            SettingsGroupSpec("AI SERVICE", listOf("aiProvider", "geminiApiKey", "geminiModel", "customAiBaseUrl", "customAiModel", "customAiKey")),
        )
        "emoji" -> listOf(SettingsGroupSpec("EMOJI", listOf("iosEmojiFont")))
        "update" -> listOf(
            SettingsGroupSpec("AUTOMATIC UPDATES", listOf("autoUpdateEnabled", "autoUpdateWifiOnly")),
        )
        "data" -> listOf(
            SettingsGroupSpec("PRIVACY", listOf("incognitoMode", "autoIncognito")),
        )
        "tools" -> listOf(
            SettingsGroupSpec("TOOLBAR", listOf("toolsButtonInBar")),
        )
        else -> emptyList()
    }

    /**
     * Registry keys a subpage shows through its own section instead of a plain row, so the
     * setting never appears twice. "toolbarTools" is the toolbar editor on the Tools page.
     */
    fun skipKeys(id: String): Set<String> = when (id) {
        "tools" -> setOf("toolbarTools")
        else -> emptySet()
    }

    /**
     * The subpage's settings in group order, with anything unlisted kept at the end so a
     * new registry entry always shows up somewhere.
     */
    fun layout(id: String, specs: List<SettingSpec>, fallbackHeader: String): List<Pair<String, List<SettingSpec>>> {
        if (specs.isEmpty()) return emptyList()
        val groups = groups(id)
        if (groups.isEmpty()) return listOf(fallbackHeader to specs)
        val byKey = specs.associateBy { it.key }
        val used = HashSet<String>()
        val out = ArrayList<Pair<String, List<SettingSpec>>>()
        for (g in groups) {
            val rows = g.keys.mapNotNull { byKey[it] }.filter { used.add(it.key) }
            if (rows.isNotEmpty()) out += g.header to rows
        }
        val rest = specs.filter { it.key !in used }
        if (rest.isNotEmpty()) out += fallbackHeader to rest
        return out
    }
}
