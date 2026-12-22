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
 * One entry from the store manifest's "sounds" array (sounds/<id>/<id>.json).
 * A pack always carries "tap"; space/enter/delete/shift are optional and fall
 * back to tap when a pack leaves one out.
 */
data class BMKSoundPack(
    val id: String,
    val name: String,
    val author: String,
    val version: String,
    val sizeKb: Double,
    val license: String,
    val tags: List<String>,
    val description: String,
    /** slot (tap/space/enter/delete/shift) to absolute file URL. */
    val files: Map<String, String>,
    val previewUrl: String?,
) {
    companion object {
        val SLOTS = listOf("tap", "space", "enter", "delete", "shift")

        /** Returns null when the id is unsafe, or the entry has no usable tap sound. */
        fun fromJson(o: JSONObject, baseUrl: String): BMKSoundPack? {
            val id = o.optString("id").trim()
            if (!BMKStoreGuard.isValidId(id)) return null
            val resolved = LinkedHashMap<String, String>()
            o.optJSONObject("files")?.let { fo ->
                for (slot in SLOTS) {
                    val abs = BMKStoreGuard.assetUrl(baseUrl, fo.optString(slot)) ?: continue
                    resolved[slot] = abs
                }
            }
            if (!resolved.containsKey("tap")) return null
            val tags = ArrayList<String>()
            o.optJSONArray("tags")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val tag = arr.optString(i).trim()
                    if (tag.isNotEmpty()) tags.add(tag)
                }
            }
            return BMKSoundPack(
                id = id,
                name = o.optString("name", id).ifBlank { id },
                author = o.optString("author", ""),
                version = o.optString("version", "1.0.0"),
                sizeKb = o.optDouble("sizeKb", 0.0),
                license = o.optString("license", ""),
                tags = tags,
                description = o.optString("description", ""),
                files = resolved,
                previewUrl = BMKStoreGuard.assetUrl(baseUrl, o.optString("previewUrl")),
            )
        }
    }
}
