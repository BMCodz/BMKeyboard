# Three edits in existing files, one of them optional

The ten new files under `app/src/main/java/...` are already in place in this
folder. Copy them in first, then apply the patches below.

Every anchor below is quoted from the source archive you sent (159 `.kt` files
under `java/org/iosclone/keyboard/`, no Gradle files, no `res/`, no manifest).
If an anchor does not match your project exactly, stop and say which one; do not
improvise around it.

Nothing here has been compiled. This is a source-matched draft: the code was
written against the files you sent, and the checks in "What was verified" were
run outside Android, on the store assets and on the font/sound formats.

---

## P1 - `store/BMKStoreScreen.kt` (the two tabs)

### P1.1 `StoreLoad` (line 100)

Replace the whole data class:

```kotlin
/** One background load of both store halves, so the tabs appear together. */
private data class StoreLoad(
    val themes: Pair<Set<String>, List<BMKTheme>>,
    val stickers: List<BMKStickerPack>,
    val installedStickers: Set<String>,
    val fonts: List<BMKFontPack>,
    val installedFonts: Map<String, String>,
    val activeFont: String,
    val sounds: List<BMKSoundPack>,
    val installedSounds: Set<String>,
    val activeSound: String,
    val keySoundsOn: Boolean,
)
```

`installedFonts` maps a store font id to the CustomFonts choice value it was
imported as (`custom:Cairo.ttf`), because the file CustomFonts keeps is named
after the font, not after the store entry.

### P1.2 state (line 159, right after `var appliedId = ...`)

```kotlin
    var remoteFonts by remember { mutableStateOf<List<BMKFontPack>>(emptyList()) }
    var installedFonts by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var activeFont by remember { mutableStateOf(prefs.keyFont) }
    var remoteSounds by remember { mutableStateOf<List<BMKSoundPack>>(emptyList()) }
    var installedSounds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var activeSound by remember { mutableStateOf(prefs.soundPack) }
    var keySoundsOn by remember { mutableStateOf(prefs.soundEnabled) }
    var busyAddonIds by remember { mutableStateOf<Set<String>>(emptySet()) }
```

This block has to sit after `val prefs = remember { KeyboardPreferences(context) }`
(it does: that line is 161-162 today, `appliedId` is 159).

### P1.3 the load effect (lines 169-198)

Inside `withContext(Dispatchers.IO)`, after the `installedStickers` block and
before `StoreLoad(...)`, add:

```kotlin
                // Fonts and sounds ride the same manifest; one broken entry is skipped.
                val fontPacks = BMKFontRepository.bmkFetchFontPacks(manifest).getOrElse { emptyList() }
                val fontInstalls = BMKFontRepository.bmkInstalledFonts(context)
                val soundPacks = BMKSoundRepository.bmkFetchSoundPacks(manifest).getOrElse { emptyList() }
                val soundInstalls = BMKSoundRepository.bmkInstalledSoundIds(context)
                val activeFontNow = prefs.keyFont
                val activeSoundNow = prefs.soundPack
                val soundsOnNow = prefs.soundEnabled
```

and replace `StoreLoad(installed to list, stickers, installedStickers)` with:

```kotlin
                StoreLoad(
                    installed to list, stickers, installedStickers,
                    fontPacks, fontInstalls, activeFontNow,
                    soundPacks, soundInstalls, activeSoundNow, soundsOnNow,
                )
```

After the block, next to `installedStickerIds = result.installedStickers`, add:

```kotlin
            remoteFonts = result.fonts
            installedFonts = result.installedFonts
            activeFont = result.activeFont
            remoteSounds = result.sounds
            installedSounds = result.installedSounds
            activeSound = result.activeSound
            keySoundsOn = result.keySoundsOn
```

### P1.4 the pager (the `when (page)` at lines 259-328)

Keep `0 ->` (themes) and `3 ->` (stickers) exactly as they are. Insert `1 ->` and
`2 ->` before the final `else -> BMKPlaceholderPage(...)`, which stays:

```kotlin
                    1 -> BMKFontsPage(
                        packs = remoteFonts,
                        installed = installedFonts,
                        activeFontId = activeFont,
                        defaultActive = activeFont == "system",
                        busyIds = busyAddonIds,
                        loading = loading,
                        errorMsg = errorMsg,
                        dark = dark,
                        onUseDefault = {
                            prefs.keyFont = "system"
                            activeFont = "system"
                        },
                        onInstall = { pack ->
                            busyAddonIds = busyAddonIds + pack.id
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    BMKFontRepository.bmkInstallFont(context, pack)
                                }
                                busyAddonIds = busyAddonIds - pack.id
                                res.onSuccess { fontId ->
                                    installedFonts = installedFonts + (pack.id to fontId)
                                    android.widget.Toast.makeText(context, "${pack.name} installed", android.widget.Toast.LENGTH_SHORT).show()
                                }.onFailure { e ->
                                    android.widget.Toast.makeText(context, "Install failed: ${e.message ?: "unknown error"}", android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        onUninstall = { pack ->
                            busyAddonIds = busyAddonIds + pack.id
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    BMKFontRepository.bmkUninstallFont(context, pack.id)
                                }
                                busyAddonIds = busyAddonIds - pack.id
                                res.onSuccess {
                                    val wasActive = installedFonts[pack.id] != null && installedFonts[pack.id] == activeFont
                                    installedFonts = installedFonts - pack.id
                                    if (wasActive) {
                                        prefs.keyFont = "system"
                                        activeFont = "system"
                                    }
                                }.onFailure { e ->
                                    android.widget.Toast.makeText(context, "Remove failed: ${e.message ?: "unknown error"}", android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        onUse = { pack ->
                            val fontId = installedFonts[pack.id]
                            if (fontId != null) {
                                prefs.keyFont = fontId
                                activeFont = fontId
                            }
                        },
                    )
                    2 -> BMKSoundsPage(
                        packs = remoteSounds,
                        installedIds = installedSounds,
                        activeId = activeSound,
                        defaultActive = activeSound == "ios",
                        soundsEnabled = keySoundsOn,
                        volumePercent = prefs.soundVolume,
                        busyIds = busyAddonIds,
                        loading = loading,
                        errorMsg = errorMsg,
                        dark = dark,
                        onUseDefault = {
                            prefs.soundPack = "ios"
                            activeSound = "ios"
                        },
                        onInstall = { pack ->
                            busyAddonIds = busyAddonIds + pack.id
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    BMKSoundRepository.bmkInstallSound(context, pack)
                                }
                                busyAddonIds = busyAddonIds - pack.id
                                res.onSuccess {
                                    installedSounds = installedSounds + pack.id
                                    android.widget.Toast.makeText(context, "${pack.name} installed", android.widget.Toast.LENGTH_SHORT).show()
                                }.onFailure { e ->
                                    android.widget.Toast.makeText(context, "Install failed: ${e.message ?: "unknown error"}", android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        onUninstall = { pack ->
                            busyAddonIds = busyAddonIds + pack.id
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    BMKSoundRepository.bmkUninstallSound(context, pack.id)
                                }
                                busyAddonIds = busyAddonIds - pack.id
                                res.onSuccess {
                                    val wasActive = pack.id in installedSounds && activeSound == pack.id
                                    installedSounds = installedSounds - pack.id
                                    if (wasActive) {
                                        prefs.soundPack = "ios"
                                        activeSound = "ios"
                                    }
                                }.onFailure { e ->
                                    android.widget.Toast.makeText(context, "Remove failed: ${e.message ?: "unknown error"}", android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        onUse = { pack ->
                            // The only place a downloaded pack becomes active. It does not
                            // touch prefs.soundEnabled, so a muted keyboard stays muted.
                            prefs.soundPack = pack.id
                            activeSound = pack.id
                        },
                    )
```

`scope`, `context`, `prefs`, `loading`, `errorMsg` and `dark` all already exist in
that composable; no new imports are needed, because the new files are in the same
package (`org.iosclone.keyboard.store`).

Three choices here are deliberate:

- **Get writes no preference.** Installing a font or a pack changes nothing about
  the keyboard.
- **Use is a separate tap and writes exactly one preference** (`keyFont` for a
  font, `soundPack` for a pack). It never turns keystroke sounds on.
- **Play is its own tap** and lives inside `BMKSoundsPage`, so a pack can be heard
  before it is installed.

---

## P2 - `audio/AudioHapticFeedback.kt` (make a downloaded pack playable)

This is the whole reason the store needs no changes in `IOSInputMethodService` or
`IOSKeyboardView`: the keyboard already plays sounds in one place, on key down,
through this class (`IOSKeyboardView.playFeedback(soundFor(key))`, with the delete
key repeating through `backspaceRepeatRunnable`). Teaching this class about
downloaded packs is enough, and it inherits volume, the on/off switch, the repeat
rate and the long-press behaviour for free.

### P2.1 `ensurePack` (line 48) - replace the whole function

```kotlin
    private fun ensurePack(name: String) {
        val pool = soundPool ?: return
        if (packIds.containsKey(name)) return
        // A pack installed from the Store wins over a built-in one with the same id.
        val files = BMKSoundPacks.bmkSlots(context, name)
        if (files != null) {
            try { packIds[name] = IntArray(3) { pool.load(files[it].absolutePath, 1) } } catch (e: Exception) { Log.w(tag, "Store sound pack $name failed", e) }
            return
        }
        val res = packRes[name] ?: return
        try { packIds[name] = IntArray(3) { pool.load(context, res[it], 1) } } catch (e: Exception) { Log.w(tag, "Sound pack $name failed", e) }
    }
```

`BMKSoundPacks` is in the same package (`org.iosclone.keyboard.audio`), so no
import line is needed.

### P2.2 `playKeystrokeSound` (line 136) - one line before `val idx`

Anchor (unique: the other `val idx` at line 273 has no `volume` line above it):

```kotlin
        val volume = (volumePercent.coerceIn(1, 100) / 100f)

        val idx = when (type) { SoundType.STANDARD -> 0; SoundType.DELETE -> 1; SoundType.RETURN_SPACE -> 2 }
```

Insert between them:

```kotlin
        // A pack used while the keyboard is already open may not be loaded yet.
        if (soundPack != "ios" && !packIds.containsKey(soundPack)) ensurePack(soundPack)

```

That is the only change the keyboard needs. `prefs.soundPack` is already pushed
into this object by `IOSInputMethodService.applyNonVisualSettings()` (line 189),
and that runs again on every preference change, so Use takes effect on the next
key press even with the keyboard open.

---

## P3 - optional: show a downloaded pack's name in Settings

Without this, Settings › Sound & Haptics › Sound shows the raw id (`marimba`)
instead of the pack's title when a store pack is in use. Nothing breaks; it just
reads badly.

In `settings/ui/BMKSettingsScreen.kt`:

1. Line 1349, the signature:

```kotlin
private fun labelForChoice(key: String, value: String): String = when (key) {
```

becomes

```kotlin
private fun labelForChoice(key: String, value: String, context: Context? = null): String = when (key) {
```

2. In its `"soundPack" ->` branch, the `else ->` arm:

```kotlin
        "ios" -> "iOS"; "soft" -> "Soft"; "typewriter" -> "Typewriter"; "mechanical" -> "Mechanical"; "bubble" -> "Bubble"; else -> value
```

becomes

```kotlin
        "ios" -> "iOS"; "soft" -> "Soft"; "typewriter" -> "Typewriter"; "mechanical" -> "Mechanical"; "bubble" -> "Bubble"
        else -> context?.let { org.iosclone.keyboard.audio.BMKSoundPacks.bmkDisplayName(it, value) } ?: value
```

3. The two call sites in `BMKRegistryCard` (lines 1163 and 1167) get `context`:

```kotlin
                        trailingText = readChoice(prefs, spec.key)?.let { labelForChoice(spec.key, it, context) }?.takeIf { it.isNotBlank() },
```

```kotlin
                                selectedIndex = options.indexOfFirst { it == labelForChoice(spec.key, readChoice(prefs, spec.key) ?: "", context) },
```

`Context` is already imported in that file, and `context` is already a local in
`BMKRegistryCard` (`val context = LocalContext.current`).

---

## P4 - optional: make the built-in Sound & Haptics page reachable

Right now the only way to open Settings › Sound & Haptics is the search box; the
main Settings list has no row for it. If you want the store's "iOS (built-in)"
row and the volume/pattern settings to be reachable normally, add one row to the
`"KEYBOARD & TYPING"` section of `BMKMainPage` (line ~409):

```kotlin
                    BMKRowItem("Sound & Haptics", "sounds", Icons.Filled.Star, AccentBlue),
```

`"sounds"` already maps to `SettingCategory.SOUNDS_HAPTICS` in `BMKSubpage`. Use
any icon you prefer; `Star` is only a placeholder.

---

## P5 - the store repo (not the app)

The live `manifest.json` today is version 1.1.0 with

```json
 "fonts": [],
 "sounds": [],
```

so both new tabs will show "No fonts in the store yet" / "No sound packs in the
store yet" until the two arrays are filled. The descriptors and the asset files
are already in the repo (I checked every one of the 24 entries over HTTPS). So
this is a repo edit only:

1. In `manifest.json`, set

```json
 "fonts": ["fonts/amiri/amiri.json", "fonts/cairo/cairo.json", "..."],
 "sounds": ["sounds/soft-click/soft-click.json", "sounds/marimba/marimba.json", "..."]
```

using the 17 font and 7 sound paths in the add-ons bundle's
`manifest-entries.json`, bump `version`, and leave `themes`, `stickers` and
`baseUrl` alone (`baseUrl` is
`https://raw.githubusercontent.com/BMCodz/bm-keyboard-store/main/`).

2. Nothing else. Old app versions ignore the two arrays.

---

## What the download code refuses, on purpose

`BMKStoreGuard` and `BMKStoreHttp` are the only thing between remote JSON and the
device's file system. Keep them as they are:

- **Origin is pinned, not taken from the document.** Downloads are only accepted
  from `https://raw.githubusercontent.com/BMCodz/bm-keyboard-store/...`: same
  scheme, host, effective port 443 and repo path prefix. A manifest that sets
  `baseUrl` anywhere else has its entries dropped, because the resolved URL fails
  the same check. A blank `baseUrl` falls back to the pinned base.
- **Redirects are checked before each request.** Auto-follow is off; at most three
  hops, and every hop must pass the same origin check before the next request is
  made. An off-origin hop is refused, not followed.
- **Ids** must match `^[a-z0-9][a-z0-9_-]{0,63}$`. No dots, slashes or leading
  dash, so an id cannot climb out of its folder. Entries that fail are skipped.
- **Size** is capped per kind (256 KB JSON, 2 MB font, 512 KB sound, 4 MB
  preview), checked from `Content-Length` and again while streaming. Nothing is
  written until the whole body is inside the cap.
- **Content** is checked before it is stored: an sfnt header for fonts, an
  Ogg/ID3/MPEG frame header for sounds. An HTML error page fails instead of being
  saved as a `.ttf`.
- **Writes** go through `childOf()`, which canonicalises the path and refuses a
  parent other than the intended folder. Fonts are handed to
  `CustomFonts.importBytes` (which runs its own structural and cmap checks and
  writes into `filesDir/key_fonts`); sound packs go into
  `filesDir/bmkSounds/<id>` and nowhere else, through a staging folder that is
  renamed into place.
- **Counts** are capped at 200 entries per manifest array.

One limit worth knowing: the manifest itself is still fetched with the store's
existing `BMKThemeRepository.bmkHttpGet` (redirects followed automatically, not
pinned). That is unchanged from today. The pin above applies to everything the
manifest points at, so a hijacked manifest still cannot pull a font or a sound
from another host.

---

## Known edges, kept small on purpose

- `CustomFonts.importBytes` reuses a byte-identical font that is already imported.
  So if you had imported Cairo by hand in Key Font before, Get attaches to that
  same file and Remove deletes it. Same font, one copy, no duplicate.
- The store caps a font download at 2 MB; `CustomFonts` itself allows 10 MB. None
  of the 17 store fonts is near either limit (largest is 431 KB).
- A shared setup link carries `sound_pack`; on a phone where that pack is not
  installed, `ensurePack` loads nothing and the built-in clicks play. No crash.
- Removing a pack that the open keyboard is using resets `prefs.soundPack` to
  `"ios"`, which the keyboard picks up through its existing preference listener.

## What was verified here, and what was not

Verified, outside Android:

- Every one of the 24 store entries (17 fonts, 7 sounds) in the add-ons bundle
  resolves at its live `raw.githubusercontent.com` URL: descriptor, preview, font
  file, and all five sound files. 0 failures.
- All 17 `.ttf` files pass the exact checks `CustomFonts` runs before it keeps a
  font: sfnt magic, table directory with `cmap` + `glyf`/`CFF `, and a `cmap`
  that maps `a e m A Z`. So `CustomFonts.importBytes` will not reject them with
  `NOT_A_FONT` or `NO_LETTERS`.
- Every sound file is Ogg (`OggS`), 4.1-4.4 KB, well under the 512 KB cap; the
  largest font is 431 KB, under the 2 MB cap.
- The live manifest's `baseUrl` has a trailing slash and still joins correctly
  with the guard's path join.

Not verified, because the archive has no Gradle files, no `res/` and no
`AndroidManifest.xml`:

- That any of this compiles. `AudioHapticFeedback` references `R.raw.*` and
  `IOSKeyboardView` references drawables, so the archive is a partial source drop.
- That a downloaded pack actually plays on a phone (SoundPool loading a file path,
  the first-tap gap before a pack finishes loading).
- That a store font reaches the keys on a device: the path is
  `prefs.keyFont = "custom:<file>"` -> `IOSInputMethodService.refreshFromPrefs`
  -> `Motion.apply` -> `Motion.typefaceFor` -> `keyTypeface`, and each step is
  read from your source, but it has not been run.

The build and the on-device checks are the next step, and they are yours to run:
`./gradlew :app:assembleDebug`, then the five checks in `PROMPT.md` step 4.
