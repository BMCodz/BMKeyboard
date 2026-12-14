/*
 * BMKeyboard - sticker sending
 * Copyright (c) 2026 BMCodz
 * All rights reserved.
 *
 * This file is part of the BMKeyboard project by BMCodz.
 * Unauthorized copying, modification, or distribution is prohibited.
 */
package org.iosclone.keyboard.stickers.send

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.content.Context
import android.net.Uri
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.core.content.FileProvider
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import java.io.File

/**
 * Sends one sticker through the IME content API, or puts it on the clipboard
 * when the field will not take it.
 *
 * The target field advertises what it accepts in `EditorInfo`, so the offer is
 * built from [MediaMime.candidates] and the first type the field lists wins.
 * A success is only reported when `commitContent` itself returned true: a
 * sticker that silently does nothing is worse than a clear fallback.
 */
object StickerSender {

    /** What the field says it takes, in its own order. */
    fun accepted(editorInfo: EditorInfo?): List<String> =
        editorInfo?.let { EditorInfoCompat.getContentMimeTypes(it).toList() }.orEmpty()

    fun takes(editorInfo: EditorInfo?, mime: String): Boolean =
        accepted(editorInfo).any { ClipDescription.compareMimeTypes(mime, it) }

    /** The first type in [MediaMime.candidates] the field takes, or null. */
    fun choose(editorInfo: EditorInfo?, mime: String): String? =
        MediaMime.candidates(mime).firstOrNull { takes(editorInfo, it) }

    fun needsSquare(editorInfo: EditorInfo?, chosen: String?): Boolean =
        MediaMime.needsSquareSticker(chosen, editorInfo?.packageName)

    /**
     * Commits [file] as [mime]. Returns false when there is no input
     * connection, the provider cannot share the file, or the field refuses it.
     */
    fun commit(
        context: Context,
        inputConnection: InputConnection?,
        editorInfo: EditorInfo?,
        file: File,
        mime: String,
    ): Boolean {
        val ic = inputConnection ?: return false
        val info = editorInfo ?: return false
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull() ?: return false

        // The grant commitContent carries lives only as long as the editor's
        // InputContentInfo. An app that reads the file later, off the object
        // it was handed, finds it revoked, so grant the target package too.
        info.packageName?.let { target ->
            runCatching { context.grantUriPermission(target, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }

        return runCatching {
            InputConnectionCompat.commitContent(
                ic,
                info,
                InputContentInfoCompat(uri, ClipDescription("Sticker", arrayOf(mime)), null),
                InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
                null,
            )
        }.getOrDefault(false)
    }

    /**
     * Puts [file] on the system clipboard as a content URI, the last resort
     * for a field that accepts no sticker type. Returns false only when the
     * clipboard service refuses the write.
     */
    fun copyToClipboard(context: Context, file: File, mime: String): Boolean = runCatching {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val clip = ClipData(ClipDescription("Sticker", arrayOf(mime)), ClipData.Item(uri))
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        manager.setPrimaryClip(clip)
        true
    }.getOrDefault(false)
}
