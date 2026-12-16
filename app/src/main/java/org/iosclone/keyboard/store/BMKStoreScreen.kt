/*
 * BMKeyboard - BMK Theme Store
 * Copyright (c) 2026 BMCodz
 * All rights reserved.
 *
 * This file is part of the BMKeyboard project by BMCodz.
 * Unauthorized copying, modification, or distribution is prohibited.
 */

package org.iosclone.keyboard.store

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
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.snapshotFlow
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
import org.iosclone.keyboard.service.IOSInputMethodService
import org.iosclone.keyboard.settings.KeyboardPreferences
import org.iosclone.keyboard.stickers.StickerPackStore
import org.iosclone.keyboard.settings.ui.BMKStatusBar
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.filled.Refresh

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
    var isCollapsed by remember { mutableStateOf(false) }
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

    LaunchedEffect(gridState) {
        snapshotFlow {
            gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 30
        }.collect { collapsed -> isCollapsed = collapsed }
    }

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
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            if (!isCollapsed) {
                BMKBigTopBar(
                    dark = dark,
                    onClose = onClose,
                    onRefresh = { refreshTick++ },
                    refreshing = refreshing,
                    onSearch = { searchActive = !searchActive }
                )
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
            } else {
                BMKCompactTopBar(
                    dark = dark,
                    onClose = onClose,
                    onRefresh = { refreshTick++ },
                    refreshing = refreshing,
                    onSearch = { searchActive = true; isCollapsed = false }
                )
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f)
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
                                        "Install failed: ${e.message ?: e.javaClass.simpleName}",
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
                                        "${pack.name} installed",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }.onFailure { e ->
                                    android.util.Log.e("BMKStore", "Sticker install failed for ${pack.id}", e)
                                    android.widget.Toast.makeText(
                                        context,
                                        "Install failed: ${e.message ?: e.javaClass.simpleName}",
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
                                    android.widget.Toast.makeText(context, "${pack.name} installed", android.widget.Toast.LENGTH_SHORT).show()
                                }.onFailure { e ->
                                    android.widget.Toast.makeText(context, "Install failed: ${e.message ?: "unknown error"}", android.widget.Toast.LENGTH_LONG).show()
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
                                    android.widget.Toast.makeText(context, "Remove failed: ${e.message ?: "unknown error"}", android.widget.Toast.LENGTH_LONG).show()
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
                                    android.widget.Toast.makeText(context, "${pack.name} installed", android.widget.Toast.LENGTH_SHORT).show()
                                }.onFailure { e ->
                                    android.widget.Toast.makeText(context, "Install failed: ${e.message ?: "unknown error"}", android.widget.Toast.LENGTH_LONG).show()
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
                                    android.widget.Toast.makeText(context, "Remove failed: ${e.message ?: "unknown error"}", android.widget.Toast.LENGTH_LONG).show()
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
                                "${pack.name} installed",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }.onFailure { e ->
                            android.util.Log.e("BMKStore", "Sticker install failed for ${pack.id}", e)
                            android.widget.Toast.makeText(
                                context,
                                "Install failed: ${e.message ?: e.javaClass.simpleName}",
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
                            "${pack.name} removed",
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
                                "Install failed: ${e.message ?: e.javaClass.simpleName}",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                        installingId = null
                    }
                },
                onApply = { t ->
                    appliedId = BMKThemeApplier.bmkApplyToKeyboard(context, prefs, t.id)
                    IOSInputMethodService.running?.get()?.refreshStoreTheme()
                }
            )
        }
    }
}

// ---------------------------------------------------------------- top bars

@Composable
private fun BMKBigTopBar(
    dark: Boolean,
    onClose: () -> Unit,
    onRefresh: () -> Unit,
    refreshing: Boolean,
    onSearch: () -> Unit,
) {
    val textPrimary = if (dark) Color.White else Color.Black
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onClose, modifier = Modifier.padding(end = 8.dp)) {
            Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = textPrimary, modifier = Modifier.size(28.dp))
        }
        Text(
            "Store",
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
            color = textPrimary,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onSearch) {
            Icon(Icons.Filled.Search, contentDescription = "Search", tint = textPrimary, modifier = Modifier.size(24.dp))
        }
        // The header's refresh control: it reloads the catalog from the network
        // (the list itself opens from the stored copy, see LaunchedEffect above).
        IconButton(onClick = onRefresh, enabled = !refreshing) {
            if (refreshing) CircularProgressIndicator(
                modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = textPrimary
            ) else Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = textPrimary, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun BMKCompactTopBar(
    dark: Boolean,
    onClose: () -> Unit,
    onRefresh: () -> Unit,
    refreshing: Boolean,
    onSearch: () -> Unit,
) {
    // The same bar as the Settings pages: the page's own colour, 44 dp, a centred 17 sp semibold
    // title, 44 dp hit targets and a hairline underneath. The old one was a left-aligned row on a
    // 95% white box, which is the plain strip Basem saw.
    val textPrimary = if (dark) Color.White else Color.Black
    val iconTint = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
    Column(Modifier.fillMaxWidth().background(if (dark) Color.Black else Color(0xFFF2F2F7))) {
        Box(Modifier.fillMaxWidth().height(44.dp)) {
            Text(
                "Store",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = textPrimary,
                maxLines = 1,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 96.dp)
            )
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 4.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = textPrimary, modifier = Modifier.size(22.dp))
            }
            Row(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp)) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onSearch),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Search, contentDescription = "Search", tint = iconTint, modifier = Modifier.size(18.dp))
                }
                Box(
                    Modifier.size(44.dp).clip(CircleShape).clickable(enabled = !refreshing, onClick = onRefresh),
                    contentAlignment = Alignment.Center
                ) {
                    if (refreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = iconTint
                        )
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = iconTint, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(if (dark) Color(0xFF38383A) else Color(0xFFD3D3D8))
        )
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
                    if (query.isEmpty()) Text("Search", color = textSecondary, fontSize = 17.sp)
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
                    tab.label,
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
            CircularProgressIndicator(color = Color(0xFF0A84FF))
        }
        errorMsg != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Could not load themes", color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Spacer(Modifier.height(6.dp))
                Text(errorMsg, color = textSecondary, fontSize = 14.sp)
            }
        }
        themes.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No themes yet", color = textSecondary, fontSize = 16.sp)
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
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 2.dp,
                        color = if (dark) Color.White else Color.Black
                    )
                } else {
                    Icon(
                        if (installed) Icons.Filled.Check else Icons.Filled.Add,
                        contentDescription = if (installed) "Installed" else "Install",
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
                "${if (theme.type == "image") "Image" else "Theme"} · ${theme.sizeKb} KB",
                color = textSecondary, fontSize = 11.sp, maxLines = 1
            )
        }
    }
}

// ---------------------------------------------------------------- mini live preview

@Composable
private fun BMKLivePreview(theme: BMKTheme, modifier: Modifier = Modifier) {
    val keyFace = bmkParseHex(theme.colors.keyFace)
    val keyLabel = bmkParseHex(theme.colors.keyLabel)
    val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    val context = LocalContext.current

    // Image themes: show their real background behind the mini keys (no Coil in this project).
    var background by remember(theme.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(theme.id) {
        if (theme.type != "image") return@LaunchedEffect
        background = withContext(Dispatchers.IO) {
            val installed = BMKThemeRepository.bmkFindInstalled(context, theme.id)
            val local = installed?.localBackgroundPath ?: theme.localBackgroundPath
            if (!local.isNullOrBlank() && java.io.File(local).exists()) {
                android.graphics.BitmapFactory.decodeFile(local)
            } else {
                theme.images?.backgroundUrl?.let { bmkDownloadBitmap(it) }
            }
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
            CircularProgressIndicator(color = Color(0xFF0A84FF))
        }
        errorMsg != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Could not load stickers", color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Spacer(Modifier.height(6.dp))
                Text(errorMsg, color = textSecondary, fontSize = 14.sp)
            }
        }
        packs.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                if (installedIds.isEmpty()) "No sticker packs yet" else "No packs match your search",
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

    var preview by remember(pack.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(pack.id, pack.previewUrl) {
        val url = pack.previewUrl ?: return@LaunchedEffect
        preview = withContext(Dispatchers.IO) { bmkDownloadBitmap(url) }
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
                painter = androidx.compose.ui.res.painterResource(org.iosclone.keyboard.R.drawable.ic_sticker),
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
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 2.dp,
                        color = if (dark) Color.White else Color.Black,
                    )
                } else {
                    Icon(
                        if (installed) Icons.Filled.Check else Icons.Filled.Add,
                        contentDescription = if (installed) "Installed" else "Install",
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
                        installing -> "Installing…"
                        installed -> "Remove"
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

    var previewBitmap by remember(pack.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(pack.id, pack.previewUrl) {
        previewBitmap = null
        val url = pack.previewUrl ?: return@LaunchedEffect
        previewBitmap = withContext(Dispatchers.IO) { bmkDownloadBitmap(url) }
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
                        val bmp = android.graphics.BitmapFactory.decodeStream(zf.getInputStream(entry))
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
                    Text("Tags", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = textSecondary)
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
                            CircularProgressIndicator(color = accent)
                        }
                    }
                    stickerBitmaps.isNotEmpty() -> {
                        Text(
                            "Stickers (${stickerBitmaps.size})",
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
                        Text("No preview available", fontSize = 14.sp, color = textSecondary)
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
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                        color = accent
                    )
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
                            if (installed) "Remove" else "Install",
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
        Text("$label · Coming soon", color = textSecondary, fontSize = 16.sp)
    }
}

// ---------------------------------------------------------------- helpers

private fun bmkParseHex(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.Black)

/** Small bitmap loader for store card previews (this project has no Coil dependency). */
private fun bmkDownloadBitmap(url: String): android.graphics.Bitmap? = runCatching {
    val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        instanceFollowRedirects = true
    }
    try {
        conn.inputStream.use { android.graphics.BitmapFactory.decodeStream(it) }
    } finally {
        runCatching { conn.disconnect() }
    }
}.getOrNull()