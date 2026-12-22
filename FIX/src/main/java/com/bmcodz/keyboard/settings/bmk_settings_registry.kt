/*
 * BMKeyboard - Settings Registry
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings
import com.bmcodz.keyboard.i18n.tr

// The category groups related settings into one section on the Settings screen.
enum class SettingCategory(val title: String) {
    APPEARANCE("Appearance"),
    KEYBOARD("Keyboard"),
    SOUNDS_HAPTICS("Sounds & Haptics"),
    TYPING("Typing"),
    LANGUAGES("Languages"),
    CLIPBOARD("Clipboard"),
    TOOLS("Tools"),
    TRANSLATE("Translate"),
    DICTATION("Dictation"),
    WRITING_TOOLS("Writing Tools"),
    EMOJI("Emoji & Stickers"),
    SOFTWARE_UPDATE("Software Update"),
    ABOUT("About"),
    DATA("Data")
}

// The kind of UI control a setting uses.
sealed class SettingType {
    /** A boolean toggle (Switch). */
    object Toggle : SettingType()
    /** A slider from min..max with a value formatter. */
    data class Slider(val min: Float, val max: Float, val default: Float, val step: Float = 1f, val unit: String = "") : SettingType()
    /** A choice from a list of options (BMKActionSheet). */
    data class Choice(val keys: List<String>) : SettingType()
    /** An action that opens a dialog, sheet, or sub-screen. */
    object Action : SettingType()
}

// One setting's metadata.
data class SettingSpec(
    /** Matches the KeyboardPreferences property name, e.g. "soundEnabled". */
    val key: String,
    /** Short iOS-style title, e.g. "Sound". */
    val title: String,
    /** Optional short subtitle, e.g. "Keystroke sounds". Null for clean look. */
    val subtitle: String? = null,
    val category: SettingCategory,
    val type: SettingType,
    /** Optional icon name (a drawable name like "ic_sound"). Null for no icon. */
    val icon: String? = null,
    /** True if this is an advanced/rare setting shown only in a sub-screen. */
    val advanced: Boolean = false
)

object SettingsRegistry {
    /** Every setting in KeyboardPreferences, grouped by category. */
    val ALL: List<SettingSpec> = listOf(
        // APPEARANCE
        SettingSpec("themeMode", "Theme", null, SettingCategory.APPEARANCE, SettingType.Choice(choiceOptions("themeMode"))),
        SettingSpec("keyPopupsEnabled", "Character Preview", "Show the enlarged letter above your finger", SettingCategory.APPEARANCE, SettingType.Toggle),
        SettingSpec("blueAccents", "Blue Accents", "Classic iOS blue for the action key, Translate, Writing Tools and the swipe trail, instead of graphite", SettingCategory.APPEARANCE, SettingType.Toggle),
        SettingSpec("originalKeySize", "Original Key Size", "Keys as in 1.5.6: a little narrower and taller, with more space between them", SettingCategory.APPEARANCE, SettingType.Toggle),
        SettingSpec("activeStoreThemeId", "Active Theme", null, SettingCategory.APPEARANCE, SettingType.Action),
        SettingSpec("backgroundDim", "Picture Dimming", null, SettingCategory.APPEARANCE, SettingType.Slider(0f, 80f, 25f)),
        SettingSpec("keyLabelScale", "Key Label Size", "How large the letters on the keys are drawn. A downloaded font starts a little smaller, since it reads larger at the same size", SettingCategory.APPEARANCE, SettingType.Slider(70f, 130f, 100f, 1f, "%")),
        SettingSpec("customBackgroundEnabled", "Custom Background", "Use your own photo behind the keys", SettingCategory.APPEARANCE, SettingType.Toggle),
        // KEYBOARD
        SettingSpec("keyboardHeightFactor", "Keyboard Height", "How tall the keyboard is. The letters on the keys are sized separately, in Appearance › Key Label Size", SettingCategory.KEYBOARD, SettingType.Slider(70f, 140f, 100f, 1f, "%")),
        SettingSpec("bottomSpacingDp", "Bottom Offset", null, SettingCategory.KEYBOARD, SettingType.Slider(0f, 48f, 0f)),
        SettingSpec("spaceBelowPercent", "Space Below the Keys", null, SettingCategory.KEYBOARD, SettingType.Slider(0f, 100f, 100f)),
        SettingSpec("keyboardWidthPercent", "Keyboard Width", null, SettingCategory.KEYBOARD, SettingType.Slider(50f, 100f, 100f)),
        SettingSpec("keyboardHorizontalBias", "Horizontal Position", null, SettingCategory.KEYBOARD, SettingType.Slider(-100f, 100f, 0f)),
        SettingSpec("landscapeHeightFactor", "Landscape Height", "A separate height while the phone is sideways. Left at its first stop it follows Keyboard Height", SettingCategory.KEYBOARD, SettingType.Slider(45f, 140f, 45f, 1f, "%")),
        SettingSpec("sidePaddingDp", "Side Padding", null, SettingCategory.KEYBOARD, SettingType.Slider(0f, 60f, 0f)),
        SettingSpec("landscapeSidePaddingDp", "Landscape Side Padding", null, SettingCategory.KEYBOARD, SettingType.Slider(-10f, 160f, -1f)),
        SettingSpec("floatingKeyboard", "Floating Keyboard", "A smaller keyboard you can drag anywhere by its handle, like on iPad. Also in the keyboard menu (hold 🌐 or 😀). The glass is frosted instead of blurred while it floats.", SettingCategory.KEYBOARD, SettingType.Toggle),
        SettingSpec("floatingWidthPercent", "Floating Width", null, SettingCategory.KEYBOARD, SettingType.Slider(55f, 100f, 92f)),
        SettingSpec("oneHandedMode", "One-Handed Keyboard", null, SettingCategory.KEYBOARD, SettingType.Choice(choiceOptions("oneHandedMode"))),
        SettingSpec("splitKeyboard", "Split Keyboard", "On foldables and tablets, splits the keys toward your thumbs. Also in the keyboard's ⋯ menu.", SettingCategory.KEYBOARD, SettingType.Toggle),
        // SOUNDS_HAPTICS
        SettingSpec("soundEnabled", "Keystroke Sounds", null, SettingCategory.SOUNDS_HAPTICS, SettingType.Toggle),
        SettingSpec("soundVolume", "Sound Volume", null, SettingCategory.SOUNDS_HAPTICS, SettingType.Slider(10f, 100f, 75f, 1f, "%")),
        SettingSpec("hapticsEnabled", "Haptic Feedback", "Apple Taptic Engine micro-click replication", SettingCategory.SOUNDS_HAPTICS, SettingType.Toggle),
        SettingSpec("hapticsIntensity", "Haptic Intensity", null, SettingCategory.SOUNDS_HAPTICS, SettingType.Slider(10f, 100f, 65f, 1f, "%")),
        SettingSpec("hapticCustomMs", "Pulse Length", null, SettingCategory.SOUNDS_HAPTICS, SettingType.Slider(4f, 60f, 14f, 1f, " ms")),
        SettingSpec("soundPack", "Sound", null, SettingCategory.SOUNDS_HAPTICS, SettingType.Choice(choiceOptions("soundPack"))),
        SettingSpec("hapticPattern", "Vibration Pattern", null, SettingCategory.SOUNDS_HAPTICS, SettingType.Choice(choiceOptions("hapticPattern"))),
        // TYPING
        SettingSpec("autocorrectEnabled", "Auto-Correction", "Automatically corrects typos using offline dictionary", SettingCategory.TYPING, SettingType.Toggle),
        SettingSpec("autoCapitalizationEnabled", "Auto-Capitalization", "Capitalize the first word of each sentence", SettingCategory.TYPING, SettingType.Toggle),
        SettingSpec("predictiveTextEnabled", "Predictive Text Bar", "Show 3-column iOS suggestion strip", SettingCategory.TYPING, SettingType.Toggle),
        SettingSpec("gestureTypingEnabled", "Glide / Gesture Typing", "Continuous swipe gestures across letters", SettingCategory.TYPING, SettingType.Toggle),
        SettingSpec("doubleSpacePeriodEnabled", "Double-Tap Space for Period", null, SettingCategory.TYPING, SettingType.Toggle),
        SettingSpec("spacebarTrackpadEnabled", "Spacebar Cursor Trackpad", "Hold spacebar and drag to smoothly move cursor", SettingCategory.TYPING, SettingType.Toggle),
        SettingSpec("showGlideTrail", "Show Swipe Trail", "Draw a line behind your finger while you glide", SettingCategory.TYPING, SettingType.Toggle),
        SettingSpec("longPressDelayMs", "Long-Press Delay", null, SettingCategory.TYPING, SettingType.Slider(100f, 900f, 450f, 25f, " ms")),
        SettingSpec("swipeToDeleteWords", "Swipe Left on ⌫ to Delete Words", "Drag left from delete to select whole words, let go to delete them", SettingCategory.TYPING, SettingType.Toggle),
        SettingSpec("spaceSwipeCursor", "Swipe Space Bar to Move Cursor", "Slide along the space bar to move the cursor without holding first", SettingCategory.TYPING, SettingType.Toggle),
        SettingSpec("swipeUndoRedo", "Swipe to Undo and Redo", "Swipe left across the prediction bar to undo, right to redo", SettingCategory.TYPING, SettingType.Toggle),
        SettingSpec("dragSelectedText", "Drag Selected Text", "With text selected, hold the space bar and slide to move it (no copy or cut). Rest a second finger to select", SettingCategory.TYPING, SettingType.Toggle),
        SettingSpec("webKeys", "Link & Email Keys", "Address fields get / and . next to the space bar, email fields @ and . (like iOS). Hold . for .com, .org, .net…", SettingCategory.TYPING, SettingType.Toggle),
        SettingSpec("symbolHints", "Symbol Hints", "Small symbols on the letter keys; hold a key for its symbol (Gboard style)", SettingCategory.TYPING, SettingType.Toggle),
        SettingSpec("popupOrder", "Popup Order", "What comes first when you hold a key. Set a key's own hint in Customize Keys", SettingCategory.TYPING, SettingType.Choice(choiceOptions("popupOrder"))),
        SettingSpec("spaceBarText", "Space Bar Text", "Your own word on the space bar (empty like iOS)", SettingCategory.TYPING, SettingType.Action),
        SettingSpec("customSymbols", "Your Symbols", "An extra row of your own symbols on the #+= page", SettingCategory.TYPING, SettingType.Action),
        SettingSpec("keyRemap", "Remap Keys", "Make any letter key type something else: open Customize Keys and pick a key", SettingCategory.TYPING, SettingType.Action, advanced = true),
        SettingSpec("customLongPress", "Customize Keys", "Keys remapped to type something else: key id to extra characters", SettingCategory.TYPING, SettingType.Action, advanced = true),
        SettingSpec("customHints", "Customize Keys", "Key id to the one character shown and typed on hold", SettingCategory.TYPING, SettingType.Action, advanced = true),
        // LANGUAGES
        SettingSpec("activeLanguage", "App Language", null, SettingCategory.LANGUAGES, SettingType.Action),
        SettingSpec("enabledLanguages", "Keyboards", "Add more than one to get the globe key", SettingCategory.LANGUAGES, SettingType.Action),
        SettingSpec("showNumberRow", "Dedicated Number Row", "Display 5th row with numbers 1-0 above QWERTY", SettingCategory.LANGUAGES, SettingType.Toggle),
        SettingSpec("showCommaKey", "Comma Key (,) Near Spacebar", "Place a comma key left of the spacebar", SettingCategory.LANGUAGES, SettingType.Toggle),
        SettingSpec("showPeriodKey", "Period Key (.) Near Spacebar", "Place full-stop key next to spacebar", SettingCategory.LANGUAGES, SettingType.Toggle),
        SettingSpec("arabicIndicDigits", "Arabic-Indic Digits", "Arabic keyboards show ١٢٣ on the number keys. On: they type ١٢٣ too (off: 123)", SettingCategory.LANGUAGES, SettingType.Toggle),
        SettingSpec("gboardSymbols", "Gboard-Style Symbols", "Number and symbol pages laid out like Gboard instead of iOS", SettingCategory.LANGUAGES, SettingType.Toggle),
        SettingSpec("keysBelowKeyboard", "Keys Below the Keyboard", "Globe, emoji and mic under the keys like iOS. Off: they move into the bottom row and the space below goes away", SettingCategory.LANGUAGES, SettingType.Toggle),
        SettingSpec("toolsKey", "Tools Key (⋮)", "One ⋮ key instead of the globe, emoji and mic in the bottom row. Tap it for a small bar with every tool", SettingCategory.LANGUAGES, SettingType.Toggle),
        SettingSpec("emojiKeyInRow", "Emoji Key in Keyboard", "Next to 123 in the bottom row instead of below the keys", SettingCategory.LANGUAGES, SettingType.Toggle),
        SettingSpec("showMicKey", "Microphone Key", "Show the dictation key below the keys", SettingCategory.LANGUAGES, SettingType.Toggle),
        SettingSpec("multilingualTyping", "Multilingual Typing", "Type in any of your keyboards' languages without switching", SettingCategory.LANGUAGES, SettingType.Toggle),
        // CLIPBOARD
        SettingSpec("clipboardHistoryEnabled", "Clipboard History", "Save recent clips with pin and delete options", SettingCategory.CLIPBOARD, SettingType.Toggle),
        SettingSpec("clipboardAutoSuggest", "Suggest Recent Clipboard in Strip", null, SettingCategory.CLIPBOARD, SettingType.Toggle),
        SettingSpec("clipboardExpiryMinutes", "Delete Old Clipboard Items", "Pinned items always stay", SettingCategory.CLIPBOARD, SettingType.Choice(choiceOptions("clipboardExpiryMinutes"))),
        SettingSpec("showClipboardButton", "Clipboard Button", "Opens your history from the prediction bar", SettingCategory.CLIPBOARD, SettingType.Toggle),
        // TOOLS
        SettingSpec("toolbarTools", "Toolbar Tools", "Pick and order the ⋮ bar's tools: cut, copy, paste, select, arrows, word and page jumps, undo, autocorrect and more", SettingCategory.TOOLS, SettingType.Action),
        SettingSpec("toolsButtonInBar", "Tools Icon in the Prediction Bar", "The tools icon takes the clipboard's place in the prediction bar and opens the tools panel in that row; the clipboard moves inside the panel", SettingCategory.TOOLS, SettingType.Toggle),
        SettingSpec("resizeHandle", "Resize Handle", "A thin grabber at the top edge of the keyboard: drag it up or down to change the height. It writes the same height as the slider in Size & Position", SettingCategory.TOOLS, SettingType.Toggle),
        SettingSpec("toolsPanelStayOpen", "Keep the Tools Panel Open", "After you pick a tool the panel stays open until you close it. Off: it closes and the suggestions come back", SettingCategory.TOOLS, SettingType.Toggle),
        // TRANSLATE
        SettingSpec("translationEnabled", "Translate in Keyboard", "Hold 🌐 or 😀 and choose Translate. Runs on your phone: each language downloads once (about 30 MB), then works offline", SettingCategory.TRANSLATE, SettingType.Toggle),
        SettingSpec("translationTargetLang", "Translate To", null, SettingCategory.TRANSLATE, SettingType.Action),
        SettingSpec("translationSourceLang", "Translate From", null, SettingCategory.TRANSLATE, SettingType.Action),
        SettingSpec("translateKey", "Translate Button", "Replace the mic key with a Translate key", SettingCategory.TRANSLATE, SettingType.Toggle),
        // DICTATION
        SettingSpec("dictationEnabled", "Enable Dictation", "Shows the mic under the keys", SettingCategory.DICTATION, SettingType.Toggle),
        SettingSpec("dictationEngine", "Engine", null, SettingCategory.DICTATION, SettingType.Choice(choiceOptions("dictationEngine"))),
        SettingSpec("voskHighAccuracy", "High-Accuracy Model", "128 MB instead of 40 MB; better with numbers, names and fast speech, uses more memory", SettingCategory.DICTATION, SettingType.Toggle),
        SettingSpec("dictationAutoPunctuation", "Auto-Capitalization", "Capitalize the first word of each dictated sentence", SettingCategory.DICTATION, SettingType.Toggle),
        // WRITING_TOOLS
        SettingSpec("writingToolsEnabled", "Writing Tools Button", "Siri button in the prediction bar (Proofread, Rewrite, Summarize)", SettingCategory.WRITING_TOOLS, SettingType.Toggle),
        SettingSpec("geminiApiKey", "Gemini API Key", null, SettingCategory.WRITING_TOOLS, SettingType.Action),
        SettingSpec("aiProvider", "AI Service", "What Writing Tools uses. Your own works with any OpenAI-compatible server, including a model running on your computer (LM Studio, Ollama).", SettingCategory.WRITING_TOOLS, SettingType.Action),
        SettingSpec("customAiBaseUrl", "Server Address", "The address up to /v1, e.g. https://api.openai.com/v1 or http://192.168.1.20:11434/v1", SettingCategory.WRITING_TOOLS, SettingType.Action),
        SettingSpec("customAiModel", "Model", null, SettingCategory.WRITING_TOOLS, SettingType.Action),
        SettingSpec("customAiKey", "API Key", null, SettingCategory.WRITING_TOOLS, SettingType.Action),
        SettingSpec("geminiModel", "Gemini Model", null, SettingCategory.WRITING_TOOLS, SettingType.Action),
        // EMOJI & STICKERS
        SettingSpec("iosEmojiFont", "iOS Emoji in Keyboard", "Apple-style emoji in the emoji keyboard and predictions", SettingCategory.EMOJI, SettingType.Toggle),
        // SOFTWARE_UPDATE
        SettingSpec("autoUpdateEnabled", "Automatic Updates", "Check GitHub for new releases twice a day and install them", SettingCategory.SOFTWARE_UPDATE, SettingType.Toggle),
        SettingSpec("autoUpdateWifiOnly", "Download on Wi-Fi Only", "Saves mobile data (updates are ~20 MB)", SettingCategory.SOFTWARE_UPDATE, SettingType.Toggle),
        // DATA
        SettingSpec("incognitoMode", "Incognito Mode", "Learns nothing you type: no new words, no word history, no recent emoji. Also in the ⋮ toolbar", SettingCategory.DATA, SettingType.Toggle),
        SettingSpec("autoIncognito", "Private Fields Go Incognito", "Turns Incognito on by itself in apps that ask for it, like private browser tabs", SettingCategory.DATA, SettingType.Toggle)
    )

    fun byCategory(category: SettingCategory): List<SettingSpec> = ALL.filter { it.category == category }

    fun find(key: String): SettingSpec? = ALL.firstOrNull { it.key == key }

    fun search(query: String): List<SettingSpec> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return ALL
        // The list is stored in English and translated where it is drawn, so a search has to
        // look at both: what he types may be English or the language he is reading.
        return ALL.filter {
            it.title.lowercase().contains(q) || tr(it.title).lowercase().contains(q) ||
                (it.subtitle?.lowercase()?.contains(q) ?: false) ||
                (it.subtitle?.let { s2 -> tr(s2).lowercase().contains(q) } ?: false)
        }
    }
}

// ---------------------------------------------------------------- accessors

fun readBool(prefs: KeyboardPreferences, key: String): Boolean = when (key) {
    "autoUpdateEnabled" -> prefs.autoUpdateEnabled
    "autoUpdateWifiOnly" -> prefs.autoUpdateWifiOnly
    "keyPopupsEnabled" -> prefs.keyPopupsEnabled
    "soundEnabled" -> prefs.soundEnabled
    "hapticsEnabled" -> prefs.hapticsEnabled
    "autocorrectEnabled" -> prefs.autocorrectEnabled
    "autoCapitalizationEnabled" -> prefs.autoCapitalizationEnabled
    "predictiveTextEnabled" -> prefs.predictiveTextEnabled
    "arabicIndicDigits" -> prefs.arabicIndicDigits
    "gestureTypingEnabled" -> prefs.gestureTypingEnabled
    "doubleSpacePeriodEnabled" -> prefs.doubleSpacePeriodEnabled
    "spacebarTrackpadEnabled" -> prefs.spacebarTrackpadEnabled
    "clipboardHistoryEnabled" -> prefs.clipboardHistoryEnabled
    "clipboardAutoSuggest" -> prefs.clipboardAutoSuggest
    "translationEnabled" -> prefs.translationEnabled
    "translateKey" -> prefs.translateKey
    "writingToolsEnabled" -> prefs.writingToolsEnabled
    "dictationAutoPunctuation" -> prefs.dictationAutoPunctuation
    "showNumberRow" -> prefs.showNumberRow
    "multilingualTyping" -> prefs.multilingualTyping
    "keysBelowKeyboard" -> prefs.keysBelowKeyboard
    "toolsKey" -> prefs.toolsKey
    "emojiKeyInRow" -> prefs.emojiKeyInRow
    "showMicKey" -> prefs.showMicKey
    "originalKeySize" -> prefs.originalKeySize
    "blueAccents" -> prefs.blueAccents
    "showGlideTrail" -> prefs.showGlideTrail
    "swipeToDeleteWords" -> prefs.swipeToDeleteWords
    "spaceSwipeCursor" -> prefs.spaceSwipeCursor
    "swipeUndoRedo" -> prefs.swipeUndoRedo
    "dragSelectedText" -> prefs.dragSelectedText
    "webKeys" -> prefs.webKeys
    "symbolHints" -> prefs.symbolHints
    "showCommaKey" -> prefs.showCommaKey
    "showPeriodKey" -> prefs.showPeriodKey
    "gboardSymbols" -> prefs.gboardSymbols
    "splitKeyboard" -> prefs.splitKeyboard
    "floatingKeyboard" -> prefs.floatingKeyboard
    "iosEmojiFont" -> prefs.iosEmojiFont
    "dictationEnabled" -> prefs.dictationEnabled
    "voskHighAccuracy" -> prefs.voskHighAccuracy
    "incognitoMode" -> prefs.incognitoMode
    "autoIncognito" -> prefs.autoIncognito
    "toolsButtonInBar" -> prefs.toolsButtonInBar
    "resizeHandle" -> prefs.resizeHandle
    "toolsPanelStayOpen" -> prefs.toolsPanelStayOpen
    "customBackgroundEnabled" -> prefs.customBackgroundEnabled
    else -> false
}

fun writeBool(prefs: KeyboardPreferences, key: String, value: Boolean) {
    // Toggles change what the Settings previews draw (Blue Accents, key popups, original key
    // size…), so the preview is redrawn from the new value. Sliders already did this.
    com.bmcodz.keyboard.settings.ui.PreviewTick.bump()
    when (key) {
        "autoUpdateEnabled" -> {
            prefs.autoUpdateEnabled = value
            // The only feature in this app that posts a notification is the update check, so
            // this is the one moment the permission is worth asking for (v7.15).
            if (value) BMKSettingsActivity.askForUpdateNotifications?.invoke()
        }
        "autoUpdateWifiOnly" -> prefs.autoUpdateWifiOnly = value
        "keyPopupsEnabled" -> prefs.keyPopupsEnabled = value
        "soundEnabled" -> prefs.soundEnabled = value
        "hapticsEnabled" -> prefs.hapticsEnabled = value
        "autocorrectEnabled" -> prefs.autocorrectEnabled = value
        "autoCapitalizationEnabled" -> prefs.autoCapitalizationEnabled = value
        "predictiveTextEnabled" -> prefs.predictiveTextEnabled = value
        "arabicIndicDigits" -> prefs.arabicIndicDigits = value
        "gestureTypingEnabled" -> prefs.gestureTypingEnabled = value
        "doubleSpacePeriodEnabled" -> prefs.doubleSpacePeriodEnabled = value
        "spacebarTrackpadEnabled" -> prefs.spacebarTrackpadEnabled = value
        "clipboardHistoryEnabled" -> prefs.clipboardHistoryEnabled = value
        "clipboardAutoSuggest" -> prefs.clipboardAutoSuggest = value
        "translationEnabled" -> prefs.translationEnabled = value
        "translateKey" -> prefs.translateKey = value
        "writingToolsEnabled" -> prefs.writingToolsEnabled = value
        "dictationAutoPunctuation" -> prefs.dictationAutoPunctuation = value
        "showNumberRow" -> prefs.showNumberRow = value
        "multilingualTyping" -> prefs.multilingualTyping = value
        "keysBelowKeyboard" -> prefs.keysBelowKeyboard = value
        "toolsKey" -> prefs.toolsKey = value
        "emojiKeyInRow" -> prefs.emojiKeyInRow = value
        "showMicKey" -> prefs.showMicKey = value
        "originalKeySize" -> prefs.originalKeySize = value
        "blueAccents" -> prefs.blueAccents = value
        "showGlideTrail" -> prefs.showGlideTrail = value
        "swipeToDeleteWords" -> prefs.swipeToDeleteWords = value
        "spaceSwipeCursor" -> prefs.spaceSwipeCursor = value
        "swipeUndoRedo" -> prefs.swipeUndoRedo = value
        "dragSelectedText" -> prefs.dragSelectedText = value
        "webKeys" -> prefs.webKeys = value
        "symbolHints" -> prefs.symbolHints = value
        "showCommaKey" -> prefs.showCommaKey = value
        "showPeriodKey" -> prefs.showPeriodKey = value
        "gboardSymbols" -> prefs.gboardSymbols = value
        "splitKeyboard" -> prefs.splitKeyboard = value
        "floatingKeyboard" -> prefs.floatingKeyboard = value
        "iosEmojiFont" -> prefs.iosEmojiFont = value
        "dictationEnabled" -> prefs.dictationEnabled = value
        "voskHighAccuracy" -> prefs.voskHighAccuracy = value
        "incognitoMode" -> prefs.incognitoMode = value
        "autoIncognito" -> prefs.autoIncognito = value
        "toolsButtonInBar" -> prefs.toolsButtonInBar = value
        "resizeHandle" -> prefs.resizeHandle = value
        "toolsPanelStayOpen" -> prefs.toolsPanelStayOpen = value
    }
}

fun readInt(prefs: KeyboardPreferences, key: String): Int = when (key) {
    "soundVolume" -> prefs.soundVolume
    "hapticsIntensity" -> prefs.hapticsIntensity
    "hapticCustomMs" -> prefs.hapticCustomMs
    "bottomSpacingDp" -> prefs.bottomSpacingDp
    "spaceBelowPercent" -> prefs.spaceBelowPercent
    "keyboardWidthPercent" -> prefs.keyboardWidthPercent
    "keyboardHorizontalBias" -> prefs.keyboardHorizontalBias
    "floatingWidthPercent" -> prefs.floatingWidthPercent
    "floatingBottomDp" -> prefs.floatingBottomDp
    "longPressDelayMs" -> prefs.longPressDelayMs
    "sidePaddingDp" -> prefs.sidePaddingDp
    "landscapeSidePaddingDp" -> prefs.landscapeSidePaddingDp
    "backgroundDim" -> prefs.backgroundDim
    "clipboardExpiryMinutes" -> prefs.clipboardExpiryMinutes
    else -> 0
}

fun writeInt(prefs: KeyboardPreferences, key: String, value: Int) {
    when (key) {
        "soundVolume" -> prefs.soundVolume = value
        "hapticsIntensity" -> prefs.hapticsIntensity = value
        "hapticCustomMs" -> prefs.hapticCustomMs = value
        "bottomSpacingDp" -> prefs.bottomSpacingDp = value
        "spaceBelowPercent" -> prefs.spaceBelowPercent = value
        "keyboardWidthPercent" -> prefs.keyboardWidthPercent = value
        "keyboardHorizontalBias" -> prefs.keyboardHorizontalBias = value
        "floatingWidthPercent" -> prefs.floatingWidthPercent = value
        "floatingBottomDp" -> prefs.floatingBottomDp = value
        "longPressDelayMs" -> prefs.longPressDelayMs = value
        "sidePaddingDp" -> prefs.sidePaddingDp = value
        "landscapeSidePaddingDp" -> prefs.landscapeSidePaddingDp = value
        "backgroundDim" -> prefs.backgroundDim = value
        "clipboardExpiryMinutes" -> prefs.clipboardExpiryMinutes = value
    }
}

fun readFloat(prefs: KeyboardPreferences, key: String): Float = when (key) {
    "keyboardHeightFactor" -> prefs.keyboardHeightFactor
    "floatingX" -> prefs.floatingX
    "landscapeHeightFactor" -> prefs.landscapeHeightFactor
    else -> 0f
}

fun writeFloat(prefs: KeyboardPreferences, key: String, value: Float) {
    when (key) {
        "keyboardHeightFactor" -> prefs.keyboardHeightFactor = value
        "floatingX" -> prefs.floatingX = value
        "landscapeHeightFactor" -> prefs.landscapeHeightFactor = value
    }
}

fun readString(prefs: KeyboardPreferences, key: String): String? = when (key) {
    "lastKnownLatestVersion" -> prefs.lastKnownLatestVersion
    "translationTargetLang" -> prefs.translationTargetLang
    "translationSourceLang" -> prefs.translationSourceLang
    "appLanguage" -> prefs.appLanguage
    "customAiBaseUrl" -> prefs.customAiBaseUrl
    "customAiModel" -> prefs.customAiModel
    "customAiKey" -> prefs.customAiKey
    "geminiApiKey" -> prefs.geminiApiKey
    "geminiModel" -> prefs.geminiModel
    "soundPack" -> prefs.soundPack
    "hapticPattern" -> prefs.hapticPattern
    "keyPressAnimation" -> prefs.keyPressAnimation
    "animationSpeed" -> prefs.animationSpeed
    "keyFont" -> prefs.keyFont
    "customSymbols" -> prefs.customSymbols
    "aiPreset" -> prefs.aiPreset
    "setupV160" -> prefs.setupV160
    "activeStoreThemeId" -> prefs.activeStoreThemeId
    else -> null
}

fun writeString(prefs: KeyboardPreferences, key: String, value: String) {
    when (key) {
        "lastKnownLatestVersion" -> prefs.lastKnownLatestVersion = value
        "translationTargetLang" -> prefs.translationTargetLang = value
        "translationSourceLang" -> prefs.translationSourceLang = value
        "appLanguage" -> prefs.appLanguage = value
        "customAiBaseUrl" -> prefs.customAiBaseUrl = value
        "customAiModel" -> prefs.customAiModel = value
        "customAiKey" -> prefs.customAiKey = value
        "geminiApiKey" -> prefs.geminiApiKey = value
        "geminiModel" -> prefs.geminiModel = value
        "soundPack" -> prefs.soundPack = value
        "hapticPattern" -> prefs.hapticPattern = value
        "keyPressAnimation" -> prefs.keyPressAnimation = value
        "animationSpeed" -> prefs.animationSpeed = value
        "keyFont" -> prefs.keyFont = value
        "customSymbols" -> prefs.customSymbols = value
        "aiPreset" -> prefs.aiPreset = value
        "setupV160" -> prefs.setupV160 = value
        "activeStoreThemeId" -> prefs.activeStoreThemeId = value
    }
}

fun readLong(prefs: KeyboardPreferences, key: String): Long =
    if (key == "lastUpdateCheckAt") prefs.lastUpdateCheckAt else 0L

fun writeLong(prefs: KeyboardPreferences, key: String, value: Long) {
    if (key == "lastUpdateCheckAt") prefs.lastUpdateCheckAt = value
}

/**
 * The stable key behind each choice option. These never change with the app language: what gets
 * saved in preferences is one of these keys, and [choiceLabel] is the only place a key turns into
 * words. Adding a language never touches a saved value again.
 */
private val CHOICE_KEYS: Map<String, List<String>> by lazy {
    mapOf(
        "themeMode" to listOf("SYSTEM", "LIGHT", "DARK", "STORE"),
        "oneHandedMode" to listOf("NORMAL", "LEFT_DOCKED", "RIGHT_DOCKED"),
        "soundPack" to listOf("ios", "soft", "typewriter", "mechanical", "bubble"),
        "hapticPattern" to listOf("ios", "crisp", "soft", "strong", "double", "custom"),
        "popupOrder" to listOf("hint", "accents", "mine"),
        "dictationEngine" to listOf("AUTO", "OFFLINE", "GOOGLE"),
        "clipboardExpiryMinutes" to listOf("0", "5", "15", "60", "1440", "10080"),
    )
}

/** The options of a choice setting, as keys. */
fun choiceOptions(key: String): List<String> = CHOICE_KEYS[key] ?: emptyList()

/** The English wording of one option. Only ever used to look up a translation, never saved. */
private fun choiceText(key: String, optionKey: String): String = when (key) {
    "themeMode" -> when (optionKey) {
        "SYSTEM" -> "Match System"; "LIGHT" -> "iOS Light"; "DARK" -> "iOS Dark"; "STORE" -> "Custom Theme"
        else -> optionKey
    }
    "oneHandedMode" -> when (optionKey) {
        "NORMAL" -> "Off"; "LEFT_DOCKED" -> "Left"; "RIGHT_DOCKED" -> "Right"
        else -> optionKey
    }
    "dictationEngine" -> when (optionKey) {
        "AUTO" -> "Automatic (offline model if downloaded, else Google)"
        "OFFLINE" -> "Offline (Vosk, private, no internet)"
        "GOOGLE" -> "Google speech service"
        else -> optionKey
    }
    "soundPack" -> when (optionKey) {
        "ios" -> "iOS"; "soft" -> "Soft"; "typewriter" -> "Typewriter"; "mechanical" -> "Mechanical"; "bubble" -> "Bubble"
        else -> optionKey
    }
    "hapticPattern" -> when (optionKey) {
        "ios" -> "iOS Tick"; "crisp" -> "Crisp"; "soft" -> "Soft"; "strong" -> "Strong"; "double" -> "Double Tap"; "custom" -> "Custom"
        else -> optionKey
    }
    "popupOrder" -> when (optionKey) {
        "hint" -> "Hint First"; "accents" -> "Accents First"; "mine" -> "Yours First"
        else -> optionKey
    }
    "clipboardExpiryMinutes" -> when (optionKey) {
        "0" -> "Never"; "5" -> "After 5 Minutes"; "15" -> "After 15 Minutes"
        "60" -> "After 1 Hour"; "1440" -> "After 1 Day"; "10080" -> "After 1 Week"
        else -> optionKey
    }
    else -> optionKey
}

/** What one option reads as in the app language. */
fun choiceLabel(key: String, optionKey: String): String = tr(choiceText(key, optionKey))

/**
 * The key behind a value already sitting in preferences. Builds before this one saved the English
 * label (and, for the theme, the older internal name), so those map to the key here. A value that
 * matches nothing is handed back untouched: it keeps showing as itself instead of being reset.
 */
fun choiceKey(key: String, stored: String): String {
    val raw = stored.trim()
    if (raw.isEmpty()) return raw
    val options = choiceOptions(key)
    if (options.any { it == raw }) return raw
    options.firstOrNull { it.equals(raw, ignoreCase = true) || choiceText(key, it) == raw }?.let { return it }
    options.firstOrNull { choiceLabel(key, it) == raw }?.let { return it }
    return raw
}

fun readChoice(prefs: KeyboardPreferences, key: String): String? = when (key) {
    "themeMode" -> prefs.themeMode.name
    "oneHandedMode" -> prefs.oneHandedMode.name
    "dictationEngine" -> prefs.dictationEngine.name
    "activeLanguage" -> prefs.activeLanguage.name
    "enabledLanguages" -> prefs.enabledLanguages.joinToString(",") { it.name }
    "toolbarTools" -> prefs.toolbarTools.joinToString(",")
    "popupOrder" -> prefs.popupOrder
    "clipboardExpiryMinutes" -> prefs.clipboardExpiryMinutes.toString()
    else -> readString(prefs, key)
}

fun writeChoice(prefs: KeyboardPreferences, key: String, value: String) {
    when (key) {
        "themeMode" -> prefs.themeMode = com.bmcodz.keyboard.theme.ThemeMode.valueOf(value)
        "oneHandedMode" -> prefs.oneHandedMode = com.bmcodz.keyboard.layout.OneHandedMode.valueOf(value)
        "dictationEngine" -> prefs.dictationEngine = com.bmcodz.keyboard.dictation.VoiceDictationEngine.Engine.valueOf(value)
        "activeLanguage" -> prefs.activeLanguage = com.bmcodz.keyboard.layout.LanguageLayout.valueOf(value)
        "enabledLanguages" -> prefs.enabledLanguages = value.split(",")
            .mapNotNull { name -> com.bmcodz.keyboard.layout.LanguageLayout.entries.firstOrNull { it.name == name } }
        "toolbarTools" -> prefs.toolbarTools = value.split(",")
        "popupOrder" -> prefs.popupOrder = value
        "clipboardExpiryMinutes" -> prefs.clipboardExpiryMinutes = value.toIntOrNull() ?: prefs.clipboardExpiryMinutes
        else -> {
            val s = readString(prefs, key)
            if (s != null) writeString(prefs, key, value)
        }
    }
}

fun readSlider(prefs: KeyboardPreferences, key: String): Float? = when (key) {
    "bottomSpacingDp" -> prefs.bottomSpacingDp.toFloat()
    "spaceBelowPercent" -> prefs.spaceBelowPercent.toFloat()
    "keyboardWidthPercent" -> prefs.keyboardWidthPercent.toFloat()
    "keyboardHorizontalBias" -> prefs.keyboardHorizontalBias.toFloat()
    "sidePaddingDp" -> prefs.sidePaddingDp.toFloat()
    "landscapeSidePaddingDp" -> prefs.landscapeSidePaddingDp.toFloat()
    "floatingWidthPercent" -> prefs.floatingWidthPercent.toFloat()
    "longPressDelayMs" -> prefs.longPressDelayMs.toFloat()
    "hapticCustomMs" -> prefs.hapticCustomMs.toFloat()
    "backgroundDim" -> prefs.backgroundDim.toFloat()
    "keyLabelScale" -> prefs.keyLabelScale.toFloat()
    // The two height factors are stored as multipliers (1.0 = stock) while their sliders work
    // in percent, which is what the row shows and what a drag produces.
    "keyboardHeightFactor" -> prefs.keyboardHeightFactor * 100f
    "floatingX" -> prefs.floatingX
    // 0 means "follow Keyboard Height"; the slider shows that as its first stop.
    "landscapeHeightFactor" -> if (prefs.landscapeHeightFactor <= 0f) 45f else prefs.landscapeHeightFactor * 100f
    else -> null
}

fun writeSlider(prefs: KeyboardPreferences, key: String, value: Float) {
    when (key) {
        "bottomSpacingDp" -> prefs.bottomSpacingDp = value.toInt()
        "spaceBelowPercent" -> prefs.spaceBelowPercent = value.toInt()
        "keyboardWidthPercent" -> prefs.keyboardWidthPercent = value.toInt()
        "keyboardHorizontalBias" -> prefs.keyboardHorizontalBias = value.toInt()
        "sidePaddingDp" -> prefs.sidePaddingDp = value.toInt()
        "landscapeSidePaddingDp" -> prefs.landscapeSidePaddingDp = value.toInt()
        "floatingWidthPercent" -> prefs.floatingWidthPercent = value.toInt()
        "longPressDelayMs" -> prefs.longPressDelayMs = value.toInt()
        "hapticCustomMs" -> prefs.hapticCustomMs = value.toInt()
        "backgroundDim" -> prefs.backgroundDim = value.toInt()
        "keyLabelScale" -> {
            // Moved by hand: from now on no font or pack may change it on its own.
            prefs.keyLabelScale = value.toInt()
            prefs.keyLabelScaleSet = true
        }
        // Percent in, multiplier out. The preference clamps, so a stray 140 cannot stick.
        "keyboardHeightFactor" -> prefs.keyboardHeightFactor = value / 100f
        "floatingX" -> prefs.floatingX = value
        // Below the halfway mark the landscape slider means "same as portrait", stored as 0.
        "landscapeHeightFactor" -> prefs.landscapeHeightFactor = if (value < 50f) 0f else value / 100f
    }
}

// ---------------------------------------------------------------- navigation

/** Route for Action specs: what sub-screen / dialog the UI should open. */
fun navigateFor(prefs: KeyboardPreferences, spec: SettingSpec): String? {
    return when (spec.key) {
        "keyRemap", "customLongPress", "customHints" -> "customizeKeys"
        "geminiApiKey", "customAiBaseUrl", "customAiModel", "customAiKey", "aiProvider" -> "writingTools"
        "activeStoreThemeId" -> "store"
        "themeMode" -> "theme"
        "appLanguage" -> "appLanguage"
        "enabledLanguages" -> "keyboards"
        "toolbarTools" -> "toolbar"
        "translationTargetLang" -> "translateTo"
        "translationSourceLang" -> "translateFrom"
        "dictationEngine" -> "dictationEngine"
        "spaceBarText" -> "spaceBarText"
        "customSymbols" -> "customSymbols"
        else -> null
    }
}
