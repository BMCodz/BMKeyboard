/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.store

import java.io.File
import java.io.IOException
import java.net.URI

/**
 * Defensive checks for everything the store manifest can hand us.
 *
 * The manifest is remote content: ids, paths, file formats and byte counts all
 * arrive over the network, so they are treated as untrusted input. Anything that
 * ends up in a file name, a directory name or a URL passes through here first.
 *
 * The download origin is pinned below to the store folder in the owner's own
 * repository (BMCodz/BMKeyboard, branch main, folder store). A manifest that points
 * its baseUrl somewhere else is not followed: its entries fail the origin check and
 * are skipped. Do not widen these constants to "any https host".
 *
 * Moving the store (another branch, another repo, or a server of his own) is these
 * three constants and nothing else, as long as every file stays under the pinned path.
 */
internal object BMKStoreGuard {

    /** The one origin the store downloads from: the store repo on raw GitHub. */
    const val TRUSTED_HOST = "raw.githubusercontent.com"
    const val TRUSTED_PATH_PREFIX = "/BMCodz/BMKeyboard/main/store/"
    const val PINNED_BASE = "https://raw.githubusercontent.com/BMCodz/BMKeyboard/main/store"
    private const val TRUSTED_PORT = 443

    /** Lower case, no path separators, no leading dot or dash, 1-64 chars. */
    private val ID_RE = Regex("^[a-z0-9][a-z0-9_-]{0,63}$")
    private val EXT_RE = Regex("^[a-z0-9]{1,5}$")

    const val MAX_ENTRIES = 200
    const val MAX_JSON_BYTES = 256L * 1024L
    const val MAX_FONT_BYTES = 2L * 1024L * 1024L
    const val MAX_SOUND_BYTES = 512L * 1024L
    const val MAX_PREVIEW_BYTES = 4L * 1024L * 1024L
    const val MAX_REDIRECTS = 3

    fun isValidId(id: String): Boolean = ID_RE.matches(id)

    fun safeExtension(ext: String, allowed: Set<String>, fallback: String): String {
        val lower = ext.trim().lowercase()
        return if (EXT_RE.matches(lower) && lower in allowed) lower else fallback
    }

    /**
     * True only for https on the pinned host and port, inside the store repo's
     * path. Used for the first request and for every redirect hop.
     */
    fun isTrustedUrl(url: String): Boolean {
        val u = runCatching { URI(url) }.getOrNull() ?: return false
        if (u.scheme?.equals("https", ignoreCase = true) != true) return false
        if (u.host?.equals(TRUSTED_HOST, ignoreCase = true) != true) return false
        val port = if (u.port == -1) 443 else u.port
        if (port != TRUSTED_PORT) return false
        val path = u.path ?: return false
        return path.startsWith(TRUSTED_PATH_PREFIX, ignoreCase = true)
    }

    /**
     * Joins a manifest-relative path onto the manifest baseUrl (or the pinned
     * base when the manifest leaves baseUrl blank) and returns null unless the
     * result is inside the trusted origin.
     */
    fun assetUrl(baseUrl: String, path: String?): String? {
        val trimmed = path?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed.takeIf { isTrustedUrl(it) }
        }
        val base = baseUrl.trim().ifBlank { PINNED_BASE }
        val joined = base.trimEnd('/') + "/" + trimmed.trimStart('/')
        return joined.takeIf { isTrustedUrl(it) }
    }

    /** Resolves [name] inside [dir] and refuses anything that escapes it. */
    fun childOf(dir: File, name: String): File {
        val root = dir.canonicalFile
        val child = File(root, name).canonicalFile
        if (child.parentFile != root) throw IOException("refusing to write outside ${root.path}")
        return child
    }

    /** True for a real sfnt: TrueType, OpenType (CFF) or a collection header. */
    fun looksLikeFont(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        fun b(i: Int): Int = bytes[i].toInt() and 0xFF
        val ttf = b(0) == 0x00 && b(1) == 0x01 && b(2) == 0x00 && b(3) == 0x00
        val otf = b(0) == 0x4F && b(1) == 0x54 && b(2) == 0x54 && b(3) == 0x4F
        val ttc = b(0) == 0x74 && b(1) == 0x74 && b(2) == 0x63 && b(3) == 0x66
        return ttf || otf || ttc
    }

    /** True for Ogg, MP3 with an ID3 tag, or a bare MPEG audio frame. */
    fun looksLikeAudio(bytes: ByteArray): Boolean {
        if (bytes.size < 64) return false
        fun b(i: Int): Int = bytes[i].toInt() and 0xFF
        val ogg = b(0) == 0x4F && b(1) == 0x67 && b(2) == 0x67 && b(3) == 0x53
        val id3 = b(0) == 0x49 && b(1) == 0x44 && b(2) == 0x33
        val mpeg = b(0) == 0xFF && (b(1) and 0xE0) == 0xE0
        return ogg || id3 || mpeg
    }
}
