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
 * One entry from the store manifest's "fonts" array (fonts/<id>/<id>.json in
 * BMCodz/BMKeyboard, folder store).
 *
 * fileUrl and previewUrl are already resolved and checked against the pinned
 * store origin, and the entry is only built when its id is a safe file-name
 * token, so the download code never sees a manifest-supplied path it has not
 * checked.
 */
data class BMKFontPack(
    val id: String,
    val name: String,
    val author: String,
    val version: String,
    val sizeKb: Double,
    val license: String,
    val tags: List<String>,
    val description: String,
    val fileFormat: String,
    val fileUrl: String,
    val previewUrl: String?,
) {
    companion object {
        /** Returns null for an entry with an unsafe id or a URL outside the store origin. */
        fun fromJson(o: JSONObject, baseUrl: String): BMKFontPack? {
            val id = o.optString("id").trim()
            if (!BMKStoreGuard.isValidId(id)) return null
            val absFile = BMKStoreGuard.assetUrl(baseUrl, o.optString("fileUrl")) ?: return null
            val tags = ArrayList<String>()
            o.optJSONArray("tags")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val tag = arr.optString(i).trim()
                    if (tag.isNotEmpty()) tags.add(tag)
                }
            }
            return BMKFontPack(
                id = id,
                name = o.optString("name", id).ifBlank { id },
                author = o.optString("author", ""),
                version = o.optString("version", "1.0.0"),
                sizeKb = o.optDouble("sizeKb", 0.0),
                license = o.optString("license", ""),
                tags = tags,
                description = o.optString("description", ""),
                fileFormat = BMKStoreGuard.safeExtension(
                    o.optString("fileFormat", "ttf"),
                    setOf("ttf", "otf"),
                    "ttf"
                ),
                fileUrl = absFile,
                previewUrl = BMKStoreGuard.assetUrl(baseUrl, o.optString("previewUrl")),
            )
        }
    }
}
