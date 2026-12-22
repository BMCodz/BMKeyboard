/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.view

import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.bmcodz.keyboard.i18n.tr
import com.bmcodz.keyboard.theme.ThemeColors

/**
 * Importing a sticker pack into the keyboard, from the sticker browser (v7.10).
 *
 * A text field inside an IME window cannot raise another keyboard, so the link and the bot token
 * are typed with the keyboard's own keys: the host sends every key here while [typing] is true.
 * Paste covers the usual case, which is a link copied from Telegram or Signal.
 *
 * Two steps at most: the link, then (Telegram only) the bot token that fetches it.
 */
class StickerImportView(context: Context, theme: ThemeColors) : LinearLayout(context) {

    private val ui = GlassUi(context, theme)
    private val d = resources.displayMetrics.density

    var onClose: (() -> Unit)? = null
    var onPaste: (() -> Unit)? = null

    /** The link, and the token when one was asked for. The host decides what the link is. */
    var onSubmit: ((link: String, token: String) -> Unit)? = null

    /** True while the keyboard's keys should come here instead of the app's field. */
    var typing = false
        private set

    var link = ""
        private set
    var token = ""
        private set

    private var onTokenStep = false
    private var pendingName = ""
    private var status = ""
    private var busy = false
    private var finished = false

    init {
        orientation = VERTICAL
        setPadding((10 * d).toInt(), (2 * d).toInt(), (10 * d).toInt(), (2 * d).toInt())
        render()
    }

    fun applyTheme(t: ThemeColors) {
        ui.theme = t
        render()
    }

    fun begin() {
        link = ""
        token = ""
        onTokenStep = false
        pendingName = ""
        status = ""
        busy = false
        finished = false
        typing = true
        render()
    }

    fun endTyping() {
        typing = false
    }

    fun appendChar(s: String) {
        if (busy || finished) return
        if (onTokenStep) token += s else link += s
        render()
    }

    fun backspace() {
        if (busy || finished) return
        if (onTokenStep) {
            if (token.isNotEmpty()) token = token.dropLast(1)
        } else if (link.isNotEmpty()) {
            link = link.dropLast(1)
        }
        render()
    }

    /** Fills the field being typed into (the Paste button). */
    fun setPasted(text: String) {
        if (busy || finished) return
        val trimmed = text.trim()
        if (onTokenStep) token = trimmed else link = trimmed
        render()
    }

    /** The link turned out to be a Telegram set: ask for the bot token next. */
    fun showTokenStep(setName: String) {
        pendingName = setName
        onTokenStep = true
        render()
    }

    fun setStatus(text: String) {
        status = text
        render()
    }

    fun setBusy(value: Boolean) {
        busy = value
        if (value) typing = false
        render()
    }

    /** The pack is in: the sheet stays up long enough to say so, then the button closes it. */
    fun setFinished() {
        finished = true
        typing = false
        render()
    }

    /** Return on the keyboard, or the Import button. */
    fun submit() {
        if (busy || finished) return
        onSubmit?.invoke(link.trim(), token.trim())
    }

    // ---------------------------------------------------------------- drawing

    private fun render() {
        removeAllViews()
        val caption = if (onTokenStep) tr("Telegram bot token for") + " " + pendingName
        else tr("Paste a Telegram or Signal sticker link")
        addView(line(caption, 12.5f, ui.theme.textSecondary),
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        if (onTokenStep) {
            addView(fieldRow(tr("Paste the token"), if (token.isEmpty()) "" else "•".repeat(token.length)),
                LayoutParams(LayoutParams.MATCH_PARENT, (36 * d).toInt()).apply { topMargin = (4 * d).toInt() })
        } else {
            addView(fieldRow(tr("Paste a link, or type the pack name"), link),
                LayoutParams(LayoutParams.MATCH_PARENT, (36 * d).toInt()).apply { topMargin = (4 * d).toInt() })
        }

        val actions = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        actions.addView(ui.pill("Paste") { onPaste?.invoke() },
            LayoutParams(LayoutParams.WRAP_CONTENT, (34 * d).toInt()))
        actions.addView(View(context), LayoutParams(0, 1, 1f))
        actions.addView(ui.pill(if (finished) "Done" else "Cancel") { onClose?.invoke() },
            LayoutParams(LayoutParams.WRAP_CONTENT, (34 * d).toInt()).apply { marginStart = (8 * d).toInt() })
        if (!finished) {
            actions.addView(ui.pill("Import", filled = true) { submit() },
                LayoutParams(LayoutParams.WRAP_CONTENT, (34 * d).toInt()).apply { marginStart = (8 * d).toInt() })
        }
        addView(actions, LayoutParams(LayoutParams.MATCH_PARENT, (38 * d).toInt()).apply { topMargin = (6 * d).toInt() })

        if (status.isNotEmpty()) {
            addView(line(status, 12f, ui.theme.textSecondary).apply {
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = (4 * d).toInt() })
        }
    }

    /** One line of text, already translated. */
    private fun line(value: String, sizeSp: Float, color: Int) = TextView(context).apply {
        text = value
        textSize = sizeSp
        includeFontPadding = false
        setTextColor(color)
    }

    /** The line the keys type into: the hint while empty, the text after that. */
    private fun fieldRow(hint: String, value: String): View = TextView(context).apply {
        text = if (value.isEmpty()) hint else value
        textSize = 14f
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        gravity = Gravity.CENTER_VERTICAL
        setTextColor(if (value.isEmpty()) ui.theme.textSecondary else ui.theme.textPrimary)
        setPadding((12 * d).toInt(), 0, (12 * d).toInt(), 0)
        background = ui.rounded(ui.cardColor(), 12f, ui.hairline())
        isClickable = true
    }
}
