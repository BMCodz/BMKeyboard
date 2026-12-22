# BM Keyboard credits and third-party notices

**App:** BM Keyboard for Android
**Developer:** Basem Mohamed (bmcodz)
**Last updated:** 16 December 2026

BM Keyboard is built on other people's work. This page lists everything that is actually inside the app, who made it, and the licence it comes under. Items marked "downloadable" are not inside the app; the app offers them from the store.

If you believe something here is wrong or missing, please open an issue at https://github.com/BMCodz/bm-keyboard-store/issues and it will be corrected.

## The keyboard itself

**iOS Keyboard for Android** by qxmcu
https://github.com/qxmcu/ios-keyboard-android
Apache License 2.0.

BM Keyboard is a modified version of this project. The keyboard engine, the key rendering, the emoji picker, the autocorrect engine, the settings and the sound packs all come from it. The original project carries no copyright header in its source files and has no NOTICE file, so this page and the licence file that ships with the app are where its attribution appears.

**Coopsec161's fork** of the same project
https://github.com/Coopsec161/ios-keyboard-android
Apache License 2.0.

BM Keyboard includes fixes and features from this fork: the bottom-gap fix, the German keyboard, auto-capitalisation and the settings dialog work, and the German frequency list.

## Code from other projects

**WMKeyboard** by Wasi Master
https://github.com/wasi-master/wmkeyboard
MIT License.

The sticker importers and the animated WebP and GIF handling are derived from this project. The files are:
`stickers/StickerArchive.kt`, `StickerLink.kt`, `StickerModels.kt`, `StickerPackArchive.kt`, `StickerPackStore.kt`, `media/AnimatedWebpReader.kt`, `media/AnimatedWebpToGif.kt`, `media/AnimatedWebpWriter.kt`, `media/KotlinGifEncoder.kt`, `signal/SignalPackManifest.kt`, `signal/SignalStickerCrypto.kt`, `signal/SignalStickerDownloads.kt`, `telegram/TelegramStickerDownloads.kt`, `telegram/TelegramStickerSet.kt`.

MIT License

Copyright (c) 2026 Wasi Master

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.

**SymSpell** by Wolf Garbe
https://github.com/wolfgarbe/SymSpell
MIT License, Copyright (c) 2018 Wolf Garbe.

The spelling-correction algorithm in `dictionary/SymSpellLexicon.kt` is a Kotlin port of SymSpell, and the English frequency word list and bigram list it uses come from SymSpell's published dictionaries.

MIT License

Copyright (c) 2018 Wolf Garbe

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.

## Libraries

These are the libraries the app is built with, taken from `build.gradle.kts`. Versions are listed so this page can be checked against the build.

| Library | Version | Licence | What it does |
| --- | --- | --- | --- |
| `com.alphacephei:vosk-android` by Alpha Cephei (https://github.com/alphacep/vosk-api) | 0.3.75 | Apache License 2.0 | Offline speech recognition for the offline dictation engine. |
| `net.java.dev.jna:jna` (Java Native Access) | 5.18.1 | Apache License 2.0, or LGPL 2.1 or later, your choice | Lets Vosk reach its native library. |
| `com.airbnb.android:lottie` by Airbnb (https://github.com/airbnb/lottie-android) | 6.7.1 | Apache License 2.0 | Renders Telegram's animated `.tgs` stickers, which are Lottie animations. |
| `com.google.mlkit:translate` by Google | 17.0.3 | ML Kit Terms of Service, https://developers.google.com/ml-kit/terms | On-device translation. Language models are downloaded from Google once, then translation runs on the phone. Not open source. |
| `androidx.core:core-ktx` | 1.13.1 | Apache License 2.0 | Android platform helpers. |
| `androidx.appcompat:appcompat` | 1.7.0 | Apache License 2.0 | Android compatibility layer. |
| `com.google.android.material:material` by Google | 1.12.0 | Apache License 2.0 | Material components. |
| `androidx.recyclerview:recyclerview` | 1.3.2 | Apache License 2.0 | List rendering. |
| `androidx.lifecycle:lifecycle-runtime-ktx`, `lifecycle-viewmodel-compose` | 2.8.6 | Apache License 2.0 | Lifecycle handling. |
| `androidx.activity:activity-compose` | 1.9.2 | Apache License 2.0 | Compose entry points. |
| `androidx.compose:compose-bom`, `ui`, `ui-graphics`, `ui-tooling-preview`, `material3`, `material-icons-core` | BOM 2024.09.02 | Apache License 2.0 | The interface toolkit the settings screens and keyboard overlays are drawn with. |
| `androidx.preference:preference-ktx` | 1.2.1 | Apache License 2.0 | Settings storage. |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core`, `kotlinx-coroutines-android` by JetBrains | 1.8.1 | Apache License 2.0 | Background work. |

The Kotlin standard library and the Kotlin compiler plugin are by JetBrains, under the Apache License 2.0.

**Vosk speech models**
https://alphacephei.com/vosk/models
Apache License 2.0. Downloaded by the user for the language they choose, one model per language. Not included in the app.

**Not shipped.** The build also pulls JUnit 4.13.2, Robolectric 4.14.1, Espresso 3.6.1, `androidx.test` core and junit extensions, `org.json:json`, and the Robolectric Android runtime jars. These are used only by the tests and are not part of the app you install, so they need no notice here beyond this line.

One test asset is worth naming: `app/src/test/resources/audio/vosk_test.wav` is Vosk's own sample recording, Apache License 2.0. Test only.

Android, Google Play, Google ML Kit and Gemini are trademarks of Google LLC. Airbnb and Lottie are trademarks of Airbnb, Inc.

## Word lists and language data

These are the files in `assets/dictionaries/` and the language packs the app downloads.

- **English word list, glide list and next-word data** (`en_words.txt`, `en_glide.txt`, `en_ngrams.txt`, `en_proper.txt`) combine the AOSP LatinIME English word list and next-word data, Copyright © The Android Open Source Project, Apache License 2.0, distributed via OpenBoard and HeliBoard's AOSP dictionaries; SymSpell's English frequency dictionary and bigram dictionary; and word counts written for the project.
- **Word frequencies from Google Books Ngram data**, licensed under Creative Commons Attribution 3.0 (CC BY 3.0), https://creativecommons.org/licenses/by/3.0/, via SymSpell's frequency dictionaries.
- **SCOWL (Spell Checker Oriented Word Lists)**, http://wordlist.aspell.net/, by Kevin Atkinson. Used to filter the English word list. Distributed under the SCOWL licence, which permits use and redistribution with the copyright notice retained.
- **Tatoeba**, https://tatoeba.org, licensed under Creative Commons Attribution 2.0 France (CC BY 2.0 FR), https://creativecommons.org/licenses/by/2.0/fr/. Word-pair and word-triple counts are derived from it; only the counts ship, not the sentences.
- **FrequencyWords** by Hermit Dave, https://github.com/hermitdave/FrequencyWords, word counts from OpenSubtitles 2018. The code is MIT; the word lists are licensed Creative Commons Attribution-ShareAlike 4.0 (CC BY-SA 4.0), https://creativecommons.org/licenses/by-sa/4.0/, and the trimmed copies distributed with this app stay under that same licence.
- **German frequency list** contributed in Coopsec161's fork of the original project.
- **Japanese conversion table** (`ja_kana.txt`) from JMdict, property of the Electronic Dictionary Research and Development Group, https://www.edrdg.org/, used under the EDRDG licence (Creative Commons Attribution-ShareAlike 4.0), https://www.edrdg.org/edrdg/licence.html.
- **Chinese conversion table** (`zh_pinyin.txt`) from CC-CEDICT, https://cc-cedict.org/, licensed Creative Commons Attribution-ShareAlike 4.0, ranked with FrequencyWords zh_cn counts.

The downloaded language packs are the same data in other languages, under the same licences.

## Emoji data

`assets/emoji/emoji.tsv` is generated from Unicode's `emoji-test.txt`, version 16.0, Copyright © Unicode, Inc., and is used under the Unicode License v3, https://www.unicode.org/license.txt.

Unicode is a registered trademark of Unicode, Inc. in the United States and other countries.

## Key sounds

The tap, delete and return sounds in `res/raw/` and `assets/sounds/` were generated for this project with its own synthesis script (`tools/make_key_sounds.py`). No third-party audio is included, and no third-party licence applies to them. If that ever changes, this page will name the source and its licence.

## Fonts

No text font files are included in the app. The keyboard draws its letters with the font already on your phone, and fonts you install yourself from the store or from **Import Font** stay on your phone.

The emoji font offered on the emoji page is a separate case. Where it appears it is Apple's artwork and is not covered by any licence we can grant: see the note at the end of this page.

## Interface translations

The app's interface text is translated into 20 languages in `assets/i18n/`. The files themselves carry no author or licence line. The original project's README says the app translations are the original author's own work, so they come with the code under Apache-2.0 rather than being a separate third-party asset. If you or anyone else added or corrected a translation, credit them here; nothing in the tree records that.

## Items in the store (downloadable, not inside the app)

Themes, sticker packs, fonts and sound packs are downloaded from https://github.com/BMCodz/bm-keyboard-store when you choose to install them. Each item carries its own author and licence in its listing.

- **Themes** (22 in the store at the time of writing) by BMCodz, offered under CC0 1.0 unless a theme's own listing says otherwise.
- **Sticker packs** already in the store, with the author and licence recorded in each pack's listing:
  - Limmy, author Han, CC0 1.0
  - baba, author bergbok, CC0 1.0
  - Cuppy, Cuppy 2 and Cuppy 3, listed as author WhatsApp, CC0 1.0
  - ردود مصرية (masry-reactions), ميمز الشلة (sohba-memes) and كياتة ودفا (kayata-w-dafa), by BMCodz, CC BY 4.0

Two of those need checking before the store is public: the Cuppy packs are listed as WhatsApp's own artwork under CC0, which is almost certainly not the licence WhatsApp released them under, and any theme or pack that uses a film, manga or game's characters needs permission from that rights holder. See the legal file for what to fix.

## A note on the Apple emoji font

The emoji page can download an "Apple Color Emoji" style font from the original project's public pack repository, and it can help you install it as a system font with a separate app called zFont 3. Apple's emoji artwork is Apple's copyright, and nothing in this app, in the original project, or on this page gives you a licence to it. It is not part of BM Keyboard. If you are a rights holder and want it removed, open an issue at https://github.com/BMCodz/bm-keyboard-store/issues and it will be removed.
