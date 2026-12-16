/*
 * BMKeyboard - Settings v6 subpage extras
 * Copyright (c) 2026 BMCodz
 * All rights reserved.
 *
 * This file is part of the BMKeyboard project by BMCodz.
 * Unauthorized copying, modification, or distribution is prohibited.
 *
 * The parts of each subpage that are not a plain registry row: motion and key font,
 * layout tools and word lists, text replacement, setup links and backups, the real update
 * check, and clearing the clipboard. Everything here calls code that already ships in the
 * app (CustomFonts, DownloadedPacks, LayoutEditorSheet, WordListsSection,
 * TextReplacementManager, ShareSetup, FullBackup, AppUpdateChecker, ClipboardDatabase).
 *
 * Each sheet is hosted in a Dialog so it covers the whole screen no matter where in the
 * scrolling page it was opened from.
 */

package org.iosclone.keyboard.settings.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.iosclone.keyboard.clipboard.ClipboardDatabase
import org.iosclone.keyboard.dictionary.TextReplacementManager
import org.iosclone.keyboard.dictionary.UserDictionaryDb
import org.iosclone.keyboard.i18n.tr
import org.iosclone.keyboard.settings.AppUpdateChecker
import org.iosclone.keyboard.settings.CustomFonts
import org.iosclone.keyboard.settings.DownloadedPacks
import org.iosclone.keyboard.settings.FullBackup
import org.iosclone.keyboard.settings.KeyboardPreferences
import org.iosclone.keyboard.settings.ShareSetup
import org.iosclone.keyboard.theme.AppearanceConfig
import org.iosclone.keyboard.theme.AppearanceStore
import org.iosclone.keyboard.view.Motion

/**
 * Everything a subpage shows below its grouped registry rows. [id] is the route the home
 * used, so a page with no extras costs nothing.
 */
@Composable
fun BMKSettingsV6Extras(
    id: String,
    prefs: KeyboardPreferences,
    dark: Boolean,
    appearance: AppearanceConfig,
    onAppearanceChange: (AppearanceConfig) -> Unit,
    onOpenSheet: (IOSActionSheetSpec) -> Unit,
    onOpenAlert: (IOSAlertSpec) -> Unit,
) {
    // Full-screen sheets (colour editor, toolbar editor, custom layouts) are hosted here:
    // they are drawn over the whole Settings window, not inside the scrolling page.
    var overlay by remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
    val dialogs = remember(onOpenSheet, onOpenAlert) {
        SettingsDialogs(onOpenSheet, onOpenAlert, overlay = { content -> overlay = content })
    }
    when (id) {
        "sounds" -> MotionAndFontExtras(prefs, dark, onOpenSheet, onOpenAlert)
        "languages" -> LayoutToolsExtras(prefs, dark, dialogs)
        "words" -> WordsExtras(prefs, dark)
        "appearance" -> ColourEditorExtras(prefs, dark, appearance, onAppearanceChange, dialogs)
        "tools" -> ToolbarSection(prefs, dialogs)
        "data" -> DataExtras(dark, onAppearanceChange, onOpenAlert)
        "update" -> UpdateExtras(dark, onOpenAlert)
        "clipboard" -> ClipboardExtras(dark, onOpenAlert)
        else -> Unit
    }
    overlay?.let { content ->
        Dialog(onDismissRequest = { overlay = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            content()
        }
    }
}

// ------------------------------------------------------------------ appearance: colour editor

@Composable
private fun ColourEditorExtras(
    prefs: KeyboardPreferences,
    dark: Boolean,
    appearance: AppearanceConfig,
    onAppearanceChange: (AppearanceConfig) -> Unit,
    dialogs: SettingsDialogs,
) {
    V7SectionHeader("Colours", dark)
    V7Card {
        V7ActionRow(
            title = "Colour Editor",
            subtitle = "Keys, background and panels",
            onClick = { dialogs.overlay { ColorEditorSheet(prefs, appearance, onAppearanceChange) { dialogs.close() } } },
            showDivider = false,
        )
    }
}

// ------------------------------------------------------------------ sound: motion & key font

@Composable
private fun MotionAndFontExtras(
    prefs: KeyboardPreferences,
    dark: Boolean,
    onOpenSheet: (IOSActionSheetSpec) -> Unit,
    onOpenAlert: (IOSAlertSpec) -> Unit,
) {
    val context = LocalContext.current
    var fontChoice by remember { mutableStateOf(prefs.keyFont) }
    var animationChoice by remember { mutableStateOf(prefs.keyPressAnimation) }
    var speedChoice by remember { mutableStateOf(prefs.animationSpeed) }
    var showFontSheet by remember { mutableStateOf(false) }
    var fontsTick by remember { mutableIntStateOf(0) }

    val speedNames = remember { linkedMapOf("normal" to "Normal (iOS)", "fast" to "Fast", "slow" to "Slow", "off" to "Off") }
    val animationNames = remember {
        linkedMapOf("ios" to "iOS (Letter Preview)", "bounce" to "Bounce", "glow" to "Glow", "classic" to "Classic Android")
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        when (val r = CustomFonts.import(context, uri)) {
            is CustomFonts.Result.Ok -> {
                fontChoice = r.font.id
                prefs.keyFont = r.font.id
                Motion.apply(prefs.animationSpeed, prefs.keyFont)
                fontsTick++
            }
            is CustomFonts.Result.Failed -> onOpenAlert(IOSAlertSpec(
                title = "Couldn't Use This Font", message = fontProblem(r.problem), confirmText = "OK"
            ))
        }
    }

    V7SectionHeader("Motion & Keys", dark)
    V7Card {
        V7ActionRow(
            title = "Typing Animation",
            subtitle = "What a key does when you tap it",
            trailingText = animationNames[animationChoice] ?: "iOS",
            onClick = {
                val keys = animationNames.keys.toList()
                onOpenSheet(IOSActionSheetSpec(
                    title = "Typing Animation",
                    options = keys.map { animationNames[it]!! },
                    selectedIndex = keys.indexOf(animationChoice),
                ) { which ->
                    animationChoice = keys[which]
                    prefs.keyPressAnimation = animationChoice
                    Motion.apply(prefs.animationSpeed, prefs.keyFont)
                })
            },
            showDivider = true,
        )
        V7ActionRow(
            title = "Animation Speed",
            subtitle = "How fast keys and menus animate",
            trailingText = speedNames[speedChoice] ?: "Normal (iOS)",
            onClick = {
                val keys = speedNames.keys.toList()
                onOpenSheet(IOSActionSheetSpec(
                    title = "Animation Speed",
                    options = keys.map { speedNames[it]!! },
                    selectedIndex = keys.indexOf(speedChoice),
                ) { which ->
                    speedChoice = keys[which]
                    prefs.animationSpeed = speedChoice
                    Motion.apply(prefs.animationSpeed, prefs.keyFont)
                })
            },
            showDivider = true,
        )
        V7ActionRow(
            title = "Key Font",
            subtitle = "Default is your phone's own font",
            trailingText = fontLabel(fontChoice),
            onClick = { showFontSheet = true },
            showDivider = false,
        )
    }

    if (showFontSheet) {
        val fonts = remember(fontsTick) {
            Motion.FONTS.map { (id, name) -> FontOption(id, name, Motion.typefaceFor(id), false) } +
                CustomFonts.list(context).mapNotNull { f ->
                    CustomFonts.load(f.file)?.let { FontOption(f.id, f.name, it, true) }
                }
        }
        Dialog(
            onDismissRequest = { showFontSheet = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            KeyFontSheet(
                fonts = fonts,
                selected = fontChoice.takeIf { c -> fonts.any { it.id == c } } ?: "system",
                onPick = { f ->
                    fontChoice = f.id
                    prefs.keyFont = f.id
                    Motion.apply(prefs.animationSpeed, prefs.keyFont)
                },
                onDelete = { f ->
                    val file = CustomFonts.list(context).firstOrNull { it.id == f.id }
                    if (file != null) {
                        CustomFonts.delete(context, file)
                        if (fontChoice == f.id) {
                            fontChoice = "system"
                            prefs.keyFont = "system"
                            Motion.apply(prefs.animationSpeed, prefs.keyFont)
                        }
                        fontsTick++
                    }
                },
                onImport = { importLauncher.launch(arrayOf("font/*", "application/octet-stream", "*/*")) },
                onDone = { showFontSheet = false },
            )
        }
    }
}

private val V6Red = Color(0xFFFF3B30)
private val V6RedDark = Color(0xFFFF453A)

private fun fontLabel(choice: String): String = when {
    choice.startsWith(CustomFonts.PREFIX) -> "Imported"
    else -> Motion.FONTS[choice] ?: "Default"
}

private fun fontProblem(p: CustomFonts.Problem): String = when (p) {
    CustomFonts.Problem.NOT_A_FONT -> "That file isn't a font Android can draw. Pick a .ttf or .otf file."
    CustomFonts.Problem.TOO_BIG -> "That font is bigger than 10 MB."
    CustomFonts.Problem.NO_LETTERS -> "That font has no letters for the keys."
    CustomFonts.Problem.UNREADABLE -> "The file couldn't be read."
}

// ------------------------------------------------------------------ languages: layout tools

@Composable
private fun LayoutToolsExtras(prefs: KeyboardPreferences, dark: Boolean, dialogs: SettingsDialogs) {
    val context = LocalContext.current
    var showLayoutEditor by remember { mutableStateOf(false) }
    var showDownloads by remember { mutableStateOf(false) }
    var items by remember { mutableStateOf<List<DownloadedPacks.Item>>(emptyList()) }

    LaunchedEffect(Unit) {
        items = withContext(Dispatchers.IO) { DownloadedPacks.list(context) }
    }

    V7SectionHeader("Layout Tools", dark)
    V7Card {
        V7ActionRow(
            title = "Layout Editor",
            subtitle = "Drag keys, or pick Colemak or Dvorak",
            onClick = { showLayoutEditor = true },
            showDivider = true,
        )
        V7ActionRow(
            title = "Downloaded Languages",
            subtitle = "Autocorrect and prediction downloads",
            trailingText = items.takeIf { it.isNotEmpty() }?.let { DownloadedPacks.size(DownloadedPacks.totalBytes(it)) },
            onClick = { showDownloads = true },
            showDivider = false,
        )
    }

    WordListsSection(prefs, dialogs)

    if (showLayoutEditor) {
        Dialog(onDismissRequest = { showLayoutEditor = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            LayoutEditorSheet(prefs = prefs, config = AppearanceStore(context).load(), onDone = { showLayoutEditor = false })
        }
    }
    if (showDownloads) {
        Dialog(onDismissRequest = { showDownloads = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            DownloadedLanguagesSheet(
                items = items,
                onDelete = { item ->
                    DownloadedPacks.delete(context, item)
                    items = DownloadedPacks.list(context)
                },
                onDone = { showDownloads = false },
            )
        }
    }
}

// ------------------------------------------------------------------ text replacement & word lists

@Composable
private fun WordsExtras(prefs: KeyboardPreferences, dark: Boolean) {
    val context = LocalContext.current
    val replacements = remember { TextReplacementManager(context) }
    var shortcuts by remember { mutableStateOf(replacements.getAllShortcuts()) }
    var alert by remember { mutableStateOf<IOSAlertSpec?>(null) }

    fun addShortcut() {
        alert = IOSAlertSpec(
            title = "New Shortcut",
            message = "Type the shortcut, then what it becomes. In the keyboard, “omw” turns into “On my way!”.",
            inputInitial = "", inputHint = "omw → On my way!",
            confirmText = "Save", dismissText = "Cancel",
        ) { raw ->
            val cut = raw.indexOfAny(charArrayOf('→', '=')).takeIf { it > 0 }
            val shortcut = (if (cut != null) raw.substring(0, cut) else raw.substringBefore(' ')).trim().lowercase()
            val phrase = (if (cut != null) raw.substring(cut + 1) else raw.substringAfter(' ', "")).trim()
            if (shortcut.isNotEmpty() && phrase.isNotEmpty()) {
                replacements.addOrUpdateShortcut(shortcut, phrase)
                shortcuts = replacements.getAllShortcuts()
            }
        }
    }

    V7SectionHeader("Text Replacement", dark)
    V7Card {
        val entries = shortcuts.entries.toList()
        if (entries.isEmpty()) {
            V7ActionRow(
                title = "No shortcuts yet",
                subtitle = "Add one below and the keyboard expands it as you type",
                showChevron = false,
                onClick = { addShortcut() },
                showDivider = true,
            )
        } else {
            entries.forEachIndexed { i, e ->
                V7ActionRow(
                    title = e.key,
                    trailingText = e.value,
                    showChevron = false,
                    onClick = {
                        alert = IOSAlertSpec(
                            title = "Delete “${e.key}”?",
                            message = "It will stop expanding in the keyboard.",
                            confirmText = "Delete", dismissText = "Cancel", destructive = true,
                        ) {
                            replacements.deleteShortcut(e.key)
                            shortcuts = replacements.getAllShortcuts()
                        }
                    },
                    showDivider = i != entries.lastIndex,
                )
            }
        }
        V7ActionRow(title = "Add a Shortcut", showChevron = false, onClick = { addShortcut() }, showDivider = false)
    }

    WordListsSection(prefs, SettingsDialogs(sheet = {}, alert = { alert = it }))

    alert?.let { spec -> IOSAlertDialog(spec) { alert = null } }
}

// ------------------------------------------------------------------ data: setup links & backups

@Composable
private fun DataExtras(
    dark: Boolean,
    onAppearanceChange: (AppearanceConfig) -> Unit,
    onOpenAlert: (IOSAlertSpec) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var shareSummary by remember { mutableStateOf<ShareSetup.Summary?>(null) }
    var learnedWords by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        learnedWords = withContext(Dispatchers.IO) {
            try { UserDictionaryDb.getInstance(context).learnedWordCount() } catch (_: Exception) { 0 }
        }
    }

    fun offerImport(code: String?) {
        val setup = code?.let { ShareSetup.parse(it) }
        if (setup == null) {
            onOpenAlert(IOSAlertSpec(
                title = "Not a Setup Link",
                message = "Copy a whole setup link (it starts with ioskeyboard://setup) and try again.",
                confirmText = "OK"
            ))
            return
        }
        val sm = ShareSetup.summarize(setup)
        onOpenAlert(IOSAlertSpec(
            title = "Use This Setup?",
            message = "This link carries ${sm.settings} settings, ${sm.layouts} layouts and ${sm.images} key pictures. " +
                "Your languages, learned words and API keys are not touched.",
            confirmText = "Use Setup", dismissText = "Cancel",
        ) {
            val before = ShareSetup.apply(context, setup)
            onAppearanceChange(AppearanceStore(context).load())
            onOpenAlert(IOSAlertSpec(
                title = "Setup Imported",
                message = "The keyboard uses it now. Open the keyboard to see it.",
                confirmText = "Done", neutralText = "Undo",
                onNeutral = {
                    ShareSetup.apply(context, before)
                    onAppearanceChange(AppearanceStore(context).load())
                }
            ))
        })
    }

    // A setup link shared into the app lands here.
    LaunchedEffect(Unit) {
        SharedSetupStart.pendingCode?.let { pending ->
            SharedSetupStart.pendingCode = null
            offerImport(pending)
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val message = withContext(Dispatchers.IO) {
                try { FullBackup.restoreFromUri(context, uri) } catch (e: Exception) { "Couldn't restore: ${e.message ?: "unknown error"}" }
            }
            onAppearanceChange(AppearanceStore(context).load())
            onOpenAlert(IOSAlertSpec(title = "Restore Backup", message = message, confirmText = "OK"))
        }
    }

    V7SectionHeader("Setup Links", dark)
    V7Card {
        V7ActionRow(
            title = "Share My Setup",
            subtitle = "Theme, layout, keys and sounds",
            onClick = { shareSummary = ShareSetup.summarize(ShareSetup.exportJson(context)) },
            showDivider = true,
        )
        V7ActionRow(
            title = "Import a Setup",
            subtitle = "Use a link someone sent you",
            onClick = {
                val clip = (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)
                    ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
                val found = ShareSetup.findCode(clip)
                if (found != null) offerImport(found)
                else onOpenAlert(IOSAlertSpec(
                    title = "Import a Setup", message = "Paste the setup link:",
                    inputInitial = "", inputHint = "ioskeyboard://setup?d=…",
                    confirmText = "Import", dismissText = "Cancel"
                ) { v -> offerImport(ShareSetup.findCode(v)) })
            },
            showDivider = false,
        )
    }

    V7SectionHeader("Backup", dark)
    V7Card {
        V7ActionRow(
            title = "Back Up Everything",
            subtitle = "Settings, themes, keys and learned words",
            onClick = {
                val path = FullBackup.saveToDownloads(context)
                if (path != null) {
                    onOpenAlert(IOSAlertSpec(
                        title = "Backup Saved",
                        message = "Saved to Downloads: ${FullBackup.FILE_NAME}. Restore it here with “Restore Backup…”.",
                        confirmText = "OK"
                    ))
                } else {
                    onOpenAlert(IOSAlertSpec(
                        title = "Couldn't Save the Backup",
                        message = "Android didn't let the app write to Downloads. Try again after freeing some space.",
                        confirmText = "OK"
                    ))
                }
            },
            showDivider = true,
        )
        V7ActionRow(
            title = "Restore Backup…",
            subtitle = "Pick ${FullBackup.FILE_NAME}",
            onClick = { restoreLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
            showDivider = false,
        )
    }

    V7SectionHeader("Reset", dark)
    V7Card {
        V7ActionRow(
            title = "Reset Keyboard Dictionary",
            subtitle = if (learnedWords > 0) "Deletes the $learnedWords learned words" else "Deletes what the keyboard learned",
            titleColor = if (dark) V6RedDark else V6Red,
            onClick = {
                onOpenAlert(IOSAlertSpec(
                    title = "Reset Keyboard Dictionary?",
                    message = "Every learned word and phrase is deleted. The keyboard starts learning from scratch.",
                    confirmText = "Reset", dismissText = "Cancel", destructive = true,
                ) {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            try { UserDictionaryDb.getInstance(context).clearAll() } catch (_: Exception) {}
                        }
                        learnedWords = 0
                        Toast.makeText(context, tr("Dictionary reset"), Toast.LENGTH_SHORT).show()
                    }
                })
            },
            showDivider = false,
        )
    }

    shareSummary?.let { summary ->
        Dialog(onDismissRequest = { shareSummary = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            ShareSetupSheet(
                summary = summary,
                onCopy = {
                    val clip = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                    clip?.setPrimaryClip(android.content.ClipData.newPlainText("setup", ShareSetup.exportLink(context)))
                    Toast.makeText(context, tr("Link copied"), Toast.LENGTH_SHORT).show()
                    shareSummary = null
                },
                onShare = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, ShareSetup.shareText(context))
                    }
                    try {
                        context.startActivity(Intent.createChooser(send, tr("Share my setup")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {}
                    shareSummary = null
                },
                onDone = { shareSummary = null },
            )
        }
    }
}

// ------------------------------------------------------------------ update

@Composable
private fun UpdateExtras(dark: Boolean, onOpenAlert: (IOSAlertSpec) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    val version = remember { AppUpdateChecker.currentVersionName(context) }

    fun check() {
        if (checking) return
        checking = true
        result = null
        scope.launch {
            val info = withContext(Dispatchers.IO) {
                try { AppUpdateChecker.checkBlocking(version, AppUpdateChecker.isDebugBuild(context)) } catch (_: Exception) { null }
            }
            checking = false
            when {
                info == null -> {
                    result = "Check failed"
                    onOpenAlert(IOSAlertSpec(
                        title = "Couldn't Check for Updates",
                        message = "The phone couldn't reach GitHub. Check your connection and try again.",
                        confirmText = "OK"
                    ))
                }
                info.hasUpdate -> {
                    result = "Version ${info.latestVersion} is out"
                    onOpenAlert(IOSAlertSpec(
                        title = "Update Available",
                        message = "Version ${info.latestVersion} is out. You have $version." +
                            (if (info.releaseNotes.isBlank()) "" else "\n\n" + info.releaseNotes.take(400)),
                        confirmText = "Open Releases", dismissText = "Later",
                        onConfirm = {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(AppUpdateChecker.RELEASES_PAGE_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            } catch (_: Exception) {}
                        }
                    ))
                }
                else -> {
                    result = "Up to date"
                    onOpenAlert(IOSAlertSpec(
                        title = "Up to Date",
                        message = "You have the latest version ($version).",
                        confirmText = "OK"
                    ))
                }
            }
        }
    }

    V7SectionHeader("Software Update", dark)
    V7Card {
        V7ActionRow(
            title = "Check for Updates",
            subtitle = result ?: "GitHub releases · you have $version",
            trailingText = if (checking) "Checking…" else "Check",
            onClick = { check() },
            showDivider = true,
        )
        V7ActionRow(
            title = "Release Notes",
            subtitle = "What changed in each version",
            onClick = {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(AppUpdateChecker.RELEASES_PAGE_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {}
            },
            showDivider = false,
        )
    }
    Text(
        text = tr("Automatic updates above run twice a day. This check runs only when you tap it."),
        fontSize = 12.sp,
        color = if (dark) IOSDarkTextSecondary else IOSLightTextSecondary,
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp)
    )
}

// ------------------------------------------------------------------ clipboard

@Composable
private fun ClipboardExtras(dark: Boolean, onOpenAlert: (IOSAlertSpec) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    V7SectionHeader("History", dark)
    V7Card {
        V7ActionRow(
            title = "Clear Clipboard History",
            subtitle = "Removes every saved clip, pinned ones too",
            titleColor = if (dark) V6RedDark else V6Red,
            onClick = {
                onOpenAlert(IOSAlertSpec(
                    title = "Clear Clipboard History?",
                    message = "Every saved clip is deleted from this phone.",
                    confirmText = "Clear", dismissText = "Cancel", destructive = true,
                ) {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            try { ClipboardDatabase(context).clearAll() } catch (_: Exception) {}
                        }
                        Toast.makeText(context, tr("Clipboard cleared"), Toast.LENGTH_SHORT).show()
                    }
                })
            },
            showDivider = false,
        )
    }
}
