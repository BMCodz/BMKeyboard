# Paste this into the VS Code agent, with the unzipped folder next to the project

You are wiring the Fonts and Sounds tabs of the BM Keyboard store. The package
you have was written against the sources in `java.zip` (159 `.kt` files under
`java/org/iosclone/keyboard/`). It has never been compiled. Do not describe it as
working, drop-in, or tested until `assembleDebug` passes and the checks in step 4
pass.

## Step 0 - read only, no edits, report before continuing

Run these and send me the output. Do not modify anything yet.

```bash
cd <project root>

# 1. the store screen the patch anchors on
grep -n "private data class StoreLoad" -A 8 app/src/main/java/org/iosclone/keyboard/store/BMKStoreScreen.kt
grep -n "var appliedId by remember" app/src/main/java/org/iosclone/keyboard/store/BMKStoreScreen.kt
grep -n "StoreLoad(installed to list" app/src/main/java/org/iosclone/keyboard/store/BMKStoreScreen.kt
grep -n "else -> BMKPlaceholderPage" app/src/main/java/org/iosclone/keyboard/store/BMKStoreScreen.kt

# 2. the sound path the patch anchors on
grep -n "private fun ensurePack" -A 8 app/src/main/java/org/iosclone/keyboard/audio/AudioHapticFeedback.kt
grep -n "val idx = when (type)" app/src/main/java/org/iosclone/keyboard/audio/AudioHapticFeedback.kt

# 3. the font importer and preferences the new files call
grep -n "fun importBytes\|fun fileFor\|fun delete\|data class Font" app/src/main/java/org/iosclone/keyboard/settings/CustomFonts.kt
grep -n "var keyFont\|var soundPack\|var soundEnabled\|var soundVolume" app/src/main/java/org/iosclone/keyboard/settings/KeyboardPreferences.kt

# 4. confirm the keyboard already plays sounds in one place
grep -n "playFeedback\|soundFor(" app/src/main/java/org/iosclone/keyboard/view/IOSKeyboardView.kt

# 5. what is in the store repo right now
curl -s https://raw.githubusercontent.com/BMCodz/bm-keyboard-store/main/manifest.json | head -60
```

What I expect, and what to do if it differs:

- `StoreLoad`, `appliedId`, `StoreLoad(installed to list`, `else -> BMKPlaceholderPage`
  all present in `BMKStoreScreen.kt`. If `StoreLoad` already has font/sound fields,
  someone else edited this file: stop and show me.
- `ensurePack` in `AudioHapticFeedback.kt` matching the quoted version in
  `PATCHES.md` P2.1. If it already handles a folder under `filesDir`, stop.
- `CustomFonts.importBytes(context, bytes, suggestedName)` present. It is the
  function the new font code calls. If it is missing or has a different
  signature, stop and show me; do not write your own importer.
- `IOSKeyboardView` calling `playFeedback(soundFor(key))`. This is why no change
  is needed in `IOSInputMethodService` or in the key handling: sounds already play
  on key down, and the delete key repeats. If your `IOSKeyboardView` does not do
  this, stop and show me.
- In the manifest, `"fonts"` and `"sounds"`. If they are still empty arrays, the
  two tabs will look empty after this work: that is expected, and it is a repo
  edit (PATCHES.md P5), not an app change.

## Step 1 - copy the new files

From this package into the project, same paths:

```
app/src/main/java/org/iosclone/keyboard/store/BMKStoreGuard.kt
app/src/main/java/org/iosclone/keyboard/store/BMKStoreHttp.kt
app/src/main/java/org/iosclone/keyboard/store/BMKFontPack.kt
app/src/main/java/org/iosclone/keyboard/store/BMKFontRepository.kt
app/src/main/java/org/iosclone/keyboard/store/BMKFontsPage.kt
app/src/main/java/org/iosclone/keyboard/store/BMKSoundPack.kt
app/src/main/java/org/iosclone/keyboard/store/BMKSoundRepository.kt
app/src/main/java/org/iosclone/keyboard/store/BMKSoundsPage.kt
app/src/main/java/org/iosclone/keyboard/store/BMKStorePreview.kt
app/src/main/java/org/iosclone/keyboard/audio/BMKSoundPacks.kt
```

None of them replaces an existing file. If any of these paths already exists,
stop and show me.

## Step 2 - the two patches

Apply `PATCHES.md` P1 (four edits in `BMKStoreScreen.kt`) and P2 (two edits in
`AudioHapticFeedback.kt`). P3 and P4 are optional; apply them only if I ask.

Rules while applying them:

- Match the anchor text exactly. If an anchor does not match, stop; do not
  "fix" the patch by hand.
- Do not add key-sound hooks to `IOSInputMethodService` or `IOSKeyboardView`. The
  keyboard already plays sounds; a second call site would double every click.
- Do not add a preference for turning key sounds on or off. `prefs.soundEnabled`
  already exists and is already honoured.
- Do not relax `BMKStoreGuard` (pinned origin, id pattern, byte caps) and do not
  route these downloads through `BMKThemeRepository.bmkHttpGet`.

## Step 3 - build

```bash
./gradlew :app:assembleDebug
```

If it fails, send me the first 40 lines of the error. Likely first-time issues, in
this order: a Compose import missing in one of the two page files, or
`CustomFonts.importBytes` having a different signature in your tree.

## Step 4 - checks on the phone (only after the build passes)

1. Store › Fonts shows the 17 fonts (after P5) or "No fonts in the store yet".
2. Get on Cairo: the card says Remove. Open the keyboard: it still uses the old
   font, because Get writes nothing.
3. Use on Cairo: the keys change font within a moment, with the keyboard open.
4. Use on System: the keys go back. Remove on Cairo: it disappears from the list
   and from Key Font.
5. Store › Sounds: Play on Marimba is audible with the keyboard's sound toggle
   off. Use: type and listen. Then turn Keystroke Sounds off in Settings and
   confirm the pack goes quiet rather than forcing itself on.
6. Delete key held down repeats the pack's delete sound; a letter long-press
   plays no sound (only the haptic), which is how the keyboard already behaves.

Report each one as pass or fail, with the phone model and Android version.

## Step 5 - report back

Tell me: which patches applied cleanly, the build result, the step 4 results, and
anything you had to change that is not in `PATCHES.md`. If you had to change
something, say exactly what and why; do not quietly adapt the code.
