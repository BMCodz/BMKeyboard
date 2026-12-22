/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings.ui

import androidx.lifecycle.repeatOnLifecycle
import android.content.Intent
import android.widget.FrameLayout
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.bmcodz.keyboard.layout.KeyType
import com.bmcodz.keyboard.layout.KeyboardLayoutFactory
import com.bmcodz.keyboard.layout.KeyboardMode
import com.bmcodz.keyboard.layout.LanguageLayout
import com.bmcodz.keyboard.service.LiquidGlassPanelDrawable
import com.bmcodz.keyboard.settings.KeyboardPreferences
import com.bmcodz.keyboard.settings.BMKKeyCustomizationActivity
import com.bmcodz.keyboard.theme.AppearanceConfig
import com.bmcodz.keyboard.theme.KeyboardTheme
import com.bmcodz.keyboard.theme.ThemeColors
import com.bmcodz.keyboard.theme.ThemeEngine
import com.bmcodz.keyboard.theme.ThemePreset
import com.bmcodz.keyboard.view.BMKKeyboardView
import com.bmcodz.keyboard.i18n.tr

/** Swatches offered for tints and label colours. */
val TintPalette = listOf(
    0xFF007AFF, 0xFF5AC8FA, 0xFF34C759, 0xFF30D158, 0xFFFFCC00, 0xFFFF9500,
    0xFFFF3B30, 0xFFFF2D55, 0xFFAF52DE, 0xFF5856D6, 0xFF8E8E93, 0xFF1C1C1E, 0xFFFFFFFF
).map { it.toInt() }

/**
 * The colours offered for the accent: the same list Glass Tint shows, minus white. No "no colour"
 * entry either, because Blue Accents being off is what means no accent. The first one is the
 * default, stored as 0, so it keeps following light and dark on its own (v7.19).
 */
val AccentPalette = TintPalette.filter { it != 0xFFFFFFFF.toInt() }

/**
 * Live keyboard preview (the real key renderer, not a picture). In [pickMode] a tap
 * selects a key for the per-key editor instead of typing.
 */
/** View tag key for the arrangement the preview last drew. */
private val R_ROWS = "preview_rows".hashCode() or 0x7F000000

@Composable
fun KeyboardPreview(
    prefs: KeyboardPreferences,
    config: AppearanceConfig,
    selectedKeyId: String? = null,
    pickMode: Boolean = false,
    sizeKey: Any? = null,
    overrideTheme: ThemeColors? = null,
    overrideBackgroundBitmap: android.graphics.Bitmap? = null,
    overrideBackgroundContentScale: ContentScale = ContentScale.Crop,
    overrideKeyFaceBitmap: android.graphics.Bitmap? = null,
    /** True when the picture is the user's own: it then keeps the framing he chose. */
    backgroundEditable: Boolean = false,
    /** True while he is dragging or pinching the picture on the preview. */
    backgroundAdjust: Boolean = false,
    /** True when a store theme owns the picture (it dims itself, no dimming slider). */
    backgroundOwnedByTheme: Boolean = false,
    onKeyPicked: (String) -> Unit = {}
) {
    // A keyboard is a physical layout, not UI: it keeps its own left-to-right order even when the
    // rest of the app is mirrored for Arabic.
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr
    ) {
        KeyboardPreviewBody(
            prefs, config, selectedKeyId, pickMode, sizeKey, overrideTheme,
            overrideBackgroundBitmap, overrideBackgroundContentScale, overrideKeyFaceBitmap,
            backgroundEditable, backgroundAdjust, backgroundOwnedByTheme, onKeyPicked
        )
    }
}

@Composable
private fun KeyboardPreviewBody(
    prefs: KeyboardPreferences,
    config: AppearanceConfig,
    selectedKeyId: String? = null,
    pickMode: Boolean = false,
    /** Changes whenever a size / position setting changes, so the preview redraws. */
    sizeKey: Any? = null,
    /** Overrides the resolved theme (e.g. a store theme's colours). */
    overrideTheme: ThemeColors? = null,
    /** Store preview: local/downloaded background image (null keeps the normal panel). */
    overrideBackgroundBitmap: android.graphics.Bitmap? = null,
    /** Content scale for the overridden background bitmap (defaults to Crop). */
    overrideBackgroundContentScale: ContentScale = ContentScale.Crop,
    /** Store preview: local/downloaded key-face texture for image themes. */
    overrideKeyFaceBitmap: android.graphics.Bitmap? = null,
    backgroundEditable: Boolean = false,
    backgroundAdjust: Boolean = false,
    backgroundOwnedByTheme: Boolean = false,
    onKeyPicked: (String) -> Unit = {}
)  {
    val context = LocalContext.current
    val themes = KeyboardTheme(context)
    // Settings outside AppearanceConfig (background picture, space bar text, side padding).
    val tick = PreviewTick.value
    val theme = overrideTheme ?: ThemeEngine.finish(ThemeEngine.apply(themes.resolveBase(prefs.themeMode), config), config, prefs.blueAccents)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(26.dp))
    ) {
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { ctx ->
                val d = ctx.resources.displayMetrics.density
                val panel = LiquidGlassPanelDrawable(d)
                FrameLayout(ctx).apply {
                    background = panel
                    tag = panel
                    val kv = BMKKeyboardView(ctx).apply {
                        previewMode = true
                        preferences = prefs
                        layout = KeyboardLayoutFactory.createLayout(LanguageLayout.QWERTY, KeyboardMode.LOWERCASE).apply {
                            // Two languages on: the bottom row shows the globe, as the real keyboard
                            // does, and emoji moves to the bar above the keys.
                            barLeftKey = if (prefs.enabledLanguages.size > 1) KeyType.GLOBE else KeyType.EMOJI
                            barShowsMic = prefs.dictationEnabled
                        }
                    }
                    addView(kv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
                }
            },
            update = { frame ->
                val panel = frame.tag as LiquidGlassPanelDrawable
                // One path for every picture, drawn by the same drawable the keyboard uses: the
                // preview then shows the real crop, the real framing and the real dimming instead
                // of a second, differently-drawn copy of them.
                tick.hashCode()
                panel.fillColor = theme.keyboardBackground
                panel.image = overrideBackgroundBitmap
                    ?: com.bmcodz.keyboard.theme.KeyboardBackgrounds.bitmap(frame.context, false)
                panel.imageFitCenter = overrideBackgroundContentScale == ContentScale.Fit
                panel.imageZoom = if (backgroundEditable) prefs.customBackgroundZoom else 1f
                panel.imageOffsetX = if (backgroundEditable) prefs.customBackgroundOffsetX else 0f
                panel.imageOffsetY = if (backgroundEditable) prefs.customBackgroundOffsetY else 0f
                panel.imageScrim = if (backgroundOwnedByTheme) 0
                    else com.bmcodz.keyboard.theme.ColorMath.withAlpha(
                        if (theme.isDark) 0xFF000000.toInt() else 0xFFFFFFFF.toInt(), prefs.backgroundDim * 255 / 100)
                panel.highlightColor = theme.panelHighlight
                val kv = frame.getChildAt(0) as BMKKeyboardView
                kv.applyTheme(theme)
                kv.setStoreKeyFace(overrideKeyFaceBitmap)
                kv.appearance = config
                kv.layout?.let { if (it.originalKeySize != prefs.originalKeySize) { it.originalKeySize = prefs.originalKeySize; kv.requestLayout(); kv.invalidate() } }
                kv.highlightedKeyId = selectedKeyId
                kv.onKeyPicked = if (pickMode) { k -> onKeyPicked(com.bmcodz.keyboard.theme.KeyIds.idFor(k)) } else null
                // Mirror the Size & Position settings (read sizeKey so Compose re-runs this block).
                sizeKey.hashCode()
                // The key font (built-in or imported) as the keyboard draws it.
                com.bmcodz.keyboard.view.Motion.fontDir = com.bmcodz.keyboard.settings.CustomFonts.dir(frame.context)
                com.bmcodz.keyboard.view.Motion.applyLabelScale(prefs.keyLabelScale)
                com.bmcodz.keyboard.view.Motion.apply(prefs.animationSpeed, prefs.keyFont)
                kv.invalidate()
                // Your own arrangement from the Layout Editor (English keyboard), as the keyboard shows it.
                val rows = prefs.customLetterRows(LanguageLayout.QWERTY)?.takeIf { KeyboardLayoutFactory.isValidArrangement(LanguageLayout.QWERTY, it) }
                // The bottom row as the keyboard builds it: keys below or in the row, or the ⋮ Tools key.
                val below = prefs.keysBelowKeyboard
                val tools = prefs.toolsKey && !below
                val spec = listOf(rows, below, tools, prefs.emojiKeyInRow)
                if (frame.getTag(R_ROWS) != spec) {
                    frame.setTag(R_ROWS, spec)
                    kv.layout = KeyboardLayoutFactory.createLayout(LanguageLayout.QWERTY, KeyboardMode.LOWERCASE, customRows = rows,
                        emojiInRow = !tools && (prefs.emojiKeyInRow || !below), dictationInRow = tools || (!below && prefs.dictationEnabled)).apply {
                        barLeftKey = if (!below) null else if (prefs.emojiKeyInRow) null else KeyType.EMOJI
                        micIsTools = tools
                        if (!below) barHeightDp = 0f
                        originalKeySize = prefs.originalKeySize
                    }
                }
                kv.layout?.let { l ->
                    l.widthFraction = prefs.keyboardWidthPercent / 100f
                    l.horizontalBias = prefs.keyboardHorizontalBias / 100f
                    l.oneHandedMode = prefs.oneHandedMode
                    l.barShowsMic = prefs.dictationEnabled && prefs.keysBelowKeyboard
                    l.spaceText = prefs.spaceBarText.takeIf { it.isNotBlank() }
                    l.extraSideDp = prefs.sidePaddingDp.toFloat()
                    kv.layout = l
                }
                kv.refreshSize()
            }
        )
        // Drag to move the picture, pinch to zoom it: the panel above draws the result through the
        // same drawable the keyboard uses, so what he frames here is what the keys sit on.
        if (backgroundAdjust) {
            val bmp = overrideBackgroundBitmap
            if (bmp != null) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .pointerInput(bmp, overrideBackgroundContentScale) {
                            detectTransformGestures { _, pan, gestureZoom, _ ->
                                val w = size.width.toFloat()
                                val h = size.height.toFloat()
                                if (w <= 0f || h <= 0f || bmp.width <= 0 || bmp.height <= 0) return@detectTransformGestures
                                val fit = if (overrideBackgroundContentScale == ContentScale.Fit)
                                    minOf(w / bmp.width, h / bmp.height)
                                else maxOf(w / bmp.width, h / bmp.height)
                                val zoom = (prefs.customBackgroundZoom * gestureZoom).coerceIn(1f, 4f)
                                val scale = fit * zoom
                                // Room the picture has to slide before a gap would show.
                                val slackX = ((bmp.width * scale - w) / 2f).coerceAtLeast(1f)
                                val slackY = ((bmp.height * scale - h) / 2f).coerceAtLeast(1f)
                                prefs.customBackgroundZoom = zoom
                                prefs.customBackgroundOffsetX = prefs.customBackgroundOffsetX + pan.x / slackX
                                prefs.customBackgroundOffsetY = prefs.customBackgroundOffsetY + pan.y / slackY
                                PreviewTick.bump()
                            }
                        }
                )
            }
        }
    }
}

/** Bump to redraw the Settings previews after a setting they show but don't observe changed. */
object PreviewTick {
    private val state = androidx.compose.runtime.mutableIntStateOf(0)
    val value: Int get() = state.intValue
    fun bump() { state.intValue++ }
}

@Composable
fun ColorSwatches(
    selected: Int?,
    allowNone: Boolean = false,
    palette: List<Int> = TintPalette,
    onPick: (Int?) -> Unit,
) {
    val dark = isSystemInDarkTheme()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (allowNone) {
            val sel = selected == null
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (dark) Color(0xFF2C2C2E) else Color(0xFFF2F2F7))
                    .border(if (sel) 2.5.dp else 1.dp, if (sel) glassAccent(isSystemInDarkTheme()) else Color(0x33000000), CircleShape)
                    .clickable { onPick(null) },
                contentAlignment = Alignment.Center
            ) { Text("∅", fontSize = 15.sp, color = if (dark) BMKDarkTextSecondary else BMKLightTextSecondary) }
        }
        for (c in palette) {
            val sel = selected == c
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(c))
                    .border(if (sel) 3.dp else 1.dp, if (sel) glassAccent(isSystemInDarkTheme()) else Color(0x22000000), CircleShape)
                    .clickable { onPick(c) }
            )
        }
    }
}

/**
 * The row of accents under the Blue Accents switch, inside the same card. It is the same control
 * Glass Tint uses (its list minus white, and no "no colour" entry), and it changes the accent
 * through the same [onChange] pipeline: the colour is part of [AppearanceConfig], so saving it is
 * what makes the keyboard, the previews and the store previews resolve it (v7.19).
 */
@Composable
fun AccentSwatchRow(config: AppearanceConfig, onChange: (AppearanceConfig) -> Unit) {
    val dark = isSystemInDarkTheme()
    Column(Modifier.fillMaxWidth()) {
        Text(
            tr("Accent Colour"),
            fontSize = 12.5.sp,
            color = if (dark) BMKDarkTextSecondary else BMKLightTextSecondary,
            modifier = Modifier.padding(start = 18.dp, top = 2.dp)
        )
        // The Glass Tint control, same list minus white. No ∅ entry: the accent is always a
        // colour, and Blue Accents being off is what means "no accent". The first swatch is the
        // stock blue, stored as 0 so it keeps following light and dark on its own.
        val chosen = config.accentColor
        val selected = if (chosen == 0) AccentPalette.first() else chosen
        ColorSwatches(selected = selected, allowNone = false, palette = AccentPalette) { c ->
            onChange(config.copy(accentColor = if (c == null || c == AccentPalette.first()) 0 else c))
        }
        androidx.compose.foundation.layout.Spacer(Modifier.height(4.dp))
    }
}

@Composable
fun PresetPicker(selected: ThemePreset, dynamic: Pair<Int, Int> = 0 to 0, onPick: (ThemePreset) -> Unit) {
    val dark = isSystemInDarkTheme()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Material You only where the phone has wallpaper colours (Android 12+).
        for (p in ThemePreset.entries.filter { it != ThemePreset.DYNAMIC || dynamic.first != 0 }) {
            val sel = p == selected
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onPick(p) }) {
                val brush = when (p) {
                    ThemePreset.STOCK -> Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFD1D3D9)))
                    ThemePreset.CUSTOM -> Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red))
                    ThemePreset.DYNAMIC -> Brush.linearGradient(listOf(Color(dynamic.first), Color(dynamic.second)))
                    else -> Brush.linearGradient(listOf(Color(p.keyTint), Color(p.panelTint)))
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(brush)
                        .border(if (sel) 3.dp else 1.dp, if (sel) glassAccent(isSystemInDarkTheme()) else Color(0x22000000), RoundedCornerShape(14.dp))
                )
                Text(
                    p.title, fontSize = 12.sp,
                    color = if (sel) glassAccent(isSystemInDarkTheme()) else if (dark) BMKDarkTextSecondary else BMKLightTextSecondary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

/** "Keyboard Style" group of the main settings screen. */
@Composable
fun KeyboardStyleSection(prefs: KeyboardPreferences, config: AppearanceConfig, onChange: (AppearanceConfig) -> Unit, showPreview: Boolean = true) {
    val context = LocalContext.current
    BMKSectionTitle(title = tr("Keyboard Style"))
    if (showPreview) {
        KeyboardPreview(prefs, config)
        androidx.compose.foundation.layout.Spacer(Modifier.height(10.dp))
    }
    BMKGroupedCard {
        BMKSettingsToggleRow(
            title = tr("Liquid Glass"),
            subtitle = if (config.glassBackground) "See-through, blurred glass like iOS 26" else "Off: solid keyboard background",
            checked = config.glassBackground,
            onCheckedChange = { onChange(config.copy(glassBackground = it)) },
            showDivider = true
        )
        if (config.glassBackground) {
            BMKSettingsSliderRow(
                title = tr("Glass Transparency"),
                value = config.glassTransparency * 100f,
                valueRange = 0f..100f,
                onValueChange = { onChange(config.copy(glassTransparency = it / 100f)) },
                valueDisplay = "${(config.glassTransparency * 100).toInt()}%"
            )
            Text(tr("Glass Tint"), fontSize = 13.sp, color = BMKLightTextSecondary, modifier = Modifier.padding(start = 16.dp, top = 6.dp))
            ColorSwatches(config.glassTint.takeIf { it != 0 }, allowNone = true) { c -> onChange(config.copy(glassTint = c ?: 0)) }
            if (config.glassTint != 0) {
                BMKSettingsSliderRow(
                    title = tr("Tint Strength"),
                    value = config.glassTintStrength * 100f,
                    valueRange = 5f..90f,
                    onValueChange = { onChange(config.copy(glassTintStrength = it / 100f)) },
                    valueDisplay = "${(config.glassTintStrength * 100).toInt()}%"
                )
            }
            BMKSettingsToggleRow(
                title = tr("Blur Behind Keyboard"),
                subtitle = if (android.os.Build.VERSION.SDK_INT >= 31) "Frosts the app behind the glass (Android 12+). Turn off to save a little battery."
                else "Needs Android 12 or newer; the glass stays frosted instead",
                checked = config.glassBlur,
                onCheckedChange = { onChange(config.copy(glassBlur = it)) }
            )
            if (config.glassBlur) BlurStatusLine()
        }
        BMKSettingsToggleRow(
            title = tr("Custom Look"),
            subtitle = if (config.customEnabled) "Themes, tints and per-key styles are on"
            else "Off: the keyboard looks exactly like iOS",
            checked = config.customEnabled,
            onCheckedChange = { onChange(config.copy(customEnabled = it, preset = if (it && config.preset == ThemePreset.STOCK) ThemePreset.OCEAN else config.preset)) },
            showDivider = config.customEnabled
        )
        if (config.customEnabled) {
            Text(tr("Theme"), fontSize = 13.sp, color = BMKLightTextSecondary, modifier = Modifier.padding(start = 16.dp, top = 10.dp))
            PresetPicker(config.preset, config.dynamicKey to config.dynamicPanel) { onChange(config.copy(preset = it)) }
            if (config.preset == ThemePreset.CUSTOM) {
                Text(tr("Key Tint"), fontSize = 13.sp, color = BMKLightTextSecondary, modifier = Modifier.padding(start = 16.dp, top = 4.dp))
                ColorSwatches(config.keyTint) { c -> c?.let { onChange(config.copy(keyTint = it)) } }
                BMKSettingsSliderRow(
                    title = tr("Key Tint Strength"),
                    value = config.keyTintStrength * 100f,
                    valueRange = 0f..90f,
                    onValueChange = { onChange(config.copy(keyTintStrength = it / 100f)) },
                    valueDisplay = "${(config.keyTintStrength * 100).toInt()}%"
                )
                Text(tr("Background Tint"), fontSize = 13.sp, color = BMKLightTextSecondary, modifier = Modifier.padding(start = 16.dp, top = 4.dp))
                ColorSwatches(config.panelTint) { c -> c?.let { onChange(config.copy(panelTint = it)) } }
                BMKSettingsSliderRow(
                    title = tr("Background Tint Strength"),
                    value = config.panelTintStrength * 100f,
                    valueRange = 0f..90f,
                    onValueChange = { onChange(config.copy(panelTintStrength = it / 100f)) },
                    valueDisplay = "${(config.panelTintStrength * 100).toInt()}%"
                )
            }
            BMKSettingsToggleRow(
                title = tr("Liquid Glass Keys"),
                subtitle = tr("Glossy sheen and light rim on every key"),
                checked = config.glassKeys,
                onCheckedChange = { onChange(config.copy(glassKeys = it)) }
            )
            BMKSettingsActionRow(
                title = tr("Customize Individual Keys"),
                subtitle = tr("Tint, label colour or your own PNG on any key"),
                trailingText = if (config.perKey.isEmpty()) null else "${config.perKey.size}",
                onClick = { context.startActivity(Intent(context, BMKKeyCustomizationActivity::class.java)) },
                showDivider = false
            )
        }
    }
}

/** iOS-style list with checkmarks (several can be on) and a Done button. */
@Composable
fun BMKMultiSelectSheet(title: String, options: List<String>, selected: Set<Int>, onDone: (Set<Int>) -> Unit) = CompactDialogText {
    // Back closes the sheet without confirming a half-made selection.
    BMKBackClosesOverlay { onDone(selected) }
    val dark = isSystemInDarkTheme()
    var picked by remember { mutableStateOf(selected) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .tapOutsideToClose { onDone(picked) },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .systemBarsPadding()
                .padding(8.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(if (dark) BMKDarkCardBackground else BMKLightCardBackground)
                .keepTapsInside()
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr(title), fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    color = if (dark) BMKDarkText else BMKLightText, modifier = Modifier.weight(1f))
                Text(tr("Done"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    color = glassAccent(dark), modifier = Modifier.clickable { onDone(picked) })
            }
            Column(Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.6f).dp).verticalScroll(rememberScrollState())) {
                options.forEachIndexed { i, name ->
                    val on = i in picked
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { picked = if (on) picked - i else picked + i }
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(name, fontSize = 16.sp, color = if (dark) BMKDarkText else BMKLightText, modifier = Modifier.weight(1f))
                        if (on) Text("✓", fontSize = 18.sp, color = glassAccent(dark))
                    }
                }
            }
        }
    }
}


/**
 * Whether the blur really works on this phone right now, in plain words, so a see-through
 * keyboard is never a mystery: Android (or the phone maker) can switch window blur off.
 */
@Composable
private fun BlurStatusLine() {
    val context = LocalContext.current
    var status by remember { mutableStateOf(blurStatusNow(context)) }
    var detail by remember { mutableStateOf("") }
    // Only while the screen is showing (no polling in the background).
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) {
                status = blurStatusNow(context)
                detail = com.bmcodz.keyboard.service.BMKInputMethodService.running?.get()?.blurDebug ?: ""
                kotlinx.coroutines.delay(1000)
            }
        }
    }
    val (dot, text) = when (status) {
        com.bmcodz.keyboard.service.BMKInputMethodService.BlurStatus.WORKING ->
            Color(0xFF34C759) to "Blur is on behind the keyboard."
        com.bmcodz.keyboard.service.BMKInputMethodService.BlurStatus.WAITING ->
            Color(0xFFFF9F0A) to "Open the keyboard to check blur. Until it starts, the glass stays frosted."
        com.bmcodz.keyboard.service.BMKInputMethodService.BlurStatus.OFF_BY_ANDROID ->
            Color(0xFFFF453A) to "Android has blur turned off right now, so the glass is frosted instead. Usually it's Power Saving, Reduce Transparency / Reduce Blur in Accessibility, or \"Allow window-level blurs\" in Developer options. Some phones don't allow it at all."
        com.bmcodz.keyboard.service.BMKInputMethodService.BlurStatus.UNSUPPORTED ->
            Color(0xFF8E8E93) to "Blur needs Android 12 or newer. The glass stays frosted."
        com.bmcodz.keyboard.service.BMKInputMethodService.BlurStatus.OFF_IN_SETTINGS ->
            Color(0xFF8E8E93) to "Blur is off."
    }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 5.dp).size(8.dp).clip(CircleShape).background(dot))
        Column(Modifier.padding(start = 8.dp)) {
            Text(text, fontSize = 13.sp, color = BMKLightTextSecondary)
            if (status == com.bmcodz.keyboard.service.BMKInputMethodService.BlurStatus.WAITING && detail.isNotEmpty())
                Text(tr("Details: {0}").replace("{0}", detail), fontSize = 11.sp, color = BMKLightTextSecondary.copy(alpha = 0.7f))
        }
    }
}

private fun blurStatusNow(context: android.content.Context): com.bmcodz.keyboard.service.BMKInputMethodService.BlurStatus {
    if (android.os.Build.VERSION.SDK_INT < 31) return com.bmcodz.keyboard.service.BMKInputMethodService.BlurStatus.UNSUPPORTED
    // The keyboard knows best what it's doing (HyperOS can report cross-window blur as off to
    // this screen while the keyboard is blurring fine).
    com.bmcodz.keyboard.service.BMKInputMethodService.running?.get()?.blurStatus()?.let { st ->
        if (st == com.bmcodz.keyboard.service.BMKInputMethodService.BlurStatus.WORKING ||
            st == com.bmcodz.keyboard.service.BMKInputMethodService.BlurStatus.OFF_IN_SETTINGS) return st
    }
    val wm = context.getSystemService(android.view.WindowManager::class.java)
    val allowed = try { wm?.isCrossWindowBlurEnabled == true } catch (_: Throwable) { false }
    if (!allowed) return com.bmcodz.keyboard.service.BMKInputMethodService.BlurStatus.OFF_BY_ANDROID
    val ime = com.bmcodz.keyboard.service.BMKInputMethodService.running?.get() ?: return com.bmcodz.keyboard.service.BMKInputMethodService.BlurStatus.WAITING
    return ime.blurStatus()
}
