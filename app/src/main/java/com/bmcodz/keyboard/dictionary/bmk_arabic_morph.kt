package com.bmcodz.keyboard.dictionary

/**
 * Arabic builds its words by attaching clitics: كتاب -> و + بال + كتاب = وبالكتاب,
 * درس -> درس + ها = درسها, مصرى -> مصر + ية = مصرية. The word list holds the forms
 * the corpus actually used, so without this the keyboard calls a perfectly good
 * inflected form "unknown" and may try to correct it, and a stem typed with its
 * prefix finds nothing.
 *
 * This recognises the affixes the language actually uses and hands the stem back to
 * the lexicon, so the two sides are linked: a stem finds its attached forms, and an
 * attached form whose stem is a real word is treated as a real word.
 *
 * Everything here works on the folded spelling ([WordKey]), so hamza and taa
 * marbuta spellings of the same stem behave the same way.
 */
object ArabicMorph {

    /** Longest first: the first match wins. */
    private val PREFIXES = arrayOf(
        "وال", "بال", "كال", "فال", "ولل", "الل", "لل",
        "ال", "و", "ف", "ب", "ل", "ك", "ه"
    )

    /** Longest first. */
    private val SUFFIXES = arrayOf(
        "هما", "هم", "هن", "كما", "كم", "كن", "نا", "ني", "ها", "ات", "ين", "ون", "ية", "ان", "وا",
        "ه", "ي", "ك"
    )

    /** A stem shorter than this is not a stem, it is the rest of a short word. */
    private const val MIN_STEM = 2

    /** A one-letter prefix or suffix needs a longer word around it (بيت is not ب + يت). */
    private const val MIN_WITH_SHORT_AFFIX = 3

    data class Split(val prefix: String, val stem: String, val suffix: String)

    /** Every way [word] splits into prefix + stem + suffix, longest affixes first, no duplicates. */
    fun splits(word: String): List<Split> {
        val w = WordKey.of(word)
        if (w.length < 3) return emptyList()
        val out = ArrayList<Split>(8)
        for (p in PREFIXES) {
            if (!w.startsWith(p)) continue
            val afterPrefix = w.substring(p.length)
            if (afterPrefix.length < MIN_STEM) continue
            if (p.length == 1 && afterPrefix.length < MIN_WITH_SHORT_AFFIX) continue
            if (afterPrefix.length >= MIN_STEM) out.add(Split(p, afterPrefix, ""))
            for (s in SUFFIXES) {
                if (!afterPrefix.endsWith(s)) continue
                val stem = afterPrefix.substring(0, afterPrefix.length - s.length)
                if (stem.length < MIN_STEM) continue
                if (s.length == 1 && stem.length < MIN_WITH_SHORT_AFFIX) continue
                out.add(Split(p, stem, s))
            }
        }
        val bare = ArrayList<Split>(4)
        for (s in SUFFIXES) {
            if (!w.endsWith(s)) continue
            val stem = w.substring(0, w.length - s.length)
            if (stem.length < MIN_STEM) continue
            if (s.length == 1 && stem.length < MIN_WITH_SHORT_AFFIX) continue
            bare.add(Split("", stem, s))
        }
        out.addAll(bare)
        return out.distinct()
    }

    /**
     * True when [word] is a stem the lexicon knows with affixes around it.
     * [isWord] is the lexicon's own exact lookup.
     */
    fun knownStem(word: String, isWord: (String) -> Boolean): Boolean {
        for (sp in splits(word)) if (isWord(sp.stem)) return true
        return false
    }

    /**
     * Attached forms of the stem [word] is built from: "وبالكتا" offers "وبالكتاب".
     * [complete] returns the lexicon's completions of a stem, most frequent first.
     */
    fun completions(word: String, complete: (String) -> List<String>): List<String> {
        val out = LinkedHashSet<String>(8)
        for (sp in splits(word)) {
            if (sp.prefix.isEmpty() && sp.suffix.isEmpty()) continue
            for (c in complete(sp.stem)) out.add(sp.prefix + c + sp.suffix)
        }
        return out.toList()
    }

    /**
     * Corrections for an attached form whose stem is misspelled: "وبالكاب" -> "وبالكتاب".
     * [correct] returns the lexicon's spelling suggestions for a stem.
     */
    fun corrections(word: String, correct: (String) -> List<SymSpellLexicon.Suggestion>): List<SymSpellLexicon.Suggestion> {
        val out = ArrayList<SymSpellLexicon.Suggestion>(8)
        for (sp in splits(word)) {
            if (sp.prefix.isEmpty() && sp.suffix.isEmpty()) continue
            for (s in correct(sp.stem)) {
                if (s.distance <= 0) continue
                out.add(SymSpellLexicon.Suggestion(sp.prefix + s.term + sp.suffix, s.distance, s.count))
            }
        }
        return out
    }

    /** Same check against a loaded lexicon (the engine call site). */
    fun knownStem(word: String, lex: SymSpellLexicon): Boolean = knownStem(word) { s -> lex.contains(s) }

    /** Attached forms of the stem under the affixes the user typed. */
    fun completions(word: String, lex: SymSpellLexicon): List<String> =
        completions(word) { stem -> lex.completions(stem, limit = 6, maxScan = 20_000).map { it.term } }

    /** Corrections of the stem, put back under the affixes the user typed. */
    fun corrections(word: String, lex: SymSpellLexicon): List<SymSpellLexicon.Suggestion> =
        corrections(word) { stem -> lex.lookup(stem, maxDistance = if (stem.length <= 3) 1 else 2, limit = 10) }
}
