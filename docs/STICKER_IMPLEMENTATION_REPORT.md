# Sticker Packs — Implementation Report

This file tracks the port of the WMKeyboard sticker system into BMKeyboard.
It is updated at the end of every phase.

## Phase 0 — Audit and plan (approved)

- BMKeyboard: single `:app` module, package `org.iosclone.keyboard`, minSdk 26,
  target/compile 35, IME built with Android Views, Settings built with Compose.
- Findings: no sticker storage, import, media pipeline, IME browser or send
  negotiation existed. `EmojiStickerHelper` sent only rendered emoji PNGs and
  never granted URI permission. `file_paths.xml` did not expose sticker files.
- Plan approved with four decisions:
  1. Add Lottie 6.7.1 for Telegram `.tgs`.
  2. Full WebM support is required; do not discard `.webm` stickers.
  3. No separate ToolsBar sticker entry; the emoji panel tab is primary.
  4. Reuse one repository browser in Settings and the BMK store.
- No files were changed during Phase 0.

## Phase 1 — Core storage and media (this phase)

### Delivered

- `StickerFormat`: PNG, JPEG, GIF, static WebP, animated WebP, APNG, TGS,
  WebM, unknown. Static and animated WebP are deliberately distinct.
- `StickerFormatDetector`: pure-JVM magic/chunk sniffing, including APNG
  `acTL`, WebP `VP8X` animation flag, gzipped Lottie and EBML/WebM.
- `CustomSticker` / `StickerPack` / `ProcessedSticker`: the format is stored
  alongside the MIME type, so a format this device cannot render is still
  listed, exportable and re-importable.
- `StickerPackStore`: process-wide singleton, atomic `packs.json`, per-pack
  directories, 50-pack / 200-sticker limits, filename safety, state token and
  bidirectional reconcile. Formats are persisted; missing files are dropped
  and unreferenced files are swept. A manifest that fails to parse is treated
  as "unknown", never as "empty": the store does not adopt a half-read list and
  reconcile is not allowed to sweep directories on the strength of a bad read.
- `StickerArchive`: one safe ZIP reader. Entries are spilled to `eN.bin`;
  archive names are lookup keys only, never paths.
- `StickerPackArchive`: `.wmstickers` read/write using `org.json`, tolerant of
  top-level `stickers`, `file` vs `fileName`, `emojis` vs `keywords`, and
  path-shaped sources. Import writes every file under a freshly generated id.
- `StickerMediaProcessor`: stills become WebP (long edge 1024, 400 KB budget);
  GIF, animated WebP, APNG, TGS and WebM are preserved byte for byte. No
  animation is flattened merely because this device cannot draw it.
- `AnimatedWebpWriter`, `AnimatedWebpReader`, `AnimatedWebpToGif` and
  `KotlinGifEncoder`: pure-Kotlin media helpers ported from WMKeyboard. The
  native Rust encoder was not ported; GIF is the fallback format.
- `SecureTokenStore`: AES-256-GCM tokens keyed by the Android Keystore.
  The reference app kept the Telegram token in plain DataStore.
- Lottie 6.7.1 (Apache-2.0) added for `.tgs` rendering.
- Unit tests for format detection, storage, archive import, animated WebP
  containers, GIF encoding, media processing and AES-GCM.

### Storage layout

```
filesDir/stickers/
├── packs.json
└── <packId>/<stickerId>.<ext>
```

`packs.json` is versioned and written through `packs.json.part` + rename.
Every mutation saves immediately so the IME and Settings cannot diverge.
`stateToken()` is `length * 31 + lastModified`; `reloadIfChanged()` re-reads
only when the file changed.

### Format handling

| Source | Stored as | Animated | Render/send strategy |
|---|---|---|---|
| PNG / JPEG | WebP (1024 px long edge, ≤400 KB) | no | platform bitmap |
| static WebP | unchanged when conforming, else re-encoded | no | platform bitmap |
| GIF | unchanged | yes | platform `AnimatedImageDrawable`; send as GIF |
| animated WebP | unchanged | yes | platform animation; send as WebP or GIF fallback |
| APNG (Signal) | unchanged | yes | frame extraction/conversion later; never flattened at import |
| TGS (Telegram) | unchanged | yes | Lottie render → animated WebP later |
| WebM (Telegram) | unchanged | yes | dedicated decoder, see below |

A source over 12 MB is refused (`TooLarge`). Converted animations are capped
at 2 MB; source animations are kept whole within the 12 MB source cap.

## WebM support architecture

WebM is a first-class source format. Importing one writes the original bytes
and records `format = WEBM`, `mime = video/webm`, `animated = true`. Nothing
in the storage layer decodes, transcodes or discards it.

### 1. Capability probe

- Query `MediaCodecList` for a decoder for `video/x-vnd.on2.vp9`.
- Probe the actual device at runtime; do not assume VP9 or VP9-alpha support
  from the API level alone.
- Record the result per device. A missing decoder is a presentation
  limitation, not an import failure.

### 2. Playback pipeline

Two paths, chosen after the probe:

1. **Opaque VP9 (baseline)** — `MediaExtractor` + `MediaCodec` decode into an
   `ImageReader` surface; sample timestamps drive frame pacing. This works on
   devices with a VP9 decoder and shows the colour plane.
2. **VP9 + alpha (full)** — Matroska stores alpha as BlockAdditions beside the
   colour frame, which `MediaExtractor` does not expose. A dedicated
   `WebmAlphaDemuxer` (EBML/Matroska parser) splits the colour and alpha
   tracks; both are decoded with `MediaCodec` and combined into ARGB. This keeps
   transparency and is required for a true sticker look.

Rendering uses a `Drawable`/animation controller driven by `Choreographer`
with the container's timing, aspect ratio and loop count. It pauses when the
panel is not visible and reuses a small frame cache.

### 3. Caching and grid previews

- First successful decode is cached as an animated WebP derivative under
  `cacheDir/stickers/webm/<stickerId>.webp` for the grid and for apps that
  take WebP.
- The original `.webm` remains the source of truth and is never replaced.

### 4. Sending

Negotiate the target field's MIME types in this order:

1. `video/webm` when the target advertises it.
2. `image/webp.wasticker` / `image/webp` with a WebP derivative that preserves
   alpha and timing.
3. `image/gif` only when transparency and visual quality remain acceptable.
4. Otherwise keep the sticker, show a clear message, and fall back to the
   original file or clipboard. The sticker is never deleted.

### 5. Device limitations

- VP9 decoding is not universal; alpha-in-WebM is less universal still.
- The UI will state when the device cannot draw a WebM sticker and offer the
  original file/share path.
- A device/API capability matrix will be recorded in Phase 5 testing.

### 6. Dependency decision

Phase 1 introduces **no** WebM library. `MediaCodec`/`MediaExtractor` cover
opaque VP9; the alpha demuxer is a pure-Kotlin Matroska parser. If the alpha
path proves unreliable across the device matrix, the proposed fallback is a
dedicated NDK dependency (`libwebm` + `libvpx`, BSD/Apache-2.0) or FFmpeg
(LGPL) in its own phase, with APK-size and ABI impact measured first. This
report will be updated before any such dependency is added.

## Files created in Phase 1

Main:

```
app/src/main/java/org/iosclone/keyboard/stickers/StickerFormat.kt
app/src/main/java/org/iosclone/keyboard/stickers/StickerFormatDetector.kt
app/src/main/java/org/iosclone/keyboard/stickers/StickerLimits.kt
app/src/main/java/org/iosclone/keyboard/stickers/StickerModels.kt
app/src/main/java/org/iosclone/keyboard/stickers/StickerPackStore.kt
app/src/main/java/org/iosclone/keyboard/stickers/StickerArchive.kt
app/src/main/java/org/iosclone/keyboard/stickers/StickerPackArchive.kt
app/src/main/java/org/iosclone/keyboard/stickers/StickerMediaProcessor.kt
app/src/main/java/org/iosclone/keyboard/stickers/SecureTokenStore.kt
app/src/main/java/org/iosclone/keyboard/stickers/media/AnimatedWebpWriter.kt
app/src/main/java/org/iosclone/keyboard/stickers/media/AnimatedWebpReader.kt
app/src/main/java/org/iosclone/keyboard/stickers/media/AnimatedWebpToGif.kt
app/src/main/java/org/iosclone/keyboard/stickers/media/KotlinGifEncoder.kt
```

Tests:

```
app/src/test/java/org/iosclone/keyboard/stickers/StickerFormatDetectorTest.kt
app/src/test/java/org/iosclone/keyboard/stickers/StickerPackStoreTest.kt
app/src/test/java/org/iosclone/keyboard/stickers/StickerPackArchiveTest.kt
app/src/test/java/org/iosclone/keyboard/stickers/StickerMediaProcessorTest.kt
app/src/test/java/org/iosclone/keyboard/stickers/AesGcmCipherTest.kt
app/src/test/java/org/iosclone/keyboard/stickers/media/AnimatedWebpWriterTest.kt
app/src/test/java/org/iosclone/keyboard/stickers/media/AnimatedWebpToGifTest.kt
app/src/test/java/org/iosclone/keyboard/stickers/media/KotlinGifEncoderTest.kt
```

Docs:

```
docs/STICKER_LICENSES.md
docs/STICKER_IMPLEMENTATION_REPORT.md
```

## Files modified in Phase 1

```
app/build.gradle.kts        # Lottie 6.7.1 (Apache-2.0)
```

No existing source, resource, manifest or Gradle file other than
`app/build.gradle.kts` was touched.

## Test and build results

Run with the project's JDK 21 toolchain. The default JDK 25 is not usable for
Robolectric here: its instrumentation step rejects the JDK 25 class-file
version (`Unsupported class file major version 69`).

### Targeted sticker suite

```
.\gradlew.bat "-Dorg.gradle.java.home=...jdk-21..." \
  testDebugUnitTest --tests "org.iosclone.keyboard.stickers.*"
```

**BUILD SUCCESSFUL — 8 suites, 34 tests, 0 failures, 0 skipped.**

| Suite | Tests |
|---|---|
| `StickerFormatDetectorTest` | 6 |
| `StickerPackStoreTest` | 9 |
| `StickerPackArchiveTest` | 6 |
| `StickerMediaProcessorTest` | 4 |
| `AesGcmCipherTest` | 3 |
| `AnimatedWebpWriterTest` | 3 |
| `KotlinGifEncoderTest` | 2 |
| `AnimatedWebpToGifTest` | 1 |

### Full unit suite

**459 tests completed, 12 failed, 17 skipped.** All 12 failures are in suites
that predate this phase and none reference `org.iosclone.keyboard.stickers`:

- `AppLanguageTest.settingsShowNoEnglishInAnyLanguage` — existing untranslated
  Settings strings (`Active Theme`, `BM Store`, `Themes, fonts, sounds & stickers by BMCodz`).
- `CustomFontsTest` — 5 failures around font import/share/sheet.
- `TinyApkTest` — 6 failures around language download/delete flows.
- `V160Shots.customKeyFonts` — screenshot helper NPE.

These were not touched by Phase 1 and are left as-is. The full run regenerates
`docs/screenshots/*.png`; those generated changes were reverted so the Phase 1
change set stays scoped.

### Build

```
.\gradlew.bat "-Dorg.gradle.java.home=...jdk-21..." assembleDebug
```

**BUILD SUCCESSFUL.** The only warnings are pre-existing: AGP 8.5.2 tested up
to `compileSdk = 34` while the project uses 35, and the deprecated
`kotlinOptions` DSL in `app/build.gradle.kts`. Neither is introduced here.

## Remaining work

- **Phase 2**: `.wastickers`, bulk ZIP, Signal (crypto/protobuf), Telegram
  Bot API, community repository, staged preview/selection.
- **Phase 3**: Settings → Stickers management UI and repository browser.
- **Phase 4**: IME sticker tab and browser; Lottie `.tgs` rendering; WebM
  playback pipeline and capability probe.
- **Phase 5**: send negotiation, FileProvider paths, `grantUriPermission`,
  square WhatsApp/Messenger copy, WebM → WebP/GIF conversion.
- **Phase 6**: device matrix, performance, security review, final report.
