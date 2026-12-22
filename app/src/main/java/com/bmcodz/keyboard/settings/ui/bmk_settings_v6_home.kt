/*
 * BMKeyboard - Settings home
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 *
 * The Settings home: a large title, an inline search field, What's New, four quick toggles
 * and six short sections. Every row opens something that already exists, and the grey value
 * on the right is read from the real preferences, so the page never shows a number the app
 * does not have.
 *
 * The two things v7 adds here:
 *  - The top bar. The large title and the search field scroll away with the list, and a
 *    44 dp bar fades in with the page title and a search button. The button scrolls back to
 *    the field and focuses it, so the query is never lost; Back clears the search first and
 *    only then leaves Settings.
 *  - The rows and icons come from BMKSettingsV7Style: flat cards, hairlines, icon squares.
 *
 * Layout rules that matter on real phones:
 *  - Quick toggles are two tiles across only when every localized label fits on one line.
 *    When it does not (Arabic, long translations, large system font, narrow screens) the
 *    same four switches stack as full-width rows, so text is never squeezed or clipped.
 *  - Everything uses start/end padding and Arrangement, so Arabic mirrors without extra
 *    code, and chevrons come from AutoMirrored icons.
 */

package com.bmcodz.keyboard.settings.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.bmcodz.keyboard.i18n.I18n
import com.bmcodz.keyboard.i18n.tr
import com.bmcodz.keyboard.layout.KeyboardLayoutFactory
import com.bmcodz.keyboard.settings.BMKWhatsNewItem
import com.bmcodz.keyboard.settings.KeyboardPreferences
import com.bmcodz.keyboard.settings.KeyboardPresets
import com.bmcodz.keyboard.settings.SettingCategory
import com.bmcodz.keyboard.settings.SettingSpec
import com.bmcodz.keyboard.settings.SettingType
import com.bmcodz.keyboard.settings.SettingsRegistry
import com.bmcodz.keyboard.settings.cached
import com.bmcodz.keyboard.settings.choiceKey
import com.bmcodz.keyboard.settings.choiceLabel
import com.bmcodz.keyboard.settings.dismiss
import com.bmcodz.keyboard.settings.dismissedIds
import com.bmcodz.keyboard.settings.fetch
import com.bmcodz.keyboard.settings.readBool
import com.bmcodz.keyboard.settings.readChoice
import com.bmcodz.keyboard.settings.readSlider
import com.bmcodz.keyboard.settings.save
import com.bmcodz.keyboard.settings.writeBool
import com.bmcodz.keyboard.settings.writeChoice
import com.bmcodz.keyboard.settings.writeSlider
import com.bmcodz.keyboard.store.BMKThemeRepository
import com.bmcodz.keyboard.translate.TranslateLanguages
import com.bmcodz.keyboard.writingtools.AiPresets
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import kotlinx.coroutines.launch

// ------------------------------------------------------------------ colours

private fun v6Text(dark: Boolean) = if (dark) BMKDarkText else BMKLightText
private fun v6Sub(dark: Boolean) = if (dark) BMKDarkTextSecondary else BMKLightTextSecondary
private fun v6Sep(dark: Boolean) = if (dark) BMKDarkSeparator else BMKLightSeparator

// ------------------------------------------------------------------ home

/**
 * The Settings home.
 *
 * [stateTick] is the SharedPreferences change counter the screen already keeps: any
 * setting changed anywhere (including by the keyboard's own menus) bumps it, so the
 * values on the right and the switches here stay true.
 */
@Composable
fun BMKSettingsV6Home(
    prefs: KeyboardPreferences,
    /** The live look, so a style applied from here reaches the same state the Appearance page
     *  edits and the preview draws (v7.64). */
    appearance: com.bmcodz.keyboard.theme.AppearanceConfig,
    onAppearanceChange: (com.bmcodz.keyboard.theme.AppearanceConfig) -> Unit,
    dark: Boolean,
    stateTick: Int,
    listState: LazyListState,
    query: String,
    onQuery: (String) -> Unit,
    onOpenSubpage: (String) -> Unit,
    onOpenStoreTab: (Int) -> Unit,
    onOpenLanguagePicker: () -> Unit,
    onOpenSheet: (BMKActionSheetSpec) -> Unit,
    onOpenAlert: (BMKAlertSpec) -> Unit,
    onWhatsNewTap: (BMKWhatsNewItem) -> Unit,
    onOpenFeedback: () -> Unit,
) {
    val _tick = stateTick
    val context = LocalContext.current

    // What's New: the saved copy is read off the main thread, and the network is asked at most
    // twice a day (the old page fetched on every single open, radio and battery for nothing).
    var whatsNew by remember { mutableStateOf<List<BMKWhatsNewItem>>(emptyList()) }
    LaunchedEffect(Unit) {
        val cachedItems = withContext(Dispatchers.IO) { cached(context) }
        if (!cachedItems.isNullOrEmpty()) whatsNew = cachedItems
        val age = System.currentTimeMillis() - whatsNewFetchedAt(context)
        if (cachedItems.isNullOrEmpty() || age > WHATS_NEW_TTL_MS) {
            val fetched = withContext(Dispatchers.IO) { fetch() }
            if (fetched.isNotEmpty()) {
                whatsNew = fetched
                withContext(Dispatchers.IO) { save(context, fetched) }
            }
        }
    }
    // Parsed once for this page instead of on every recomposition.
    val dismissed = remember { dismissedIds(context) }
    // Remembered, so the carousel gets the same list instance every time: a fresh list on each
    // recomposition made the pager (and every card in it) recompose with it.
    val visibleWhatsNew = remember(whatsNew, dismissed) { whatsNew.filter { it.id !in dismissed } }

    // The active store theme's name is on disk: read it off the main thread, and only when the
    // theme itself changed instead of on every preference write in the app.
    val themeMode = prefs.themeMode
    val storeThemeId = prefs.activeStoreThemeId
    var storeThemeName by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(themeMode, storeThemeId) {
        storeThemeName = if (themeMode == com.bmcodz.keyboard.theme.ThemeMode.STORE && storeThemeId.isNotBlank()) {
            withContext(Dispatchers.IO) { BMKThemeRepository.bmkFindInstalled(context, storeThemeId)?.name }
        } else null
    }

    val sections = remember(storeThemeName) { SettingsHomeModel.sections(storeThemeName) }

    // Every value this page shows, read once per change instead of once per row per frame.
    // The rows then compose from plain strings and booleans, so nothing touches preferences
    // while a frame is being built (v7.20).
    val snapshot = remember(sections, stateTick) { HomeSnapshot.build(prefs, sections) }

    val q = query.trim()
    val rowHits = remember(q, sections) {
        if (q.isBlank()) emptyList()
        else sections.flatMap { it.rows }.filter { it.title.contains(q, ignoreCase = true) }
    }
    // Searching the registry used to translate four strings per setting on every keystroke; the
    // haystack is built once per language and only lower-cased text is scanned after that.
    val searchIndex = remember(I18n.languageVersion.value) { SettingsRegistry.searchIndex() }
    val specHits = remember(q, searchIndex) {
        if (q.isBlank()) emptyList()
        else searchIndex.filter { it.second.contains(q.lowercase()) }.map { it.first }
    }

    // What is already installed, read once: a search should find the theme the user is wearing
    // or the font they downloaded, and those live on disk, not in the registry (v7.60).
    val storeCatalog = remember(context) {
        runCatching {
            val themes = com.bmcodz.keyboard.store.BMKThemeRepository.bmkListInstalled(context)
                .map { StoreSearchHit(it.name, "Theme", 0) }
            val fonts = com.bmcodz.keyboard.settings.CustomFonts.list(context)
                .map { StoreSearchHit(it.name, "Font", 1) }
            themes + fonts
        }.getOrDefault(emptyList())
    }
    val storeHits = remember(q, storeCatalog) {
        if (q.isBlank()) emptyList()
        else storeCatalog.filter { it.name.contains(q, ignoreCase = true) }.take(6)
    }
    // Rows that are not registry settings: the sticker importers, the list pages, the Store.
    // Without this, "whatsapp" found nothing, because those rows live inside a page's own
    // section rather than in the registry (v7.62).
    val destHits = remember(q) {
        if (q.isBlank()) emptyList()
        else {
            val needle = q.lowercase()
            SettingDestinations.ALL.filter {
                it.title.contains(q, ignoreCase = true) ||
                    (it.subtitle?.contains(q, ignoreCase = true) ?: false) ||
                    it.keywords.contains(needle)
            }
        }
    }

    fun open(action: SettingsHomeAction) {
        when (action) {
            is SettingsHomeAction.Subpage -> onOpenSubpage(action.id)
            is SettingsHomeAction.Store -> onOpenStoreTab(action.tab)
            SettingsHomeAction.KeyCustomization -> context.startActivity(
                Intent(context, com.bmcodz.keyboard.settings.BMKKeyCustomizationActivity::class.java)
            )
            is SettingsHomeAction.Alert -> onOpenAlert(BMKAlertSpec(title = action.title, message = action.message))
            // Credits is his page now: the app, his name, and the four ways to reach him. The
            // licence texts stay on their own page, and the Credits page says where they are.
            SettingsHomeAction.Credits -> onOpenSubpage(BMKLegalDocs.CREDITS)
            is SettingsHomeAction.Link -> runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(action.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            SettingsHomeAction.Feedback -> onOpenFeedback()
            // One tap instead of nine sliders: the sheet lists the four ready-made looks and
            // applying one writes through the same setters a slider does (v7.58).
            // One destructive alert, and every registry setting is back to what a fresh install
            // would have. Themes, fonts, shortcuts and word lists are content, not settings, and
            // the message says so before the button is pressed (v7.59).
            SettingsHomeAction.ResetAll -> onOpenAlert(
                BMKAlertSpec(
                    title = tr("Reset All Settings?"),
                    message = tr("Every setting goes back to its default, so the extra features switch off. Your themes, fonts, emoji font, shortcuts and word lists are not touched."),
                    confirmText = "Reset All",
                    dismissText = "Cancel",
                    destructive = true,
                ) { SettingsRegistry.resetAll(prefs, context) }
            )
            SettingsHomeAction.PresetPicker -> onOpenSheet(
                BMKActionSheetSpec(
                    title = tr("Presets"),
                    options = KeyboardPresets.ALL.map { tr(it.title) },
                    selectedIndex = -1,
                    footerText = tr("Get More Styles in BMK Store"),
                    onFooter = { onOpenStoreTab(0) },
                ) { which ->
                    KeyboardPresets.ALL.getOrNull(which)?.let { preset ->
                        onAppearanceChange(KeyboardPresets.apply(prefs, appearance, preset))
                    }
                }
            )
            SettingsHomeAction.ReadOnly -> Unit
        }
    }

    // The large title and the search field are the top of the list; the compact bar fades in
    // once the title starts to leave, and its search button puts the cursor back in the same
    // field with whatever was typed still there.
    // Kept as a State and read inside HomeCompactBar, not here: reading it in this scope made
    // every flip recompose the whole page, LazyColumn content included. It still only flips when
    // the title leaves or comes back, but now that costs one small bar and nothing else (v7.24).
    val collapsed = remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 24
        }
    }
    val searchFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    var searchFocused by remember { mutableStateOf(false) }
    var focusSearchTick by remember { mutableIntStateOf(0) }

    // Back inside a search clears it and closes the keyboard; it never traps, because with an
    // empty, unfocused search this handler is off and Back leaves Settings as it always did.
    BackHandler(enabled = searchFocused || query.isNotEmpty()) {
        onQuery("")
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    LaunchedEffect(focusSearchTick) {
        if (focusSearchTick == 0) return@LaunchedEffect
        // One frame for the scroll to land, one for the field to be composed again.
        withFrameNanos { }
        withFrameNanos { }
        runCatching { searchFocus.requestFocus() }
        withFrameNanos { }
        keyboardController?.show()
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            // The bar row is reserved even while the bar is invisible, so the large title starts
            // where it starts on every other page instead of against the status bar.
            contentPadding = PaddingValues(top = V7BarRow, bottom = 40.dp),
        ) {
            // Every item carries a key. Without them the list is positional: when the
            // announcements arrive a second after opening, an item is inserted near the top and
            // everything below is re-mapped, recomposed and re-measured. With keys each item keeps
            // its identity, so the page does not rebuild under the finger (v7.21).
            item(key = "title", contentType = "title") {
                V7AutoTitle(
                    text = "Settings",
                    color = v6Text(dark),
                    modifier = Modifier.padding(
                        start = 16.dp, end = 16.dp,
                        top = V7LargeTitleTop, bottom = V7LargeTitleBottom
                    )
                )
            }
            item(key = "search", contentType = "search") {
                V7SearchField(
                    query = query,
                    onQuery = onQuery,
                    dark = dark,
                    focusRequester = searchFocus,
                    onFocusChange = { searchFocused = it },
                )
            }

            if (q.isBlank() && visibleWhatsNew.isNotEmpty()) {
                item(key = "whats-new", contentType = "carousel") {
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
                if (rowHits.isEmpty() && specHits.isEmpty() && destHits.isEmpty() && storeHits.isEmpty()) {
                    item(key = "no-results", contentType = "empty") {
                        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            Text(tr("No results"), color = v6Sub(dark), fontSize = V7Type.value)
                        }
                    }
                } else {
                    if (rowHits.isNotEmpty()) {
                        item(key = "hits-header", contentType = "header") { V7SectionHeader("Settings", dark) }
                        item(key = "hits", contentType = "card") {
                            V7Card {
                                rowHits.forEachIndexed { i, row ->
                                    HomeRowView(
                                        row = row, prefs = prefs, dark = dark,
                                        summary = snapshot.summary(row),
                                        subtitle = snapshot.subtitle(row),
                                        checked = snapshot.toggle(row.toggleKey),
                                        showDivider = i != rowHits.lastIndex,
                                        onOpen = { open(row.action) },
                                    )
                                }
                            }
                        }
                    }
                    if (destHits.isNotEmpty()) {
                        item(key = "dest-header", contentType = "header") {
                            V7SectionHeader("Go to", dark)
                        }
                        item(key = "dest-hits", contentType = "card") {
                            V7Card {
                                destHits.forEachIndexed { i, hit ->
                                    V7ActionRow(
                                        title = hit.title,
                                        subtitle = hit.subtitle,
                                        trailingText = null,
                                        onClick = { open(hit.action) },
                                        showChevron = true,
                                        showDivider = i != destHits.lastIndex,
                                    )
                                }
                            }
                        }
                    }
                    if (specHits.isNotEmpty()) {
                        // One card per page, headed with the page's own name: the path to a
                        // setting is the header above it, so a search teaches the map instead of
                        // repeating a breadcrumb under every row (v7.60).
                        specHits.groupBy { it.category }.forEach { (category, rows) ->
                            item(key = "specs-header-" + category.name, contentType = "header") {
                                V7SectionHeader(SettingsRegistry.pageTitle(category), dark)
                            }
                            item(key = "specs-" + category.name, contentType = "card") {
                                BMKSpecCard(
                                    specs = rows, prefs = prefs, dark = dark, stateTick = stateTick,
                                    onOpenSheet = onOpenSheet, onOpenStoreTab = onOpenStoreTab,
                                    onOpenAlert = onOpenAlert, onOpenLanguagePicker = onOpenLanguagePicker,
                                )
                            }
                        }
                    }
                    if (storeHits.isNotEmpty()) {
                        item(key = "store-hits-header", contentType = "header") {
                            V7SectionHeader("In the Store", dark)
                        }
                        item(key = "store-hits", contentType = "card") {
                            V7Card {
                                storeHits.forEachIndexed { i, hit ->
                                    V7ActionRow(
                                        title = hit.name,
                                        subtitle = hit.kind,
                                        trailingText = null,
                                        onClick = { onOpenStoreTab(hit.tab) },
                                        showChevron = true,
                                        showDivider = i != storeHits.lastIndex,
                                    )
                                }
                            }
                        }
                    }
                }
                item(key = "search-footer", contentType = "footer") { Spacer(Modifier.navigationBarsPadding().height(40.dp)) }
                return@LazyColumn
            }

            item(key = "quick-toggles", contentType = "quick") {
                Spacer(Modifier.height(16.dp))
                QuickToggles(prefs = prefs, dark = dark, states = snapshot.toggles())
            }

            // Keyed by position, not by the header text: the header is translated, and two
            // sections whose translations collide crashed the list with a duplicate key
            // (v7.53). A position is unique in every language.
            sections.forEachIndexed { si, section ->
                item(key = "section-$si", contentType = "section") {
                    V7SectionHeader(section.header, dark)
                }
                // One item per row instead of one per card: a fast fling then composes the rows
                // it actually crosses instead of every row of a card the moment its edge appears.
                // The card look is drawn per slice by v7CardSlice (v7.24).
                section.rows.forEachIndexed { i, row ->
                    val first = i == 0
                    val last = i == section.rows.lastIndex
                    item(key = "row-$si-$i", contentType = "row") {
                        Box(Modifier.v7CardSlice(dark, first = first, last = last)) {
                            HomeRowView(
                                row = row, prefs = prefs, dark = dark,
                                summary = snapshot.summary(row),
                                subtitle = snapshot.subtitle(row),
                                checked = snapshot.toggle(row.toggleKey),
                                showDivider = !last,
                                onOpen = { open(row.action) },
                            )
                        }
                    }
                }
            }

            item(key = "footer", contentType = "footer") { Spacer(Modifier.navigationBarsPadding().height(40.dp)) }
        }

        HomeCompactBar(
            collapsed = collapsed,
            dark = dark,
            searchActive = query.isNotEmpty() || searchFocused,
            onSearch = {
                scope.launch {
                    // Straight to the top, so the field is on screen before it takes focus.
                    listState.scrollToItem(0)
                    focusSearchTick++
                }
            },
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun HomeRowView(
    row: SettingsHomeRow,
    prefs: KeyboardPreferences,
    dark: Boolean,
    /** The value on the right, read once for the whole page instead of once per row per frame. */
    summary: String?,
    /** The subtitle when it is a value from the preferences (the theme name), else null. */
    subtitle: String?,
    /** The stored state of a switch row. */
    checked: Boolean,
    showDivider: Boolean,
    onOpen: () -> Unit,
) {
    val toggleKey = row.toggleKey
    if (toggleKey != null) {
        // A switch row: same registry key as the subpage, so both stay in step.
        //
        // The switch keeps its own copy of the value. A composable that only reads
        // KeyboardPreferences is not redrawn when the preference changes: this row is called with
        // the same arguments every time, so Compose skips it and the switch stays where it was even
        // though the write landed. That is why the Incognito switch here would not move, and why a
        // second tap flipped the stored value back instead of showing the change. The copy moves on
        // the tap, and the screen's change counter pulls it back in line when the same key is
        // written somewhere else (the keyboard's tools bar toggles it too).
        // Seeded from the page's snapshot: it is rebuilt whenever any setting changes, so a write
        // from the keyboard's own toolbar still pulls the switch back in line, without a
        // preference read in the middle of a frame.
        var on by remember(toggleKey, checked) { mutableStateOf(checked) }
        V7ToggleRow(
            title = row.title,
            subtitle = row.subtitle,
            checked = on,
            onCheckedChange = { value ->
                on = value
                writeBool(prefs, toggleKey, value)
            },
            showDivider = showDivider,
        )
        return
    }
    val readOnly = row.action == SettingsHomeAction.ReadOnly
    V7ActionRow(
        title = row.title,
        subtitle = subtitle ?: row.subtitle,
        trailingText = summary,
        onClick = onOpen,
        showChevron = !readOnly,
        showDivider = showDivider,
    )
}

/**
 * The values the Settings home draws, read once when something changed.
 *
 * Compose calls a row again on every recomposition of the page, and every preference getter is a
 * SharedPreferences read (two of them parse a JSON object). Reading them inside the rows meant a
 * few hundred reads per frame while scrolling; this holds one copy per change instead, so a row
 * that did not change is also skipped by Compose because its arguments are equal (v7.20).
 */
private class HomeSnapshot(
    private val summaries: Map<SettingsHomeRow, String?>,
    private val subtitles: Map<SettingsHomeRow, String?>,
    private val toggles: Map<String, Boolean>,
) {
    fun summary(row: SettingsHomeRow): String? = summaries[row]
    fun subtitle(row: SettingsHomeRow): String? = subtitles[row]
    fun toggle(key: String?): Boolean = key != null && toggles[key] == true
    fun toggles(): Map<String, Boolean> = toggles

    companion object {
        fun build(prefs: KeyboardPreferences, sections: List<SettingsHomeSection>): HomeSnapshot {
            val summaries = HashMap<SettingsHomeRow, String?>()
            val subtitles = HashMap<SettingsHomeRow, String?>()
            val keys = LinkedHashSet<String>()
            for (section in sections) {
                for (row in section.rows) {
                    summaries[row] = row.summary(prefs)
                    subtitles[row] = row.subtitleSummary?.invoke(prefs)
                    row.toggleKey?.let { keys.add(it) }
                }
            }
            QUICK_TOGGLES.forEach { keys.add(it.key) }
            val toggles = HashMap<String, Boolean>(keys.size)
            for (key in keys) toggles[key] = readBool(prefs, key)
            return HomeSnapshot(summaries, subtitles, toggles)
        }
    }
}

/**
 * The bar that fades in once the large title has scrolled away.
 *
 * It takes the collapsed flag as a [androidx.compose.runtime.State] and reads it here, so the
 * flip invalidates this bar alone instead of the page that owns the list (v7.24).
 */
@Composable
private fun HomeCompactBar(
    collapsed: androidx.compose.runtime.State<Boolean>,
    dark: Boolean,
    searchActive: Boolean,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown by collapsed
    AnimatedVisibility(
        visible = shown,
        enter = fadeIn(tween(120)),
        exit = fadeOut(tween(120)),
        modifier = modifier,
    ) {
        V7CompactBar(
            title = tr("Settings"),
            dark = dark,
            searchActive = searchActive,
            onSearch = onSearch,
        )
    }
}

// ------------------------------------------------------------------ quick toggles

private data class QuickToggle(val title: String, val key: String, val iconTitle: String)

/** Built once: the four never change, and a fresh list made the section recompose for nothing. */
private val QUICK_TOGGLES = listOf(
    QuickToggle("Sound", "soundEnabled", "Keystroke Sounds"),
    QuickToggle("Haptics", "hapticsEnabled", "Haptic Feedback"),
    QuickToggle("Auto-Correction", "autocorrectEnabled", "Auto-Correction"),
    QuickToggle("Predictive Text", "predictiveTextEnabled", "Predictive Text Bar"),
)

/**
 * Sound, Haptics, Auto-Correction and Predictive Text in one tap, as four glass tiles.
 *
 * A tile carries an icon and a label only: the state is the tile itself (filled = on), the
 * way iOS Control Center draws a switch. That is a measured choice, not a taste one - with
 * a 51 dp switch inside a half-width tile on a 390 dp phone the label gets 56 dp, which
 * clips "Auto-Correction" in English and most Arabic labels. Without the switch the label
 * gets 124 dp and fits in every language the app ships.
 *
 * If even that cannot fit (a 320 dp screen at a large system font, or a long translation)
 * the four become full-width switch rows, so nothing is ever cut off.
 */
@Composable
private fun QuickToggles(prefs: KeyboardPreferences, dark: Boolean, states: Map<String, Boolean>) {
    val items = QUICK_TOGGLES
    val measurer = rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    // The labels in the language on screen: the measurements below are keyed on them, so they run
    // when the language or the width changes, not on every recomposition of this section.
    val labelKey = remember(I18n.languageVersion.value) { items.joinToString("\u0000") { tr(it.title) } }
    // The width comes from the window instead of BoxWithConstraints. A BoxWithConstraints is a
    // SubcomposeLayout, and a subcomposition inside a lazy list is measured during the scroll:
    // this section is one of the first things a fling passes, so it is the wrong place for one
    // (v7.23). The page is full width, so the card is the window minus the 16 dp inset either side.
    val windowWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp

    Box(Modifier.fillMaxWidth()) {
        // The card is inset 16 dp a side; two tiles with a 1 dp gap between them.
        val cardWidth = windowWidth - 32.dp
        val tileWidth = (cardWidth - 1.dp) / 2
        // Inside a tile: 12 dp padding a side, then the icon square and its gap, read from
        // V7GlyphTile instead of guessed. The old 22 + 8 estimate was 10 dp short, so labels
        // that measured as fitting ("Auto-Correction") were clipped when they were drawn.
        val labelRoom = tileWidth - 24.dp - V7GlyphRoom
        val labelRoomPx = with(density) { labelRoom.toPx() } - with(density) { 2.dp.toPx() }
        // The label steps down one point at a time, and when even the smallest does not fit on one
        // line it takes a second one (v8.21). The four stay tiles in every language: a translation
        // that is longer than English must not hand the page back its old shape.
        val tileFont = remember(labelKey, labelRoomPx) {
            val labels = labelKey.split("\u0000")
            listOf(15.sp, 14.sp, 13.sp).firstOrNull { size ->
                val style = TextStyle(fontSize = size, fontWeight = FontWeight.Medium)
                labels.all { label -> measurer.measure(text = label, style = style, maxLines = 1).size.width <= labelRoomPx }
            }
        }
        val asTiles = cardWidth >= 300.dp
        val twoLines = tileFont == null
        val labelStyle = TextStyle(
            fontSize = tileFont ?: 13.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = if (twoLines) 15.sp else 18.sp,
        )

        V7SectionHeader("Quick Toggles", dark)
        V7Card {
            if (asTiles) {
                for (rowStart in items.indices step 2) {
                    Row(Modifier.fillMaxWidth()) {
                        QuickTile(prefs, items[rowStart], states[items[rowStart].key] == true, dark, labelStyle, twoLines, Modifier.weight(1f))
                        VerticalDivider(color = v6Sep(dark).copy(alpha = 0.55f), thickness = 0.5.dp)
                        QuickTile(prefs, items[rowStart + 1], states[items[rowStart + 1].key] == true, dark, labelStyle, twoLines, Modifier.weight(1f))
                    }
                    if (rowStart + 2 < items.size) {
                        HorizontalDivider(color = v6Sep(dark).copy(alpha = 0.55f), thickness = 0.5.dp)
                    }
                }
            } else {
                items.forEachIndexed { i, item ->
                    V7ToggleRow(
                        title = item.title,
                        checked = states[item.key] == true,
                        onCheckedChange = { writeBool(prefs, item.key, it) },
                        showDivider = i != items.lastIndex,
                    )
                }
            }
        }
    }
}

/** One glass tile: filled and high-contrast when on, plain glass and grey when off. */
@Composable
private fun QuickTile(
    prefs: KeyboardPreferences,
    item: QuickToggle,
    on: Boolean,
    dark: Boolean,
    /** The size the four labels were measured at, so what fits is what is drawn. */
    labelStyle: TextStyle,
    /** When no single line fits, the label is allowed a second one instead of the row layout. */
    twoLines: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val held by press.collectIsPressedAsState()
    // Graphite in both modes: in dark it is one step above the card, which is enough to read
    // as "on" without a bright block sitting in the middle of a black page.
    val fill = if (on) Color(0xFF3A3A3C) else Color.Transparent
    val ink = if (on) Color.White else v6Sub(dark)
    Row(
        modifier = modifier
            .height(56.dp)
            .iosPressHighlight(press)
            .clickable(
                interactionSource = press,
                indication = null,
                role = androidx.compose.ui.semantics.Role.Switch,
                onClick = { writeBool(prefs, item.key, !on) },
            )
            .semantics {
                stateDescription = if (on) tr("On") else tr("Off")
            }
            .background(fill)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The same icon the matching row on a subpage uses, so a tile and its row agree.
        // The square inverts with the tile, so "on" reads at a glance without a switch.
        V7GlyphTile(
            title = item.iconTitle,
            background = if (on) v7CardFill(dark) else if (dark) Color(0xFF48484A) else Color(0xFFE5E5EA),
            glyph = if (on) v7Text(dark) else if (dark) Color.White else Color(0xFF6C6C70),
        )
        Text(
            tr(item.title),
            style = labelStyle,
            color = if (on) ink else v6Text(dark),
            maxLines = if (twoLines) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

// ------------------------------------------------------------------ registry rows (data driven)

/**
 * The Settings registry drawn as one card of rows. This is the same rendering the old
 * home and subpages used, moved here so the home and every subpage share one copy:
 * toggles, sliders, choices and actions all write through the registry accessors.
 */
@Composable
fun BMKSpecCard(
    specs: List<SettingSpec>,
    prefs: KeyboardPreferences,
    dark: Boolean,
    stateTick: Int,
    onOpenSheet: (BMKActionSheetSpec) -> Unit,
    onOpenStoreTab: (Int) -> Unit,
    onOpenAlert: (BMKAlertSpec) -> Unit,
    onOpenLanguagePicker: () -> Unit,
    /** The appearance config, where the accent colour lives. Null on pages that do not edit it. */
    appearance: com.bmcodz.keyboard.theme.AppearanceConfig? = null,
    onAppearanceChange: ((com.bmcodz.keyboard.theme.AppearanceConfig) -> Unit)? = null,
) {
    val _tick = stateTick
    val context = LocalContext.current
    if (specs.isEmpty()) return
    V7Card {
        specs.forEachIndexed { index, spec ->
            val isLast = index == specs.lastIndex
            when (val t = spec.type) {
                is SettingType.Toggle -> V7ToggleRow(
                    title = spec.title, subtitle = spec.subtitle,
                    checked = readBool(prefs, spec.key),
                    onCheckedChange = { v -> writeBool(prefs, spec.key, v) },
                    showDivider = !isLast,
                )
                is SettingType.Slider -> {
                    val current = readSlider(prefs, spec.key) ?: t.default
                    V7SliderRow(
                        title = spec.title, subtitle = spec.subtitle,
                        value = current, valueRange = t.min..t.max,
                        // Every size slider redraws the preview under the page while it moves.
                        // Only the old Size & Position card used to, so a drag looked inert.
                        onValueChange = { v -> writeSlider(prefs, spec.key, v); PreviewTick.bump() },
                        // Double tap the label to put this one slider back to its default.
                        onReset = { writeSlider(prefs, spec.key, t.default); PreviewTick.bump() },
                        valueDisplay = when {
                            // The landscape slider's first stop means "follow Keyboard Height",
                            // which the preference stores as 0.
                            spec.key == "landscapeHeightFactor" && current < 50f -> "Same as Portrait"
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
                    V7ActionRow(
                        title = spec.title, subtitle = spec.subtitle,
                        trailingText = current.takeIf { it.isNotBlank() }?.let { choiceLabel(spec.key, it) },
                        onClick = {
                            onOpenSheet(BMKActionSheetSpec(
                                title = spec.title,
                                options = keys.map { choiceLabel(spec.key, it) },
                                selectedIndex = keys.indexOf(current),
                            ) { i ->
                                writeChoice(prefs, spec.key, keys[i])
                            })
                        },
                        showDivider = !isLast,
                    )
                }
                SettingType.Action -> V7ActionRow(
                    title = spec.title, subtitle = spec.subtitle,
                    trailingText = actionValueV6(spec, prefs, context),
                    onClick = { onActionV6(spec, prefs, context, onOpenStoreTab, onOpenAlert, onOpenSheet, onOpenLanguagePicker) },
                    showDivider = !isLast,
                )
            }
            // Blue Accents on: which accent. Sits inside the same card, right under the switch,
            // and disappears with it. It edits the appearance config like every other colour on
            // the page, so there is one path from a tap to the keyboard (v7.19).
            if (spec.key == "blueAccents" && readBool(prefs, spec.key) && appearance != null && onAppearanceChange != null) {
                AccentSwatchRow(appearance, onAppearanceChange)
            }
        }
    }
}

@Composable
private fun actionValueV6(
    spec: SettingSpec,
    prefs: KeyboardPreferences,
    context: android.content.Context,
): String? = when (spec.key) {
    "activeStoreThemeId" -> BMKThemeRepository.bmkFindInstalled(context, prefs.activeStoreThemeId)?.name ?: "Default"
    "geminiModel" -> prefs.geminiModel
    "aiProvider" -> if (prefs.aiProvider == "custom") "Custom" else "Gemini"
    "spaceBarText" -> prefs.spaceBarText.ifBlank { "None" }
    "customSymbols" -> prefs.customSymbols.ifBlank { "None" }
    "translationTargetLang" -> com.bmcodz.keyboard.translate.TranslateLanguages.targetLabel(prefs.translationTargetLang)
    "translationSourceLang" -> if (prefs.translationSourceLang == "auto") "Automatic" else prefs.translationSourceLang
    "dictationEngine" -> prefs.dictationEngine.name
    else -> null
}

private fun onActionV6(
    spec: SettingSpec,
    prefs: KeyboardPreferences,
    context: android.content.Context,
    onOpenStoreTab: (Int) -> Unit,
    onOpenAlert: (BMKAlertSpec) -> Unit,
    onOpenSheet: (BMKActionSheetSpec) -> Unit,
    onOpenLanguagePicker: () -> Unit,
) {
    when (spec.key) {
        "activeStoreThemeId" -> onOpenStoreTab(0)
        "spaceBarText" -> onOpenAlert(BMKAlertSpec(
            title = tr("Space Bar Text"), message = tr("Your own word on the space bar. Leave empty to remove."),
            inputInitial = prefs.spaceBarText, inputHint = tr("Space"),
            confirmText = "Save", dismissText = "Cancel",
        ) { v -> prefs.spaceBarText = v.take(24) })
        "customSymbols" -> onOpenAlert(BMKAlertSpec(
            title = tr("Your Symbols"), message = tr("Up to 10 characters or emoji on the #+= page. Leave empty to remove."),
            inputInitial = prefs.customSymbols, inputHint = "→✓°©§¶∞≈",
            confirmText = "Save", dismissText = "Cancel",
        ) { v -> prefs.customSymbols = KeyboardLayoutFactory.symbolList(v).joinToString("") })
        "aiProvider" -> onOpenSheet(BMKActionSheetSpec(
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
        "geminiApiKey" -> onOpenAlert(BMKAlertSpec(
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
        "geminiModel" -> onOpenAlert(BMKAlertSpec(
            title = tr("Gemini Model"), message = tr("The model's name. Leave empty for the default."),
            inputInitial = prefs.geminiModel, inputHint = "gemini-2.5-flash",
            confirmText = "Save", dismissText = "Cancel",
        ) { v -> prefs.geminiModel = v.trim() })
        "customAiBaseUrl" -> onOpenAlert(BMKAlertSpec(
            title = tr("Server Address"), message = tr("The address up to /v1."),
            inputInitial = prefs.customAiBaseUrl, inputHint = "https://api.openai.com/v1",
            confirmText = "Save", dismissText = "Cancel",
        ) { v -> prefs.customAiBaseUrl = v.trim().trimEnd('/') })
        "customAiModel" -> onOpenAlert(BMKAlertSpec(
            title = "Model", message = tr("The model's name on that server, e.g. gpt-4o-mini, llama3.2."),
            inputInitial = prefs.customAiModel, inputHint = "gpt-4o-mini",
            confirmText = "Save", dismissText = "Cancel",
        ) { v -> prefs.customAiModel = v.trim() })
        "customAiKey" -> onOpenAlert(BMKAlertSpec(
            title = tr("API Key"), message = tr("Only if the service needs one."),
            inputInitial = prefs.customAiKey, inputHint = "sk-…",
            inputPassword = true, confirmText = "Save", dismissText = "Cancel",
        ) { raw -> prefs.customAiKey = raw.trim().replace(Regex("\\s+"), "") })
        "appLanguage", "activeLanguage" -> onOpenSheet(BMKActionSheetSpec(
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
        "translationTargetLang" -> onOpenSheet(BMKActionSheetSpec(
            title = tr("Translate To"),
            options = listOf(tr("Same as App Language")) + TranslateLanguages.codes.map { TranslateLanguages.name(it) },
            selectedIndex = if (prefs.translationTargetLang == "app") 0 else 1 + TranslateLanguages.codes.indexOf(prefs.translationTargetLang).coerceAtLeast(0),
        ) { which -> prefs.translationTargetLang = if (which == 0) "app" else TranslateLanguages.codes[which - 1] })
        "translationSourceLang" -> onOpenSheet(BMKActionSheetSpec(
            title = tr("Translate From"),
            options = listOf(tr("Automatic")) + TranslateLanguages.codes.map { TranslateLanguages.name(it) },
            selectedIndex = if (prefs.translationSourceLang == "auto") 0 else 1 + TranslateLanguages.codes.indexOf(prefs.translationSourceLang).coerceAtLeast(0),
        ) { which -> prefs.translationSourceLang = if (which == 0) "auto" else TranslateLanguages.codes[which - 1] })
        "keyRemap", "customLongPress", "customHints" -> context.startActivity(
            Intent(context, com.bmcodz.keyboard.settings.BMKKeyCustomizationActivity::class.java)
        )
        else -> Toast.makeText(context, tr("Open this from the keyboard"), Toast.LENGTH_SHORT).show()
    }
}

/** Choice values the preferences store (the same mapping the old home used). */
/**
 * A subpage's settings, split into the short groups SettingsSubpageModel describes. Each
 * group gets its own header and card, so a long page reads as a few small cards.
 */
@Composable
fun BMKSpecGroups(
    id: String,
    specs: List<SettingSpec>,
    prefs: KeyboardPreferences,
    dark: Boolean,
    stateTick: Int,
    fallbackHeader: String,
    onOpenSheet: (BMKActionSheetSpec) -> Unit,
    onOpenStoreTab: (Int) -> Unit,
    onOpenAlert: (BMKAlertSpec) -> Unit,
    onOpenLanguagePicker: () -> Unit,
) {
    var showAdvanced by remember(id) { mutableStateOf(false) }
    val all = remember(id, specs) {
        val skip = SettingsSubpageModel.skipKeys(id)
        specs.filter { it.key !in skip }
    }
    // Settings marked advanced stay folded away until asked for (v7.58). Keyboard Size used to
    // open on nine sliders in a row; it now opens on three, and the other five are one tap down.
    val hasAdvanced = remember(all) { all.any { it.advanced } }
    val groups = remember(id, all, showAdvanced, fallbackHeader) {
        val visible = if (showAdvanced) all else all.filter { !it.advanced }
        SettingsSubpageModel.layout(id, visible, fallbackHeader)
    }
    Column(Modifier.fillMaxWidth()) {
        for ((header, rows) in groups) {
            V7SectionHeader(header, dark)
            BMKSpecCard(
                specs = rows, prefs = prefs, dark = dark, stateTick = stateTick,
                onOpenSheet = onOpenSheet, onOpenStoreTab = onOpenStoreTab,
                onOpenAlert = onOpenAlert, onOpenLanguagePicker = onOpenLanguagePicker,
            )
        }
        if (hasAdvanced) {
            Spacer(Modifier.height(10.dp))
            V7Card {
                V7ActionRow(
                    title = if (showAdvanced) "Hide Advanced" else "Advanced",
                    subtitle = if (showAdvanced) null else "The rest of the numbers, for when the three above are not enough",
                    trailingText = null,
                    onClick = { showAdvanced = !showAdvanced },
                    showChevron = true,
                    showDivider = false,
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

/** One installed Store item a search can land on (v7.60). */
private data class StoreSearchHit(val name: String, val kind: String, val tab: Int)

/** When the announcements were last downloaded (BMKWhatsNew.save writes this). */
private fun whatsNewFetchedAt(context: android.content.Context): Long =
    context.getSharedPreferences(com.bmcodz.keyboard.settings.WHATS_NEW_PREFS, android.content.Context.MODE_PRIVATE)
        .getLong(com.bmcodz.keyboard.settings.WHATS_NEW_FETCHED_AT, 0L)

/** Twelve hours: the carousel stays current without a network round trip on every open. */
private const val WHATS_NEW_TTL_MS = 12L * 60L * 60L * 1000L
