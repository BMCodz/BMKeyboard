/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.bmcodz.keyboard.settings.ui.BMKSettingsRedirect
import com.bmcodz.keyboard.settings.ui.BMKSettingsTheme

class BMKSettingsActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_STORE_TAB = "open_store_tab"

        /**
         * Set while Settings is on screen, so the Automatic Updates switch can ask for the
         * notification permission at the moment it becomes the reason for it (v7.15). It used to
         * be asked on every open of Settings, which reads as "why does a keyboard want my
         * notifications?" when the only thing that ever posts one is the update check.
         */
        @Volatile internal var askForUpdateNotifications: (() -> Unit)? = null

        /** How often the update file is re-read while Settings is in front: fast enough to follow a
         *  change made on the owner's computer, small enough to be nothing (one tiny JSON). */
        private const val UPDATE_RECHECK_MS = 8_000L
    }

    private lateinit var preferences: KeyboardPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Draw behind the status bar, so the bar is the page's own colour instead of a strip of
        // the window background. Every Settings page pads its content by the status-bar inset
        // (home, subpages, store, theme page), so nothing moves under it; the colour and the icon
        // tint are set per page by BMKStatusBar().
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        preferences = KeyboardPreferences(this)
        // A link or a shortcut file that opened the app cold: onNewIntent only runs when the
        // activity already exists, so the first creation reads its own intent (v7.38).
        handleLaunchIntent(intent, first = true)
        com.bmcodz.keyboard.view.Motion.fontDir = CustomFonts.dir(this)
        // Before anything writes settings: new install or update (tiny APK, 1.6.0).
        FirstRun.decide(this, preferences)
        com.bmcodz.keyboard.i18n.I18n.init(this)
        preferences.setUpKeyboardLanguageOnce()
        // Neither call is needed to draw the first frame: sync is a JobScheduler binder round trip
        // and restoreAfterUpdate reads network state and file stats. Run them once the window has
        // painted, so opening Settings from the keyboard does not queue them ahead of the frame.
        askForUpdateNotifications = { requestNotificationPermissionIfNeeded() }
        window.decorView.post {
            FirstRun.restoreAfterUpdate(this, preferences)
            BMKUpdateJobService.sync(this)
        }

        // Back with nothing open leaves Settings the ordinary way. The content (pages, sheets,
        // alerts, the store) takes the press first through its own handlers; this callback is the
        // floor under them, and it re-dispatches instead of calling finish() so the system's own
        // exit (including the predictive-back animation) still runs and the activity is never
        // left half-closed by a press it decided not to handle (v7.14).
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
            }
        })

        setContent {
            BMKSettingsTheme {
                // v7.11: a fresh install gets the onboarding instead of the 1.6.0 setup card.
                // The new first-run flow is the whole of the first open: no Settings page is
                // built behind it, so nothing can be showing instead of it.
                var onboarding by androidx.compose.runtime.remember {
                    androidx.compose.runtime.mutableStateOf(!preferences.onboardingDone)
                }
                var setup by androidx.compose.runtime.remember {
                    androidx.compose.runtime.mutableStateOf(FirstRun.needsSetup(preferences) && preferences.onboardingDone)
                }
                // The update notice. store/update.json is read every time Settings opens and the
                // file alone decides: required, optional, or nothing at all. Nothing about a notice
                // is written to the phone any more - no saved body, no "seen" version, no
                // remembered "this one was required" - so flipping the file between required and
                // optional is followed on the next open, and Later only puts the card away for that
                // visit. The card is saved with the screen's own state (not on disk) so a rotation
                // does not blink it away; the read that follows replaces it either way.
                var noticeJson by androidx.compose.runtime.saveable.rememberSaveable {
                    androidx.compose.runtime.mutableStateOf<String?>(null)
                }
                val notice = noticeJson?.let { UpdateNotices.parse(it) }
                // The read runs while this screen is in front, and keeps running.
                //
                // Two things had to be true and only one of them was. Coming back to Settings
                // resumes the activity rather than recreating it, so a read tied to the first
                // composition never ran again. And a read tied to the resume event still misses the
                // way he actually works: the phone sits on Settings while he edits update.json on
                // his computer, and nothing about that is a lifecycle change - the screen never
                // stopped being resumed. So the file is read once on every resume and then again
                // every few seconds for as long as the screen is in front, which is the only way a
                // change made elsewhere can reach a screen that is already open.
                var screenVisible by androidx.compose.runtime.remember {
                    androidx.compose.runtime.mutableStateOf(true)
                }
                androidx.compose.runtime.DisposableEffect(Unit) {
                    val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                        when (event) {
                            androidx.lifecycle.Lifecycle.Event.ON_RESUME -> screenVisible = true
                            androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> screenVisible = false
                            else -> Unit
                        }
                    }
                    this@BMKSettingsActivity.lifecycle.addObserver(observer)
                    onDispose { this@BMKSettingsActivity.lifecycle.removeObserver(observer) }
                }
                androidx.compose.runtime.LaunchedEffect(screenVisible) {
                    if (!screenVisible || onboarding) return@LaunchedEffect
                    while (true) {
                        // Whatever the answer is, it replaces what is on screen - including "nothing
                        // newer than this build", which clears a card that is already showing.
                        val found = UpdateNotices.fetch(
                            this@BMKSettingsActivity,
                            AppUpdateChecker.currentVersionName(this@BMKSettingsActivity)
                        )
                        noticeJson = found?.let { UpdateNotices.toJson(it) }
                        // A few hundred bytes behind a unique URL, and only while this screen is
                        // open; it stops the moment the screen is paused.
                        kotlinx.coroutines.delay(UPDATE_RECHECK_MS)
                    }
                }
                androidx.compose.foundation.layout.Box {
                    // The automatic-update switch reschedules its own job in the preference
                    // setter, so nothing has to be wired through here (v7.13).
                    //
                    // The notice blurs the page behind it and takes it out of reach, required or
                    // optional alike: a page that is blurred but still live reads as a bug. What
                    // differs is only the way out - Later for an optional one, nothing for a
                    // required one. Modifier.blur renders on Android 12 and up; below that it does
                    // nothing and the scrim is what is left.
                    // v7.12: the download nudge. Once per visit to Settings, and after two
                    // refusals no more than once a day. It goes away for good once the emoji font
                    // and the Arabic dictionary are both on the phone.
                    var nudgeMissing by androidx.compose.runtime.remember {
                        androidx.compose.runtime.mutableStateOf<com.bmcodz.keyboard.settings.ui.DownloadNudge.Missing?>(null)
                    }
                    // Answered once per visit, whichever way he answers. "Not now" stores nothing,
                    // so without this the next resume would put the same card back up in a loop
                    // (v7.16). Survives rotation with the rest of the screen's state.
                    var nudgeAnswered by androidx.compose.runtime.saveable.rememberSaveable {
                        androidx.compose.runtime.mutableStateOf(false)
                    }
                    androidx.compose.runtime.LaunchedEffect(screenVisible, onboarding) {
                        if (!screenVisible || onboarding || nudgeAnswered) return@LaunchedEffect
                        if (com.bmcodz.keyboard.settings.ui.DownloadNudge.shouldShow(this@BMKSettingsActivity, preferences)) {
                            com.bmcodz.keyboard.settings.ui.DownloadNudge.noteShown(preferences)
                            nudgeMissing = com.bmcodz.keyboard.settings.ui.DownloadNudge.missing(this@BMKSettingsActivity, preferences)
                        }
                    }
                    val blocked = notice != null || nudgeMissing != null
                    androidx.compose.foundation.layout.Box(
                        Modifier.fillMaxSize()
                            // Nothing on this page can be touched while a notice is up:
                            // every pointer event is swallowed here, before any row or list sees
                            // it, so the page cannot scroll, press or open anything behind the sheet.
                            .then(if (blocked) Modifier.blockAllInput() else Modifier)
                            .then(
                                if (blocked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    Modifier.blur(18.dp)
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        if (!onboarding) BMKSettingsRedirect(prefs = preferences)
                    }
                    notice?.let { n ->
                        // Later puts the card away for this visit only; the next open reads the
                        // file again and the card comes back if the file still says so.
                        val later: (() -> Unit)? = if (n.mandatory) null else fun() {
                            noticeJson = null
                        }
                        com.bmcodz.keyboard.settings.ui.UpdateNoticeSheet(
                            notice = n,
                            onUpdate = {
                                // Never installs anything itself: the link opens, and Android asks
                                // before an APK goes in (v7.6).
                                com.bmcodz.keyboard.settings.AppUpdateChecker.openInBrowser(this@BMKSettingsActivity, n.url)
                                if (!n.mandatory) noticeJson = null
                            },
                            onLater = later
                        )
                    }
                    nudgeMissing?.let { m ->
                        com.bmcodz.keyboard.settings.ui.DownloadNudgeSheet(
                            context = this@BMKSettingsActivity,
                            missing = m,
                            onClose = {
                                com.bmcodz.keyboard.settings.ui.DownloadNudge.noteDismissedOnce(preferences)
                                nudgeAnswered = true
                                nudgeMissing = null
                            },
                            onHideForDay = {
                                com.bmcodz.keyboard.settings.ui.DownloadNudge.noteHiddenForDay(preferences)
                                nudgeAnswered = true
                                nudgeMissing = null
                            }
                        )
                    }
                    if (onboarding) com.bmcodz.keyboard.settings.ui.OnboardingScreen(
                        prefs = preferences,
                        onFinish = { iosEmoji ->
                            onboarding = false
                            preferences.onboardingDone = true
                            // The onboarding asks the same question the 1.6.0 card asked, so answer
                            // it here and the card never comes back.
                            FirstRun.applySetup(this@BMKSettingsActivity, preferences, iosEmoji = iosEmoji, wordLists = false,
                                translate = preferences.translationEnabled) { ok ->
                                if (!ok) android.widget.Toast.makeText(this@BMKSettingsActivity,
                                    com.bmcodz.keyboard.i18n.tr("Some downloads didn't finish. They'll retry from Settings."), android.widget.Toast.LENGTH_LONG).show()
                            }
                        }
                    )
                    if (setup) com.bmcodz.keyboard.settings.ui.SetupSheet(
                        choices = setupChoices(),
                        onContinue = { v ->
                            setup = false
                            FirstRun.applySetup(this@BMKSettingsActivity, preferences, iosEmoji = v[0], wordLists = false, translate = v[1]) { ok ->
                                if (!ok) android.widget.Toast.makeText(this@BMKSettingsActivity,
                                    com.bmcodz.keyboard.i18n.tr("Some downloads didn't finish. They'll retry from Settings."), android.widget.Toast.LENGTH_LONG).show()
                            }
                        },
                        onSkip = {
                            setup = false
                            FirstRun.applySetup(this@BMKSettingsActivity, preferences, iosEmoji = false, wordLists = false, translate = false)
                        }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        askForUpdateNotifications = null
        super.onDestroy()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        // From the keyboard while Settings was open: run the flow now (recreate keeps it simple).
        if (intent.getBooleanExtra("apply_ios_emoji", false)) { com.bmcodz.keyboard.settings.ui.IosEmojiStart.pending = true; recreate() }
        // Tests and support: show the first-run flow again without reinstalling.
        if (intent.getBooleanExtra("replay_onboarding", false)) { preferences.onboardingDone = false; recreate() }
        if (intent.getBooleanExtra("open_stickers", false)) { com.bmcodz.keyboard.settings.ui.StickerSettingsStart.pending = true; recreate() }
        intent.getIntExtra(EXTRA_OPEN_STORE_TAB, 0).takeIf { it > 0 }?.let {
            com.bmcodz.keyboard.settings.ui.SettingsStart.pendingStoreTab = it; recreate()
        }
        handleLaunchIntent(intent, first = false)
    }

    /**
     * What a link or a file that opened the app means. Used from onCreate (cold start) and from
     * onNewIntent (the app was already open), so a shared setup link and a tapped shortcut file
     * behave the same either way (v7.38).
     */
    private fun handleLaunchIntent(intent: android.content.Intent?, first: Boolean) {
        var wantsRebuild = false
        val file = shortcutFileFrom(intent)
        if (file != null) {
            // A file wins over a setup link: a share can carry both, and the file is what he meant.
            com.bmcodz.keyboard.settings.ui.ShortcutFileStart.pendingUri = file
            wantsRebuild = true
        } else {
            sharedSetupFrom(intent)?.let {
                com.bmcodz.keyboard.settings.ui.SharedSetupStart.pendingCode = it
                wantsRebuild = true
            }
        }
        if (wantsRebuild && !first) recreate()
    }

    /** A .bmkshortcuts / .bmkwords file opened from a file manager, a download or a chat. */
    private fun shortcutFileFrom(intent: android.content.Intent?): String? {
        if (intent == null) return null
        val shared = when (intent.action) {
            android.content.Intent.ACTION_SEND, android.content.Intent.ACTION_SEND_MULTIPLE ->
                sharedStreams(intent)
            else -> emptyList()
        }
        val uri = when (intent.action) {
            android.content.Intent.ACTION_VIEW -> intent.data
            android.content.Intent.ACTION_SEND, android.content.Intent.ACTION_SEND_MULTIPLE ->
                shared.firstOrNull()
            else -> null
        } ?: return null
        // Only a file that came from outside: a bmk:// setup link is a different thing entirely.
        val scheme = (uri.scheme ?: "").lowercase()
        if (scheme != "content" && scheme != "file") return null
        val path = (uri.path ?: "").lowercase()
        val type = (intent.type ?: "").lowercase()
        val byName = path.contains("bmkshortcuts") || path.contains("bmkwords")
        // Our own type, or what a picker reports when it has no name for the extension. A file
        // that turns out not to hold shortcuts is answered on the page ("No Shortcuts in That
        // File"), which beats landing him on the settings home with nothing happening.
        val byType = type == "application/x-bmkshortcuts" ||
            type == "application/octet-stream" || type == "text/plain" || type.isEmpty()
        if (!byName && !byType) return null
        // A share can hand over several files; the first is used and the page says so.
        com.bmcodz.keyboard.settings.ui.ShortcutFileStart.pendingMultiple = shared.size > 1
        return uri.toString()
    }

    /** The files a share carried, on API 33 and on everything older. */
    @Suppress("DEPRECATION")
    private fun sharedStreams(intent: android.content.Intent): List<android.net.Uri> {
        val multiple = intent.action == android.content.Intent.ACTION_SEND_MULTIPLE
        val value: Any? = if (android.os.Build.VERSION.SDK_INT >= 33) {
            if (multiple) intent.getParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, android.net.Uri::class.java)
            else intent.getParcelableExtra(android.content.Intent.EXTRA_STREAM, android.net.Uri::class.java)
        } else {
            if (multiple) intent.getParcelableArrayListExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM)
            else intent.getParcelableExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM)
        }
        return when (value) {
            is android.net.Uri -> listOf(value)
            is List<*> -> value.filterIsInstance<android.net.Uri>()
            else -> emptyList()
        }
    }

    /** A setup link opened (bmk://setup?d=…) or a message with one shared to the app. */
    private fun sharedSetupFrom(intent: android.content.Intent?): String? = when (intent?.action) {
        android.content.Intent.ACTION_VIEW -> ShareSetup.findCode(intent.dataString)
        android.content.Intent.ACTION_SEND -> ShareSetup.findCode(intent.getStringExtra(android.content.Intent.EXTRA_TEXT))
        else -> null
    }

    private fun setupChoices(): List<com.bmcodz.keyboard.settings.ui.SetupChoice> {
        val mb = com.bmcodz.keyboard.i18n.tr("{0} MB download")
        return listOf(
            com.bmcodz.keyboard.settings.ui.SetupChoice(com.bmcodz.keyboard.i18n.tr("iOS Emoji"),
                com.bmcodz.keyboard.i18n.tr("Apple-style emoji inside the keyboard") + " · " + mb.replace("{0}", Packs.sizeMb(this, Packs.EMOJI_FONT).toString()), true),
            com.bmcodz.keyboard.settings.ui.SetupChoice(com.bmcodz.keyboard.i18n.tr("Translate"),
                com.bmcodz.keyboard.i18n.tr("On-device translation; each language downloads when you first use it"), false)
        )
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 42)
        }
    }

    /**
     * Swallows every pointer event inside this subtree, at the earliest pass, so no row, list or
     * button below it can act on a touch. Used on the Settings page while a required update is
     * showing: the sheet stays the only thing that responds.
     */
    private fun Modifier.blockAllInput(): Modifier = this.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
            }
        }
    }
}
