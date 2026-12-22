/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.spell

import android.service.textservice.SpellCheckerService
import android.view.textservice.SentenceSuggestionsInfo
import android.view.textservice.SuggestionsInfo
import android.view.textservice.TextInfo
import com.bmcodz.keyboard.dictionary.DictionaryEngine

/**
 * System spell checker (Settings › Spell checker): apps underline misspelled words in
 * red and offer the keyboard's own fixes, like iOS. Uses the same dictionary as the
 * keyboard (shared in memory, never a second copy).
 */
class BMKSpellCheckerService : SpellCheckerService() {
    override fun createSession(): Session = BMKSession()

    private inner class BMKSession : Session() {
        private var own: DictionaryEngine? = null
        private var wanted = com.bmcodz.keyboard.layout.LanguageLayout.QWERTY
        private var enabled = true

        override fun onClose() { own = null }

        override fun onCreate() {
            // The language the app asks for (its text's locale), not the keyboard's current one.
            // A non-Latin locale used to be forced onto English, so every Arabic word was checked
            // against the English dictionary and underlined (v7.45).
            wanted = try {
                com.bmcodz.keyboard.layout.LanguageLayout.fromLocale(locale ?: "en")
            } catch (_: Throwable) { com.bmcodz.keyboard.layout.LanguageLayout.QWERTY }
            enabled = try {
                com.bmcodz.keyboard.settings.KeyboardPreferences(this@BMKSpellCheckerService).spellCheckEnabled
            } catch (_: Throwable) { true }
        }

        /**
         * The keyboard's dictionary when it is on the same language (no second copy in
         * memory); otherwise one of our own for this language. Waits (on this background
         * thread) for it to load: answering "correct" while loading would be remembered by
         * the app, and those typos would never be underlined.
         */
        private val engine: DictionaryEngine get() {
            val shared = DictionaryEngine.shared(this@BMKSpellCheckerService)
            val e = if (shared.currentLanguage == wanted) shared
                else own ?: DictionaryEngine(this@BMKSpellCheckerService).also { it.setLanguage(wanted); own = it }
            val until = System.currentTimeMillis() + loadWaitMs
            // Wait only while it is actually reading. A dictionary that is not there is a finished
            // answer, and waiting the whole timeout for it made every check slow (v7.45).
            while (!e.isReady && e.isLoading(wanted) && System.currentTimeMillis() < until) Thread.sleep(25)
            return e
        }

        override fun onGetSuggestions(textInfo: TextInfo?, suggestionsLimit: Int): SuggestionsInfo =
            check(textInfo?.text.orEmpty(), suggestionsLimit, textInfo?.cookie ?: 0, textInfo?.sequence ?: 0)

        override fun onGetSentenceSuggestionsMultiple(textInfos: Array<out TextInfo>?, suggestionsLimit: Int): Array<SentenceSuggestionsInfo> =
            (textInfos ?: emptyArray()).map { ti ->
                val text = ti.text.orEmpty()
                val infos = ArrayList<SuggestionsInfo>(); val offsets = ArrayList<Int>(); val lengths = ArrayList<Int>()
                for (m in WORD.findAll(text)) {
                    infos += check(m.value, suggestionsLimit, ti.cookie, ti.sequence); offsets += m.range.first; lengths += m.value.length
                }
                SentenceSuggestionsInfo(infos.toTypedArray(), offsets.toIntArray(), lengths.toIntArray())
            }.toTypedArray()

        /** The writing system of a word, so a word can be matched to the dictionary checking it. */
        private fun scriptOfWord(w: String): String = when {
            w.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' || it in '\uFB50'..'\uFDFF' || it in '\uFE70'..'\uFEFF' } -> "arabic"
            w.any { it in '\u0400'..'\u04FF' } -> "cyrillic"
            w.any { it in '\u0590'..'\u05FF' } -> "hebrew"
            w.any { it in '\u0900'..'\u097F' } -> "devanagari"
            w.any { it in '\u0E00'..'\u0E7F' } -> "thai"
            w.any { it in '\u3040'..'\u30FF' } -> "kana"
            w.any { it in '\uAC00'..'\uD7AF' } -> "hangul"
            w.any { it in '\u4E00'..'\u9FFF' } -> "han"
            else -> "latin"
        }

        private fun scriptOfLanguage(l: com.bmcodz.keyboard.layout.LanguageLayout): String = when (l) {
            com.bmcodz.keyboard.layout.LanguageLayout.ARABIC -> "arabic"
            com.bmcodz.keyboard.layout.LanguageLayout.CYRILLIC,
            com.bmcodz.keyboard.layout.LanguageLayout.UKRAINIAN -> "cyrillic"
            com.bmcodz.keyboard.layout.LanguageLayout.HINDI -> "devanagari"
            com.bmcodz.keyboard.layout.LanguageLayout.THAI -> "thai"
            com.bmcodz.keyboard.layout.LanguageLayout.CHINESE_PINYIN -> "han"
            com.bmcodz.keyboard.layout.LanguageLayout.JAPANESE -> "kana"
            com.bmcodz.keyboard.layout.LanguageLayout.KOREAN -> "hangul"
            else -> "latin"
        }

        /** Notes the answer and leaves a snapshot for the diagnostics page, then answers. */
        fun check(word: String, limit: Int, cookie: Int, seq: Int): SuggestionsInfo {
            val answer = checkNow(word, limit, cookie, seq)
            try {
                com.bmcodz.keyboard.settings.KeyboardStatus.noteSpellCheck(
                    word.trim(),
                    flagged = (answer.suggestionsAttributes and SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO) != 0,
                )
                writeSnapshot()
            } catch (_: Throwable) {
                // Never let diagnostics get in the way of an answer.
            }
            return answer
        }

        private var lastWrite = 0L

        private fun writeSnapshot() {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastWrite < 2000L) return
            lastWrite = now
            val ctx = this@BMKSpellCheckerService
            val sb = StringBuilder()
            sb.appendLine("BM Keyboard (spell checker)")
            sb.appendLine("time: " + com.bmcodz.keyboard.settings.KeyboardStatus.stamp())
            sb.appendLine("selected system checker: " + com.bmcodz.keyboard.settings.KeyboardStatus.selectedSpellChecker(ctx))
            sb.appendLine("that is ours: " + com.bmcodz.keyboard.settings.KeyboardStatus.isOurs(ctx) +
                "   our component: " + com.bmcodz.keyboard.settings.KeyboardStatus.ourComponent(ctx) +
                "   enabled: " + com.bmcodz.keyboard.settings.KeyboardStatus.spellCheckerEnabled(ctx))
            sb.appendLine("session language: " + wanted.name + "   enabled: " + enabled)
            sb.appendLine("recent checks:")
            for (line in com.bmcodz.keyboard.settings.KeyboardStatus.spellChecks()) sb.appendLine("  " + line)
            com.bmcodz.keyboard.settings.KeyboardStatus.writeSpell(ctx, sb.toString())
        }

        private fun checkNow(word: String, limit: Int, cookie: Int, seq: Int): SuggestionsInfo {
            val w = word.trim()
            val correct = SuggestionsInfo(SuggestionsInfo.RESULT_ATTR_IN_THE_DICTIONARY, emptyArray(), cookie, seq)
            // The switch in Settings: off means no red line anywhere, whatever the dictionary says.
            if (!enabled) return correct
            // A word in a different writing system than the one being checked is never a typo. This
            // is the guard that makes the whole class of bug impossible, whatever locale the app
            // reports: Arabic checked as English used to answer "typo" for every word (v7.45).
            if (scriptOfWord(w) != scriptOfLanguage(wanted)) return correct
            val engine = engine
            // An empty dictionary knows nothing, so it must not call anything wrong.
            if (!engine.isUsable) return correct
            // Numbers, very short words, names written with a capital: don't flag.
            if (w.length < 2 || w.any { it.isDigit() } || !w.all { it.isLetter() || it == '\'' } ||
                engine.isKnownWord(w) || engine.properForm(w) != null || (w[0].isUpperCase() && w.drop(1).any { it.isLowerCase() } && engine.isKnownWord(w.lowercase()))
            ) return correct
            val fixes = engine.getFuzzySuggestions(w, limit.coerceIn(1, 5)).toTypedArray()
            val attrs = SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO or (if (fixes.isNotEmpty()) SuggestionsInfo.RESULT_ATTR_HAS_RECOMMENDED_SUGGESTIONS else 0)
            return SuggestionsInfo(attrs, fixes, cookie, seq)
        }
    }

    companion object {
        /** How long a check may wait for the dictionary to load (tests on a busy machine wait longer). */
        @Volatile var loadWaitMs = 10_000L
        private val WORD = Regex("""[\p{L}']+""")
    }
}
