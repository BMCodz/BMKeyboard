/*
 * BMKeyboard - Settings v7 visual primitives
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 *
 * The look of the Settings screens, in one place: a flat opaque card with a 10 dp corner,
 * 44 dp rows, hairline separators that start under the label, a small coloured square in
 * front of every row, and the compact navigation bar the home page shows once the list
 * scrolls.
 *
 * Why these numbers, not the v6 ones:
 *  - The v6 cards were Liquid Glass: 22 dp corners, a translucent fill and a soft shadow.
 *    Basem's reference is the opposite - the surface is flat and opaque, the corner is
 *    small, and the separators are visible hairlines. That hard edge is what reads as iOS.
 *  - A row is 44 dp tall and the icon sits in a 28 dp rounded square, so the label starts
 *    at 56 dp and every separator starts there too. That is the iOS Settings rhythm.
 *  - Colours: the app's accent stays graphite (BMKBlue in SettingsTheme), so the switches
 *    and sliders are unchanged. The coloured squares are the only place iOS blue and its
 *    neighbours appear, exactly as in the reference, and they carry white glyphs.
 *
 * Every composable here reads the theme itself (isSystemInDarkTheme), the same way
 * BMKGroupedCard and BMKSettingsActionRow do, so a caller never has to pass `dark`.
 */

package com.bmcodz.keyboard.settings.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bmcodz.keyboard.i18n.I18n
import com.bmcodz.keyboard.i18n.tr

// ------------------------------------------------------------------ palette

internal fun v7Page(dark: Boolean): Color = if (dark) Color(0xFF000000) else Color(0xFFF2F2F7)
internal fun v7CardFill(dark: Boolean): Color = if (dark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
internal fun v7CardEdge(dark: Boolean): Color = if (dark) Color(0xFF2C2C2E) else Color(0x00000000)
internal fun v7Text(dark: Boolean): Color = if (dark) Color(0xFFFFFFFF) else Color(0xFF000000)
internal fun v7Sub(dark: Boolean): Color = if (dark) Color(0xFF8E8E93) else Color(0xFF8A8A8E)

/** Section headers are a touch darker than a row's value, as on iOS. */
internal fun v7Header(dark: Boolean): Color = if (dark) Color(0xFF8E8E93) else Color(0xFF6D6D72)

/** The hairline between two rows. Full strength, not a faded one: iOS separators are crisp. */
internal fun v7Hairline(dark: Boolean): Color = if (dark) Color(0xFF38383A) else Color(0xFFD3D3D8)

internal fun v7Chevron(dark: Boolean): Color = if (dark) Color(0xFF4A4A4C) else Color(0xFFC4C4C6)
internal fun v7FieldFill(dark: Boolean): Color = if (dark) Color(0xFF1C1C1E) else Color(0xFFE9E9EA)

// ------------------------------------------------------------------ type scale

/**
 * One type scale for every Settings surface, so a title, a bar and a row read as one system
 * instead of three sets of numbers that happened to sit close together.
 *
 * It is the iOS 18 shape at a slightly tighter size: a 30 pt page title, a 17 pt navigation title,
 * a 16 pt row title with a 15 pt value under it, 13 pt footnotes and a 12 pt section header. The
 * row size is the one that matters: at 16 pt the longest labels the app has ("Keyboard Size &
 * Position", "Text Replacement & Word Lists") stay on one line at 360 dp, and the scale is capped
 * at a 1.15 system font multiplier in [BMKSettingsEntry] so a large system font cannot wrap them.
 */
internal object V7Type {
    /** Page title. iOS 18 draws it at 34 pt; at 30 the longest page title still fits one line. */
    val largeTitle = 30.sp
    val nav = 17.sp

    /**
     * Row title. 16 pt keeps "Keyboard Size & Position" and "Text Replacement & Word Lists" on one
     * line at a 360 dp width even with the system font size turned up (capped at 1.15 below), and
     * still reads at the same weight as the rest of the app.
     */
    val row = 16.sp

    /** A row's trailing value or summary. One step under the title, never equal to it. */
    val value = 15.sp

    /** Subtitles, footnotes and the description under a row. */
    val sub = 13.sp

    /** The small uppercase header above a card. */
    val section = 12.sp

    // Line heights belong to the scale: text of the same size has to sit on the same rhythm.
    val largeTitleLine = 34.sp
    val rowLine = 21.sp
    val valueLine = 20.sp
    val subLine = 17.sp
}

// The iOS accent hues, used only for the little icon squares.
private val V7Blue = Color(0xFF007AFF)
private val V7Indigo = Color(0xFF5856D6)
private val V7Purple = Color(0xFFAF52DE)
private val V7Pink = Color(0xFFFF2D55)
private val V7Red = Color(0xFFFF3B30)
private val V7Orange = Color(0xFFFF9500)
private val V7Yellow = Color(0xFFFFCC00)
private val V7Green = Color(0xFF34C759)
private val V7Teal = Color(0xFF30B0C7)
private val V7Gray = Color(0xFF8E8E93)
private val V7GraphiteLight = Color(0xFF1C1C1E)
private val V7GraphiteDark = Color(0xFF48484A)

/** Row geometry: a 28 dp square, a 12 dp gap, so the label starts 56 dp in. */
private val V7Tile = 28.dp
private val V7TileGap = 12.dp
private val V7RowStart = 16.dp
// iOS 18 keeps 16 dp between a row's trailing control and the card edge. At 12 the switch sat
// closer to the edge than the label did on the other side, which is what read as lopsided.
private val V7RowEnd = 16.dp
internal val V7DividerInset: Dp = V7RowStart + V7Tile + V7TileGap

/** The width a row's icon square takes, gap included: what a label has to sit after. */
internal val V7GlyphRoom: Dp = V7Tile + V7TileGap

/**
 * The top of every Settings page, in three numbers.
 *
 * iOS reserves the 44 dp navigation row even when nothing is written in it, and starts a large title
 * a step below that row rather than against the status bar. A title with no gap of its own reads as
 * glued to the top of the screen, which is exactly what the home page was doing: it drew its title
 * straight under the status bar because its bar only exists once you scroll.
 *
 * The home, the subpages and the Store all read these, so there is one rule instead of three
 * paddings that had drifted to 8, 8 and 6.
 */
internal val V7BarRow: Dp = 44.dp
internal val V7LargeTitleTop: Dp = 10.dp
internal val V7LargeTitleBottom: Dp = 12.dp

/** A large title's whole block: the gap above it, its own line, and the gap under it. */
internal val V7LargeTitleBlock: Dp = V7LargeTitleTop + 34.dp + V7LargeTitleBottom

/**
 * The colour of a row's square, from the row's English title. Deliberately a small set of
 * iOS hues: it should help the eye find a group, not turn the page into a rainbow.
 */
internal fun v7IconColor(title: String, dark: Boolean): Color {
    val t = title.lowercase()
    fun has(vararg k: String) = k.any { t.contains(it) }
    return when {
        has("reset", "clear", "delete", "remove", "uninstall") -> V7Red
        has("privacy", "incognito", "legal", "app lock") -> V7Gray
        has("sound", "haptic", "vibration", "animation", "motion", "key font", "feedback") -> V7Orange
        has("clipboard", "history") -> V7Teal
        has("writing tools", "ai ", "gemini", "model", "server") -> V7Indigo
        has("translate", "dictation", "voice", "microphone", "speech") -> V7Blue
        has("text replacement", "word list", "shortcut", "layout editor", "symbol") -> V7Purple
        has("emoji", "sticker") -> V7Pink
        has("backup", "back up", "restore", "share my setup", "import a setup", "setup") -> V7Green
        has("update", "what's new", "credits", "about", "version", "how ") -> V7Gray
        // The Store row is blue, like the rest of the rows that lead somewhere; the tiles inside
        // the Store keep the graphite that sets them apart from Settings proper.
        has("store") && !has("restore") -> V7Blue
        has("themes", "fonts", "sounds", "stickers") -> if (dark) V7GraphiteDark else V7GraphiteLight
        has("theme", "appearance", "colour", "color", "tint", "background") -> V7Yellow
        else -> V7Blue
    }
}

// ------------------------------------------------------------------ card and header

/**
 * A settings card: opaque, 10 dp corners, no shadow. In dark mode a 0.5 dp edge keeps the
 * card from dissolving into the black page.
 */
@Composable
fun V7Card(content: @Composable ColumnScope.() -> Unit) {
    val dark = isSystemInDarkTheme()
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(shape)
            .background(v7CardFill(dark))
            .then(if (dark) Modifier.border(0.5.dp, v7CardEdge(dark), shape) else Modifier),
        content = content
    )
}

/**
 * One row's slice of a Settings card.
 *
 * A card used to be a single list item, so when its top edge scrolled into view all four or five
 * of its rows were composed and measured in that one frame — the spike a fast fling runs into.
 * Each row is its own list item now, and this draws the part of the card that row owns: the
 * card's fill, its rounded corners only on the card's first and last row, and its hairline edge
 * in dark mode. A slice's border also draws an edge along its top and bottom; those land exactly
 * on the divider the row already draws, so nothing new is visible (v7.24).
 */
fun Modifier.v7CardSlice(dark: Boolean, first: Boolean, last: Boolean): Modifier {
    val shape = RoundedCornerShape(
        topStart = if (first) 10.dp else 0.dp,
        topEnd = if (first) 10.dp else 0.dp,
        bottomStart = if (last) 10.dp else 0.dp,
        bottomEnd = if (last) 10.dp else 0.dp,
    )
    var m: Modifier = this.fillMaxWidth().padding(horizontal = 16.dp)
    // The card's own clip, kept on the two rows that own a rounded corner, so a press highlight
    // cannot spill past it. A middle row needs none: a rectangle cannot spill.
    if (first || last) m = m.clip(shape)
    m = m.background(v7CardFill(dark), shape)
    // The card's hairline, drawn only where the card's outline actually is: the two sides on every
    // slice, and the top or bottom edge plus its corners on the first and last slice. A plain
    // border() would also stroke the row's own top and bottom, and that line is drawn after the
    // divider above it and would paint over it — a different grey on every row boundary (v7.27).
    if (dark) {
        m = m.drawBehind {
            val stroke = 0.5.dp.toPx()
            val r = 10.dp.toPx()
            val w = size.width
            val h = size.height
            val edge = v7CardEdge(dark)
            val half = stroke / 2f
            val box = Size(2 * r - stroke, 2 * r - stroke)
            drawLine(edge, Offset(half, if (first) r else 0f), Offset(half, if (last) h - r else h), stroke)
            drawLine(edge, Offset(w - half, if (first) r else 0f), Offset(w - half, if (last) h - r else h), stroke)
            if (first) {
                drawLine(edge, Offset(r, half), Offset(w - r, half), stroke)
                drawArc(edge, 180f, 90f, false, Offset(half, half), box, style = Stroke(stroke))
                drawArc(edge, 270f, 90f, false, Offset(w - 2 * r + half, half), box, style = Stroke(stroke))
            }
            if (last) {
                drawLine(edge, Offset(r, h - half), Offset(w - r, h - half), stroke)
                drawArc(edge, 0f, 90f, false, Offset(w - 2 * r + half, h - 2 * r + half), box, style = Stroke(stroke))
                drawArc(edge, 90f, 90f, false, Offset(half, h - 2 * r + half), box, style = Stroke(stroke))
            }
        }
    }
    return m
}

/** The header above a card: small, grey, uppercase, aligned with the card's own edge. */
@Composable
fun V7SectionHeader(title: String, dark: Boolean) {
    Text(
        text = I18n.upper(tr(title)),
        fontSize = V7Type.section,
        fontWeight = FontWeight.Normal,
        lineHeight = 16.sp,
        // Arabic has no case and letter spacing breaks its joins: none for a mirrored label.
        letterSpacing = if (com.bmcodz.keyboard.i18n.I18n.isRtl) 0.sp else 0.5.sp,
        color = v7Header(dark),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 6.dp)
    )
}

/**
 * A page title that always stays on one line.
 *
 * The size steps down from [maxSize] until the text fits the width it is given, so no title in any
 * of the app's 20 languages can wrap onto a second line and turn the page name into a banner.
 */
@Composable
internal fun V7AutoTitle(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    maxSize: TextUnit = V7Type.largeTitle,
    minSize: TextUnit = 19.sp,
) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val widthPx = with(androidx.compose.ui.platform.LocalDensity.current) { maxWidth.toPx() }
        val shown = tr(text)
        val size = androidx.compose.runtime.remember(shown, widthPx) {
            var candidate = maxSize
            var picked = minSize
            while (candidate.value >= minSize.value) {
                val w = measurer.measure(
                    AnnotatedString(shown),
                    style = TextStyle(fontSize = candidate, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                ).size.width
                if (w <= widthPx) { picked = candidate; break }
                candidate = (candidate.value - 1f).sp
                picked = if (candidate.value < minSize.value) minSize else candidate
            }
            picked
        }
        Text(
            text = shown,
            fontSize = size,
            lineHeight = size * 1.16f,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ------------------------------------------------------------------ icon squares

/** A 28 dp rounded square with a white glyph: the shape every iOS Settings row uses. */
@Composable
fun V7GlyphTile(title: String, background: Color, glyph: Color, size: Dp = V7Tile) {
    // The icon lookup is a long string scan; done once per title instead of once per draw pass.
    val icon = remember(title) { rowIconFor(title) }
    val shape = remember(size) { RoundedCornerShape(if (size > 30.dp) 7.dp else 6.5.dp) }
    Box(
        // A rounded background instead of clip + background: the same pixels, without a clip
        // layer per row for the renderer to set up on every frame (v7.21).
        modifier = Modifier
            .padding(end = V7TileGap)
            .size(size)
            .background(background, shape),
        contentAlignment = Alignment.Center
    ) {
        val glyphModifier = Modifier.size(size * 0.6f)
        // The tint filter is built once per colour instead of once per composition, and the
        // glyph is drawn with Image rather than Icon so nothing else is added around it: per frame
        // this tile is one rounded fill plus one vector path, with no layer and no clip (v7.26).
        val filter = remember(glyph) { androidx.compose.ui.graphics.ColorFilter.tint(glyph) }
        when (icon) {
            is RowIcon.Res -> androidx.compose.foundation.Image(
                painter = painterResource(icon.id), contentDescription = null,
                colorFilter = filter, modifier = glyphModifier,
            )
            is RowIcon.Vector -> androidx.compose.foundation.Image(
                painter = androidx.compose.ui.graphics.vector.rememberVectorPainter(icon.image),
                contentDescription = null, colorFilter = filter, modifier = glyphModifier,
            )
        }
    }
}

/** The same square, filled with the row's own colour. */
@Composable
fun V7IconTile(title: String) {
    val dark = isSystemInDarkTheme()
    V7GlyphTile(title = title, background = v7IconColor(title, dark), glyph = Color.White)
}

// ------------------------------------------------------------------ rows

/** A row that opens something: icon, label, optional value, chevron. */
@Composable
fun V7ActionRow(
    title: String,
    subtitle: String? = null,
    trailingText: String? = null,
    titleColor: Color? = null,
    onClick: () -> Unit,
    showChevron: Boolean = true,
    showDivider: Boolean = true,
    enabled: Boolean = true,
    /** Drawn at the trailing edge after [trailingText]: the selection mark, when one is needed. */
    trailing: (@Composable () -> Unit)? = null,
) {
    val dark = isSystemInDarkTheme()
    val press = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .iosPressHighlight(press)
            .clickable(
                interactionSource = press,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .padding(start = V7RowStart, end = V7RowEnd, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            V7IconTile(title)
            Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                Text(
                    text = tr(title),
                    fontSize = V7Type.row,
                    lineHeight = V7Type.rowLine,
                    color = titleColor ?: v7Text(dark).copy(alpha = if (enabled) 1f else 0.38f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        text = tr(subtitle),
                        fontSize = V7Type.sub,
                        lineHeight = V7Type.subLine,
                        color = v7Sub(dark),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            if (trailingText != null) {
                Text(
                    text = tr(trailingText),
                    fontSize = V7Type.value,
                    lineHeight = V7Type.valueLine,
                    color = v7Sub(dark),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 4.dp).widthIn(max = 150.dp)
                )
            }
            if (trailing != null) {
                Box(modifier = Modifier.padding(end = 4.dp)) { trailing() }
            }
            if (showChevron) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = v7Chevron(dark),
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = V7DividerInset),
                thickness = 0.5.dp,
                color = v7Hairline(dark)
            )
        }
    }
}

/** A row whose whole width flips the switch. */
@Composable
fun V7ToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    showDivider: Boolean = true,
    enabled: Boolean = true,
) {
    val dark = isSystemInDarkTheme()
    val press = remember { MutableInteractionSource() }
    val held by press.collectIsPressedAsState()
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .iosPressHighlight(press)
                .heightIn(min = 44.dp)
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Switch,
                    interactionSource = press,
                    indication = null,
                    onValueChange = onCheckedChange
                )
                .padding(start = V7RowStart, end = V7RowEnd, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            V7IconTile(title)
            Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                Text(
                    text = tr(title),
                    fontSize = V7Type.row,
                    lineHeight = V7Type.rowLine,
                    color = v7Text(dark).copy(alpha = if (enabled) 1f else 0.38f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        text = tr(subtitle),
                        fontSize = V7Type.sub,
                        lineHeight = V7Type.subLine,
                        color = v7Sub(dark),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            BMKGlassSwitch(checked = checked, enabled = enabled, pressed = held, modifier = Modifier.alpha(if (enabled) 1f else 0.4f))
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = V7DividerInset),
                thickness = 0.5.dp,
                color = v7Hairline(dark)
            )
        }
    }
}

/** A row with a slider under its label. */
@Composable
fun V7SliderRow(
    title: String,
    subtitle: String? = null,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    valueDisplay: String = "${value.toInt()}%",
    showDivider: Boolean = true,
    /** Puts the setting back to its default. Armed by a double tap on the row's label (v7.58). */
    onReset: (() -> Unit)? = null,
) {
    val dark = isSystemInDarkTheme()
    val view = LocalView.current
    // The slider keeps its iOS look; the way home is a double tap on the label, with a tick of
    // haptics, so nothing new has to be drawn on the track (v7.58).
    val labelModifier = if (onReset != null) {
        Modifier.pointerInput(onReset) {
            detectTapGestures(onDoubleTap = {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onReset?.invoke()
            })
        }
    } else Modifier
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = V7RowStart, end = V7RowEnd, top = 8.dp, bottom = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                V7IconTile(title)
                // A slider row can explain itself the way a toggle row does: "Keyboard Height"
                // and "Key Label Size" both move something and read alike without a line here.
                Column(modifier = Modifier.weight(1f).padding(end = 6.dp).then(labelModifier)) {
                    Text(
                        text = tr(title),
                        fontSize = V7Type.row,
                        lineHeight = V7Type.rowLine,
                        color = v7Text(dark),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitle != null) {
                        Text(
                            text = tr(subtitle),
                            fontSize = V7Type.sub,
                            lineHeight = V7Type.subLine,
                            color = v7Sub(dark),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
                Text(
                    text = tr(valueDisplay),
                    fontSize = V7Type.value,
                    lineHeight = V7Type.valueLine,
                    color = v7Sub(dark),
                    maxLines = 1
                )
            }
            BMKSlider(
                value = value,
                valueRange = valueRange,
                onValueChange = onValueChange,
                dark = dark,
                modifier = Modifier.padding(start = V7DividerInset, end = 4.dp, top = 2.dp)
            )
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = V7DividerInset),
                thickness = 0.5.dp,
                color = v7Hairline(dark)
            )
        }
    }
}

// ------------------------------------------------------------------ search and compact bar

/**
 * The search field under the large title. [focusRequester] lets the compact bar's search
 * button put the cursor in this same field, so the query is never lost.
 */
@Composable
fun V7SearchField(
    query: String,
    onQuery: (String) -> Unit,
    dark: Boolean,
    focusRequester: FocusRequester,
    onFocusChange: (Boolean) -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(v7FieldFill(dark))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, contentDescription = null, tint = v7Sub(dark), modifier = Modifier.size(16.dp))
        Spacer(Modifier.size(6.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(tr("Search"), fontSize = V7Type.row, color = v7Sub(dark), maxLines = 1)
            }
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = TextStyle(fontSize = 16.sp, color = v7Text(dark)),
                cursorBrush = SolidColor(v7Text(dark)),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { onFocusChange(it.isFocused) },
            )
        }
        if (query.isNotEmpty()) {
            Icon(
                Icons.Filled.Close,
                contentDescription = tr("Clear"),
                tint = v7Sub(dark),
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onQuery("") }
                    .padding(6.dp)
            )
        }
    }
}

/**
 * The compact navigation bar: one 44 dp row under the status bar, with a hairline beneath it that
 * only appears once content is scrolled under the bar.
 *
 * iOS keeps three things on that row and nothing else: the previous page's name as the back
 * button on the leading side, the page title in the centre, and the hairline that separates the
 * bar from the list. The centre title is the one that replaces the large title once it scrolls
 * away, so [titleVisible] fades it in; on a page where the title is always the same (the home
 * page) it is simply left visible.
 *
 * [backTitle] is the name of the page being returned to, as iOS writes it next to the chevron.
 */
@Composable
fun V7CompactBar(
    title: String,
    dark: Boolean,
    searchActive: Boolean = false,
    onSearch: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    backTitle: String? = null,
    titleVisible: Boolean = true,
    scrolled: Boolean = true,
    // Optional trailing bar-button items. iOS keeps them in the bar while the title scrolls, so a
    // page that needs more than the one search button (the Store has search and refresh) can put
    // them here instead of growing a second row. Left null, the bar is exactly what it was.
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val titleAlpha by animateFloatAsState(if (titleVisible) 1f else 0f, tween(160), label = "navTitle")
    val hairAlpha by animateFloatAsState(if (scrolled) 1f else 0f, tween(160), label = "navHair")
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(v7Page(dark))
            .statusBarsPadding()
    ) {
        Box(Modifier.fillMaxWidth().height(44.dp)) {
            Text(
                text = tr(title),
                fontSize = V7Type.nav,
                fontWeight = FontWeight.SemiBold,
                color = v7Text(dark),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 96.dp)
                    .alpha(titleAlpha)
            )
            if (onBack != null) {
                // Chevron plus the previous page's name, kept under 94 dp together so it can
                // never run into the centre title on a 360 dp phone.
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 2.dp)
                        .height(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClick = onBack)
                        .semantics { contentDescription = tr("Back") }
                        .padding(end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = V7Blue,
                        modifier = Modifier.size(18.dp)
                    )
                    if (backTitle != null) {
                        Text(
                            text = tr(backTitle),
                            fontSize = V7Type.nav,
                            color = V7Blue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 2.dp).widthIn(max = 66.dp)
                        )
                    }
                }
            }
            if (trailing != null) {
                Row(
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) { trailing() }
            } else if (onSearch != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 4.dp)
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onSearch)
                        .semantics { contentDescription = tr("Search") },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = if (searchActive) v7Text(dark) else v7Sub(dark),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        HorizontalDivider(color = v7Hairline(dark).copy(alpha = hairAlpha), thickness = 0.5.dp)
    }
}

/**
 * A bar-button menu, opened the way an iOS UIMenu opens: a compact card hung under the button
 * rather than a sheet raised from the bottom (v7.42). Same labels, same handlers, same red on the
 * destructive ones; the card is opaque, 14 dp corner, one hairline between rows.
 *
 * The caller draws the dismissal layer behind it and positions it; this is only the card.
 */
@Composable
fun V7BarMenu(
    items: List<String>,
    onPick: (Int) -> Unit,
    destructive: Set<Int> = emptySet(),
    cardWidth: Dp = 232.dp,
    modifier: Modifier = Modifier,
) {
    val dark = isSystemInDarkTheme()
    val cardPress = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .width(cardWidth)
            .shadow(18.dp, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(v7CardFill(dark))
            .border(0.5.dp, v7Hairline(dark).copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            // Swallows a tap on the card's own padding, so only a tap outside dismisses.
            .clickable(interactionSource = cardPress, indication = null) {}
            .padding(vertical = 2.dp)
    ) {
        items.forEachIndexed { index, label ->
            if (index > 0) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp)
                        .height(0.5.dp)
                        .background(v7Hairline(dark))
                )
            }
            val press = remember(index) { MutableInteractionSource() }
            Box(
                Modifier
                    .fillMaxWidth()
                    .iosPressHighlight(press)
                    .clickable(
                        interactionSource = press,
                        indication = null,
                        role = Role.Button,
                    ) { onPick(index) }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = label,
                    fontSize = 16.sp,
                    color = if (index in destructive) Color(0xFFFF3B30) else v7Text(dark),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
