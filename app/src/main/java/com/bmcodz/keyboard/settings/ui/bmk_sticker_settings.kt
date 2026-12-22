/*
 * BMKeyboard - Settings › Stickers
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */
package com.bmcodz.keyboard.settings.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.bmcodz.keyboard.i18n.tr
import com.bmcodz.keyboard.stickers.StickerFileImport
import com.bmcodz.keyboard.stickers.StickerImportResult
import com.bmcodz.keyboard.stickers.StickerPack
import com.bmcodz.keyboard.stickers.StickerPackStore
import com.bmcodz.keyboard.stickers.whatsapp.WhatsAppFolderAccess
import com.bmcodz.keyboard.stickers.whatsapp.WhatsAppFolderImport
import com.bmcodz.keyboard.view.StickerBrowserView
import androidx.compose.runtime.LaunchedEffect

/**
 * Settings › Stickers: import a pack file or a WhatsApp folder, and manage the
 * packs installed in [StickerPackStore].
 *
 * There is no separate sticker marketplace here: discovery and downloading
 * live in the BMK Store's Stickers tab, and this section either links to it
 * or manages what has already been installed.
 */
@Composable
fun StickerSettingsSection(
    onOpenStore: () -> Unit,
    onChanged: () -> Unit = {},
    /** Set when the sticker panel's "+" menu sent the user here for a WhatsApp import. */
    whatsAppPrompt: StickerBrowserView.WhatsAppKind? = null,
    onWhatsAppPromptShown: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { StickerPackStore.get(context) }
    var tick by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    // v7.99: every answer to a tap in this screen is a bottom sheet; only Delete keeps the iOS alert.
    var note by remember { mutableStateOf<StickerMessage?>(null) }
    // v8.08: what is actually installed decides which rows exist and whether "add to WhatsApp"
    // has to ask. A phone with one WhatsApp never sees a question about the other.
    val hasWhatsApp = remember { isAppInstalled(context, "com.whatsapp") }
    val hasBusiness = remember { isAppInstalled(context, "com.whatsapp.w4b") }
    var pendingAdd by remember { mutableStateOf<StickerPack?>(null) }

    var sheet by remember { mutableStateOf<BMKActionSheetSpec?>(null) }
    var pendingDelete by remember { mutableStateOf<StickerPack?>(null) }
    // How far the folder copy has got, for the card that covers the wait.
    var importDone by remember { mutableIntStateOf(0) }
    var importTotal by remember { mutableIntStateOf(0) }
    // The copy runs off the main thread; its progress comes back through this so the numbers are
    // only ever written where Compose draws them.
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }

    val packs = remember(tick) { store.packs() }

    fun report(result: StickerImportResult, what: String) {
        tick++
        onChanged()
        note = when (result) {
            is StickerImportResult.Imported -> {
                StickerMessage(
                    title = tr("Pack Imported"),
                    message = buildString {
                        append(result.pack.name)
                        append(" · ")
                        append(result.pack.stickers.size)
                        append(if (result.pack.stickers.size == 1) tr(" sticker imported") else tr(" stickers imported"))
                        // v8.06: one sticker WhatsApp wrote in a shape this build cannot read must
                        // not turn a finished import into a wall of errors. The count is enough.
                        if (result.repairs.isNotEmpty()) {
                            append(" · ")
                            append(tr("{0} skipped").replace("{0}", result.repairs.size.toString()))
                        }
                    },
                )
            }
            is StickerImportResult.NoStickers -> StickerMessage(
                title = tr("No Stickers Found"),
                message = result.repairs.firstOrNull() ?: tr("That {0} holds no sticker this build can use.").replace("{0}", what),
            )
            StickerImportResult.TooManyPacks -> StickerMessage(
                title = tr("Too Many Packs"),
                message = tr("The keyboard holds {0} packs. Delete one first.").replace("{0}", StickerPackStore.MAX_PACKS.toString()),
            )
            StickerImportResult.NotAStickerPack -> StickerMessage(
                title = tr("Not a Sticker Pack"),
                message = tr("That file is not a .wastickers or .wmstickers pack."),
            )
            StickerImportResult.Failed -> StickerMessage(
                title = tr("Import Failed"),
                message = tr("The {0} could not be read. It may be damaged or too large.").replace("{0}", what),
            )
        }
    }

    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null || busy) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val name = displayName(context, uri)?.substringBeforeLast('.')?.ifBlank { null }
                ?: "Imported stickers"
            val result = withContext(Dispatchers.IO) {
                StickerFileImport.import(context, uri, store, name)
            }
            busy = false
            report(result, "pack")
        }
    }
    // One launcher for both WhatsApp folders: which one is being imported is remembered while the
    // picker is open.
    var folderVariant by remember { mutableStateOf(WhatsAppFolderAccess.Variant.WHATSAPP) }
    // v8.09: one grant on the folder that holds both WhatsApps. While it is held, neither row opens
    // the picker and each row finds its own folder by name, so one row can never read the other's.
    var mediaRoot by remember { mutableStateOf(WhatsAppFolderAccess.savedRoot(context)) }
    // Which row is copying: the flag is per row, or both rows say "Importing…" at once.
    var importingVariant by remember { mutableStateOf<WhatsAppFolderAccess.Variant?>(null) }
    // v8.14: the one access that makes a folder import instant is asked for up front, and asked for
    // again on a tap that needs it. [accessThenImport] is the row waiting behind that question.
    var accessPrompt by remember { mutableStateOf(false) }
    var accessThenImport by remember { mutableStateOf<WhatsAppFolderAccess.Variant?>(null) }

    /** The card goes up before anything is read, so the wait is visible from the first frame. */
    fun beginBusy(variant: WhatsAppFolderAccess.Variant) {
        busy = true
        importing = true
        importingVariant = variant
        importDone = 0
        importTotal = 0
    }

    fun endBusy() {
        busy = false
        importing = false
        importingVariant = null
    }

    // Throttled to a step per five stickers (v8.12): one redraw of this screen per sticker was
    // main-thread work for no visible gain, and the main thread is what the system watches for the
    // five-second ANR.
    val progress: (Int, Int) -> Unit = { done, total ->
        if (done == total || done % 5 == 0) {
            mainHandler.post {
                importDone = done
                importTotal = total
            }
        }
    }

    /**
     * One copy, and the one place the screen comes back from it (v8.12).
     *
     * It runs off the main thread at background priority. Importing a WhatsApp folder is minutes of
     * decoding on a phone that is already busy, and a main thread that cannot answer a tap within
     * five seconds is an ANR — which the system ends by closing the app, with nothing in the log that
     * looks like an exception.
     */
    suspend fun runCopy(copy: () -> StickerImportResult) {
        val outcome = runCatching {
            withContext(Dispatchers.IO) {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                copy()
            }
        }
        endBusy()
        val result = outcome.getOrNull()
        if (result == null) {
            // Anything that goes wrong inside the copy ends as a sentence on this screen, with the
            // reason in it, instead of closing the app and saying nothing.
            val reason = outcome.exceptionOrNull()?.let { error ->
                error.javaClass.simpleName + (error.message?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")
            }.orEmpty()
            note = StickerMessage(
                title = tr("Import Failed"),
                message = tr("The folder could not be read.") + if (reason.isBlank()) "" else "\n\n" + reason,
            )
            return
        }
        report(result, "folder")
        if (result is StickerImportResult.Imported) {
            Toast.makeText(context, tr("WhatsApp stickers imported"), Toast.LENGTH_SHORT).show()
        }
    }

    val whatsappFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null || busy) return@rememberLauncherForActivityResult
        // v8.09: whatever the picker returns, the tree is kept only when a sticker folder can be
        // reached from it, and the import then reads that folder itself. The row that asked is no
        // longer handed the picker's answer, which is what let Business read the ordinary folder.
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        beginBusy(folderVariant)
        scope.launch {
            // v8.12: walking the tree asks the storage provider, which can take seconds on a busy
            // phone; that question never runs on the main thread.
            val found = withContext(Dispatchers.IO) { WhatsAppFolderAccess.findStickerFolders(context, uri) }
            if (found.isEmpty()) {
                endBusy()
                note = StickerMessage(
                    title = tr("No WhatsApp folder there"),
                    message = tr("Pick the Android folder, or the media folder inside it, and tap \"Use this folder\"."),
                )
                return@launch
            }
            WhatsAppFolderAccess.rememberRoot(context, uri)
            mediaRoot = uri
            val target = found[folderVariant]
            if (target == null) {
                endBusy()
                note = missingFolderNote(folderVariant)
                return@launch
            }
            runCopy {
                WhatsAppFolderImport.import(
                    context, target, store, "WhatsApp Stickers",
                    source = folderVariant.source,
                    now = System.currentTimeMillis(),
                    onProgress = progress,
                )
            }
        }
    }

    // WhatsApp's answer to "add this pack" (v7.92). A refusal carries its own reason, and showing
    // it is the difference between a fixable error and a tap that does nothing.
    val addPackLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val reason = com.bmcodz.keyboard.stickers.whatsapp.BMKStickerContentProvider.validationError(result.data)
        val message = when {
            result.resultCode == android.app.Activity.RESULT_OK -> tr("Added to WhatsApp")
            !reason.isNullOrBlank() -> reason
            else -> tr("WhatsApp did not add the pack")
        }
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    fun launchAdd(pack: StickerPack, target: String) {
        val ask = com.bmcodz.keyboard.stickers.whatsapp.BMKStickerContentProvider.addIntent(context, pack, target)
        if (ask == null) {
            Toast.makeText(context, tr("WhatsApp is not installed"), Toast.LENGTH_SHORT).show()
        } else {
            addPackLauncher.launch(ask)
        }
    }

    fun beginAdd(pack: StickerPack) {
        when {
            hasWhatsApp && hasBusiness -> pendingAdd = pack
            hasWhatsApp -> launchAdd(pack, "com.whatsapp")
            hasBusiness -> launchAdd(pack, "com.whatsapp.w4b")
            else -> Toast.makeText(context, tr("WhatsApp is not installed"), Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * The row's one tap: the folder is found and imported straight away once the grant is held;
     * otherwise a one-line hint and then the picker, opened inside `Android › media` so only
     * "Use this folder" is left to tap.
     */
    fun askForFolder(variant: WhatsAppFolderAccess.Variant) {
        folderVariant = variant
        note = StickerMessage(
            title = tr("{0} stickers").replace("{0}", variant.title),
            message = tr("The picker opens in Android › media, the folder both WhatsApps keep their stickers in. Tap \"Use this folder\" at the bottom without opening anything else.\n\nThat one grant covers both of them, and no folder has to be chosen again."),
            confirm = tr("Choose folder"),
            onConfirm = {
                whatsappFolderLauncher.launch(WhatsAppFolderAccess.initialDocumentUri(context))
            },
        )
    }

    /** The folder-grant route, for a phone where all-files access was declined. */
    fun startSafImport(variant: WhatsAppFolderAccess.Variant) {
        if (busy) return
        val root = mediaRoot ?: WhatsAppFolderAccess.savedRoot(context)
        if (root == null) {
            askForFolder(variant)
            return
        }
        beginBusy(variant)
        scope.launch {
            // v8.12: finding the folder asks the storage provider, so it runs off the main thread.
            val folder = withContext(Dispatchers.IO) {
                WhatsAppFolderAccess.resolveStickerFolder(context, root, variant)
            }
            if (folder == null) {
                endBusy()
                // The grant is wide enough to hold both WhatsApps, so the folder is missing on the
                // phone rather than out of reach: say so instead of sending the user to the picker.
                if (WhatsAppFolderAccess.isBroadRoot(root)) note = missingFolderNote(variant)
                else askForFolder(variant)
                return@launch
            }
            runCopy {
                WhatsAppFolderImport.import(
                    context, folder, store, "WhatsApp Stickers",
                    source = variant.source,
                    now = System.currentTimeMillis(),
                    onProgress = progress,
                )
            }
        }
    }

    /**
     * The row's one tap (v8.14): with all-files access the folder is read as a plain directory, which
     * needs no grant, no picker and no provider query. Without it the access is asked for first, and
     * the folder picker stays as the way through if it is declined.
     */
    fun beginWhatsAppImport(variant: WhatsAppFolderAccess.Variant) {
        if (busy) return
        if (!WhatsAppFolderAccess.supportsAllFilesAccess()) {
            startSafImport(variant)
            return
        }
        if (!WhatsAppFolderAccess.hasAllFilesAccess()) {
            accessThenImport = variant
            accessPrompt = true
            return
        }
        val folder = WhatsAppFolderAccess.directFolder(variant)
        if (folder == null) {
            note = missingFolderNote(variant)
            return
        }
        beginBusy(variant)
        scope.launch {
            runCopy {
                WhatsAppFolderImport.importFolder(
                    context, folder, store, "WhatsApp Stickers",
                    source = variant.source,
                    now = System.currentTimeMillis(),
                    onProgress = progress,
                )
            }
        }
    }

    // v8.14: the access that makes an import instant is asked for as soon as the page opens, in the
    // same iOS alert every other question in this screen uses.
    LaunchedEffect(Unit) {
        if (WhatsAppFolderAccess.supportsAllFilesAccess() && !WhatsAppFolderAccess.hasAllFilesAccess()) {
            accessPrompt = true
        }
    }

    // Arriving from the sticker panel's "+" menu: show the same hint without a second tap.
    LaunchedEffect(whatsAppPrompt) {
        val kind = whatsAppPrompt ?: return@LaunchedEffect
        onWhatsAppPromptShown()
        beginWhatsAppImport(
            if (kind == StickerBrowserView.WhatsAppKind.BUSINESS) WhatsAppFolderAccess.Variant.BUSINESS
            else WhatsAppFolderAccess.Variant.WHATSAPP
        )
    }

    BMKSectionTitle(title = "Stickers")
    BMKGroupedCard {
        BMKSettingsActionRow(
            title = tr("Import Sticker Pack File"),
            subtitle = tr(".wastickers (WhatsApp) or .wmstickers"),
            trailingText = if (busy) tr("Importing…") else null,
            onClick = { fileLauncher.launch(StickerFileImport.IMPORT_MIME_TYPES) },
        )
        if (hasWhatsApp) {
        BMKSettingsActionRow(
            title = tr("Import WhatsApp Folder"),
            subtitle = if (mediaRoot != null) tr("Imports from WhatsApp's stickers folder")
                else tr("One folder access covers both WhatsApps"),
            trailingText = if (importingVariant == WhatsAppFolderAccess.Variant.WHATSAPP) tr("Importing…") else null,
            onClick = { beginWhatsAppImport(WhatsAppFolderAccess.Variant.WHATSAPP) },
        )
        }
        if (hasBusiness) {
        BMKSettingsActionRow(
            title = tr("Import WhatsApp Business Folder"),
            subtitle = if (mediaRoot != null) tr("Imports from WhatsApp Business's stickers folder")
                else tr("One folder access covers both WhatsApps"),
            trailingText = if (importingVariant == WhatsAppFolderAccess.Variant.BUSINESS) tr("Importing…") else null,
            onClick = { beginWhatsAppImport(WhatsAppFolderAccess.Variant.BUSINESS) },
        )
        }
        // v8.01: the packs WhatsApp will take, in the sheet every other picker in this screen uses.
        // The Store sits under them as the blue way out, the same blue iOS paints a link row.
        BMKSettingsActionRow(
            title = tr("Add a Pack to WhatsApp"),
            subtitle = tr("Puts it in WhatsApp's sticker picker, sound included"),
            onClick = {
                val offerable = com.bmcodz.keyboard.stickers.whatsapp.BMKStickerContentProvider.offerable(context)
                if (offerable.isEmpty()) {
                    note = StickerMessage(
                        title = tr("No pack fits yet"),
                        message = tr("WhatsApp takes 3 to 30 stickers, each 512×512, all still or all animated."),
                    )
                } else {
                    sheet = BMKActionSheetSpec(
                        title = tr("Add a Pack to WhatsApp"),
                        options = offerable.map { pack ->
                            buildString {
                                append(pack.name)
                                append(" · ")
                                append(pack.stickers.size)
                                if (pack.stickers.any { it.soundFile.isNotBlank() }) append(tr(" with sound"))
                            }
                        },
                        footerText = tr("Get More Sticker Packs"),
                        onFooter = onOpenStore,
                    ) { which ->
                        offerable.getOrNull(which)?.let { beginAdd(it) }
                    }
                }
            },
        )
        BMKSettingsActionRow(
            title = tr("Installed Stickers"),
            subtitle = if (packs.isEmpty()) tr("No packs installed") else tr("{0} packs · {1} stickers").replace("{0}", packs.size.toString()).replace("{1}", packs.sumOf { it.stickers.size }.toString()),
            trailingText = if (packs.isEmpty()) null else tr("Manage"),
            showChevron = false,
            showDivider = false,
            onClick = {
                if (packs.isEmpty()) onOpenStore()
                else sheet = BMKActionSheetSpec(
                    title = tr("Installed Stickers"),
                    options = packs.map { "${it.name} (${it.stickers.size})" },
                ) { which ->
                    pendingDelete = packs.getOrNull(which)
                }
            },
        )
        // v8.02: the Store entry sits last, under the installed packs, in the link blue the app
        // uses for a row that leads somewhere else.
        BMKSettingsActionRow(
            title = tr("Get More Sticker Packs"),
            titleColor = if (isSystemInDarkTheme()) Color(0xFF0A84FF) else Color(0xFF007AFF),
            showDivider = false,
            onClick = onOpenStore,
        )
    }
    // The wait, covered: a card that cannot be tapped or backed out of, because the import is
    // still running behind it and a half-closed screen would only look broken.
    if (importing) {
        Dialog(
            onDismissRequest = { },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
            ),
        ) {
            val dark = isSystemInDarkTheme()
            Column(
                modifier = Modifier
                    .width(240.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (dark) Color(0xF22C2C2E) else Color(0xF2FFFFFF))
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(30.dp),
                    strokeWidth = 3.dp,
                    color = if (dark) Color(0xFFE5E5EA) else Color(0xFF1C1C1E),
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    tr("Importing stickers"),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (dark) Color.White else Color.Black,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (importTotal > 0) tr("{0} of {1} stickers").replace("{0}", importDone.toString()).replace("{1}", importTotal.toString())
                    else tr("Reading the folder…"),
                    fontSize = 12.sp,
                    color = if (dark) Color(0xFFAEAEB2) else Color(0xFF8A8A8E),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
    // v8.00: these overlays live in their own window. This section is one item inside the Settings
    // LazyColumn, so a sheet drawn in place had no height to fill and opened empty — a grey card
    // with nothing but Cancel, which is the "weird sheet" that appeared on every tap.
    sheet?.let { spec ->
        Dialog(
            onDismissRequest = { sheet = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            BMKActionSheet(spec, onDismiss = { sheet = null })
        }
    }
    pendingAdd?.let { pack ->
        Dialog(
            onDismissRequest = { pendingAdd = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            BMKAlertDialog(
                BMKAlertSpec(
                    title = tr("Add to which WhatsApp?"),
                    message = pack.name,
                    confirmText = tr("WhatsApp"),
                    neutralText = tr("WhatsApp Business"),
                    dismissText = "Cancel",
                    onConfirm = { _ ->
                        pendingAdd = null
                        launchAdd(pack, "com.whatsapp")
                    },
                    onNeutral = {
                        pendingAdd = null
                        launchAdd(pack, "com.whatsapp.w4b")
                    },
                ),
                onDismiss = { pendingAdd = null },
            )
        }
    }
    if (accessPrompt) {
        Dialog(
            onDismissRequest = {
                accessPrompt = false
                val waiting = accessThenImport
                accessThenImport = null
                if (waiting != null) startSafImport(waiting)
            },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            BMKAlertDialog(
                BMKAlertSpec(
                    title = tr("All files access"),
                    message = tr("BM Keyboard needs it to read the sticker folders WhatsApp keeps in Android › media. Without it you pick the folder yourself, and reaching it is slow. You can switch it off again in Android's settings at any time."),
                    confirmText = tr("Open settings"),
                    dismissText = "Cancel",
                    onConfirm = { _ ->
                        accessPrompt = false
                        accessThenImport = null
                        runCatching {
                            context.startActivity(WhatsAppFolderAccess.allFilesAccessIntent(context))
                        }
                    },
                    onNeutral = {
                        accessPrompt = false
                        val waiting = accessThenImport
                        accessThenImport = null
                        if (waiting != null) startSafImport(waiting)
                    },
                ),
                onDismiss = {
                    accessPrompt = false
                    val waiting = accessThenImport
                    accessThenImport = null
                    if (waiting != null) startSafImport(waiting)
                },
            )
        }
    }
    pendingDelete?.let { pack ->
        Dialog(
            onDismissRequest = { pendingDelete = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
        BMKAlertDialog(
            BMKAlertSpec(
                title = tr("Delete “{0}”?").replace("{0}", pack.name),
                message = tr("Its {0} stickers are removed from this phone.").replace("{0}", pack.stickers.size.toString()),
                confirmText = "Delete",
                dismissText = "Cancel",
                destructive = true,
                onConfirm = { _ ->
                    store.deletePack(pack.id)
                    pendingDelete = null
                    tick++
                    onChanged()
                },
                onNeutral = { pendingDelete = null },
            ),
            onDismiss = { pendingDelete = null },
        )
        }
    }
    note?.let { spec ->
        Dialog(
            onDismissRequest = { note = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            BMKMessageSheet(spec.title, spec.message, spec.confirm, spec.onConfirm) { note = null }
        }
    }
}

/** One reply to a tap, shown in a bottom sheet (v7.99). */
private data class StickerMessage(
    val title: String,
    val message: String,
    val confirm: String = "OK",
    val onConfirm: () -> Unit = {},
)

/**
 * The answer when a WhatsApp has no stickers folder on this phone yet: WhatsApp only creates one once
 * a pack has been received, so the fix is on their side and takes one tap there (v8.09).
 */
private fun missingFolderNote(variant: WhatsAppFolderAccess.Variant) = StickerMessage(
    title = tr("No stickers folder yet"),
    message = if (variant == WhatsAppFolderAccess.Variant.BUSINESS) {
        tr("WhatsApp Business has not written a stickers folder on this phone yet. Receive any sticker pack in WhatsApp Business once, then tap here again.")
    } else {
        tr("WhatsApp has not written a stickers folder on this phone yet. Receive any sticker pack in WhatsApp once, then tap here again.")
    },
)

/** Whether [pkg] is on the phone; both WhatsApps are declared in <queries>, so this resolves. */
private fun isAppInstalled(context: Context, pkg: String): Boolean =
    runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess

private fun displayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
}.getOrNull()
