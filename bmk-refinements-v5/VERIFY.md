# What was checked, and what was not

## Checked here, outside Android

**Every anchor matches the project as it is now.** I rebuilt the current state from the
sources you sent: the 159-file `java.zip`, the ten v4 store files, and P1.1-P1.4 / P2.1-P2.2
applied to `BMKStoreScreen.kt` and `AudioHapticFeedback.kt`. All 40 hunks in `PATCHES.md`
were then applied to that tree by script, each with an assertion that its anchor appears
exactly once. All 40 matched exactly once. Afterwards every touched file still has balanced
braces, brackets and parentheses (counted with comments and string literals stripped), and
each file keeps its own line endings (the project mixes CRLF and LF files; the patch text
does not care, but a diff tool would).

**Why Play played the built-in click.** Traced in the code, not guessed:

1. `BMKSoundsPage.play(id)` sets `AudioHapticFeedback.soundPack = id` and calls `preview()`.
2. `preview()` calls `ensurePack(name)`. For a store pack that is not installed,
   `BMKSoundPacks.bmkSlots()` returns null (no folder), and `packRes[name]` is null too,
   because `packRes` only holds `soft`, `typewriter`, `mechanical`, `bubble`.
3. `ensurePack` therefore returns without loading anything, and `playKeystrokeSound` finds
   no sample for that pack and falls back to `standardSoundId`, the built-in iOS click.

That also explains the one exception: `typewriter` exists both as a built-in pack and as a
store entry, so its preview played the built-in typewriter and sounded right.

**Font choice for the app's own default.** Readex Pro Medium (98 KB, SIL OFL 1.1). Measured
from the font's own tables, against the system sans-serif the keyboard uses today
(Roboto: cap height 0.711 em, x-height 0.528 em):

| font | cap/em | x/em | Latin | Arabic | Polish | Turkish |
|---|---|---|---|---|---|---|
| Readex Pro Medium | 0.700 | 0.527 | yes | yes | yes | yes |
| Noto Sans Arabic Medium | 0.714 | 0.539 | yes | yes | yes | yes (no ₹, ±) |
| IBM Plex Sans Arabic Medium | 0.698 | 0.520 | yes | yes | **no (14 chars)** | **no (5 chars)** |
| Cairo SemiBold | 0.700 | 0.500 | yes | yes | yes | yes (no ₹) |

Readex Pro Medium is the closest match to the current lettering (0.527 vs 0.528 x-height,
0.700 vs 0.711 cap height) and covers Latin, Latin Extended (Polish, Turkish), Arabic,
Arabic-Indic digits and the symbol-page characters, so the default does not become a
redesign. IBM Plex Sans Arabic was the other candidate and was dropped: it has no Polish or
Turkish letters, which the keyboard offers as layouts. Cairo is heavier and reads larger,
which is exactly the complaint.

Because the bundled font covers Latin and Arabic only, `Motion.apply()` takes a script flag:
`IOSInputMethodService` passes false for Cyrillic, Ukrainian, Hindi, Thai and the CJK
layouts, and those keep the phone's font exactly as today.

**What the store costs per open.** The live manifest (fetched 2026-12-16 01:11 EET, with a
cache-busting query) lists 22 themes, 17 fonts, 7 sounds and 14 stickers, so one visit
fetches the manifest plus 60 descriptors: 61 requests, each with its own connection. That is
the slowness you noticed, and it is what the cache removes. The same fetch also showed the
raw GitHub endpoint serving a stale copy without the query string (an older manifest with
empty `fonts` and `sounds`), which is another reason a manual Refresh is worth keeping.

**The samples are playable.** All seven store packs' `tap.ogg` files are Ogg Vorbis, about
4.1-4.4 KB, so `MediaPlayer` can play them and the one-time preview download is a few KB.

**Nothing on GitHub was touched.** No repo write, no commit, no push. `manifest.json` and
the store assets are unchanged.

## Not verified, because this machine has no Android SDK

- That any of this compiles. `assembleDebug` is yours to run.
- That `MediaPlayer` plays the Ogg samples on the phone, and how quickly the first Play of a
  not-yet-installed pack starts (it downloads ~4 KB, then plays).
- That `Typeface.createFromAsset` loads the bundled font on the device, and that it looks
  right on the keys. The `try/catch` falls back to the system font if the asset is missing,
  so a wrong path shows up as "nothing changed", not as a crash.
- That the 90% first-use size is the right number for Cairo in your hand. It is one constant
  (`BMK_STORE_FONT_SCALE` in `BMKStoreScreen.kt`) if you want it at 85% or 95%.
- That the Settings slider redraws the keyboard as smoothly as the other sliders; it uses
  the same preference listener and the same `Motion` push as Key Font, which does.
- Audio focus and volume for the preview: it uses `USAGE_MEDIA` + `CONTENT_TYPE_SONIFICATION`
  like the keyboard's `SoundPool`, but on a `MediaPlayer`.

## Decisions left to you

1. **90% for a store font's first Use.** One number, in `BMK_STORE_FONT_SCALE`. The other
   option is a per-font value in each store descriptor (`"keyScale": 88`), which needs the
   store repo edited and `BMKFontPack` extended; that is a bigger change and I did not do it.
2. **Readex Pro Medium as the app's default.** If you would rather ship Cairo or IBM Plex
   Sans Arabic, it is one file: replace `assets/fonts/BMKDefault-Medium.ttf`. Cairo reads
   larger at the same size (so 90-95% as the default), IBM Plex Sans Arabic loses Polish and
   Turkish letters.
3. **Where the size control lives.** Only in Settings › Appearance & Style, plus a one-line
   pointer on the Fonts tab. An inline -/+ control on the Fonts tab is possible; it is a
   second place writing the same preference.
4. **Cache lifetime.** Six hours, in `BMKStoreCache.TTL_MS`, with the header's Refresh always
   available. Shorter means fresher lists and more requests; longer means fewer requests and
   older lists.
