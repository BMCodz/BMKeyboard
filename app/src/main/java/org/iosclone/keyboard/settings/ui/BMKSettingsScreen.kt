/*
 * BMKeyboard - Settings Screen (new)
 * Copyright (c) 2026 BMCodz
 * All rights reserved.
 *
 * This file is part of the BMKeyboard project by BMCodz.
 * Unauthorized copying, modification, or distribution is prohibited.
 */

package org.iosclone.keyboard.settings.ui

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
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
import kotlinx.coroutines.withContext
import org.iosclone.keyboard.i18n.I18n
import org.iosclone.keyboard.layout.KeyboardLayoutFactory
import org.iosclone.keyboard.layout.LanguageLayout
import org.iosclone.keyboard.settings.BMKWhatsNewItem
import org.iosclone.keyboard.settings.KeyboardPreferences
import org.iosclone.keyboard.settings.SettingCategory
import org.iosclone.keyboard.settings.SettingSpec
import org.iosclone.keyboard.settings.SettingType
import org.iosclone.keyboard.settings.SettingsRegistry
import org.iosclone.keyboard.settings.cached
import org.iosclone.keyboard.settings.dismiss
import org.iosclone.keyboard.settings.dismissedIds
import org.iosclone.keyboard.settings.fetch
import org.iosclone.keyboard.settings.fetchBitmap
import org.iosclone.keyboard.settings.readBool
import org.iosclone.keyboard.settings.readChoice
import org.iosclone.keyboard.settings.readSlider
import org.iosclone.keyboard.settings.save
import org.iosclone.keyboard.settings.writeBool
import org.iosclone.keyboard.settings.writeChoice
import org.iosclone.keyboard.settings.writeInt
import org.iosclone.keyboard.settings.writeSlider
import org.iosclone.keyboard.store.BMKStoreScreen
import org.iosclone.keyboard.store.BMKThemeApplier
import org.iosclone.keyboard.store.BMKThemeRepository
import org.iosclone.keyboard.theme.AppearanceConfig
import org.iosclone.keyboard.theme.AppearanceStore
import org.iosclone.keyboard.theme.KeyboardTheme
import org.iosclone.keyboard.theme.ThemeEngine
import org.iosclone.keyboard.theme.ThemeMode
import org.iosclone.keyboard.store.toThemeColors
import org.iosclone.keyboard.translate.TranslateLanguages
import org.iosclone.keyboard.writingtools.AiPresets

// ---------------------------------------------------------------- palette helpers

private val AccentBlue = Color(0xFF0A84FF)
private val AccentGreen = Color(0xFF34C759)
private val AccentRed = Color(0xFFFF3B30)

private fun bgColor(dark: Boolean) = if (dark) Color(0xFF000000) else Color(0xFFF2F2F7)
private fun cardColor(dark: Boolean) = if (dark) Color(0xFF1C1C1E) else Color.White
private fun textPrimary(dark: Boolean) = if (dark) Color.White else Color.Black
private fun textSecondary(dark: Boolean) = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
private fun searchBarColor(dark: Boolean) = if (dark) Color(0xFF1C1C1E) else Color(0xFFE9E9EA)
private fun sectionHeaderColor(dark: Boolean) = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
private fun iconBg(dark: Boolean) = if (dark) Color(0xFF8E8E93) else Color.Black

// ---------------------------------------------------------------- main screen

@Composable
fun BMKSettingsScreen(prefs: KeyboardPreferences) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()

    var stateTick by remember { mutableIntStateOf(0) }
    val listener = remember {
        SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> stateTick++ }
    }
    DisposableEffect(Unit) {
        val sp = context.getSharedPreferences("ios_keyboard_prefs", Context.MODE_PRIVATE)
        sp.registerOnSharedPreferenceChangeListener(listener)
        onDispose { sp.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    // The bar takes this page's colour, and its icons follow the page. One call covers the home
    // page and every subpage, because they are all drawn inside this composable.
    BMKStatusBar(dark)

    val appearanceStore = remember { AppearanceStore(context) }
    var appearanceConfig by remember { mutableStateOf(appearanceStore.load()) }

    val listState = rememberLazyListState()
    var query by remember { mutableStateOf("") }
    var subpage by remember { mutableStateOf<String?>(null) }
    var sheetSpec by remember { mutableStateOf<IOSActionSheetSpec?>(null) }
    var alertSpec by remember { mutableStateOf<IOSAlertSpec?>(null) }
    var showStore by remember { mutableStateOf(false) }
    var storeInitialTab by remember { mutableIntStateOf(0) }
    var showLanguagePicker by remember { mutableStateOf(false) }

    // The system back button walks the Settings stack instead of leaving the app: a subpage first,
    // then Settings itself. Only enabled while a subpage is open, so the home page's own handler
    // (which clears the search field) keeps working untouched. The store is a Dialog and already
    // closes itself on back.
    BackHandler(enabled = subpage != null) {
        subpage = null
    }

    // Consume a pending "open store tab" request (from SettingsActivity intent or the store button).
    LaunchedEffect(Unit) {
        val pending = SettingsStart.pendingStoreTab
        if (pending != null && pending > 0) {
            SettingsStart.pendingStoreTab = null
            storeInitialTab = pending
            showStore = true
        }
    }
    // Consume a pending "open subpage" request (from the sticker browser import button).
    LaunchedEffect(Unit) {
        val pendingImport = SettingsStart.pendingOpenStickerImport
        if (pendingImport != null) {
            SettingsStart.pendingOpenStickerImport = null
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
            )
          } else {
            // v7 home: the large title, the search field and the compact bar all live in
            // BMKSettingsV6Home, so this screen keeps only the subpage routing.
            BMKSettingsV6Home(
                prefs = prefs,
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
            )
        }

        sheetSpec?.let { spec -> IOSActionSheet(spec) { sheetSpec = null } }
        alertSpec?.let { spec -> IOSAlertDialog(spec) { alertSpec = null } }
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
            IOSMultiSelectSheet(
                title = "Keyboards",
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

@Composable
private fun BMKMainPage(
    prefs: KeyboardPreferences,
    dark: Boolean,
    stateTick: Int,
    listState: androidx.compose.foundation.lazy.LazyListState,
    query: String,
    onQuery: (String) -> Unit,
    appearance: AppearanceConfig,
    onOpenSubpage: (String) -> Unit,
    onOpenSheet: (IOSActionSheetSpec) -> Unit,
    onOpenStore: () -> Unit,
    onOpenLanguagePicker: () -> Unit,
    onOpenAlert: (IOSAlertSpec) -> Unit,
    onWhatsNewTap: (BMKWhatsNewItem) -> Unit,
) {
    val context = LocalContext.current
    val textP = textPrimary(dark)
    val textS = textSecondary(dark)
    val _tick = stateTick

    var whatsNew by remember { mutableStateOf<List<BMKWhatsNewItem>>(emptyList()) }
    LaunchedEffect(Unit) {
        val cachedItems = cached(context)
        if (!cachedItems.isNullOrEmpty()) whatsNew = cachedItems
        val fetched = withContext(Dispatchers.IO) { fetch() }
        if (fetched.isNotEmpty()) {
            whatsNew = fetched
            withContext(Dispatchers.IO) { save(context, fetched) }
        }
    }
    val dismissed = dismissedIds(context)
    val visibleWhatsNew = whatsNew.filter { it.id !in dismissed }

    val q = query.trim()
    val results = remember(q) {
        if (q.isBlank()) emptyList() else SettingsRegistry.search(q)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 40.dp, start = 16.dp, end = 16.dp),
    ) {
        item {
            Text(
                "Settings",
                style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 34.sp, color = textP),
                modifier = Modifier.padding(top = 8.dp, bottom = 12.dp, start = 4.dp)
            )
        }
        item { BMKSearchBar(query, onQuery, dark) }

        if (q.isBlank() && visibleWhatsNew.isNotEmpty()) {
            item {
                Spacer(Modifier.height(16.dp))
                BMKWhatsNewCarousel(
                    items = visibleWhatsNew,
                    onDismiss = { item ->
                        dismiss(context, item.id)
                        whatsNew = whatsNew.filter { it.id != item.id }
                    },
                    onTap = onWhatsNewTap,
                )
            }
        }

        if (q.isNotBlank()) {
            if (results.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text("No results", color = textS, fontSize = 15.sp)
                    }
                }
            } else {
                item { Spacer(Modifier.height(16.dp)) }
                item { BMKSectionHeader("RESULTS", dark) }
                item { Spacer(Modifier.height(8.dp)) }
                item {
                    BMKRegistryCard(
                        specs = results, prefs = prefs, dark = dark, stateTick = stateTick,
                        onOpenSheet = onOpenSheet, onOpenStore = onOpenStore,
                        alertSpec = onOpenAlert, sheetSpec = onOpenSheet,
                        onOpenLanguagePicker = onOpenLanguagePicker,
                    )
                }
            }
            item { Spacer(Modifier.navigationBarsPadding().height(118.dp)) }
            return@LazyColumn
        }

        item {
            Spacer(Modifier.height(16.dp))
            BMKQuickToggles(prefs, dark, stateTick)
        }

        item {
            Spacer(Modifier.height(24.dp))
            BMKSettingsSection(
                title = "KEYBOARD & TYPING",
                dark = dark,
                rows = listOf(
                    BMKRowItem("Keyboard & Size", "keyboard", Icons.Filled.KeyboardArrowRight, AccentBlue),
                    BMKRowItem("Typing & Corrections", "typing", Icons.Filled.Check, AccentBlue),
                    BMKRowItem("Languages & Layout", "languages", Icons.Filled.Home, AccentBlue),
                ),
                onNavigate = onOpenSubpage,
            )
        }

        item {
            Spacer(Modifier.height(24.dp))
            BMKSettingsSection(
                title = "APPEARANCE",
                dark = dark,
                rows = listOf(
                    BMKRowItem("BM Store", "store", Icons.Filled.Edit, iconBg(dark)),
                    BMKRowItem("Active Theme", "store", Icons.Filled.Favorite, iconBg(dark)),
                    BMKRowItem("Appearance & Style", "appearance", Icons.Filled.Edit, iconBg(dark)),
                ),
                onNavigate = onOpenSubpage,
            )
        }

        item {
            Spacer(Modifier.height(24.dp))
            BMKSettingsSection(
                title = "TOOLS & FEATURES",
                dark = dark,
                rows = listOf(
                    BMKRowItem("Emoji & Stickers", "emoji", Icons.Filled.Star, iconBg(dark)),
                    BMKRowItem("Clipboard", "clipboard", Icons.Filled.List, iconBg(dark)),
                    BMKRowItem("Voice Input", "dictation", Icons.Filled.Phone, iconBg(dark)),
                    BMKRowItem("Translate", "translate", Icons.Filled.Home, iconBg(dark)),
                    BMKRowItem("Writing Tools", "writing", Icons.Filled.Edit, iconBg(dark)),
                ),
                onNavigate = onOpenSubpage,
            )
        }

        item {
            Spacer(Modifier.height(24.dp))
            BMKSettingsSection(
                title = "SYSTEM & PRIVACY",
                dark = dark,
                rows = listOf(
                    BMKRowItem("Software Update", "update", Icons.Filled.Refresh, AccentBlue),
                    BMKRowItem("Data & Backup", "data", Icons.Filled.Lock, AccentBlue),
                    BMKRowItem("Privacy", "privacy", Icons.Filled.Lock, AccentBlue),
                    BMKRowItem("Credits", "credits", Icons.Filled.Refresh, AccentBlue),
                ),
                onNavigate = onOpenSubpage,
                onSpecialAction = { route ->
                    when (route) {
                        "privacy" -> onOpenAlert(IOSAlertSpec(
                            title = "Privacy Guarantee",
                            message = "Typing, learned words and clipboard history stay on your phone. No analytics, no tracking."
                        ))
                        "credits" -> onOpenAlert(IOSAlertSpec(
                            title = "Credits",
                            message = "Built by qxmcu.\n\nThe bottom-gap fix, German keyboard, auto-capitalization and settings dialog work come from Coopsec161's fork."
                        ))
                    }
                },
            )
        }

        item { Spacer(Modifier.navigationBarsPadding().height(118.dp)) }
    }
}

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
    onOpenSheet: (IOSActionSheetSpec) -> Unit,
    onOpenStore: () -> Unit,
    onOpenAlert: (IOSAlertSpec) -> Unit,
    onOpenLanguagePicker: () -> Unit,
) {
    val context = LocalContext.current
    val bg = bgColor(dark)
    val textP = textPrimary(dark)

    val pickImageLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val ctx = context
            val mime = ctx.contentResolver.getType(uri) ?: "image/jpeg"
            val ext = mime.substringAfterLast("/").takeIf { it.isNotBlank() } ?: "jpg"
            val dest = java.io.File(ctx.filesDir, "custom_bg.$ext")
            ctx.contentResolver.openInputStream(uri)?.use { inp ->
                dest.outputStream().use { out -> inp.copyTo(out) }
            }
            prefs.customBackgroundPath = dest.absolutePath
            prefs.backgroundStamp = System.currentTimeMillis()
        }
    }

    if (id == "store") {
        LaunchedEffect(Unit) { onOpenStore() }
        LaunchedEffect(Unit) { onBack() }
        return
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
        "appearance" -> "Appearance & Style"
        "keyboard" -> "Keyboard & Size"
        "sounds" -> "Sound & Haptics"
        "typing" -> "Typing & Corrections"
        "languages" -> "Languages & Layout"
        "clipboard" -> "Clipboard"
        "tools" -> "Toolbar Tools"
        "translate" -> "Translate"
        "dictation" -> "Dictation"
        "writing" -> "Writing Tools"
        "emoji" -> "Emoji & Stickers"
        "update" -> "Software Update"
        "data" -> "Data & Backup"
        "words" -> "Text Replacement & Word Lists"
        else -> category?.title ?: "Settings"
    }

    // Subpage section header text (override the category name for EMOJI so it does not duplicate the page title)
    val sectionHeaderTitle: String = when (id) {
        "emoji" -> "Emoji Options"
        else -> category?.title ?: "Settings"
    }

    val specs = remember(id) {
        if (category != null) SettingsRegistry.byCategory(category) else emptyList()
    }

    // The same shape as the home page: a large title that scrolls away and a compact bar that
    // takes over, so every Settings page behaves the same way.
    val subListState = rememberLazyListState()
    val subCollapsed by remember {
        derivedStateOf {
            subListState.firstVisibleItemIndex > 0 || subListState.firstVisibleItemScrollOffset > 30
        }
    }

    Box(Modifier.fillMaxSize().background(bg)) {
        LazyColumn(
            state = subListState,
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            // No horizontal padding on the page: the v7 cards, the preview and the glass
            // cards all carry their own 16 dp, so a 16 dp page padding inset every subpage
            // twice as far as the home page and left a wide empty gutter.
            contentPadding = PaddingValues(bottom = 40.dp),
        ) {
            item {
                Text(
                    title,
                    fontSize = V7Type.largeTitle,
                    fontWeight = FontWeight.Bold,
                    color = textP,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)
                )
            }
            item { Spacer(Modifier.height(4.dp)) }

                if (id == "keyboard") {
                    item { KeyboardPreview(prefs, appearance, sizeKey = null) }
                    item { Spacer(Modifier.height(16.dp)) }
                }

                if (id == "emoji") {
                    item { StickerSettingsSection(onOpenStore = onOpenStore) }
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
                    item { BMKSectionHeader("APPEARANCE", dark) }
                    item { Spacer(Modifier.height(8.dp)) }
                    val appearanceSpecs = specs.filter { it.key != "activeStoreThemeId" && it.key != "customBackgroundEnabled" }
                    item {
                        BMKRegistryCard(
                            specs = appearanceSpecs, prefs = prefs, dark = dark, stateTick = stateTick,
                            onOpenSheet = onOpenSheet, onOpenStore = onOpenStore,
                            alertSpec = onOpenAlert, sheetSpec = onOpenSheet,
                            onOpenLanguagePicker = onOpenLanguagePicker,
                        )
                    }
                    item { Spacer(Modifier.height(16.dp)) }

                    // Custom Background
                    item { BMKSectionHeader("CUSTOM BACKGROUND", dark) }
                    item { Spacer(Modifier.height(8.dp)) }
                    item {
                        IOSGroupedCard {
                            IOSSettingsToggleRow(
                                title = "Custom Background",
                                subtitle = "Use your own photo behind the keys",
                                checked = prefs.customBackgroundEnabled,
                                onCheckedChange = { prefs.customBackgroundEnabled = it },
                                showDivider = prefs.customBackgroundEnabled,
                            )
                            if (prefs.customBackgroundEnabled) {
                                IOSSettingsActionRow(
                                    title = "Choose Image",
                                    trailingText = if (prefs.customBackgroundPath.isBlank()) "None" else java.io.File(prefs.customBackgroundPath).name,
                                    onClick = { pickImageLauncher.launch(arrayOf("image/*")) },
                                    showDivider = true,
                                )
                                IOSSettingsActionRow(
                                    title = "Scale Mode",
                                    trailingText = if (prefs.customBackgroundScale == "fit") "Fit" else "Crop",
                                    onClick = {
                                        onOpenSheet(IOSActionSheetSpec(
                                            title = "Scale Mode",
                                            options = listOf("Crop", "Fit"),
                                            selectedIndex = if (prefs.customBackgroundScale == "fit") 1 else 0
                                        ) { i -> prefs.customBackgroundScale = if (i == 0) "crop" else "fit" })
                                    },
                                    showDivider = true,
                                )
                                IOSSettingsSliderRow(
                                    title = "Background Transparency",
                                    value = (80 - prefs.backgroundDim).toFloat(),
                                    valueRange = 0f..80f,
                                    onValueChange = { prefs.backgroundDim = 80 - it.toInt() },
                                    valueDisplay = "${80 - prefs.backgroundDim}%",
                                    showDivider = false,
                                )
                            }
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }

                    // Store theme conditional row
                    item {
                        IOSGroupedCard {
                            val themeMode = prefs.themeMode
                            val storeId = prefs.activeStoreThemeId
                            when {
                                themeMode == ThemeMode.STORE && storeId.isNotBlank() -> {
                                    val name = remember(storeId) { BMKThemeRepository.bmkFindInstalled(context, storeId)?.name } ?: "Custom Theme"
                                    IOSSettingsActionRow(title = "Active Theme", trailingText = name, onClick = { onOpenStore() })
                                }
                                themeMode == ThemeMode.STORE -> {
                                    IOSSettingsActionRow(title = "Choose a Theme in Store", onClick = { onOpenStore() })
                                }
                                else -> {
                                    IOSSettingsActionRow(title = "Get More Themes in Store", onClick = { onOpenStore() })
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }

                    // Live preview
                    item {
                        val themeResolver = remember { KeyboardTheme(context) }
                        val base = remember(prefs.themeMode) { themeResolver.resolveBase(prefs.themeMode) }
                        val storeTheme = remember(prefs.themeMode, prefs.activeStoreThemeId) {
                            if (prefs.themeMode == ThemeMode.STORE && prefs.activeStoreThemeId.isNotBlank())
                                BMKThemeRepository.bmkFindInstalled(context, prefs.activeStoreThemeId)
                            else null
                        }
                        val resolvedTheme = remember(base, storeTheme?.id, appearance) {
                            val withStore = if (storeTheme != null) storeTheme.toThemeColors(base) else base
                            ThemeEngine.finish(ThemeEngine.apply(withStore, appearance), appearance, prefs.blueAccents)
                        }
                        val customActive = prefs.customBackgroundEnabled && prefs.customBackgroundPath.isNotBlank() && java.io.File(prefs.customBackgroundPath).isFile
                        // Decoded once per file version through the shared cache, not on every
                        // recomposition of this item (the old code decoded the whole photo here).
                        val customBg = remember(prefs.customBackgroundPath, prefs.backgroundStamp, customActive) {
                            if (customActive) org.iosclone.keyboard.theme.KeyboardBackgrounds.bitmapAt(prefs.customBackgroundPath) else null
                        }
                        val effectiveBg = if (customActive) {
                            customBg
                        } else {
                            storeTheme?.let { BMKThemeApplier.bmkBackgroundBitmap(it) }
                                ?: org.iosclone.keyboard.theme.KeyboardBackgrounds.bitmap(context, false)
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
                            sizeKey = null,
                        )
                    }
                    item { Spacer(Modifier.height(16.dp)) }

                    item { KeyboardStyleSection(prefs, appearance, onAppearanceChange, showPreview = false) }
                    item { Spacer(Modifier.height(16.dp)) }

                    // Reset buttons
                    item {
                        IOSGroupedCard {
                            IOSSettingsActionRow(
                                title = "Reset Appearance",
                                subtitle = "Appearance, glass, tints, key styles and custom background",
                                titleColor = AccentRed,
                                onClick = {
                                    onOpenAlert(IOSAlertSpec(
                                        title = "Reset Appearance?",
                                        message = "Returns the keyboard look to stock iOS defaults. Your own background photo will be removed.",
                                        confirmText = "Reset", dismissText = "Cancel", destructive = true,
                                        onConfirm = {
                                            prefs.customBackgroundEnabled = false
                                            prefs.customBackgroundPath = ""
                                            prefs.backgroundStamp = 0L
                                            java.io.File(context.filesDir, "custom_bg.jpg").delete()
                                            java.io.File(context.filesDir, "custom_bg.png").delete()
                                            onAppearanceChange(AppearanceConfig())
                                            org.iosclone.keyboard.theme.KeyboardBackgrounds.clearCache()
                                            Toast.makeText(context, "Appearance reset", Toast.LENGTH_SHORT).show()
                                        }
                                    ))
                                },
                                showDivider = true,
                            )
                            IOSSettingsActionRow(
                                title = "Reset Theme & Keyboard",
                                subtitle = "Theme mode, active theme, keyboard size and position",
                                titleColor = AccentRed,
                                onClick = {
                                    onOpenAlert(IOSAlertSpec(
                                        title = "Reset Theme & Keyboard?",
                                        message = "Goes back to Match System theme with default keyboard size and position.",
                                        confirmText = "Reset", dismissText = "Cancel", destructive = true,
                                        onConfirm = {
                                            prefs.themeMode = ThemeMode.SYSTEM
                                            prefs.activeStoreThemeId = ""
                                            prefs.resetKeyboardWidth()
                                            org.iosclone.keyboard.theme.KeyboardBackgrounds.clearCache()
                                            Toast.makeText(context, "Theme & keyboard reset", Toast.LENGTH_SHORT).show()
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
                item {
                    BMKSettingsV6Extras(
                        id = id, prefs = prefs, dark = dark,
                        appearance = appearance,
                        onAppearanceChange = onAppearanceChange,
                        onOpenSheet = onOpenSheet,
                        onOpenAlert = onOpenAlert,
                    )
                }
                // Landscape Height, Side Padding and Landscape Side Padding used to be drawn
                // a second time here by SizeExtrasSection: the same three sliders as the
                // POSITION card above, in the old glass style, with their own conversion. The
                // registry rows are the single copy now (SizeExtrasSection stays in
                // ExtraSettings as the reference it is), so one drag moves one number.

                item { Spacer(Modifier.navigationBarsPadding().height(118.dp)) }
            }

            AnimatedVisibility(
                visible = subCollapsed,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(120)),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                V7CompactBar(
                    title = title,
                    dark = dark,
                    onBack = onBack,
                )
            }
    }
}

// ---------------------------------------------------------------- components

@Composable
private fun BMKSearchBar(query: String, onQuery: (String) -> Unit, dark: Boolean) {
    val bg = searchBarColor(dark)
    val textP = textPrimary(dark)
    val textS = textSecondary(dark)
    Box(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(10.dp)).background(bg)) {
        Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = textS, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            BasicTextField(
                value = query, onValueChange = onQuery, singleLine = true,
                textStyle = TextStyle(color = textP, fontSize = 17.sp),
                cursorBrush = SolidColor(textP),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (query.isEmpty()) Text("Search", color = textS, fontSize = 17.sp)
                    inner()
                }
            )
        }
    }
}

// ---------------------------------------------------------------- What's New carousel

@Composable
fun BMKWhatsNewCarousel(
    items: List<BMKWhatsNewItem>,
    onDismiss: (BMKWhatsNewItem) -> Unit,
    onTap: (BMKWhatsNewItem) -> Unit,
) {
    if (items.isEmpty()) return
    val dark = isSystemInDarkTheme()
    val cardBg = cardColor(dark)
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
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            items.forEachIndexed { i, _ ->
                val on = pagerState.currentPage % items.size == i
                Box(
                    Modifier.size(8.dp).clip(CircleShape)
                        .background(if (on) AccentBlue else textSecondary(dark).copy(alpha = 0.3f))
                )
            }
        }
    }
}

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
    if (item.imageUrl != null) {
        LaunchedEffect(item.imageUrl) {
            image = withContext(Dispatchers.IO) { fetchBitmap(item.imageUrl!!) }
        }
    }

    // Pick an icon for the leading badge based on the action type
    val actionType = item.actionType.ifBlank { if (item.actionUrl != null) "url" else "" }
    val badgeIcon: ImageVector = when (actionType) {
        "store", "store_tab", "theme", "sticker_pack" -> Icons.Filled.Star
        "font" -> Icons.Filled.Edit
        "setting" -> Icons.Filled.Edit
        "url" -> Icons.Filled.Search
        else -> Icons.Filled.Refresh
    }

    Box(
        modifier = Modifier
            // The page gives this card its 16 dp margins; the card takes the rest of the
            // width, like a Settings card, instead of stopping at 280 dp and leaving the
            // next one visible beside it.
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(cardBg)
            .clickable { onTap(item) }
    ) {
        Column(Modifier.fillMaxWidth()) {
            image?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.height(100.dp).fillMaxWidth()
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(AccentBlue),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(badgeIcon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = textP,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = if (item.dismissible) 24.dp else 0.dp),
                    )
                    if (item.subtitle.isNotEmpty()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.subtitle,
                            fontSize = 13.sp,
                            color = textS,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (item.actionLabel.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = item.actionLabel,
                            fontSize = 12.sp,
                            color = AccentBlue,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = textS.copy(alpha = 0.5f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (item.dismissible) {
            Text(
                "✕",
                fontSize = 14.sp,
                color = textS,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .clip(CircleShape)
                    .background(cardBg.copy(alpha = 0.85f))
                    .clickable { onDismiss(item) }
                    .padding(4.dp),
            )
        }
    }
}

@Composable
private fun BMKQuickToggles(prefs: KeyboardPreferences, dark: Boolean, stateTick: Int) {
    val _tick = stateTick
    val keys = listOf("soundEnabled", "hapticsEnabled", "autocorrectEnabled", "predictiveTextEnabled")
    val titles = listOf("Sound", "Haptics", "Auto-Correction", "Predictive Text")
    Column(Modifier.fillMaxWidth()) {
        BMKSectionHeader("QUICK TOGGLES", dark)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(cardColor(dark))
        ) {
            keys.zip(titles).forEachIndexed { idx, (key, title) ->
                BMKToggleRow(title, readBool(prefs, key), { v -> writeBool(prefs, key, v) }, dark)
                if (idx != keys.lastIndex) BMKSeparator(dark, hasIcon = false)
            }
        }
    }
}

@Composable
private fun BMKToggleRow(title: String, value: Boolean, onChange: (Boolean) -> Unit, dark: Boolean) {
    Row(
        Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = TextStyle(fontSize = 17.sp, color = textPrimary(dark)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = value, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = AccentGreen, checkedThumbColor = Color.White,
                uncheckedTrackColor = if (dark) Color(0xFF39393D) else Color(0xFFE9E9EA),
                uncheckedThumbColor = Color.White,
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

private data class BMKRowItem(val title: String, val route: String, val icon: ImageVector, val bgColor: Color)

@Composable
private fun BMKSettingsSection(
    title: String,
    dark: Boolean,
    rows: List<BMKRowItem>,
    onNavigate: (String) -> Unit,
    onSpecialAction: ((String) -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth()) {
        BMKSectionHeader(title, dark)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(cardColor(dark))) {
            rows.forEachIndexed { index, row ->
                BMKSettingsRow(row.title, row.icon, row.bgColor, dark) {
                    if (onSpecialAction != null && (row.route == "privacy" || row.route == "credits")) {
                        onSpecialAction(row.route)
                    } else {
                        onNavigate(row.route)
                    }
                }
                if (index < rows.size - 1) BMKSeparator(dark, hasIcon = true)
            }
        }
    }
}

@Composable
private fun BMKSectionHeader(title: String, dark: Boolean) {
    Text(
        title.uppercase(),
        style = TextStyle(fontWeight = FontWeight.Normal, fontSize = 13.sp, color = sectionHeaderColor(dark)),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
    )
}

@Composable
private fun BMKSettingsRow(
    title: String, icon: ImageVector, bgColor: Color, dark: Boolean, onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(50.dp).clickable { onClick() }.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(29.dp).clip(RoundedCornerShape(7.dp)).background(bgColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(title, style = TextStyle(fontSize = 17.sp, color = textPrimary(dark)), modifier = Modifier.weight(1f))
        Icon(
            Icons.Filled.KeyboardArrowRight, contentDescription = null,
            modifier = Modifier.size(18.dp), tint = textSecondary(dark).copy(alpha = 0.5f)
        )
    }
}

@Composable
private fun BMKSeparator(dark: Boolean, hasIcon: Boolean) {
    HorizontalDivider(
        color = textSecondary(dark).copy(alpha = 0.5f), thickness = 0.5.dp,
        modifier = if (hasIcon) Modifier.padding(start = 57.dp, end = 16.dp)
        else Modifier.padding(start = 16.dp, end = 16.dp)
    )
}

// ---------------------------------------------------------------- registry card (data-driven)

@Composable
private fun BMKRegistryCard(
    specs: List<SettingSpec>,
    prefs: KeyboardPreferences,
    dark: Boolean,
    stateTick: Int,
    onOpenSheet: (IOSActionSheetSpec) -> Unit,
    onOpenStore: () -> Unit,
    alertSpec: (IOSAlertSpec) -> Unit,
    sheetSpec: (IOSActionSheetSpec) -> Unit,
    onOpenLanguagePicker: () -> Unit,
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
        )
        return
    }
    IOSGroupedCard {
        specs.forEachIndexed { index, spec ->
            val isLast = index == specs.lastIndex
            when (val t = spec.type) {
                is SettingType.Toggle -> IOSSettingsToggleRow(
                    title = spec.title, subtitle = spec.subtitle,
                    checked = readBool(prefs, spec.key),
                    onCheckedChange = { v -> writeBool(prefs, spec.key, v) },
                    showDivider = !isLast,
                )
                is SettingType.Slider -> {
                    val current = readSlider(prefs, spec.key) ?: t.default
                    IOSSettingsSliderRow(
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
                    val options = t.options
                    IOSSettingsActionRow(
                        title = spec.title, subtitle = spec.subtitle,
                        trailingText = readChoice(prefs, spec.key)?.let { labelForChoice(spec.key, it) }?.takeIf { it.isNotBlank() },
                        onClick = {
                            onOpenSheet(IOSActionSheetSpec(
                                title = spec.title, options = options,
                                selectedIndex = options.indexOfFirst { it == labelForChoice(spec.key, readChoice(prefs, spec.key) ?: "") },
                            ) { i ->
                                if (spec.key == "clipboardExpiryMinutes") {
                                    val mins = when (options[i]) {
                                        "Never" -> 0
                                        "After 5 Minutes" -> 5
                                        "After 15 Minutes" -> 15
                                        "After 1 Hour" -> 60
                                        "After 1 Day" -> 1440
                                        "After 1 Week" -> 10080
                                        else -> 0
                                    }
                                    writeInt(prefs, spec.key, mins)
                                } else {
                                    writeChoice(prefs, spec.key, choiceValue(spec.key, options[i]))
                                }
                            })
                        },
                        showDivider = !isLast,
                    )
                }
                SettingType.Action -> IOSSettingsActionRow(
                    title = spec.title, subtitle = spec.subtitle,
                    trailingText = when (spec.key) {
                        "activeStoreThemeId" -> BMKThemeRepository.bmkFindInstalled(context, prefs.activeStoreThemeId)?.name ?: "Default"
                        "geminiModel" -> prefs.geminiModel
                        "aiProvider" -> if (prefs.aiProvider == "custom") "Custom" else "Gemini"
                        "spaceBarText" -> prefs.spaceBarText.ifBlank { "None" }
                        "customSymbols" -> prefs.customSymbols.ifBlank { "None" }
                        "translationTargetLang" -> prefs.translationTargetLang
                        "translationSourceLang" -> if (prefs.translationSourceLang == "auto") "Automatic" else prefs.translationSourceLang
                        "dictationEngine" -> prefs.dictationEngine.name
                        else -> null
                    },
                    onClick = {
                        when (spec.key) {
                            "activeStoreThemeId" -> onOpenStore()
                            "spaceBarText" -> alertSpec(IOSAlertSpec(
                                title = "Space Bar Text", message = "Your own word on the space bar. Leave empty to remove.",
                                inputInitial = prefs.spaceBarText, inputHint = "Space",
                                confirmText = "Save", dismissText = "Cancel",
                            ) { v -> prefs.spaceBarText = v.take(24) })
                            "customSymbols" -> alertSpec(IOSAlertSpec(
                                title = "Your Symbols", message = "Up to 10 characters or emoji on the #+= page. Leave empty to remove.",
                                inputInitial = prefs.customSymbols, inputHint = "→✓°©§¶∞≈",
                                confirmText = "Save", dismissText = "Cancel",
                            ) { v -> prefs.customSymbols = KeyboardLayoutFactory.symbolList(v).joinToString("") })
                            "aiProvider" -> sheetSpec(IOSActionSheetSpec(
                                title = "AI Service",
                                options = listOf("Google Gemini") + AiPresets.all.map { it.label },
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
                            "geminiApiKey" -> alertSpec(IOSAlertSpec(
                                title = "Gemini API Key", message = "Paste your Google Gemini API key. Get one at aistudio.google.com/app/apikey.",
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
                                    Toast.makeText(context, "API Key saved", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "That key looks too short. Paste the full API key.", Toast.LENGTH_SHORT).show()
                                }
                            })
                            "geminiModel" -> alertSpec(IOSAlertSpec(
                                title = "Gemini Model", message = "The model's name. Leave empty for the default.",
                                inputInitial = prefs.geminiModel, inputHint = "gemini-2.5-flash",
                                confirmText = "Save", dismissText = "Cancel",
                            ) { v -> prefs.geminiModel = v.trim() })
                            "customAiBaseUrl" -> alertSpec(IOSAlertSpec(
                                title = "Server Address", message = "The address up to /v1.",
                                inputInitial = prefs.customAiBaseUrl, inputHint = "https://api.openai.com/v1",
                                confirmText = "Save", dismissText = "Cancel",
                            ) { v -> prefs.customAiBaseUrl = v.trim().trimEnd('/') })
                            "customAiModel" -> alertSpec(IOSAlertSpec(
                                title = "Model", message = "The model's name on that server, e.g. gpt-4o-mini, llama3.2.",
                                inputInitial = prefs.customAiModel, inputHint = "gpt-4o-mini",
                                confirmText = "Save", dismissText = "Cancel",
                            ) { v -> prefs.customAiModel = v.trim() })
                            "customAiKey" -> alertSpec(IOSAlertSpec(
                                title = "API Key", message = "Only if the service needs one.",
                                inputInitial = prefs.customAiKey, inputHint = "sk-…",
                                inputPassword = true, confirmText = "Save", dismissText = "Cancel",
                            ) { raw ->
                                val k = raw.trim().replace(Regex("\\s+"), "")
                                prefs.customAiKey = k
                            })
                            "appLanguage", "activeLanguage" -> sheetSpec(IOSActionSheetSpec(
                                title = "App Language",
                                options = listOf("System Language") + I18n.LANGUAGES.map { it.second },
                                selectedIndex = if (prefs.appLanguage == "system") 0 else 1 + I18n.LANGUAGES.indexOfFirst { it.first == prefs.appLanguage },
                            ) { which ->
                                val choice = if (which == 0) "system" else I18n.LANGUAGES[which - 1].first
                                prefs.appLanguage = choice
                                I18n.load(context, I18n.resolve(choice))
                                prefs.followAppLanguage(I18n.current)
                            })
                            "enabledLanguages" -> onOpenLanguagePicker()
                            "translationTargetLang" -> sheetSpec(IOSActionSheetSpec(
                                title = "Translate To",
                                options = listOf("Same as App Language") + TranslateLanguages.codes.map { TranslateLanguages.name(it) },
                                selectedIndex = if (prefs.translationTargetLang == "app") 0 else 1 + TranslateLanguages.codes.indexOf(prefs.translationTargetLang).coerceAtLeast(0),
                            ) { which ->
                                prefs.translationTargetLang = if (which == 0) "app" else TranslateLanguages.codes[which - 1]
                            })
                            "translationSourceLang" -> sheetSpec(IOSActionSheetSpec(
                                title = "Translate From",
                                options = listOf("Automatic") + TranslateLanguages.codes.map { TranslateLanguages.name(it) },
                                selectedIndex = if (prefs.translationSourceLang == "auto") 0 else 1 + TranslateLanguages.codes.indexOf(prefs.translationSourceLang).coerceAtLeast(0),
                            ) { which ->
                                prefs.translationSourceLang = if (which == 0) "auto" else TranslateLanguages.codes[which - 1]
                            })
                            "keyRemap", "customLongPress", "customHints" -> context.startActivity(
                                Intent(context, org.iosclone.keyboard.settings.KeyCustomizationActivity::class.java)
                            )
                            "toolbarTools" -> Toast.makeText(context, "Toolbar tools — open from the keyboard", Toast.LENGTH_SHORT).show()
                            else -> Toast.makeText(context, "Coming soon", Toast.LENGTH_SHORT).show()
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
    var lang by remember { mutableStateOf(I18n.current) }
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides
            if (lang == "ar") androidx.compose.ui.unit.LayoutDirection.Rtl
            else androidx.compose.ui.unit.LayoutDirection.Ltr
    ) {
        androidx.compose.runtime.key(lang) {
            BMKSettingsScreen(prefs)
        }
    }
}

private fun choiceValue(key: String, label: String): String = when (key) {
    "themeMode" -> when (label) {
        "Match System" -> "SYSTEM"; "iOS Light" -> "LIGHT"; "iOS Dark" -> "DARK"; "Custom Theme" -> "STORE"; else -> label
    }
    "oneHandedMode" -> when (label) {
        "Off" -> "NORMAL"; "Left" -> "LEFT_DOCKED"; "Right" -> "RIGHT_DOCKED"; else -> label
    }
    "dictationEngine" -> when (label) {
        "Automatic (offline model if downloaded, else Google)" -> "AUTO"
        "Offline (Vosk, private, no internet)" -> "OFFLINE"
        "Google speech service" -> "GOOGLE"
        else -> label
    }
    "soundPack" -> when (label) {
        "iOS" -> "ios"; "Soft" -> "soft"; "Typewriter" -> "typewriter"; "Mechanical" -> "mechanical"; "Bubble" -> "bubble"; else -> label
    }
    "hapticPattern" -> when (label) {
        "iOS Tick" -> "ios"; "Crisp" -> "crisp"; "Soft" -> "soft"; "Strong" -> "strong"; "Double Tap" -> "double"; "Custom" -> "custom"; else -> label
    }
    "popupOrder" -> when (label) {
        "Hint First" -> "hint"; "Accents First" -> "accents"; "Yours First" -> "mine"; else -> label
    }
    else -> label
}

private fun labelForChoice(key: String, value: String): String = when (key) {
    "themeMode" -> when (value) {
        "SYSTEM" -> "Match System"; "LIGHT" -> "iOS Light"; "DARK" -> "iOS Dark"; "STORE" -> "Custom Theme"; else -> value
    }
    "oneHandedMode" -> when (value) {
        "NORMAL" -> "Off"; "LEFT_DOCKED" -> "Left"; "RIGHT_DOCKED" -> "Right"; else -> value
    }
    "dictationEngine" -> when (value) {
        "AUTO" -> "Automatic (offline model if downloaded, else Google)"
        "OFFLINE" -> "Offline (Vosk, private, no internet)"
        "GOOGLE" -> "Google speech service"
        else -> value
    }
    "soundPack" -> when (value) {
        "ios" -> "iOS"; "soft" -> "Soft"; "typewriter" -> "Typewriter"; "mechanical" -> "Mechanical"; "bubble" -> "Bubble"; else -> value
    }
    "hapticPattern" -> when (value) {
        "ios" -> "iOS Tick"; "crisp" -> "Crisp"; "soft" -> "Soft"; "strong" -> "Strong"; "double" -> "Double Tap"; "custom" -> "Custom"; else -> value
    }
    "popupOrder" -> when (value) {
        "hint" -> "Hint First"; "accents" -> "Accents First"; "mine" -> "Yours First"; else -> value
    }
    else -> value
}