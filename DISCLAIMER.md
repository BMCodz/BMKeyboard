# Disclaimer

**BM Keyboard is an independent, unofficial Android keyboard. It is not made,
endorsed, sponsored, approved or supported by Apple Inc., and has no affiliation
with Apple Inc. or any of its subsidiaries.**

BM Keyboard is a modified version of [iOS Keyboard for Android](https://github.com/qxmcu/ios-keyboard-android)
by qxmcu, used under the Apache License 2.0, with fixes from
[Coopsec161's fork](https://github.com/Coopsec161/ios-keyboard-android) and code from
[WMKeyboard](https://github.com/wasi-master/wmkeyboard) by Wasi Master under the MIT
License. It is developed and published by Basem Mohamed (bmcodz).

## Trademarks

Apple, iPhone, iPad, iOS, Siri, Apple Intelligence, Liquid Glass, SF Pro and other Apple
product and service names are trademarks of Apple Inc., registered in the U.S. and other
countries. Android, Google Play, Google ML Kit and Gemini are trademarks of Google LLC.
All other trademarks belong to their respective owners.

These names appear in this project only to describe what the keyboard is compatible with
or resembles (nominative / descriptive use). No claim of ownership, partnership or
official status is made or implied. The app's name is BM Keyboard, not iOS Keyboard, and
nothing here suggests Apple made or approved it.

## Design similarity

The keyboard engine is an original implementation in Kotlin, written for the project this
app is based on, and styled *after* the publicly visible look of the iOS keyboard —
layout, key shapes, colours and behaviour — so people who like that design can use it on
Android. No Apple source code, binaries, assets or design files were copied, decompiled or
reverse-engineered.

- **Icons and symbols** (globe, mic, shift, return, the round "wave" Writing Tools button,
  the app icon, etc.) are original vector drawings made for the project. The Writing
  Tools button is a generic ring-and-wave glyph; it is **not** Apple's Siri logo and is
  not meant to be mistaken for it.
- **"Liquid Glass"** in this project describes a translucent visual style; it is not
  Apple's implementation or technology.
- **Writing Tools** is a front end for the AI service the user configures (Google Gemini
  with the user's own key, another provider, or a model on the user's own computer), plus
  simple on-device text tools. It is not Apple Intelligence.
- **Fonts:** the keyboard draws its letters with the system font of the Android device.

## Emoji font

The emoji page can offer an "Apple Color Emoji" style font as a separate download. It is
not bundled in the APK and is not part of BM Keyboard. Apple's emoji artwork is
copyrighted by Apple Inc., this project does not grant any rights to it, and it is
downloaded only if the user taps Download after being shown its size. If you are a
rights holder and object to it being offered, please open an issue and it will be removed.

## Third-party code and data

Open-source components and data sets are used under their licences — see
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) and [LICENSES/NOTICE](LICENSES/NOTICE).
This project's own code is under the [Apache License 2.0](LICENSE), the same licence as
the project it is derived from.

## No warranty

The software is provided "as is", without warranty of any kind, as described in the
Apache License 2.0. Use it at your own risk. The authors are not liable for any claim,
damage or loss arising from its use.

## Privacy

What the app does with your data is in [PRIVACY.md](PRIVACY.md), which is the same text
the app shows under Settings › Privacy Policy. In short: typing, learned words and
clipboard history stay on the device; there is no analytics; and the few features that
use the internet are named one by one, with what each one sends.

## Rights holders and contact

If you believe anything in this repository or in the app infringes your rights, please
[open an issue](https://github.com/BMCodz/bm-keyboard-store/issues) or contact the
developer through [GitHub](https://github.com/BMCodz) **before** filing a takedown.
Good-faith requests will be answered quickly, and the material in question will be
changed or removed.
