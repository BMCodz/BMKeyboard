# Licences and notices

**App:** BM Keyboard for Android
**Developer:** Basem Mohamed (bmcodz)
**Last updated:** 16 December 2026

This page lists the licences that cover BM Keyboard: the licence of the keyboard itself, the projects it is built on, and every library and data set inside it. The full texts are included below so you can read them without a connection.

## Copyright

BM Keyboard, its name and its original code: Copyright (C) 2026 bmcodz (Basem Mohamed).

Portions of BM Keyboard come from an earlier Android keyboard project that is licensed under the Apache License, Version 2.0, and those portions remain under that licence. That notice, and the licence text it is used under, are this page and the repository's own licence file; the full text of the licence is reproduced at the end of this page.

Nothing on this page gives you any right to Apple's emoji artwork, to the name iOS or any other Apple mark, or to the characters used in some themes in the store.

## What this app is licensed under

BM Keyboard as a whole is distributed under the **Apache License, Version 2.0**, the same licence as the project it comes from. That means you may use, copy, modify and redistribute it, including commercially, provided you keep the notices and the licence text, and say what you changed. It comes with no warranty.

## Third-party notices

**SymSpell** by Wolf Garbe (https://github.com/wolfgarbe/SymSpell). MIT License, Copyright (c) 2018 Wolf Garbe. The spelling-correction algorithm in the dictionary engine is a Kotlin port of SymSpell, and its English frequency lists come from SymSpell's dictionaries.

```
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
```

**Vosk** by Alpha Cephei (https://github.com/alphacep/vosk-api). Apache License 2.0. Offline speech recognition. The speech models are downloaded by you from https://alphacephei.com/vosk/models and are Apache 2.0 as well.

**JNA, Java Native Access** (https://github.com/java-native-access/jna). Apache License 2.0, or LGPL 2.1 or later, at your choice. Used by Vosk.

**Lottie** by Airbnb (https://github.com/airbnb/lottie-android). Apache License 2.0. Renders the animated Telegram stickers.

**Google ML Kit Translation.** Used under the ML Kit Terms of Service, https://developers.google.com/ml-kit/terms. On-device translation; language models are downloaded from Google once. Proprietary, used under Google's terms.

**AndroidX, Jetpack Compose, Material Components, RecyclerView, Lifecycle, Activity, Preference, and the Kotlin standard library and kotlinx-coroutines.** The Android Open Source Project, Google and JetBrains. Apache License 2.0.

**Word lists and language data.**
- The English word list and next-word data come from the AOSP LatinIME dictionaries, Copyright (C) The Android Open Source Project, Apache License 2.0, distributed via OpenBoard and HeliBoard.
- Word frequencies come from Google Books Ngram data, licensed CC BY 3.0, https://creativecommons.org/licenses/by/3.0/, through SymSpell's frequency dictionaries, filtered with SCOWL (Spell Checker Oriented Word Lists), http://wordlist.aspell.net/, by Kevin Atkinson.
- Word-pair and word-triple counts come from Tatoeba, https://tatoeba.org, licensed CC BY 2.0 France, https://creativecommons.org/licenses/by/2.0/fr/. Only counts are included, not the sentences.
- The other languages' word lists come from FrequencyWords by Hermit Dave, https://github.com/hermitdave/FrequencyWords, word counts from OpenSubtitles 2018. The code is MIT; the lists are licensed CC BY-SA 4.0, https://creativecommons.org/licenses/by-sa/4.0/, and these trimmed copies stay under that licence.
- The German frequency list comes from the earlier version of this keyboard that this app derives from.
- The Japanese conversion table comes from JMdict, property of the Electronic Dictionary Research and Development Group, https://www.edrdg.org/, used under the EDRDG licence (CC BY-SA 4.0).
- The Chinese conversion table comes from CC-CEDICT, https://cc-cedict.org/, licensed CC BY-SA 4.0.

**Emoji data.** The emoji list is generated from Unicode's emoji-test.txt, version 16.0, Copyright (C) Unicode, Inc., used under the Unicode License v3, https://www.unicode.org/license.txt. Unicode is a registered trademark of Unicode, Inc. in the United States and other countries.

**Key sounds.** The tap, delete and return sounds were generated for this project with its own synthesis script. No third-party audio is included.

**The emoji font.** The iOS-style emoji font the emoji page can download is Apple's artwork, Copyright Apple Inc., and is not covered by any licence on this page. It is not part of BM Keyboard, this project does not grant you any right to it, and it is downloaded from the app's own folder on GitHub (github.com/BMCodz/BMKeyboard, packs/fonts) only when you tap Download.

Android, Google Play, Google ML Kit and Gemini are trademarks of Google LLC. Apple, iPhone, iPad, iOS and Siri are trademarks of Apple Inc. All other trademarks belong to their respective owners.

## Apache License 2.0

The licence below covers BM Keyboard and the third-party work named above: Vosk, JNA, Lottie, AndroidX, Jetpack Compose, the Kotlin standard library and kotlinx-coroutines.

```
                                 Apache License
                           Version 2.0, January 2004
                        http://www.apache.org/licenses/

   TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION

   1. Definitions.

      "License" shall mean the terms and conditions for use, reproduction,
      and distribution as defined by Sections 1 through 9 of this document.

      "Licensor" shall mean the copyright owner or entity authorized by
      the copyright owner that is granting the License.

      "Legal Entity" shall mean the union of the acting entity and all
      other entities that control, are controlled by, or are under common
      control with that entity. For the purposes of this definition,
      "control" means (i) the power, direct or indirect, to cause the
      direction or management of such entity, whether by contract or
      otherwise, or (ii) ownership of fifty percent (50%) or more of the
      outstanding shares, or (iii) beneficial ownership of such entity.

      "You" (or "Your") shall mean an individual or Legal Entity
      exercising permissions granted by this License.

      "Source" form shall mean the preferred form for making modifications,
      including but not limited to software source code, documentation
      source, and configuration files.

      "Object" form shall mean any form resulting from mechanical
      transformation or translation of a Source form, including but
      not limited to compiled object code, generated documentation,
      and conversions to other media types.

      "Work" shall mean the work of authorship, whether in Source or
      Object form, made available under the License, as indicated by a
      copyright notice that is included in or attached to the work
      (an example is provided in the Appendix below).

      "Derivative Works" shall mean any work, whether in Source or Object
      form, that is based on (or derived from) the Work and for which the
      editorial revisions, annotations, elaborations, or other modifications
      represent, as a whole, an original work of authorship. For the purposes
      of this License, Derivative Works shall not include works that remain
      separable from, or merely link (or bind by name) to the interfaces of,
      the Work and Derivative Works thereof.

      "Contribution" shall mean any work of authorship, including
      the original version of the Work and any modifications or additions
      to that Work or Derivative Works thereof, that is intentionally
      submitted to Licensor for inclusion in the Work by the copyright owner
      or by an individual or Legal Entity authorized to submit on behalf of
      the copyright owner. For the purposes of this definition, "submitted"
      means any form of electronic, verbal, or written communication sent
      to the Licensor or its representatives, including but not limited to
      communication on electronic mailing lists, source code control systems,
      and issue tracking systems that are managed by, or on behalf of, the
      Licensor for the purpose of discussing and improving the Work, but
      excluding communication that is conspicuously marked or otherwise
      designated in writing by the copyright owner as "Not a Contribution."

      "Contributor" shall mean Licensor and any individual or Legal Entity
      on behalf of whom a Contribution has been received by Licensor and
      subsequently incorporated within the Work.

   2. Grant of Copyright License. Subject to the terms and conditions of
      this License, each Contributor hereby grants to You a perpetual,
      worldwide, non-exclusive, no-charge, royalty-free, irrevocable
      copyright license to reproduce, prepare Derivative Works of,
      publicly display, publicly perform, sublicense, and distribute the
      Work and such Derivative Works in Source or Object form.

   3. Grant of Patent License. Subject to the terms and conditions of
      this License, each Contributor hereby grants to You a perpetual,
      worldwide, non-exclusive, no-charge, royalty-free, irrevocable
      (except as stated in this section) patent license to make, have made,
      use, offer to sell, sell, import, and otherwise transfer the Work,
      where such license applies only to those patent claims licensable
      by such Contributor that are necessarily infringed by their
      Contribution(s) alone or by combination of their Contribution(s)
      with the Work to which such Contribution(s) was submitted. If You
      institute patent litigation against any entity (including a
      cross-claim or counterclaim in a lawsuit) alleging that the Work
      or a Contribution incorporated within the Work constitutes direct
      or contributory patent infringement, then any patent licenses
      granted to You under this License for that Work shall terminate
      as of the date such litigation is filed.

   4. Redistribution. You may reproduce and distribute copies of the
      Work or Derivative Works thereof in any medium, with or without
      modifications, and in Source or Object form, provided that You
      meet the following conditions:

      (a) You must give any other recipients of the Work or
          Derivative Works a copy of this License; and

      (b) You must cause any modified files to carry prominent notices
          stating that You changed the files; and

      (c) You must retain, in the Source form of any Derivative Works
          that You distribute, all copyright, patent, trademark, and
          attribution notices from the Source form of the Work,
          excluding those notices that do not pertain to any part of
          the Derivative Works; and

      (d) If the Work includes a "NOTICE" text file as part of its
          distribution, then any Derivative Works that You distribute must
          include a readable copy of the attribution notices contained
          within such NOTICE file, excluding those notices that do not
          pertain to any part of the Derivative Works, in at least one
          of the following places: within a NOTICE text file distributed
          as part of the Derivative Works; within the Source form or
          documentation, if provided along with the Derivative Works; or,
          within a display generated by the Derivative Works, if and
          wherever such third-party notices normally appear. The contents
          of the NOTICE file are for informational purposes only and
          do not modify the License. You may add Your own attribution
          notices within Derivative Works that You distribute, alongside
          or as an addendum to the NOTICE text from the Work, provided
          that such additional attribution notices cannot be construed
          as modifying the License.

      You may add Your own copyright statement to Your modifications and
      may provide additional or different license terms and conditions
      for use, reproduction, or distribution of Your modifications, or
      for any such Derivative Works as a whole, provided Your use,
      reproduction, and distribution of the Work otherwise complies with
      the conditions stated in this License.

   5. Submission of Contributions. Unless You explicitly state otherwise,
      any Contribution intentionally submitted for inclusion in the Work
      by You to the Licensor shall be under the terms and conditions of
      this License, without any additional terms or conditions.
      Notwithstanding the above, nothing herein shall supersede or modify
      the terms of any separate license agreement you may have executed
      with Licensor regarding such Contributions.

   6. Trademarks. This License does not grant permission to use the trade
      names, trademarks, service marks, or product names of the Licensor,
      except as required for reasonable and customary use in describing the
      origin of the Work and reproducing the content of the NOTICE file.

   7. Disclaimer of Warranty. Unless required by applicable law or
      agreed to in writing, Licensor provides the Work (and each
      Contributor provides its Contributions) on an "AS IS" BASIS,
      WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or
      implied, including, without limitation, any warranties or conditions
      of TITLE, NON-INFRINGEMENT, MERCHANTABILITY, or FITNESS FOR A
      PARTICULAR PURPOSE. You are solely responsible for determining the
      appropriateness of using or redistributing the Work and assume any
      risks associated with Your exercise of permissions under this License.

   8. Limitation of Liability. In no event and under no legal theory,
      whether in tort (including negligence), contract, or otherwise,
      unless required by applicable law (such as deliberate and grossly
      negligent acts) or agreed to in writing, shall any Contributor be
      liable to You for damages, including any direct, indirect, special,
      incidental, or exemplary damages of any character arising as a
      result of this License or out of the use or inability to use the
      Work (including but not limited to damages for loss of goodwill,
      work stoppage, computer failure or malfunction, or any and all
      other commercial damages or losses), even if such Contributor
      has been advised of the possibility of such damages.

   9. Accepting Warranty or Additional Liability. While redistributing
      the Work or Derivative Works thereof, You may choose to offer,
      and charge a fee for, acceptance of support, warranty, indemnity,
      or other liability obligations and/or rights consistent with this
      License. However, in accepting such obligations, You may act only
      on Your own behalf and on Your sole responsibility, not on behalf
      of any other Contributor, and only if You agree to indemnify,
      defend, and hold each Contributor harmless for any liability
      incurred by, or claims asserted against, such Contributor by reason
      of your accepting any such warranty or additional liability.

   END OF TERMS AND CONDITIONS
```
