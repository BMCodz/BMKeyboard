/*
 * BMKeyboard - Settings › Stickers
 * Copyright (c) 2026 BMCodz
 * All rights reserved.
 *
 * This file is part of the BMKeyboard project by BMCodz.
 * Unauthorized copying, modification, or distribution is prohibited.
 */
package org.iosclone.keyboard.settings.ui

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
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
import org.iosclone.keyboard.i18n.tr
import org.iosclone.keyboard.stickers.StickerFileImport
import org.iosclone.keyboard.stickers.StickerImportResult
import org.iosclone.keyboard.stickers.StickerPack
import org.iosclone.keyboard.stickers.StickerPackStore
import org.iosclone.keyboard.stickers.whatsapp.WhatsAppFolderImport

/**
 * Settings › Stickers: import a pack file or a WhatsApp folder, and manage the
 * packs installed in [StickerPackStore].
 *
 * There is no separate sticker marketplace here: discovery and downloading
 * live in the BMK Store's Stickers tab, and this section either links to it
 * or manages what has already been installed.
 */
@Composable
fun StickerSettingsSection(onOpenStore: () -> Unit, onChanged: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { StickerPackStore.get(context) }
    var tick by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var alert by remember { mutableStateOf<IOSAlertSpec?>(null) }
    var sheet by remember { mutableStateOf<IOSActionSheetSpec?>(null) }
    var pendingDelete by remember { mutableStateOf<StickerPack?>(null) }

    val packs = remember(tick) { store.packs() }

    fun report(result: StickerImportResult, what: String) {
        tick++
        onChanged()
        alert = when (result) {
            is StickerImportResult.Imported -> {
                val repairs = result.repairs.take(4).joinToString("\n")
                IOSAlertSpec(
                    title = "Pack Imported",
                    message = buildString {
                        append(result.pack.name)
                        append(" · ")
                        append(result.pack.stickers.size)
                        append(if (result.pack.stickers.size == 1) " sticker" else " stickers")
                        if (repairs.isNotBlank()) append("\n\n").append(repairs)
                    },
                    confirmText = "OK",
                ) { }
            }
            is StickerImportResult.NoStickers -> IOSAlertSpec(
                title = "No Stickers Found",
                message = result.repairs.firstOrNull() ?: "That $what holds no sticker this build can use.",
                confirmText = "OK",
            ) { }
            StickerImportResult.TooManyPacks -> IOSAlertSpec(
                title = "Too Many Packs",
                message = "The keyboard holds ${StickerPackStore.MAX_PACKS} packs. Delete one first.",
                confirmText = "OK",
            ) { }
            StickerImportResult.NotAStickerPack -> IOSAlertSpec(
                title = "Not a Sticker Pack",
                message = "That file is not a .wastickers or .wmstickers pack.",
                confirmText = "OK",
            ) { }
            StickerImportResult.Failed -> IOSAlertSpec(
                title = "Import Failed",
                message = "The $what could not be read. It may be damaged or too large.",
                confirmText = "OK",
            ) { }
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
    val whatsappFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null || busy) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            importing = true
            val result = withContext(Dispatchers.IO) {
                WhatsAppFolderImport.import(
                    context, uri, store, "WhatsApp Stickers",
                    source = StickerPack.whatsappSource(),
                    now = System.currentTimeMillis(),
                )
            }
            busy = false
            report(result, "folder")
            if (result is StickerImportResult.Imported) {
                Toast.makeText(context, tr("WhatsApp stickers imported"), Toast.LENGTH_SHORT).show()
            }
            importing = false
        }
    }
    val whatsappBusinessFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null || busy) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            importing = true
            val result = withContext(Dispatchers.IO) {
                WhatsAppFolderImport.import(
                    context, uri, store, "WhatsApp Stickers",
                    source = StickerPack.whatsappBusinessSource(),
                    now = System.currentTimeMillis(),
                )
            }
            busy = false
            report(result, "folder")
            if (result is StickerImportResult.Imported) {
                Toast.makeText(context, tr("WhatsApp stickers imported"), Toast.LENGTH_SHORT).show()
            }
            importing = false
        }
    }

    IOSSectionHeader(title = "Stickers")
    IOSGroupedCard {
        IOSSettingsActionRow(
            title = "Import Sticker Pack File",
            subtitle = ".wastickers (WhatsApp) or .wmstickers",
            trailingText = if (busy) "Importing…" else null,
            onClick = { fileLauncher.launch(StickerFileImport.IMPORT_MIME_TYPES) },
        )
        IOSSettingsActionRow(
            title = "Import WhatsApp Folder",
            subtitle = "Pick Android/media/com.whatsapp/…/WhatsApp Stickers",
            trailingText = if (importing) "Importing…" else null,
            onClick = { whatsappFolderLauncher.launch(DocumentsContract.buildTreeDocumentUri("com.android.externalstorage.documents", "primary:Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers")) },
        )
        IOSSettingsActionRow(
            title = "Import WhatsApp Business Folder",
            subtitle = "Pick Android/media/com.whatsapp.w4b/…/WhatsApp Business/Media/WhatsApp Stickers",
            trailingText = if (importing) "Importing…" else null,
            onClick = { whatsappBusinessFolderLauncher.launch(DocumentsContract.buildTreeDocumentUri("com.android.externalstorage.documents", "primary:Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Stickers")) },
        )
        IOSSettingsActionRow(
            title = "Get More Sticker Packs",
            subtitle = "Browse and install packs in the BMK Store",
            onClick = onOpenStore,
        )
        IOSSettingsActionRow(
            title = "Installed Stickers",
            subtitle = if (packs.isEmpty()) "No packs installed" else "${packs.size} packs · ${packs.sumOf { it.stickers.size }} stickers",
            trailingText = if (packs.isEmpty()) null else "Manage",
            showChevron = false,
            showDivider = false,
            onClick = {
                if (packs.isEmpty()) onOpenStore()
                else sheet = IOSActionSheetSpec(
                    title = "Installed Stickers",
                    options = packs.map { "${it.name} (${it.stickers.size})" },
                ) { which ->
                    pendingDelete = packs.getOrNull(which)
                }
            },
        )
    }
    if (importing) {
        Dialog(
            onDismissRequest = { importing = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            val dark = isSystemInDarkTheme()
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (dark) Color(0xFF1C1C1E) else Color.White)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text("Importing stickers…")
            }
        }
    }
    sheet?.let { spec ->
        IOSActionSheet(spec, onDismiss = { sheet = null })
    }
    pendingDelete?.let { pack ->
        IOSAlertDialog(
            IOSAlertSpec(
                title = "Delete “${pack.name}”?",
                message = "Its ${pack.stickers.size} stickers are removed from this phone.",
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
    alert?.let { spec ->
        IOSAlertDialog(spec, onDismiss = { alert = null })
    }
}

private fun displayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
}.getOrNull()
