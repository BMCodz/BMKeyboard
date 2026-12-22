/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings.ui

import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.bmcodz.keyboard.i18n.tr
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent

@Composable
fun BMKSectionTitle(title: String) {
    val dark = isSystemInDarkTheme()
    val textColor = if (dark) BMKDarkTextSecondary else BMKLightTextSecondary

    Text(
        text = if (LocalRowIcons.current) tr(title) else com.bmcodz.keyboard.i18n.I18n.upper(tr(title)),
        fontSize = V7Type.section,
        lineHeight = 16.sp,
        fontWeight = if (LocalRowIcons.current) FontWeight.Medium else FontWeight.SemiBold,
        color = textColor,
        modifier = Modifier
            .then(LocalSectionJumps.current?.let { j -> Modifier.onGloballyPositioned { j.offsets[title] = it.positionInParent().y.toInt() } } ?: Modifier)
            .padding(start = if (LocalRowIcons.current) 22.dp else 16.dp, top = if (LocalRowIcons.current) 24.dp else 20.dp, bottom = 8.dp, end = 16.dp)
    )
}

/** True on the main Settings pages: rows there get an icon (sheets keep plain rows). */
val LocalRowIcons = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Drops a leading emoji ("🌐  App Language" → "App Language") where the row has an icon. */
internal fun withoutLeadingEmoji(text: String): String {
    var i = 0
    while (i < text.length) {
        val cp = text.codePointAt(i)
        val t = Character.getType(cp)
        val symbol = t == Character.OTHER_SYMBOL.toInt() || t == Character.SURROGATE.toInt() || t == Character.NON_SPACING_MARK.toInt() ||
            Character.isWhitespace(cp) || cp == 0x200D || cp in 0xFE00..0xFE0F
        if (!symbol) break
        i += Character.charCount(cp)
    }
    return if (i in 1 until text.length) text.substring(i) else text
}

@Composable
private fun RowLeadingIcon(title: String, tint: Color) {
    if (LocalRowIcons.current) RowIconView(rowIconFor(title), tint)
}

@Composable
private fun rowTitle(title: String): String = if (LocalRowIcons.current) withoutLeadingEmoji(tr(title)) else tr(title)

@Composable
private fun dividerInset() = if (LocalRowIcons.current) 16.dp + RowIconInset else 16.dp

@Composable
fun BMKGroupedCard(content: @Composable ColumnScope.() -> Unit) {
    val dark = isSystemInDarkTheme()
    // Liquid Glass card: frosted fill over the soft backdrop, a bright hairline edge and
    // a soft shadow, with iOS 26's rounder corners.
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .shadow(if (dark) 0.dp else 10.dp, shape, ambientColor = Color(0x14000000), spotColor = Color(0x1A000000))
            .clip(shape)
            .background(glassCard(dark))
            .border(0.8.dp, glassEdge(dark), shape),
        content = content
    )
}

@Composable
fun BMKSettingsToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    showDivider: Boolean = true,
    enabled: Boolean = true
) {
    val dark = isSystemInDarkTheme()
    val primaryText = (if (dark) BMKDarkText else BMKLightText).let { if (enabled) it else it.copy(alpha = 0.38f) }
    val secondaryText = if (dark) BMKDarkTextSecondary else BMKLightTextSecondary
    val separatorColor = if (dark) BMKDarkSeparator else BMKLightSeparator

    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val held by press.collectIsPressedAsState()
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .iosPressHighlight(press)
                // The whole row flips the switch (a bigger target than the switch alone).
                .toggleable(value = checked, enabled = enabled, role = androidx.compose.ui.semantics.Role.Switch,
                    interactionSource = press, indication = null, onValueChange = onCheckedChange)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RowLeadingIcon(title, primaryText)
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = rowTitle(title),
                    fontSize = V7Type.row,
                    lineHeight = V7Type.rowLine,
                    color = primaryText,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        text = tr(subtitle),
                        fontSize = V7Type.sub,
                        lineHeight = V7Type.subLine,
                        color = secondaryText,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            BMKGlassSwitch(checked = checked, enabled = enabled, pressed = held, modifier = Modifier.alpha(if (enabled) 1f else 0.4f))
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = dividerInset()),
                thickness = 0.5.dp,
                color = separatorColor.copy(alpha = 0.55f)
            )
        }
    }
}

@Composable
fun BMKSettingsSliderRow(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    valueDisplay: String = "${value.toInt()}%",
    showDivider: Boolean = true
) {
    val dark = isSystemInDarkTheme()
    val primaryText = if (dark) BMKDarkText else BMKLightText
    val secondaryText = if (dark) BMKDarkTextSecondary else BMKLightTextSecondary
    val separatorColor = if (dark) BMKDarkSeparator else BMKLightSeparator

    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RowLeadingIcon(title, primaryText)
                Text(
                    text = rowTitle(title),
                    fontSize = V7Type.row,
                    lineHeight = V7Type.rowLine,
                    color = primaryText,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = tr(valueDisplay),
                    fontSize = V7Type.value,
                    lineHeight = V7Type.valueLine,
                    color = secondaryText
                )
            }
            BMKSlider(value = value, valueRange = valueRange, onValueChange = onValueChange, dark = dark,
                modifier = Modifier.padding(top = 4.dp))
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = dividerInset()),
                thickness = 0.5.dp,
                color = separatorColor.copy(alpha = 0.55f)
            )
        }
    }
}

@Composable
fun BMKSettingsActionRow(
    title: String,
    subtitle: String? = null,
    trailingText: String? = null,
    titleColor: Color? = null,
    onClick: () -> Unit,
    showChevron: Boolean = true,
    showDivider: Boolean = true
) {
    val dark = isSystemInDarkTheme()
    val primaryText = if (dark) BMKDarkText else BMKLightText
    val secondaryText = if (dark) BMKDarkTextSecondary else BMKLightTextSecondary
    val separatorColor = if (dark) BMKDarkSeparator else BMKLightSeparator

    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .iosPressHighlight(press)
            .clickable(interactionSource = press, indication = null, onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RowLeadingIcon(title, titleColor ?: primaryText)
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = rowTitle(title),
                    fontSize = V7Type.row,
                    lineHeight = V7Type.rowLine,
                    color = titleColor ?: primaryText,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        text = tr(subtitle),
                        fontSize = V7Type.sub,
                        lineHeight = V7Type.subLine,
                        color = secondaryText,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            if (trailingText != null) {
                Text(
                    text = tr(trailingText),
                    fontSize = V7Type.value,
                    lineHeight = V7Type.valueLine,
                    color = secondaryText,
                    // Long values (model names) shorten with … instead of squeezing the title.
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 4.dp).widthIn(max = 150.dp)
                )
            }
            if (showChevron) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = secondaryText,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = dividerInset()),
                thickness = 0.5.dp,
                color = separatorColor.copy(alpha = 0.55f)
            )
        }
    }
}


/**
 * iOS keeps alerts and sheets compact: their text grows with the system font size only
 * a little. Large font / display sizes (common defaults on some phones) otherwise blow
 * dialogs up past the screen.
 */
@Composable
fun CompactDialogText(content: @Composable () -> Unit) {
    val d = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, d.fontScale.coerceAtMost(1.1f)),
        content = content
    )
}

/** Lists and step-by-step text read better left-aligned; short alerts stay centred as on iOS. */
internal fun alertMessageAlign(message: String): TextAlign =
    if (message.length > 220 || Regex("(?m)^\\s*(•|-|\\d+\\.)\\s").containsMatchIn(message)) TextAlign.Start else TextAlign.Center

/** Description of an iOS-style action sheet: a title and a list of options to pick from. */
data class BMKActionSheetSpec(
    val title: String,
    val options: List<String>,
    val selectedIndex: Int = -1,
    /** The options drawn in red: iOS puts destructive actions at the top and the bottom. */
    val destructiveIndices: Set<Int> = emptySet(),
    /**
     * One extra row under the options, in the accent colour (v7.69). iOS ends a picker with the
     * way out of it, so the Style sheet can offer the Store without a second screen.
     */
    val footerText: String? = null,
    /** Declared before [onSelect] so a trailing lambda still means the option picker. */
    val onFooter: () -> Unit = {},
    val onSelect: (Int) -> Unit
)

/** Description of an iOS-style alert: title, message, optional text input and up to three buttons. */
data class BMKAlertSpec(
    val title: String,
    val message: String? = null,
    val inputInitial: String? = null,
    val inputHint: String? = null,
    val inputPassword: Boolean = false,
    val confirmText: String = "OK",
    val dismissText: String? = null,
    val neutralText: String? = null,
    val destructive: Boolean = false,
    val onNeutral: () -> Unit = {},
    /** Last on purpose: a trailing lambda `BMKAlertSpec(...) { }` is the confirm action. */
    val onConfirm: (String) -> Unit = {}
)

private val BMKSheetBackgroundDark = Color(0xFA2C2C2E)
private val BMKSheetBackgroundLight = Color(0xFAF9F9FB)

@Composable
private fun Modifier.noRippleClickable(onClick: () -> Unit): Modifier = this.clickable(
    interactionSource = remember { MutableInteractionSource() },
    indication = null,
    onClick = onClick
)

/**
 * iOS-style action sheet: dimmed scrim, grouped rounded cards sliding up from the bottom,
 * a checkmark on the selected option and a separate Cancel card — as on iOS.
 */
@Composable
fun BMKActionSheet(spec: BMKActionSheetSpec, onDismiss: () -> Unit) = CompactDialogText {
    // Back closes the sheet, not the Settings activity behind it.
    BMKBackClosesOverlay(onDismiss)
    val dark = isSystemInDarkTheme()
    val bg = if (dark) BMKSheetBackgroundDark else BMKSheetBackgroundLight
    val textColor = if (dark) BMKDarkText else BMKLightText
    val accent = glassAccent(dark)
    // The Store row is the iOS link blue, not the app accent: it is a way out to another screen,
    // which is what iOS paints blue in a sheet (v7.70).
    val storeBlue = if (dark) Color(0xFF0A84FF) else Color(0xFF007AFF)
    val separator = if (dark) BMKDarkSeparator else BMKLightSeparator
    val sheetInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .tapOutsideToClose { onDismiss() }
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .systemBarsPadding()
                .padding(start = 8.dp, end = 8.dp, bottom = 8.dp, top = 24.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .fillMaxHeight(0.7f, keepShort = true)
        ) {
            // The options scroll when they don't fit (e.g. long shortcut lists), so the
            // sheet never runs off the screen.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .clip(RoundedCornerShape(14.dp))
                    .background(bg)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = tr(spec.title),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = BMKDarkTextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp, bottom = 12.dp)
                )
                spec.options.forEachIndexed { index, option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                spec.onSelect(index)
                                onDismiss()
                            }
                            .padding(horizontal = 18.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr(option),
                            fontSize = 17.sp,
                            color = if (index in spec.destructiveIndices) Color(0xFFFF3B30) else textColor,
                            modifier = Modifier.weight(1f)
                        )
                        if (index == spec.selectedIndex) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    if (index != spec.options.lastIndex) {
                        HorizontalDivider(thickness = 0.5.dp, color = separator.copy(alpha = 0.6f))
                    }
                }
                spec.footerText?.let { footer ->
                    HorizontalDivider(thickness = 0.5.dp, color = separator.copy(alpha = 0.6f))
                    Text(
                        text = tr(footer),
                        fontSize = 17.sp,
                        color = storeBlue,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onDismiss()
                                spec.onFooter()
                            }
                            .padding(horizontal = 18.dp, vertical = 13.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(bg)
            ) {
                Text(
                    text = tr("Cancel"),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .noRippleClickable { onDismiss() }
                        .padding(vertical = 15.dp)
                )
            }
        }
    }
}

/**
 * A reply to a tap, in the same bottom sheet the rest of Settings uses (v7.99): a title, a body,
 * one accent row for the way out, and Cancel under it. An alert is kept for a real confirmation
 * only — "delete this pack?" — because a centred card for "pack imported" reads like an error.
 */
@Composable
fun BMKMessageSheet(
    title: String,
    message: String,
    confirmText: String = "OK",
    onConfirm: () -> Unit = {},
    onDismiss: () -> Unit,
) = CompactDialogText {
    BMKBackClosesOverlay(onDismiss)
    val dark = isSystemInDarkTheme()
    val bg = if (dark) BMKSheetBackgroundDark else BMKSheetBackgroundLight
    val textColor = if (dark) BMKDarkText else BMKLightText
    val accent = glassAccent(dark)
    val separator = if (dark) BMKDarkSeparator else BMKLightSeparator

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .tapOutsideToClose { onDismiss() }
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .systemBarsPadding()
                .padding(start = 8.dp, end = 8.dp, bottom = 8.dp, top = 24.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(bg)
            ) {
                Text(
                    text = tr(title),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = BMKDarkTextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp, bottom = 10.dp)
                )
                Text(
                    text = tr(message),
                    fontSize = 13.sp,
                    color = textColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(bottom = 14.dp)
                )
                HorizontalDivider(thickness = 0.5.dp, color = separator.copy(alpha = 0.6f))
                Text(
                    text = tr(confirmText),
                    fontSize = 17.sp,
                    color = accent,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onDismiss()
                            onConfirm()
                        }
                        .padding(vertical = 14.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(bg)
            ) {
                Text(
                    text = tr("Cancel"),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .noRippleClickable { onDismiss() }
                        .padding(vertical = 15.dp)
                )
            }
        }
    }
}

/**
 * iOS-style alert: centered rounded card with title, message, optional text field
 * and a divided button row (Cancel / optional neutral / Confirm).
 */
@Composable
fun BMKAlertDialog(spec: BMKAlertSpec, onDismiss: () -> Unit) = CompactDialogText {
    // Back dismisses the alert, as tapping outside it does.
    BMKBackClosesOverlay(onDismiss)
    var input by remember(spec) { mutableStateOf(spec.inputInitial ?: "") }
    val dark = isSystemInDarkTheme()
    val cardBg = if (dark) Color(0xFC2C2C2E) else Color(0xFCF2F2F2)
    val textColor = if (dark) BMKDarkText else BMKLightText
    val accent = glassAccent(dark)
    val separator = if (dark) BMKDarkSeparator else BMKLightSeparator
    val fieldBg = if (dark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
    val alertInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f))
            .tapOutsideToClose { onDismiss() }
    ) {
        // iOS alerts are a fixed 270pt card, at most ~70% of the screen tall.
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .systemBarsPadding()
                .imePadding()
                .padding(24.dp)
                .width(270.dp)
                .fillMaxHeight(0.75f, keepShort = true)
                .clip(RoundedCornerShape(14.dp))
                .background(cardBg)
                .keepTapsInside()
        ) {
          // Title, message and field scroll inside the card; the buttons always stay visible.
          Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
          ) {
            Spacer(modifier = Modifier.height(19.dp))
            Text(
                text = tr(spec.title),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )
            spec.message?.let { message ->
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = tr(message),
                    fontSize = 13.sp,
                    color = textColor,
                    textAlign = alertMessageAlign(message),
                    lineHeight = 17.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                )
            }
            if (spec.inputInitial != null || spec.inputHint != null) {
                Spacer(modifier = Modifier.height(12.dp))
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    textStyle = TextStyle(color = textColor, fontSize = 13.sp),
                    visualTransformation = if (spec.inputPassword) PasswordVisualTransformation() else VisualTransformation.None,
                    decorationBox = { innerField ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(fieldBg)
                                .padding(horizontal = 8.dp, vertical = 7.dp)
                        ) {
                            if (input.isEmpty()) {
                                Text(
                                    text = tr(spec.inputHint ?: ""),
                                    fontSize = 13.sp,
                                    color = BMKDarkTextSecondary
                                )
                            }
                            innerField()
                        }
                    }
                )
            }
            Spacer(modifier = Modifier.height(19.dp))
          }
            HorizontalDivider(thickness = 0.5.dp, color = separator.copy(alpha = 0.6f))
            // iOS stacks the buttons when there are three or the labels are long.
            data class Btn(val text: String, val color: Color, val bold: Boolean, val action: () -> Unit)
            val buttons = buildList {
                add(Btn(spec.confirmText, if (spec.destructive) Color(0xFFFF3B30) else accent, true) { spec.onConfirm(input); onDismiss() })
                spec.neutralText?.let { add(Btn(it, accent, false) { spec.onNeutral(); onDismiss() }) }
                spec.dismissText?.let { add(Btn(it, textColor, false) { onDismiss() }) }
            }
            val stacked = buttons.size > 2 || buttons.any { it.text.length > 11 }
            if (stacked) {
                buttons.forEachIndexed { i, b ->
                    Row(Modifier.fillMaxWidth().height(44.dp)) { AlertButton(text = b.text, color = b.color, bold = b.bold, onClick = b.action) }
                    if (i < buttons.lastIndex) HorizontalDivider(thickness = 0.5.dp, color = separator.copy(alpha = 0.6f))
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    buttons.reversed().forEachIndexed { i, b ->
                        AlertButton(text = b.text, color = b.color, bold = b.bold, onClick = b.action)
                        if (i < buttons.lastIndex) VerticalDivider(thickness = 0.5.dp, color = separator.copy(alpha = 0.6f))
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.AlertButton(text: String, color: Color, bold: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .height(44.dp)
            .noRippleClickable(onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = tr(text),
            fontSize = 17.sp,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            color = color,
            textAlign = TextAlign.Center
        )
    }
}

/** Caps a dialog's height at [fraction] of the available space without stretching short ones. */
internal fun Modifier.fillMaxHeight(fraction: Float, keepShort: Boolean): Modifier =
    if (!keepShort) this.then(Modifier.fillMaxHeight(fraction))
    else this.then(Modifier.layout { measurable, constraints ->
        val max = if (constraints.hasBoundedHeight) (constraints.maxHeight * fraction).toInt() else constraints.maxHeight
        val p = measurable.measure(constraints.copy(maxHeight = max.coerceAtLeast(constraints.minHeight)))
        layout(p.width, p.height) { p.place(0, 0) }
    })


/**
 * Liquid Glass capsule button (iOS 26): grey frosted pill with a graphite label, used for
 * actions in rows ("Open Settings", "Download", "Choose") instead of blue text.
 */
@Composable
fun GlassCapsuleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    prominent: Boolean = false,
    /**
     * Something drawn before the label, inside the same pill: the sending spinner. Null everywhere
     * else, and a null slot leaves the pill exactly as it was (v7.30).
     */
    leading: (@Composable () -> Unit)? = null,
) {
    val dark = isSystemInDarkTheme()
    val shape = RoundedCornerShape(50)
    val fill = if (prominent) (if (dark) Color(0xFFF2F2F7) else Color(0xFF1C1C1E)) else glassCapsule(dark)
    val label = if (prominent) (if (dark) Color(0xFF1C1C1E) else Color.White) else glassAccent(dark)
    Box(
        modifier = modifier
            .clip(shape)
            .background(fill)
            .border(0.6.dp, if (prominent) Color.Transparent else glassEdge(dark).copy(alpha = if (dark) 0.12f else 0.7f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            leading?.let {
                it()
                Spacer(Modifier.width(8.dp))
            }
            Text(tr(text), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = label, maxLines = 1)
        }
    }
}

/**
 * The soft backdrop behind the glass cards: a neutral grey wash with a couple of very
 * faint, large light spots, so the frosted cards read as glass (not flat white boxes).
 */
@Composable
fun GlassBackdrop(dark: Boolean, modifier: Modifier = Modifier) {
    val base = if (dark) Color(0xFF000000) else Color(0xFFEDEDF2)
    androidx.compose.foundation.Canvas(modifier.fillMaxSize()) {
        drawRect(base)
        val spots = if (dark) listOf(Color(0x332C2C30), Color(0x26303036)) else listOf(Color(0xB3FFFFFF), Color(0x80DADAE2))
        drawCircle(
            brush = androidx.compose.ui.graphics.Brush.radialGradient(listOf(spots[0], Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(size.width * 0.15f, size.height * 0.12f), radius = size.width * 0.9f),
            radius = size.width * 0.9f, center = androidx.compose.ui.geometry.Offset(size.width * 0.15f, size.height * 0.12f))
        drawCircle(
            brush = androidx.compose.ui.graphics.Brush.radialGradient(listOf(spots[1], Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(size.width * 0.95f, size.height * 0.55f), radius = size.width * 0.8f),
            radius = size.width * 0.8f, center = androidx.compose.ui.geometry.Offset(size.width * 0.95f, size.height * 0.55f))
    }
}


/**
 * iOS slider: a thin rounded track (graphite fill on a grey glass groove) and a round
 * white thumb with a soft shadow — not Material's thick split track and bar thumb.
 */
@Composable
fun BMKSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    dark: Boolean,
    modifier: Modifier = Modifier
) {
    val span = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val fill = if (dark) Color(0xFFD1D1D6) else Color(0xFF3A3A3C)
    val groove = if (dark) Color(0x52787880) else Color(0x29787880)
    var widthPx by remember { mutableStateOf(1f) }
    val thumb = 26.dp
    val density = androidx.compose.ui.platform.LocalDensity.current
    val thumbPx = with(density) { thumb.toPx() }
    fun valueAt(x: Float): Float {
        val f = ((x - thumbPx / 2f) / (widthPx - thumbPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
        return valueRange.start + f * span
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .pointerInput(valueRange) {
                detectTapGestures { onValueChange(valueAt(it.x)) }
            }
            .pointerInput(valueRange) {
                detectHorizontalDragGestures { change, _ -> change.consume(); onValueChange(valueAt(change.position.x)) }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(thumb)) {
            val h = 4.dp.toPx(); val cy = size.height / 2f
            val start = thumbPx / 2f; val end = size.width - thumbPx / 2f
            val x = start + (end - start) * fraction
            drawRoundRect(groove, topLeft = androidx.compose.ui.geometry.Offset(start, cy - h / 2), size = androidx.compose.ui.geometry.Size(end - start, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2))
            drawRoundRect(fill, topLeft = androidx.compose.ui.geometry.Offset(start, cy - h / 2), size = androidx.compose.ui.geometry.Size(x - start, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2))
            // Thumb: soft shadow, white disc, hairline edge.
            drawCircle(Color(0x22000000), radius = thumbPx / 2f, center = androidx.compose.ui.geometry.Offset(x, cy + 1.5.dp.toPx()))
            drawCircle(Color.White, radius = thumbPx / 2f - 0.5.dp.toPx(), center = androidx.compose.ui.geometry.Offset(x, cy))
            drawCircle(Color(0x14000000), radius = thumbPx / 2f - 0.5.dp.toPx(), center = androidx.compose.ui.geometry.Offset(x, cy),
                style = androidx.compose.ui.graphics.drawscope.Stroke(0.6.dp.toPx()))
        }
    }
}
