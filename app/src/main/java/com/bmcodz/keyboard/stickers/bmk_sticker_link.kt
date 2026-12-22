/*
 * BM Keyboard - sticker links
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */
package com.bmcodz.keyboard.stickers

/**
 * What a pasted or shared address points at.
 *
 * Only the two network formats are here. A WhatsApp pack is a file the user picks, and this app's
 * own packs are picked or come from the Store. Reading an address is kept apart from fetching it so
 * every rule can be checked on the JVM.
 */
sealed interface StickerLinkTarget {

    /** `signal.art/addstickers/#pack_id=…&pack_key=…`, or `sgnl://addstickers?…`. */
    data class Signal(val packId: String, val packKey: String) : StickerLinkTarget

    /** `t.me/addstickers/<name>`, or `tg://addstickers?set=<name>`. */
    data class Telegram(val setName: String) : StickerLinkTarget

    /** A plain `http://` address, refused before anything is fetched. */
    data object Insecure : StickerLinkTarget

    data object None : StickerLinkTarget
}

object StickerLink {

    const val SIGNAL_ID_LENGTH = 32
    const val SIGNAL_KEY_LENGTH = 64

    /** The longest set name Telegram allows. */
    const val TELEGRAM_NAME_LENGTH = 64

    /** Characters a sentence leaves on the end of an address it quotes. */
    private const val SENTENCE_TAIL = ".,;:!?)]}>'\"„“”’"

    private val ANY_URL by lazy { Regex("""https?://[^\s<>"'\\]+""", RegexOption.IGNORE_CASE) }

    /**
     * Group 1 is the `pack_id=…&pack_key=…` part. The web form keeps it after the `#`, so it never
     * reaches signal.art's server; the app form puts it in the query.
     */
    private val SIGNAL_PACK by lazy {
        Regex(
            """(?:https://signal\.art/addstickers/?#|sgnl://addstickers/?\?)([A-Za-z0-9_=&]+)""",
            RegexOption.IGNORE_CASE,
        )
    }

    private val TELEGRAM_WEB by lazy {
        Regex(
            """https://(?:www\.)?(?:t\.me|telegram\.me|telegram\.dog)/(?:addstickers|addemoji)/([A-Za-z0-9_]{1,$TELEGRAM_NAME_LENGTH})(?![A-Za-z0-9_])""",
            RegexOption.IGNORE_CASE,
        )
    }

    private val TELEGRAM_APP by lazy {
        Regex(
            """tg:(?://)?(?:addstickers|addemoji)/?\?(?:[^\s#]*&)?set=([A-Za-z0-9_]{1,$TELEGRAM_NAME_LENGTH})(?![A-Za-z0-9_])""",
            RegexOption.IGNORE_CASE,
        )
    }

    /** The first address in [text], with the punctuation a sentence leaves on it taken off. */
    fun urlIn(text: String): String? {
        val tails = SENTENCE_TAIL.toCharArray()
        val found = ANY_URL.findAll(text.trim())
            .map { it.value.trimEnd(*tails) }
            .filter { it.isNotBlank() }
            .toList()
        // A secure address wins over a plain one when both are in the text.
        return found.firstOrNull { it.startsWith("https://", ignoreCase = true) } ?: found.firstOrNull()
    }

    fun resolve(shared: String): StickerLinkTarget {
        signal(shared)?.let { return it }
        telegram(shared)?.let { return it }
        val url = urlIn(shared) ?: return StickerLinkTarget.None
        val plain = url.startsWith("http://", ignoreCase = true)
        return if (plain) StickerLinkTarget.Insecure else StickerLinkTarget.None
    }

    fun signal(shared: String): StickerLinkTarget.Signal? {
        val match = SIGNAL_PACK.find(shared) ?: return null
        val params = HashMap<String, String>()
        for (part in match.groupValues[1].split('&')) {
            val key = part.substringBefore('=').lowercase()
            params[key] = part.substringAfter('=', "")
        }
        val id = params["pack_id"]?.lowercase()?.takeIf { it.isHexOfLength(SIGNAL_ID_LENGTH) }
        val key = params["pack_key"]?.lowercase()?.takeIf { it.isHexOfLength(SIGNAL_KEY_LENGTH) }
        if (id == null || key == null) return null
        return StickerLinkTarget.Signal(id, key)
    }

    fun telegram(shared: String): StickerLinkTarget.Telegram? {
        val match = TELEGRAM_WEB.find(shared) ?: TELEGRAM_APP.find(shared) ?: return null
        return StickerLinkTarget.Telegram(match.groupValues[1])
    }

    private fun String.isHexOfLength(length: Int): Boolean =
        this.length == length && all { it in '0'..'9' || it in 'a'..'f' }
}
