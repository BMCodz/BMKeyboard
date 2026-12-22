package com.bmcodz.keyboard.translate

import org.junit.Assert.assertEquals
import org.junit.Test

class TranslateDefaultsTest {
    private fun d(src: String = "auto", to: String? = null, global: String? = null, ui: String = "en", kb: String = "en_US") =
        TranslateLanguages.defaults(src, to, global, ui, kb)

    @Test fun untouched_noGlobal_isArabicToEnglish() {
        // v7.14: until a pair is chosen, translation is Arabic <-> English.
        assertEquals("en" to "ar", d())                       // English phone, never chose: Arabic
        assertEquals("ar" to "en", d(ui = "ar", kb = "ar_EG")) // Arabic: to English
        assertEquals("fr" to "en", d(ui = "fr", kb = "fr_FR")) // anything else: to English
    }

    @Test fun globalLanguage_fromTyping_toGlobal_andFollows() {
        assertEquals("en" to "hi", d(global = "hi", ui = "hi"))
        assertEquals("en" to "de", d(global = "de", ui = "de")) // App Language changed: follows
        assertEquals("es" to "de", d(global = "de", ui = "de", kb = "es_ES"))
    }

    @Test fun explicitChoicesWin() {
        assertEquals("en" to "ja", d(to = "ja", global = "hi", ui = "hi"))   // a saved To stays
        assertEquals("it" to "hi", d(src = "it", global = "hi", ui = "hi"))
        assertEquals("en" to "hi", d(to = "app", global = "hi", ui = "hi"))   // "Same as App Language"
    }

    @Test fun neverSameLanguageBothSides() {
        assertEquals("hi" to "en", d(global = "hi", ui = "hi", kb = "hi_IN"))
        assertEquals("en" to "ar", d(to = "en"))   // a From equal to the To falls back to the pair
    }
}
