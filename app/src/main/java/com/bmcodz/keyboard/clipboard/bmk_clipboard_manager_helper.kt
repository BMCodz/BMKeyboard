/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.clipboard

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.util.Log

class ClipboardManagerHelper(private val context: Context) {

    private val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    private val db = ClipboardDatabase(context)

    var onNewClipAvailable: ((String) -> Unit)? = null

    /** When false, copies are not saved to the history (quick paste still works). */
    var historyEnabled: () -> Boolean = { true }

    /**
     * True while the focused field is a password field. Nothing is saved or offered then: a
     * copy made for a password field is that password.
     */
    var sensitiveField: () -> Boolean = { false }

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        checkCurrentClip()
    }

    fun startListening() {
        clipboard?.addPrimaryClipChangedListener(clipListener)
        checkCurrentClip()
    }

    fun stopListening() {
        clipboard?.removePrimaryClipChangedListener(clipListener)
    }

    fun getRecentClips(): List<ClipboardEntry> {
        return db.getAllClips()
    }

    fun pinClip(id: Long, isPinned: Boolean) {
        db.setPinned(id, isPinned)
    }

    fun deleteClip(id: Long) {
        db.deleteClip(id)
    }

    fun clearHistory() {
        db.clearAll()
    }

    fun copyToClipboard(text: String) {
        val clip = android.content.ClipData.newPlainText("Copied Text", text)
        clipboard?.setPrimaryClip(clip)
    }

    private fun checkCurrentClip() {
        try {
            val clipData = clipboard?.primaryClip ?: return
            if (clipData.itemCount > 0) {
                val description = clipboard.primaryClipDescription
                // Password fields, and clips the copying app marked as sensitive (Android 13+
                // does this for password managers): never saved, never offered.
                if (sensitiveField()) return
                if (description?.extras?.getBoolean(EXTRA_IS_SENSITIVE) == true) return
                if (description?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true ||
                    description?.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML) == true
                ) {
                    val text = clipData.getItemAt(0)?.text?.toString()?.trim() ?: return
                    // Long copies too (keys, articles, code): up to 100k characters, well under
                    // the 2 MB a database row can return.
                    if (text.isNotEmpty() && text.length <= MAX_CLIP_CHARS) {
                        if (historyEnabled()) db.addClip(text)
                        // Offered in the bar only if it was copied just now (iOS), not an old
                        // clip still sitting in the clipboard when the keyboard starts.
                        val copiedAt = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O)
                            description.timestamp.takeIf { it > 0 } else null
                        val age = copiedAt?.let { android.os.SystemClock.elapsedRealtime() - it } ?: 0L
                        if (age in 0..OFFER_FOR_MS && !sensitiveField()) onNewClipAvailable?.invoke(text)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("ClipboardManagerHelper", "Error checking primary clip", e)
        }
    }

    companion object {
        /** ClipDescription.EXTRA_IS_SENSITIVE, as a literal so it works on every API level. */
        const val EXTRA_IS_SENSITIVE = "android.content.extra.IS_SENSITIVE"
        /** Longest copy kept in the history and offered for pasting. */
        const val MAX_CLIP_CHARS = 100_000
        /** How long after copying the bar offers to paste it. */
        const val OFFER_FOR_MS = 120_000L
    }
}
