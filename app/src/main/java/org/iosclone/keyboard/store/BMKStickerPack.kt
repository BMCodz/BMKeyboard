/*
 * BMKeyboard - BMK Theme Store
 * Copyright (c) 2026 BMCodz
 * All rights reserved.
 *
 * This file is part of the BMKeyboard project by BMCodz.
 * Unauthorized copying, modification, or distribution is prohibited.
 */
package org.iosclone.keyboard.store

/**
 * One sticker pack listed by the Store.
 *
 * A Store entry can be a descriptor JSON (the preferred form) or a direct
 * `.wastickers` / `.wmstickers` URL. Descriptors carry the browsing metadata;
 * a direct URL only knows its own address, so its name is derived from the file
 * name and the pack's own title is read when it is imported.
 */
data class BMKStickerPack(
    val id: String,
    val name: String,
    val author: String = "BMCodz",
    val version: String = "1.0.0",
    val sizeKb: Int = 0,
    val license: String = "CC0-1.0",
    val tags: List<String> = emptyList(),
    val previewUrl: String? = null,
    val description: String = "",
    /** Absolute URL of the pack archive. */
    val fileUrl: String,
    /** `wastickers` or `wmstickers`; used only to pick the reader. */
    val fileFormat: String = "",
)
