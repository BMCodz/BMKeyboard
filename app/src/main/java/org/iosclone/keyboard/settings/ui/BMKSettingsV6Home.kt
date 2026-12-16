/*
 * BMKeyboard - Settings home
 * Copyright (c) 2026 BMCodz
 * All rights reserved.
 *
 * This file is part of the BMKeyboard project by BMCodz.
 * Unauthorized copying, modification, or distribution is prohibited.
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

package org.iosclone.keyboard.settings.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import org.iosclone.keyboard.i18n.I18n
import org.iosclone.keyboard.i18n.tr
import org.iosclone.keyboard.layout.KeyboardLayoutFactory
import org.iosclone.keyboard.settings.BMKWhatsNewItem
import org.iosclone.keyboard.settings.KeyboardPreferences
import org.iosclone.keyboard.settings.SettingSpec
import org.iosclone.keyboard.settings.SettingType
import org.iosclone.keyboard.settings.SettingsRegistry
import org.iosclone.keyboard.settings.cached
import org.iosclone.keyboard.settings.dismiss
import org.iosclone.keyboard.settings.dismissedIds
import org.iosclone.keyboard.settings.fetch
import org.iosclone.keyboard.settings.readBool
import org.iosclone.keyboard.settings.readChoice
import org.iosclone.keyboard.settings.readSlider
import org.iosclone.keyboard.settings.save
import org.iosclone.keyboard.settings.writeBool
import org.iosclone.keyboard.settings.writeChoice
import org.iosclone.keyboard.settings.writeInt
import org.iosclone.keyboard.settings.writeSlider
import org.iosclone.keyboard.store.BMKThemeRepository
import org.iosclone.keyboard.translate.TranslateLanguages
import org.iosclone.keyboard.writingtools.AiPresets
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

private fun v6Text(dark: Boolean) = if (dark) IOSDarkText else IOSLightText
private fun v6Sub(dark: Boolean) = if (dark) IOSDarkTextSecondary else IOSLightTextSecondary
private fun v6Sep(dark: Boolean) = if (dark) IOSDarkSeparator else IOSLightSeparator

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
    dark: Boolean,
    stateTick: Int,
    listState: LazyListState,
    query: String,
    onQuery: (String) -> Unit,
    onOpenSubpage: (String) -> Unit,
    onOpenStoreTab: (Int) -> Unit,
    onOpenLanguagePicker: () -> Unit,
    onOpenSheet: (IOSActionSheetSpec) -> Unit,
    onOpenAlert: (IOSAlertSpec) -> Unit,
    onWhatsNewTap: (BMKWhatsNewItem) -> Unit,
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
    val visibleWhatsNew = whatsNew.filter { it.id !in dismissed }

    // The active store theme's name is on disk: read it once, off the main thread.
    var storeThemeName by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(_tick) {
        storeThemeName = if (prefs.themeMode == org.iosclone.keyboard.theme.ThemeMode.STORE && prefs.activeStoreThemeId.isNotBlank()) {
            withContext(Dispatchers.IO) { BMKThemeRepository.bmkFindInstalled(context, prefs.activeStoreThemeId)?.name }
        } else null
    }

    val sections = remember(storeThemeName) { SettingsHomeModel.sections(storeThemeName) }

    val q = query.trim()
    val rowHits = remember(q) {
        if (q.isBlank()) emptyList()
        else sections.flatMap { it.rows }.filter { it.title.contains(q, ignoreCase = true) }
    }
    val specHits = remember(q) { if (q.isBlank()) emptyList() else SettingsRegistry.search(q) }

    fun open(action: SettingsHomeAction) {
        when (action) {
            is SettingsHomeAction.Subpage -> onOpenSubpage(action.id)
            is SettingsHomeAction.Store -> onOpenStoreTab(action.tab)
            SettingsHomeAction.KeyCustomization -> context.startActivity(
                Intent(context, org.iosclone.keyboard.settings.KeyCustomizationActivity::class.java)
            )
            is SettingsHomeAction.Alert -> onOpenAlert(IOSAlertSpec(title = action.title, message = action.message))
            SettingsHomeAction.ReadOnly -> Unit
        }
    }

    // The large title and the search field are the top of the list; the compact bar fades in
    // once the title starts to leave, and its search button puts the cursor back in the same
    // field with whatever was typed still there.
    val collapsed by remember {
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
            contentPadding = PaddingValues(bottom = 40.dp),
        ) {
            item {
                Text(
                    tr("Settings"),
                    fontSize = V7Type.largeTitle,
                    fontWeight = FontWeight.Bold,
                    color = v6Text(dark),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)
                )
            }
            item {
                V7SearchField(
                    query = query,
                    onQuery = onQuery,
                    dark = dark,
                    focusRequester = searchFocus,
                    onFocusChange = { searchFocused = it },
                )
            }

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
                if (rowHits.isEmpty() && specHits.isEmpty()) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            Text(tr("No results"), color = v6Sub(dark), fontSize = 15.sp)
                        }
                    }
                } else {
                    if (rowHits.isNotEmpty()) {
                        item { V7SectionHeader("Settings", dark) }
                        item {
                            V7Card {
                                rowHits.forEachIndexed { i, row ->
                                    HomeRowView(
                                        row = row, prefs = prefs, dark = dark,
                                        showDivider = i != rowHits.lastIndex,
                                        onOpen = { open(row.action) },
                                    )
                                }
                            }
                        }
                    }
                    if (specHits.isNotEmpty()) {
                        item { V7SectionHeader("All Settings", dark) }
                        item {
                            BMKSpecCard(
                                specs = specHits, prefs = prefs, dark = dark, stateTick = stateTick,
                                onOpenSheet = onOpenSheet, onOpenStoreTab = onOpenStoreTab,
                                onOpenAlert = onOpenAlert, onOpenLanguagePicker = onOpenLanguagePicker,
                            )
                        }
                    }
                }
                item { Spacer(Modifier.navigationBarsPadding().height(40.dp)) }
                return@LazyColumn
            }

            item {
                Spacer(Modifier.height(16.dp))
                QuickToggles(prefs = prefs, dark = dark, stateTick = stateTick)
            }

            for (section in sections) {
                item {
                    V7SectionHeader(section.header, dark)
                    V7Card {
                        section.rows.forEachIndexed { i, row ->
                            HomeRowView(
                                row = row, prefs = prefs, dark = dark,
                                showDivider = i != section.rows.lastIndex,
                                onOpen = { open(row.action) },
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.navigationBarsPadding().height(40.dp)) }
        }

        AnimatedVisibility(
            visible = collapsed,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(120)),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            V7CompactBar(
                title = "Settings",
                dark = dark,
                searchActive = query.isNotEmpty() || searchFocused,
                onSearch = {
                    scope.launch {
                        // Straight to the top, so the field is on screen before it takes focus.
                        listState.scrollToItem(0)
                        focusSearchTick++
                    }
                },
            )
        }
    }
}

@Composable
private fun HomeRowView(
    row: SettingsHomeRow,
    prefs: KeyboardPreferences,
    dark: Boolean,
    showDivider: Boolean,
    onOpen: () -> Unit,
) {
    val toggleKey = row.toggleKey
    if (toggleKey != null) {
        // A switch row: same registry key as the subpage, so both stay in step.
        V7ToggleRow(
            title = row.title,
            subtitle = row.subtitle,
            checked = readBool(prefs, toggleKey),
            onCheckedChange = { writeBool(prefs, toggleKey, it) },
            showDivider = showDivider,
        )
        return
    }
    val readOnly = row.action == SettingsHomeAction.ReadOnly
    V7ActionRow(
        title = row.title,
        subtitle = row.subtitleSummary?.invoke(prefs) ?: row.subtitle,
        trailingText = row.summary(prefs),
        onClick = onOpen,
        showChevron = !readOnly,
        showDivider = showDivider,
    )
}

// ------------------------------------------------------------------ quick toggles

private data class QuickToggle(val title: String, val key: String, val iconTitle: String)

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
private fun QuickToggles(prefs: KeyboardPreferences, dark: Boolean, stateTick: Int) {
    val _tick = stateTick
    val items = listOf(
        QuickToggle("Sound", "soundEnabled", "Keystroke Sounds"),
        QuickToggle("Haptics", "hapticsEnabled", "Haptic Feedback"),
        QuickToggle("Auto-Correction", "autocorrectEnabled", "Auto-Correction"),
        QuickToggle("Predictive Text", "predictiveTextEnabled", "Predictive Text Bar"),
    )
    val measurer = rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // The card is inset 16 dp a side; two tiles with a 1 dp gap between them.
        val cardWidth = maxWidth - 32.dp
        val tileWidth = (cardWidth - 1.dp) / 2
        // Inside a tile: 12 dp padding a side, then the icon square and its gap, read from
        // V7GlyphTile instead of guessed. The old 22 + 8 estimate was 10 dp short, so labels
        // that measured as fitting ("Auto-Correction") were clipped when they were drawn.
        val labelRoom = tileWidth - 24.dp - V7GlyphRoom
        val labelRoomPx = with(density) { labelRoom.toPx() } - with(density) { 2.dp.toPx() }
        // The label steps down one point at a time before the four give up the tile shape:
        // the widest label, in the language on screen, has to fit the room it really has.
        val tileFont = listOf(15.sp, 14.sp, 13.sp).firstOrNull { size ->
            val style = TextStyle(fontSize = size, fontWeight = FontWeight.Medium)
            items.all { item -> measurer.measure(text = tr(item.title), style = style, maxLines = 1).size.width <= labelRoomPx }
        }
        val asTiles = cardWidth >= 300.dp && tileFont != null
        val labelStyle = TextStyle(fontSize = tileFont ?: 15.sp, fontWeight = FontWeight.Medium)

        V7SectionHeader("Quick Toggles", dark)
        V7Card {
            if (asTiles) {
                for (rowStart in items.indices step 2) {
                    Row(Modifier.fillMaxWidth()) {
                        QuickTile(items[rowStart], prefs, dark, labelStyle, Modifier.weight(1f))
                        VerticalDivider(color = v6Sep(dark).copy(alpha = 0.55f), thickness = 0.5.dp)
                        QuickTile(items[rowStart + 1], prefs, dark, labelStyle, Modifier.weight(1f))
                    }
                    if (rowStart + 2 < items.size) {
                        HorizontalDivider(color = v6Sep(dark).copy(alpha = 0.55f), thickness = 0.5.dp)
                    }
                }
            } else {
                items.forEachIndexed { i, item ->
                    V7ToggleRow(
                        title = item.title,
                        checked = readBool(prefs, item.key),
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
    item: QuickToggle,
    prefs: KeyboardPreferences,
    dark: Boolean,
    /** The size the four labels were measured at, so what fits is what is drawn. */
    labelStyle: TextStyle,
    modifier: Modifier = Modifier,
) {
    val on = readBool(prefs, item.key)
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
            maxLines = 1,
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
    onOpenSheet: (IOSActionSheetSpec) -> Unit,
    onOpenStoreTab: (Int) -> Unit,
    onOpenAlert: (IOSAlertSpec) -> Unit,
    onOpenLanguagePicker: () -> Unit,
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
                    val options = t.options
                    V7ActionRow(
                        title = spec.title, subtitle = spec.subtitle,
                        trailingText = readChoice(prefs, spec.key)?.let { labelForChoiceV6(spec.key, it) }?.takeIf { it.isNotBlank() },
                        onClick = {
                            onOpenSheet(IOSActionSheetSpec(
                                title = spec.title, options = options,
                                selectedIndex = options.indexOfFirst { it == labelForChoiceV6(spec.key, readChoice(prefs, spec.key) ?: "") },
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
                                    writeChoice(prefs, spec.key, choiceValueV6(spec.key, options[i]))
                                }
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
    "translationTargetLang" -> prefs.translationTargetLang
    "translationSourceLang" -> if (prefs.translationSourceLang == "auto") "Automatic" else prefs.translationSourceLang
    "dictationEngine" -> prefs.dictationEngine.name
    else -> null
}

private fun onActionV6(
    spec: SettingSpec,
    prefs: KeyboardPreferences,
    context: android.content.Context,
    onOpenStoreTab: (Int) -> Unit,
    onOpenAlert: (IOSAlertSpec) -> Unit,
    onOpenSheet: (IOSActionSheetSpec) -> Unit,
    onOpenLanguagePicker: () -> Unit,
) {
    when (spec.key) {
        "activeStoreThemeId" -> onOpenStoreTab(0)
        "spaceBarText" -> onOpenAlert(IOSAlertSpec(
            title = "Space Bar Text", message = "Your own word on the space bar. Leave empty to remove.",
            inputInitial = prefs.spaceBarText, inputHint = "Space",
            confirmText = "Save", dismissText = "Cancel",
        ) { v -> prefs.spaceBarText = v.take(24) })
        "customSymbols" -> onOpenAlert(IOSAlertSpec(
            title = "Your Symbols", message = "Up to 10 characters or emoji on the #+= page. Leave empty to remove.",
            inputInitial = prefs.customSymbols, inputHint = "→✓°©§¶∞≈",
            confirmText = "Save", dismissText = "Cancel",
        ) { v -> prefs.customSymbols = KeyboardLayoutFactory.symbolList(v).joinToString("") })
        "aiProvider" -> onOpenSheet(IOSActionSheetSpec(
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
        "geminiApiKey" -> onOpenAlert(IOSAlertSpec(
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
                Toast.makeText(context, tr("API Key saved"), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, tr("That key looks too short. Paste the full API key."), Toast.LENGTH_SHORT).show()
            }
        })
        "geminiModel" -> onOpenAlert(IOSAlertSpec(
            title = "Gemini Model", message = "The model's name. Leave empty for the default.",
            inputInitial = prefs.geminiModel, inputHint = "gemini-2.5-flash",
            confirmText = "Save", dismissText = "Cancel",
        ) { v -> prefs.geminiModel = v.trim() })
        "customAiBaseUrl" -> onOpenAlert(IOSAlertSpec(
            title = "Server Address", message = "The address up to /v1.",
            inputInitial = prefs.customAiBaseUrl, inputHint = "https://api.openai.com/v1",
            confirmText = "Save", dismissText = "Cancel",
        ) { v -> prefs.customAiBaseUrl = v.trim().trimEnd('/') })
        "customAiModel" -> onOpenAlert(IOSAlertSpec(
            title = "Model", message = "The model's name on that server, e.g. gpt-4o-mini, llama3.2.",
            inputInitial = prefs.customAiModel, inputHint = "gpt-4o-mini",
            confirmText = "Save", dismissText = "Cancel",
        ) { v -> prefs.customAiModel = v.trim() })
        "customAiKey" -> onOpenAlert(IOSAlertSpec(
            title = "API Key", message = "Only if the service needs one.",
            inputInitial = prefs.customAiKey, inputHint = "sk-…",
            inputPassword = true, confirmText = "Save", dismissText = "Cancel",
        ) { raw -> prefs.customAiKey = raw.trim().replace(Regex("\\s+"), "") })
        "appLanguage", "activeLanguage" -> onOpenSheet(IOSActionSheetSpec(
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
        "translationTargetLang" -> onOpenSheet(IOSActionSheetSpec(
            title = "Translate To",
            options = listOf("Same as App Language") + TranslateLanguages.codes.map { TranslateLanguages.name(it) },
            selectedIndex = if (prefs.translationTargetLang == "app") 0 else 1 + TranslateLanguages.codes.indexOf(prefs.translationTargetLang).coerceAtLeast(0),
        ) { which -> prefs.translationTargetLang = if (which == 0) "app" else TranslateLanguages.codes[which - 1] })
        "translationSourceLang" -> onOpenSheet(IOSActionSheetSpec(
            title = "Translate From",
            options = listOf("Automatic") + TranslateLanguages.codes.map { TranslateLanguages.name(it) },
            selectedIndex = if (prefs.translationSourceLang == "auto") 0 else 1 + TranslateLanguages.codes.indexOf(prefs.translationSourceLang).coerceAtLeast(0),
        ) { which -> prefs.translationSourceLang = if (which == 0) "auto" else TranslateLanguages.codes[which - 1] })
        "keyRemap", "customLongPress", "customHints" -> context.startActivity(
            Intent(context, org.iosclone.keyboard.settings.KeyCustomizationActivity::class.java)
        )
        else -> Toast.makeText(context, tr("Open this from the keyboard"), Toast.LENGTH_SHORT).show()
    }
}

/** Choice values the preferences store (the same mapping the old home used). */
internal fun choiceValueV6(key: String, label: String): String = when (key) {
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

internal fun labelForChoiceV6(key: String, value: String): String = when (key) {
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
    onOpenSheet: (IOSActionSheetSpec) -> Unit,
    onOpenStoreTab: (Int) -> Unit,
    onOpenAlert: (IOSAlertSpec) -> Unit,
    onOpenLanguagePicker: () -> Unit,
) {
    val groups = remember(id, specs) {
        val skip = SettingsSubpageModel.skipKeys(id)
        SettingsSubpageModel.layout(id, specs.filter { it.key !in skip }, fallbackHeader)
    }
    for ((header, rows) in groups) {
        V7SectionHeader(header, dark)
        BMKSpecCard(
            specs = rows, prefs = prefs, dark = dark, stateTick = stateTick,
            onOpenSheet = onOpenSheet, onOpenStoreTab = onOpenStoreTab,
            onOpenAlert = onOpenAlert, onOpenLanguagePicker = onOpenLanguagePicker,
        )
    }
}

/** When the announcements were last downloaded (BMKWhatsNew.save writes this). */
private fun whatsNewFetchedAt(context: android.content.Context): Long =
    context.getSharedPreferences("bm_whatsnew", android.content.Context.MODE_PRIVATE).getLong("fetchedAt", 0L)

/** Twelve hours: the carousel stays current without a network round trip on every open. */
private const val WHATS_NEW_TTL_MS = 12L * 60L * 60L * 1000L
