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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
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
            BMKStoreTab("Stickers", 3)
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

    val gridState = rememberLazyGridState()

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
        if (!force) loading = true
        if (force) refreshing = true
        try {
            val result = withContext(Dispatchers.IO) {
                // The catalog (manifest + one JSON per entry) comes from the copy on
                // disk while it is fresh, so leaving the Store and coming back costs
                // no network call and works with no connection. Refresh forces the
                // network. The packs themselves still download only on Get.
                val pinnedText: (String) -> String = { url -> BMKStoreCache.bmkText(context, url, force = force) }
                val legacyText: (String) -> String = { url -> BMKStoreCache.bmkRedirectText(context, url, force = force) }
                val installed = BMKThemeRepository.bmkListInstalled(context).map { it.id }.toSet()
                val manifest = BMKThemeRepository.bmkFetchManifest(fetchText = legacyText).getOrThrow()
                val list = mutableListOf<BMKTheme>()
                for (path in manifest.themes) {
                    BMKThemeRepository.bmkFetchTheme(manifest.baseUrl, path, legacyText).onSuccess { list += it }
                }
                // Sticker packs share the same manifest; one broken entry is skipped.
                val stickers = BMKStickerRepository.fetchPacks(manifest, legacyText).getOrElse { emptyList() }
                val installedSources = StickerPackStore.get(context).packs().map { it.source }.toSet()
                val installedStickers = stickers
                    .filter { BMKStickerRepository.sourceId(it) in installedSources }
                    .map { it.id }
                    .toSet()
                // Fonts and sounds ride the same manifest; one broken entry is skipped.
                val fontPacks = BMKFontRepository.bmkFetchFontPacks(manifest, pinnedText).getOrElse { emptyList() }
                val fontInstalls = BMKFontRepository.bmkInstalledFonts(context)
                val soundPacks = BMKSoundRepository.bmkFetchSoundPacks(manifest, pinnedText).getOrElse { emptyList() }
                val soundInstalls = BMKSoundRepository.bmkInstalledSoundIds(context)
                val activeFontNow = prefs.keyFont
                val activeSoundNow = prefs.soundPack
                val soundsOnNow = prefs.soundEnabled
                StoreLoad(
                    installed to list, stickers, installedStickers,
                    fontPacks, fontInstalls, activeFontNow,
                    soundPacks, soundInstalls, activeSoundNow, soundsOnNow,
                )
            }
            installedIds = result.themes.first
            remoteThemes = result.themes.second
            remoteStickers = result.stickers
            installedStickerIds = result.installedStickers
            remoteFonts = result.fonts
            installedFonts = result.installedFonts
            activeFont = result.activeFont
            remoteSounds = result.sounds
            installedSounds = result.installedSounds
            activeSound = result.activeSound
            keySoundsOn = result.keySoundsOn
        } catch (e: Exception) {
            android.util.Log.e("BMKStore", "Failed to load store", e)
            errorMsg = e.message ?: "Could not reach the store."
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
                title = tr("Store"),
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
                        onClick = { searchActive = true }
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
                    text = tr("Store"),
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

            if (searchActive || searchQuery.isNotEmpty()) {
                BMKStoreSearchBar(
                    query = searchQuery,
                    onQuery = { searchQuery = it },
                    dark = dark
                )
                Spacer(Modifier.height(12.dp))
            } else {
                Spacer(Modifier.height(8.dp))
            }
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
                        installingId = installingId,
                        loading = loading,
                        errorMsg = errorMsg,
                        dark = dark,
                        gridState = gridState,
                        onInstall = { theme ->
                            scope.launch {
                                installingId = theme.id
                                withContext(Dispatchers.IO) {
                                    BMKThemeRepository.bmkInstall(context, theme)
                                }.onSuccess {
                                    installedIds = installedIds + theme.id
                                }.onFailure { e ->
                                    android.util.Log.e("BMKStore", "Install failed for ${theme.id}", e)
                                    android.widget.Toast.makeText(
                                        context,
                                        tr("Install failed: {0}").replace("{0}", e.message ?: e.javaClass.simpleName),
                                        android.widget.Toast.LENGTH_LONG
                                    ).show()
                                }
                                installingId = null
                            }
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
                        packs = remoteFonts,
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
                        packs = remoteSounds,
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
                    else -> BMKPlaceholderPage(tabs[page].label, dark)
                }
            }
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

        selectedTheme?.let { theme ->
            BMKThemeDetailScreen(
                theme = theme,
                installed = theme.id in installedIds,
                applied = theme.id == appliedId,
                onClose = { selectedTheme = null },
                onInstall = { t ->
                    scope.launch {
                        installingId = t.id
                        withContext(Dispatchers.IO) {
                            BMKThemeRepository.bmkInstall(context, t)
                        }.onSuccess {
                            installedIds = installedIds + t.id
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
private fun BMKStoreSearchBar(query: String, onQuery: (String) -> Unit, dark: Boolean) {
    val bg = if (dark) Color(0xFF1C1C1E) else Color(0xFFE9E9EA)
    val textPrimary = if (dark) Color.White else Color.Black
    val textSecondary = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = textSecondary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                textStyle = TextStyle(color = textPrimary, fontSize = 17.sp),
                cursorBrush = SolidColor(textPrimary),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (query.isEmpty()) Text(tr("Search"), color = textSecondary, fontSize = 17.sp)
                    inner()
                }
            )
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
    
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(card)
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEachIndexed { index, tab ->
            val isSelected = index == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) active else Color.Transparent)
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    tr(tab.label),
                    color = if (isSelected) textActive else textSecondary,
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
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

// ---------------------------------------------------------------- themes page

@Composable
private fun BMKThemesPage(
    themes: List<BMKTheme>,
    installedIds: Set<String>,
    installingId: String?,
    loading: Boolean,
    errorMsg: String?,
    dark: Boolean,
    gridState: LazyGridState,
    onInstall: (BMKTheme) -> Unit,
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
        else -> LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(themes, key = { it.id }) { theme ->
                BMKThemeCard(
                    theme = theme,
                    installed = theme.id in installedIds,
                    installing = installingId == theme.id,
                    dark = dark,
                    onClick = { onOpen(theme) },
                    onInstall = { onInstall(theme) }
                )
            }
        }
    }
}

@Composable
private fun BMKThemeCard(
    theme: BMKTheme,
    installed: Boolean,
    installing: Boolean,
    dark: Boolean,
    onClick: () -> Unit,
    onInstall: () -> Unit,
) {
    val card = if (dark) Color(0xFF1C1C1E) else Color.White
    val textPrimary = if (dark) Color.White else Color.Black
    val textSecondary = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
    val borderColor = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.07f)

    Column(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(card)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable { onClick() }
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(90.dp)
                .background(bmkParseHex(theme.colors.keyboardBackground))
        ) {
            BMKLivePreview(
                theme = theme,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp)
            )

            // Subtle install / installed action in the top-right corner.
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
                    )
                    .clickable(enabled = !installing) { onInstall() },
                contentAlignment = Alignment.Center
            ) {
                if (installing) {
                    BMKIosProgress(sizeDp = 12.dp, color = if (dark) Color.White else Color.Black)
                } else {
                    Icon(
                        if (installed) Icons.Filled.Check else Icons.Filled.Add,
                        contentDescription = if (installed) tr("Installed") else tr("Install"),
                        tint = if (installed) Color.White else if (dark) Color.White else Color.Black,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(theme.name, color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
            Spacer(Modifier.height(1.dp))
            Text(
                tr("{0} · {1} KB").replace("{0}", tr(if (theme.type == "image") "Image" else "Theme")).replace("{1}", theme.sizeKb.toString()),
                color = textSecondary, fontSize = 11.sp, maxLines = 1
            )
        }
    }
}

// ---------------------------------------------------------------- mini live preview

@Composable
private fun BMKLivePreview(theme: BMKTheme, modifier: Modifier = Modifier) {
    // Mini key rows are a physical layout: left-to-right even when the app is mirrored.
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr
    ) {
        BMKLivePreviewBody(theme, modifier)
    }
}

@Composable
private fun BMKLivePreviewBody(theme: BMKTheme, modifier: Modifier = Modifier) {
    val keyFace = bmkParseHex(theme.colors.keyFace)
    val keyLabel = bmkParseHex(theme.colors.keyLabel)
    val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    val context = LocalContext.current

    // Image themes: show their real background behind the mini keys (no Coil in this project).
    var background by remember(theme.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(theme.id) {
        if (theme.type != "image") return@LaunchedEffect
        // The card is 90 dp tall, so the background is decoded for the card and kept in memory:
        // a full-size photo behind every theme card was the heaviest thing in this grid (v7.15).
        val installed = withContext(Dispatchers.IO) { BMKThemeRepository.bmkFindInstalled(context, theme.id) }
        val local = installed?.localBackgroundPath ?: theme.localBackgroundPath
        background = if (!local.isNullOrBlank() && java.io.File(local).exists()) {
            withContext(Dispatchers.IO) { BMKStoreImages.decodeFile(local, BMK_CARD_PX) }
        } else {
            theme.images?.backgroundUrl?.let { BMKStoreImages.load(it, BMK_CARD_PX) }
        }
    }

    Box(
        modifier = modifier.clip(RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        background?.let { bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.20f)))
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            rows.forEachIndexed { idx, row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    // Add horizontal padding to give the "pyramid" shape
                    val indent = if (idx == 1) 12.dp else if (idx == 2) 24.dp else 0.dp
                    if (indent > 0.dp) Spacer(Modifier.width(indent))

                    row.forEach { letter ->
                        Box(
                            Modifier
                                .weight(1f)
                                .height(24.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(keyFace),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(letter.toString(), color = keyLabel, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                        }
                        Spacer(Modifier.width(4.dp))
                    }
                    if (indent > 0.dp) Spacer(Modifier.width(indent))
                }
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

    var stickerBitmaps by remember { mutableStateOf<Map<String, android.graphics.Bitmap>>(emptyMap()) }
    var stickersLoading by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        stickersLoading = true
        stickerBitmaps = withContext(Dispatchers.IO) {
            try {
                val tmp = java.io.File.createTempFile("pack", ".wastickers")
                val conn = (java.net.URL(pack.fileUrl).openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                }
                conn.inputStream.use { java.nio.file.Files.write(tmp.toPath(), it.readBytes()) }
                val result = mutableMapOf<String, android.graphics.Bitmap>()
                val zf = java.util.zip.ZipFile(tmp)
                zf.entries().asSequence()
                    .filter { it.name.endsWith(".webp") || it.name.endsWith(".png") || it.name.endsWith(".gif") }
                    .take(20)
                    .forEach { entry ->
                        val bytes = zf.getInputStream(entry).use { it.readBytes() }
                        val bmp = BMKStoreImages.decodeBytes(bytes, BMK_STICKER_PX)
                        if (bmp != null) result[entry.name] = bmp
                    }
                zf.close()
                result
            } catch (e: Exception) {
                android.util.Log.e("BMKStore", "Failed to load wastickers from ${pack.fileUrl}", e)
                emptyMap()
            }
        }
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
                    stickerBitmaps.isNotEmpty() -> {
                        Text(
                            tr("Stickers ({0})").replace("{0}", stickerBitmaps.size.toString()),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = textSecondary
                        )
                        Spacer(Modifier.height(8.dp))
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.height(200.dp)
                        ) {
                            items(stickerBitmaps.keys.take(20).toList()) { key ->
                                val bmp = stickerBitmaps[key] ?: return@items
                                Box(
                                    Modifier
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.matchParentSize()
                                    )
                                }
                            }
                        }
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

// ---------------------------------------------------------------- helpers

private fun bmkParseHex(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.Black)

