# BM Keyboard — round 3 (v7.15)

Every file below is in the same `src/...` layout as the project. `apply.ps1` copies them over
`app\src` and clears any old package folder, exactly like the last one.

Nothing here needs a new dependency, a new permission the user is asked for, or a new Gradle
entry. Two files are new, both inside the existing `store` package.

**Not verified: the build.** There is no Android SDK or Gradle in the environment I work in, so
"it compiles" could not be checked by compiling. What I did instead: every call I wrote was
checked against its declaration in this tree (parameter count, parameter types, nullability,
named arguments, imports), and I did not add a single helper that does not already exist. The
places where that still leaves real risk are listed at the end.

---

## 1. Why the app asked for notification access

`AndroidManifest.xml` declares `POST_NOTIFICATIONS` and nothing else notification-related. There
is **no** notification listener service in the manifest (no `BIND_NOTIFICATION_LISTENER_SERVICE`,
no `NotificationListenerService` subclass anywhere in the tree), so the app never had access to
your notifications or anyone else's. It only ever wanted permission to post one notification of
its own.

The one thing that posts: `BMKUpdateJobService` → `UpdateNotifier.notifyUpdateAvailable()` when
the twice-daily background check finds a new release. If the permission is missing, that call
returns early and the notification simply does not appear; the in-app update card in Settings
still works, because it is drawn from `store/update.json`, not from a notification.

The actual bug was *when* it asked: `BMKSettingsActivity.onCreate` asked on **every** launch of
Settings, for anyone who had automatic updates on — before the update check had even run, and
whether or not an update would ever exist. That is what read as "why does a keyboard want my
notifications?".

What changed:
- `settings/bmk_settings_activity.kt` — the launch-time request is gone. The activity now exposes
  `askForUpdateNotifications`, set while it is on screen and cleared in `onDestroy`.
- `settings/bmk_settings_registry.kt` — `writeBool("autoUpdateEnabled", true)` calls it. So the
  permission is asked at the exact moment the user switches on the only feature that uses it, and
  never otherwise.
- The manifest permission stays: without it, an enabled auto-updater could not tell you an update
  is out.

Short version for him: the app never read notifications, it only posted one, and now it asks for
that only when you turn Automatic Updates on.

## 2. Back to the app as soon as the keyboard is on

`settings/ui/bmk_onboarding_screen.kt`

- `EnableStep` watches `InputMethodManager.enabledInputMethodList` every 400 ms while Android's
  own keyboard list is in front, and, the moment the switch flips, calls the new
  `KeyboardSetup.bringToFront(activity)` and moves on. Nothing to tap on return.
- Coming back is attempted with `ActivityManager.moveTaskToFront(taskId, 0)` (new `REORDER_TASKS`
  permission in the manifest — a normal permission, no dialog) and, if that is refused, with a
  `FLAG_ACTIVITY_REORDER_TO_FRONT` start. **Honest limit:** Android 10 and up restricts bringing
  an app to the front from the background, and some builds refuse both. That is why the step also
  finishes on its own the instant the screen is resumed (`OnbResumed`), so if the phone refuses
  the jump he still lands on the next step with no tap, just after pressing Back himself.
- `PickStep` opens the system keyboard list by itself when the step appears, and finishes as soon
  as the keyboard is the default one — the same two-way watch (poll + resume).
- No parallel flow: same steps, same `KeyboardSetup`, same `OnbPage`.

## 3. One downloads screen

`settings/ui/bmk_onboarding_screen.kt`, `settings/ui/bmk_onboarding_kit.kt`

The old flow had a translation step and then a separate dictionaries + emoji step. Both are gone;
there is now one `DownloadsStep` with one list:

| row | what it downloads | machinery |
| --- | --- | --- |
| Translate offline | the ar↔en ML Kit models | `MlKitTranslator.prepare()` — the same client the Translate panel uses |
| Dictionary · <language> | that keyboard's word lists | `DictionaryEngine.packsFor()` + `Packs.download()` |
| iPhone emoji | `Packs.EMOJI_FONT` | `Packs.download()` |

- One progress model: each row has its own `OnbRowState` (Idle / Running / Done / Failed), its own
  percentage, and the page shows the average while it runs.
- One primary action: Download → percentage → Continue. Retry re-runs only what failed.
- Per-row Retry: `OnbInstallRow` now takes the state (and an optional `onRetry`) instead of five
  booleans, and a failed row's "Retry" is tappable. Failed rows also say "Not started" before the
  first attempt, so an untouched row is never mistaken for a broken one.
- One Continue that does not block: "Not now" is always there while nothing is downloading, and
  Continue appears as soon as the run finishes, failures or not.
- No second downloader: `Packs.download()` and `MlKitTranslator` are untouched, checksums and
  error handling included.

## 4. BM AI Assistant, then "ready"

`settings/ui/bmk_onboarding_screen.kt` (new `AiStep`), `writingtools/bmk_writing_tools_panel_view.kt`

New step between the downloads and the last page:

- Four steps written out in plain words: open the link and sign in with Google, create a free API
  key and copy it, come back and paste it below, it turns green when it is on.
- A real field (masked) plus **Open the Link** (`aistudio.google.com/app/apikey`) and **Paste**
  (reads the clipboard, finds the key inside whatever was copied — `WritingToolsPanelView.apiKeyIn`,
  the same parser the panel uses).
- **Validate**: the key is checked against the service itself with
  `GeminiWritingToolsClient.listModels(provider, key, baseUrl)` — a real call that costs no tokens.
  On success the key is saved and the screen says "AI Assistant is active". On a rejected key it
  stays on the step and shows the reason in the app language (`AiErrors.message`). With no
  connection the key is saved and the screen says exactly that, instead of claiming it is on.
- Skip leaves everything working and leaves `writingToolsSetupDeclined` false, so the AI panel
  still offers the same setup later; the keyboard is complete without AI.
- Last page now reads "The keyboard is ready to use".
- The same paste-and-confirm path is now in the keyboard's AI panel too: Paste Key checks the key
  with the provider first, shows "Checking…", then "AI Assistant is active", instead of accepting
  any key-shaped string and jumping to the menu.

## 5. A lighter store, and an iPhone progress indicator

New: `store/bmk_store_images.kt`, `store/bmk_ios_progress.kt`
Changed: `store/bmk_store_screen.kt`, `store/bmk_store_preview.kt`, `store/bmk_fonts_page.kt`,
`store/bmk_sounds_page.kt`

What was heavy (read from the code, not guessed):
- every sticker card and the preview sheet called `bmkDownloadBitmap()`, which opened its own
  `HttpURLConnection` — bypassing `BMKStoreHttp` and its byte cap and origin pin — and decoded the
  picture **at full size**: a 1200×1200 PNG became a ~5.7 MB bitmap to fill a 90 dp card;
- `BMKStorePreview` kept 24 *full-size* bitmaps in an `LruCache` keyed by URL only, so it could not
  downsample and had no size accounting;
- the theme cards decoded the theme's full-size background photo once per card;
- the sticker sheet decoded up to 20 stickers at full size;
- nothing was cached across scrolls, so scrolling back up downloaded and decoded again.

Now:
- `BMKStoreImages` — one `LruCache` with a 12 MB byte budget keyed by `url@size`, decode sampled
  with `inSampleSize` (never more than 2× the size asked for), fetch through `BMKStoreHttp.bytes()`
  with `BMKStoreGuard.MAX_PREVIEW_BYTES`, everything on `Dispatchers.IO`. Card = 320 px, sheet =
  560 px, sticker thumbnails = 200 px.
- `BMKStorePreview` uses the same loader (`maxPx = 320`, new optional parameter, existing call sites
  use named arguments so nothing else changed).
- `BMKIosProgress` — twelve tapering bars, drawn as strokes, no images and no per-frame allocation;
  it replaces every Material `CircularProgressIndicator` in the store (page loading, the install
  dots, the sticker sheet, the refresh button in the bar, fonts and sounds pages).

The catalog load itself was already off the main thread and the grids were already lazy; the
weight was the pictures, which is what changed.

## 6. Blue accents, everywhere he actually sees them

`theme/bmk_keyboard_theme.kt`

The setting was reaching the action key, the swipe trail, the selection fill and the trackpad —
which is exactly the list he said was not what he sees. The gap: **the ordinary key press**. With
Blue Accents on, a pressed letter key still drew `keyBackgroundPressed` (`#D8DADF` light /
`#8E8E93` dark) — grey — because `withBlueAccents()` never touched it. The suggestion the keyboard
is about to use had the same problem (`suggestionAutocorrectBackground` stayed white).

`withBlueAccents()` now also sets:
- `keyBackgroundPressed` — the pressed colour pulled 32 % (light) / 45 % (dark) toward the accent,
  keeping the transparency the look already had, so a press reads blue on every key;
- `modifierKeyBackgroundPressed` — the same for shift / 123 / backspace;
- `suggestionAutocorrectBackground` — the highlighted suggestion tinted toward the accent.

Order is unchanged and still correct: `ThemeEngine.finish()` applies Blue Accents *after* the
theme tint and *before* the Colour Editor's own colours, and every surface that resolves a theme
goes through `finish()` with `prefs.blueAccents` (keyboard: `BMKInputMethodService` and
`KeyboardTheme.resolveTheme`; previews: Settings home, Appearance, Layout Editor, Colour Editor).
There is no path left that draws the neutral pressed colour while the setting is on, unless the
user has deliberately set that colour in the Colour Editor (which then wins, by design).

## 7. Language

`assets/i18n/extra_ar.json` (+62 Arabic keys), `assets/i18n/fr.json`, `assets/i18n/es.json`
(+62 each), `writingtools/bmk_writing_tools_panel_view.kt`

How this app's i18n works, confirmed in `i18n/bmk_i18n.kt`: the English text **is** the key, the
lookup falls back to English silently, and `I18n.load()` also reads `assets/i18n/extra_<code>.json`
for newer strings (the main file wins on a collision). Previous rounds already used that file for
Arabic — it had 479 keys before this round, none of them in `ar.json` — so the new keys went there
too, in the same Egyptian voice as the rest of it, and into `fr.json` / `es.json` at the end.

Why AI settings stayed English: the **panel** (`WritingToolsPanelView`) had 18 strings with no
Arabic key at all — "Fix grammar", "Shorten", "Key points", "Your change", "Set up AI", "Ask AI",
"YOUR SELECTION", "THE TEXT BEFORE THE CURSOR", "Insert types the answer at the cursor.",
"On-device tools · tap to connect an AI service", "Gemini · tap to change", the long setup line,
and the error card's title. The settings *page* was already covered; the panel was not. All of
them are keys now, plus the four new AI-step strings and everything else this round added.

Also fixed in the same sweep: `Sounds & Haptics`, `Keystroke sounds`, `follow Keyboard Height`,
`same as portrait`, `Small`, `1 on`, `{0} on`, `iOS emoji`, `Default`.

Every string added this round goes through `tr()` or the app's own `Text` (which applies `tr`), and
every one of them has a key. A rescan of the whole tree now finds no user-visible string in the AI
panel, the AI settings, the first run or the store without an Arabic entry — the only misses left
are non-text (animation labels, tags) and deliberate samples (`AIza…`, `gpt-4o-mini`,
`omw → On my way!`).

---

## Last round's six, checked in this tree

1. **Ownership pass** — clean. `grep -r org.iosclone src/` finds nothing, in main, test or debug.
   All 102 test files are under `com.bmcodz.keyboard`.
2. **Both icons** — present and wired: `mipmap-anydpi-v26/ic_launcher.xml` and
   `ic_launcher_round.xml` declare `background` + `foreground` + `monochrome`, and
   `ic_launcher_foreground.png` / `ic_launcher_monochrome.png` exist at mdpi→xxxhdpi. The manifest
   points at `@mipmap/ic_launcher` and `@mipmap/ic_launcher_round`.
3. **AI panel** — the file that needed the compile fix is correct: every `GlassUi` call matches its
   declaration (`ui.text(value, sizeSp: Float, color, bold)`, `ui.pill(label, iconName, filled,
   onClick)`, `ui.circleButton(icon, description, tint, onClick)`, `ui.separator(insetStartDp:
   Float)`, `ui.card(radiusDp: Float)`), the `LayoutParams` widths are `Int` and the weights are
   `Float`, and the `Int`-vs-`Float` and missing-argument errors are gone. What was *missing* was
   the language (point 7) and a real key check on Paste Key (point 4) — both fixed.
4. **Blue accents** — see point 6. Half-done before: the pressed key was never tinted.
5. **Arabic ↔ English translation, offline download, toolbar entry** — in place: the toolbar's
   `translate` tool is wired in `BMKInputMethodService` (`"translate" -> sink.addTool(...)`), the
   panel shows the pack download with progress, and `TranslateLanguages.defaults()` still defaults
   to the ar↔en pair. The download is now also reachable from the one first-run screen.
6. **Back handling across overlays** — in place. Every sheet and dialog calls
   `BMKBackClosesOverlay` (11 call sites), the Settings activity re-dispatches Back instead of
   swallowing it, and the store sits in a `Dialog` whose `onDismissRequest` closes it.

---

## What could not be verified without a build, and the risk I am carrying

- **Compilation.** Checked by hand against every declaration used; not compiled. The two new files
  are self-contained and small (`BMKStoreImages`, `BMKIosProgress`), and the riskiest edits are
  inside existing functions rather than new ones.
- **`REORDER_TASKS` + `moveTaskToFront`.** The API and permission are correct, but whether the
  jump back actually happens depends on the OEM's background-activity policy. The step is written
  so that a refusal costs nothing (resume check finishes it), but only a device can confirm the
  nice version.
- **The AI key check** calls the provider over the network. The code path is the one Settings
  already uses (`listModels`), but the exact wording of a provider's rejection is only visible on a
  real device.
- **ML Kit's translation row** reports no percentage while a model downloads (ML Kit does not
  expose one), so that row slides rather than inventing a number. It is done when `prepare()`
  returns.
- **Blue accents on a *custom* theme.** If the user has set a pressed-key colour in the Colour
  Editor, that colour still wins over the accent — by design, but worth knowing before he reports
  it as "not blue" while a custom look is on.
- **The store's theme-detail screen** still decodes its full-screen background at full size. That
  is deliberate (it is a full-screen image, not a row), and it is the only full-size decode left.
- **`bmk_store_screen.kt` no longer has `bmkDownloadBitmap`.** If anything outside this tree
  referenced it, it was private to the file, so nothing can.

## Files

```
src/main/AndroidManifest.xml                                              REORDER_TASKS
src/main/assets/i18n/extra_ar.json                                        +62 Arabic keys
src/main/assets/i18n/fr.json                                              +62 French keys
src/main/assets/i18n/es.json                                              +62 Spanish keys
src/main/java/com/bmcodz/keyboard/theme/bmk_keyboard_theme.kt             blue accents on pressed keys + suggestion
src/main/java/com/bmcodz/keyboard/settings/bmk_settings_activity.kt        notification permission only on demand
src/main/java/com/bmcodz/keyboard/settings/bmk_settings_registry.kt        the Automatic Updates switch asks for it
src/main/java/com/bmcodz/keyboard/settings/ui/bmk_onboarding_kit.kt        per-row download state + Retry
src/main/java/com/bmcodz/keyboard/settings/ui/bmk_onboarding_screen.kt     return-to-app, one downloads page, AI step
src/main/java/com/bmcodz/keyboard/writingtools/bmk_writing_tools_panel_view.kt   key checked before "active"
src/main/java/com/bmcodz/keyboard/store/bmk_store_images.kt               NEW: cached, downsampled store pictures
src/main/java/com/bmcodz/keyboard/store/bmk_ios_progress.kt               NEW: iOS activity indicator
src/main/java/com/bmcodz/keyboard/store/bmk_store_screen.kt               thumbnails, iOS progress, no full-size decodes
src/main/java/com/bmcodz/keyboard/store/bmk_store_preview.kt              same loader, size-aware cache
src/main/java/com/bmcodz/keyboard/store/bmk_fonts_page.kt                 iOS progress
src/main/java/com/bmcodz/keyboard/store/bmk_sounds_page.kt                iOS progress
```
