package org.iosclone.keyboard.settings

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * A "What's New" announcement shown in a carousel at the top of the main Settings page.
 * The list lives in the bm-keyboard-store repo at whatsnew.json.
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

const val URL = "https://raw.githubusercontent.com/BMCodz/bm-keyboard-store/main/whatsnew.json"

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

private const val PREFS = "bm_whatsnew"

/** Cached items, or null when nothing was saved yet. */
fun cached(context: Context): List<BMKWhatsNewItem>? {
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val raw = prefs.getString("items", null) ?: return null
    return try { parseItems(raw) } catch (_: Throwable) { null }
}

fun save(context: Context, items: List<BMKWhatsNewItem>) {
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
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
    prefs.edit().putString("items", arr.toString()).putLong("fetchedAt", System.currentTimeMillis()).apply()
}

/** Ids the user dismissed. */
fun dismissedIds(context: Context): Set<String> {
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val raw = prefs.getString("dismissed", null) ?: return emptySet()
    return try {
        val arr = JSONArray(raw)
        val out = HashSet<String>()
        for (i in 0 until arr.length()) out.add(arr.getString(i))
        out
    } catch (_: Throwable) { emptySet() }
}

fun dismiss(context: Context, id: String) {
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val ids = dismissedIds(context).toMutableSet()
    ids.add(id)
    val arr = JSONArray()
    ids.forEach { arr.put(it) }
    prefs.edit().putString("dismissed", arr.toString()).apply()
}

/** Downloads an announcement image (HttpURLConnection → BitmapFactory). Null on any error. */
fun fetchBitmap(url: String): android.graphics.Bitmap? {
    return try {
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        val stream = conn.inputStream
        android.graphics.BitmapFactory.decodeStream(stream)
    } catch (_: Throwable) {
        null
    }
}
