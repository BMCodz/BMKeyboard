# BM Keyboard privacy policy

**App:** BM Keyboard for Android
**Package:** com.bmcodz.keyboard
**Developer:** Basem Mohamed (bmcodz)
**Effective date:** 16 December 2026

## The short version

- BM Keyboard has no account, no sign-in, and no server of ours that stores anything about you.
- There is no analytics, no crash reporting, no advertising and no tracking of any kind in the app.
- What you type is used on your phone to correct and predict words. It is not sent anywhere.
- Your clipboard history is kept on the phone only, and it skips password fields and anything the copying app marks as sensitive. You can clear it, and you can switch it off.
- A few features use the internet: the store and its announcements, the update check, Writing Tools, sticker imports, and one-time downloads of language data and the emoji font. Each is described below with exactly what it sends. None of them sends what you type, except Writing Tools, and only after you set it up and select text yourself.

Android warns you that a keyboard can see everything you type, because that is what a keyboard does. This policy explains what this one actually does with it.

## What the keyboard does with what you type

The keyboard reads the text in the field you are typing in so it can offer corrections and predictions, and it reads the characters around the cursor for the same reason. That work happens inside the app on your phone.

Words you use often, word pairs, and corrections you accept or undo are saved in a small database on the phone so the keyboard improves over time. You can delete it in **Settings › Data Management & Uninstall › Reset Keyboard Dictionary**. It is never uploaded.

The keyboard does not keep a log of what you type. It does not record which apps you type in.

**Incognito** stops all learning. You can switch it on from the keyboard toolbar, and a setting makes it come on by itself in fields that ask not to be learned from, such as private browser tabs. While Incognito is on, the keyboard also does not save clipboard history and does not remember emoji you use.

## Clipboard

When you copy text, the keyboard saves it in a local history so you can paste it again later. This is the same text Android already holds in the system clipboard.

- What is saved: text you copied, up to 100,000 characters per item.
- Where: a private database inside the app, readable only by BM Keyboard.
- How much: the 50 most recent items that you have not pinned.
- What is never saved: anything copied while a password field is focused, anything the copying app marked as sensitive (password managers mark their copies this way on Android 13 and later), and images or other non-text clipboard content.
- Controls: **Settings › Clipboard** has a switch to stop saving copies, a setting to delete old items after a chosen time, and **Clear Clipboard History**. Individual items can be deleted or pinned.

Clipboard history never leaves the phone.

## Voice dictation (microphone)

Dictation only runs after you grant the microphone permission and start it with the microphone key. It stops when you tap the key again, say "stop dictation", or are silent for 30 seconds.

You choose the engine in **Settings › Voice Input**:

- **Offline (Vosk).** The audio is transcribed on the phone by a speech model that runs on the device. Nothing is sent anywhere. The model for each language is a separate download of roughly 30 to 130 MB, fetched once from alphacephei.com when you ask for it.
- **Google.** The audio is handed to the speech recognition service installed on your phone. On most phones that is Google's, and Google may send the audio to its servers to transcribe it. That service is not part of BM Keyboard, and its handling of your audio is covered by Google's privacy policy, not this one.
- **Automatic.** Uses the offline model if you have downloaded it for that language, and otherwise uses the Google service.

BM Keyboard itself does not upload audio.

## Writing Tools

Writing Tools can proofread, rewrite or summarise text you have selected. It does nothing until you open it and choose a service in **Settings › Writing Tools**, and paste your own API key or point it at a service on your own computer.

When you use it, the text you selected and the instruction you chose are sent to the service you configured, and that service returns the rewritten text. The services offered are Google Gemini, OpenAI, Groq, OpenRouter, Mistral, Ollama or LM Studio on your own computer, or any other address you type in.

- Your API key is stored on the phone. It is deliberately left out of backups made by the app.
- If you tap the **Paste key** button while setting up, the app reads the clipboard once, at that moment, to find the key you copied. It does not read the clipboard at any other time for Writing Tools.
- What the service does with your text is governed by that service's terms and privacy policy. We do not receive a copy.
- If you point it at a computer on your own network, the text goes only to that computer.
- If you never set it up, nothing is ever sent.

## Translation

Translate uses Google ML Kit, which runs on the phone. The first time you use a language pair, its translation model is downloaded from Google. After that the translation happens on the phone, and the text you translate is not sent to anyone.

## The store, themes, stickers, fonts and sounds

The Store shows themes, sticker packs, tap-sound packs and fonts. The list and the files come from a public repository on GitHub (github.com/BMCodz/BMKeyboard, its `store` folder).

When you open the Store, the app downloads a small index file, plus preview images as you scroll. When you install an item, that item's files are downloaded. These requests contain nothing about you beyond what any web request carries: your IP address and the app's user agent string, `BMKeyboard-Store`. No text you have typed, no clipboard item and no setting is included.

The announcements ("What's New") at the top of Settings come from the same repository. They are fetched when you open Settings, and an image is fetched if an announcement has one. Announcement links open in your browser.

Sticker and theme files are saved on the phone. Nothing about which items you install is sent back.

## Language data and the emoji font

The app is small on purpose: the Arabic word list and the iOS-style emoji font are not inside it. English is built in.

- **Where they come from:** the app's own public repository on GitHub, github.com/BMCodz/BMKeyboard, from its `packs/dictionaries` and `packs/fonts` folders, over raw.githubusercontent.com. Each file is checked against a fingerprint (SHA-256) recorded in the app before it is used.
- **When they download:** on first run, and when you switch to Arabic for the first time. The first-run screens ask about the emoji font before anything is downloaded, and the emoji page shows the size before its Download button does anything.
- **What is sent:** the download request and nothing else. Like any download it carries your IP address and the app's user agent string. No text you have typed, no clipboard item and no setting is included, and nothing else leaves the device as part of this download.

The emoji font is Apple's artwork and is not ours to give you: see the note in the credits.

## Importing sticker packs from Telegram or Signal

You can import a sticker pack from a Telegram or Signal link. That is all these importers do, and they run only when you paste a link and confirm.

- **Telegram:** the request goes to api.telegram.org using a bot token that you create yourself with Telegram's @BotFather. The token is typed by you each time and is not stored by the app.
- **Signal:** the request goes to cdn-ca.signal.org for the pack id in the link you pasted.
- **Other links:** if you paste a sticker link from somewhere else, the app fetches it from that address.

The app never logs these addresses, because they contain your token or the pack key.

## Update checks

BM Keyboard checks for a newer version by reading a small file, `update.json`, from the same public repository as the store (github.com/BMCodz/BMKeyboard, its `store` folder). It reads that file when you open Settings, and a background job reads it at most twice a day, only when there is a network, and by default only on Wi-Fi. The background check can be turned off in **Settings › Software Update**; the read when you open Settings still happens, so a notice about an important update cannot be missed.

- The request contains nothing about you apart from your IP address and a user agent string.
- If the file names a newer version, the app shows a notice with the release notes. If the link in that file points to an app file, the app may download it in the background so the update is ready; otherwise the link simply opens in your browser.
- **Nothing installs itself.** Installing an update always needs a tap from you, and Android shows its own confirmation before any app is installed. There is no silent update.
- In this version the app declares Android's install permission for that update path. The permission does nothing on its own; Android only installs what you confirm.

## Permissions, and why each one exists

| Permission | Why the app asks for it |
| --- | --- |
| Vibration | Key haptics. |
| Internet and network state | The features above: the store, announcements, update checks, Writing Tools, sticker imports and one-time downloads. |
| Microphone (record audio) | Voice dictation, only after you start it with the microphone key. You can refuse it and still use the keyboard. |
| Install apps | The update path. Android asks you before anything is installed, and the app never installs silently. |
| Delete apps | If a downloaded update was signed with a different key, Android cannot install over the old copy, so the app asks Android to remove the old version, and you confirm. |
| Notifications | A notification when an update has downloaded. |
| Run at startup | Keeps the twice-daily update check scheduled after you restart the phone. |

BM Keyboard does **not** ask for: your location, your contacts, your calendar, your photos or files, your call log, SMS, your camera, or accessibility access to other apps.

## What the app does not do

- No analytics, no crash reporting, no advertising SDK, no attribution SDK.
- No account and no login.
- No device identifiers collected: no advertising ID, no IMEI, no Android ID.
- No selling, renting or sharing of personal data with anyone. There is nothing to sell.
- No reading of other apps' data. As a keyboard it sees the field you are typing in, and that is all.
- No plain-HTTP connection to any of its own services. Plain HTTP is allowed only for a local AI server address that you type in yourself, and the app's own hosts (GitHub, Google's Gemini API, Telegram) are pinned to HTTPS.

## Where your data lives, and for how long

Everything the app stores stays in the app's own private storage on your phone: preferences, learned words, text replacements, clipboard history, imported stickers, downloaded fonts and sounds, and downloaded language models. It stays until you delete it or uninstall the app. There is no copy on any server of ours, because there is no server.

## Backups

Android's automatic backup is switched off for BM Keyboard, so your settings, learned words and clipboard history are not copied into your Google backup.

The app can still make a backup you ask for: **Settings › Data Management & Uninstall › Back Up Everything** saves one file to your Downloads folder with your settings, themes, key images, shortcuts, pinned clips and learned words. Your API keys are deliberately left out. That file is yours, and what you do with it is up to you.

## Children

The app is not directed at children and collects nothing from anyone.

## Your choices

- Stop clipboard history, or clear it: **Settings › Clipboard**.
- Delete everything the keyboard learned: **Settings › Data Management & Uninstall › Reset Keyboard Dictionary**.
- Stop the keyboard learning in a sensitive field: **Incognito** in the toolbar, or **Settings › Privacy** for the automatic version.
- Turn off update checks: **Settings › Software Update**.
- Use only offline dictation, or no dictation: **Settings › Voice Input**.
- Never use Writing Tools, or remove the key.
- Uninstall the app.

## Deleting your data, and contacting us

There is no account to delete and no data held by us. To delete everything the app has stored, uninstall BM Keyboard, or use the delete controls above. Uninstalling removes the app's private storage from the phone. Android may offer to keep app data when you uninstall; choose to remove it if you want everything gone.

If you have a question about this policy, or want to report a problem, write to **bmbzns@gmail.com**, open an issue at **https://github.com/BMCodz/bm-keyboard-store/issues**, or contact the developer through **https://github.com/BMCodz**.

## Changes to this policy

If the app starts doing something new with data, this policy will be updated before that version is published, and the effective date above will change.

## How this policy was checked

Every statement here was checked against the app's source code, including its manifest, its network calls, its storage and its update path, rather than assumed. Where the code hands something to a service the developer does not control, such as your phone's speech service or an AI provider you chose, the policy says so instead of claiming the app is fully offline.
