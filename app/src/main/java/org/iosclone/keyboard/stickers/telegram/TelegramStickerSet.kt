/*
 * Derived from WMKeyboard (https://github.com/wasi-master/wmkeyboard).
 * Copyright (c) 2026 Wasi Master.
 * Licensed under the MIT License; see docs/STICKER_LICENSES.md.
 */
package org.iosclone.keyboard.stickers.telegram

import org.json.JSONArray
import org.json.JSONObject

/** What a Telegram sticker is made of, which decides how it is read. */
enum class TelegramStickerFormat {
    /** A WebP picture. */
    STATIC,

    /** A `.tgs` file: a gzipped Lottie animation. */
    ANIMATED,

    /** A VP9 `.webm` video with transparency. */
    VIDEO,
}

/**
 * One sticker as the Bot API lists it. [fileId] is what the file is asked for
 * by, and changes; [uniqueId] is the same for the same file for ever, so it is
 * what the cache is keyed on. [thumbId] is a small still of it, when Telegram
 * made one.
 */
data class TelegramSticker(
    val fileId: String,
    val uniqueId: String,
    val format: TelegramStickerFormat,
    val emoji: String = "",
    val thumbId: String = "",
    val thumbUniqueId: String = "",
)

/**
 * A Telegram sticker set, from the Bot API's `getStickerSet`.
 *
 * ```
 * { "ok": true, "result": { "name": "…", "title": "…", "sticker_type": "regular",
 *   "stickers": [ { "file_id": "…", "file_unique_id": "…", "is_animated": false,
 *                   "is_video": false, "emoji": "😀", "thumbnail": { "file_id": … } } ] } }
 * ```
 *
 * A set's [name] is its address (`t.me/addstickers/<name>`); [title] is what
 * it is called.
 */
data class TelegramStickerSet(
    val name: String,
    val title: String,
    /** `regular`, `mask` or `custom_emoji`. All three are pictures; only the size differs. */
    val type: String,
    val stickers: List<TelegramSticker>,
) {
    companion object {

        /**
         * The longest a set name can be. Telegram allows 1 to 64 letters,
         * digits and underscores, and ends a bot's set names in `_by_<bot>`.
         */
        const val MAX_NAME_LENGTH = 64

        private val NAME = Regex("[A-Za-z0-9_]{1,$MAX_NAME_LENGTH}")

        /**
         * A bot token as @BotFather hands it out: the bot's numeric id, a
         * colon, and a secret of 35 characters. The length of the secret is
         * left open, in case Telegram ever changes it.
         */
        private val TOKEN = Regex("""\d{5,20}:[A-Za-z0-9_-]{30,64}""")

        /** True for a string that can be a set name. */
        fun isSetName(name: String): Boolean = NAME.matches(name)

        /** [token] trimmed, or null when it is not shaped like a bot token. */
        fun tokenOrNull(token: String): String? = token.trim().takeIf { TOKEN.matches(it) }

        /** The set in a `getStickerSet` answer, or null when [body] is not one. */
        fun parse(body: String): TelegramStickerSet? = runCatching {
            val root = JSONObject(body)
            val result = root.optJSONObject("result") ?: return null
            val name = result.optString("name")
            if (!isSetName(name)) return null
            val array = result.optJSONArray("stickers") ?: JSONArray()
            val stickers = ArrayList<TelegramSticker>(array.length())
            for (i in 0 until array.length()) {
                array.optJSONObject(i)?.let { sticker(it) }?.let { stickers += it }
            }
            TelegramStickerSet(
                name = name,
                title = result.optString("title").trim(),
                type = result.optString("sticker_type").ifBlank { "regular" },
                // Listed twice is downloaded twice and added twice.
                stickers = stickers.distinctBy { it.uniqueId },
            )
        }.getOrNull()

        /** The `file_path` in a `getFile` answer, or null when there is none. */
        fun filePath(body: String): String? = runCatching {
            val root = JSONObject(body)
            val result = root.optJSONObject("result") ?: return null
            val path = result.optString("file_path")
            // A relative path under the bot's file root, which this app puts
            // into an address: nothing that could climb out of it.
            path.takeIf { it.isNotBlank() && !it.startsWith("/") && it.split('/').none { part -> part == ".." || part.isEmpty() } }
        }.getOrNull()

        private fun sticker(json: JSONObject): TelegramSticker? {
            val fileId = json.optString("file_id")
            val uniqueId = json.optString("file_unique_id")
            if (fileId.isBlank() || !isSafeId(uniqueId)) return null
            val format = when {
                json.optBoolean("is_video", false) -> TelegramStickerFormat.VIDEO
                json.optBoolean("is_animated", false) -> TelegramStickerFormat.ANIMATED
                else -> TelegramStickerFormat.STATIC
            }
            // "thumb" is what the Bot API called it before 6.6.
            val thumb = json.optJSONObject("thumbnail") ?: json.optJSONObject("thumb")
            val thumbUnique = thumb?.optString("file_unique_id").orEmpty()
            return TelegramSticker(
                fileId = fileId,
                uniqueId = uniqueId,
                format = format,
                emoji = json.optString("emoji").trim(),
                thumbId = thumb?.optString("file_id").orEmpty().takeIf { isSafeId(thumbUnique) }.orEmpty(),
                thumbUniqueId = thumbUnique.takeIf(::isSafeId).orEmpty(),
            )
        }

        /**
         * A unique id names a file in the cache, so it is held to the
         * characters Telegram uses for one: base64url, nothing that is a path.
         */
        private fun isSafeId(id: String): Boolean = SAFE_ID.matches(id)

        private val SAFE_ID = Regex("[A-Za-z0-9_-]{1,$MAX_NAME_LENGTH}")

        /** The Bot API's own error code in an `ok: false` answer, or null. */
        fun errorCode(body: String?): Int? = body?.let {
            runCatching { JSONObject(it).optInt("error_code").takeIf { code -> code != 0 } }.getOrNull()
        }
    }
}
