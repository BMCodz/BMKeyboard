# Sticker system — third-party notices

The sticker subsystem ports code and behaviour from
[WMKeyboard](https://github.com/wasi-master/wmkeyboard). Keep these notices
with the derived files.

## WMKeyboard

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

Derived files:

- `app/src/main/java/org/iosclone/keyboard/stickers/StickerArchive.kt`
- `app/src/main/java/org/iosclone/keyboard/stickers/StickerPackArchive.kt`
- `app/src/main/java/org/iosclone/keyboard/stickers/StickerPackStore.kt`
- `app/src/main/java/org/iosclone/keyboard/stickers/StickerModels.kt`
- `app/src/main/java/org/iosclone/keyboard/stickers/media/AnimatedWebpWriter.kt`
- `app/src/main/java/org/iosclone/keyboard/stickers/media/AnimatedWebpReader.kt`
- `app/src/main/java/org/iosclone/keyboard/stickers/media/AnimatedWebpToGif.kt`
- `app/src/main/java/org/iosclone/keyboard/stickers/media/KotlinGifEncoder.kt`

## Lottie

`com.airbnb.android:lottie:6.7.1` — Apache License 2.0.
Used to draw Telegram `.tgs` (gzipped Lottie JSON) animations.

## AndroidX / Jetpack Compose / Kotlin

Apache License 2.0; see the project's existing dependency notices.
