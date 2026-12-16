# Paste this into the VS Code agent, with the unzipped folder next to the project

You are applying a small set of refinements to the BM Keyboard Android project, on top
of the v4 store work that is already in place (10 new store files, P1.1-P1.4 in
`BMKStoreScreen.kt`, P2.1-P2.2 in `AudioHapticFeedback.kt`).

The four things the user asked for, after using the store on his phone:

1. Key labels are too large once a store font is applied, and there is no way to
   change the size. Fix: a "Key Label Size" slider in Settings › Appearance & Style,
   and a first-use size of 90% for a store font so it does not arrive looking huge.
2. The "Default" key font is the phone's own system typeface. Fix: the app ships its
   own default font and `"system"` resolves to it. Other scripts keep the system font.
3. Play in the Sounds tab played the built-in click for every pack that was not
   installed yet. Fix: Play plays the pack's own tap sample, installed or not.
4. Every visit to the store re-downloaded the whole catalog. Fix: the catalog is kept
   on disk and reused for 6 hours, the header's Refresh forces a network reload, and
   the font/sound packs themselves still download only on Get.

Nothing here has been compiled. It was written against the sources in `java.zip` plus
the v4 changes, and the checks in `VERIFY.md` were run outside Android. Do not call it
working, drop-in or tested until `assembleDebug` passes and the checks in step 5 pass.

## Step 0 - read only, no edits, report before continuing

```bash
cd <project root>
grep -n 'private var fontChoice' app/src/main/java/org/iosclone/keyboard/view/Motion.kt
grep -n 'fun typefaceFor' app/src/main/java/org/iosclone/keyboard/view/Motion.kt
grep -n 'private fun drawLabel' -A 3 app/src/main/java/org/iosclone/keyboard/view/IOSKeyboardView.kt
grep -n 'var keyFont' -A 3 app/src/main/java/org/iosclone/keyboard/settings/KeyboardPreferences.kt
grep -n 'SettingSpec("backgroundDim"' app/src/main/java/org/iosclone/keyboard/settings/SettingsRegistry.kt
grep -n '"backgroundDim" -> prefs.backgroundDim' app/src/main/java/org/iosclone/keyboard/settings/SettingsRegistry.kt
grep -n 'Motion.apply(preferences.animationSpeed' app/src/main/java/org/iosclone/keyboard/service/IOSInputMethodService.kt
grep -n 'Motion.apply(prefs.animationSpeed' app/src/main/java/org/iosclone/keyboard/settings/ui/AppearanceSettings.kt
grep -n 'fun bmkFetchManifest' -A 2 app/src/main/java/org/iosclone/keyboard/store/BMKThemeRepository.kt
grep -n 'fun bmkFetchFontPacks' app/src/main/java/org/iosclone/keyboard/store/BMKFontRepository.kt
grep -n 'fun bmkFetchSoundPacks' app/src/main/java/org/iosclone/keyboard/store/BMKSoundRepository.kt
grep -n 'LaunchedEffect(Unit)' app/src/main/java/org/iosclone/keyboard/store/BMKStoreScreen.kt
grep -n 'val player = remember { AudioHapticFeedback' -A 5 app/src/main/java/org/iosclone/keyboard/store/BMKSoundsPage.kt
grep -n 'Text("System"' app/src/main/java/org/iosclone/keyboard/store/BMKFontsPage.kt
ls app/src/main/assets/
```

What to expect:

- `Motion.kt`: `private var fontChoice = "system"` (not `""`), and
  `fun typefaceFor(choice: String): Typeface` with one parameter.
- `BMKStoreScreen.kt`: `LaunchedEffect(Unit)`, `onSettings = onOpenRepositories` twice,
  and the `StoreLoad(...)` with fonts and sounds already in it.
- `BMKSoundsPage.kt`: the `fun play(id: String)` block.
- `BMKFontsPage.kt`: `Text("System", ...)` in the Default row.
- `app/src/main/assets/` exists (dictionaries, i18n, packs_index.json).

If any of those is already changed, stop and show me: someone else has edited the file.

## Step 1 - add the four new files, no overwrites

```
app/src/main/java/org/iosclone/keyboard/store/BMKStoreCache.kt
app/src/main/java/org/iosclone/keyboard/store/BMKSoundPreviewPlayer.kt
app/src/main/assets/fonts/BMKDefault-Medium.ttf
app/src/main/assets/fonts/OFL-ReadexPro.txt
```

They are in `new-files/` in this folder, same paths. If any of these paths already
exists, stop and show me.

## Step 2 - apply the patches

Apply every hunk in `PATCHES.md`, top to bottom within each file. Rules:

- Match the anchor exactly. If one does not match, stop and show me which one; do not
  rewrite the patch by hand.
- Do not change `BMKStoreGuard`, `BMKStoreHttp` or `AudioHapticFeedback` in this pass.
  The v4 defensive download checks (pinned origin, id pattern, byte caps) stay as they
  are. The cache sits in front of the same downloads, it does not replace them.
- Do not make the store download font or sound packs while the catalog loads. Only the
  JSON descriptors are cached and reused; a pack still downloads on Get.
- Do not remove `prefs.keyLabelScaleSet` handling: a size the user set by hand must
  never be changed by applying a font.
- Do not add a second key-sound call site, and do not change `prefs.soundPack` or
  `prefs.soundEnabled` behaviour.
- Do not edit `manifest.json` or the store repo, and do not push anything.

## Step 3 - build

```bash
./gradlew.bat :app:assembleDebug
```

If it fails, send the first real error with its file and line. Likely first-time issues,
in this order: a missing import in `BMKSoundsPage.kt` (`rememberCoroutineScope`,
`launch`), `Typeface.createFromAsset` argument, or a Compose signature change in the two
top bars of `BMKStoreScreen.kt`.

## Step 4 - what changed, in one paragraph each

Report which hunks applied cleanly, the build result, and anything you had to change that
is not in `PATCHES.md`.

## Step 5 - checks on the phone (only after the build passes)

1. Settings › Appearance & Style shows **Key Label Size** at 100%. Open the keyboard
   with the settings screen behind it: dragging it changes the letters live.
2. Store › Fonts, Use on Cairo (or any font). The keys change font **and** the size
   becomes 90%. Move the slider to 120%: the letters grow. Use on Default: the keys go
   back to the app's own lettering at 100%, and the slider stays at 120% if you moved it
   by hand.
3. With the keyboard on the default font, the letters should look like before but not
   identical (the app now ships Readex Pro instead of the phone's sans-serif). A Russian
   keyboard should still use the phone's font.
4. Store › Sounds: Play on a pack you have **not** installed (marimba, glass-tap,
   bubble-pop, soft-click). You should hear that pack, not the built-in click. Then Get
   and Use: typing sounds the same as the preview.
5. Leave the Store (back arrow) and open it again: the lists appear at once. Turn on
   airplane mode and open it again: the lists still appear. Tap the header's Refresh with
   airplane mode on: the lists stay, no error screen.
6. With a connection, tap Refresh: the spinner runs and the lists reload from the
   network.

Report each one as pass or fail, with the phone model and Android version.
