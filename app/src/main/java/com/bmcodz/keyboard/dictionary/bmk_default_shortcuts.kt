/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.dictionary

/**
 * The shortcuts that ship with the app (v7.35): the ones people actually type, English first, then
 * Arabic spelled the way it gets typed with the letters run together — "انشالله" becomes
 * "إن شاء الله", "عنوان" becomes a whole address, "ايميلي" becomes an email.
 *
 * They are seeded on read by [TextReplacementManager], not written to storage: a fresh install has
 * them all, a shortcut the user deletes stays deleted (`removed_defaults`), and a phrase the user
 * edits wins over the built-in one, because their own copy is applied last.
 *
 * Keys are lower-case, as the lookup is. Nothing here is looked up per keystroke: the map is built
 * once, when this file's top-level value is first touched, and the manager copies it into its own
 * map on load.
 */
internal val DEFAULT_SHORTCUTS: Map<String, String> = listOf(
    "omw" to "On my way!",
    "brb" to "Be right back",
    "bbl" to "Be back later",
    "gtg" to "Got to go",
    "ttyl" to "Talk to you later",
    "ty" to "Thank you",
    "thx" to "Thanks!",
    "tysm" to "Thank you so much!",
    "tyvm" to "Thank you very much",
    "np" to "No problem",
    "pls" to "Please",
    "lmk" to "Let me know",
    "wdyt" to "What do you think?",
    "fyi" to "For your information",
    "btw" to "By the way",
    "asap" to "As soon as possible",
    "imo" to "In my opinion",
    "imho" to "In my humble opinion",
    "tbh" to "To be honest",
    "idk" to "I don't know",
    "nvm" to "Never mind",
    "hbu" to "How about you?",
    "afaik" to "As far as I know",
    "irl" to "In real life",
    "sry" to "Sorry",
    "cya" to "See you",
    "gm" to "Good morning",
    "gn" to "Good night",
    "congrats" to "Congratulations!",
    "goodluck" to "Good luck!",
    "انشالله" to "إن شاء الله",
    "انشاءالله" to "إن شاء الله",
    "باذنالله" to "بإذن الله",
    "ماشاءالله" to "ما شاء الله",
    "الحمدلله" to "الحمد لله",
    "استغفرالله" to "أستغفر الله العظيم",
    "السلامعليكم" to "السلام عليكم ورحمة الله وبركاته",
    "وعليكمالسلام" to "وعليكم السلام ورحمة الله وبركاته",
    "والسلامعليكم" to "والسلام عليكم ورحمة الله",
    "صباحالخير" to "صباح الخير",
    "مساءالخير" to "مساء الخير",
    "تصبحعلىخير" to "تصبح على خير",
    "جزاكاللهخير" to "جزاك الله خيرًا",
    "باركاللهفيك" to "بارك الله فيك",
    "ربنايكرمك" to "ربنا يكرمك",
    "ربنايعافيك" to "ربنا يعافيك",
    "تسلمايدك" to "تسلم إيدك",
    "شكرالجزيلا" to "شكرًا جزيلًا",
    "علىفكره" to "على فكرة",
    "مفيشمشكله" to "مفيش مشكلة",
    "تحتامرك" to "تحت أمرك",
    "علىراسي" to "على راسي",
    "كترخيرك" to "كتر خيرك",
    "معتحياتي" to "مع تحياتي",
    "بالتوفيقعزيزي" to "بالتوفيق عزيزي",
    "كلمهاخيره" to "كلمة أخيرة",
    "ايميلي" to "bmbzns@gmail.com",
    "رقمي" to "010701050251",
).toMap()
