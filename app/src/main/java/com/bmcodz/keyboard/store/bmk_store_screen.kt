/*
 * BMKeyboard - BMK Theme Store
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.store

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import com.bmcodz.keyboard.settings.ui.KeyboardPreview
import com.bmcodz.keyboard.theme.AppearanceStore
import com.bmcodz.keyboard.theme.ThemeColors
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.bmcodz.keyboard.service.BMKInputMethodService
import com.bmcodz.keyboard.settings.KeyboardPreferences
import com.bmcodz.keyboard.stickers.StickerPackStore
import com.bmcodz.keyboard.settings.ui.BMKStatusBar
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.bmcodz.keyboard.i18n.tr
import com.bmcodz.keyboard.settings.ui.V7CompactBar
import com.bmcodz.keyboard.settings.ui.V7LargeTitleBlock
import com.bmcodz.keyboard.settings.ui.V7LargeTitleBottom
import com.bmcodz.keyboard.settings.ui.V7LargeTitleTop
import com.bmcodz.keyboard.settings.ui.V7Type
import com.bmcodz.keyboard.settings.ui.v7Sub
import com.bmcodz.keyboard.settings.ui.v7Text

// ============================================================
// BMK Store - Theme Store Screen
// © 2026 BMCodz
// ============================================================

private data class BMKStoreTab(val label: String, val id: Int)

/**
 * The key size a store font starts at (Settings › Appearance › Key Label Size).
 * A downloaded font usually reads larger than the default at the same size, so the
 * first one applied comes in a little smaller. A size the user set is never touched.
 */
private const val BMK_STORE_FONT_SCALE = 90

/**
 * The size a store picture is decoded at (v7.15). A card is 90 dp tall - about 270 px on a dense
 * phone - and the sheet above it is twice that. Decoding the original file instead was several
 * megabytes per row for a thumbnail.
 */
private const val BMK_CARD_PX = 320
private const val BMK_SHEET_PX = 560
private const val BMK_STICKER_PX = 200
/**
 * The size a style card's background is decoded at (v7.68). The card is a whole keyboard wide,
 * so its picture is read a step larger than a grid thumbnail's and still far below the original.
 */
private const val BMK_STYLE_PX = 520

/** One background load of both store halves, so the tabs appear together. */
private data class StoreLoad(
    val themes: Pair<Set<String>, List<BMKTheme>>,
    val stickers: List<BMKStickerPack>,
    val installedStickers: Set<String>,
    val fonts: List<BMKFontPack>,
    val installedFonts: Map<String, String>,
    val activeFont: String,
    val sounds: List<BMKSoundPack>,
    val installedSounds: Set<String>,
    val activeSound: String,
    val keySoundsOn: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun BMKStoreScreen(
    onClose: () -> Unit,
    onOpenRepositories: () -> Unit = {},
    initialTab: Int = 0,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dark = isSystemInDarkTheme()

    // Same bar as the rest of Settings: transparent, taking this page's colour.
    BMKStatusBar(dark)

    val tabs = remember {
        listOf(
            BMKStoreTab("Themes", 0),
            BMKStoreTab("Fonts", 1),
            BMKStoreTab("Sounds", 2),
            BMKStoreTab("Stickers", 3),
            BMKStoreTab("Shortcuts", 4)
        )
    }
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    // The header follows the rule every Settings subpage follows: the bar is always on screen and
    // the large title is what leaves. This is how far the page has been scrolled; the 44 dp is the
    // bar's own height, the same threshold the subpages use.
    var storeScroll by remember { mutableStateOf(0f) }
    val storeCollapsed by remember { derivedStateOf { storeScroll > 44f } }
    var searchQuery by remember { mutableStateOf("") }
    var searchActive by remember { mutableStateOf(false) }
    // v7.78: typing shows one list of matches from every tab; tapping a match drops back into
    // that tab with the query still applied, so the item is right there to act on.
    var searchResultsMode by remember { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    var loading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var remoteThemes by remember { mutableStateOf<List<BMKTheme>>(emptyList()) }
    var installedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var installingId by remember { mutableStateOf<String?>(null) }
    var selectedTheme by remember { mutableStateOf<BMKTheme?>(null) }

    var remoteStickers by remember { mutableStateOf<List<BMKStickerPack>>(emptyList()) }
    var installedStickerIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var installingStickerId by remember { mutableStateOf<String?>(null) }
    var previewPack by remember { mutableStateOf<BMKStickerPack?>(null) }
    var remoteShortcuts by remember { mutableStateOf<List<BMKShortcutPack>>(emptyList()) }
    var importedShortcuts by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var importingShortcutId by remember { mutableStateOf<String?>(null) }
    var previewShortcut by remember { mutableStateOf<BMKShortcutPack?>(null) }

    val prefs = remember { KeyboardPreferences(context) }
    var appliedId by remember { mutableStateOf(prefs.activeStoreThemeId) }
    var remoteFonts by remember { mutableStateOf<List<BMKFontPack>>(emptyList()) }
    var installedFonts by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var activeFont by remember { mutableStateOf(prefs.keyFont) }
    var remoteSounds by remember { mutableStateOf<List<BMKSoundPack>>(emptyList()) }
    var installedSounds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var activeSound by remember { mutableStateOf(prefs.soundPack) }
    var keySoundsOn by remember { mutableStateOf(prefs.soundEnabled) }
    var busyAddonIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    // Bumped by the header's Refresh: 0 is the first open, anything above forces the network.
    var refreshTick by remember { mutableStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }

    val themesListState = rememberLazyListState()
    // Percent of the style being downloaded, straight from the repository (v7.68).
    var installProgress by remember { mutableStateOf(0) }

    // Every tab counts, not just Themes: the pager sees the gesture before the grid under it
    // does, so one observer covers all four pages without lifting their grid states into here.
    // Nothing is consumed, so the lists scroll exactly as they did.
    val storeScrollWatcher = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                storeScroll = (storeScroll - available.y).coerceIn(0f, 900f)
                return Offset.Zero
            }
        }
    }
    // A tab opens at its own top, so the large title comes back with it.
    LaunchedEffect(pagerState.currentPage) { storeScroll = 0f }

    LaunchedEffect(refreshTick) {
        val force = refreshTick > 0
        errorMsg = null
        if (force) refreshing = true else loading = true

        // 1. What the last visit stored, drawn at once. No network and no waiting: the catalog is
        //    a handful of small JSON files on disk, read on the IO dispatcher. A first-ever open
        //    has nothing stored, so it keeps the spinner until step 2 brings the manifest down.
        //    Before this, the Store showed nothing at all until every entry had been fetched one
        //    after another (v7.16).
        if (!force) {
            val cached = bmkCachedStore(context, prefs)
            if (cached != null) {
                installedIds = cached.themes.first
                remoteThemes = cached.themes.second
                remoteStickers = cached.stickers
                installedStickerIds = cached.installedStickers
                remoteFonts = cached.fonts
                installedFonts = cached.installedFonts
                activeFont = cached.activeFont
                remoteSounds = cached.sounds
                installedSounds = cached.installedSounds
                activeSound = cached.activeSound
                keySoundsOn = cached.keySoundsOn
                loading = false
            }
        }

        // 2. The network pass. The manifest first (it names every entry), then the four tabs at
        //    the same time instead of one after another, and the theme descriptors inside their
        //    own batch instead of a request each. Each tab lands on screen as it arrives; the
        //    Themes tab clears the spinner, the rest fill in behind it.
        try {
            val manifest = withContext(Dispatchers.IO) {
                BMKThemeRepository.bmkFetchManifest(
                    fetchText = { url -> BMKStoreCache.bmkRedirectText(context, url, force = force) }
                ).getOrThrow()
            }
            installedIds = withContext(Dispatchers.IO) {
                BMKThemeRepository.bmkListInstalled(context).map { it.id }.toSet()
            }

            val themesJob = async(Dispatchers.IO) { bmkLoadThemes(context, manifest, force) }
            val stickersJob = async(Dispatchers.IO) { bmkLoadStickers(context, manifest, force) }
            val fontsJob = async(Dispatchers.IO) { bmkLoadFonts(context, manifest, force) }
            val soundsJob = async(Dispatchers.IO) { bmkLoadSounds(context, manifest, force) }

            val themes = themesJob.await()
            remoteThemes = themes
            loading = false
            // The first screen's pictures, warmed off the main thread while he is still reading
            // the first row, so a card does not pop from a dot to a photo as it scrolls in.
            launch(Dispatchers.IO) {
                for (url in themes.filter { it.type == "image" }.take(6).mapNotNull { it.images?.backgroundUrl }) {
                    BMKStoreImages.load(url, BMK_CARD_PX)
                }
            }

            val stickers = stickersJob.await()
            remoteStickers = stickers.first
            installedStickerIds = stickers.second

            val fonts = fontsJob.await()
            remoteFonts = fonts.first
            installedFonts = fonts.second
            activeFont = prefs.keyFont

            val sounds = soundsJob.await()
            remoteSounds = sounds.first
            installedSounds = sounds.second
            activeSound = prefs.soundPack
            keySoundsOn = prefs.soundEnabled

            // Shortcut packs are imported rather than installed, so there is nothing to read back
            // from disk: the list comes from the manifest, and what was imported is remembered in
            // the store's own preferences (v7.76).
            remoteShortcuts = withContext(Dispatchers.IO) {
                BMKShortcutRepository.bmkFetchShortcutPacks(manifest) { url ->
                    BMKStoreCache.bmkRedirectText(context, url, force = force)
                }.getOrElse { emptyList() }
            }
            importedShortcuts = withContext(Dispatchers.IO) { BMKShortcutRepository.bmkImported(context) }
        } catch (e: Exception) {
            android.util.Log.e("BMKStore", "Failed to load store", e)
            // A cached catalog on screen beats an error card: only say it when there is nothing.
            if (remoteThemes.isEmpty()) errorMsg = e.message ?: "Could not reach the store."
        }
        loading = false
        refreshing = false
    }

    val filtered = remember(searchQuery, remoteThemes) {
        if (searchQuery.isBlank()) remoteThemes
        else remoteThemes.filter {
            it.name.contains(searchQuery, true) ||
                it.tags.any { t -> t.contains(searchQuery, true) }
        }
    }

    val filteredStickers = remember(searchQuery, remoteStickers) {
        if (searchQuery.isBlank()) remoteStickers
        else remoteStickers.filter {
            it.name.contains(searchQuery, true) ||
                it.author.contains(searchQuery, true) ||
                it.tags.any { t -> t.contains(searchQuery, true) }
        }
    }

    // Fonts and sounds search too (v7.68). The bar sat above four tabs and only filtered two of
    // them, so typing a font's name in the Store answered "nothing" while the font was there.
    val filteredFonts = remember(searchQuery, remoteFonts) {
        if (searchQuery.isBlank()) remoteFonts
        else remoteFonts.filter {
            it.name.contains(searchQuery, true) ||
                it.author.contains(searchQuery, true) ||
                it.tags.any { t -> t.contains(searchQuery, true) }
        }
    }
    val filteredShortcuts = remember(searchQuery, remoteShortcuts) {
        if (searchQuery.isBlank()) remoteShortcuts
        else remoteShortcuts.filter {
            it.name.contains(searchQuery, true) ||
                it.author.contains(searchQuery, true) ||
                it.tags.any { t -> t.contains(searchQuery, true) }
        }
    }
    val filteredSounds = remember(searchQuery, remoteSounds) {
        if (searchQuery.isBlank()) remoteSounds
        else remoteSounds.filter {
            it.name.contains(searchQuery, true) ||
                it.author.contains(searchQuery, true) ||
                it.tags.any { t -> t.contains(searchQuery, true) }
        }
    }

    // Importing a shortcut pack merges it into the user's own shortcuts through the same call the
    // Text Replacement page makes for a file: added, updated, and nothing deleted (v7.76).
    val importShortcut: (BMKShortcutPack) -> Unit = { pack ->
        scope.launch {
            importingShortcutId = pack.id
            val res = withContext(Dispatchers.IO) { BMKShortcutRepository.bmkInstall(context, pack) }
            res.onSuccess { r ->
                withContext(Dispatchers.IO) { BMKShortcutRepository.bmkMarkImported(context, pack) }
                importedShortcuts = importedShortcuts + (pack.id to pack.version)
                android.widget.Toast.makeText(
                    context,
                    tr("{0}: {1} added, {2} updated").replace("{0}", pack.name)
                        .replace("{1}", r.added.toString()).replace("{2}", r.updated.toString()),
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }.onFailure { e ->
                android.util.Log.e("BMKStore", "Shortcut import failed for ${pack.id}", e)
                android.widget.Toast.makeText(
                    context,
                    tr("Install failed: {0}").replace("{0}", e.message ?: e.javaClass.simpleName),
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
            importingShortcutId = null
        }
    }

    val bg = if (dark) Color(0xFF000000) else Color(0xFFF2F2F7)

    Box(Modifier.fillMaxSize().background(bg)) {
        // No statusBarsPadding on the column: the bar below applies it itself, the way it does on
        // every Settings subpage, so the two do not add up to a strip of dead space.
        Column(Modifier.fillMaxSize()) {
            // The bar every Settings subpage draws: the way back with the previous page's name on
            // the leading side, the centred title that only appears once the large one has gone,
            // and a hairline that appears with it. Search and refresh are trailing icons in that
            // bar rather than sitting on the large-title row: iOS keeps bar-button items in the
            // bar while the title scrolls, so they stay one tap away at any scroll position, and
            // the large-title row keeps the plain look the other pages have.
            V7CompactBar(
                title = tr("BMK Store"),
                dark = dark,
                onBack = onClose,
                backTitle = tr("Settings"),
                titleVisible = storeCollapsed,
                scrolled = storeCollapsed,
                trailing = {
                    StoreBarButton(
                        icon = Icons.Filled.Search,
                        label = tr("Search"),
                        tint = if (searchActive) v7Text(dark) else v7Sub(dark),
                        onClick = { searchActive = true; searchResultsMode = true }
                    )
                    StoreBarButton(
                        icon = Icons.Filled.Refresh,
                        label = tr("Refresh"),
                        tint = v7Sub(dark),
                        enabled = !refreshing,
                        busy = refreshing,
                        onClick = { refreshTick++ }
                    )
                }
            )

            // The large title, the same size and inset as a subpage's. It leaves by sliding up
            // under the bar as the page scrolls: the box it sits in shrinks and the text is
            // translated up by exactly what the box lost, so it goes out of view instead of
            // being clipped in place.
            // The same block as a subpage's large title: gap above, line, gap below.
            val titleDrop = V7LargeTitleBlock
            val titleHeight by animateDpAsState(
                if (storeCollapsed) 0.dp else titleDrop, tween(180), label = "storeTitleH"
            )
            val titleAlpha by animateFloatAsState(
                if (storeCollapsed) 0f else 1f, tween(180), label = "storeTitleA"
            )
            Box(Modifier.fillMaxWidth().height(titleHeight).clipToBounds()) {
                Text(
                    text = tr("BMK Store"),
                    fontSize = V7Type.largeTitle,
                    fontWeight = FontWeight.Bold,
                    color = v7Text(dark),
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .graphicsLayer {
                            translationY = -(titleDrop.toPx() - titleHeight.toPx())
                            alpha = titleAlpha
                        }
                        .padding(
                            start = 16.dp, end = 16.dp,
                            top = V7LargeTitleTop, bottom = V7LargeTitleBottom
                        )
                )
            }

            val searchBarShown = searchActive || searchQuery.isNotEmpty()
            if (searchBarShown) {
                BMKStoreSearchBar(
                    query = searchQuery,
                    onQuery = { searchQuery = it; searchResultsMode = true },
                    dark = dark,
                    focusRequester = searchFocus,
                    onCancel = {
                        searchQuery = ""
                        searchActive = false
                        searchResultsMode = false
                        focusManager.clearFocus()
                    }
                )
                Spacer(Modifier.height(12.dp))
            } else {
                Spacer(Modifier.height(8.dp))
            }

            // While a query is typed the page shows one list of matches from all five tabs.
            // Tapping a match goes back to that tab with the query kept, so the filtered card
            // and its own button are one tap away (v7.78).
            if (searchResultsMode && searchQuery.isNotBlank()) {
                BMKStoreSearchResults(
                    query = searchQuery,
                    themes = filtered,
                    fonts = filteredFonts,
                    sounds = filteredSounds,
                    stickers = filteredStickers,
                    shortcuts = filteredShortcuts,
                    dark = dark,
                    modifier = Modifier.weight(1f),
                    onOpen = { tab ->
                        searchResultsMode = false
                        focusManager.clearFocus()
                        scope.launch { pagerState.animateScrollToPage(tab) }
                    }
                )
                Spacer(Modifier.height(8.dp))
            } else {
            BMKStoreTabs(
                tabs = tabs,
                selected = pagerState.currentPage,
                dark = dark,
                onSelect = { scope.launch { pagerState.animateScrollToPage(it) } }
            )
            Spacer(Modifier.height(12.dp))

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).nestedScroll(storeScrollWatcher)
            ) { page ->
                when (page) {
                    0 -> BMKThemesPage(
                        themes = filtered,
                        installedIds = installedIds,
                        appliedId = appliedId,
                        installingId = installingId,
                        installProgress = installProgress,
                        loading = loading,
                        errorMsg = errorMsg,
                        dark = dark,
                        listState = themesListState,
                        onInstall = { theme ->
                            scope.launch {
                                installingId = theme.id
                                installProgress = 0
                                val result = withContext(Dispatchers.IO) {
                                    BMKThemeRepository.bmkInstall(context, theme) { pct ->
                                        installProgress = pct
                                    }
                                }
                                result.onSuccess {
                                    installedIds = installedIds + theme.id
                                    // A store style is applied the moment it lands (v7.68): the point of
                                    // downloading a look is to see it on the keyboard, not to hunt for a
                                    // second button afterwards.
                                    appliedId = BMKThemeApplier.bmkApplyToKeyboard(context, prefs, theme.id)
                                    BMKInputMethodService.running?.get()?.refreshStoreTheme()
                                }.onFailure { e ->
                                    android.util.Log.e("BMKStore", "Install failed for ${theme.id}", e)
                                    android.widget.Toast.makeText(
                                        context,
                                        tr("Install failed: {0}").replace("{0}", e.message ?: e.javaClass.simpleName),
                                        android.widget.Toast.LENGTH_LONG
                                    ).show()
                                }
                                installingId = null
                                installProgress = 0
                            }
                        },
                        onApply = { theme ->
                            appliedId = BMKThemeApplier.bmkApplyToKeyboard(context, prefs, theme.id)
                            BMKInputMethodService.running?.get()?.refreshStoreTheme()
                        },
                        onOpen = { selectedTheme = it }
                    )
                    3 -> BMKStickersPage(
                        packs = filteredStickers,
                        installedIds = installedStickerIds,
                        installingId = installingStickerId,
                        loading = loading,
                        errorMsg = errorMsg,
                        dark = dark,
                        onInstall = { pack ->
                            scope.launch {
                                installingStickerId = pack.id
                                withContext(Dispatchers.IO) {
                                    BMKStickerRepository.install(context, pack)
                                }.onSuccess {
                                    installedStickerIds = installedStickerIds + pack.id
                                    android.widget.Toast.makeText(
                                        context,
                                        tr("{0} installed").replace("{0}", pack.name),
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }.onFailure { e ->
                                    android.util.Log.e("BMKStore", "Sticker install failed for ${pack.id}", e)
                                    android.widget.Toast.makeText(
                                        context,
                                        tr("Install failed: {0}").replace("{0}", e.message ?: e.javaClass.simpleName),
                                        android.widget.Toast.LENGTH_LONG
                                    ).show()
                                }
                                installingStickerId = null
                            }
                        },
                        onUninstall = { pack ->
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    BMKStickerRepository.uninstall(context, pack)
                                }
                                installedStickerIds = installedStickerIds - pack.id
                            }
                        },
                        onPreview = { pack -> previewPack = pack }
                    )
                    1 -> BMKFontsPage(
                        packs = filteredFonts,
                        installed = installedFonts,
                        activeFontId = activeFont,
                        defaultActive = activeFont == "system",
                        busyIds = busyAddonIds,
                        loading = loading,
                        errorMsg = errorMsg,
                        dark = dark,
                        onUseDefault = {
                            prefs.keyFont = "system"
                            activeFont = "system"
                            // Back to the default lettering, so the size it was designed at.
                            if (!prefs.keyLabelScaleSet) prefs.keyLabelScale = 100
                        },
                        onInstall = { pack ->
                            busyAddonIds = busyAddonIds + pack.id
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    BMKFontRepository.bmkInstallFont(context, pack)
                                }
                                busyAddonIds = busyAddonIds - pack.id
                                res.onSuccess { fontId ->
                                    installedFonts = installedFonts + (pack.id to fontId)
                                    android.widget.Toast.makeText(context, tr("{0} installed").replace("{0}", pack.name), android.widget.Toast.LENGTH_SHORT).show()
                                }.onFailure { e ->
                                    android.widget.Toast.makeText(context, tr("Install failed: {0}").replace("{0}", e.message ?: tr("unknown error")), android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        onUninstall = { pack ->
                            busyAddonIds = busyAddonIds + pack.id
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    BMKFontRepository.bmkUninstallFont(context, pack.id)
                                }
                                busyAddonIds = busyAddonIds - pack.id
                                res.onSuccess {
                                    val wasActive = installedFonts[pack.id] != null && installedFonts[pack.id] == activeFont
                                    installedFonts = installedFonts - pack.id
                                    if (wasActive) {
                                        prefs.keyFont = "system"
                                        activeFont = "system"
                                    }
                                }.onFailure { e ->
                                    android.widget.Toast.makeText(context, tr("Remove failed: {0}").replace("{0}", e.message ?: tr("unknown error")), android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        onUse = { pack ->
                            val fontId = installedFonts[pack.id]
                            if (fontId != null) {
                                prefs.keyFont = fontId
                                activeFont = fontId
                                // First store font, before the user has ever set a size:
                                // start a little smaller so it doesn't arrive looking huge.
                                if (!prefs.keyLabelScaleSet) prefs.keyLabelScale = BMK_STORE_FONT_SCALE
                            }
                        },
                    )
                    2 -> BMKSoundsPage(
                        packs = filteredSounds,
                        installedIds = installedSounds,
                        activeId = activeSound,
                        defaultActive = activeSound == "ios",
                        soundsEnabled = keySoundsOn,
                        volumePercent = prefs.soundVolume,
                        busyIds = busyAddonIds,
                        loading = loading,
                        errorMsg = errorMsg,
                        dark = dark,
                        onUseDefault = {
                            prefs.soundPack = "ios"
                            activeSound = "ios"
                        },
                        onInstall = { pack ->
                            busyAddonIds = busyAddonIds + pack.id
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    BMKSoundRepository.bmkInstallSound(context, pack)
                                }
                                busyAddonIds = busyAddonIds - pack.id
                                res.onSuccess {
                                    installedSounds = installedSounds + pack.id
                                    android.widget.Toast.makeText(context, tr("{0} installed").replace("{0}", pack.name), android.widget.Toast.LENGTH_SHORT).show()
                                }.onFailure { e ->
                                    android.widget.Toast.makeText(context, tr("Install failed: {0}").replace("{0}", e.message ?: tr("unknown error")), android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        onUninstall = { pack ->
                            busyAddonIds = busyAddonIds + pack.id
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    BMKSoundRepository.bmkUninstallSound(context, pack.id)
                                }
                                busyAddonIds = busyAddonIds - pack.id
                                res.onSuccess {
                                    val wasActive = pack.id in installedSounds && activeSound == pack.id
                                    installedSounds = installedSounds - pack.id
                                    if (wasActive) {
                                        prefs.soundPack = "ios"
                                        activeSound = "ios"
                                    }
                                }.onFailure { e ->
                                    android.widget.Toast.makeText(context, tr("Remove failed: {0}").replace("{0}", e.message ?: tr("unknown error")), android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        onUse = { pack ->
                            // The only place a downloaded pack becomes active. It does not
                            // touch prefs.soundEnabled, so a muted keyboard stays muted.
                            prefs.soundPack = pack.id
                            activeSound = pack.id
                        },
                    )
                    4 -> BMKShortcutsPage(
                        packs = filteredShortcuts,
                        imported = importedShortcuts,
                        importingId = importingShortcutId,
                        loading = loading,
                        errorMsg = errorMsg,
                        dark = dark,
                        onImport = { pack -> importShortcut(pack) },
                        onPreview = { previewShortcut = it },
                    )
                    else -> BMKPlaceholderPage(tabs[page].label, dark)
                }
            }
        }

        previewShortcut?.let { pack ->
            BMKShortcutPreviewSheet(
                pack = pack,
                imported = pack.id in importedShortcuts,
                importing = importingShortcutId == pack.id,
                dark = dark,
                onDismiss = { previewShortcut = null },
                onImport = {
                    previewShortcut = null
                    importShortcut(pack)
                }
            )
        }

        previewPack?.let { pack ->
            BMKStickerPreviewSheet(
                pack = pack,
                installed = pack.id in installedStickerIds,
                installing = installingStickerId == pack.id,
                dark = dark,
                onDismiss = { previewPack = null },
                onInstall = {
                    scope.launch {
                        previewPack = null
                        installingStickerId = pack.id
                        withContext(Dispatchers.IO) {
                            BMKStickerRepository.install(context, pack)
                        }.onSuccess {
                            installedStickerIds = installedStickerIds + pack.id
                            android.widget.Toast.makeText(
                                context,
                                tr("{0} installed").replace("{0}", pack.name),
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }.onFailure { e ->
                            android.util.Log.e("BMKStore", "Sticker install failed for ${pack.id}", e)
                            android.widget.Toast.makeText(
                                context,
                                tr("Install failed: {0}").replace("{0}", e.message ?: e.javaClass.simpleName),
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                        installingStickerId = null
                    }
                },
                onUninstall = {
                    scope.launch {
                        previewPack = null
                        withContext(Dispatchers.IO) {
                            BMKStickerRepository.uninstall(context, pack)
                        }
                        installedStickerIds = installedStickerIds - pack.id
                        android.widget.Toast.makeText(
                            context,
                            tr("{0} removed").replace("{0}", pack.name),
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            )
            }
        }

        selectedTheme?.let { theme ->
            BMKThemeDetailScreen(
                theme = theme,
                installed = theme.id in installedIds,
                applied = theme.id == appliedId,
                onClose = { selectedTheme = null },
                onInstall = { t ->
                    scope.launch {
                        installingId = t.id
                        installProgress = 0
                        withContext(Dispatchers.IO) {
                            BMKThemeRepository.bmkInstall(context, t) { pct -> installProgress = pct }
                        }.onSuccess {
                            installedIds = installedIds + t.id
                            appliedId = BMKThemeApplier.bmkApplyToKeyboard(context, prefs, t.id)
                            BMKInputMethodService.running?.get()?.refreshStoreTheme()
                        }.onFailure { e ->
                            android.util.Log.e("BMKStore", "Install failed for ${t.id}", e)
                            android.widget.Toast.makeText(
                                context,
                                tr("Install failed: {0}").replace("{0}", e.message ?: e.javaClass.simpleName),
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                        installingId = null
                    }
                },
                onApply = { t ->
                    appliedId = BMKThemeApplier.bmkApplyToKeyboard(context, prefs, t.id)
                    BMKInputMethodService.running?.get()?.refreshStoreTheme()
                }
            )
        }
    }
}

// ---------------------------------------------------------------- bar buttons

/**
 * One trailing icon in the Store's bar, built to the bar's own geometry: a 44 dp hit target, an
 * 18 dp glyph in the bar's grey, and the same shape the bar's own search button uses. A running
 * refresh shows the spinner in the glyph's place, so the bar never grows a second row for it.
 */
@Composable
private fun StoreBarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
    busy: Boolean = false,
) {
    Box(
        modifier = Modifier
            .padding(end = 2.dp)
            .size(44.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (busy) {
            BMKIosProgress(sizeDp = 18.dp, color = tint)
        } else {
            Icon(icon, contentDescription = tr(label), tint = tint, modifier = Modifier.size(18.dp))
        }
    }
}

// ---------------------------------------------------------------- search

@Composable
private fun BMKStoreSearchBar(
    query: String,
    onQuery: (String) -> Unit,
    dark: Boolean,
    focusRequester: FocusRequester,
    onCancel: () -> Unit,
) {
    val bg = if (dark) Color(0xFF1C1C1E) else Color(0xFFE9E9EA)
    val textPrimary = if (dark) Color.White else Color.Black
    val textSecondary = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
    val iosBlue = if (dark) Color(0xFF0A84FF) else Color(0xFF007AFF)

    // v7.78: the field takes focus and the keyboard comes up the moment the bar appears, there is
    // an ✕ to clear what is typed, and a Cancel that puts everything back. Before this the bar
    // opened with no cursor and no way out, so it looked like it did nothing.
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier
                .weight(1f)
                .height(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(bg)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = textSecondary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                textStyle = TextStyle(color = textPrimary, fontSize = 17.sp),
                cursorBrush = SolidColor(textPrimary),
                singleLine = true,
                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                decorationBox = { inner ->
                    if (query.isEmpty()) Text(tr("Search the whole store"), color = textSecondary, fontSize = 15.sp, maxLines = 1)
                    inner()
                }
            )
            if (query.isNotEmpty()) {
                Box(
                    Modifier.size(24.dp).clip(CircleShape).clickable { onQuery("") },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Close, contentDescription = tr("Clear"), tint = textSecondary, modifier = Modifier.size(14.dp))
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            tr("Cancel"),
            color = iosBlue,
            fontSize = 16.sp,
            modifier = Modifier.clickable { onCancel() }
        )
    }
}

// ---------------------------------------------------------------- search results

/**
 * One list of everything the query matches, across all five tabs (v7.78).
 *
 * Search used to filter each tab in place, so a pack that lived in another tab came back as
 * "nothing found" while the bar sat on the wrong page. Every hit is now listed with the tab it
 * belongs to, and tapping it goes back to that tab with the query still applied.
 */
@Composable
private fun BMKStoreSearchResults(
    query: String,
    themes: List<BMKTheme>,
    fonts: List<BMKFontPack>,
    sounds: List<BMKSoundPack>,
    stickers: List<BMKStickerPack>,
    shortcuts: List<BMKShortcutPack>,
    dark: Boolean,
    modifier: Modifier = Modifier,
    onOpen: (Int) -> Unit,
) {
    val textPrimary = if (dark) Color.White else Color.Black
    val textSecondary = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
    val cardBg = if (dark) Color(0xFF1C1C1E) else Color.White

    data class BMKHit(val name: String, val kind: String, val tab: Int)

    val hits = buildList {
        themes.forEach { add(BMKHit(it.name, tr("Theme"), 0)) }
        fonts.forEach { add(BMKHit(it.name, tr("Font"), 1)) }
        sounds.forEach { add(BMKHit(it.name, tr("Sound"), 2)) }
        stickers.forEach { add(BMKHit(it.name, tr("Sticker"), 3)) }
        shortcuts.forEach { add(BMKHit(it.name, tr("Shortcut"), 4)) }
    }

    if (hits.isEmpty()) {
        Box(modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.TopCenter) {
            Text(
                tr("Nothing in the store matches \"{0}\".").replace("{0}", query),
                color = textSecondary,
                fontSize = 15.sp,
                modifier = Modifier.padding(top = 24.dp)
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp)
    ) {
        item(key = "results-count", contentType = "header") {
            Text(
                tr("{0} results").replace("{0}", hits.size.toString()),
                color = textSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
            )
        }
        itemsIndexed(hits) { index, hit ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(cardBg)
                    .clickable { onOpen(hit.tab) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(hit.name, color = textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Spacer(Modifier.height(2.dp))
                    Text(hit.kind, color = textSecondary, fontSize = 13.sp, maxLines = 1)
                }
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

// ---------------------------------------------------------------- tabs (iOS Segmented Control Style)

@Composable
private fun BMKStoreTabs(tabs: List<BMKStoreTab>, selected: Int, dark: Boolean, onSelect: (Int) -> Unit) {
    val card = if (dark) Color(0xFF1C1C1E) else Color(0xFFE9E9EA)
    val active = if (dark) Color(0xFF3A3A3C) else Color.White
    val textActive = if (dark) Color.White else Color.Black
    val textSecondary = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)

    // v7.77: five labels in one fixed row cut the last one off ("Shortcut", on a 393dp phone).
    // The row still splits the width evenly while the labels fit, and scrolls sideways once they
    // do not, so a fifth tab or a longer translation can never be clipped again. The pill stays
    // the same size and the dividers are unchanged.
    val tabScroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val minTabWidth = (maxWidth - 4.dp) / tabs.size
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(card)
                .horizontalScroll(tabScroll)
                .padding(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, tab ->
                val isSelected = index == selected
                Box(
                    Modifier
                        .widthIn(min = minTabWidth)
                        .height(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) active else Color.Transparent)
                        .clickable { onSelect(index) }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        tr(tab.label),
                        color = if (isSelected) textActive else textSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                // Divider
                if (index < tabs.size - 1 && !isSelected && index + 1 != selected) {
                    Box(
                        Modifier
                            .width(0.5.dp)
                            .height(16.dp)
                            .background(textSecondary.copy(alpha = 0.4f))
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- themes page

/**
 * The store styles, one per row (v7.68).
 *
 * A store style is a whole look, not a swatch, so the card shows the real keyboard wearing it
 * instead of two columns of mini keys: the same [KeyboardPreview] the Appearance page draws, with
 * the style's colours, its key face and its background picture laid over it. One per row because
 * a keyboard is wide; the preview is scaled to a height the card can afford rather than cropped,
 * so what is on screen is the whole keyboard and not a slice of it.
 */
@Composable
private fun BMKThemesPage(
    themes: List<BMKTheme>,
    installedIds: Set<String>,
    appliedId: String,
    installingId: String?,
    installProgress: Int,
    loading: Boolean,
    errorMsg: String?,
    dark: Boolean,
    listState: LazyListState,
    onInstall: (BMKTheme) -> Unit,
    onApply: (BMKTheme) -> Unit,
    onOpen: (BMKTheme) -> Unit,
) {
    val textPrimary = if (dark) Color.White else Color.Black
    val textSecondary = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)

    when {
        loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            BMKIosProgress(sizeDp = 30.dp, color = Color(0xFF0A84FF))
        }
        errorMsg != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tr("Could not load themes"), color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Spacer(Modifier.height(6.dp))
                Text(errorMsg, color = textSecondary, fontSize = 14.sp)
            }
        }
        themes.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(tr("No themes yet"), color = textSecondary, fontSize = 16.sp)
        }
        else -> LazyColumn(
            state = listState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            for (theme in themes) {
                item(key = theme.id) {
                    BMKStoreStyleCard(
                        theme = theme,
                        installed = theme.id in installedIds,
                        applied = theme.id == appliedId,
                        installing = installingId == theme.id,
                        progress = if (installingId == theme.id) installProgress else 0,
                        dark = dark,
                        onClick = { onOpen(theme) },
                        onInstall = { onInstall(theme) },
                        onApply = { onApply(theme) },
                    )
                }
            }
        }
    }
}

/**
 * One style, the way the App Store shows an app (v7.68): the real keyboard on top, its name and
 * what it is underneath, and one blue control on the right that goes Get, then a ring, then Apply,
 * then Applied. The blue line under the keyboard is the download itself, so a slow connection
 * reads as progress instead of as a frozen button.
 */
@Composable
private fun BMKStoreStyleCard(
    theme: BMKTheme,
    installed: Boolean,
    applied: Boolean,
    installing: Boolean,
    progress: Int,
    dark: Boolean,
    onClick: () -> Unit,
    onInstall: () -> Unit,
    onApply: () -> Unit,
) {
    val context = LocalContext.current
    val card = if (dark) Color(0xFF1C1C1E) else Color.White
    val textPrimary = if (dark) Color.White else Color.Black
    val textSecondary = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
    val borderColor = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.07f)
    val accent = Color(0xFF0A84FF)
    val panel = bmkParseHex(theme.colors.keyboardBackground)

    // The look, resolved the same way the Appearance page resolves a store theme.
    val base = if (dark) ThemeColors.Dark else ThemeColors.Light
    val resolved = remember(theme.id, dark) { theme.toThemeColors(base) }
    val prefs = remember { KeyboardPreferences(context) }
    val appearance = remember { AppearanceStore(context).load() }

    // Image styles: their picture and key texture, from the installed copy when there is one and
    // from the server when there is not, so a style nobody has downloaded still previews right.
    var background by remember(theme.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var keyFace by remember(theme.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(theme.id, installed) {
        if (theme.type != "image") return@LaunchedEffect
        val copy = withContext(Dispatchers.IO) { BMKThemeRepository.bmkFindInstalled(context, theme.id) }
        val bgLocal = copy?.localBackgroundPath ?: theme.localBackgroundPath
        val kfLocal = copy?.localKeyFacePath ?: theme.localKeyFacePath
        background = when {
            !bgLocal.isNullOrBlank() && java.io.File(bgLocal).exists() ->
                withContext(Dispatchers.IO) { BMKStoreImages.decodeFile(bgLocal, BMK_STYLE_PX) }
            else -> theme.images?.backgroundUrl?.let { BMKStoreImages.load(it, BMK_STYLE_PX) }
        }
        keyFace = when {
            !kfLocal.isNullOrBlank() && java.io.File(kfLocal).exists() ->
                withContext(Dispatchers.IO) { BMKStoreImages.decodeFile(kfLocal, BMK_STYLE_PX) }
            else -> theme.images?.keyFaceUrl?.let { BMKStoreImages.load(it, BMK_STYLE_PX) }
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(card)
            .border(1.dp, borderColor, RoundedCornerShape(18.dp))
            .clickable { onClick() }
    ) {
        Box(Modifier.fillMaxWidth().background(panel)) {
            FitPreview(maxHeight = 340.dp) {
                KeyboardPreview(
                    prefs = prefs,
                    config = appearance,
                    overrideTheme = resolved,
                    overrideBackgroundBitmap = background,
                    overrideKeyFaceBitmap = keyFace,
                    backgroundOwnedByTheme = true,
                )
            }
            if (installing) {
                BMKIosDownloadLine(
                    progress = if (progress > 0) progress / 100f else null,
                    color = accent,
                    track = Color.White.copy(alpha = 0.18f),
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(theme.name, color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1)
                Spacer(Modifier.height(2.dp))
                Text(
                    buildString {
                        append(tr(if (theme.type == "image") "Image style" else "Colour style"))
                        if (theme.sizeKb > 0) append(" · ${theme.sizeKb} KB")
                    },
                    color = textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(10.dp))
            when {
                installing -> BMKIosRing(
                    progress = if (progress > 0) progress / 100f else null,
                    sizeDp = 26.dp,
                    color = accent,
                )
                applied -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = Color(0xFF34C759),
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(tr("Applied"), color = Color(0xFF34C759), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
                installed -> BMKStoreGetPill(label = tr("Apply"), color = accent, onClick = onApply)
                else -> BMKStoreGetPill(label = tr("Get"), color = accent, onClick = onInstall)
            }
        }
    }
}

/** The one control on a style card: a tinted capsule, blue like the App Store's Get. */
@Composable
private fun BMKStoreGetPill(label: String, color: Color, onClick: () -> Unit) {
    Text(
        text = label,
        color = color,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

/**
 * The real keyboard, at a height the card can afford (v7.68).
 *
 * [KeyboardPreview] draws the keyboard at whatever height the size settings give it, which is not
 * a number this card can ask for. This measures it at the card's width and, when it is taller than
 * [maxHeight], scales it down from the top centre: the whole keyboard stays visible, nothing is
 * cropped, and the card keeps a height it can plan for. A keyboard that already fits is drawn at
 * its real size.
 */
@Composable
private fun FitPreview(maxHeight: Dp, content: @Composable () -> Unit) {
    Layout(content = content, modifier = Modifier.fillMaxWidth()) { measurables, constraints ->
        val child = measurables.first().measure(
            constraints.copy(
                minWidth = constraints.maxWidth,
                minHeight = 0,
                maxHeight = if (constraints.maxHeight == Constraints.Infinity) 1200 else constraints.maxHeight,
            )
        )
        val cap = maxHeight.roundToPx()
        val scale = if (child.height > cap && child.height > 0) cap.toFloat() / child.height else 1f
        val height = (child.height * scale).toInt().coerceAtLeast(1)
        layout(constraints.maxWidth, height) {
            child.placeWithLayer(0, 0) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0.5f, 0f)
            }
        }
    }
}

@Composable
private fun BMKStickersPage(
    packs: List<BMKStickerPack>,
    installedIds: Set<String>,
    installingId: String?,
    loading: Boolean,
    errorMsg: String?,
    dark: Boolean,
    onInstall: (BMKStickerPack) -> Unit,
    onUninstall: (BMKStickerPack) -> Unit,
    onPreview: (BMKStickerPack) -> Unit,
) {
    val textPrimary = if (dark) Color.White else Color.Black
    val textSecondary = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)

    when {
        loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            BMKIosProgress(sizeDp = 30.dp, color = Color(0xFF0A84FF))
        }
        errorMsg != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tr("Could not load stickers"), color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Spacer(Modifier.height(6.dp))
                Text(errorMsg, color = textSecondary, fontSize = 14.sp)
            }
        }
        packs.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                if (installedIds.isEmpty()) tr("No sticker packs yet") else tr("No packs match your search"),
                color = textSecondary,
                fontSize = 16.sp,
            )
        }
        else -> LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(packs, key = { it.id }) { pack ->
                BMKStickerCard(
                    pack = pack,
                    installed = pack.id in installedIds,
                    installing = installingId == pack.id,
                    dark = dark,
                    onInstall = { onInstall(pack) },
                    onUninstall = { onUninstall(pack) },
                    onPreview = { onPreview(it) }
                )
            }
        }
    }
}

@Composable
private fun BMKStickerCard(
    pack: BMKStickerPack,
    installed: Boolean,
    installing: Boolean,
    dark: Boolean,
    onInstall: () -> Unit,
    onUninstall: () -> Unit,
    onPreview: (BMKStickerPack) -> Unit,
) {
    val card = if (dark) Color(0xFF1C1C1E) else Color.White
    val textPrimary = if (dark) Color.White else Color.Black
    val textSecondary = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
    val borderColor = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.07f)
    val previewBg = if (dark) Color(0xFF2C2C2E) else Color(0xFFF2F2F7)
    val accent = Color(0xFF0A84FF)

    // Decoded once, downsampled to the card and kept in memory, so scrolling back up the grid
    // neither downloads nor decodes the same picture again (v7.15).
    var preview by remember(pack.id) { mutableStateOf(BMKStoreImages.cached(pack.previewUrl, BMK_CARD_PX)) }
    LaunchedEffect(pack.id, pack.previewUrl) {
        val url = pack.previewUrl ?: return@LaunchedEffect
        BMKStoreImages.load(url, BMK_CARD_PX)?.let { preview = it }
    }

    Column(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(card)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable { onPreview(pack) }
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(90.dp)
                .background(previewBg),
            contentAlignment = Alignment.Center,
        ) {
            preview?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = pack.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
            } ?: Icon(
                painter = androidx.compose.ui.res.painterResource(com.bmcodz.keyboard.R.drawable.ic_sticker),
                contentDescription = null,
                tint = textSecondary,
                modifier = Modifier.size(38.dp),
            )
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(
                        if (installed) Color(0xFF34C759)
                        else if (dark) Color.White.copy(alpha = 0.18f)
                        else Color.White.copy(alpha = 0.88f)
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (installing) {
                    BMKIosProgress(sizeDp = 12.dp, color = if (dark) Color.White else Color.Black)
                } else {
                    Icon(
                        if (installed) Icons.Filled.Check else Icons.Filled.Add,
                        contentDescription = if (installed) tr("Installed") else tr("Install"),
                        tint = if (installed) Color.White else if (dark) Color.White else Color.Black,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(pack.name, color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
            Spacer(Modifier.height(1.dp))
            Text(
                buildString {
                    append(pack.author)
                    if (pack.sizeKb > 0) append(" · ${pack.sizeKb} KB")
                },
                color = textSecondary,
                fontSize = 11.sp,
                maxLines = 1,
            )
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (pack.tags.isNotEmpty()) pack.tags.first() else pack.license,
                    color = textSecondary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = when {
                        installing -> tr("Installing…")
                        installed -> tr("Remove")
                        else -> "Get"
                    },
                    color = if (installed) Color(0xFFFF3B30) else accent,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !installing) {
                            if (installed) onUninstall() else onInstall()
                        }
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BMKStickerPreviewSheet(
    pack: BMKStickerPack,
    installed: Boolean,
    installing: Boolean,
    dark: Boolean,
    onDismiss: () -> Unit,
    onInstall: () -> Unit,
    onUninstall: () -> Unit,
) {
    val context = LocalContext.current
    val textPrimary = if (dark) Color.White else Color.Black
    val textSecondary = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
    val accent = Color(0xFF0A84FF)
    val bg = if (dark) Color(0xFF000000) else Color(0xFFF2F2F7)
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.75f).dp

    var previewBitmap by remember(pack.id) { mutableStateOf(BMKStoreImages.cached(pack.previewUrl, BMK_SHEET_PX)) }
    LaunchedEffect(pack.id, pack.previewUrl) {
        val url = pack.previewUrl ?: return@LaunchedEffect
        BMKStoreImages.load(url, BMK_SHEET_PX)?.let { previewBitmap = it }
    }

    var previewStickers by remember(pack.id) { mutableStateOf<List<BMKPreviewSticker>>(emptyList()) }
    var stickersLoading by remember(pack.id) { mutableStateOf(true) }
    // v7.96: the sheet plays the pack itself — every sticker moving, its sound on tap — instead of
    // showing one still preview image.
    LaunchedEffect(pack.id, pack.fileUrl) {
        stickersLoading = true
        previewStickers = withContext(Dispatchers.IO) { BMKStickerPackPreviewFiles.load(context, pack) }
        stickersLoading = false
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .background(bg)
        ) {
            // Scrollable content
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
            ) {
                Box(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(Modifier.size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color.Gray))
                }
                Spacer(Modifier.height(12.dp))

                Text(
                    pack.name,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = textPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    buildString {
                        append(pack.author)
                        if (pack.sizeKb > 0) append(" · ${pack.sizeKb} KB")
                        if (pack.license.isNotEmpty()) append(" · ${pack.license}")
                    },
                    fontSize = 13.sp,
                    color = textSecondary
                )
                Spacer(Modifier.height(12.dp))

                if (pack.description.isNotBlank()) {
                    Text(pack.description, fontSize = 14.sp, color = textPrimary)
                    Spacer(Modifier.height(12.dp))
                }

                if (pack.tags.isNotEmpty()) {
                    Text(tr("Tags"), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = textSecondary)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pack.tags.forEach { tag ->
                            Box(
                                Modifier
                                    .background(accent.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(tag, fontSize = 11.sp, color = accent)
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }

                // Sticker preview
                when {
                    stickersLoading -> {
                        Box(
                            Modifier.fillMaxWidth().height(180.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            BMKIosProgress(sizeDp = 30.dp, color = accent)
                        }
                    }
                    previewStickers.isNotEmpty() -> {
                        Text(
                            tr("Stickers ({0})").replace("{0}", previewStickers.size.toString()),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = textSecondary
                        )
                        Spacer(Modifier.height(8.dp))
                        BMKStickerPackPreviewGrid(
                            stickers = previewStickers,
                            modifier = Modifier.height(200.dp),
                        )
                    }
                    previewBitmap != null -> {
                        val bmp = previewBitmap
                        if (bmp != null) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = pack.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.matchParentSize()
                                )
                            }
                        }
                    }
                    else -> {
                        Text(tr("No preview available"), fontSize = 14.sp, color = textSecondary)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            // Fixed bottom action bar
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(bg)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                if (installing) {
                    BMKIosProgress(sizeDp = 24.dp, color = accent)
                } else {
                    Button(
                        onClick = { if (installed) onUninstall() else onInstall() },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (installed) Color(0xFFFF3B30) else accent
                        )
                    ) {
                        Text(
                            if (installed) tr("Remove") else tr("Install"),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        )
                    }
                }
            }
        }
    }
}
                            
@Composable
private fun BMKPlaceholderPage(label: String, dark: Boolean) {
    val textSecondary = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(tr("{0} · Coming soon").replace("{0}", label), color = textSecondary, fontSize = 16.sp)
    }
}

// ---------------------------------------------------------------- shortcuts page

/**
 * Shortcut packs (v7.76). A pack is a `.bmkshortcuts` file, the same container the Text
 * Replacement page exports, so a pack can be read here, previewed, and imported into the user's
 * own shortcuts with the same merge that page uses. Importing never deletes anything.
 */
@Composable
private fun BMKShortcutsPage(
    packs: List<BMKShortcutPack>,
    imported: Map<String, String>,
    importingId: String?,
    loading: Boolean,
    errorMsg: String?,
    dark: Boolean,
    onImport: (BMKShortcutPack) -> Unit,
    onPreview: (BMKShortcutPack) -> Unit,
) {
    val textPrimary = if (dark) Color.White else Color.Black
    val textSecondary = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)

    when {
        loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            BMKIosProgress(sizeDp = 30.dp, color = Color(0xFF0A84FF))
        }
        errorMsg != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tr("Could not load shortcuts"), color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Spacer(Modifier.height(6.dp))
                Text(errorMsg, color = textSecondary, fontSize = 14.sp)
            }
        }
        packs.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(tr("No shortcut packs yet"), color = textSecondary, fontSize = 16.sp)
        }
        else -> LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            for (pack in packs) {
                item(key = pack.id) {
                    BMKShortcutCard(
                        pack = pack,
                        imported = pack.id in imported,
                        importing = importingId == pack.id,
                        dark = dark,
                        onImport = { onImport(pack) },
                        onPreview = { onPreview(pack) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BMKShortcutCard(
    pack: BMKShortcutPack,
    imported: Boolean,
    importing: Boolean,
    dark: Boolean,
    onImport: () -> Unit,
    onPreview: () -> Unit,
) {
    val card = if (dark) Color(0xFF1C1C1E) else Color.White
    val textPrimary = if (dark) Color.White else Color.Black
    val textSecondary = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
    val borderColor = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.07f)
    val rowBg = if (dark) Color(0xFF2C2C2E) else Color(0xFFF2F2F7)
    val accent = Color(0xFF0A84FF)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(card)
            .border(1.dp, borderColor, RoundedCornerShape(18.dp))
            .clickable { onPreview() }
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(pack.name, color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        buildString {
                            if (pack.count > 0) append(tr("{0} shortcuts").replace("{0}", pack.count.toString()))
                            else append(tr("Shortcuts"))
                            if (pack.sizeKb > 0) append(" · ${pack.sizeKb} KB")
                        },
                        color = textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(10.dp))
                when {
                    importing -> BMKIosRing(progress = null, sizeDp = 26.dp, color = accent)
                    imported -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = Color(0xFF34C759), modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(tr("Imported"), color = Color(0xFF34C759), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                    else -> BMKStoreGetPill(label = tr("Import"), color = accent, onClick = onImport)
                }
            }
            if (pack.preview.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(rowBg)
                ) {
                    pack.preview.take(3).forEach { pair ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(pair.first, color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(70.dp))
                            Text(pair.second, color = textPrimary, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

/**
 * The pack before it is imported: every pair the descriptor carries, and one button. The real
 * count comes from the file, so the sheet says how many more there are rather than promising a
 * number it has not read.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BMKShortcutPreviewSheet(
    pack: BMKShortcutPack,
    imported: Boolean,
    importing: Boolean,
    dark: Boolean,
    onDismiss: () -> Unit,
    onImport: () -> Unit,
) {
    val bg = if (dark) Color(0xFF1C1C1E) else Color.White
    val textPrimary = if (dark) Color.White else Color.Black
    val textSecondary = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
    val rowBg = if (dark) Color(0xFF2C2C2E) else Color(0xFFF2F2F7)
    val accent = Color(0xFF0A84FF)

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = bg) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 26.dp)) {
            Text(pack.name, color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            if (pack.description.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(pack.description, color = textSecondary, fontSize = 14.sp)
            }
            if (pack.preview.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.45f).dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(rowBg)
                        .verticalScroll(rememberScrollState())
                ) {
                    pack.preview.forEach { pair ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(pair.first, color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(90.dp))
                            Text(pair.second, color = textPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (pack.count > pack.preview.size)
                        tr("and {0} more").replace("{0}", (pack.count - pack.preview.size).toString())
                    else tr("Every shortcut in the pack is listed above"),
                    color = textSecondary,
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onImport,
                enabled = !importing,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent),
            ) {
                if (importing) {
                    BMKIosRing(progress = null, sizeDp = 20.dp, color = Color.White)
                } else {
                    Text(
                        if (imported) tr("Import Again") else tr("Import {0} Shortcuts").replace("{0}", pack.count.toString()),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                tr("Importing adds them to your own shortcuts. Nothing you already have is deleted."),
                color = textSecondary,
                fontSize = 12.sp,
            )
        }
    }
}

// ---------------------------------------------------------------- helpers

/**
 * The catalog exactly as it sits on disk: the manifest and every descriptor that was stored by an
 * earlier visit, read without touching the network. Null when nothing usable is stored (a first
 * open), which is the one case that waits for the manifest.
 */
private suspend fun bmkCachedStore(
    context: android.content.Context,
    prefs: KeyboardPreferences,
): StoreLoad? = withContext(Dispatchers.IO) {
    runCatching {
        val manifestText = BMKStoreCache.bmkRead(context, BMKThemeRepository.OFFICIAL_REPO)
            ?: return@runCatching null
        val manifest = BMKThemeRepository.bmkFetchManifest(fetchText = { manifestText }).getOrThrow()
        // Only what is already stored: a miss throws, and the repository skips that entry.
        val onlyCached: (String) -> String = { url ->
            BMKStoreCache.bmkRead(context, url) ?: throw java.io.IOException("not cached")
        }
        val themes = ArrayList<BMKTheme>()
        for (path in manifest.themes) {
            BMKThemeRepository.bmkFetchTheme(manifest.baseUrl, path, onlyCached).onSuccess { themes += it }
        }
        if (themes.isEmpty()) return@runCatching null
        val stickers = BMKStickerRepository.fetchPacks(manifest, onlyCached).getOrElse { emptyList() }
        val fonts = BMKFontRepository.bmkFetchFontPacks(manifest, onlyCached).getOrElse { emptyList() }
        val sounds = BMKSoundRepository.bmkFetchSoundPacks(manifest, onlyCached).getOrElse { emptyList() }
        val installedSources = StickerPackStore.get(context).packs().map { it.source }.toSet()
        StoreLoad(
            BMKThemeRepository.bmkListInstalled(context).map { it.id }.toSet() to themes,
            stickers,
            stickers.filter { BMKStickerRepository.sourceId(it) in installedSources }.map { it.id }.toSet(),
            fonts, BMKFontRepository.bmkInstalledFonts(context), prefs.keyFont,
            sounds, BMKSoundRepository.bmkInstalledSoundIds(context), prefs.soundPack, prefs.soundEnabled,
        )
    }.getOrNull()
}

/** Every theme descriptor: fetched a batch at a time, then read back in manifest order. */
private suspend fun bmkLoadThemes(
    context: android.content.Context,
    manifest: BMKManifest,
    force: Boolean,
): List<BMKTheme> = withContext(Dispatchers.IO) {
    val urls = manifest.themes.map { path ->
        if (path.startsWith("http")) path else manifest.baseUrl.trimEnd('/') + "/" + path.trimStart('/')
    }
    val bodies = bmkPrefetch(urls) { url -> BMKStoreCache.bmkRedirectText(context, url, force) }
    val out = ArrayList<BMKTheme>()
    for (path in manifest.themes) {
        BMKThemeRepository.bmkFetchTheme(manifest.baseUrl, path) { url ->
            bodies[url] ?: BMKStoreCache.bmkRedirectText(context, url, force)
        }.onSuccess { out += it }
    }
    out
}

/** Sticker packs and which of them are already installed. */
private suspend fun bmkLoadStickers(
    context: android.content.Context,
    manifest: BMKManifest,
    force: Boolean,
): Pair<List<BMKStickerPack>, Set<String>> = withContext(Dispatchers.IO) {
    val fetch: (String) -> String = { url -> BMKStoreCache.bmkRedirectText(context, url, force) }
    // Only the JSON descriptors: a pack listed as a .wastickers/.zip archive is read from its URL
    // directly and would mean downloading the whole pack just to open the tab.
    val descriptors = manifest.stickers.filter { it.trim().substringBefore('?').endsWith(".json", true) }
    // Warm-up only on a normal open: a pull-to-refresh asks for fresh copies, and prefetching with
    // force would download every descriptor twice.
    if (!force) bmkPrefetch(bmkDescriptorUrls(manifest, descriptors)) { url -> fetch(url) }
    val packs = BMKStickerRepository.fetchPacks(manifest, fetch).getOrElse { emptyList() }
    val installedSources = StickerPackStore.get(context).packs().map { it.source }.toSet()
    packs to packs.filter { BMKStickerRepository.sourceId(it) in installedSources }.map { it.id }.toSet()
}

/** Font packs and the id → installed font map. */
private suspend fun bmkLoadFonts(
    context: android.content.Context,
    manifest: BMKManifest,
    force: Boolean,
): Pair<List<BMKFontPack>, Map<String, String>> = withContext(Dispatchers.IO) {
    val fetch: (String) -> String = { url -> BMKStoreCache.bmkText(context, url, force) }
    if (!force) bmkPrefetch(bmkDescriptorUrls(manifest, manifest.fonts)) { url -> fetch(url) }
    BMKFontRepository.bmkFetchFontPacks(manifest, fetch).getOrElse { emptyList() } to
        BMKFontRepository.bmkInstalledFonts(context)
}

/** Sound packs and the ids already installed. */
private suspend fun bmkLoadSounds(
    context: android.content.Context,
    manifest: BMKManifest,
    force: Boolean,
): Pair<List<BMKSoundPack>, Set<String>> = withContext(Dispatchers.IO) {
    val fetch: (String) -> String = { url -> BMKStoreCache.bmkText(context, url, force) }
    if (!force) bmkPrefetch(bmkDescriptorUrls(manifest, manifest.sounds)) { url -> fetch(url) }
    BMKSoundRepository.bmkFetchSoundPacks(manifest, fetch).getOrElse { emptyList() } to
        BMKSoundRepository.bmkInstalledSoundIds(context)
}

/** Descriptor URLs resolved the same way the repositories resolve them, so the bodies land in the
 *  cache under the exact key the repository will ask for. */
private fun bmkDescriptorUrls(manifest: BMKManifest, paths: List<String>): List<String> =
    paths.mapNotNull { BMKThemeRepository.bmkResolveUrl(manifest.baseUrl, it) }

/**
 * Fetches [urls] six at a time instead of one after another, and keeps the bodies. A failure is
 * simply absent from the map, so the caller falls back to fetching that one URL itself.
 */
private suspend fun bmkPrefetch(urls: List<String>, fetch: (String) -> String): Map<String, String> = coroutineScope {
    val out = java.util.concurrent.ConcurrentHashMap<String, String>()
    for (batch in urls.chunked(6)) {
        batch.map { url ->
            async(Dispatchers.IO) {
                runCatching { fetch(url) }.getOrNull()?.let { out[url] = it }
            }
        }.awaitAll()
    }
    out
}

private fun bmkParseHex(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.Black)

