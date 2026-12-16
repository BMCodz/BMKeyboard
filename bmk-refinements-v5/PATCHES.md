# BM Keyboard - store refinements v5 (patches)

Every anchor below is quoted from the source archive after the v4 package was applied
(10 new files, P1.1-P1.4, P2.1-P2.2). If an anchor does not match, stop and show it; do
not improvise around it.

Order matters inside a file: apply the hunks top to bottom. Files are independent of
each other.

Nothing here has been compiled. See `VERIFY.md` for what was checked outside Android.

---

## view/Motion.kt

The key font and the key label size live here: one bundled default typeface, one scale multiplier.

Two things change here. `"system"` (the "Default" choice) now resolves to the
app's own font from `assets/fonts/BMKDefault-Medium.ttf` instead of the phone's sans-serif, and
key labels get a scale multiplier from Settings. A script flag keeps the old behaviour for
keyboards whose script the bundled font does not cover, so Russian, Ukrainian, Hindi, Thai and
the CJK layouts are untouched.

### M1  bundled default typeface + label scale (fields)

Replace:

```kotlin
    @Volatile var keyTypeface: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        private set
    private var fontChoice = "system"
```

With:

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

    /**
     * How large key labels are drawn, as a multiplier. Settings › Appearance ›
     * Key Label Size; 1.0 is the size the keyboard has always used.
     */
    @Volatile var labelScale: Float = 1f

    fun applyLabelScale(percent: Int) {
        labelScale = percent.coerceIn(70, 130) / 100f
    }
```

### M2  typefaceFor picks the bundled default, or the system font for other scripts

Replace:

```kotlin
    fun typefaceFor(choice: String): Typeface = when {
        choice.startsWith("custom:") -> custom(choice) ?: Typeface.create("sans-serif", Typeface.NORMAL)
        else -> builtIn(choice)
    }
```

With:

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

### M3  builtIn takes the same flag

Replace:

```kotlin
    private fun builtIn(choice: String): Typeface = when (choice) {
```

With:

```kotlin
    private fun builtIn(choice: String, ownDefaultFace: Boolean): Typeface = when (choice) {
```

### M4  apply() carries the flag and the first-run recompute

Replace:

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

With:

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

---

## view/IOSKeyboardView.kt

The one place a key label is drawn.

One line. `drawLabel` is the only place key letters are drawn, so the scale applies to every
letter, number and symbol key, and to the Return key's word, without touching any other size.

### K1  drawLabel multiplies by the scale

Replace:

```kotlin
    private fun drawLabel(canvas: Canvas, text: String, b: RectF, color: Int, size: Float, lift: Float = 0f) {
        textPaint.color = color
        textPaint.textSize = size
```

With:

```kotlin
    private fun drawLabel(canvas: Canvas, text: String, b: RectF, color: Int, size: Float, lift: Float = 0f) {
        textPaint.color = color
        // Key Label Size (Settings › Appearance): a store font can read larger than
        // the default at the same size, so the letters scale on their own.
        textPaint.textSize = size * Motion.labelScale
```

---

## view/KeyMagnifierPopup.kt

The popup letter above the finger, kept in step with the key label.

The letter in the popup follows the same scale, so it does not stay large when the keys are
made smaller.

---

## settings/KeyboardPreferences.kt

The two new preferences.

`keyLabelScale` (70-130) and `keyLabelScaleSet`, which records that the user moved the slider
themselves. Nothing else reads them yet.

### P1  two new preferences

Replace:

```kotlin
    /** Key label font: system (iOS-like default), light, medium, bold, condensed, serif, mono, rounded. */
    var keyFont: String
        get() = prefs.getString("key_font", "system") ?: "system"
        set(value) = prefs.edit().putString("key_font", value).apply()
```

With:

```kotlin
    /** Key label font: system (the keyboard's own bundled default), light, medium, bold, condensed, serif, mono, rounded. */
    var keyFont: String
        get() = prefs.getString("key_font", "system") ?: "system"
        set(value) = prefs.edit().putString("key_font", value).apply()

    /**
     * How large the letters on the keys are drawn, in percent (70-130). 100 is the
     * size the keyboard has always used. A store font's first Use may set a smaller
     * value, because a downloaded font often reads larger than the default at the
     * same size; once the user moves the slider themselves it is never touched again.
     */
    var keyLabelScale: Int
        get() = prefs.getInt("key_label_scale", 100).coerceIn(70, 130)
        set(value) = prefs.edit().putInt("key_label_scale", value.coerceIn(70, 130)).apply()

    /** True once the user set [keyLabelScale] by hand (Settings › Appearance › Key Label Size). */
    var keyLabelScaleSet: Boolean
        get() = prefs.getBoolean("key_label_scale_set", false)
        set(value) = prefs.edit().putBoolean("key_label_scale_set", value).apply()
```

---

## settings/SettingsRegistry.kt

The slider row in Settings › Appearance & Style.

Adds "Key Label Size" to the APPEARANCE category, which is the Settings › Appearance & Style
subpage. Dragging it writes the preference and marks it as the user's own choice, so no font or
pack can change it afterwards.

### R1  the slider row

Replace:

```kotlin
        SettingSpec("backgroundDim", "Picture Dimming", null, SettingCategory.APPEARANCE, SettingType.Slider(0f, 80f, 25f)),
```

With:

```kotlin
        SettingSpec("backgroundDim", "Picture Dimming", null, SettingCategory.APPEARANCE, SettingType.Slider(0f, 80f, 25f)),
        SettingSpec("keyLabelScale", "Key Label Size", "How large the letters on the keys are drawn. A downloaded font starts a little smaller, since it reads larger at the same size", SettingCategory.APPEARANCE, SettingType.Slider(70f, 130f, 100f, 1f, "%")),
```

### R2  readSlider

Replace:

```kotlin
    "backgroundDim" -> prefs.backgroundDim.toFloat()
    "keyboardHeightFactor" -> prefs.keyboardHeightFactor
```

With:

```kotlin
    "backgroundDim" -> prefs.backgroundDim.toFloat()
    "keyLabelScale" -> prefs.keyLabelScale.toFloat()
    "keyboardHeightFactor" -> prefs.keyboardHeightFactor
```

### R3  writeSlider (and it marks the size as user-set)

Replace:

```kotlin
        "backgroundDim" -> prefs.backgroundDim = value.toInt()
        "keyboardHeightFactor" -> prefs.keyboardHeightFactor = value
```

With:

```kotlin
        "backgroundDim" -> prefs.backgroundDim = value.toInt()
        "keyLabelScale" -> {
            // Moved by hand: from now on no font or pack may change it on its own.
            prefs.keyLabelScale = value.toInt()
            prefs.keyLabelScaleSet = true
        }
        "keyboardHeightFactor" -> prefs.keyboardHeightFactor = value
```

---

## service/IOSInputMethodService.kt

Pushes both new values into the keyboard as soon as they change.

`applyNonVisualSettings()` already runs when the keyboard opens and after every settings change,
so the size takes effect with the keyboard open. `updateKeyboardLayout()` is where the key font is
applied today; it now loads the bundled font once and passes the script flag.

### S1  push the size on every settings change

Replace:

```kotlin
        oneHandedMode = preferences.oneHandedMode
        audioHapticFeedback.soundPack = preferences.soundPack
```

With:

```kotlin
        oneHandedMode = preferences.oneHandedMode
        org.iosclone.keyboard.view.Motion.applyLabelScale(preferences.keyLabelScale)
        audioHapticFeedback.soundPack = preferences.soundPack
```

### S2  install the bundled font and pass the script flag

Replace:

```kotlin
        org.iosclone.keyboard.view.Motion.apply(preferences.animationSpeed, preferences.keyFont)
```

With:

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

---

## settings/ui/AppearanceSettings.kt

The Settings preview shows the same font and size as the keyboard.

The preview under Appearance & Style draws keys through the same `Motion`, so it needs the same
two calls or it would show the old font at the old size.

### A1  the preview uses both

Replace:

```kotlin
                org.iosclone.keyboard.view.Motion.apply(prefs.animationSpeed, prefs.keyFont)
```

With:

```kotlin
                org.iosclone.keyboard.view.Motion.installDefaultTypeface(frame.context)
                org.iosclone.keyboard.view.Motion.applyLabelScale(prefs.keyLabelScale)
                org.iosclone.keyboard.view.Motion.apply(prefs.animationSpeed, prefs.keyFont)
```

---

## store/BMKThemeRepository.kt

Optional text supplier, so the manifest and theme descriptors can come from the cache.

Both functions keep their current behaviour (redirects followed, `bmkHttpGet`) and gain an
optional text supplier. The default keeps every existing caller working.

### T1  bmkFetchManifest takes a text supplier

Replace:

```kotlin
    fun bmkFetchManifest(url: String = OFFICIAL_REPO): Result<BMKManifest> = runCatching {
        val root = JSONObject(bmkHttpGet(url))
```

With:

```kotlin
    fun bmkFetchManifest(
        url: String = OFFICIAL_REPO,
        fetchText: (String) -> String = BMKThemeRepository::bmkHttpGet,
    ): Result<BMKManifest> = runCatching {
        val root = JSONObject(fetchText(url))
```

### T2  bmkFetchTheme takes a text supplier

Replace:

```kotlin
    fun bmkFetchTheme(baseUrl: String, path: String): Result<BMKTheme> = runCatching {
        val full = if (path.startsWith("http")) path else baseUrl.trimEnd('/') + "/" + path.trimStart('/')
        val o = JSONObject(bmkHttpGet(full))
```

With:

```kotlin
    fun bmkFetchTheme(
        baseUrl: String,
        path: String,
        fetchText: (String) -> String = BMKThemeRepository::bmkHttpGet,
    ): Result<BMKTheme> = runCatching {
        val full = if (path.startsWith("http")) path else baseUrl.trimEnd('/') + "/" + path.trimStart('/')
        val o = JSONObject(fetchText(full))
```

---

## store/BMKFontRepository.kt

Same for the font descriptors.

The default keeps the pinned `BMKStoreHttp` download, so nothing about origin pinning or byte
caps changes; only where the text comes from is now a parameter.

### F1  bmkFetchFontPacks takes a text supplier

Replace:

```kotlin
    fun bmkFetchFontPacks(manifest: BMKManifest): Result<List<BMKFontPack>> = runCatching {
```

With:

```kotlin
    fun bmkFetchFontPacks(
        manifest: BMKManifest,
        fetchText: (String) -> String = { url -> BMKStoreHttp.text(url) },
    ): Result<List<BMKFontPack>> = runCatching {
```

### F2  use it for each descriptor

Replace:

```kotlin
                BMKFontPack.fromJson(JSONObject(BMKStoreHttp.text(url)), manifest.baseUrl)
```

With:

```kotlin
                BMKFontPack.fromJson(JSONObject(fetchText(url)), manifest.baseUrl)
```

---

## store/BMKSoundRepository.kt

Same for the sound descriptors.

Same as the font repository.

### D1  bmkFetchSoundPacks takes a text supplier

Replace:

```kotlin
    fun bmkFetchSoundPacks(manifest: BMKManifest): Result<List<BMKSoundPack>> = runCatching {
```

With:

```kotlin
    fun bmkFetchSoundPacks(
        manifest: BMKManifest,
        fetchText: (String) -> String = { url -> BMKStoreHttp.text(url) },
    ): Result<List<BMKSoundPack>> = runCatching {
```

### D2  use it for each descriptor

Replace:

```kotlin
                BMKSoundPack.fromJson(JSONObject(BMKStoreHttp.text(url)), manifest.baseUrl)
```

With:

```kotlin
                BMKSoundPack.fromJson(JSONObject(fetchText(url)), manifest.baseUrl)
```

---

## store/BMKStoreScreen.kt

Cached catalog, a real Refresh, and the first-use key size for store fonts.

Four small changes:
1. The catalog load goes through `BMKStoreCache`, so reopening the Store uses the copy on disk.
2. The header's Refresh icon (which had a default `{}` handler and did nothing) now forces a
   network reload, with a spinner while it runs.
3. The first store font applied sets the key size to 90% — but only if the user has never set a
   size themselves. The Default row puts it back to 100%.
4. Nothing about Get/Use/downloads changes.

### ST1  the first-use key size

Replace:

```kotlin
private data class BMKStoreTab(val label: String, val id: Int)
```

With:

```kotlin
private data class BMKStoreTab(val label: String, val id: Int)

/**
 * The key size a store font starts at (Settings › Appearance › Key Label Size).
 * A downloaded font usually reads larger than the default at the same size, so the
 * first one applied comes in a little smaller. A size the user set is never touched.
 */
private const val BMK_STORE_FONT_SCALE = 90
```

### ST2  refresh state

Replace:

```kotlin
    var busyAddonIds by remember { mutableStateOf<Set<String>>(emptySet()) }
```

With:

```kotlin
    var busyAddonIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    // Bumped by the header's Refresh: 0 is the first open, anything above forces the network.
    var refreshTick by remember { mutableStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
```

### ST3  the load effect reads the catalog through the cache

Replace:

```kotlin
    LaunchedEffect(Unit) {
        loading = true
        errorMsg = null
        try {
            val result = withContext(Dispatchers.IO) {
                val installed = BMKThemeRepository.bmkListInstalled(context).map { it.id }.toSet()
                val manifest = BMKThemeRepository.bmkFetchManifest().getOrThrow()
                val list = mutableListOf<BMKTheme>()
                for (path in manifest.themes) {
                    BMKThemeRepository.bmkFetchTheme(manifest.baseUrl, path).onSuccess { list += it }
                }
                // Sticker packs share the same manifest; one broken entry is skipped.
                val stickers = BMKStickerRepository.fetchPacks(manifest).getOrElse { emptyList() }
```

With:

```kotlin
    LaunchedEffect(refreshTick) {
        val force = refreshTick > 0
        errorMsg = null
        if (!force) loading = true
        if (force) refreshing = true
        try {
            val result = withContext(Dispatchers.IO) {
                // The catalog (manifest + one JSON per entry) comes from the copy on
                // disk while it is fresh, so leaving the Store and coming back costs
                // no network call and works with no connection. Refresh forces the
                // network. The packs themselves still download only on Get.
                val pinnedText: (String) -> String = { url -> BMKStoreCache.bmkText(context, url, force = force) }
                val legacyText: (String) -> String = { url -> BMKStoreCache.bmkRedirectText(context, url, force = force) }
                val installed = BMKThemeRepository.bmkListInstalled(context).map { it.id }.toSet()
                val manifest = BMKThemeRepository.bmkFetchManifest(fetchText = legacyText).getOrThrow()
                val list = mutableListOf<BMKTheme>()
                for (path in manifest.themes) {
                    BMKThemeRepository.bmkFetchTheme(manifest.baseUrl, path, legacyText).onSuccess { list += it }
                }
                // Sticker packs share the same manifest; one broken entry is skipped.
                val stickers = BMKStickerRepository.fetchPacks(manifest, legacyText).getOrElse { emptyList() }
```

### ST4  font descriptors through the cache

Replace:

```kotlin
                val fontPacks = BMKFontRepository.bmkFetchFontPacks(manifest).getOrElse { emptyList() }
```

With:

```kotlin
                val fontPacks = BMKFontRepository.bmkFetchFontPacks(manifest, pinnedText).getOrElse { emptyList() }
```

### ST5  sound descriptors through the cache

Replace:

```kotlin
                val soundPacks = BMKSoundRepository.bmkFetchSoundPacks(manifest).getOrElse { emptyList() }
```

With:

```kotlin
                val soundPacks = BMKSoundRepository.bmkFetchSoundPacks(manifest, pinnedText).getOrElse { emptyList() }
```

### ST6  clear the refresh spinner

Replace:

```kotlin
        loading = false
    }

    val filtered = remember(searchQuery, remoteThemes) {
```

With:

```kotlin
        loading = false
        refreshing = false
    }

    val filtered = remember(searchQuery, remoteThemes) {
```

### ST7  big top bar call site

Replace:

```kotlin
                BMKBigTopBar(
                    dark = dark,
                    onClose = onClose,
                    onSettings = onOpenRepositories,
                    onSearch = { searchActive = !searchActive }
                )
```

With:

```kotlin
                BMKBigTopBar(
                    dark = dark,
                    onClose = onClose,
                    onRefresh = { refreshTick++ },
                    refreshing = refreshing,
                    onSearch = { searchActive = !searchActive }
                )
```

### ST8  compact top bar call site

Replace:

```kotlin
                BMKCompactTopBar(
                    dark = dark,
                    onClose = onClose,
                    onSettings = onOpenRepositories,
                    onSearch = { searchActive = true; isCollapsed = false }
                )
```

With:

```kotlin
                BMKCompactTopBar(
                    dark = dark,
                    onClose = onClose,
                    onRefresh = { refreshTick++ },
                    refreshing = refreshing,
                    onSearch = { searchActive = true; isCollapsed = false }
                )
```

### ST9  big top bar signature

Replace:

```kotlin
private fun BMKBigTopBar(
    dark: Boolean,
    onClose: () -> Unit,
    onSettings: () -> Unit,
    onSearch: () -> Unit,
) {
```

With:

```kotlin
private fun BMKBigTopBar(
    dark: Boolean,
    onClose: () -> Unit,
    onRefresh: () -> Unit,
    refreshing: Boolean,
    onSearch: () -> Unit,
) {
```

### ST10  compact top bar signature

Replace:

```kotlin
private fun BMKCompactTopBar(
    dark: Boolean,
    onClose: () -> Unit,
    onSettings: () -> Unit,
    onSearch: () -> Unit,
) {
```

With:

```kotlin
private fun BMKCompactTopBar(
    dark: Boolean,
    onClose: () -> Unit,
    onRefresh: () -> Unit,
    refreshing: Boolean,
    onSearch: () -> Unit,
) {
```

### ST11  big top bar: the refresh control

Replace:

```kotlin
        IconButton(onClick = onSettings) {
           Icon(Icons.Filled.Refresh, contentDescription = "Settings", tint = textPrimary, modifier = Modifier.size(24.dp))
        }
```

With:

```kotlin
        // The header's refresh control: it reloads the catalog from the network
        // (the list itself opens from the stored copy, see LaunchedEffect above).
        IconButton(onClick = onRefresh, enabled = !refreshing) {
            if (refreshing) CircularProgressIndicator(
                modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = textPrimary
            ) else Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = textPrimary, modifier = Modifier.size(24.dp))
        }
```

### ST12  compact top bar: the refresh control

Replace:

```kotlin
        IconButton(onClick = onSettings) {
            Icon(Icons.Filled.Refresh, contentDescription = "Settings", tint = textPrimary)
        }
```

With:

```kotlin
        IconButton(onClick = onRefresh, enabled = !refreshing) {
            if (refreshing) CircularProgressIndicator(
                modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = textPrimary
            ) else Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = textPrimary)
        }
```

### ST13  Default row: back to 100%

Replace:

```kotlin
                        onUseDefault = {
                            prefs.keyFont = "system"
                            activeFont = "system"
                        },
```

With:

```kotlin
                        onUseDefault = {
                            prefs.keyFont = "system"
                            activeFont = "system"
                            // Back to the default lettering, so the size it was designed at.
                            if (!prefs.keyLabelScaleSet) prefs.keyLabelScale = 100
                        },
```

### ST14  Use on a store font: 90% the first time

Replace:

```kotlin
                        onUse = { pack ->
                            val fontId = installedFonts[pack.id]
                            if (fontId != null) {
                                prefs.keyFont = fontId
                                activeFont = fontId
                            }
                        },
```

With:

```kotlin
                        onUse = { pack ->
                            val fontId = installedFonts[pack.id]
                            if (fontId != null) {
                                prefs.keyFont = fontId
                                activeFont = fontId
                                // First store font, before the user has ever set a size:
                                // start a little smaller so it doesn't arrive looking huge.
                                if (!prefs.keyLabelScaleSet) prefs.keyLabelScale = BMK_STORE_FONT_SCALE
                            }
                        },
```

---

## store/BMKFontsPage.kt

The Default row says what it is now, and points at the size setting.

Wording only, plus a line telling people where the size control is.

### FP1  the file comment

Replace:

```kotlin
 * getting a font never does that on its own. The system font stays reachable
 * through the Default row, so a store font is always reversible from here.
```

With:

```kotlin
 * getting a font never does that on its own. The keyboard's own default lettering
 * stays reachable through the Default row, so a store font is always reversible.
```

### FP2  the hint under the title

Replace:

```kotlin
            Text(
                "Get imports a font. Use puts it on the keys, and the system font stays one tap away below.",
                color = textSecondary, fontSize = 12.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp)
            )
```

With:

```kotlin
            Text(
                "Get imports a font. Use puts it on the keys, and the default lettering stays one tap away below.",
                color = textSecondary, fontSize = 12.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp)
            )
            Text(
                "Letters too large or too small? Settings › Appearance › Key Label Size.",
                color = textSecondary, fontSize = 12.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
            )
```

### FP3  the Default row wording

Replace:

```kotlin
            Text("System", color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
            Text("The lettering iOS ships with", color = textSecondary, fontSize = 11.sp, maxLines = 1)
```

With:

```kotlin
            Text("Default", color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
            Text("BM Keyboard's own lettering (Latin and Arabic)", color = textSecondary, fontSize = 11.sp, maxLines = 1)
```

---

## store/BMKSoundsPage.kt

Play uses the pack's own sample.

Play used to go through `AudioHapticFeedback`, which can only load the built-in packs or an
already installed folder; a pack that was not installed had nothing to load and the preview played
the built-in click. Store cards now play the pack's own tap sample through
`BMKSoundPreviewPlayer`.

### SP1  import rememberCoroutineScope

Replace:

```kotlin
import androidx.compose.runtime.remember
```

With:

```kotlin
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
```

### SP2  import launch

Replace:

```kotlin
import org.iosclone.keyboard.audio.AudioHapticFeedback
```

With:

```kotlin
import kotlinx.coroutines.launch
import org.iosclone.keyboard.audio.AudioHapticFeedback
```

### SP3  the two preview paths

Replace:

```kotlin
    val player = remember { AudioHapticFeedback(context) }
    DisposableEffect(Unit) { onDispose { player.release() } }
    fun play(id: String) {
        player.soundPack = id
        player.preview(sound = true, haptic = false, volumePercent = previewVolume)
    }
```

With:

```kotlin
    val player = remember { AudioHapticFeedback(context) }
    val samplePlayer = remember { BMKSoundPreviewPlayer(context) }
    val scope = rememberCoroutineScope()
    DisposableEffect(Unit) { onDispose { player.release(); samplePlayer.bmkRelease() } }
    // The built-in row plays the keyboard's own clicks. Every store card plays the
    // pack's own tap sample instead, installed or not, so Play is the sound Get
    // installs and Use plays: it used to fall back to the built-in click for every
    // pack that wasn't installed yet.
    fun playBuiltIn() {
        player.soundPack = "ios"
        player.preview(sound = true, haptic = false, volumePercent = previewVolume)
    }
    fun playPack(pack: BMKSoundPack) {
        scope.launch {
            samplePlayer.bmkPlay(pack, previewVolume) { msg ->
                android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
```

### SP4  built-in row

Replace:

```kotlin
                onPlay = { play("ios") },
```

With:

```kotlin
                onPlay = { playBuiltIn() },
```

### SP5  store card

Replace:

```kotlin
                            onPlay = { play(pack.id) },
```

With:

```kotlin
                            onPlay = { playPack(pack) },
```

---

## Files to add (not edits)

Copy from `new-files/` in this package into the project at the same paths:

```
app/src/main/java/org/iosclone/keyboard/store/BMKStoreCache.kt
app/src/main/java/org/iosclone/keyboard/store/BMKSoundPreviewPlayer.kt
app/src/main/assets/fonts/BMKDefault-Medium.ttf
app/src/main/assets/fonts/OFL-ReadexPro.txt
```

`BMKDefault-Medium.ttf` is Readex Pro Medium (SIL Open Font License 1.1, license text in
`OFL-ReadexPro.txt`). It covers Latin, Latin Extended (Polish, Turkish), Arabic and
Arabic-Indic digits. If the project has a licenses list of its own, add it there too.

If `app/src/main/assets/` does not exist in the project, create it: the app already reads
`assets/dictionaries/`, `assets/i18n/` and `assets/packs_index.json`, so it does exist.
