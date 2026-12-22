/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.store

import android.content.Context
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * The store's catalog on disk: the manifest and every entry descriptor (themes,
 * stickers, fonts, sounds). Not the packs themselves: a font or a sound pack
 * still downloads only when Get is tapped.
 *
 * Why this exists: opening the Store fetched the manifest plus about sixty small
 * JSON descriptors every time, so leaving the Store and coming back was slow and
 * a phone with no connection got an error instead of the catalog. Now the stored
 * copy is used while it is younger than [TTL_MS], a failed fetch falls back to
 * the stored copy, and the header's Refresh asks the network on purpose.
 *
 * One file per URL under filesDir/bmkCatalog, named from the URL's SHA-1, so a
 * URL can never choose a path. A body is written to a temporary file and renamed
 * into place, so an interrupted write cannot leave half a JSON file behind.
 */
internal object BMKStoreCache {

    private const val DIR = "bmkCatalog"

    /** How long a stored copy is used before the network is asked again. */
    const val TTL_MS = 6L * 60L * 60L * 1000L

    private fun bmkDir(context: Context): File = File(context.filesDir, DIR)

    private fun bmkFileFor(context: Context, url: String): File {
        val digest = MessageDigest.getInstance("SHA-1").digest(url.toByteArray(Charsets.UTF_8))
        val name = StringBuilder(digest.size * 2)
        for (b in digest) name.append("%02x".format(b.toInt() and 0xFF))
        return File(bmkDir(context), name.toString() + ".txt")
    }

    /** Age of the stored copy in ms, or -1 when there is none. */
    fun bmkAgeMs(context: Context, url: String): Long {
        val f = bmkFileFor(context, url)
        if (!f.isFile || f.length() <= 0L) return -1L
        return (System.currentTimeMillis() - f.lastModified()).coerceAtLeast(0L)
    }

    fun bmkRead(context: Context, url: String): String? = runCatching {
        bmkFileFor(context, url).takeIf { it.isFile && it.length() > 0L }?.readText()
    }.getOrNull()

    fun bmkWrite(context: Context, url: String, body: String) {
        runCatching {
            val dir = bmkDir(context).apply { mkdirs() }
            val tmp = File(dir, "tmp-" + System.nanoTime() + ".txt")
            tmp.writeText(body)
            val target = bmkFileFor(context, url)
            var moved = tmp.renameTo(target)
            if (!moved) {
                target.delete()
                moved = tmp.renameTo(target)
            }
            if (moved) target.setLastModified(System.currentTimeMillis()) else tmp.delete()
        }
    }

    /**
     * A descriptor body: the stored copy while it is fresh, otherwise a fresh
     * one. [force] skips the stored copy (the Refresh button). Every download
     * keeps the origin pin and the byte cap it had before; this only decides
     * whether the network is asked at all.
     */
    fun bmkText(
        context: Context,
        url: String,
        force: Boolean = false,
        maxBytes: Long = BMKStoreGuard.MAX_JSON_BYTES,
    ): String {
        val age = bmkAgeMs(context, url)
        if (!force && age >= 0L && age < TTL_MS) bmkRead(context, url)?.let { return it }
        return try {
            val body = BMKStoreHttp.text(url, maxBytes)
            bmkWrite(context, url, body)
            body
        } catch (e: IOException) {
            // No connection, or a download the guard refused: an old catalog beats
            // an empty screen, so the stored copy is used and the error dropped.
            bmkRead(context, url) ?: throw e
        }
    }

    /**
     * The manifest and the theme descriptors, fetched the way the store has
     * always fetched them (BMKThemeRepository.bmkHttpGet, redirects followed).
     * Same cache, same rules.
     */
    fun bmkRedirectText(context: Context, url: String, force: Boolean = false): String {
        val age = bmkAgeMs(context, url)
        if (!force && age >= 0L && age < TTL_MS) bmkRead(context, url)?.let { return it }
        return try {
            val body = BMKThemeRepository.bmkHttpGet(url)
            bmkWrite(context, url, body)
            body
        } catch (e: IOException) {
            bmkRead(context, url) ?: throw e
        }
    }
}
