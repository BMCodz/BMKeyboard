/*
 * BM Keyboard
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 *
 * A snapshot the keyboard process leaves behind for the Settings process.
 *
 * Settings and the keyboard can run in different processes, so a diagnostics page that asks the
 * engine directly sees an empty engine there while the keyboard has a full one. Each process writes
 * a tiny status file instead, and the page reads those. Every write is best-effort: nothing here may
 * ever throw on the typing path (v7.49).
 */

package com.bmcodz.keyboard.settings

import android.content.Context
import java.io.File

object KeyboardStatus {
    private const val IME_FILE = "bmk_status_ime.txt"
    private const val SPELL_FILE = "bmk_status_spell.txt"
    private const val KEEP = 20

    private val recentSuggestions = java.util.ArrayDeque<String>()
    private val recentChecks = java.util.ArrayDeque<String>()

    /** What the keyboard was last asked to suggest, in memory only until the next snapshot. */
    fun noteSuggestion(word: String, candidates: Int, shortcut: String?, center: String) {
        synchronized(recentSuggestions) {
            recentSuggestions.addLast(
                word.take(24) + "  →  " + candidates + " candidate(s)" +
                    (if (shortcut != null) ", shortcut=" + shortcut.take(24) else "") +
                    (if (center.isNotBlank()) ", centre=" + center.take(24) else "")
            )
            while (recentSuggestions.size > KEEP) recentSuggestions.removeFirst()
        }
    }

    fun suggestions(): List<String> = synchronized(recentSuggestions) { recentSuggestions.toList() }

    /** What the spell checker was last asked about, and what it answered. */
    fun noteSpellCheck(word: String, flagged: Boolean) {
        synchronized(recentChecks) {
            recentChecks.addLast(word.take(24) + "  →  " + if (flagged) "looks like typo" else "in dictionary")
            while (recentChecks.size > KEEP) recentChecks.removeFirst()
        }
    }

    fun spellChecks(): List<String> = synchronized(recentChecks) { recentChecks.toList() }

    fun writeIme(context: Context, body: String) = write(context, IME_FILE, body)

    fun writeSpell(context: Context, body: String) = write(context, SPELL_FILE, body)

    fun readIme(context: Context): String? = read(context, IME_FILE)

    fun readSpell(context: Context): String? = read(context, SPELL_FILE)

    private fun write(context: Context, name: String, body: String) {
        try {
            File(context.filesDir, name).writeText(body)
        } catch (_: Throwable) {
            // A status file that cannot be written is never worth a crash on the typing path.
        }
    }

    private fun read(context: Context, name: String): String? = try {
        val f = File(context.filesDir, name)
        if (f.isFile) f.readText() else null
    } catch (_: Throwable) { null }

    /**
     * The spell checker Android has selected. The key is SELECTED_SPELL_CHECKER — AOSP's
     * TextServicesManagerService reads exactly that one plus SPELL_CHECKER_ENABLED, and a plain
     * "spell_checker" key does not exist (v7.51).
     */
    fun selectedSpellCheckerId(context: Context): String? = try {
        android.provider.Settings.Secure.getString(
            context.contentResolver,
            "selected_spell_checker",
        )
    } catch (_: Throwable) { null }

    /** The id Android has selected, exactly as the system stores it. */
    fun selectedSpellChecker(context: Context): String {
        val id = selectedSpellCheckerId(context) ?: return "not readable from here"
        return if (id.isBlank()) "none selected" else id
    }

    fun spellCheckerEnabled(context: Context): String = try {
        val v = android.provider.Settings.Secure.getInt(
            context.contentResolver,
            "spell_checker_enabled",
            -1,
        )
        when (v) { 1 -> "1 (on)"; 0 -> "0 (off)"; else -> "not set" }
    } catch (_: Throwable) { "unknown" }

    /** The component Android would name for our own checker. */
    fun ourComponent(context: Context): String = try {
        android.content.ComponentName(context, com.bmcodz.keyboard.spell.BMKSpellCheckerService::class.java)
            .flattenToShortString()
    } catch (_: Throwable) { "unknown" }

    fun isOurs(context: Context): Boolean {
        val id = selectedSpellCheckerId(context) ?: return false
        if (id.isBlank()) return false
        return id == ourComponent(context) || id.contains(context.packageName)
    }

    fun stamp(): String = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date())
}
