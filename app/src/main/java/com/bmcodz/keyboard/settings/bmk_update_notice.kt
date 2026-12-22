/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.bmcodz.keyboard.store.BMKStoreGuard
import com.bmcodz.keyboard.store.BMKStoreHttp
import org.json.JSONObject
import java.io.IOException

/**
 * The update notice (v7.12): one small JSON in the owner's own repo, edited by hand.
 *
 *     {
 *       "version": "1.4.0",
 *       "title": "Update available",          (optional)
 *       "message": "Fixes the sticker import.",
 *       "url": "https://…",                   (a page, or a direct .apk link)
 *       "mandatory": false
 *     }
 *
 * Where it lives: [url] is [BMKStoreGuard.PINNED_BASE] plus `update.json`, so the base URL is
 * that one constant (the same one the Store downloads from). Moving to another server is that
 * constant and the origin pin beside it, and nothing else in the app changes.
 *
 * The notice never installs anything: it says there is an update and opens the link the owner
 * put in it. If that link is an APK, Android asks before installing, which is the v7.6 rule.
 */
data class UpdateNotice(
    val version: String,
    val title: String,
    val message: String,
    val url: String,
    val mandatory: Boolean,
)

object UpdateNotices {

    const val FILE = "update.json"

    /** The address of the feed: one constant, the same origin the Store uses. */
    fun url(): String = BMKStoreGuard.PINNED_BASE + "/" + FILE

    /**
     * The same address with a per-read token.
     *
     * raw.githubusercontent.com is served through a CDN that keeps a copy for a few minutes, so a
     * body the owner changed a minute ago can still come back no matter what the request asks for.
     * A distinct query on every read cannot be answered from that copy: the URL the CDN has never
     * seen is a URL it has to fetch. The token changes the query only, never the path the origin
     * pin checks, so the guard still accepts it.
     */
    fun freshUrl(): String = url() + "?t=" + System.currentTimeMillis()

    /** Reads the feed. Null when the JSON is not one, never throws on a shape it does not know. */
    fun parse(text: String): UpdateNotice? = runCatching {
        val o = JSONObject(text.trim())
        val version = o.optString("version").trim()
        if (version.isEmpty()) null else UpdateNotice(
            version = version,
            title = o.optString("title").trim().ifEmpty { "Update available" },
            message = o.optString("message").trim(),
            url = o.optString("url").trim(),
            mandatory = o.optBoolean("mandatory", false)
        )
    }.getOrNull()

    /** The notice as the file's own JSON, so a rotation can keep the card up without disk. */
    fun toJson(notice: UpdateNotice): String = JSONObject().apply {
        put("version", notice.version)
        put("title", notice.title)
        put("message", notice.message)
        put("url", notice.url)
        put("mandatory", notice.mandatory)
    }.toString()

    @Throws(IOException::class)
    fun fetchBlocking(url: String = freshUrl()): UpdateNotice? =
        parse(BMKStoreHttp.text(url, noCache = true))

    /**
     * The file, read fresh every time. One stored copy covers the case where the read fails.
     *
     * A read that succeeds is the only thing that decides, and it also replaces the stored copy: so
     * there is exactly one, it is overwritten every time and cannot pile up, and nothing the owner
     * has changed since can stick - the sticking came from a copy that was shown without ever being
     * replaced. Only when the read itself fails (no connection, DNS, timeout) is the stored copy
     * shown instead of nothing, and even then it is shown, never allowed to outrank a fresh answer.
     */
    suspend fun fetch(context: Context, currentVersion: String): UpdateNotice? = withContext(Dispatchers.IO) {
        val prefs = KeyboardPreferences(context)
        val read = runCatching { BMKStoreHttp.text(freshUrl(), noCache = true) }
        val text = read.getOrNull()
        if (text == null) {
            // "The file is gone" is an answer, not a failure: no stored copy may outlive it, or a
            // deleted update.json would leave a card behind for good. Offline, DNS and timeouts are
            // the real failures, and there the last notice that was read is better than nothing.
            val reason = read.exceptionOrNull()?.message.orEmpty()
            if (reason.startsWith("HTTP 404") || reason.startsWith("HTTP 410")) {
                prefs.updateNoticeLastGood = ""
                return@withContext null
            }
            val stored = prefs.updateNoticeLastGood
            if (stored.isBlank()) return@withContext null
            val notice = parse(stored) ?: return@withContext null
            return@withContext if (AppUpdateChecker.compareVersions(notice.version, currentVersion) > 0) notice else null
        }
        // The read worked, so this is the answer - even when it says nothing is newer. A body that
        // is not a notice is not stored either, so a broken file cannot overwrite a good copy.
        val notice = parse(text) ?: return@withContext null
        prefs.updateNoticeLastGood = toJson(notice)
        if (AppUpdateChecker.compareVersions(notice.version, currentVersion) > 0) notice else null
    }
}
