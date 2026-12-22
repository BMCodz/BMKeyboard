/*
 * BMKeyboard - Settings Screen (new)
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings.ui

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.bmcodz.keyboard.i18n.I18n
import com.bmcodz.keyboard.layout.KeyboardLayoutFactory
import com.bmcodz.keyboard.layout.LanguageLayout
import com.bmcodz.keyboard.settings.BMKWhatsNewItem
import com.bmcodz.keyboard.settings.KeyboardPreferences
import com.bmcodz.keyboard.settings.SettingCategory
import com.bmcodz.keyboard.settings.SettingSpec
import com.bmcodz.keyboard.settings.SettingType
import com.bmcodz.keyboard.settings.KeyboardPresets
import com.bmcodz.keyboard.settings.SettingsRegistry
import com.bmcodz.keyboard.settings.cached
import com.bmcodz.keyboard.settings.choiceKey
import com.bmcodz.keyboard.settings.choiceLabel
import com.bmcodz.keyboard.settings.dismiss
import com.bmcodz.keyboard.settings.dismissedIds
import com.bmcodz.keyboard.settings.fetch
import com.bmcodz.keyboard.settings.fetchBitmap
import com.bmcodz.keyboard.settings.readBool
import com.bmcodz.keyboard.settings.readChoice
import com.bmcodz.keyboard.settings.readSlider
import com.bmcodz.keyboard.settings.save
import com.bmcodz.keyboard.settings.writeBool
import com.bmcodz.keyboard.settings.writeChoice
import com.bmcodz.keyboard.settings.writeSlider
import com.bmcodz.keyboard.store.BMKStoreScreen
import com.bmcodz.keyboard.store.BMKThemeApplier
import com.bmcodz.keyboard.store.BMKThemeRepository
import com.bmcodz.keyboard.theme.AppearanceConfig
import com.bmcodz.keyboard.theme.AppearanceStore
import com.bmcodz.keyboard.theme.KeyboardTheme
import com.bmcodz.keyboard.theme.ThemeEngine
import com.bmcodz.keyboard.theme.ThemeMode
import com.bmcodz.keyboard.store.toThemeColors
import com.bmcodz.keyboard.translate.TranslateLanguages
import com.bmcodz.keyboard.writingtools.AiPresets
import com.bmcodz.keyboard.i18n.tr

// ---------------------------------------------------------------- palette helpers

private val AccentBlue = Color(0xFF0A84FF)
private val AccentGreen = Color(0xFF34C759)
private val AccentRed = Color(0xFFFF3B30)

private fun bgColor(dark: Boolean) = if (dark) Color(0xFF000000) else Color(0xFFF2F2F7)
private fun cardColor(dark: Boolean) = if (dark) Color(0xFF1C1C1E) else Color.White
private fun textPrimary(dark: Boolean) = if (dark) Color.White else Color.Black
private fun textSecondary(dark: Boolean) = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
private fun sectionHeaderColor(dark: Boolean) = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)

/**
 * The Store line for a picker whose entries can also be downloaded (v7.70). Only the ones the
 * Store really carries: sounds. Anything else gets no row rather than a dead link.
 */
private fun storeFooterFor(key: String): String? = when (key) {
    "soundPack" -> "Get More Sounds in BMK Store"
    else -> null
}
private fun iconBg(dark: Boolean) = if (dark) Color(0xFF8E8E93) else Color.Black

// ---------------------------------------------------------------- main screen

@Composable
fun BMKSettingsScreen(prefs: KeyboardPreferences) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()

    var stateTick by remember { mutableIntStateOf(0) }
    val listener = remember {
        SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            stateTick++
            // The live previews read the preferences through their own getters, so they only
            // see a change when this tick moves (v7.14: Blue Accents did not reach them).
            PreviewTick.bump()
        }
    }
    DisposableEffect(Unit) {
        val sp = context.getSharedPreferences("bmk_prefs", Context.MODE_PRIVATE)
        sp.registerOnSharedPreferenceChangeListener(listener)
        onDispose { sp.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    // The bar takes this page's colour, and its icons follow the page. One call covers the home
    // page and every subpage, because they are all drawn inside this composable.
    BMKStatusBar(dark)

    val appearanceStore = remember { AppearanceStore(context) }
    var appearanceConfig by remember { mutableStateOf(appearanceStore.load()) }
    // Anything that writes the appearance store without going through this page - a reset, or a
    // store theme applied from the Store - leaves the copy above out of date, so the glass, the
    // preset and Custom Look kept drawing their old values until the page was left and reopened
    // (v7.75). The preference listener already counts those writes; this reads them back.
    LaunchedEffect(stateTick) { appearanceConfig = appearanceStore.load() }

    val listState = rememberLazyListState()
    var query by remember { mutableStateOf("") }
    var subpage by remember { mutableStateOf<String?>(null) }
    var sheetSpec by remember { mutableStateOf<BMKActionSheetSpec?>(null) }
    var alertSpec by remember { mutableStateOf<BMKAlertSpec?>(null) }
    var showStore by remember { mutableStateOf(false) }
    var storeInitialTab by remember { mutableIntStateOf(0) }
    var showLanguagePicker by remember { mutableStateOf(false) }
    var showFeedback by remember { mutableStateOf(false) }
    // Set when the sticker panel's "+" menu asked for a WhatsApp import: the Stickers page then
    // opens its folder hint by itself, so the user does not have to find the row.
    var whatsAppPrompt by remember { mutableStateOf<com.bmcodz.keyboard.view.StickerBrowserView.WhatsAppKind?>(null) }

    // The system back button walks the Settings stack instead of leaving the app, in the order
    // things are drawn on screen (v7.14): a sheet, then an alert, then the language picker, then
    // the store, then the subpage, and only with none of those open does Back leave Settings.
    //
    // One handler, one order. Sheets and alerts that are drawn as overlays in this Box also carry
    // their own handler (BMKBackClosesOverlay), so Back closes them wherever they are opened
    // from; this chain is what makes the order deterministic when several are up at once.
    val overlayOpen = sheetSpec != null || alertSpec != null || showLanguagePicker || showStore
    BackHandler(enabled = overlayOpen || subpage != null) {
        when {
            sheetSpec != null -> sheetSpec = null
            alertSpec != null -> alertSpec = null
            showLanguagePicker -> showLanguagePicker = false
            showStore -> showStore = false
            subpage != null -> subpage = null
        }
    }

    // Consume a pending "open store tab" request (from BMKSettingsActivity intent or the store button).
    LaunchedEffect(Unit) {
        val pending = SettingsStart.pendingStoreTab
        if (pending != null && pending > 0) {
            SettingsStart.pendingStoreTab = null
            storeInitialTab = pending
            showStore = true
        }
    }
    // A shortcut file opened from outside: land on the page that can import it, which then asks.
    LaunchedEffect(Unit) {
        if (ShortcutFileStart.pendingUri != null) subpage = "words"
    }
    // Consume a pending "open subpage" request (from the sticker browser import button).
    LaunchedEffect(Unit) {
        val pendingImport = SettingsStart.pendingOpenStickerImport
        if (pendingImport != null) {
            SettingsStart.pendingOpenStickerImport = null
            whatsAppPrompt = pendingImport
            subpage = "emoji"
        }
    }

    val _tick = stateTick
    val bg = bgColor(dark)

    // Route handler for the What's New cards
    val onWhatsNewTap: (BMKWhatsNewItem) -> Unit = { item ->
        val type = item.actionType.ifBlank { if (item.actionUrl != null) "url" else "" }
        when (type) {
            "url" -> {
                val url = item.actionTarget.ifBlank { item.actionUrl ?: "" }
                if (url.isNotBlank()) {
                    try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
                }
            }
            "store", "theme" -> { storeInitialTab = 0; showStore = true }
            "store_tab" -> {
                storeInitialTab = when (item.actionTarget) {
                    "themes" -> 0
                    "fonts" -> 1
                    "sounds" -> 2
                    "stickers" -> 3
                    else -> 0
                }
                showStore = true
            }
            "sticker_pack" -> { storeInitialTab = 3; showStore = true }
            "font" -> { storeInitialTab = 1; showStore = true }
            "setting" -> { if (item.actionTarget.isNotBlank()) subpage = item.actionTarget }
            else -> {
                val url = item.actionUrl
                if (!url.isNullOrBlank()) {
                    try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
                }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(bg)) {
        val currentSubpage = subpage
        if (currentSubpage != null) {
            BMKSubpage(
                id = currentSubpage,
                prefs = prefs,
                appearance = appearanceConfig,
                onAppearanceChange = { appearanceConfig = it; appearanceStore.save(it) },
                dark = dark,
                stateTick = stateTick,
                onBack = { subpage = null },
                onOpenSheet = { sheetSpec = it },
                onOpenStore = { storeInitialTab = 0; showStore = true },
                onOpenAlert = { alertSpec = it },
                onOpenLanguagePicker = { showLanguagePicker = true },
                onOpenSubpage = { subpage = it },
                whatsAppPrompt = whatsAppPrompt,
                onWhatsAppPromptShown = { whatsAppPrompt = null },
            )
          } else {
            // v7 home: the large title, the search field and the compact bar all live in
            // BMKSettingsV6Home, so this screen keeps only the subpage routing.
            BMKSettingsV6Home(
                prefs = prefs,
                appearance = appearanceConfig,
                onAppearanceChange = { appearanceConfig = it; appearanceStore.save(it) },
                dark = dark,
                stateTick = stateTick,
                listState = listState,
                query = query,
                onQuery = { query = it },
                onOpenSubpage = { subpage = it },
                onOpenStoreTab = { tab -> storeInitialTab = tab; showStore = true },
                onOpenLanguagePicker = { showLanguagePicker = true },
                onOpenSheet = { sheetSpec = it },
                onOpenAlert = { alertSpec = it },
                onWhatsNewTap = onWhatsNewTap,
                onOpenFeedback = { showFeedback = true },
            )
        }

        if (showFeedback) FeedbackSheet(onClose = { showFeedback = false })

        sheetSpec?.let { spec -> BMKActionSheet(spec) { sheetSpec = null } }
        alertSpec?.let { spec -> BMKAlertDialog(spec) { alertSpec = null } }
        if (showStore) {
            Dialog(
                onDismissRequest = { showStore = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                BMKStoreScreen(onClose = { showStore = false }, initialTab = storeInitialTab)
            }
        }
        if (showLanguagePicker) {
            val options = LanguageLayout.entries.map { it.localName }
            val selected = prefs.enabledLanguages
                .map { LanguageLayout.entries.indexOf(it) }
                .filter { it >= 0 }
                .toSet()
            BMKMultiSelectSheet(
                title = tr("Keyboards"),
                options = options,
                selected = selected,
                onDone = { picked ->
                    val list = picked.sorted()
                        .mapNotNull { LanguageLayout.entries.getOrNull(it) }
                        .ifEmpty { listOf(LanguageLayout.QWERTY) }
                    prefs.enabledLanguages = list
                    if (prefs.activeLanguage !in list) prefs.activeLanguage = list.first()
                    showLanguagePicker = false
                }
            )
        }
    }
}

// ---------------------------------------------------------------- main page

// ---------------------------------------------------------------- subpage

@Composable
private fun BMKSubpage(
    id: String,
    prefs: KeyboardPreferences,
    appearance: AppearanceConfig,
    onAppearanceChange: (AppearanceConfig) -> Unit,
    dark: Boolean,
    stateTick: Int,
    onBack: () -> Unit,
    onOpenSheet: (BMKActionSheetSpec) -> Unit,
    onOpenStore: () -> Unit,
    onOpenAlert: (BMKAlertSpec) -> Unit,
    onOpenLanguagePicker: () -> Unit,
    /** A page opened from inside another page (Stickers asks for Emoji, and so on). */
    onOpenSubpage: (String) -> Unit = {},
    // Passed down to the Stickers page so the "+" menu's WhatsApp request can open its hint there.
    whatsAppPrompt: com.bmcodz.keyboard.view.StickerBrowserView.WhatsAppKind? = null,
    onWhatsAppPromptShown: () -> Unit = {},
) {
    val context = LocalContext.current
    val bg = bgColor(dark)
    val textP = textPrimary(dark)

    val pickImageLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            // Scaled down once, here: the keyboard decodes this file on the main thread.
            val path = com.bmcodz.keyboard.theme.KeyboardBackgrounds.saveCustom(context, uri)
            if (path != null) {
                prefs.customBackgroundPath = path
                prefs.backgroundStamp = System.currentTimeMillis()
                // A new picture starts centred and unzoomed: the old framing belonged to the old one.
                prefs.customBackgroundZoom = 1f
                prefs.customBackgroundOffsetX = 0f
                prefs.customBackgroundOffsetY = 0f
                PreviewTick.bump()
            }
        }
    }

    if (id == "store") {
        LaunchedEffect(Unit) { onOpenStore() }
        LaunchedEffect(Unit) { onBack() }
        return
    }

    // ---- Text Replacement (v7.36): its rows are lazy items of this list, and its toolbar menu
    // imports and exports the same "shortcut<TAB>phrase" file the published packs use.
    val wordsManager = remember(id) { com.bmcodz.keyboard.dictionary.TextReplacementManager(context) }
    // Built the first time a words page actually draws, not on every subpage (v8.23). Opening
    // Appearance used to build this too, and building it opens the user dictionary and restores
    // the backup behind it: a 15-second freeze on the main thread, reported as a crash.
    val wordsStateHolder = remember(id) {
        lazy(LazyThreadSafetyMode.NONE) {
            WordsPageState(wordsManager, com.bmcodz.keyboard.dictionary.DictionaryEngine.shared(context))
        }
    }
    val wordsState by wordsStateHolder
    val wordsDialogs = remember(onOpenSheet, onOpenAlert) { SettingsDialogs(onOpenSheet, onOpenAlert) }
    val wordsScope = rememberCoroutineScope()
    var wordsBusy by remember(id) { mutableStateOf(false) }
    // The bar menu, hung under its button instead of raised from the bottom (v7.42).
    var wordsMenuOpen by remember(id) { mutableStateOf(false) }
    // Drag to select (v7.43): a long press on a row starts it, and every row the finger crosses
    // joins the selection while the list scrolls under it.
    var dragSelecting by remember(id) { mutableStateOf(false) }
    var dragY by remember(id) { mutableStateOf(0f) }
    var dragClearing by remember(id) { mutableStateOf(false) }

    // Real progress, written from the IO thread and read here, so the iOS card shows what the work
    // has actually reached instead of a spinner pretending (v7.37).
    var wordsProgressTitle by remember(id) { mutableStateOf<String?>(null) }
    val wordsDone = remember(id) { java.util.concurrent.atomic.AtomicInteger(0) }
    val wordsTotal = remember(id) { java.util.concurrent.atomic.AtomicInteger(0) }
    var wordsProgress by remember(id) { mutableStateOf(0 to 0) }
    LaunchedEffect(wordsProgressTitle) {
        while (wordsProgressTitle != null) {
            wordsProgress = wordsDone.get() to wordsTotal.get()
            delay(80)
        }
    }

    // The shared reader: either container, or plain text, bounded on every axis (v7.42/v7.43).
    fun readShortcutFile(uri: android.net.Uri): com.bmcodz.keyboard.dictionary.ShortcutFile.Read? =
        com.bmcodz.keyboard.dictionary.ShortcutFile.read(context, uri)

    fun importShortcuts(uri: android.net.Uri) {
        wordsProgressTitle = "Importing Shortcuts"
        wordsDone.set(0)
        wordsTotal.set(0)
        wordsBusy = true
        wordsScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val lines = readShortcutFile(uri)?.lines ?: emptyList()
                    wordsTotal.set(lines.size)
                    wordsManager.importPairs(lines) { done, total ->
                        wordsDone.set(done)
                        wordsTotal.set(total)
                    }
                }.getOrNull()
            }
            wordsState.refresh()
            wordsBusy = false
            wordsProgressTitle = null
            onOpenAlert(
                if (result == null) BMKAlertSpec(
                    title = "Nothing to Import",
                    message = "That file could not be read. Use a shortcuts file with one shortcut and its phrase per line, separated by a tab.",
                    confirmText = "OK",
                ) else BMKAlertSpec(
                    title = "Shortcuts Imported",
                    message = tr("Added {0}, updated {1}, skipped {2}.")
                        .replace("{0}", result.added.toString())
                        .replace("{1}", result.updated.toString())
                        .replace("{2}", result.skipped.toString()),
                    confirmText = "OK",
                )
            )
        }
    }

    val wordsImporter = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) importShortcuts(uri)
    }

    fun shareShortcuts(text: String) {
        try {
            val dir = java.io.File(context.cacheDir, "share").apply { mkdirs() }
            // The extension says what it holds, so a file sent to another phone reads as shortcuts.
            val file = java.io.File(dir, "bmk-shortcuts.bmkshortcuts")
            file.writeBytes(com.bmcodz.keyboard.dictionary.ShortcutFile.encode(text.lines()))
            val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
            // The app's own type, so tapping the file on the other phone offers BM Keyboard itself.
            val send = Intent(Intent.ACTION_SEND).setType("application/x-bmkshortcuts")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, tr("Text Replacement"))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(Intent.createChooser(send, tr("Export Shortcuts")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            runCatching { context.startActivity(Intent.createChooser(send, tr("Export Shortcuts")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    fun exportShortcuts() {
        wordsProgressTitle = "Exporting Shortcuts"
        wordsDone.set(0)
        wordsTotal.set(0)
        wordsScope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    wordsManager.exportText { done, total ->
                        wordsDone.set(done)
                        wordsTotal.set(total)
                    }
                }.getOrDefault("")
            }
            wordsProgressTitle = null
            if (text.isBlank()) {
                onOpenAlert(BMKAlertSpec(
                    title = "Nothing to Export",
                    message = "There are no shortcuts to write out yet.",
                    confirmText = "OK",
                ))
            } else {
                shareShortcuts(text)
            }
        }
    }

    fun deleteAllShortcuts() {
        wordsProgressTitle = "Deleting Shortcuts"
        wordsDone.set(0)
        wordsTotal.set(0)
        wordsScope.launch {
            val n = withContext(Dispatchers.IO) {
                runCatching {
                    wordsManager.deleteAll { done, total ->
                        wordsDone.set(done)
                        wordsTotal.set(total)
                    }
                }.getOrDefault(0)
            }
            wordsState.refresh()
            wordsProgressTitle = null
            onOpenAlert(BMKAlertSpec(
                title = "Shortcuts Deleted",
                message = tr("{0} shortcuts are gone. Restore Built-in Shortcuts brings the shipped ones back.").replace("{0}", n.toString()),
                confirmText = "OK",
            ))
        }
    }

    // A shortcut file that opened the app: count what would really import, ask, then import it.
    LaunchedEffect(id) {
        if (id != "words") return@LaunchedEffect
        val pending = ShortcutFileStart.pendingUri ?: return@LaunchedEffect
        ShortcutFileStart.pendingUri = null
        val uri = android.net.Uri.parse(pending)
        val info = withContext(Dispatchers.IO) {
            runCatching {
                val name = context.contentResolver
                    .query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        val column = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
                    }
                    ?: uri.lastPathSegment ?: "shortcuts"
                val read = readShortcutFile(uri) ?: return@runCatching null
                Triple(name, wordsManager.countPairs(read.lines), read)
            }.getOrNull()
        }
        val many = ShortcutFileStart.pendingMultiple
        ShortcutFileStart.pendingMultiple = false
        when {
            info == null -> onOpenAlert(BMKAlertSpec(
                title = "Nothing to Import",
                message = "That file could not be read. Use a shortcuts file with one shortcut and its phrase per line, separated by a tab.",
                confirmText = "OK",
            ))
            info.third.magic == com.bmcodz.keyboard.dictionary.ShortcutFile.WORDS -> onOpenAlert(BMKAlertSpec(
                title = tr("That Is a Word List"),
                message = tr("Word lists are added from Settings › Word Lists. This file holds words, not shortcuts."),
                confirmText = "OK",
            ))
            info.third.damaged -> onOpenAlert(BMKAlertSpec(
                title = "Could Not Read That File",
                message = tr("It starts like a BM Keyboard shortcuts file, but the rest would not decode. It may be damaged, or made by a newer version."),
                confirmText = "OK",
            ))
            info.second <= 0 -> onOpenAlert(BMKAlertSpec(
                title = "No Shortcuts in That File",
                message = tr("Nothing in {0} could be imported. A shortcuts file has one shortcut and its phrase per line, separated by a tab.").replace("{0}", info.first),
                confirmText = "OK",
            ))
            else -> onOpenAlert(BMKAlertSpec(
                title = "Import Shortcuts?",
                message = tr("Import {0} shortcuts from {1}?").replace("{0}", "%,d".format(info.second)).replace("{1}", info.first) +
                    if (many) "\n\n" + tr("Only the first file was used.") else "",
                confirmText = "Import", dismissText = "Cancel",
            ) { importShortcuts(uri) })
        }
    }

    fun deleteSelectedShortcuts() {
        val keys = wordsState.selected.toList()
        wordsState.exitSelection()
        wordsScope.launch {
            withContext(Dispatchers.IO) { runCatching { wordsManager.deleteMany(keys) } }
            wordsState.refresh()
        }
    }

    val category: SettingCategory? = when (id) {
        "appearance" -> SettingCategory.APPEARANCE
        "keyboard" -> SettingCategory.KEYBOARD
        "sounds" -> SettingCategory.SOUNDS_HAPTICS
        "typing" -> SettingCategory.TYPING
        "languages" -> SettingCategory.LANGUAGES
        "clipboard" -> SettingCategory.CLIPBOARD
        "tools" -> SettingCategory.TOOLS
        "translate" -> SettingCategory.TRANSLATE
        "dictation" -> SettingCategory.DICTATION
        "writing" -> SettingCategory.WRITING_TOOLS
        "emoji" -> SettingCategory.EMOJI
        "update" -> SettingCategory.SOFTWARE_UPDATE
        "data" -> SettingCategory.DATA
        else -> null
    }

    val title: String = when (id) {
        "appearance" -> "Appearance"
        "keyboard" -> "Keyboard"
        "sounds" -> "Feeling"
        "typing" -> "Typing"
        "languages" -> "Languages"
        "clipboard" -> "Clipboard"
        "tools" -> "Toolbar Tools"
        "translate" -> "Translate"
        "dictation" -> "Dictation"
        "writing" -> "BM Keyboard AI"
        "emoji" -> "Emoji & Stickers"
        "update" -> "Software Update"
        "data" -> "Data & Backup"
        "words" -> "Text Replacement"
        "wordlists" -> "Word Lists"
        "diagnostics" -> "Keyboard Diagnostics"
        else -> BMKLegalDocs.titleFor(id) ?: category?.title ?: tr("Settings")
    }

    // Subpage section header text (override the category name for EMOJI so it does not duplicate the page title)
    val sectionHeaderTitle: String = when (id) {
        "emoji" -> "Emoji Options"
        else -> category?.title ?: tr("Settings")
    }

    // Appearance › custom background: while true the preview takes drag and pinch.
    var bgAdjust by remember(id) { mutableStateOf(false) }

    val specs = remember(id) {
        if (category != null) SettingsRegistry.byCategory(category) else emptyList()
    }

    // The same shape as the home page: a large title that scrolls away and a compact bar that
    // takes over, so every Settings page behaves the same way.
    val subListState = rememberLazyListState()
    val subCollapsed by remember {
        derivedStateOf {
            // 44 dp is the bar's own height: the large title has left the bar's shadow by then,
            // so the small title takes over exactly when the large one goes under it.
            subListState.firstVisibleItemIndex > 0 || subListState.firstVisibleItemScrollOffset > 44
        }
    }

    // A row is found by where the finger is, not by which row caught the gesture: that is what
    // lets a drag keep selecting while the list scrolls underneath it.
    fun rowKeyAt(y: Float): String? {
        val item = subListState.layoutInfo.visibleItemsInfo
            .firstOrNull { y >= it.offset && y < it.offset + it.size }
        // Shortcut rows are the only items keyed by a string; headers and cards are keyed by index.
        return item?.key as? String
    }

    fun applyDragRow() {
        val key = rowKeyAt(dragY) ?: return
        if (dragClearing) wordsState.unselect(key) else wordsState.select(key)
    }

    // Sweeping near an edge scrolls the list, and whatever comes under the finger joins in.
    LaunchedEffect(dragSelecting) {
        while (dragSelecting) {
            val height = subListState.layoutInfo.viewportSize.height
            val y = dragY
            if (height > 0) {
                if (y < 96f) subListState.scrollBy(-16f)
                else if (y > height - 96f) subListState.scrollBy(16f)
            }
            applyDragRow()
            delay(16)
        }
    }

    Box(Modifier.fillMaxSize().background(bg)) {
        LazyColumn(
            state = subListState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                // Selection mode adds press-and-drag on top of the list: a still press starts it,
                // a plain drag still scrolls, and a tap still toggles the one row it lands on.
                .then(
                    if (id == "words") {
                        // Attached whether or not selection mode is on: a long press is what turns
                        // it on, so the gesture has to exist before it does (v7.44).
                        Modifier.pointerInput(id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { offset ->
                                    dragClearing = false
                                    dragY = offset.y
                                    val key = rowKeyAt(offset.y)
                                    if (key != null) {
                                        if (!wordsState.selecting) {
                                            // A long press selects the row and enters selection mode;
                                            // the same finger carries on selecting as it drags.
                                            wordsState.startSelection()
                                            wordsState.select(key)
                                        } else {
                                            // Starting on a selected row clears the block it crosses.
                                            dragClearing = key in wordsState.selected
                                            if (dragClearing) wordsState.unselect(key) else wordsState.select(key)
                                        }
                                        wordsState.suppressNextTap()
                                    }
                                    dragSelecting = true
                                },
                                onDrag = { change, _ ->
                                    dragY = change.position.y
                                    applyDragRow()
                                },
                                onDragEnd = { dragSelecting = false },
                                onDragCancel = { dragSelecting = false },
                            )
                        }
                    } else Modifier
                ),
            // No horizontal padding on the page: the v7 cards, the preview and the glass
            // cards all carry their own 16 dp, so a 16 dp page padding inset every subpage
            // twice as far as the home page and left a wide empty gutter.
            // The 44 dp at the top is the navigation bar's height: it is always on screen on a
            // subpage now, so the large title starts under it instead of behind it.
            contentPadding = PaddingValues(top = V7BarRow, bottom = 40.dp),
        ) {
            item {
                V7AutoTitle(
                    text = title,
                    color = textP,
                    modifier = Modifier.padding(
                        start = 16.dp, end = 16.dp,
                        top = V7LargeTitleTop, bottom = V7LargeTitleBottom
                    )
                )
            }
            item { Spacer(Modifier.height(4.dp)) }

                // The legal pages: privacy policy, credits and licence texts, read from
                // assets/legal/*.md through BMKLegalDocs. They carry no registry rows, so
                // they take none of the branches below.
                if (BMKLegalDocs.isLegalRoute(id)) {
                    item { BMKLegalBody(route = id, dark = dark) }
                }

                if (id == "keyboard") {
                    item { KeyboardPreview(prefs, appearance, sizeKey = null) }
                    item { Spacer(Modifier.height(16.dp)) }
                }

                if (id == "emoji") {
                    item {
                        StickerSettingsSection(
                            onOpenStore = onOpenStore,
                            whatsAppPrompt = whatsAppPrompt,
                            onWhatsAppPromptShown = onWhatsAppPromptShown,
                        )
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }

                // Generic subpage sections, split into the short groups SettingsSubpageModel
                // describes, so a long page reads as a few small cards (appearance keeps its
                // own custom order below).
                if (id != "appearance" && specs.isNotEmpty()) {
                    item {
                        BMKSpecGroups(
                            id = id, specs = specs, prefs = prefs, dark = dark, stateTick = stateTick,
                            fallbackHeader = sectionHeaderTitle,
                            onOpenSheet = onOpenSheet,
                            onOpenStoreTab = { onOpenStore() },
                            onOpenAlert = onOpenAlert,
                            onOpenLanguagePicker = onOpenLanguagePicker,
                        )
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }

                // ---- Appearance subpage (custom layout) ----
                if (id == "appearance") {
                    // The style sits above everything else on this page (v7.64): it is the one
                    // control that sets the whole look, and the rows under it fine-tune what it
                    // chose. It writes through onAppearanceChange, so the preview under the page
                    // redraws the moment the sheet closes.
                    item {
                        V7Card {
                            V7ActionRow(
                                title = tr("Style"),
                                subtitle = tr("A ready-made look for the keys, the panel and the accent"),
                                trailingText = tr(appearance.preset.title),
                                onClick = {
                                    onOpenSheet(
                                        BMKActionSheetSpec(
                                            title = tr("Style"),
                                            options = KeyboardPresets.ALL.map { tr(it.title) },
                                            selectedIndex = KeyboardPresets.ALL.indexOf(appearance.preset),
                                            footerText = tr("Get More Styles in BMK Store"),
                                            onFooter = { onOpenStore() },
                                        ) { which ->
                                            KeyboardPresets.ALL.getOrNull(which)?.let { preset ->
                                                onAppearanceChange(KeyboardPresets.apply(prefs, appearance, preset))
                                            }
                                        }
                                    )
                                },
                                showChevron = true,
                                showDivider = false,
                            )
                        }
                    }
                    // The way into the Store sits with the styles it holds, not down the page
                    // (v7.71), and it is the iOS link blue rather than the accent, because it
                    // leaves this page for another one.
                    item {
                        V7Card {
                            V7ActionRow(
                                title = tr("Get More Styles in BMK Store"),
                                titleColor = if (dark) Color(0xFF0A84FF) else Color(0xFF007AFF),
                                onClick = { onOpenStore() },
                                showDivider = false,
                            )
                        }
                    }
                    item { Spacer(Modifier.height(8.dp)) }
                    item { BMKSectionHeader("APPEARANCE", dark) }
                    item { Spacer(Modifier.height(8.dp)) }
                    val appearanceSpecs = specs.filter { it.key != "activeStoreThemeId" && it.key != "customBackgroundEnabled" }
                    item {
                        BMKRegistryCard(
                            specs = appearanceSpecs, prefs = prefs, dark = dark, stateTick = stateTick,
                            onOpenSheet = onOpenSheet, onOpenStore = onOpenStore,
                            alertSpec = onOpenAlert, sheetSpec = onOpenSheet,
                            onOpenLanguagePicker = onOpenLanguagePicker,
                            appearance = appearance, onAppearanceChange = onAppearanceChange,
                        )
                    }
                    item { Spacer(Modifier.height(16.dp)) }

                    // Custom Background
                    item { BMKSectionHeader("CUSTOM BACKGROUND", dark) }
                    item { Spacer(Modifier.height(8.dp)) }
                    item {
                        BMKGroupedCard {
                            BMKSettingsToggleRow(
                                title = tr("Custom Background"),
                                subtitle = tr("Use your own photo behind the keys"),
                                checked = prefs.customBackgroundEnabled,
                                onCheckedChange = { prefs.customBackgroundEnabled = it },
                                showDivider = prefs.customBackgroundEnabled,
                            )
                            if (prefs.customBackgroundEnabled) {
                                BMKSettingsActionRow(
                                    title = tr("Choose Image"),
                                    trailingText = if (prefs.customBackgroundPath.isBlank()) "None" else java.io.File(prefs.customBackgroundPath).name,
                                    onClick = { pickImageLauncher.launch(arrayOf("image/*")) },
                                    showDivider = true,
                                )
                                BMKSettingsActionRow(
                                    title = tr("Scale Mode"),
                                    trailingText = if (prefs.customBackgroundScale == "fit") tr("Fit") else tr("Crop"),
                                    onClick = {
                                        onOpenSheet(BMKActionSheetSpec(
                                            title = tr("Scale Mode"),
                                            options = listOf(tr("Crop"), tr("Fit")),
                                            selectedIndex = if (prefs.customBackgroundScale == "fit") 1 else 0
                                        ) { i ->
                                            prefs.customBackgroundScale = if (i == 0) "crop" else "fit"
                                            PreviewTick.bump()
                                        })
                                    },
                                    showDivider = true,
                                )
                                BMKSettingsActionRow(
                                    title = tr("Position Picture"),
                                    subtitle = if (bgAdjust) tr("Drag the preview to move the picture, pinch to zoom it")
                                    else tr("Choose which part of the picture the keys sit on"),
                                    trailingText = if (bgAdjust) tr("Done") else tr("Adjust"),
                                    titleColor = if (bgAdjust) AccentBlue else null,
                                    onClick = { bgAdjust = !bgAdjust },
                                    showDivider = true,
                                )
                                BMKSettingsActionRow(
                                    title = tr("Reset Framing"),
                                    subtitle = tr("Back to the middle, no zoom"),
                                    onClick = {
                                        prefs.customBackgroundZoom = 1f
                                        prefs.customBackgroundOffsetX = 0f
                                        prefs.customBackgroundOffsetY = 0f
                                        PreviewTick.bump()
                                    },
                                    showDivider = true,
                                )
                                BMKSettingsSliderRow(
                                    title = tr("Background Transparency"),
                                    value = (80 - prefs.backgroundDim).toFloat(),
                                    valueRange = 0f..80f,
                                    onValueChange = { prefs.backgroundDim = 80 - it.toInt(); PreviewTick.bump() },
                                    valueDisplay = "${80 - prefs.backgroundDim}%",
                                    showDivider = false,
                                )
                            }
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }

                    // Only the store style that is live right now reports here (v7.71): the way
                    // into the Store moved up under Style, so this card has nothing to say when
                    // no store style is on.
                    if (prefs.themeMode == ThemeMode.STORE && prefs.activeStoreThemeId.isNotBlank()) {
                        item {
                            BMKGroupedCard {
                                val storeId = prefs.activeStoreThemeId
                                val name = remember(storeId) { BMKThemeRepository.bmkFindInstalled(context, storeId)?.name } ?: "Custom Theme"
                                BMKSettingsActionRow(title = tr("Active Theme"), trailingText = name, onClick = { onOpenStore() })
                            }
                        }
                        item { Spacer(Modifier.height(16.dp)) }
                    }

                    // Live preview
                    item {
                        val themeResolver = remember { KeyboardTheme(context) }
                        val base = remember(prefs.themeMode) { themeResolver.resolveBase(prefs.themeMode) }
                        val storeTheme = remember(prefs.themeMode, prefs.activeStoreThemeId) {
                            if (prefs.themeMode == ThemeMode.STORE && prefs.activeStoreThemeId.isNotBlank())
                                BMKThemeRepository.bmkFindInstalled(context, prefs.activeStoreThemeId)
                            else null
                        }
                        val previewTick = PreviewTick.value
                        val resolvedTheme = remember(base, storeTheme?.id, appearance, prefs.blueAccents, previewTick) {
                            val withStore = if (storeTheme != null) storeTheme.toThemeColors(base) else base
                            ThemeEngine.finish(ThemeEngine.apply(withStore, appearance), appearance, prefs.blueAccents)
                        }
                        val customActive = prefs.customBackgroundEnabled && prefs.customBackgroundPath.isNotBlank() && java.io.File(prefs.customBackgroundPath).isFile
                        // Decoded once per file version through the shared cache, not on every
                        // recomposition of this item (the old code decoded the whole photo here).
                        val customBg = remember(prefs.customBackgroundPath, prefs.backgroundStamp, customActive) {
                            if (customActive) com.bmcodz.keyboard.theme.KeyboardBackgrounds.bitmapAt(prefs.customBackgroundPath) else null
                        }
                        val effectiveBg = if (customActive) {
                            customBg
                        } else {
                            storeTheme?.let { BMKThemeApplier.bmkBackgroundBitmap(it) }
                                ?: com.bmcodz.keyboard.theme.KeyboardBackgrounds.bitmap(context, false)
                        }
                        val kfBitmap = remember(storeTheme?.id) { storeTheme?.let { BMKThemeApplier.bmkKeyFaceBitmap(it) } }
                        val bgContentScale = if (prefs.customBackgroundEnabled && prefs.customBackgroundPath.isNotBlank() && prefs.customBackgroundScale == "fit") {
                            ContentScale.Fit
                        } else ContentScale.Crop
                        KeyboardPreview(
                            prefs = prefs, config = appearance,
                            overrideTheme = resolvedTheme,
                            overrideBackgroundBitmap = effectiveBg,
                            overrideBackgroundContentScale = bgContentScale,
                            overrideKeyFaceBitmap = kfBitmap,
                            // The framing controls belong to his own picture only, and the preview
                            // takes the gestures while he is adjusting it.
                            backgroundEditable = customActive,
                            backgroundAdjust = bgAdjust && customActive,
                            backgroundOwnedByTheme = !customActive && storeTheme != null,
                            sizeKey = null,
                        )
                    }
                    item { Spacer(Modifier.height(16.dp)) }

                    item { KeyboardStyleSection(prefs, appearance, onAppearanceChange, showPreview = false) }
                    item { Spacer(Modifier.height(16.dp)) }

                    // Reset buttons
                    item {
                        BMKGroupedCard {
                            BMKSettingsActionRow(
                                title = tr("Reset Appearance"),
                                subtitle = tr("Appearance, glass, tints, key styles and custom background"),
                                titleColor = AccentRed,
                                onClick = {
                                    onOpenAlert(BMKAlertSpec(
                                        title = tr("Reset Appearance?"),
                                        message = tr("Returns the keyboard look to stock iOS defaults. Your own background photo will be removed."),
                                        confirmText = "Reset", dismissText = "Cancel", destructive = true,
                                        onConfirm = {
                                            prefs.customBackgroundEnabled = false
                                            prefs.customBackgroundPath = ""
                                            prefs.backgroundStamp = 0L
                                            java.io.File(context.filesDir, "custom_bg.jpg").delete()
                                            java.io.File(context.filesDir, "custom_bg.png").delete()
                                            onAppearanceChange(AppearanceConfig())
                                            com.bmcodz.keyboard.theme.KeyboardBackgrounds.clearCache()
                                            Toast.makeText(context, tr("Appearance reset"), Toast.LENGTH_SHORT).show()
                                        }
                                    ))
                                },
                                showDivider = true,
                            )
                            BMKSettingsActionRow(
                                title = tr("Reset Theme & Keyboard"),
                                subtitle = tr("Theme mode, active theme, keyboard size and position"),
                                titleColor = AccentRed,
                                onClick = {
                                    onOpenAlert(BMKAlertSpec(
                                        title = tr("Reset Theme & Keyboard?"),
                                        message = tr("Goes back to Match System theme with default keyboard size and position."),
                                        confirmText = "Reset", dismissText = "Cancel", destructive = true,
                                        onConfirm = {
                                            prefs.themeMode = ThemeMode.SYSTEM
                                            prefs.activeStoreThemeId = ""
                                            prefs.resetKeyboardWidth()
                                            com.bmcodz.keyboard.theme.KeyboardBackgrounds.clearCache()
                                            Toast.makeText(context, tr("Theme & keyboard reset"), Toast.LENGTH_SHORT).show()
                                        }
                                    ))
                                },
                                showDivider = false,
                            )
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }

                // ---- Per-subpage extras: motion & key font, layout tools and word lists,
                // setup links and backups, the real update check, clipboard clean-up ----
                if (id == "words") {
                    wordsPageItems(state = wordsState, dark = dark, dialogs = wordsDialogs)
                } else {
                    item {
                        BMKSettingsV6Extras(
                            id = id, prefs = prefs, dark = dark,
                            appearance = appearance,
                            onAppearanceChange = onAppearanceChange,
                            onOpenSheet = onOpenSheet,
                            onOpenAlert = onOpenAlert,
                            onOpenStore = onOpenStore,
                        )
                    }
                }
                // Landscape Height, Side Padding and Landscape Side Padding used to be drawn
                // a second time here by SizeExtrasSection: the same three sliders as the
                // POSITION card above, in the old glass style, with their own conversion. The
                // registry rows are the single copy now (SizeExtrasSection stays in
                // ExtraSettings as the reference it is), so one drag moves one number.

                item { Spacer(Modifier.navigationBarsPadding().height(118.dp)) }
            }

            // The shortcut editor is hosted here, outside the list, so scrolling can never take it
            // away from under the fingers (v7.36).
            if (id == "words") WordsEditorHost(wordsState, wordsDialogs)

            // Selection mode: a bar at the bottom does the deleting, and backing out cancels it.
            if (id == "words" && wordsState.selecting) {
                BackHandler { wordsState.exitSelection() }
                Box(Modifier.align(Alignment.BottomCenter)) {
                    WordsSelectionBar(
                        state = wordsState,
                        dark = dark,
                        onExport = {
                            // Only the selected ones, as the same container the full export writes.
                            val lines = wordsState.selected.sorted().mapNotNull { k ->
                                wordsState.shortcuts[k]?.let { "$k\t$it" }
                            }
                            if (lines.isNotEmpty()) shareShortcuts(lines.joinToString("\n"))
                        },
                        onDelete = {
                            onOpenAlert(BMKAlertSpec(
                                title = tr("Delete {0} shortcuts?").replace("{0}", wordsState.selected.size.toString()),
                                message = tr("They stop expanding in the keyboard. Built-in ones can come back from Restore."),
                                confirmText = "Delete", dismissText = "Cancel", destructive = true,
                            ) { deleteSelectedShortcuts() })
                        },
                    )
                }
            }

            // The iOS progress card, while the work is running and until it is done.
            wordsProgressTitle?.let { title ->
                WordsProgressCard(title = title, done = wordsProgress.first, total = wordsProgress.second)
            }

            // What the bar menu does, kept out of the popover so the five items read as one list.
            fun onWordsMenuPick(which: Int) {
                when (which) {
                    0 -> {
                        wordsState.exitSelection()
                        wordsState.editing = "" to ""
                    }
                    1 -> wordsImporter.launch(
                        arrayOf(
                            "application/x-bmkshortcuts", "text/plain",
                            "text/tab-separated-values", "text/comma-separated-values",
                            "application/octet-stream", "*/*",
                        )
                    )
                    2 -> exportShortcuts()
                    3 -> if (wordsState.shortcuts.isEmpty()) {
                        onOpenAlert(BMKAlertSpec(
                            title = "Nothing to Delete",
                            message = "There are no shortcuts yet.",
                            confirmText = "OK",
                        ))
                    } else {
                        wordsState.startSelection()
                    }
                    4 -> onOpenAlert(BMKAlertSpec(
                        title = "Delete All Shortcuts?",
                        message = tr("Every shortcut goes, including the ones that ship with the app. Restore Built-in Shortcuts brings those back."),
                        confirmText = "Delete All", dismissText = "Cancel", destructive = true,
                    ) { deleteAllShortcuts() })
                }
            }

            // iOS keeps the bar on screen for the whole page: the way back is always one tap,
            // the previous page's name sits next to the chevron, and only the centre title and
            // the hairline wait for the scroll.
            V7CompactBar(
                title = title,
                dark = dark,
                onBack = onBack,
                backTitle = tr("Settings"),
                titleVisible = subCollapsed,
                scrolled = subCollapsed,
                modifier = Modifier.align(Alignment.TopCenter),
                // The one bar-button item this page needs: an iPhone-style menu with Import and
                // Export, in the bar so it stays one tap away while the list scrolls (v7.36).
                trailing = if (id == "words") ({
                    Box(
                        Modifier
                            .padding(end = 2.dp)
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !wordsBusy && wordsProgressTitle == null) { wordsMenuOpen = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (wordsBusy) {
                            BMKActivityIndicator(color = v7Sub(dark), modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Filled.MoreVert, contentDescription = tr("More"), tint = v7Sub(dark), modifier = Modifier.size(18.dp))
                        }
                    }
                }) else if (category != null && SettingsRegistry.hasResettableRows(category)) ({
                    // Reset this page (v7.55): one bar button, one iPhone-style alert, and every
                    // registry row on the page goes back to what a fresh install would have. Only
                    // pages made of registry rows get it; the shortcut, word-list and diagnostics
                    // pages hold lists, not settings, so there is nothing there to reset.
                    Box(
                        Modifier
                            .padding(end = 2.dp)
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable {
                                onOpenAlert(
                                    BMKAlertSpec(
                                        title = tr("Reset {0}?").replace("{0}", title),
                                        message = tr("Every setting on this page goes back to its default. Downloaded content on it, like the emoji font, stays."),
                                        confirmText = "Reset",
                                        dismissText = "Cancel",
                                        destructive = true,
                                    ) { category?.let { SettingsRegistry.resetCategory(prefs, it, context) } }
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = tr("Reset"),
                            tint = v7Sub(dark),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }) else null,
            )

            // The bar menu as an iOS popover: a card hung under the "…" button, dismissed by a tap
            // anywhere else or by Back, instead of a sheet raised from the bottom (v7.42).
            if (wordsMenuOpen) {
                BackHandler { wordsMenuOpen = false }
                Box(
                    Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { wordsMenuOpen = false }
                )
                V7BarMenu(
                    items = listOf(
                        tr("Add Shortcut"),
                        tr("Import Shortcuts"),
                        tr("Export Shortcuts"),
                        tr("Delete Shortcuts"),
                        tr("Delete All Shortcuts"),
                    ),
                    destructive = setOf(3, 4),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        // Below the status bar and the 44 dp bar itself, so the card hangs from the
                        // button rather than over it.
                        .statusBarsPadding()
                        .padding(top = 50.dp, end = 12.dp),
                    onPick = { which ->
                        wordsMenuOpen = false
                        onWordsMenuPick(which)
                    },
                )
            }
    }
}

// ---------------------------------------------------------------- components

// ---------------------------------------------------------------- What's New

/**
 * The announcements rail above the quick toggles (v7.55).
 *
 * It used to be a pager of tall hero cards: a 100 dp banner, a 36 dp badge, a title, a subtitle,
 * an action label and a chevron, about 150 dp of the most valuable space on the page, spent on
 * something that is usually one line of news. The card is now the same shape as a Settings row
 * (a coloured tile, a title, one grey line), 56 dp tall, so it belongs to the page instead of
 * sitting on top of it, and the page gains about 90 dp back.
 *
 * The announcement's picture, when it has one, is cropped into the tile rather than shown as a
 * banner: one shape for every card, and the rail never grows or shrinks between items.
 */
@Composable
fun BMKWhatsNewCarousel(
    items: List<BMKWhatsNewItem>,
    onDismiss: (BMKWhatsNewItem) -> Unit,
    onTap: (BMKWhatsNewItem) -> Unit,
) {
    if (items.isEmpty()) return
    val dark = isSystemInDarkTheme()
    val cardBg = cardColor(dark)
    // The peek at the edges is what makes the pager compose the page on each side, so it stays.
    val pagerState = rememberPagerState(pageCount = { items.size })
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxWidth().wrapContentHeight(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        pageSpacing = 12.dp,
    ) { page ->
        val item = items[page % items.size]
        BMKWhatsNewCard(
            item = item, dark = dark, cardBg = cardBg,
            onDismiss = onDismiss, onTap = onTap,
        )
    }
    if (items.size > 1) {
        // A bar instead of dots: it says both "where am I" and "how many are left" in 3 dp of
        // height, where a row of 8 dp circles cost 8 dp and a padding block.
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { i, _ ->
                val on = pagerState.currentPage % items.size == i
                Box(
                    Modifier
                        .padding(horizontal = 2.dp)
                        .height(3.dp)
                        .width(if (on) 14.dp else 6.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (on) AccentBlue else textSecondary(dark).copy(alpha = 0.28f))
                )
            }
        }
    }
}

/** The tile colour for an announcement, by what tapping it opens. */
private fun whatsNewTint(actionType: String): Color = when (actionType) {
    "store", "store_tab", "theme", "sticker_pack" -> Color(0xFF5856D6)
    "font" -> Color(0xFFFF9500)
    "setting" -> Color(0xFF34C759)
    "url" -> Color(0xFF007AFF)
    else -> AccentBlue
}

/**
 * One announcement (v7.56).
 *
 * The single-row version put the title, the subtitle and the action label side by side, and at a
 * 393 dp width the title lost: it read "Welcome to BMKe…" with the subtitle cut the same way. So
 * the label moved under the text and the card grew to hold two lines of subtitle, which is the
 * shape a feature announcement actually needs: a heading, a sentence, and one thing to tap.
 *
 * The picture, when there is one, is cropped into the tile. One shape for every card means the
 * rail never changes height as you swipe.
 */
@Composable
private fun BMKWhatsNewCard(
    item: BMKWhatsNewItem,
    dark: Boolean,
    cardBg: Color,
    onDismiss: (BMKWhatsNewItem) -> Unit,
    onTap: (BMKWhatsNewItem) -> Unit,
) {
    val textP = textPrimary(dark)
    val textS = textSecondary(dark)
    var image by remember(item.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    // Decoded at the width it is drawn at, off the main thread, and kept in the image cache.
    val screenWidthPx = with(androidx.compose.ui.platform.LocalDensity.current) {
        androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.toPx().toInt()
    }
    if (item.imageUrl != null) {
        LaunchedEffect(item.imageUrl, screenWidthPx) {
            image = withContext(Dispatchers.IO) { fetchBitmap(item.imageUrl!!, screenWidthPx) }
        }
    }

    val actionType = item.actionType.ifBlank { if (item.actionUrl != null) "url" else "" }
    val badgeIcon: ImageVector = when (actionType) {
        "store", "store_tab", "theme", "sticker_pack" -> Icons.Filled.Star
        "font" -> Icons.Filled.Edit
        "setting" -> Icons.Filled.Settings
        "url" -> Icons.Filled.Info
        else -> Icons.Filled.Info
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(cardBg)
            .clickable { onTap(item) }
            .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(11.dp)).background(whatsNewTint(actionType)),
            contentAlignment = Alignment.Center,
        ) {
            if (image != null) {
                val shown = remember(image) { image!!.asImageBitmap() }
                Image(
                    bitmap = shown,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(badgeIcon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(top = 1.dp)) {
            Text(
                text = item.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = textP,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 19.sp,
            )
            if (item.subtitle.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = item.subtitle,
                    fontSize = 13.sp,
                    color = textS,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 17.sp,
                )
            }
            if (item.actionLabel.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = item.actionLabel,
                    fontSize = 13.sp,
                    color = AccentBlue,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
        if (item.dismissible) {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable { onDismiss(item) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = tr("Dismiss"),
                    tint = textS.copy(alpha = 0.5f),
                    modifier = Modifier.size(13.dp),
                )
            }
        } else {
            Spacer(Modifier.width(6.dp))
        }
    }
}

private data class BMKRowItem(val title: String, val route: String, val icon: ImageVector, val bgColor: Color)

@Composable
private fun BMKSectionHeader(title: String, dark: Boolean) {
    Text(
        com.bmcodz.keyboard.i18n.I18n.upper(tr(title)),
        style = TextStyle(fontWeight = FontWeight.Normal, fontSize = 13.sp, color = sectionHeaderColor(dark)),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
    )
}

// ---------------------------------------------------------------- registry card (data-driven)

@Composable
private fun BMKRegistryCard(
    specs: List<SettingSpec>,
    prefs: KeyboardPreferences,
    dark: Boolean,
    stateTick: Int,
    onOpenSheet: (BMKActionSheetSpec) -> Unit,
    onOpenStore: () -> Unit,
    alertSpec: (BMKAlertSpec) -> Unit,
    sheetSpec: (BMKActionSheetSpec) -> Unit,
    onOpenLanguagePicker: () -> Unit,
    appearance: AppearanceConfig? = null,
    onAppearanceChange: ((AppearanceConfig) -> Unit)? = null,
) {
    val _tick = stateTick
    val context = LocalContext.current
    // v7: the Appearance page draws through the same flat card and icon rows as the rest of
    // Settings, so the two do not look like two different apps. The old glass rendering below
    // stays as the reference it is and is no longer reached.
    if (specs.isNotEmpty()) {
        BMKSpecCard(
            specs = specs, prefs = prefs, dark = dark, stateTick = stateTick,
            onOpenSheet = onOpenSheet, onOpenStoreTab = { onOpenStore() },
            onOpenAlert = alertSpec, onOpenLanguagePicker = onOpenLanguagePicker,
            appearance = appearance, onAppearanceChange = onAppearanceChange,
        )
        return
    }
    BMKGroupedCard {
        specs.forEachIndexed { index, spec ->
            val isLast = index == specs.lastIndex
            when (val t = spec.type) {
                is SettingType.Toggle -> BMKSettingsToggleRow(
                    title = spec.title, subtitle = spec.subtitle,
                    checked = readBool(prefs, spec.key),
                    onCheckedChange = { v -> writeBool(prefs, spec.key, v) },
                    showDivider = !isLast,
                )
                is SettingType.Slider -> {
                    val current = readSlider(prefs, spec.key) ?: t.default
                    BMKSettingsSliderRow(
                        title = spec.title, value = current, valueRange = t.min..t.max,
                        onValueChange = { v -> writeSlider(prefs, spec.key, v) },
                        valueDisplay = when {
                            t.unit == "%" -> "${current.toInt()}%"
                            t.unit == " ms" -> "${current.toInt()} ms"
                            t.unit == "dp" -> "${current.toInt()}dp"
                            else -> "${current.toInt()}"
                        },
                        showDivider = !isLast,
                    )
                }
                is SettingType.Choice -> {
                    val keys = t.keys
                    val current = choiceKey(spec.key, readChoice(prefs, spec.key) ?: "")
                    BMKSettingsActionRow(
                        title = spec.title, subtitle = spec.subtitle,
                        trailingText = current.takeIf { it.isNotBlank() }?.let { choiceLabel(spec.key, it) },
                        onClick = {
                            onOpenSheet(BMKActionSheetSpec(
                                title = spec.title,
                                options = keys.map { choiceLabel(spec.key, it) },
                                selectedIndex = keys.indexOf(current),
                                // Sound packs are downloaded content, so the list ends where more
                                // of them come from (v7.70).
                                footerText = storeFooterFor(spec.key),
                                onFooter = { onOpenStore() },
                            ) { i ->
                                writeChoice(prefs, spec.key, keys[i])
                            })
                        },
                        showDivider = !isLast,
                    )
                }
                SettingType.Action -> BMKSettingsActionRow(
                    title = spec.title, subtitle = spec.subtitle,
                    trailingText = when (spec.key) {
                        "activeStoreThemeId" -> BMKThemeRepository.bmkFindInstalled(context, prefs.activeStoreThemeId)?.name ?: tr("Default")
                        "geminiModel" -> prefs.geminiModel
                        "aiProvider" -> if (prefs.aiProvider == "custom") "Custom" else "Gemini"
                        "spaceBarText" -> prefs.spaceBarText.ifBlank { "None" }
                        "customSymbols" -> prefs.customSymbols.ifBlank { "None" }
                        "translationTargetLang" -> com.bmcodz.keyboard.translate.TranslateLanguages.targetLabel(prefs.translationTargetLang)
                        "translationSourceLang" -> if (prefs.translationSourceLang == "auto") "Automatic" else prefs.translationSourceLang
                        "dictationEngine" -> prefs.dictationEngine.name
                        else -> null
                    },
                    onClick = {
                        when (spec.key) {
                            "activeStoreThemeId" -> onOpenStore()
                            "spaceBarText" -> alertSpec(BMKAlertSpec(
                                title = tr("Space Bar Text"), message = tr("Your own word on the space bar. Leave empty to remove."),
                                inputInitial = prefs.spaceBarText, inputHint = tr("Space"),
                                confirmText = "Save", dismissText = "Cancel",
                            ) { v -> prefs.spaceBarText = v.take(24) })
                            "customSymbols" -> alertSpec(BMKAlertSpec(
                                title = tr("Your Symbols"), message = tr("Up to 10 characters or emoji on the #+= page. Leave empty to remove."),
                                inputInitial = prefs.customSymbols, inputHint = "→✓°©§¶∞≈",
                                confirmText = "Save", dismissText = "Cancel",
                            ) { v -> prefs.customSymbols = KeyboardLayoutFactory.symbolList(v).joinToString("") })
                            "aiProvider" -> sheetSpec(BMKActionSheetSpec(
                                title = tr("AI Service"),
                                options = listOf(tr("Google Gemini")) + AiPresets.all.map { it.label },
                                selectedIndex = if (prefs.aiProvider == "custom") 1 + AiPresets.all.indexOfFirst { it.id == prefs.aiPreset } else 0,
                            ) { which ->
                                if (which == 0) prefs.aiProvider = "gemini"
                                else {
                                    val p = AiPresets.all[which - 1]
                                    if (p != AiPresets.byId(prefs.aiPreset)) {
                                        prefs.customAiBaseUrl = p.baseUrl; prefs.customAiModel = p.model
                                        prefs.customAiKey = ""; prefs.aiPreset = p.id
                                    }
                                    prefs.aiProvider = "custom"
                                }
                            })
                            "geminiApiKey" -> alertSpec(BMKAlertSpec(
                                title = tr("Gemini API Key"), message = tr("Paste your Google Gemini API key. Get one at aistudio.google.com/app/apikey."),
                                inputInitial = prefs.geminiApiKey, inputHint = "AIza…",
                                inputPassword = true, confirmText = "Save", dismissText = "Cancel",
                                neutralText = "Get Key",
                                onNeutral = {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/app/apikey")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                },
                            ) { raw ->
                                val k = raw.trim().replace(Regex("\\s+"), "")
                                if (k.isNotEmpty() && k.length >= 20) {
                                    prefs.geminiApiKey = k
                                    Toast.makeText(context, tr("API Key saved"), Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, tr("That key looks too short. Paste the full API key."), Toast.LENGTH_SHORT).show()
                                }
                            })
                            "geminiModel" -> alertSpec(BMKAlertSpec(
                                title = tr("Gemini Model"), message = tr("The model's name. Leave empty for the default."),
                                inputInitial = prefs.geminiModel, inputHint = "gemini-2.5-flash",
                                confirmText = "Save", dismissText = "Cancel",
                            ) { v -> prefs.geminiModel = v.trim() })
                            "customAiBaseUrl" -> alertSpec(BMKAlertSpec(
                                title = tr("Server Address"), message = tr("The address up to /v1."),
                                inputInitial = prefs.customAiBaseUrl, inputHint = "https://api.openai.com/v1",
                                confirmText = "Save", dismissText = "Cancel",
                            ) { v -> prefs.customAiBaseUrl = v.trim().trimEnd('/') })
                            "customAiModel" -> alertSpec(BMKAlertSpec(
                                title = "Model", message = tr("The model's name on that server, e.g. gpt-4o-mini, llama3.2."),
                                inputInitial = prefs.customAiModel, inputHint = "gpt-4o-mini",
                                confirmText = "Save", dismissText = "Cancel",
                            ) { v -> prefs.customAiModel = v.trim() })
                            "customAiKey" -> alertSpec(BMKAlertSpec(
                                title = tr("API Key"), message = tr("Only if the service needs one."),
                                inputInitial = prefs.customAiKey, inputHint = "sk-…",
                                inputPassword = true, confirmText = "Save", dismissText = "Cancel",
                            ) { raw ->
                                val k = raw.trim().replace(Regex("\\s+"), "")
                                prefs.customAiKey = k
                            })
                            "appLanguage", "activeLanguage" -> sheetSpec(BMKActionSheetSpec(
                                title = tr("App Language"),
                                options = listOf(tr("System Language")) + I18n.LANGUAGES.map { it.second },
                                selectedIndex = if (prefs.appLanguage == "system") 0 else 1 + I18n.LANGUAGES.indexOfFirst { it.first == prefs.appLanguage },
                            ) { which ->
                                val choice = if (which == 0) "system" else I18n.LANGUAGES[which - 1].first
                                prefs.appLanguage = choice
                                I18n.load(context, I18n.resolve(choice))
                                prefs.followAppLanguage(I18n.current)
                            })
                            "enabledLanguages" -> onOpenLanguagePicker()
                            "translationTargetLang" -> sheetSpec(BMKActionSheetSpec(
                                title = tr("Translate To"),
                                options = listOf(tr("Same as App Language")) + TranslateLanguages.codes.map { TranslateLanguages.name(it) },
                                selectedIndex = if (prefs.translationTargetLang == "app") 0 else 1 + TranslateLanguages.codes.indexOf(prefs.translationTargetLang).coerceAtLeast(0),
                            ) { which ->
                                prefs.translationTargetLang = if (which == 0) "app" else TranslateLanguages.codes[which - 1]
                            })
                            "translationSourceLang" -> sheetSpec(BMKActionSheetSpec(
                                title = tr("Translate From"),
                                options = listOf(tr("Automatic")) + TranslateLanguages.codes.map { TranslateLanguages.name(it) },
                                selectedIndex = if (prefs.translationSourceLang == "auto") 0 else 1 + TranslateLanguages.codes.indexOf(prefs.translationSourceLang).coerceAtLeast(0),
                            ) { which ->
                                prefs.translationSourceLang = if (which == 0) "auto" else TranslateLanguages.codes[which - 1]
                            })
                            "keyRemap", "customLongPress", "customHints" -> context.startActivity(
                                Intent(context, com.bmcodz.keyboard.settings.BMKKeyCustomizationActivity::class.java)
                            )
                            "toolbarTools" -> Toast.makeText(context, tr("Toolbar tools — open from the keyboard"), Toast.LENGTH_SHORT).show()
                            else -> Toast.makeText(context, tr("Coming soon"), Toast.LENGTH_SHORT).show()
                        }
                    },
                    showDivider = !isLast,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- entry point

@Composable
fun BMKSettingsEntry(prefs: KeyboardPreferences) {
    // The live language: a switch inside Settings has to re-read the labels and the direction
    // immediately, which is what the version counter gives us.
    val langVersion = I18n.languageVersion.value
    val lang = remember(langVersion) { I18n.current }
    // Settings uses one fixed type scale (the iOS point sizes). A phone set to a very large system
    // font would otherwise push a 16 pt row title past 20 pt and wrap every long label, which is
    // exactly what the list looked like. Past 1.15 the system setting is capped here, so the whole
    // Settings surface - pages, sheets and the Store dialog opened from it - keeps one scale.
    val base = androidx.compose.ui.platform.LocalDensity.current
    val settingsDensity = remember(base) {
        androidx.compose.ui.unit.Density(base.density, base.fontScale.coerceAtMost(1.15f))
    }
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides
            if (lang == "ar") androidx.compose.ui.unit.LayoutDirection.Rtl
            else androidx.compose.ui.unit.LayoutDirection.Ltr,
        androidx.compose.ui.platform.LocalDensity provides settingsDensity
    ) {
        androidx.compose.runtime.key(lang) {
            BMKSettingsScreen(prefs)
        }
    }
}

