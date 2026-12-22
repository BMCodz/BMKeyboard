/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.URL

/**
 * Checks GitHub releases for new versions and installs them.
 *
 * Install path (1.3.0+): Android's PackageInstaller session API instead of the old
 * ACTION_VIEW intent. That gives us a real result code, so a signature conflict
 * ("package conflicts with an existing package") is detected and handled with a
 * remove-and-reinstall flow instead of a dead-end error. On Android 12+ updates can
 * install silently once this app is the installer of record.
 */
object AppUpdateChecker {

    private const val TAG = "AppUpdateChecker"
    // v7.12: GitHub releases are not read any more. The one source is update.json in the owner's
    // own store repo (see [UpdateNotices]), which is also where the Store's origin is pinned, so
    // there is one place to edit and one host to trust.

    /** The debug build (separate app, ".debug"): it updates only from debug APKs. */
    fun isDebugBuild(context: Context): Boolean = context.packageName.endsWith(".debug")
    const val RELEASES_PAGE_URL = "https://github.com/BMCodz/BMKeyboard/releases"

    data class UpdateInfo(
        val hasUpdate: Boolean,
        val latestVersion: String,
        val releaseNotes: String,
        val apkDownloadUrl: String?,
        /** Size of the APK for this phone, in bytes (0 = unknown). */
        val apkSizeBytes: Long = 0,
        /** The exact URL this check asked for, token and all, for the diagnostic line. */
        val requestedUrl: String = "",
        /** The version text the body carried, before any comparison. */
        val bodyVersion: String = ""
    )

    /** Installed versionName, e.g. "1.3.0" (debug builds report the same name). */
    fun currentVersionName(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"
    } catch (e: Exception) {
        "0"
    }

    /** Tests: answers [check] instead of GitHub. */
    @Volatile var checkForTest: ((String) -> UpdateInfo)? = null

    fun check(
        currentVersion: String,
        onResult: (UpdateInfo) -> Unit,
        onError: (String) -> Unit,
        debug: Boolean = false
    ) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val info = checkForTest?.invoke(currentVersion) ?: checkBlocking(currentVersion, debug)
                withContext(Dispatchers.Main) { onResult(info) }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onError(e.message ?: "Failed to connect to update server")
                }
            }
        }
    }

    /**
     * Synchronous check; call from a background thread.
     *
     * v7.12: reads update.json from the owner's store repo and maps it onto [UpdateInfo], so every
     * caller that already existed (the Settings row, the background job) now follows his file
     * instead of a GitHub release feed. A link that ends in .apk becomes the download URL; any
     * other link is the page to open, and nothing is downloaded here.
     */
    @Throws(IOException::class)
    fun checkBlocking(currentVersion: String, debug: Boolean = false): UpdateInfo {
        // Three different things, reported three different ways: the file could not be read, the
        // file's version cannot be understood, or the file is older than (or the same as) this
        // build. The last one is the only one that may say "you are on the latest version"; the
        // first two are failures and say what was wrong, instead of quietly reading as 0.0.0.
        // The URL is built here so it can be reported with the result: if a check ever looks wrong
        // again, the address it actually asked for is in the alert, not something to guess at.
        val url = UpdateNotices.freshUrl()
        val notice = UpdateNotices.fetchBlocking(url)
            ?: throw IOException("update.json could not be read from $url")
        val latest = parseVersion(notice.version)
            ?: throw IOException("update.json at $url has a version that cannot be read: \"${notice.version}\"")
        val installed = parseVersion(currentVersion)
            ?: throw IOException("this build reports a version that cannot be read: \"$currentVersion\"")
        return UpdateInfo(
            hasUpdate = compareParts(latest, installed) > 0,
            latestVersion = notice.version,
            releaseNotes = notice.message,
            apkDownloadUrl = notice.url.takeIf { it.endsWith(".apk", ignoreCase = true) },
            apkSizeBytes = 0,
            requestedUrl = url,
            bodyVersion = notice.version
        )
    }

    /**
     * Debug builds: the newest release (test pre-releases included) that has a debug APK.
     * Releases without one are skipped; nothing found means no update.
     */
    fun parseDebugReleases(json: String, currentVersion: String): UpdateInfo {
        val arr = org.json.JSONArray(json)
        for (i in 0 until arr.length()) {
            val rel = arr.getJSONObject(i)
            if (rel.optBoolean("draft")) continue
            val info = parseRelease(rel.toString(), currentVersion, debug = true)
            if (info.apkDownloadUrl != null) return info
        }
        return UpdateInfo(hasUpdate = false, latestVersion = "v$currentVersion", releaseNotes = "", apkDownloadUrl = null, apkSizeBytes = 0L)
    }

    fun parseRelease(json: String, currentVersion: String, debug: Boolean = false): UpdateInfo {
        val obj = JSONObject(json)
        val tagName = obj.optString("tag_name", "").trim()
        val cleanTag = tagName.removePrefix("v").trim()
        val body = obj.optString("body", "").ifBlank { "Bug fixes and performance enhancements." }

        val list = ArrayList<Pair<String, String>>()
        val sizes = HashMap<String, Long>()
        val assets = obj.optJSONArray("assets")
        if (assets != null) for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            val url = asset.optString("browser_download_url", "").ifBlank { null } ?: continue
            list += asset.optString("name", "") to url
            sizes[url] = asset.optLong("size", 0L)
        }
        val picked = pickApk(list, android.os.Build.SUPPORTED_ABIS ?: emptyArray(), debug)
        return UpdateInfo(
            hasUpdate = compareVersions(cleanTag, currentVersion) > 0,
            latestVersion = if (tagName.isNotEmpty()) tagName else "v$cleanTag",
            releaseNotes = body,
            apkDownloadUrl = picked,
            apkSizeBytes = picked?.let { sizes[it] } ?: 0L
        )
    }

    /**
     * The APK for this phone: the release build for its CPU ("…-arm64.apk" / "…-armv7.apk"),
     * else a universal release APK, else any APK.
     */
    fun pickApk(assets: List<Pair<String, String>>, abis: Array<String>, debug: Boolean = false): String? {
        val all = assets.filter { it.first.endsWith(".apk", ignoreCase = true) }
        // A debug build installs only debug APKs and the normal app only normal ones (they're
        // different apps on the phone: the wrong one would install as a second keyboard).
        val apks = all.filter { it.first.contains("debug", ignoreCase = true) == debug }
        val release = apks
        val tag = when {
            abis.any { it == "arm64-v8a" } -> "arm64"
            abis.any { it.startsWith("armeabi") } -> "armv7"
            else -> null
        }
        val tagged = { n: String -> n.contains("arm64", true) || n.contains("armv7", true) }
        return (tag?.let { t -> release.firstOrNull { it.first.contains(t, ignoreCase = true) } }
            ?: release.firstOrNull { !tagged(it.first) }
            ?: release.firstOrNull { it.first.contains("armv7", true) && tag == null }
            ?: apks.firstOrNull())?.second
    }

    // The download-and-install path (PackageInstaller, MediaStore, signature checks) was
    // removed: nothing installs an APK from inside the app any more. An update is a link the
    // owner puts in update.json, and the tap opens it, so Android's own installer does the
    // rest with the user's confirmation (v7.6 rule, kept).

    fun openInBrowser(context: Context, url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open browser", e)
        }
    }

    fun compareVersions(v1: String, v2: String): Int =
        compareParts(parseVersion(v1) ?: emptyList(), parseVersion(v2) ?: emptyList())

    /** The numbers in a version string, or null when there are none to read. */
    fun parseVersion(raw: String): List<Int>? {
        // "2.0.0" -> [2,0,0]; "v2.0.0" -> [2,0,0]; "1.6.3-beta" -> [1,6,3]; "2" -> [2].
        // A string with no leading number ("beta", "latest", "version two") is null, not 0.0.0:
        // reading it as zero is what turns a newer file into "you are on the latest version".
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").trim()
        if (cleaned.isEmpty() || !cleaned[0].isDigit()) return null
        val parts = ArrayList<Int>(3)
        for (segment in cleaned.split('.')) {
            val digits = segment.takeWhile { it.isDigit() }
            if (digits.isEmpty()) break          // a suffix ("-beta", " (build 5)") ends the numbers
            parts += digits.toIntOrNull() ?: break
        }
        return parts.ifEmpty { null }
    }

    /** Compares two already-parsed versions: negative when [a] is older, positive when newer. */
    private fun compareParts(a: List<Int>, b: List<Int>): Int {
        val length = maxOf(a.size, b.size)
        for (i in 0 until length) {
            val n1 = a.getOrElse(i) { 0 }
            val n2 = b.getOrElse(i) { 0 }
            if (n1 != n2) return n1.compareTo(n2)
        }
        return 0
    }
}
