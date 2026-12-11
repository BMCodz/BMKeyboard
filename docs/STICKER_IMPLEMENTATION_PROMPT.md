# Task: Port the Complete Sticker Packs System from WM Keyboard into BMKeyboard

You are working on two existing Android projects:

**TARGET PROJECT — Modify this project only**
- Local path: `D:\AndroidDev\BMKeyboard`
- Repository: https://github.com/qxmcu/ios-keyboard-android
- Package namespace: `org.iosclone.keyboard`

**REFERENCE PROJECT — Read and study this project**
- Local path: `D:\AndroidDev\wmkeyboard`
- Repository: https://github.com/wasi-master/wmkeyboard

## 1. Main Objective

Port and integrate the complete, working **Sticker Packs** feature from WM Keyboard into BMKeyboard.

I do NOT want a visual-only recreation.

I want the actual functionality: sticker storage, pack management, import pipelines, source integrations, previews, selection, and keyboard insertion.

Use WM Keyboard as the functional reference, but adapt its implementation to BMKeyboard's existing architecture, UI design, package structure, dependencies, and Android compatibility.

**Critical target-project clarification:**

BMKeyboard currently has NO actual sticker-pack system and NO sticker browsing panel inside its keyboard.

The existing `EmojiStickerHelper` only handles rendering and sending certain emoji PNG images. It is NOT an existing sticker library or sticker-pack implementation.

You must build the sticker-pack feature from scratch and integrate it into the existing emoji interface.

The intended user experience is:

1. Open the emoji screen from the keyboard.
2. Find a new **Stickers icon** alongside the existing emoji category/navigation icons.
3. Tap it to switch from the emoji grid to the user's installed sticker packs.
4. Browse the installed packs and their stickers.
5. Tap a sticker to send it into the currently focused application, where supported.
6. Switch back to emojis without closing the keyboard.

The user must also have a dedicated **Stickers** section in Settings for creating, importing, exporting, and managing sticker packs.

**Important:** Inspect the actual local source directories first. The local repositories may be on different branches or contain modifications that do not exist on their GitHub default branches. Treat the local checked-out source as authoritative.

---

## 2. Mandatory Safety Rules

Before changing anything:

1. Inspect `git status`, current branches, and recent commits in both projects.
2. Identify modified, untracked, and user-owned files.
3. Never reset, checkout another branch, rebase, clean, or overwrite existing user changes.
4. Do not modify the WM Keyboard project. It is a reference only.
5. Do not replace BMKeyboard's Gradle configuration, package namespace, application ID, signing configuration, or existing keyboard implementation.
6. Do not perform a wholesale copy of WM Keyboard's app or module structure.
7. Reuse existing BMKeyboard components whenever appropriate.
8. Do not introduce unrelated features or break existing emoji, clipboard, typing, translation, dictation, or settings functionality.

Work incrementally and validate each major integration stage.

Do not stop after producing an audit or a plan. Perform the implementation as well.

---

## 3. Phase One: Deep Source Audit

Study the following WM Keyboard implementation and its complete dependency chains.

### Main Sticker Packs screen

`app/src/main/java/com/wasimaster/wmkeyboard/app/StickerPackScreens.kt`

Understand:
- StickerPacksScreen
- StickerPackScreen
- Pack creation and deletion
- Pack renaming
- Sticker selection
- Image import
- Import and export launchers
- Individual sticker operations
- Repository entry points
- Import progress and error handling
- Navigation between the pack list, pack details, and import screens

### Shared sticker storage and processing

Study:

`core/content/src/main/java/com/wasimaster/wmkeyboard/core/stickers/`

Especially:
- StickerPacks.kt
- StickerPackStore.kt
- StickerPackAdoption.kt
- StickerPackFile.kt
- StickerArchive.kt
- StickerImage.kt
- StagedStickerPack.kt
- StickerKeywords.kt

Understand how pack metadata, image files, unique identifiers, MIME types, animations, and source identifiers are stored and managed.

### Importing stickers

Study:
- `app/src/main/java/com/wasimaster/wmkeyboard/app/StickerPicking.kt`
- `app/src/main/java/com/wasimaster/wmkeyboard/app/WhatsAppStickerScreens.kt`
- `core/content/src/main/java/com/wasimaster/wmkeyboard/core/stickers/whatsapp/WaStickersFile.kt`

### Signal

Study:
- `app/src/main/java/com/wasimaster/wmkeyboard/app/SignalStickerScreens.kt`
- `feature/addons/src/main/java/com/wasimaster/wmkeyboard/core/addons/SignalStickerDownloads.kt`
- `core/content/src/main/java/com/wasimaster/wmkeyboard/core/stickers/signal/SignalPackManifest.kt`
- SignalStickerCrypto and all required dependencies.

### Telegram

Study:
- `app/src/main/java/com/wasimaster/wmkeyboard/app/TelegramStickerScreens.kt`
- `feature/addons/src/main/java/com/wasimaster/wmkeyboard/core/addons/TelegramStickerDownloads.kt`
- `core/content/src/main/java/com/wasimaster/wmkeyboard/core/stickers/telegram/TelegramStickerSet.kt`
- TGS and WEBM processing dependencies.

### Community sticker repository

Inspect:
- `app/src/main/java/com/wasimaster/wmkeyboard/app/AddonScreens.kt`
- `core/addons/src/main/java/com/wasimaster/wmkeyboard/core/addons/AddonRepo.kt`
- `core/addons/src/main/java/com/wasimaster/wmkeyboard/core/addons/AddonStore.kt`
- `feature/addons/src/main/java/com/wasimaster/wmkeyboard/core/addons/AddonInstaller.kt`
- AddonDownloadManager.kt
- AddonPreviewContent.kt
- AddonRepoCodec.kt
- AddonReconciler.kt

Understand how sticker pack repositories are listed, refreshed, previewed, downloaded, installed, updated, and uninstalled.

You should port the sticker-related repository functionality without unnecessarily importing unrelated addon types or the entire unrelated addon system.

### Keyboard integration

Study:
- `feature/ime/src/main/java/com/wasimaster/wmkeyboard/ime/ui/OwnStickerMenu.kt`
- `feature/ime/src/main/java/com/wasimaster/wmkeyboard/ime/stickers/OwnStickerController.kt`
- Relevant sticker functionality inside MediaToolPanels.kt.

Understand how stored stickers become keyboard items and how the user interacts with them.

---

## 4. Phase Two: Analyze BMKeyboard Before Integration

The target project has a different architecture.

Inspect these files and their actual dependencies:

### Settings

- `app/src/main/java/org/iosclone/keyboard/settings/SettingsActivity.kt`
- `app/src/main/java/org/iosclone/keyboard/settings/KeyboardPreferences.kt`
- `app/src/main/java/org/iosclone/keyboard/settings/ui/IOSSettingsScreen.kt`
- `app/src/main/java/org/iosclone/keyboard/settings/ui/ExtraSettings.kt`
- `app/src/main/java/org/iosclone/keyboard/settings/ui/SettingsComponents.kt`
- `app/src/main/java/org/iosclone/keyboard/settings/ui/SettingsTheme.kt`

The settings interface is Jetpack Compose.

Create the Sticker Packs management screens using the existing BMKeyboard iOS-style visual language:
- Existing glass appearance and backgrounds.
- Existing grouped cards.
- Existing settings rows and dialogs.
- Existing typography, spacing, and colors.
- Existing navigation and back behavior.

Do not copy WM Keyboard's Compose design directly.

### Keyboard

Inspect:
- `app/src/main/java/org/iosclone/keyboard/service/IOSInputMethodService.kt`
- `app/src/main/java/org/iosclone/keyboard/view/EmojiPickerView.kt`
- `app/src/main/java/org/iosclone/keyboard/view/ToolCatalog.kt`
- `app/src/main/java/org/iosclone/keyboard/view/ToolsBar.kt`
- `app/src/main/java/org/iosclone/keyboard/emoji/EmojiStickerHelper.kt`

The keyboard interface currently uses Android Views.

Understand:
- How panels are created.
- How panels are displayed and hidden.
- How the ToolsBar works.
- How EmojiPickerView is created and configured.
- How emoji categories and navigation buttons are drawn.
- How the current input connection is accessed.
- How images are inserted into supported applications.

**Do not assume a sticker panel already exists in BMKeyboard. Build it.**

Do not assume that a Compose screen can be inserted directly into the IME.

Choose an implementation compatible with the existing panel architecture.

---

## 5. Phase Three: Implement the Sticker Management System

Create a proper sticker domain/storage layer inside BMKeyboard.

It must support:

### Pack management

- Create a new sticker pack.
- Display all existing packs.
- Open a pack.
- Rename a pack.
- Delete a pack with confirmation.
- Display the number of stickers in each pack.
- Display previews or thumbnails.
- Add images from the device.
- Delete individual stickers.
- Select multiple stickers.
- Reorder stickers.
- Move or copy stickers between packs.
- Edit sticker names and keywords where practical.

### Persistent storage

Implement reliable local storage for:
- Pack identifiers.
- Pack names.
- Sticker identifiers.
- Sticker file names.
- MIME types.
- Animated/static status.
- Aspect ratios.
- Keywords.
- Import source.
- Creation and modification information.

Use a single shared store or repository accessible from both the Settings Activity and the Input Method Service.

The keyboard and the management screen must always read the same sticker data.

Do not maintain two independent stores that can become inconsistent.

Use application-private storage for imported sticker files.

Preserve unique, generated filenames and safe file references.

Use reasonable limits on pack count, stickers per pack, source file size, and total archive size.

Use background dispatchers for image processing and large imports.

---

## 6. Phase Four: Implement Every Required Import Source

### A. Import custom sticker pack files

Implement the WM-compatible `.wmstickers` format.

The reference format uses:
- ZIP archive.
- `pack.json` manifest.
- Sticker image files.
- Versioned metadata.

Support:
- Selecting a file through Android's Storage Access Framework.
- Reading its metadata.
- Previewing the stickers.
- Selecting which stickers to import.
- Creating a new pack from the import.
- Reporting invalid or unreadable files.
- Handling duplicate imports safely.
- Preserving compatibility with WM Keyboard exported sticker packs.

Implement export too, preferably preserving interoperability.

If a BM-branded extension or format is introduced, it must not break importing existing WM-compatible files.

Also inspect and support the reference bulk pack format when it is part of the actual user-facing import/export flow.

### B. WhatsApp sticker import

Implement all three flows found in WM Keyboard:

**1. Import a `.wastickers` pack file**
- Accept the appropriate ZIP MIME types.
- Parse title and author metadata.
- Identify actual sticker images.
- Exclude tray/cover images appropriately.
- Preview and select stickers.
- Add the selected stickers into a pack.

**2. Import stickers from WhatsApp's local sticker folder**

Reference folder:

`Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers`

Use Android's Storage Access Framework and a directory picker.

Do not rely on unrestricted storage access.

Account for Android scoped-storage restrictions and user-granted URI permissions.

Scan the selected folder and its eligible image files safely.

**3. Select multiple WhatsApp stickers**

Allow the user to open the WhatsApp sticker folder with a document picker and select multiple individual images.

Allow the user to:
- Create a new destination pack.
- Add the selected images to an existing pack.
- Select which images should be added.
- See import progress and errors.

Important: WhatsApp does not expose an unrestricted API for reading its private sticker packs. Reproduce the actual supported file/folder-based import behavior from WM Keyboard rather than pretending there is a direct WhatsApp API.

### C. Signal sticker packs

Implement a complete Signal import flow:

- Enter or paste a Signal sticker pack link.
- Parse pack ID and decryption key correctly.
- Fetch the pack manifest.
- Decode the Signal manifest format.
- Fetch and decrypt sticker images.
- Show pack title, author, cover, and sticker previews.
- Let the user select stickers.
- Import the selected stickers.
- Mark previously imported packs so they are recognizable.
- Show errors for invalid links, unavailable packs, decryption failures, and failed downloads.

Preserve the source identification mechanism so Signal packs can be recognized later.

Never log private pack keys or sensitive URLs.

### D. Telegram sticker sets

Implement the full Telegram workflow:

- Accept a `t.me/addstickers/...` link or a valid set name.
- Parse and validate the set name.
- Display a Telegram Bot API token field.
- Explain how users obtain their own bot token from `@BotFather`.
- Fetch the sticker set.
- Show its title and sticker previews.
- Allow selecting individual stickers or the full set.
- Download and import the chosen stickers.
- Recognize previously imported sets.
- Handle rate limiting, retries, unavailable stickers, and network failures.

**Telegram security requirement:**

Never hardcode a shared bot token.

The token belongs to the user and must be stored securely using Android's secure storage capabilities.

Never expose it in logs, crash messages, analytics, or unmasked UI.

Reuse the reference project's actual Telegram API implementation where possible.

Support the actual sticker formats handled by the reference implementation. Do not silently pretend an animated sticker has been imported correctly if its format cannot be processed.

---

## 7. Phase Five: Community Sticker Repository

Bring over the Sticker Packs repository functionality.

The user should be able to:

- Browse available sticker repositories.
- Refresh repository content.
- See available sticker packs.
- Open pack details.
- Preview available stickers.
- Download a sticker pack.
- Install it into the local sticker library.
- See whether a pack is already installed.
- Update or uninstall repository-installed packs where supported.
- Receive meaningful errors when the repository or download is unavailable.

Inspect the source repository format and actual repository configuration in the reference checkout.

Do not invent API endpoints or manifest schemas.

Port the minimum necessary repository and downloader functionality while avoiding unrelated themes, sounds, fonts, plugins, and other addon systems unless a shared dependency is genuinely necessary.

All network operations must use background execution and report progress.

---

## 8. Phase Six: Build the Sticker Browser Inside the Existing Emoji Screen

**This is a critical requirement and must not be skipped.**

BMKeyboard currently has an emoji picker but no actual sticker-pack browser.

The sticker browser must be accessible directly from the existing emoji screen, without forcing the user to open Settings or leave the keyboard.

### A. Add a Stickers icon to EmojiPickerView

Modify:

`app/src/main/java/org/iosclone/keyboard/view/EmojiPickerView.kt`

Add a dedicated **Stickers icon/tab** alongside the existing emoji category/navigation icons.

Design requirements:

- Use the existing emoji screen layout and visual style.
- Place the new icon in the existing category/navigation area wherever it fits naturally.
- Use a clear sticker-related icon, not a text-only placeholder.
- Add proper selected and unselected states.
- Use the existing theme colors and dark/light behavior.
- Preserve existing category icons and their behavior.
- Do not remove or alter existing emoji functionality.
- Do not replace the emoji screen with a completely different activity.

When the user taps the Stickers icon, the current emoji content area must switch to a sticker-browser view.

The user must be able to return to the emoji grid immediately through the emoji/category navigation.

The transition should feel like switching between emoji categories, not launching another application screen.

### B. Sticker browser layout

Create a dedicated sticker browser component compatible with BMKeyboard's Android View architecture.

Recommended layout:

**1. Pack selector**

A horizontal strip displaying the installed sticker packs.

Each pack should have:
- A representative thumbnail or cover.
- A selected state.
- An accessible content description.
- A sensible fallback icon when no thumbnail exists.

The first pack can be selected automatically when the sticker browser opens.

**2. Sticker grid**

Display stickers from the currently selected pack in a responsive grid.

Requirements:
- Use image previews from the actual persistent sticker storage.
- Support scrolling.
- Preserve aspect ratios where possible.
- Load images efficiently.
- Avoid decoding every full-resolution image simultaneously.
- Provide caching and sensible memory handling.
- Display animated stickers appropriately when supported.
- Keep the panel responsive on different screen sizes.

**3. Sticker selection**

When a sticker is tapped:
- Attempt to insert/send that actual sticker through the current input connection.
- Verify target application MIME compatibility.
- Use the proper URI permission mechanism.
- Give useful feedback if sending fails.
- Do not insert a fake placeholder or a text filename.
- Do not close the keyboard unnecessarily.

**4. Empty states**

Handle these cases:

- No sticker packs installed.
- Pack exists but contains no valid stickers.
- Selected pack has become unavailable.
- Image cannot be decoded.

When no packs are installed, display an empty state with:
- A sticker-related icon or illustration.
- A short message such as "No stickers yet".
- A button/action that opens the Sticker management section in Settings.

The user must not be directed to a dead screen.

### C. Navigation and state

Implement the following behavior:

- Emoji screen opens with its existing default emoji state.
- Tapping Stickers switches to the sticker browser.
- Selecting a pack updates the grid.
- Switching back to Emoji restores the normal emoji screen.
- Reopening Stickers should show the installed packs.
- If possible, remember the last selected pack.
- A pack added while Settings is open must become available after returning to the keyboard.
- A deleted pack must disappear from the sticker browser without requiring a device restart.

Keep the current emoji recent-items state, category selection, search behavior, and keyboard state intact.

Use a reliable refresh mechanism so the IME sees changes made in Settings.

Do not create duplicate repositories or a separate copy of sticker data for the keyboard.

### D. Optional ToolsBar entry

A Stickers entry may also be added to the existing ToolsBar as a secondary shortcut.

If implemented, it must open the same sticker browser used by the emoji screen.

It must not create a second sticker UI or a separate navigation path with different state.

The primary and mandatory entry point remains the new Stickers icon inside EmojiPickerView.

---

## 9. Phase Seven: Create a Dedicated Stickers Section in Settings

Add a dedicated section named exactly:

**Stickers**

Recommended placement: the existing Tools tab.

Do not hide sticker management inside an unrelated Emoji or Clipboard section.

The Settings section should provide access to:

- Manage Sticker Packs.
- Create a new pack.
- Import a custom sticker pack file.
- Import from WhatsApp.
- Import from Signal.
- Import from Telegram.
- Browse/import from sticker repositories.
- Export existing packs.

Use the existing BMKeyboard settings design and navigation system.

Opening Sticker Packs should display the full pack-management interface.

The empty state must provide useful actions rather than leaving the user with a blank screen.

### Pack management screen

The management screen should include:
- Page title: Sticker Packs.
- Existing installed packs.
- Pack thumbnails and sticker counts.
- Create pack action.
- Import source actions.
- Individual pack details.
- Export and delete options.
- Import and download progress.
- Clear error and success messages.

Use the existing glass appearance, grouped cards, and iOS-style settings components.

Respect existing back navigation and activity lifecycle behavior.

Do not display buttons or rows that do nothing.

---

## 10. Phase Eight: Send Stickers into Other Applications

This is required for the feature to be usable.

BMKeyboard currently uses `EmojiStickerHelper` and `InputConnectionCompat.commitContent` to send PNG images.

Extend or adapt that implementation for locally stored stickers.

Requirements:
- Check the target application's accepted MIME types using `EditorInfoCompat`.
- Support compatible static and animated formats where the target application accepts them.
- Use the existing FileProvider authority and URI-grant mechanism.
- Use content URIs, never raw `file://` paths.
- Ensure the receiving application gets the required read permission.
- Handle failed `commitContent` operations gracefully.
- Do not corrupt or replace the user's composing text.
- Preserve the current emoji sticker insertion behavior.

Inspect the existing `AndroidManifest.xml` and `app/src/main/res/xml/file_paths.xml`.

Extend the existing FileProvider configuration if necessary.

Do not create a duplicate FileProvider or authority.

If the currently focused application does not support image insertion, explain that clearly and provide a sensible fallback where possible.

Do not falsely report that an unsupported application received a sticker.

---

## 11. Phase Nine: Security, Reliability, and Performance

Preserve the defensive behavior of the reference implementation.

Specifically:

- Protect ZIP imports against path traversal.
- Protect against ZIP bombs and oversized files.
- Generate filenames internally; never trust archive filenames as filesystem paths.
- Validate MIME types and image contents.
- Reject invalid image data safely.
- Use staging storage for imports that require user selection.
- Clean up abandoned staging directories.
- Handle low storage and failed writes.
- Prevent duplicate or inconsistent pack records.
- Keep large downloads and processing off the main thread.
- Handle network timeouts, retryable errors, and rate limits.
- Provide cancellation or safe screen-exit behavior for long-running imports.
- Avoid unnecessary storage permissions.
- Do not upload private local stickers anywhere unless the user explicitly invokes a feature that requires it.

Respect Android 8+ compatibility because the current project has `minSdk = 26`.

Do not reduce the existing minSdk or target SDK.

### Keyboard performance

The sticker browser is part of an Input Method Service, so memory and responsiveness are especially important.

- Do not load all full-size sticker images into memory.
- Use thumbnails or appropriately sized decoded previews.
- Reuse image loading/caching strategies when suitable.
- Avoid long synchronous disk reads on the main thread.
- Avoid recreating the entire emoji screen every time the sticker tab changes.
- Ensure the keyboard can open and close normally after sticker usage.
- Release unnecessary resources when the IME is destroyed.

---

## 12. Phase Ten: Dependencies and Licensing

Do not blindly copy WM Keyboard's Gradle files or modules.

Determine the minimal dependency closure required for the sticker system and integrate it into BMKeyboard's existing single-app-module structure.

Avoid unnecessary libraries and large dependencies.

The WM Keyboard repository is MIT-licensed. If you reuse or adapt its code:
- Preserve the relevant copyright notices.
- Include the MIT license/required attribution in an appropriate `THIRD_PARTY_NOTICES.md` or equivalent.
- Do not remove existing BMKeyboard license notices.
- Inspect licenses of any imported sticker assets or bundled data separately.

Do not copy third-party sticker images into BMKeyboard's assets without checking their usage rights.

---

## 13. Phase Eleven: Testing and Acceptance Criteria

The implementation is complete only when these scenarios work:

### Sticker management
1. Create a new pack.
2. Rename and delete a pack.
3. Add local images to a pack.
4. Open a pack and manage its stickers.
5. Import an existing `.wmstickers` file.
6. Export a pack and import it again.
7. Verify pack persistence after closing and reopening the app.

### External imports
8. Import a `.wastickers` file.
9. Select images from the WhatsApp folder using SAF.
10. Import selected WhatsApp images into an existing pack.
11. Open a Signal link, preview its pack, and import stickers.
12. Configure a Telegram bot token and import a Telegram set.
13. Browse and install an available community sticker pack.

### Keyboard integration — mandatory
14. Open the normal emoji picker.
15. Verify that the new Stickers icon is visible.
16. Tap the Stickers icon and verify that the sticker browser opens inside the keyboard.
17. Verify that installed packs appear in the pack selector.
18. Switch between multiple packs.
19. Verify that each pack displays its actual stickers.
20. Tap a compatible sticker and verify that it is sent to the target application.
21. Verify that unsupported target applications fail gracefully.
22. Return from Stickers to Emoji without breaking the existing emoji picker.
23. Verify that the existing emoji categories, search, and recents still work.
24. Add a new pack in Settings and verify it appears in the keyboard.
25. Delete a pack in Settings and verify it disappears from the keyboard without restarting the device.
26. Verify that the empty state offers a working route to Sticker management.

### Regression
27. Verify that existing emoji insertion still works.
28. Verify that clipboard functionality remains intact.
29. Verify that keyboard settings and theme behavior remain intact.
30. Verify that switching between keyboard panels works normally.

Add unit tests for:
- Sticker pack serialization.
- Pack creation, rename, deletion, and persistence.
- Image normalization.
- Manifest parsing.
- File format validation.
- ZIP safety limits.
- Source identifier handling.
- Import selection and adoption logic.

Add UI or instrumentation tests for:
- Sticker tab visibility and switching.
- Pack selector behavior.
- Empty states.
- Sticker grid loading.
- Highest-risk import and insertion flows where practical.

---

## 14. Phase Twelve: Build Validation

After implementation, run the appropriate checks from the BMKeyboard project root.

At minimum:

`.\gradlew.bat :app:testDebugUnitTest`

`.\gradlew.bat :app:assembleDebug`

Fix errors introduced by your changes.

Do not modify unrelated components just to silence unrelated pre-existing failures.

If a test or build cannot run because of an environmental issue, report the exact blocker honestly.

---

## 15. Required Final Report

Create a Markdown report inside BMKeyboard:

`docs/STICKER_PACKS_IMPLEMENTATION_REPORT.md`

Include:

1. Architecture of the implemented sticker system.
2. Feature-by-feature implementation status.
3. New files created.
4. Existing files modified.
5. Dependencies added and why.
6. Android permissions and FileProvider changes.
7. Import/export formats supported.
8. Repository integration details.
9. Signal and Telegram implementation details.
10. Keyboard sticker browser design and navigation.
11. How the Stickers icon was integrated into EmojiPickerView.
12. How Settings exposes the dedicated Stickers section.
13. Sticker insertion behavior and MIME compatibility.
14. Tests executed and their results.
15. Build results.
16. Known limitations and unfinished items.
17. Licensing and third-party attribution.

Also create:

`docs/STICKER_PACKS_CHANGELOG.md`

Summarize the implementation and important design decisions.

### Final instruction

Work inside `D:\AndroidDev\BMKeyboard`.

Use `D:\AndroidDev\wmkeyboard` only as the reference.

Implement the real feature end to end.

**The most important UI requirement is that the user must be able to open the emoji screen, tap the new Stickers icon, browse their installed sticker packs, and send an actual sticker without leaving the keyboard.**

The second required entry point is the dedicated **Stickers** section in Settings, where all pack-management and import functionality is available.

Do not stop at a UI mockup, do not leave placeholder buttons, do not introduce fake repository content, and do not claim that a source integration works until it has been implemented and validated.

Prioritize a stable, maintainable integration over a quick copy-paste port.