/*
 * BMKeyboard - Settings v7 visual primitives
 * Copyright (c) 2026 BMCodz
 * All rights reserved.
 *
 * This file is part of the BMKeyboard project by BMCodz.
 * Unauthorized copying, modification, or distribution is prohibited.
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
 *  - Colours: the app's accent stays graphite (IOSBlue in SettingsTheme), so the switches
 *    and sliders are unchanged. The coloured squares are the only place iOS blue and its
 *    neighbours appear, exactly as in the reference, and they carry white glyphs.
 *
 * Every composable here reads the theme itself (isSystemInDarkTheme), the same way
 * IOSGroupedCard and IOSSettingsActionRow do, so a caller never has to pass `dark`.
 */

package org.iosclone.keyboard.settings.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.iosclone.keyboard.i18n.I18n
import org.iosclone.keyboard.i18n.tr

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
 * instead of three sets of numbers that happened to sit close together. The sizes are the iOS 18
 * ones: a 34 pt large title, a 17 pt navigation title, 17 pt rows and values, 13 pt footnotes and
 * section headers.
 */
internal object V7Type {
    val largeTitle = 34.sp
    val nav = 17.sp
    val row = 17.sp
    val value = 17.sp
    val sub = 13.sp
    val section = 13.sp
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
        has("themes", "fonts", "sounds", "stickers", "store") -> if (dark) V7GraphiteDark else V7GraphiteLight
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

/** The header above a card: small, grey, uppercase, aligned with the card's own edge. */
@Composable
fun V7SectionHeader(title: String, dark: Boolean) {
    Text(
        text = I18n.upper(tr(title)),
        fontSize = V7Type.section,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.2.sp,
        color = v7Header(dark),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 6.dp)
    )
}

// ------------------------------------------------------------------ icon squares

/** A 28 dp rounded square with a white glyph: the shape every iOS Settings row uses. */
@Composable
fun V7GlyphTile(title: String, background: Color, glyph: Color, size: Dp = V7Tile) {
    val icon = rowIconFor(title)
    Box(
        modifier = Modifier
            .padding(end = V7TileGap)
            .size(size)
            .clip(RoundedCornerShape(if (size > 30.dp) 7.dp else 6.5.dp))
            .background(background),
        contentAlignment = Alignment.Center
    ) {
        val glyphModifier = Modifier.size(size * 0.6f)
        when (icon) {
            is RowIcon.Res -> Icon(painterResource(icon.id), contentDescription = null, tint = glyph, modifier = glyphModifier)
            is RowIcon.Vector -> Icon(icon.image, contentDescription = null, tint = glyph, modifier = glyphModifier)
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
                    color = titleColor ?: v7Text(dark).copy(alpha = if (enabled) 1f else 0.38f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        text = tr(subtitle),
                        fontSize = V7Type.sub,
                        color = v7Sub(dark),
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            if (trailingText != null) {
                Text(
                    text = tr(trailingText),
                    fontSize = V7Type.value,
                    color = v7Sub(dark),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 4.dp).widthIn(max = 150.dp)
                )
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
                    color = v7Text(dark).copy(alpha = if (enabled) 1f else 0.38f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        text = tr(subtitle),
                        fontSize = V7Type.sub,
                        color = v7Sub(dark),
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            IOSGlassSwitch(checked = checked, enabled = enabled, pressed = held, modifier = Modifier.alpha(if (enabled) 1f else 0.4f))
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
    showDivider: Boolean = true
) {
    val dark = isSystemInDarkTheme()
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
                Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                    Text(text = tr(title), fontSize = V7Type.row, color = v7Text(dark), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (subtitle != null) {
                        Text(
                            text = tr(subtitle),
                            fontSize = V7Type.sub,
                            color = v7Sub(dark),
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
                Text(text = tr(valueDisplay), fontSize = V7Type.value, color = v7Sub(dark), maxLines = 1)
            }
            IOSSlider(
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
 * The compact bar the home page shows once the list has scrolled: a 44 dp bar with the
 * page title and a search button. Tapping the button returns to the search field, keeping
 * whatever was typed.
 */
@Composable
fun V7CompactBar(
    title: String,
    dark: Boolean,
    searchActive: Boolean = false,
    onSearch: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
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
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 56.dp)
            )
            if (onBack != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 4.dp)
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onBack)
                        .semantics { contentDescription = tr("Back") },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = v7Text(dark),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            if (onSearch != null) {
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
        HorizontalDivider(color = v7Hairline(dark), thickness = 0.5.dp)
    }
}
