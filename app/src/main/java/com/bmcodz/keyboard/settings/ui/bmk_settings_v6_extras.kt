/*
 * BMKeyboard - Settings v6 subpage extras
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 *
 * The parts of each subpage that are not a plain registry row: motion and key font,
 * layout tools and word lists, text replacement, setup links and backups, the real update
 * check, and clearing the clipboard. Everything here calls code that already ships in the
 * app (CustomFonts, DownloadedPacks, LayoutEditorSheet, WordListsSection,
 * TextReplacementManager, ShareSetup, FullBackup, AppUpdateChecker, ClipboardDatabase).
 *
 * Each sheet is hosted in a Dialog so it covers the whole screen no matter where in the
 * scrolling page it was opened from.
 */

package com.bmcodz.keyboard.settings.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.bmcodz.keyboard.clipboard.ClipboardDatabase
import com.bmcodz.keyboard.dictionary.TextReplacementManager
import com.bmcodz.keyboard.dictionary.UserDictionaryDb
import com.bmcodz.keyboard.i18n.tr
import com.bmcodz.keyboard.settings.AppUpdateChecker
import com.bmcodz.keyboard.settings.CustomFonts
import com.bmcodz.keyboard.settings.DownloadedPacks
import com.bmcodz.keyboard.settings.FullBackup
import com.bmcodz.keyboard.settings.KeyboardPreferences
import com.bmcodz.keyboard.settings.ShareSetup
import com.bmcodz.keyboard.theme.AppearanceConfig
import com.bmcodz.keyboard.theme.AppearanceStore
import com.bmcodz.keyboard.view.Motion

/**
 * Everything a subpage shows below its grouped registry rows. [id] is the route the home
 * used, so a page with no extras costs nothing.
 */
@Composable
fun BMKSettingsV6Extras(
    id: String,
    prefs: KeyboardPreferences,
    dark: Boolean,
    appearance: AppearanceConfig,
    onAppearanceChange: (AppearanceConfig) -> Unit,
    onOpenSheet: (BMKActionSheetSpec) -> Unit,
    onOpenAlert: (BMKAlertSpec) -> Unit,
    onOpenStore: () -> Unit = {},
) {
    // Full-screen sheets (colour editor, toolbar editor, custom layouts) are hosted here:
    // they are drawn over the whole Settings window, not inside the scrolling page.
    var overlay by remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
    val dialogs = remember(onOpenSheet, onOpenAlert) {
        SettingsDialogs(onOpenSheet, onOpenAlert, overlay = { content -> overlay = content })
    }
    when (id) {
        "sounds" -> MotionAndFontExtras(prefs, dark, onOpenSheet, onOpenAlert, onOpenStore)
        "languages" -> LayoutToolsExtras(prefs, dark, dialogs)
        "wordlists" -> WordListsExtras(prefs, dark, dialogs)
        "diagnostics" -> DiagnosticsExtras(prefs, dark, dialogs)
        "appearance" -> ColourEditorExtras(prefs, dark, appearance, onAppearanceChange, dialogs)
        "tools" -> ToolbarSection(prefs, dialogs)
        "data" -> DataExtras(dark, onAppearanceChange, onOpenAlert)
        "update" -> UpdateExtras(dark, onOpenAlert)
        "clipboard" -> ClipboardExtras(dark, onOpenAlert)
        else -> Unit
    }
    overlay?.let { content ->
        Dialog(onDismissRequest = { overlay = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            content()
        }
    }
}

// ------------------------------------------------------------------ appearance: colour editor

@Composable
private fun ColourEditorExtras(
    prefs: KeyboardPreferences,
    dark: Boolean,
    appearance: AppearanceConfig,
    onAppearanceChange: (AppearanceConfig) -> Unit,
    dialogs: SettingsDialogs,
) {
    V7SectionHeader("Colours", dark)
    V7Card {
        V7ActionRow(
            title = tr("Colour Editor"),
            subtitle = tr("Keys, background and panels"),
            onClick = { dialogs.overlay { ColorEditorSheet(prefs, appearance, onAppearanceChange) { dialogs.close() } } },
            showDivider = false,
        )
    }
}

// ------------------------------------------------------------------ sound: motion & key font

@Composable
private fun MotionAndFontExtras(
    prefs: KeyboardPreferences,
    dark: Boolean,
    onOpenSheet: (BMKActionSheetSpec) -> Unit,
    onOpenAlert: (BMKAlertSpec) -> Unit,
    onOpenStore: () -> Unit,
) {
    val context = LocalContext.current
    var fontChoice by remember { mutableStateOf(prefs.keyFont) }
    var animationChoice by remember { mutableStateOf(prefs.keyPressAnimation) }
    var speedChoice by remember { mutableStateOf(prefs.animationSpeed) }
    var showFontSheet by remember { mutableStateOf(false) }
    var fontsTick by remember { mutableIntStateOf(0) }

    val speedNames = remember { linkedMapOf("normal" to "Normal (iOS)", "fast" to "Fast", "slow" to "Slow", "off" to "Off") }
    val animationNames = remember {
        linkedMapOf("ios" to "iOS (Letter Preview)", "bounce" to "Bounce", "glow" to "Glow", "classic" to "Classic Android")
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        when (val r = CustomFonts.import(context, uri)) {
            is CustomFonts.Result.Ok -> {
                fontChoice = r.font.id
                prefs.keyFont = r.font.id
                Motion.apply(prefs.animationSpeed, prefs.keyFont)
                fontsTick++
            }
            is CustomFonts.Result.Failed -> onOpenAlert(BMKAlertSpec(
                title = tr("Couldn't Use This Font"), message = fontProblem(r.problem), confirmText = "OK"
            ))
        }
    }

    V7SectionHeader("Motion & Keys", dark)
    V7Card {
        V7ActionRow(
            title = tr("Typing Animation"),
            trailingText = animationNames[animationChoice] ?: "iOS",
            onClick = {
                val keys = animationNames.keys.toList()
                onOpenSheet(BMKActionSheetSpec(
                    title = tr("Typing Animation"),
                    options = keys.map { animationNames[it]!! },
                    selectedIndex = keys.indexOf(animationChoice),
                ) { which ->
                    animationChoice = keys[which]
                    prefs.keyPressAnimation = animationChoice
                    Motion.apply(prefs.animationSpeed, prefs.keyFont)
                })
            },
            showDivider = true,
        )
        V7ActionRow(
            title = tr("Animation Speed"),
            trailingText = speedNames[speedChoice] ?: tr("Normal (iOS)"),
            onClick = {
                val keys = speedNames.keys.toList()
                onOpenSheet(BMKActionSheetSpec(
                    title = tr("Animation Speed"),
                    options = keys.map { speedNames[it]!! },
                    selectedIndex = keys.indexOf(speedChoice),
                ) { which ->
                    speedChoice = keys[which]
                    prefs.animationSpeed = speedChoice
                    Motion.apply(prefs.animationSpeed, prefs.keyFont)
                })
            },
            showDivider = true,
        )
        V7ActionRow(
            title = tr("Key Font"),
            subtitle = tr("Default is your phone's own font"),
            trailingText = fontLabel(fontChoice),
            onClick = { showFontSheet = true },
            showDivider = false,
        )
    }

    if (showFontSheet) {
        val fonts = remember(fontsTick) {
            Motion.FONTS.map { (id, name) -> FontOption(id, name, Motion.typefaceFor(id), false) } +
                CustomFonts.list(context).mapNotNull { f ->
                    CustomFonts.load(f.file)?.let { FontOption(f.id, f.name, it, true) }
                }
        }
        Dialog(
            onDismissRequest = { showFontSheet = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            KeyFontSheet(
                fonts = fonts,
                selected = fontChoice.takeIf { c -> fonts.any { it.id == c } } ?: "system",
                onPick = { f ->
                    fontChoice = f.id
                    prefs.keyFont = f.id
                    Motion.apply(prefs.animationSpeed, prefs.keyFont)
                },
                onDelete = { f ->
                    val file = CustomFonts.list(context).firstOrNull { it.id == f.id }
                    if (file != null) {
                        CustomFonts.delete(context, file)
                        if (fontChoice == f.id) {
                            fontChoice = "system"
                            prefs.keyFont = "system"
                            Motion.apply(prefs.animationSpeed, prefs.keyFont)
                        }
                        fontsTick++
                    }
                },
                onImport = { importLauncher.launch(arrayOf("font/*", "application/octet-stream", "*/*")) },
                onDone = { showFontSheet = false },
                onOpenStore = { showFontSheet = false; onOpenStore() },
            )
        }
    }
}

private val V6Red = Color(0xFFFF3B30)
private val V6RedDark = Color(0xFFFF453A)

private fun fontLabel(choice: String): String = when {
    choice.startsWith(CustomFonts.PREFIX) -> "Imported"
    else -> Motion.FONTS[choice] ?: "Default"
}

private fun fontProblem(p: CustomFonts.Problem): String = when (p) {
    CustomFonts.Problem.NOT_A_FONT -> "That file isn't a font Android can draw. Pick a .ttf or .otf file."
    CustomFonts.Problem.TOO_BIG -> "That font is bigger than 10 MB."
    CustomFonts.Problem.NO_LETTERS -> "That font has no letters for the keys."
    CustomFonts.Problem.UNREADABLE -> "The file couldn't be read."
}

// ------------------------------------------------------------------ languages: layout tools

@Composable
private fun LayoutToolsExtras(prefs: KeyboardPreferences, dark: Boolean, dialogs: SettingsDialogs) {
    val context = LocalContext.current
    var showLayoutEditor by remember { mutableStateOf(false) }
    var showDownloads by remember { mutableStateOf(false) }
    var items by remember { mutableStateOf<List<DownloadedPacks.Item>>(emptyList()) }

    LaunchedEffect(Unit) {
        items = withContext(Dispatchers.IO) { DownloadedPacks.list(context) }
    }

    V7SectionHeader("Layout Tools", dark)
    V7Card {
        V7ActionRow(
            title = tr("Layout Editor"),
            subtitle = tr("Drag keys, or pick Colemak or Dvorak"),
            onClick = { showLayoutEditor = true },
            showDivider = true,
        )
        V7ActionRow(
            title = tr("Downloaded Languages"),
            subtitle = tr("Autocorrect and prediction downloads"),
            trailingText = items.takeIf { it.isNotEmpty() }?.let { DownloadedPacks.size(DownloadedPacks.totalBytes(it)) },
            onClick = { showDownloads = true },
            showDivider = false,
        )
    }

    if (showLayoutEditor) {
        Dialog(onDismissRequest = { showLayoutEditor = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            LayoutEditorSheet(prefs = prefs, config = AppearanceStore(context).load(), onDone = { showLayoutEditor = false })
        }
    }
    if (showDownloads) {
        Dialog(onDismissRequest = { showDownloads = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            DownloadedLanguagesSheet(
                items = items,
                onDelete = { item ->
                    DownloadedPacks.delete(context, item)
                    items = DownloadedPacks.list(context)
                },
                onDone = { showDownloads = false },
            )
        }
    }
}

// ------------------------------------------------------------------ text replacement & word lists

/**
 * State for the Text Replacement page, hoisted out of the composable so its rows can be real lazy
 * items: a list that can hold thousands of imported shortcuts must not compose them all at once
 * (v7.36).
 */
/**
 * A shortcut file opened from outside the app (a file manager, a download, a chat): the uri waits
 * here until the Text Replacement page reads it and asks whether to import it (v7.38).
 */
object ShortcutFileStart {
    @Volatile var pendingUri: String? = null
    /** True when a share handed over more than one file and only the first is used (v7.42). */
    @Volatile var pendingMultiple: Boolean = false
}

class WordsPageState(
    val manager: TextReplacementManager,
    /** The dictionary, so a shortcut that is also a normal word can be marked (v7.47). */
    private val engine: com.bmcodz.keyboard.dictionary.DictionaryEngine? = null,
) {
    var shortcuts by mutableStateOf(manager.getAllShortcuts())
        private set

    /** Keys that are also ordinary words in the current dictionary: they eat normal typing. */
    var shadowing by mutableStateOf<Set<String>>(emptySet())
        private set

    init { shadowing = computeShadowing() }

    /**
     * The built-in set is left out on purpose: those 58 are curated (mostly joined-spelling Arabic
     * and abbreviations), and the English dictionary carries "omw", "brb" and the rest as corpus
     * noise. Marking them would put the curated set one tap away from being deleted (v7.47).
     */
    private fun computeShadowing(): Set<String> = try {
        val e = engine
        if (e == null || !e.isUsable) emptySet()
        else shortcuts.keys.filter { key ->
            key.length >= 2 &&
                key !in com.bmcodz.keyboard.dictionary.DEFAULT_SHORTCUTS &&
                e.isKnownWord(key)
        }.toSet()
    } catch (_: Exception) { emptySet() }
    var enabled by mutableStateOf(manager.enabled)
    var editing by mutableStateOf<Pair<String, String>?>(null)
    var missingDefaults by mutableStateOf(manager.missingDefaultCount())
        private set
    /** Selection mode: the rows become checkboxes and a bar at the bottom does the deleting. */
    var selecting by mutableStateOf(false)
        private set
    var selected by mutableStateOf<Set<String>>(emptySet())
        private set

    fun startSelection() {
        selecting = true
        selected = emptySet()
    }

    fun exitSelection() {
        selecting = false
        selected = emptySet()
    }

    fun toggleSelected(key: String) {
        selected = if (key in selected) selected - key else selected + key
    }

    // A drag adds to the selection and never toggles: dragging back over a row must not undo the
    // rows it already passed (v7.43).
    fun select(key: String) {
        if (key !in selected) selected = selected + key
    }

    fun unselect(key: String) {
        if (key in selected) selected = selected - key
    }

    // A long press that starts selection also ends as a click on release. That click must not
    // toggle the row the long press just selected (v7.44).
    private var suppressTapUntil = 0L
    fun suppressNextTap() { suppressTapUntil = System.currentTimeMillis() + 400 }
    fun tapSuppressed(): Boolean = System.currentTimeMillis() < suppressTapUntil

    fun refresh() {
        shortcuts = manager.getAllShortcuts()
        missingDefaults = manager.missingDefaultCount()
        shadowing = computeShadowing()
    }
}

/**
 * The Text Replacement page, as items of the Settings list: the switch, one row per shortcut drawn
 * as a slice of the card (so the card still looks like one card), then Add and Restore.
 */
fun LazyListScope.wordsPageItems(
    state: WordsPageState,
    dark: Boolean,
    dialogs: SettingsDialogs,
) {
    item {
        Spacer(Modifier.height(8.dp))
        Box(Modifier.v7CardSlice(dark, first = true, last = true)) {
            V7ToggleRow(
                title = "Text Replacement",
                subtitle = if (state.enabled) tr("A shortcut you type becomes its phrase")
                else tr("Shortcuts are kept, but the keyboard leaves them as you type"),
                checked = state.enabled,
                onCheckedChange = { on ->
                    state.enabled = on
                    state.manager.enabled = on
                },
                showDivider = false,
            )
        }
    }

    item { V7SectionHeader("Shortcuts", dark) }

    val entries = state.shortcuts.entries.toList()
    if (entries.isEmpty()) {
        item {
            Box(Modifier.v7CardSlice(dark, first = true, last = true)) {
                V7ActionRow(
                    title = tr("No shortcuts yet"),
                    subtitle = tr("Add one below and the keyboard expands it as you type"),
                    showChevron = false,
                    onClick = { state.editing = "" to "" },
                    showDivider = false,
                )
            }
        }
    } else {
        itemsIndexed(entries, key = { _, e -> e.key }) { index, e ->
            Box(
                Modifier.v7CardSlice(
                    dark,
                    first = index == 0,
                    last = index == entries.lastIndex,
                )
            ) {
                V7ActionRow(
                    title = e.key,
                    // A quiet note on the ones that are also real words: those are the entries that
                    // hide the dictionary while typing (v7.47).
                    subtitle = if (e.key in state.shadowing) tr("Also a normal word") else null,
                    trailingText = e.value,
                    showChevron = false,
                    trailing = if (state.selecting) ({ WordsSelectMark(e.key in state.selected) }) else null,
                    onClick = {
                        when {
                            state.tapSuppressed() -> Unit
                            state.selecting -> state.toggleSelected(e.key)
                            else -> state.editing = e.key to e.value
                        }
                    },
                    showDivider = index != entries.lastIndex,
                )
            }
        }
    }

    if (!state.selecting) item {
        Spacer(Modifier.height(16.dp))
        Box(Modifier.v7CardSlice(dark, first = true, last = true)) {
            Column {
                V7ActionRow(
                    title = tr("Add a Shortcut"),
                    showChevron = false,
                    onClick = { state.editing = "" to "" },
                    showDivider = true,
                )
                if (state.shadowing.isNotEmpty()) {
                    V7ActionRow(
                        title = tr("Remove Shortcuts That Shadow Words"),
                        subtitle = tr("{0} of them are also normal words and hide the dictionary")
                            .replace("{0}", state.shadowing.size.toString()),
                        showChevron = false,
                        onClick = {
                            dialogs.alert(BMKAlertSpec(
                                title = tr("Remove {0} shortcuts?").replace("{0}", state.shadowing.size.toString()),
                                message = tr("They are real words, so typing them will suggest and correct again. Your other shortcuts stay."),
                                confirmText = "Remove", dismissText = "Cancel", destructive = true,
                            ) {
                                state.manager.deleteMany(state.shadowing.toList())
                                state.refresh()
                            })
                        },
                        showDivider = true,
                    )
                }
                V7ActionRow(
                    title = tr("Restore Built-in Shortcuts"),
                    subtitle = if (state.missingDefaults > 0)
                        tr("{0} of the built-in shortcuts are deleted").replace("{0}", state.missingDefaults.toString())
                    else tr("Every built-in shortcut is here"),
                    showChevron = false,
                    onClick = {
                        val back = state.manager.restoreDefaults()
                        state.refresh()
                        dialogs.alert(BMKAlertSpec(
                            title = if (back > 0) "Restored" else "Nothing to Restore",
                            message = if (back > 0) tr("{0} shortcuts are back.").replace("{0}", back.toString())
                            else tr("You have not deleted any built-in shortcut."),
                            confirmText = "OK",
                        ))
                    },
                    showDivider = false,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** The two-field editor, hosted outside the list so scrolling can never take it away. */
@Composable
fun WordsEditorHost(state: WordsPageState, dialogs: SettingsDialogs) {
    state.editing?.let { (key, phrase) ->
        ShortcutEditorDialog(
            shortcut = key,
            phrase = phrase,
            canDelete = key.isNotEmpty(),
            onCancel = { state.editing = null },
            onDelete = {
                state.manager.deleteShortcut(key)
                state.refresh()
                state.editing = null
            },
            onSave = { newKey, newPhrase ->
                val k = newKey.trim().lowercase()
                // Renaming is a delete of the old key plus the new one; the phrase follows.
                if (key.isNotEmpty() && key != k) state.manager.deleteShortcut(key)
                state.manager.addOrUpdateShortcut(k, newPhrase)
                state.refresh()
                state.editing = null
            },
        )
    }
}

/** Keyboard Diagnostics: plain text about what is loaded and why it failed (v7.46). */
@Composable
private fun DiagnosticsExtras(prefs: KeyboardPreferences, dark: Boolean, dialogs: SettingsDialogs) {
    V7SectionHeader("Keyboard Diagnostics", dark)
    KeyboardDiagnosticsSection(prefs, dialogs)
    Spacer(Modifier.height(16.dp))
}

/** Word Lists: the imported dictionaries, one page of their own (v7.35). */
@Composable
private fun WordListsExtras(prefs: KeyboardPreferences, dark: Boolean, dialogs: SettingsDialogs) {
    V7SectionHeader("Word Lists", dark)
    WordListsSection(prefs, dialogs)
    Spacer(Modifier.height(16.dp))
}

// ------------------------------------------------------------------ data: setup links & backups

@Composable
private fun DataExtras(
    dark: Boolean,
    onAppearanceChange: (AppearanceConfig) -> Unit,
    onOpenAlert: (BMKAlertSpec) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var shareSummary by remember { mutableStateOf<ShareSetup.Summary?>(null) }
    var learnedWords by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        learnedWords = withContext(Dispatchers.IO) {
            try { UserDictionaryDb.getInstance(context).learnedWordCount() } catch (_: Exception) { 0 }
        }
    }

    fun offerImport(code: String?) {
        val setup = code?.let { ShareSetup.parse(it) }
        if (setup == null) {
            onOpenAlert(BMKAlertSpec(
                title = tr("Not a Setup Link"),
                message = tr("Copy a whole setup link (it starts with bmk://setup) and try again."),
                confirmText = "OK"
            ))
            return
        }
        val sm = ShareSetup.summarize(setup)
        onOpenAlert(BMKAlertSpec(
            title = tr("Use This Setup?"),
            message = tr("This link carries {0} settings, {1} layouts and {2} key pictures. Your languages, learned words and API keys are not touched.")
                .replace("{0}", sm.settings.toString())
                .replace("{1}", sm.layouts.toString())
                .replace("{2}", sm.images.toString()),
            confirmText = tr("Use Setup"), dismissText = "Cancel",
        ) {
            val before = ShareSetup.apply(context, setup)
            onAppearanceChange(AppearanceStore(context).load())
            onOpenAlert(BMKAlertSpec(
                title = tr("Setup Imported"),
                message = tr("The keyboard uses it now. Open the keyboard to see it."),
                confirmText = "Done", neutralText = "Undo",
                onNeutral = {
                    ShareSetup.apply(context, before)
                    onAppearanceChange(AppearanceStore(context).load())
                }
            ))
        })
    }

    // A setup link shared into the app lands here.
    LaunchedEffect(Unit) {
        SharedSetupStart.pendingCode?.let { pending ->
            SharedSetupStart.pendingCode = null
            offerImport(pending)
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val message = withContext(Dispatchers.IO) {
                try { FullBackup.restoreFromUri(context, uri) } catch (e: Exception) { tr("Couldn't restore: {0}").replace("{0}", e.message ?: tr("unknown error")) }
            }
            onAppearanceChange(AppearanceStore(context).load())
            onOpenAlert(BMKAlertSpec(title = tr("Restore Backup"), message = message, confirmText = "OK"))
        }
    }

    V7SectionHeader("Setup Links", dark)
    V7Card {
        V7ActionRow(
            title = tr("Share My Setup"),
            subtitle = tr("Theme, layout, keys and sounds"),
            onClick = { shareSummary = ShareSetup.summarize(ShareSetup.exportJson(context)) },
            showDivider = true,
        )
        V7ActionRow(
            title = tr("Import a Setup"),
            subtitle = tr("Use a link someone sent you"),
            onClick = {
                val clip = (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)
                    ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
                val found = ShareSetup.findCode(clip)
                if (found != null) offerImport(found)
                else onOpenAlert(BMKAlertSpec(
                    title = tr("Import a Setup"), message = tr("Paste the setup link:"),
                    inputInitial = "", inputHint = "bmk://setup?d=…",
                    confirmText = "Import", dismissText = "Cancel"
                ) { v -> offerImport(ShareSetup.findCode(v)) })
            },
            showDivider = false,
        )
    }

    V7SectionHeader("Backup", dark)
    V7Card {
        V7ActionRow(
            title = tr("Back Up Everything"),
            subtitle = tr("Settings, themes, keys and learned words"),
            onClick = {
                val path = FullBackup.saveToDownloads(context)
                if (path != null) {
                    onOpenAlert(BMKAlertSpec(
                        title = tr("Backup Saved"),
                        message = tr("Saved to Downloads: {0}. Restore it here with “Restore Backup…”.").replace("{0}", FullBackup.FILE_NAME),
                        confirmText = "OK"
                    ))
                } else {
                    onOpenAlert(BMKAlertSpec(
                        title = tr("Couldn't Save the Backup"),
                        message = tr("Android didn't let the app write to Downloads. Try again after freeing some space."),
                        confirmText = "OK"
                    ))
                }
            },
            showDivider = true,
        )
        V7ActionRow(
            title = tr("Restore Backup…"),
            subtitle = tr("Pick {0}").replace("{0}", FullBackup.FILE_NAME),
            onClick = { restoreLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
            showDivider = false,
        )
    }

    V7SectionHeader("Reset", dark)
    V7Card {
        V7ActionRow(
            title = tr("Reset Keyboard Dictionary"),
            subtitle = if (learnedWords > 0) tr("Deletes the {0} learned words").replace("{0}", learnedWords.toString()) else tr("Deletes what the keyboard learned"),
            titleColor = if (dark) V6RedDark else V6Red,
            onClick = {
                onOpenAlert(BMKAlertSpec(
                    title = tr("Reset Keyboard Dictionary?"),
                    message = tr("Every learned word and phrase is deleted. The keyboard starts learning from scratch."),
                    confirmText = "Reset", dismissText = "Cancel", destructive = true,
                ) {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            try { UserDictionaryDb.getInstance(context).clearAll() } catch (_: Exception) {}
                        }
                        learnedWords = 0
                        Toast.makeText(context, tr("Dictionary reset"), Toast.LENGTH_SHORT).show()
                    }
                })
            },
            showDivider = false,
        )
    }

    shareSummary?.let { summary ->
        Dialog(onDismissRequest = { shareSummary = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            ShareSetupSheet(
                summary = summary,
                onCopy = {
                    val clip = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                    clip?.setPrimaryClip(android.content.ClipData.newPlainText("setup", ShareSetup.exportLink(context)))
                    Toast.makeText(context, tr("Link copied"), Toast.LENGTH_SHORT).show()
                    shareSummary = null
                },
                onShare = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, ShareSetup.shareText(context))
                    }
                    try {
                        context.startActivity(Intent.createChooser(send, tr("Share my setup")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {}
                    shareSummary = null
                },
                onDone = { shareSummary = null },
            )
        }
    }
}

// ------------------------------------------------------------------ update

@Composable
private fun UpdateExtras(dark: Boolean, onOpenAlert: (BMKAlertSpec) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    val version = remember { AppUpdateChecker.currentVersionName(context) }

    fun check() {
        if (checking) return
        checking = true
        result = null
        scope.launch {
            // The reason a read failed is kept out of the screen on purpose: "could not reach the
            // server" is all a user needs, and the technical detail was only ever here to settle a
            // bug that is now settled.
            val info = withContext(Dispatchers.IO) {
                try {
                    AppUpdateChecker.checkBlocking(version, AppUpdateChecker.isDebugBuild(context))
                } catch (_: Exception) {
                    null
                }
            }
            checking = false
            when {
                info == null -> {
                    // One plain line, no codes, no addresses: the technical reason is not the user's
                    // problem, and it was only ever there to settle this bug.
                    result = tr("Check failed")
                    onOpenAlert(BMKAlertSpec(
                        title = tr("Couldn't Check for Updates"),
                        message = tr("Couldn't reach the server. Try again."),
                        confirmText = tr("OK")
                    ))
                }
                info.hasUpdate -> {
                    val line = tr("Version {0} is available.").replace("{0}", info.latestVersion)
                    result = line
                    onOpenAlert(BMKAlertSpec(
                        title = tr("Update Available"),
                        message = line +
                            (if (info.releaseNotes.isBlank()) "" else "\n\n" + info.releaseNotes.take(400)),
                        confirmText = tr("Update"), dismissText = tr("Later"),
                        onConfirm = {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(AppUpdateChecker.RELEASES_PAGE_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            } catch (_: Exception) {}
                        }
                    ))
                }
                else -> {
                    val line = tr("You're up to date. Version {0}.").replace("{0}", version)
                    result = line
                    onOpenAlert(BMKAlertSpec(
                        title = tr("Up to Date"),
                        message = line,
                        confirmText = tr("OK")
                    ))
                }
            }
        }
    }

    V7SectionHeader("Software Update", dark)
    V7Card {
        V7ActionRow(
            title = tr("Check for Updates"),
            subtitle = result ?: tr("You have version {0}.").replace("{0}", version),
            trailingText = if (checking) tr("Checking…") else tr("Check"),
            onClick = { check() },
            showDivider = true,
        )
        V7ActionRow(
            title = tr("Release Notes"),
            subtitle = tr("What changed in each version"),
            onClick = {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(AppUpdateChecker.RELEASES_PAGE_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {}
            },
            showDivider = false,
        )
    }
    Text(
        text = tr("Automatic updates above run twice a day. This check runs only when you tap it."),
        fontSize = 12.sp,
        color = if (dark) BMKDarkTextSecondary else BMKLightTextSecondary,
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp)
    )
}

// ------------------------------------------------------------------ clipboard

@Composable
private fun ClipboardExtras(dark: Boolean, onOpenAlert: (BMKAlertSpec) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    V7SectionHeader("History", dark)
    V7Card {
        V7ActionRow(
            title = tr("Clear Clipboard History"),
            subtitle = tr("Removes every saved clip, pinned ones too"),
            titleColor = if (dark) V6RedDark else V6Red,
            onClick = {
                onOpenAlert(BMKAlertSpec(
                    title = tr("Clear Clipboard History?"),
                    message = tr("Every saved clip is deleted from this phone."),
                    confirmText = "Clear", dismissText = "Cancel", destructive = true,
                ) {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            try { ClipboardDatabase(context).clearAll() } catch (_: Exception) {}
                        }
                        Toast.makeText(context, tr("Clipboard cleared"), Toast.LENGTH_SHORT).show()
                    }
                })
            },
            showDivider = false,
        )
    }
}

/** The selection mark: an empty ring, or a filled one with a tick (v7.37). */
@Composable
private fun WordsSelectMark(selected: Boolean) {
    val dark = isSystemInDarkTheme()
    val accent = glassAccent(dark)
    Box(
        Modifier.size(22.dp).clip(CircleShape)
            .background(if (selected) accent else Color.Transparent)
            .border(1.5.dp, if (selected) accent else v7Sub(dark).copy(alpha = 0.55f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
    }
}

/** The bar that appears while selecting: Cancel on the left, "Delete (N)" in red on the right. */
@Composable
fun WordsSelectionBar(
    state: WordsPageState,
    dark: Boolean,
    onDelete: () -> Unit,
    onExport: () -> Unit = {},
) {
    val count = state.selected.size
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(14.dp)).background(v7CardFill(dark))
            .border(0.5.dp, v7CardEdge(dark), RoundedCornerShape(14.dp))
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                .background(if (dark) Color(0xFF2C2C2E) else Color(0xFFE9E9EE))
                .clickable { state.exitSelection() }.padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(tr("Cancel"), fontSize = 16.sp, color = v7Text(dark))
        }
        // Export: only what is selected, as a container, through the same share sheet (v7.44).
        Box(
            Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                .background(if (count == 0) Color(0xFF8E8E93) else (if (dark) Color(0xFF2C2C2E) else Color(0xFFE9E9EE)))
                .clickable(enabled = count > 0, onClick = onExport).padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(tr("Export ({0})").replace("{0}", count.toString()), fontSize = 16.sp, color = v7Text(dark))
        }
        Box(
            Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                .background(if (count == 0) Color(0xFF8E8E93) else Color(0xFFFF3B30))
                .clickable(enabled = count > 0, onClick = onDelete).padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                tr("Delete ({0})").replace("{0}", count.toString()),
                fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
            )
        }
    }
}

/**
 * The iOS progress card the sticker import uses: spinner, a title, and a line that actually moves.
 * [done] and [total] come from the work itself, never from a timer (v7.37).
 */
@Composable
fun WordsProgressCard(title: String, done: Int, total: Int) {
    val dark = isSystemInDarkTheme()
    Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
        Column(
            Modifier.width(240.dp).clip(RoundedCornerShape(16.dp))
                .background(if (dark) Color(0xF22C2C2E) else Color(0xF2FFFFFF))
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BMKActivityIndicator(
                color = if (dark) Color(0xFFE5E5EA) else Color(0xFF1C1C1E),
                modifier = Modifier.size(30.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                tr(title),
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                color = if (dark) Color.White else Color.Black,
                textAlign = TextAlign.Center,
            )
            if (total > 0) {
                Spacer(Modifier.height(4.dp))
                Text(
                    tr("{0} of {1}").replace("{0}", "%,d".format(done)).replace("{1}", "%,d".format(total)),
                    fontSize = 12.sp,
                    color = if (dark) Color(0xFFAEAEB2) else Color(0xFF8A8A8E),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
