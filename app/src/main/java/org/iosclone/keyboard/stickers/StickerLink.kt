/*
 * Derived from WMKeyboard (https://github.com/wasi-master/wmkeyboard).
 * Copyright (c) 2026 Wasi Master.
 * Licensed under the MIT License; see docs/STICKER_LICENSES.md.
 */
package org.iosclone.keyboard.stickers

/**
 * What a pasted or shared address names.
 *
 * Only the two network formats live here: a WhatsApp pack is a file the user
 * picks, and this app's own packs are picked or come from the Store. Reading
 * the address is separated from fetching it so that every rule is testable on
 * the JVM.
 */
sealed interface StickerLinkTarget {

    /** `signal.art/addstickers/#pack_id=…&pack_key=…` or `sgnl://addstickers?…`. */
    data class Signal(val packId: String, val packKey: String) : StickerLinkTarget

    /** `t.me/addstickers/<name>`, `tg://addstickers?set=<name>`. */
    data class Telegram(val setName: String) : StickerLinkTarget

    /** Plain `http://`, refused before anything is fetched. */
    data object Insecure : StickerLinkTarget

    data object None : StickerLinkTarget
}

object StickerLink {

    const val SIGNAL_ID_LENGTH = 32
    const val SIGNAL_KEY_LENGTH = 64

    /** The longest Telegram allows a set name to be. */
    const val TELEGRAM_NAME_LENGTH = 64

    private const val TRAILING = ".,;:!?)]}>'\"„“”’"

    private val URL_IN_TEXT by lazy { Regex("""https?://[^\s<>"'\\]+""", RegexOption.IGNORE_CASE) }

    /**
     * Group 1 is the `pack_id=…&pack_key=…` tail: the web form keeps it in the
     * fragment so it never reaches signal.art's server, the app form in the
     * query.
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

    /** The first address in [text], with the sentence's trailing punctuation removed. */
    fun urlIn(text: String): String? {
        val found = URL_IN_TEXT.findAll(text.trim())
            .map { it.value.trimEnd(*TRAILING.toCharArray()) }
            .filter { it.isNotBlank() }
            .toList()
        return found.firstOrNull { it.startsWith("https://", ignoreCase = true) }
            ?: found.firstOrNull()
    }

    fun resolve(shared: String): StickerLinkTarget {
        signal(shared)?.let { return it }
        telegram(shared)?.let { return it }
        val url = urlIn(shared) ?: return StickerLinkTarget.None
        return if (url.startsWith("http://", ignoreCase = true)) StickerLinkTarget.Insecure else StickerLinkTarget.None
    }

    fun signal(shared: String): StickerLinkTarget.Signal? {
        val match = SIGNAL_PACK.find(shared) ?: return null
        val params = match.groupValues[1].split('&').associate {
            it.substringBefore('=').lowercase() to it.substringAfter('=', "")
        }
        val id = params["pack_id"]?.lowercase()?.takeIf { it.length == SIGNAL_ID_LENGTH && it.isHex() }
        val key = params["pack_key"]?.lowercase()?.takeIf { it.length == SIGNAL_KEY_LENGTH && it.isHex() }
        return if (id != null && key != null) StickerLinkTarget.Signal(id, key) else null
    }

    fun telegram(shared: String): StickerLinkTarget.Telegram? {
        val match = TELEGRAM_WEB.find(shared) ?: TELEGRAM_APP.find(shared) ?: return null
        return StickerLinkTarget.Telegram(match.groupValues[1])
    }

    private fun String.isHex(): Boolean = all { it in '0'..'9' || it in 'a'..'f' }
}
