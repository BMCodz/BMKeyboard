/*
 * BM Keyboard - Telegram sticker set
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */
package com.bmcodz.keyboard.stickers.telegram

import org.json.JSONArray
import org.json.JSONObject

/** What a Telegram sticker is made of, which decides how it has to be read. */
enum class TelegramStickerFormat {
    /** A WebP picture. */
    STATIC,

    /** A `.tgs`: a gzipped Lottie animation. */
    ANIMATED,

    /** A VP9 `.webm` video with transparency. */
    VIDEO,
}

/**
 * One sticker as the Bot API lists it.
 *
 * [fileId] is what a download asks for and changes over time; [uniqueId] stays the same for the
 * same file for ever, so the cache is keyed on that. [thumbId] is a small still, when Telegram made
 * one.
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
 * A Telegram sticker set, as `getStickerSet` returns it.
 *
 * ```
 * { "ok": true, "result": { "name": "…", "title": "…", "sticker_type": "regular",
 *   "stickers": [ { "file_id": "…", "file_unique_id": "…", "is_animated": false,
 *                   "is_video": false, "emoji": "😀", "thumbnail": { "file_id": … } } ] } }
 * ```
 *
 * A set's [name] is its address (`t.me/addstickers/<name>`); [title] is what people call it.
 */
data class TelegramStickerSet(
    val name: String,
    val title: String,
    /** `regular`, `mask` or `custom_emoji`: all three are pictures, only their size differs. */
    val type: String,
    val stickers: List<TelegramSticker>,
) {
    companion object {

        /**
         * The longest a set name can be: Telegram allows 1 to 64 letters, digits and underscores,
         * and gives a bot's own sets names ending in `_by_<bot>`.
         */
        const val MAX_NAME_LENGTH = 64

        private val SET_NAME = Regex("[A-Za-z0-9_]{1,$MAX_NAME_LENGTH}")

        /**
         * A bot token the way @BotFather hands it out: the bot's numeric id, a colon, then a
         * secret. The secret's length is left open in case Telegram changes it.
         */
        private val BOT_TOKEN = Regex("""\d{5,20}:[A-Za-z0-9_-]{30,64}""")

        /** A unique id becomes a cache file name, so it is held to what Telegram puts in one. */
        private val SAFE_ID = Regex("[A-Za-z0-9_-]{1,$MAX_NAME_LENGTH}")

        /** True when [name] could be a set name. */
        fun isSetName(name: String): Boolean = SET_NAME.matches(name)

        /** [token] trimmed, or null when it is not shaped like a bot token. */
        fun tokenOrNull(token: String): String? = token.trim().takeIf { BOT_TOKEN.matches(it) }

        /** The set inside a `getStickerSet` answer, or null when [body] is not one. */
        fun parse(body: String): TelegramStickerSet? = runCatching {
            val result = JSONObject(body).optJSONObject("result") ?: return null
            val name = result.optString("name")
            if (!isSetName(name)) return null

            val array = result.optJSONArray("stickers") ?: JSONArray()
            val listed = ArrayList<TelegramSticker>(array.length())
            for (i in 0 until array.length()) {
                val entry = array.optJSONObject(i) ?: continue
                sticker(entry)?.let { listed.add(it) }
            }

            // A sticker listed twice would be fetched twice and added twice.
            val unique = ArrayList<TelegramSticker>(listed.size)
            val seen = HashSet<String>()
            for (item in listed) {
                if (seen.add(item.uniqueId)) unique.add(item)
            }

            TelegramStickerSet(
                name = name,
                title = result.optString("title").trim(),
                type = result.optString("sticker_type").ifBlank { "regular" },
                stickers = unique,
            )
        }.getOrNull()

        /** The `file_path` in a `getFile` answer, or null when there is none worth using. */
        fun filePath(body: String): String? = runCatching {
            val result = JSONObject(body).optJSONObject("result") ?: return null
            val path = result.optString("file_path")
            if (path.isBlank()) return null
            // A path relative to the bot's file root, which is then put into an address: nothing in
            // it may climb out of that root.
            if (path.startsWith("/")) return null
            val parts = path.split('/')
            path.takeIf { parts.none { part -> part == ".." || part.isEmpty() } }
        }.getOrNull()

        /** The Bot API's own error code in an `ok: false` answer, or null. */
        fun errorCode(body: String?): Int? {
            if (body == null) return null
            return runCatching {
                val code = JSONObject(body).optInt("error_code")
                if (code != 0) code else null
            }.getOrNull()
        }

        private fun sticker(json: JSONObject): TelegramSticker? {
            val fileId = json.optString("file_id")
            val uniqueId = json.optString("file_unique_id")
            if (fileId.isBlank() || !SAFE_ID.matches(uniqueId)) return null

            val format = when {
                json.optBoolean("is_video", false) -> TelegramStickerFormat.VIDEO
                json.optBoolean("is_animated", false) -> TelegramStickerFormat.ANIMATED
                else -> TelegramStickerFormat.STATIC
            }

            // The Bot API called the small still "thumb" before 6.6 and "thumbnail" after.
            val thumb = json.optJSONObject("thumbnail") ?: json.optJSONObject("thumb")
            val thumbUnique = thumb?.optString("file_unique_id").orEmpty()
            val thumbId = thumb?.optString("file_id").orEmpty()

            return TelegramSticker(
                fileId = fileId,
                uniqueId = uniqueId,
                format = format,
                emoji = json.optString("emoji").trim(),
                thumbId = if (SAFE_ID.matches(thumbUnique)) thumbId else "",
                thumbUniqueId = thumbUnique.takeIf { SAFE_ID.matches(it) }.orEmpty(),
            )
        }
    }
}
