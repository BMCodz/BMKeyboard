/*
 * BMKeyboard - Settings v6 model
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 *
 * The Settings home, as data: which sections, which rows, where each row goes and what
 * value it shows on the right. Every row here opens something that already exists in the
 * app (a subpage, the Store, Customize Keys, or an alert), so this file adds no features.
 * Every summary is read from KeyboardPreferences, so nothing is invented and nothing
 * needs the network.
 */

package com.bmcodz.keyboard.settings.ui

import com.bmcodz.keyboard.i18n.tr
import com.bmcodz.keyboard.settings.choiceLabel
import com.bmcodz.keyboard.settings.KeyboardPreferences
import com.bmcodz.keyboard.settings.SettingSpec
import com.bmcodz.keyboard.theme.ThemeMode
import com.bmcodz.keyboard.translate.TranslateLanguages

/** Where a home row goes when it is tapped. */
/** The project's own page. Licence texts live on the Licences page. */
const val WEBSITE_URL = "https://bmcodz.github.io/BMKeyboard/"

sealed class SettingsHomeAction {
    /** A subpage inside Settings (the route names BMKSubpage already knows). */
    data class Subpage(val id: String) : SettingsHomeAction()
    /** The BM Store, on one of its tabs: 0 themes, 1 fonts, 2 sounds, 3 stickers. */
    data class Store(val tab: Int) : SettingsHomeAction()
    /** The full-screen key editor (remap, hints, long-press). */
    object KeyCustomization : SettingsHomeAction()
    /** A short explanation in an iOS alert. */
    data class Alert(val title: String, val message: String) : SettingsHomeAction()

    /** Opens a link outside the app (the project page). */
    data class Link(val url: String) : SettingsHomeAction()
    /** The Credits page: this app, who makes it, and how to reach him. */
    object Credits : SettingsHomeAction()
    /** Send Feedback: the sheet with one field, one Attach and one Send (v7.28). */
    object Feedback : SettingsHomeAction()
    /** Read-only text (the version line). No chevron. */
    object ReadOnly : SettingsHomeAction()
    /** The Styles sheet: four ready-made looks, applied in one tap (v7.58). */
    object PresetPicker : SettingsHomeAction()
    /** Every setting back to its default, behind one destructive alert (v7.59). */
    object ResetAll : SettingsHomeAction()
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
     * right without squeezing the title (the short label plus "Match System" does not fit on a
     * 393 dp phone at 16 sp, so the theme name goes under the label instead).
     */
    val subtitleSummary: ((KeyboardPreferences) -> String?)? = null,
)

data class SettingsHomeSection(val header: String, val rows: List<SettingsHomeRow>)

/**
 * Rows that are not registry settings but are still worth finding with the search (v7.62): the
 * sticker importers, the list pages, the key editor, the Store. Each one opens exactly what the
 * row on its own page opens, so a search never lands somewhere that behaves differently.
 *
 * Without these, searching "whatsapp" found nothing at all: the sticker importers live inside a
 * page's own section, not in the registry, so the search index had never seen them.
 */
object SettingDestinations {

    data class Item(
        val title: String,
        val subtitle: String?,
        /** Extra words that should find this row, in English and Arabic. */
        val keywords: String,
        val action: SettingsHomeAction,
    )

    val ALL: List<Item> = listOf(
        Item("Import WhatsApp Folder", "Sticker packs from WhatsApp", "whatsapp stickers import folder واتساب ستيكر", SettingsHomeAction.Subpage("emoji")),
        Item("Import WhatsApp Business Folder", "Sticker packs from WhatsApp Business", "whatsapp business stickers import واتساب", SettingsHomeAction.Subpage("emoji")),
        Item("Import Sticker Pack File", ".wastickers or .wmstickers", "stickers import pack file wastickers ستيكر", SettingsHomeAction.Subpage("emoji")),
        Item("Get More Sticker Packs", "Browse and install packs in the BMK Store", "stickers store more packs ستيكر", SettingsHomeAction.Store(3)),
        Item("Installed Stickers", "The packs on this phone", "stickers installed packs ستيكر", SettingsHomeAction.Subpage("emoji")),
        Item("Text Replacement", "Shortcuts and phrases", "shortcut replace text اختصار", SettingsHomeAction.Subpage("words")),
        Item("Dictionary", "Word lists and dictionaries", "dictionary words list قاموس كلمات", SettingsHomeAction.Subpage("wordlists")),
        Item("Keyboard Diagnostics", "What is actually loaded", "diagnostics debug why no words تشخيص", SettingsHomeAction.Subpage("diagnostics")),
        Item("Customize Keys", "Remap a key, its hint and its long press", "remap keys customize key", SettingsHomeAction.KeyCustomization),
        Item("BMK Store", "Themes, fonts, sounds and stickers", "store theme font sound sticker ستور ثيم خط", SettingsHomeAction.Store(0)),
        Item("Send Feedback", "Tell me what is broken or missing", "feedback bug report problem فيدباك", SettingsHomeAction.Feedback),
        Item("Credits", "Who makes this app", "credits author about", SettingsHomeAction.Credits),
        Item("Presets", "Ready-made styles: Ocean, Sunset, Forest and more", "presets styles look theme بريسيت ثيم", SettingsHomeAction.PresetPicker),
    )
}

/** One group of settings inside a subpage: a header and the registry keys under it. */
data class SettingsGroupSpec(val header: String, val keys: List<String>)

/**
 * The Settings home in order. [storeThemeName] is the installed store theme's name when
 * one is active (read off the main thread by the screen); without it the Theme row says
 * "Custom Theme", which is what the Appearance page says too.
 */
/**
 * A short label, with the longer label it replaces kept as the translation fallback.
 *
 * Translations are keyed by the English text, so renaming a label would drop its Arabic (and the
 * other nineteen languages) until every translation file in assets/i18n is renamed too. Until then this asks
 * for the short string and, when no translation exists for it yet, falls back to the translation of
 * the label it replaced: Arabic keeps working the day this ships, and starts using the new short
 * translation as soon as the JSON key is renamed. The list of renames is in PATCHES.md.
 */
internal fun shortLabel(short: String, legacy: String): String {
    val translated = tr(short)
    return if (translated != short) translated else tr(legacy)
}

object SettingsHomeModel {

    fun sections(storeThemeName: String? = null): List<SettingsHomeSection> = listOf(
        // LOOK (v7.61, Basem's order): the five things that change how the keyboard looks and
        // feels at a glance, plus the one row that makes trying a new look a single tap.
        SettingsHomeSection(
            header = tr("LOOK"),
            rows = listOf(
                SettingsHomeRow(
                    "Keyboard Appearance",
                    SettingsHomeAction.Subpage("appearance"),
                    subtitleSummary = { themeSummary(it, storeThemeName) },
                ),
                SettingsHomeRow(shortLabel("Keyboard Size", "Keyboard Size & Position"), SettingsHomeAction.Subpage("keyboard"), summary = ::sizeSummary),
                SettingsHomeRow("Customize Keys", SettingsHomeAction.KeyCustomization, summary = ::customKeysSummary),
                SettingsHomeRow("BMK Store", SettingsHomeAction.Store(0)),
                SettingsHomeRow("Emoji & Stickers", SettingsHomeAction.Subpage("emoji"), summary = ::emojiSummary),
                SettingsHomeRow(shortLabel("Presets", "Styles"), SettingsHomeAction.PresetPicker),
            )
        ),
        // KEYBOARD & FEELING: everything about what the keyboard produces and how it answers the
        // finger, in one section. Feeling is the old Sound & Haptics page, which already carries
        // the motion and the font controls under it (v7.61).
        SettingsHomeSection(
            header = shortLabel("KEYBOARD & FEELING", "KEYBOARD & TYPING"),
            rows = listOf(
                SettingsHomeRow(shortLabel("Languages", "Languages & Layout"), SettingsHomeAction.Subpage("languages"), summary = ::languagesSummary),
                SettingsHomeRow(shortLabel("Typing", "Typing & Corrections"), SettingsHomeAction.Subpage("typing"), summary = ::typingSummary),
                SettingsHomeRow(shortLabel("Text Replacement", "Text Replacement & Shortcuts"), SettingsHomeAction.Subpage("words")),
                SettingsHomeRow(shortLabel("Dictionary", "Word Lists & Dictionaries"), SettingsHomeAction.Subpage("wordlists")),
                SettingsHomeRow(shortLabel("Feeling", "Sound & Haptics"), SettingsHomeAction.Subpage("sounds"), summary = ::feedbackSummary),
            )
        ),
        SettingsHomeSection(
            header = shortLabel("FEATURES", "TOOLS & FEATURES"),
            rows = listOf(
                SettingsHomeRow("Clipboard", SettingsHomeAction.Subpage("clipboard"), summary = ::clipboardSummary),
                SettingsHomeRow(shortLabel("Toolbar", "Toolbar & Editing Keys"), SettingsHomeAction.Subpage("tools"), summary = ::toolbarSummary),
                SettingsHomeRow("Voice Input", SettingsHomeAction.Subpage("dictation"), summary = ::dictationSummary),
                SettingsHomeRow("Translate", SettingsHomeAction.Subpage("translate"), summary = ::translateSummary),
                // Writing Tools is the AI feature; it is named after what it is now (v7.61).
                SettingsHomeRow(shortLabel("BM Keyboard AI", "Writing Tools"), SettingsHomeAction.Subpage("writing"), summary = ::writingSummary),
            )
        ),
        SettingsHomeSection(
            header = shortLabel("PRIVACY", "PRIVACY & DATA"),
            rows = listOf(
                SettingsHomeRow(shortLabel("Incognito", "Incognito Mode"), SettingsHomeAction.ReadOnly, toggleKey = "incognitoMode"),
                SettingsHomeRow("Data & Backup", SettingsHomeAction.Subpage("data"), summary = { null }),
                // The full policy, read from assets/legal/privacy-policy.md (BMKLegalDocs).
                SettingsHomeRow(shortLabel("Privacy", "Privacy Policy"), SettingsHomeAction.Subpage(BMKLegalDocs.PRIVACY)),
                // Licences and the reset live here now (v7.61): both are statements about the
                // whole app, and neither belongs under About.
                SettingsHomeRow("Licences", SettingsHomeAction.Subpage(BMKLegalDocs.LICENSES)),
                SettingsHomeRow("Reset All Settings", SettingsHomeAction.ResetAll),
            )
        ),
        SettingsHomeSection(
            header = tr("ABOUT"),
            rows = listOf(
                SettingsHomeRow("Software Update", SettingsHomeAction.Subpage("update"), summary = { if (it.autoUpdateEnabled) "Automatic" else null }),
                SettingsHomeRow("Credits", SettingsHomeAction.Credits),
                SettingsHomeRow(
                    "Send Feedback",
                    SettingsHomeAction.Feedback,
                    subtitle = "Tell me what is broken, or what you would like to see",
                ),
                SettingsHomeRow("Website", SettingsHomeAction.Link(WEBSITE_URL)),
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
            prefs.oneHandedMode.name == "LEFT_DOCKED" -> " · " + choiceLabel("oneHandedMode", "LEFT_DOCKED")
            prefs.oneHandedMode.name == "RIGHT_DOCKED" -> " · " + choiceLabel("oneHandedMode", "RIGHT_DOCKED")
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
        else -> TranslateLanguages.targetLabel(prefs.translationTargetLang)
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
            SettingsGroupSpec("CORRECTIONS", listOf("autocorrectEnabled", "autoCapitalizationEnabled", "predictiveTextEnabled", "spellCheckEnabled")),
            SettingsGroupSpec("SPACE BAR & GESTURES", listOf(
                "gestureTypingEnabled", "showGlideTrail", "doubleSpacePeriodEnabled", "spacebarTrackpadEnabled",
                "spaceSwipeCursor", "swipeUndoRedo", "swipeToDeleteWords", "dragSelectedText"
            )),
            // The three key-editing entries that used to sit here (keyRemap, customLongPress,
            // customHints) are gone: all three opened the same Customize Keys screen the home row
            // opens, and two of them were even titled "Customize Keys" (v7.53).
            SettingsGroupSpec("KEYS & POPUPS", listOf(
                "webKeys", "symbolHints", "popupOrder", "spaceBarText", "customSymbols"
            )),
            SettingsGroupSpec("TIMING", listOf("longPressDelayMs")),
        )
        "languages" -> listOf(
            SettingsGroupSpec("KEYBOARDS", listOf("activeLanguage", "enabledLanguages", "multilingualTyping")),
            SettingsGroupSpec("LAYOUT", listOf(
                "showNumberRow", "showCommaKey", "showPeriodKey", "arabicIndicDigits", "gboardSymbols",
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
            SettingsGroupSpec("TOOLBAR", listOf("toolsButtonInBar", "resizeHandle")),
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
