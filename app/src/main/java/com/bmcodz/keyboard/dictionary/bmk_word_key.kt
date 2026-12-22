package com.bmcodz.keyboard.dictionary

/**
 * One spelling per word for every lookup.
 *
 * Arabic writes the same word several ways: hamza on the seat or bare (أ إ آ ا),
 * taa marbuta or haa (ة ه), alef maqsura or yaa (ى ي), plus harakat and tatweel
 * that nobody types. The keyboard keeps the word as the user sees it for display
 * and matches it through this key, so "انا" finds "أنا", "حاجه" finds "حاجة" and
 * "مشكله" finds "مشكلة" without the user switching keyboards or getting a
 * correction he did not ask for.
 *
 * Latin, Cyrillic and CJK text passes through unchanged: the folding only maps
 * Arabic characters.
 */
object WordKey {

    /** Harakat, Quranic marks and tatweel: dropped before any lookup. */
    private val MARKS = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640\\u06DF-\\u06E8]")

    private fun folds(c: Char): Boolean = c == '\u0623' || c == '\u0625' || c == '\u0622' ||
        c == '\u0671' || c == '\u0629' || c == '\u0649' || c == '\u0624' || c == '\u0626'

    /** The lookup key of [s]: no harakat, hamza forms folded, taa marbuta as haa, alef maqsura as yaa. */
    fun of(s: String): String {
        if (s.isEmpty()) return s
        val lower = s.lowercase()
        val stripped = MARKS.replace(lower, "")
        var i = 0
        val n = stripped.length
        while (i < n && !folds(stripped[i])) i++
        if (i == n) return stripped
        val sb = StringBuilder(n)
        sb.append(stripped, 0, i)
        while (i < n) {
            val c = stripped[i]
            sb.append(
                when (c) {
                    '\u0623', '\u0625', '\u0622', '\u0671' -> '\u0627'   // أ إ آ ٱ -> ا
                    '\u0629' -> '\u0647'                                  // ة -> ه
                    '\u0649' -> '\u064A'                                  // ى -> ي
                    '\u0624' -> '\u0648'                                  // ؤ -> و
                    '\u0626' -> '\u064A'                                  // ئ -> ي
                    else -> c
                }
            )
            i++
        }
        return sb.toString()
    }
}
