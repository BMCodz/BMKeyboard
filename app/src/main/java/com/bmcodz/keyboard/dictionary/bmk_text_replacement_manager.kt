/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.dictionary

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/**
 * iOS-style text replacement shortcuts ("omw" → "On my way!"), checked and expanded when a word
 * ends on space or punctuation.
 *
 * Three layers, in this order (v7.35):
 *  1. the shortcuts the app ships with, [DEFAULT_SHORTCUTS] — seeded on read, never written out;
 *  2. the ones the user added or edited, which are stored and applied over the built-ins;
 *  3. the ones the user deleted, remembered in `removed_defaults` so a built-in stays gone.
 *
 * The merged map is built once per load, so a lookup costs a map read on the keystroke path.
 */
class TextReplacementManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("bmk_text_replacements", Context.MODE_PRIVATE)

    /** Everything live right now: built-ins that were not deleted, plus the user's own. */
    private val userShortcuts = mutableMapOf<String, String>()

    /**
     * Only what the user changed — their own shortcuts, and any built-in whose phrase they edited.
     * This is what is written to storage. A built-in never lands here, which is what lets deleting
     * one be remembered instead of being undone by the next save.
     */
    private val ownShortcuts = mutableMapOf<String, String>()

    /**
     * Whether shortcuts expand at all. On by default, which is how the feature has always
     * behaved; the keyboard reads this before it replaces anything, so flipping it in Settings
     * takes effect on the next word, in every process, with no reload (v7.34).
     */
    var enabled: Boolean
        get() = prefs.getBoolean("enabled", true)
        set(value) {
            prefs.edit().putBoolean("enabled", value).apply()
        }

    /** Picks up edits made in Settings while the keyboard process is running. */
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> loadShortcuts() }

    init {
        loadShortcuts()
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    private fun loadShortcuts() {
        userShortcuts.clear()
        ownShortcuts.clear()
        val removed = prefs.getStringSet("removed_defaults", emptySet()) ?: emptySet()
        userShortcuts.putAll(DEFAULT_SHORTCUTS.filterKeys { it !in removed })

        val jsonStr = prefs.getString("shortcuts_json", null)
        if (jsonStr != null) {
            try {
                val json = JSONObject(jsonStr)
                for (key in json.keys()) {
                    val phrase = json.getString(key)
                    ownShortcuts[key] = phrase
                    // Applied last: an edited phrase wins over the built-in one.
                    userShortcuts[key] = phrase
                }
            } catch (_: Exception) {
                // A broken file must not take the built-ins down with it.
            }
        }
    }

    private fun saveShortcuts() {
        try {
            val json = JSONObject()
            for ((k, v) in ownShortcuts) json.put(k, v)
            prefs.edit().putString("shortcuts_json", json.toString()).apply()
        } catch (_: Exception) {
            // Ignore
        }
    }

    /**
     * Checks if a word is an active shortcut. Returns replacement text or null.
     *
     * The lookup lower-cases, which is what makes "OMW" work. Arabic has no case, so an Arabic
     * shortcut typed on the Arabic layout goes through unchanged (v7.35).
     */
    fun getReplacement(shortcut: String): String? {
        val lower = shortcut.trim().lowercase()
        return userShortcuts[lower]
    }

    fun getAllShortcuts(): Map<String, String> = userShortcuts.toMap()

    /** How many built-ins the user has deleted, for the Restore row. */
    fun missingDefaultCount(): Int {
        val removed = prefs.getStringSet("removed_defaults", emptySet()) ?: emptySet()
        return removed.count { it in DEFAULT_SHORTCUTS }
    }

    fun addOrUpdateShortcut(shortcut: String, phrase: String) {
        val s = shortcut.trim().lowercase()
        val p = phrase.trim()
        if (s.isEmpty() || p.isEmpty()) return
        userShortcuts[s] = p
        ownShortcuts[s] = p
        // Adding back something that was deleted means it is no longer deleted.
        val removed = prefs.getStringSet("removed_defaults", emptySet()) ?: emptySet()
        if (s in removed) prefs.edit().putStringSet("removed_defaults", removed - s).apply()
        saveShortcuts()
    }

    fun deleteShortcut(shortcut: String) {
        val s = shortcut.trim().lowercase()
        userShortcuts.remove(s)
        ownShortcuts.remove(s)
        if (s in DEFAULT_SHORTCUTS) {
            val removed = (prefs.getStringSet("removed_defaults", emptySet()) ?: emptySet()) + s
            prefs.edit().putStringSet("removed_defaults", removed).apply()
        }
        saveShortcuts()
    }

    /** What an import did, so the page can say it out loud instead of guessing (v7.36). */
    data class ImportResult(val added: Int, val updated: Int, val skipped: Int)

    /**
     * Imports the shape the published packs use: `shortcut<TAB>phrase`, one pair per line. A single
     * comma or a single `=` is accepted as the separator too, blank lines and `#` comments are
     * skipped, and a line that is not exactly two non-empty parts is counted as skipped rather than
     * guessed at.
     *
     * Everything is parsed in memory and written once at the end, so a 5,000-line file costs one
     * write and one reload, not five thousand (v7.36).
     */
    /**
     * One line as a pair, or null when it is not exactly two non-empty parts. The same rule the
     * import uses, so the count shown before importing is the count that actually lands (v7.38).
     */
    fun parsePair(raw: String): Pair<String, String>? {
        val line = raw.trim().removePrefix("\uFEFF")
        if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) return null
        val cut = when {
            line.indexOf('\t') >= 0 -> line.indexOf('\t')
            line.count { it == ',' } == 1 -> line.indexOf(',')
            line.count { it == '=' } == 1 -> line.indexOf('=')
            else -> -1
        }
        if (cut <= 0) return null
        val key = line.substring(0, cut).trim().lowercase()
        val phrase = line.substring(cut + 1).replace('\t', ' ').trim()
        if (key.isEmpty() || phrase.isEmpty()) return null
        return key to phrase
    }

    /** How many of these lines would actually import, for the question asked before importing. */
    fun countPairs(lines: List<String>): Int = lines.count { parsePair(it) != null }

    fun importPairs(lines: List<String>, onProgress: (Int, Int) -> Unit = { _, _ -> }): ImportResult {
        var added = 0
        var updated = 0
        var skipped = 0
        var index = 0
        for (raw in lines) {
            index++
            if (index % 50 == 0) onProgress(index, lines.size)
            val pair = parsePair(raw)
            if (pair == null) {
                // Blank lines and comments are not "skipped", they are simply not pairs.
                val line = raw.trim()
                if (line.isNotEmpty() && !line.startsWith("#") && !line.startsWith("//")) skipped++
                continue
            }
            val key = pair.first
            val phrase = pair.second
            val existed = userShortcuts.containsKey(key)
            userShortcuts[key] = phrase
            ownShortcuts[key] = phrase
            if (existed) updated++ else added++
        }
        if (added + updated > 0) saveShortcuts()
        onProgress(lines.size, lines.size)
        return ImportResult(added, updated, skipped)
    }

    /**
     * Every shortcut as `shortcut<TAB>phrase` lines — the same shape [importPairs] reads, so a list
     * can move between phones unchanged. Tabs and newlines inside a phrase become spaces, since they
     * would break the format.
     */
    fun exportText(onProgress: (Int, Int) -> Unit = { _, _ -> }): String {
        val entries = userShortcuts.entries.toList()
        val out = StringBuilder()
        entries.forEachIndexed { i, e ->
            out.append(e.key)
            out.append('\t')
            out.append(e.value.replace('\t', ' ').replace('\n', ' ').replace('\r', ' '))
            out.append('\n')
            if ((i + 1) % 200 == 0) onProgress(i + 1, entries.size)
        }
        onProgress(entries.size, entries.size)
        return out.toString()
    }

    /** Removes the given shortcuts in one write: the selection mode's Delete (v7.37). */
    fun deleteMany(keys: Collection<String>) {
        if (keys.isEmpty()) return
        val removed = (prefs.getStringSet("removed_defaults", emptySet()) ?: emptySet()).toMutableSet()
        for (raw in keys) {
            val s = raw.trim().lowercase()
            userShortcuts.remove(s)
            ownShortcuts.remove(s)
            if (s in DEFAULT_SHORTCUTS) removed.add(s)
        }
        prefs.edit().putStringSet("removed_defaults", removed).apply()
        saveShortcuts()
        loadShortcuts()
    }

    /**
     * Deletes every shortcut, built-ins included — which is why Restore Built-in Shortcuts can bring
     * the shipped ones back afterwards. One write, one reload (v7.37).
     */
    fun deleteAll(onProgress: (Int, Int) -> Unit = { _, _ -> }): Int {
        val keys = userShortcuts.keys.toList()
        keys.forEachIndexed { i, _ -> if ((i + 1) % 200 == 0) onProgress(i + 1, keys.size) }
        ownShortcuts.clear()
        val removed = (prefs.getStringSet("removed_defaults", emptySet()) ?: emptySet()) + DEFAULT_SHORTCUTS.keys
        prefs.edit().putStringSet("removed_defaults", removed).apply()
        saveShortcuts()
        loadShortcuts()
        onProgress(keys.size, keys.size)
        return keys.size
    }

    /**
     * Puts back every built-in the user deleted. Returns how many came back. Their own shortcuts and
     * their edited phrases are untouched — only the deletion record is cleared.
     */
    fun restoreDefaults(): Int {
        val removed = prefs.getStringSet("removed_defaults", emptySet()) ?: emptySet()
        val back = removed.count { it in DEFAULT_SHORTCUTS }
        if (back > 0) prefs.edit().putStringSet("removed_defaults", emptySet<String>()).apply()
        loadShortcuts()
        return back
    }
}
