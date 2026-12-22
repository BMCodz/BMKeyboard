/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * A "What's New" announcement shown in a carousel at the top of the main Settings page.
 * The list lives in the store folder of the app's own repository: store/whatsnew.json.
 */
data class BMKWhatsNewItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val imageUrl: String? = null,
    val actionUrl: String? = null,
    val actionLabel: String = "Open",
    val date: String = "",
    val dismissible: Boolean = true,
    val actionType: String = "url",
    val actionTarget: String = "",
)

const val URL = "https://raw.githubusercontent.com/BMCodz/BMKeyboard/main/store/whatsnew.json"

/** Downloads the announcements (list of [BMKWhatsNewItem]). Empty list on any error. */
fun fetch(url: String = URL): List<BMKWhatsNewItem> {
    return try {
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        if (conn.responseCode != 200) return emptyList()
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        parseItems(text)
    } catch (_: Throwable) {
        emptyList()
    }
}

/** Parses both a top-level array or {"items": [...]} from the downloaded JSON. */
fun parseItems(text: String): List<BMKWhatsNewItem> {
    return try {
        val t = text.trim()
        if (t.startsWith("[")) {
            val arr = JSONArray(t)
            (0 until arr.length()).map { i -> itemFrom(arr.getJSONObject(i)) }
        } else {
            val obj = JSONObject(t)
            val arr = obj.optJSONArray("items") ?: return emptyList()
            (0 until arr.length()).map { i -> itemFrom(arr.getJSONObject(i)) }
        }
    } catch (_: Throwable) {
        emptyList()
    }
}

private fun itemFrom(o: JSONObject): BMKWhatsNewItem {
    return BMKWhatsNewItem(
        id = o.optString("id", ""),
        title = o.optString("title", ""),
        subtitle = o.optString("subtitle", ""),
        imageUrl = if (o.has("imageUrl")) o.optString("imageUrl") else null,
        actionUrl = if (o.has("actionUrl")) o.optString("actionUrl") else null,
        actionLabel = if (o.has("actionLabel")) o.optString("actionLabel") else "Open",
        date = o.optString("date", ""),
        dismissible = if (o.has("dismissible")) o.optBoolean("dismissible", true) else true,
        actionType = o.optString("actionType", "url"),
        actionTarget = o.optString("actionTarget", "")
    )
}

/** The announcements cache, in one place: the carousel and the fetch bookkeeping both read it. */
const val WHATS_NEW_PREFS = "bm_whatsnew"

/** When the announcements were last downloaded (epoch millis, 0 = never). */
const val WHATS_NEW_FETCHED_AT = "fetchedAt"

/** Cached items, or null when nothing was saved yet. */
fun cached(context: Context): List<BMKWhatsNewItem>? {
    val prefs = context.getSharedPreferences(WHATS_NEW_PREFS, Context.MODE_PRIVATE)
    val raw = prefs.getString("items", null) ?: return null
    return try { parseItems(raw) } catch (_: Throwable) { null }
}

fun save(context: Context, items: List<BMKWhatsNewItem>) {
    val prefs = context.getSharedPreferences(WHATS_NEW_PREFS, Context.MODE_PRIVATE)
    val arr = JSONArray()
    for (i in items) {
        val o = JSONObject()
        o.put("id", i.id)
        o.put("title", i.title)
        o.put("subtitle", i.subtitle)
        if (i.imageUrl != null) o.put("imageUrl", i.imageUrl) else o.remove("imageUrl")
        if (i.actionUrl != null) o.put("actionUrl", i.actionUrl) else o.remove("actionUrl")
        o.put("actionLabel", i.actionLabel)
        o.put("actionType", i.actionType)
        o.put("actionTarget", i.actionTarget)
        o.put("date", i.date)
        o.put("dismissible", i.dismissible)
        arr.put(o)
    }
    prefs.edit().putString("items", arr.toString()).putLong(WHATS_NEW_FETCHED_AT, System.currentTimeMillis()).apply()
}

/** Ids the user dismissed. */
fun dismissedIds(context: Context): Set<String> {
    val prefs = context.getSharedPreferences(WHATS_NEW_PREFS, Context.MODE_PRIVATE)
    val raw = prefs.getString("dismissed", null) ?: return emptySet()
    return try {
        val arr = JSONArray(raw)
        val out = HashSet<String>()
        for (i in 0 until arr.length()) out.add(arr.getString(i))
        out
    } catch (_: Throwable) { emptySet() }
}

fun dismiss(context: Context, id: String) {
    val prefs = context.getSharedPreferences(WHATS_NEW_PREFS, Context.MODE_PRIVATE)
    val ids = dismissedIds(context).toMutableSet()
    ids.add(id)
    val arr = JSONArray()
    ids.forEach { arr.put(it) }
    prefs.edit().putString("dismissed", arr.toString()).apply()
}

/** Downloads an announcement image (HttpURLConnection → BitmapFactory). Null on any error. */
/**
 * Announcement pictures, decoded to the width they are drawn at and kept in memory.
 *
 * It used to decode whatever the server sent: a 1080x1920 JPEG is 8 MB of ARGB_8888 for a strip
 * 100 dp tall, and nothing was cached, so a card that scrolled out and back downloaded and
 * decoded it again. The picture is now sampled to [reqWidth] and cached by URL and size (v7.20).
 */
private val whatsNewBitmaps = object : android.util.LruCache<String, android.graphics.Bitmap>(8 * 1024 * 1024) {
    override fun sizeOf(key: String, value: android.graphics.Bitmap): Int = value.byteCount
}

fun fetchBitmap(url: String, reqWidth: Int = 0): android.graphics.Bitmap? {
    val cacheKey = if (reqWidth > 0) "$url@$reqWidth" else url
    whatsNewBitmaps.get(cacheKey)?.let { return it }
    return try {
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        // The bytes are read once, so the header can be measured before the pixels are decoded.
        val bytes = conn.inputStream.use { it.readBytes() }
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val options = android.graphics.BitmapFactory.Options().apply {
            inSampleSize = if (reqWidth > 0 && bounds.outWidth > reqWidth) {
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= reqWidth) sample *= 2
                sample
            } else 1
            inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
        }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.also {
            whatsNewBitmaps.put(cacheKey, it)
        }
    } catch (_: Throwable) {
        null
    }
}
