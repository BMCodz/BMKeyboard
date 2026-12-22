# Third-party notices

BM Keyboard is a modified version of **iOS Keyboard for Android** by qxmcu
(https://github.com/qxmcu/ios-keyboard-android), Apache License 2.0, with fixes from
Coopsec161's fork of the same project, and code from **WMKeyboard** by Wasi Master
(https://github.com/wasi-master/wmkeyboard), MIT License.

Every component below is either inside the APK or downloaded by the user from a
public source. Anything marked test-only is used by the unit tests and is not
distributed.

## This project's code

BM Keyboard: Copyright (C) 2026 bmcodz (Basem Mohamed), Apache License 2.0. See
[LICENSE](LICENSE).

iOS Keyboard for Android: Copyright qxmcu, Apache License 2.0. The original project
carries no copyright header in its source files and no NOTICE file, so its
attribution lives here, in [DISCLAIMER.md](DISCLAIMER.md) and in the app's
Open-Source Licences page.

Coopsec161's fork: Apache License 2.0, the same LICENSE file as the original. The
flush bottom-edge fix, the German keyboard, auto-capitalization, the settings dialogs
and the German frequency list come from it.

## SymSpell

Spelling-correction algorithm (Symmetric Delete) ported to Kotlin in
`app/src/main/java/com/bmcodz/keyboard/dictionary/bmk_sym_spell_lexicon.kt`, and the
frequency word lists it ships with.
https://github.com/wolfgarbe/SymSpell — MIT License, Copyright (c) 2018 Wolf Garbe

```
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
```

## WMKeyboard

Telegram and Signal sticker importers, and the animated WebP and GIF handling, are
derived from WMKeyboard by Wasi Master.
https://github.com/wasi-master/wmkeyboard — MIT License, Copyright (c) 2026 Wasi Master

Files: `stickers/bmk_sticker_archive.kt`, `bmk_sticker_link.kt`,
`bmk_sticker_models.kt`, `bmk_sticker_pack_archive.kt`, `bmk_sticker_pack_store.kt`,
`media/bmk_animated_webp_reader.kt`, `media/bmk_animated_webp_to_gif.kt`,
`media/bmk_animated_webp_writer.kt`, `media/bmk_kotlin_gif_encoder.kt`,
`signal/bmk_signal_pack_manifest.kt`, `signal/bmk_signal_sticker_crypto.kt`,
`signal/bmk_signal_sticker_downloads.kt`,
`telegram/bmk_telegram_sticker_downloads.kt`,
`telegram/bmk_telegram_sticker_set.kt`.

```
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
```

## Vosk (offline dictation)

`com.alphacephei:vosk-android` — https://github.com/alphacep/vosk-api — Apache License 2.0.
Speech models are downloaded by the user from https://alphacephei.com/vosk/models
(Apache 2.0). JNA (`net.java.dev.jna`) — Apache License 2.0 / LGPL 2.1 dual licence;
this project takes it under Apache 2.0.

Test-only: `app/src/test/resources/audio/vosk_test.wav` is Vosk's sample recording
(Apache 2.0).

## Lottie

`com.airbnb.android:lottie` — https://github.com/airbnb/lottie-android — Apache License 2.0,
Copyright Airbnb, Inc. Renders Telegram's animated `.tgs` stickers, which are Lottie
animations.

## AndroidX, Compose and Kotlin

Apache License 2.0. `androidx.core:core-ktx`, `androidx.appcompat:appcompat`,
`com.google.android.material:material`, `androidx.recyclerview:recyclerview`,
`androidx.lifecycle:lifecycle-runtime-ktx` and `lifecycle-viewmodel-compose`,
`androidx.activity:activity-compose`, `androidx.compose:compose-bom` with `ui`,
`ui-graphics`, `ui-tooling-preview`, `material3` and `material-icons-core`,
`androidx.preference:preference-ktx`, and the Kotlin standard library with
`org.jetbrains.kotlinx:kotlinx-coroutines-core` and `-android` by JetBrains.

## Word lists

- `assets/dictionaries/en_words.txt`, `en_glide.txt`, `en_ngrams.txt` combine:
  - the AOSP LatinIME English word list and next-word data (Apache License 2.0,
    © The Android Open Source Project), via OpenBoard / HeliBoard's aosp-dictionaries;
  - `tools/slang_en.txt` (modern / Gen Z words, written for this project);
  - SymSpell's
    `frequency_dictionary_en_82_765.txt` and `frequency_bigramdictionary_en_243_342.txt`,
    built from Google Books Ngram data (CC BY 3.0, https://creativecommons.org/licenses/by/3.0/)
    intersected with SCOWL (Spell Checker Oriented Word Lists, http://wordlist.aspell.net/,
    by Kevin Atkinson);
  - word-pair and word-triple counts from the Tatoeba sentence collection
    (https://tatoeba.org, CC BY 2.0 FR, https://creativecommons.org/licenses/by/2.0/fr/).
    Only counts are shipped, not the sentences.
- `en_proper.txt`: capitalised forms of the same English word list, built by the same
  script from the same sources as `en_words.txt`.
- `fr_words.txt`, `es_words.txt`: from SymSpell's `SymSpell.FrequencyDictionary`
  (fr-100k, es-100l), trimmed to 60,000 words.
- `de_words.txt`: German frequency list contributed in Coopsec161's fork.
- `it_words.txt`, `pt_words.txt`, `nl_words.txt`, `pl_words.txt`, `sv_words.txt`, `no_words.txt`,
  `da_words.txt`, `tr_words.txt`, `id_words.txt`, `uk_words.txt`, `ru_words.txt`: 50,000-word lists from
  [FrequencyWords](https://github.com/hermitdave/FrequencyWords) by Hermit Dave (word counts from
  OpenSubtitles 2018). Code MIT; the word lists are licensed
  [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/), and these trimmed copies are shared
  under the same licence.

Rebuild with `python3 tools/build_dictionaries.py <SymSpell files dir> <main_en_US.combined> <eng_sentences.tsv> app/src/test/resources/messages_en.txt`
(Tatoeba's `eng_sentences.tsv` from https://downloads.tatoeba.org/exports/per_language/eng/; the last file is the prediction test set, kept out of the counts).

## Japanese and Chinese conversion

- `ja_kana.txt` (reading → words): from [JMdict](https://www.edrdg.org/jmdict/j_jmdict.html) by the Electronic
  Dictionary Research and Development Group, used under the
  [EDRDG licence](https://www.edrdg.org/edrdg/licence.html) (CC BY-SA 4.0), ranked by JMdict's frequency tags.
- `zh_pinyin.txt` (pinyin → words): from [CC-CEDICT](https://cc-cedict.org/) (CC BY-SA 4.0), ranked with
  FrequencyWords zh_cn counts (CC BY-SA 4.0). Rebuild both with `python3 tools/build_cjk.py`.

## Google ML Kit Translation

On-device translation (`com.google.mlkit:translate`), used under the
[ML Kit Terms of Service](https://developers.google.com/ml-kit/terms). Language packs are downloaded
from Google once, then translation runs offline.

## Unicode emoji data

`app/src/main/assets/emoji/emoji.tsv` is generated from Unicode's `emoji-test.txt` (version 16.0),
© Unicode, Inc., used under the [Unicode License v3](https://www.unicode.org/license.txt).
Unicode is a registered trademark of Unicode, Inc.

## Apple emoji font

The iOS-style emoji font the emoji page can download is Apple's artwork, © Apple Inc.
It is not part of this app, no licence to it is granted here or by the original
project, and it is downloaded only if the user asks for it. If you are a rights
holder and object to it being offered, open an issue and it will be removed.

## Test-only dependencies

JUnit 4, Robolectric, Espresso, `androidx.test` and its JUnit extensions,
`org.json:json`, and Robolectric's Android runtime jars are used by the unit tests
only. They are not in the APK and are not distributed.

## Trademarks

Apple, iPhone, iPad, iOS, Siri, Apple Intelligence and Liquid Glass are trademarks of
Apple Inc. Android, Google Play, Google ML Kit and Gemini are trademarks of Google LLC.
Airbnb and Lottie are trademarks of Airbnb, Inc. All other trademarks belong to their
respective owners. These names appear here only to describe what this keyboard is
compatible with or resembles.
