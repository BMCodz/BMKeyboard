/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.store

import org.json.JSONObject

/**
 * One entry from the store manifest's "shortcuts" array (shortcuts/<id>/<id>.json).
 *
 * A shortcut pack is a `.bmkshortcuts` file: the same container the Text Replacement page exports,
 * so importing one runs the same merge as importing a file from the phone (v7.76). The descriptor
 * carries a few pairs to show before anything is downloaded, which is what the preview sheet
 * lists; the real count comes from the file itself.
 */
data class BMKShortcutPack(
    val id: String,
    val name: String,
    val author: String,
    val version: String,
    val sizeKb: Double,
    val license: String,
    val tags: List<String>,
    val description: String,
    /** How many shortcuts the pack says it holds. The file is the truth at import time. */
    val count: Int,
    /** A handful of pairs, in the order the pack writes them, for the preview. */
    val preview: List<Pair<String, String>>,
    val fileUrl: String,
) {
    companion object {
        /** Null for an entry with an unsafe id or a URL outside the store origin. */
        fun fromJson(o: JSONObject, baseUrl: String): BMKShortcutPack? {
            val id = o.optString("id").trim()
            if (!BMKStoreGuard.isValidId(id)) return null
            val file = BMKStoreGuard.assetUrl(baseUrl, o.optString("fileUrl")) ?: return null
            val tags = ArrayList<String>()
            o.optJSONArray("tags")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val tag = arr.optString(i).trim()
                    if (tag.isNotEmpty()) tags.add(tag)
                }
            }
            val preview = ArrayList<Pair<String, String>>()
            o.optJSONArray("preview")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val row = arr.optJSONObject(i) ?: continue
                    val shortcut = row.optString("shortcut").trim()
                    val phrase = row.optString("phrase").trim()
                    if (shortcut.isNotEmpty() && phrase.isNotEmpty()) preview.add(shortcut to phrase)
                }
            }
            return BMKShortcutPack(
                id = id,
                name = o.optString("name", id),
                author = o.optString("author", "BMCodz"),
                version = o.optString("version", "1.0.0"),
                sizeKb = o.optDouble("sizeKb", 0.0),
                license = o.optString("license", "CC0-1.0"),
                tags = tags,
                description = o.optString("description", ""),
                count = o.optInt("count", 0),
                preview = preview,
                fileUrl = file,
            )
        }
    }
}
