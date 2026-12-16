# BM Keyboard - v5 font default revert (match the Settings page)

Applies on top of the v5 package you already applied. Four code files, one wording file, two
asset files. Nothing here is compiled or device-tested; the anchors are quoted from the v5
patches and the pre-v5 source.

## Why

Basem rejected Readex Pro and pointed at the font the Settings page uses. That page does not
have a font of its own:

- `SettingsTheme.kt` calls `MaterialTheme(colorScheme = ...)` with no `typography`, so every
  Compose text style falls back to `FontFamily.Default`.
- No screen sets a family: the only explicit families in `settings/` are two
  `FontFamily.Monospace` text fields in `ExtraSettings.kt` (a hex colour field and the layout
  text editor).
- Nothing in the app loads a bundled text font: no `R.font`, no `Typeface.createFromAsset`
  before v5, no font asset in `assets/`.

So the Settings page is drawn in the phone's own default sans-serif (`Typeface.DEFAULT` /
"sans-serif": Roboto on stock Android, the OEM face on Samsung/Xiaomi/OnePlus and so on), not in
a font the app ships. The keyboard's key labels used exactly that same face before v5
(`Motion.keyTypeface = Typeface.create("sans-serif", NORMAL)`, default choice `"system"`), and
the Store's Default row used to say so ("System - The lettering iOS ships with"). The row keeps
the "Default" label, but its new subtitle says plainly that it is the phone's font, the same one
Settings uses, instead of claiming an Apple font.

Readex Pro is therefore the only thing that broke the match. Matching the Settings page means
undoing the v5 default wiring, not adding another font. Apple's SF Pro cannot be shipped
(proprietary, no redistribution licence), and it is not what the Settings page uses anyway.

## What stays

Everything else from v5 is untouched: the Key Label Size preference and slider (X1 keeps
`labelScale` and `applyLabelScale`), the first-use 90% on a store font's Use, the 100% on
Default, the live push through `applyNonVisualSettings`, the Settings preview, the sound preview
player, and the catalog cache with its Refresh.

---

## view/Motion.kt

### X1  remove the bundled default typeface, keep the label scale

Replace:

```kotlin
    @Volatile var keyTypeface: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        private set
    private var fontChoice = ""
    private var usedOwnDefault = true

    /** The keyboard's own default lettering, bundled with the app (Latin and Arabic). */
    const val DEFAULT_FONT_ASSET = "fonts/BMKDefault-Medium.ttf"

    @Volatile private var ownDefault: Typeface? = null
    private var ownDefaultTried = false

    /**
     * Loads the bundled default font once. Safe to call often: the keyboard and
     * the Settings preview both call it on every refresh. When the asset is
     * missing or unreadable the system sans-serif stays in use.
     */
    fun installDefaultTypeface(context: android.content.Context) {
        if (ownDefault != null || ownDefaultTried) return
        ownDefaultTried = true
        ownDefault = try {
            Typeface.createFromAsset(context.applicationContext.assets, DEFAULT_FONT_ASSET)
        } catch (e: Exception) {
            null
        }
    }

```

With:

```kotlin
    @Volatile var keyTypeface: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        private set
    private var fontChoice = "system"

```

### X2  typefaceFor goes back to the system face

Replace:

```kotlin
    /**
     * [ownDefaultFace] is false for a script the bundled font does not cover
     * (Cyrillic, Devanagari, CJK, Thai), so those keyboards keep the system font
     * instead of falling back glyph by glyph.
     */
    fun typefaceFor(choice: String, ownDefaultFace: Boolean = true): Typeface = when {
        choice.startsWith("custom:") -> custom(choice) ?: defaultFace(ownDefaultFace)
        else -> builtIn(choice, ownDefaultFace)
    }

    /** The bundled default when it is loaded and the script allows it, else the system font. */
    private fun defaultFace(ownDefaultFace: Boolean): Typeface =
        (if (ownDefaultFace) ownDefault else null) ?: Typeface.create("sans-serif", Typeface.NORMAL)
```

With:

```kotlin
    fun typefaceFor(choice: String): Typeface = when {
        choice.startsWith("custom:") -> custom(choice) ?: Typeface.create("sans-serif", Typeface.NORMAL)
        else -> builtIn(choice)
    }
```

### X3  builtIn takes one argument again

Replace:

```kotlin
    private fun builtIn(choice: String, ownDefaultFace: Boolean): Typeface = when (choice) {
```

With:

```kotlin
    private fun builtIn(choice: String): Typeface = when (choice) {
```

### X4  the fallback branch and apply()

Replace:

```kotlin
        "rounded" -> Typeface.create("casual", Typeface.NORMAL)
        else -> defaultFace(ownDefaultFace)
    }

    fun apply(animation: String, font: String, ownDefaultFace: Boolean = true) {
        speed = speedFor(animation)
        // Custom fonts are looked up each time (the file may have been deleted).
        if (font != fontChoice || ownDefaultFace != usedOwnDefault || font.startsWith("custom:")) {
            fontChoice = font
            usedOwnDefault = ownDefaultFace
            keyTypeface = typefaceFor(font, ownDefaultFace)
        }
    }
```

With:

```kotlin
        "rounded" -> Typeface.create("casual", Typeface.NORMAL)
        else -> Typeface.create("sans-serif", Typeface.NORMAL)
    }

    fun apply(animation: String, font: String) {
        speed = speedFor(animation)
        // Custom fonts are looked up each time (the file may have been deleted).
        if (font != fontChoice || font.startsWith("custom:")) { fontChoice = font; keyTypeface = typefaceFor(font) }
    }
```

---

## service/IOSInputMethodService.kt

### X5  no bundled font to install, no script flag

Replace:

```kotlin
        org.iosclone.keyboard.view.Motion.installDefaultTypeface(this)
        org.iosclone.keyboard.view.Motion.apply(
            preferences.animationSpeed,
            preferences.keyFont,
            // The bundled default covers Latin and Arabic; other scripts keep the
            // system font, so a Russian, Hindi, Thai or CJK keyboard is unchanged.
            ownDefaultFace = currentLanguage.isLatin || currentLanguage == LanguageLayout.ARABIC,
        )
```

With:

```kotlin
        org.iosclone.keyboard.view.Motion.apply(preferences.animationSpeed, preferences.keyFont)
```

(The `Motion.applyLabelScale(...)` line added above it stays.)

---

## settings/ui/AppearanceSettings.kt

### X6  the preview drops the install call, keeps the size

Replace:

```kotlin
                org.iosclone.keyboard.view.Motion.installDefaultTypeface(frame.context)
                org.iosclone.keyboard.view.Motion.applyLabelScale(prefs.keyLabelScale)
                org.iosclone.keyboard.view.Motion.apply(prefs.animationSpeed, prefs.keyFont)
```

With:

```kotlin
                org.iosclone.keyboard.view.Motion.applyLabelScale(prefs.keyLabelScale)
                org.iosclone.keyboard.view.Motion.apply(prefs.animationSpeed, prefs.keyFont)
```

---

## store/BMKFontsPage.kt (wording only)

### X7  the file comment says where the Default font comes from

Replace:

```kotlin
 * getting a font never does that on its own. The keyboard's own default lettering
 * stays reachable through the Default row, so a store font is always reversible.
```

With:

```kotlin
 * getting a font never does that on its own. The phone's own font, the one the
 * Settings screens are drawn in, stays reachable through the Default row, so a
 * store font is always reversible.
```

### X8  the hint under the title

Replace:

```kotlin
                "Get imports a font. Use puts it on the keys, and the default lettering stays one tap away below.",
```

With:

```kotlin
                "Get imports a font. Use puts it on the keys. The Default row is your phone's font, the same one Settings uses.",
```

(Keep the second Text line that points at Settings > Appearance > Key Label Size.)

### X9  the Default row keeps its label and says what it is

Replace:

```kotlin
            Text("Default", color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
            Text("BM Keyboard's own lettering (Latin and Arabic)", color = textSecondary, fontSize = 11.sp, maxLines = 1)
```

With:

```kotlin
            Text("Default", color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
            Text("Your phone's font, same as Settings", color = textSecondary, fontSize = 11.sp, maxLines = 1)
```

---

## settings/KeyboardPreferences.kt (comment only)

### X10

Replace:

```kotlin
    /** Key label font: system (the keyboard's own bundled default), light, medium, bold, condensed, serif, mono, rounded. */
```

With:

```kotlin
    /** Key label font: system (iOS-like default), light, medium, bold, condensed, serif, mono, rounded. */
```

---

## Optional, same idea (the popup letter)

v5 scaled the key label in `drawLabel` but left the magnifier bubble out, so the letter above
the finger keeps the old size. One line, only if wanted:

`view/KeyMagnifierPopup.kt`, replace

```kotlin
        textPaint.textSize = b.height() * 0.64f
```

with

```kotlin
        textPaint.textSize = b.height() * 0.64f * Motion.labelScale
```

---

## Files to delete

```
app/src/main/assets/fonts/BMKDefault-Medium.ttf
app/src/main/assets/fonts/OFL-ReadexPro.txt
```

Nothing references them after X1. If `assets/fonts/` ends up empty, remove the folder.

## After the edits

`.\gradlew.bat :app:assembleDebug` from the project root. If the build passes, install and
check: key letters look like the Settings page text again, Key Label Size still moves them, a
store font's Use still starts at 90%, Default returns to 100%.

## Caveat

These are exact anchors, not a compile. If an anchor does not match, stop and show the first
mismatch; do not improvise.
