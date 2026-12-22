/*
 * BMKeyboard
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.service

import kotlin.math.roundToInt
import com.bmcodz.keyboard.i18n.tr

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch
import android.content.SharedPreferences
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodSubtype
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.bmcodz.keyboard.audio.AudioHapticFeedback
import com.bmcodz.keyboard.audio.SoundType
import com.bmcodz.keyboard.clipboard.ClipboardManagerHelper
import com.bmcodz.keyboard.dictation.BMKDictationPermissionActivity
import com.bmcodz.keyboard.dictation.VoiceDictationEngine
import com.bmcodz.keyboard.dictionary.DictionaryEngine
import com.bmcodz.keyboard.dictionary.Trie
import com.bmcodz.keyboard.layout.KeyDefinition
import com.bmcodz.keyboard.layout.KeyType
import com.bmcodz.keyboard.layout.KeyboardLayoutFactory
import com.bmcodz.keyboard.layout.KeyboardMode
import com.bmcodz.keyboard.layout.LanguageLayout
import com.bmcodz.keyboard.layout.OneHandedMode
import com.bmcodz.keyboard.settings.KeyboardPreferences
import com.bmcodz.keyboard.settings.BMKSettingsActivity
import com.bmcodz.keyboard.stickers.CustomSticker
import com.bmcodz.keyboard.stickers.StickerPack
import com.bmcodz.keyboard.stickers.StickerPackStore
import com.bmcodz.keyboard.stickers.send.MediaMime
import com.bmcodz.keyboard.stickers.send.StickerDerivativeCache
import com.bmcodz.keyboard.stickers.send.StickerSender
import com.bmcodz.keyboard.store.BMKThemeApplier
import com.bmcodz.keyboard.store.BMKThemeRepository
import com.bmcodz.keyboard.store.toThemeColors
import com.bmcodz.keyboard.theme.KeyboardTheme
import com.bmcodz.keyboard.theme.ThemeColors
import com.bmcodz.keyboard.theme.ThemeEngine
import com.bmcodz.keyboard.theme.ThemeMode
import com.bmcodz.keyboard.view.ClipboardDrawerView
import com.bmcodz.keyboard.view.EmojiPickerView
import com.bmcodz.keyboard.view.BMKContextMenu
import com.bmcodz.keyboard.view.BMKKeyboardView
import com.bmcodz.keyboard.view.Motion
import com.bmcodz.keyboard.stickers.StickerImportResult
import com.bmcodz.keyboard.stickers.StickerLink
import com.bmcodz.keyboard.stickers.StickerLinkTarget
import com.bmcodz.keyboard.stickers.signal.SignalStickerDownloads
import com.bmcodz.keyboard.stickers.telegram.TelegramStickerDownloads
import com.bmcodz.keyboard.stickers.telegram.TelegramStickerSet
import com.bmcodz.keyboard.view.StickerImportView
import com.bmcodz.keyboard.view.SuggestionStripView
import com.bmcodz.keyboard.view.ToolsPanelView
import com.bmcodz.keyboard.writingtools.WritingToolsPanelView

class BMKInputMethodService : InputMethodService(), KeyboardActionListener {

    private val tag = "BMKInputMethodService"
    private val bottomGapDrawable = BottomGapDrawable()
    private val locationBuf = IntArray(2)
    private val screenBuf = IntArray(2)
    private var gapRetryPending = false
    private var lastLoggedOverlap = Int.MIN_VALUE
    private var lastLoggedBelowWindow = Int.MIN_VALUE
    private var lastLoggedContentBottom = Int.MIN_VALUE
    private lateinit var preferences: KeyboardPreferences
    private lateinit var themeResolver: KeyboardTheme
    private lateinit var audioHapticFeedback: AudioHapticFeedback
    private lateinit var dictionaryEngine: DictionaryEngine
    /** When the keyboard last wrote its status snapshot (throttled to one every two seconds). */
    private var lastStatusWrite = 0L
    private lateinit var clipboardHelper: ClipboardManagerHelper
    private lateinit var voiceDictationEngine: VoiceDictationEngine
    private val liveDictation = com.bmcodz.keyboard.dictation.LiveDictationWriter { currentInputConnection }
    private val mainHandler = Handler(Looper.getMainLooper())
    /** How close to the docked spot counts as "dock it" (about the height of the grab handle). */
    private val SNAP_TO_DOCK_DP = 22f
    /** Where the floating keyboard sits again the next time it is turned on. */
    private val DEFAULT_FLOAT_BOTTOM_DP = 96

    // Views
    private var rootFrame: FrameLayout? = null
    private var rootLayout: LinearLayout? = null
    private var panelDrawable: LiquidGlassPanelDrawable? = null
    private var keyPopupOverlayView: com.bmcodz.keyboard.view.KeyPopupOverlayView? = null
    private var suggestionStripView: SuggestionStripView? = null
    /** The row the prediction bar and the tools panel share: one replaces the other in place. */
    private var stripHost: FrameLayout? = null
    /** The tools, in the prediction bar's own row instead of a capsule over the keyboard. */
    private var toolsPanelView: ToolsPanelView? = null
    private var toolsPanelOpen = false
    private var contentContainer: LinearLayout? = null
    private var keyboardView: BMKKeyboardView? = null
    private var emojiPickerView: EmojiPickerView? = null
    private var clipboardDrawerView: ClipboardDrawerView? = null
    private var writingToolsView: WritingToolsPanelView? = null
    private var wtDescribeActive = false
    private var wtSource = ""
    private var wtSelection = false
    private var appearanceCache: com.bmcodz.keyboard.theme.AppearanceConfig? = null

    /** Appearance settings, parsed once and refreshed when preferences change. */
    private fun appearance() = appearanceCache ?: themeResolver.appearance().also { appearanceCache = it }
    private var openMenu: BMKContextMenu? = null

    // State
    private var currentMode = KeyboardMode.LOWERCASE

    /** Whether the current text field is suitable for auto-capitalization (no passwords/URIs/e-mails). */
    private var autoCapEligibleField = false
    /** Link / email / plain field (KeyboardLayoutFactory.FIELD_*): web fields get "/" "@" and .com keys. */
    private var fieldKind = KeyboardLayoutFactory.FIELD_TEXT
    private var currentLanguage = LanguageLayout.QWERTY
    private var oneHandedMode = OneHandedMode.NORMAL
    private var currentTheme: ThemeColors = ThemeColors.Light
    private var emojiSearchActive = false

    private val wordBuffer = StringBuilder()
    private val currentWordTouches = mutableListOf<com.bmcodz.keyboard.dictionary.TouchPoint>()
    private var lastShiftPressTime = 0L
    private var lastSpacePressTime = 0L
    private var returnActionId = EditorInfo.IME_ACTION_NONE
    private var returnActionLabel = "return"

    /** Settings changed while the keyboard is up (e.g. from the settings preview): restyle live. */
    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        mainHandler.removeCallbacks(refreshFromPrefs)
        mainHandler.postDelayed(refreshFromPrefs, 120)
    }
    private val refreshFromPrefs = Runnable {
        appearanceCache = null
        // The theme is re-resolved every time, even while Settings is on top of the keyboard:
        // it is two preference reads, and it means the keyboard is already wearing the new accent
        // the moment it is shown again instead of depending on a later onStartInputView (v7.16).
        currentTheme = resolveThemeForKeyboard()
        val attached = rootLayout?.isAttachedToWindow == true
        if (attached && isInputViewShown) {
            applyNonVisualSettings()
            configureWindowTranslucency(window?.window)
            expandSoftInputWindow(rootFrame)
            applyCurrentTheme()
            updateKeyboardLayout()
            rootFrame?.post { updateBottomGap() }
            // Prediction / autocorrect toggles show straight away in the bar.
            if (!preferences.predictiveTextEnabled) suggestionStripView?.clearSuggestions()
            else if (wordBuffer.isEmpty()) updateNextWordPredictions() else updateSuggestions()
        } else if (attached) {
            // Hidden behind Settings: repaint the colours so it comes back correct, but do not
            // rebuild the layout under a session that is still typing.
            applyCurrentTheme()
        }
    }

    /**
     * Settings that aren't drawn (languages, one-handed side, dictation and translation
     * options): applied when the keyboard opens and again whenever a setting changes
     * while it's open, so every toggle takes effect immediately.
     */
    private fun updateSecondaryLanguages() {
        val langs = preferences.enabledLanguages
        dictionaryEngine.setSecondaryLanguages(
            if (preferences.multilingualTyping && currentLanguage.isLatin) langs.filter { it.isLatin } else emptyList()
        )
    }

    private fun applyNonVisualSettings() {
        suggestionStripView?.onSwipe = if (preferences.swipeUndoRedo) { dir -> undoRedo(redo = dir > 0) } else null
        // Keep the language inside the user's keyboard list.
        val langs = preferences.enabledLanguages
        // Settings switched the keyboard language (App Language follows through to here).
        val active = preferences.activeLanguage
        if (active != currentLanguage && active in langs) {
            if (isComposing()) resetComposition(commit = true)
            currentLanguage = active
            dictionaryEngine.setLanguage(currentLanguage)
        }
        if (currentLanguage !in langs) {
            currentLanguage = langs.first()
            dictionaryEngine.setLanguage(currentLanguage)
        }
        ensureLanguagePacks(currentLanguage)
        oneHandedMode = preferences.oneHandedMode
        com.bmcodz.keyboard.view.Motion.applyLabelScale(preferences.keyLabelScale)
        audioHapticFeedback.soundPack = preferences.soundPack
        audioHapticFeedback.hapticPattern = preferences.hapticPattern
        audioHapticFeedback.customPulseMs = preferences.hapticCustomMs
        updateSecondaryLanguages()
        voiceDictationEngine.autoCapitalize = preferences.dictationAutoPunctuation
        if (!preferences.dictationEnabled && voiceDictationEngine.isDictationActive) { voiceDictationEngine.stopListening(); setDictationUi(false) }
        if (!preferences.translationEnabled && translateActive) endTranslate()
        applyIncognito()
    }

    override fun onCreate() {
        super.onCreate()
        running = java.lang.ref.WeakReference(this)
        com.bmcodz.keyboard.view.Motion.fontDir = com.bmcodz.keyboard.settings.CustomFonts.dir(this)
        preferences = KeyboardPreferences(this)
        com.bmcodz.keyboard.settings.FirstRun.decide(this, preferences)
        themeResolver = KeyboardTheme(this)
        audioHapticFeedback = AudioHapticFeedback(this)
        dictionaryEngine = DictionaryEngine.shared(this)
        // A language that just finished loading (e.g. right after its download): the bar was
        // empty while it loaded, so show its predictions now if nothing is being typed.
        dictionaryEngine.onLanguageLoaded = { lang ->
            mainHandler.post {
                if (lang == currentLanguage && wordBuffer.isEmpty()) updateNextWordPredictions()
                writeStatusSnapshot(force = true)
            }
        }
        clipboardHelper = ClipboardManagerHelper(this)
        voiceDictationEngine = VoiceDictationEngine(this)

        preferences.setUpKeyboardLanguageOnce()
        currentLanguage = preferences.activeLanguage
        oneHandedMode = preferences.oneHandedMode
        dictionaryEngine.setLanguage(currentLanguage)
        getSharedPreferences("bmk_prefs", MODE_PRIVATE).registerOnSharedPreferenceChangeListener(prefListener)

        com.bmcodz.keyboard.settings.BMKUpdateJobService.sync(this)
        // Incognito covers the clipboard too: nothing copied is written down or offered.
        clipboardHelper.historyEnabled = { preferences.clipboardHistoryEnabled && !isIncognito() }
        clipboardHelper.startListening()
        clipboardHelper.onNewClipAvailable = { clip ->
            mainHandler.post {
                if (preferences.clipboardAutoSuggest && !isIncognito() && clip != pastedClip) {
                    clipOfferedAt = android.os.SystemClock.uptimeMillis()
                    suggestionStripView?.showQuickPaste(clip)
                    mainHandler.removeCallbacks(expireQuickPaste)
                    mainHandler.postDelayed(expireQuickPaste, com.bmcodz.keyboard.clipboard.ClipboardManagerHelper.OFFER_FOR_MS)
                }
            }
        }

        // Dictation
        voiceDictationEngine.textBeforeProvider = {
            liveDictation.clearLive()
            try { currentInputConnection?.getTextBeforeCursor(64, 0)?.toString() ?: "" } catch (_: Exception) { "" }
        }
        voiceDictationEngine.onTextRecognized = { text ->
            liveDictation.final(text)
            updateNextWordPredictions()
        }
        voiceDictationEngine.onCommandRecognized = { command ->
            val ic = currentInputConnection
            // The spoken command itself may be showing as live words: take those away first.
            if (command != VoiceDictationEngine.VoiceCommand.STOP) liveDictation.clearLive()
            when (command) {
                VoiceDictationEngine.VoiceCommand.DELETE_LAST_WORD -> {
                    val before = ic?.getTextBeforeCursor(50, 0)?.toString() ?: ""
                    val trimmed = before.trimEnd()
                    val lastWord = trimmed.substringAfterLast(' ', trimmed)
                    if (lastWord.isNotEmpty()) ic?.deleteSurroundingText(before.length - trimmed.length + lastWord.length, 0)
                }
                VoiceDictationEngine.VoiceCommand.SELECT_ALL -> ic?.performContextMenuAction(android.R.id.selectAll)
                VoiceDictationEngine.VoiceCommand.CLEAR_ALL -> {
                    ic?.performContextMenuAction(android.R.id.selectAll)
                    ic?.commitText("", 1)
                }
                VoiceDictationEngine.VoiceCommand.NEW_LINE -> ic?.commitText("\n", 1)
                VoiceDictationEngine.VoiceCommand.NEW_PARAGRAPH -> ic?.commitText("\n\n", 1)
                VoiceDictationEngine.VoiceCommand.STOP -> setDictationUi(false)
            }
        }
        voiceDictationEngine.onPartialTextRecognized = { partial ->
            suggestionStripView?.setDictationStatus(partial)
            // iOS: the words appear in the field as they're spoken.
            if (!wtDescribeActive && !emojiSearchActive) liveDictation.partial(partial)
        }
        voiceDictationEngine.onStatusChanged = { status ->
            if (voiceDictationEngine.isDictationActive) suggestionStripView?.setDictationStatus(status)
        }
        voiceDictationEngine.onPermissionNeeded = { requestAudioPermission() }
        voiceDictationEngine.enginePreference = {
            com.bmcodz.keyboard.dictation.VoskModels.preferHighAccuracy = preferences.voskHighAccuracy
            preferences.dictationEngine
        }
        voiceDictationEngine.onUnavailable = { message ->
            setDictationUi(false)
            showStripMessage(message)
        }
        voiceDictationEngine.onDictationStateChanged = { listening -> if (!listening) setDictationUi(false) }
    }

    override fun onConfigureWindow(win: Window, isFullscreen: Boolean, isCandidatesOnly: Boolean) {
        super.onConfigureWindow(win, isFullscreen, isCandidatesOnly)
        configureWindowTranslucency(win)
    }

    private fun configureWindowTranslucency(win: Window?) {
        if (win == null) return
        win.setFormat(PixelFormat.TRANSLUCENT)
        // Transparent everywhere except the strip *below* our content (the system
        // navigation-bar / gesture-handle area), which gets the keyboard colour so the
        // keyboard visually reaches the bottom edge instead of floating over a gap.
        win.setBackgroundDrawable(if (useWindowBlur()) blurShapeDrawable() else bottomGapDrawable)
        win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            win.isNavigationBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                // Never blur the whole screen; only the window background (keyboard area).
                win.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                // The blur covers the whole window, so it is only switched on once the
                // window is known to be keyboard-sized (see checkBlurWindowSize).
                win.setBackgroundBlurRadius(if (useWindowBlur() && blurWindowVerified) blurRadiusPx() else 0)
                watchBlurWindowSize(win)
                listenForSystemBlurChanges()
            } catch (_: Throwable) {}
        }
    }

    private fun blurRadiusPx() = (30 * resources.displayMetrics.density).toInt()

    /** Battery Saver, "Reduce transparency" etc. switch cross-window blur on/off: follow live. */
    private var blurListener: java.util.function.Consumer<Boolean>? = null

    private fun listenForSystemBlurChanges() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || blurListener != null) return
        val wm = getSystemService(WindowManager::class.java) ?: return
        val l = java.util.function.Consumer<Boolean> { _ ->
            mainHandler.post {
                configureWindowTranslucency(window?.window)
                expandSoftInputWindow(rootFrame)
                applyCurrentTheme()
            }
        }
        try { wm.addCrossWindowBlurEnabledListener(mainExecutor, l); blurListener = l } catch (_: Throwable) {}
    }

    /** Window blur verified to cover only the keyboard on this device (this session). */
    private var blurWindowVerified = false
    private var blurSizeWatcherAdded = false

    /**
     * Some systems (Xiaomi HyperOS / MIUI and others) keep the IME window taller than the
     * keyboard even when it asks to wrap its content; window blur there would blur the
     * app above the keyboard too. Measured each session once the window has really been
     * asked to wrap (an earlier version measured too early, flagged every phone and
     * stored it — that stored flag is ignored now). Those phones get the backdrop blur.
     */
    private var windowTooTall = false

    private fun watchBlurWindowSize(win: Window) {
        if (blurSizeWatcherAdded) return
        blurSizeWatcherAdded = true
        win.decorView.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            val content = rootLayout ?: return@addOnLayoutChangeListener
            if (content.height > 0 && v.height > 0) checkBlurWindowSize(v.height, content.height)
            updateBlurBackdrop()
        }
    }

    /**
     * Called with the IME window's and the keyboard's laid-out heights. [wrapRequested]:
     * the window has been asked to wrap the keyboard (else this is the old full-height
     * layout and says nothing about the phone).
     */
    fun checkBlurWindowSize(windowHeight: Int, keyboardHeight: Int,
                            wrapRequested: Boolean = window?.window?.attributes?.height == ViewGroup.LayoutParams.WRAP_CONTENT) {
        blurDebug = "window ${windowHeight}px, keyboard ${keyboardHeight}px" + if (!wrapRequested) ", not wrapped yet" else ""
        if (!blurWanted() || windowTooTall || !wrapRequested) return
        val win = window?.window
        if (blurFitsWindow(windowHeight, keyboardHeight, resources.displayMetrics.density)) {
            if (!blurWindowVerified) {
                blurWindowVerified = true
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) try { win?.setBackgroundBlurRadius(blurRadiusPx()) } catch (_: Throwable) {}
                mainHandler.post { applyCurrentTheme() }
            }
        } else {
            android.util.Log.i("BMKKeyboard", "IME window ${windowHeight}px for a ${keyboardHeight}px keyboard: using the backdrop blur")
            windowTooTall = true
            blurWindowVerified = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) try { win?.setBackgroundBlurRadius(0) } catch (_: Throwable) {}
            mainHandler.post {
                configureWindowTranslucency(window?.window)
                expandSoftInputWindow(rootFrame)
                applyCurrentTheme()
            }
        }
    }

    private val blurBackdrop by lazy { BlurBackdrop(this) }
    private var backdropRefused = false

    /**
     * Phones that keep the keyboard window full-screen get the blur from a keyboard-sized
     * window behind the keyboard instead (see BlurBackdrop).
     */
    private fun useBackdropBlur(): Boolean {
        if (backdropRefused) return false
        return windowTooTall && blurWanted()
    }

    private var backdropPlacePending = false

    /**
     * Keeps the backdrop exactly under the keyboard panel. Layout passes (Return, caps,
     * the prediction bar, the app resizing its text box) are coalesced into one move per
     * frame, and a half-laid-out moment never tears the backdrop down: that used to drop
     * the blur, switch the glass to its frosted colour and fade the blur back in — a dark
     * shade flashing over the keys on every Return (1.5.8 bug, video). It is hidden only
     * when the keyboard itself hides (onFinishInputView / onWindowHidden) or blur goes off.
     */
    private fun updateBlurBackdrop() {
        if (!useBackdropBlur()) {
            if (blurBackdrop.isShowing) blurBackdrop.hide()
            return
        }
        if (backdropPlacePending) return
        val content = rootLayout ?: return
        backdropPlacePending = true
        content.postOnAnimation { backdropPlacePending = false; placeBlurBackdrop() }
    }

    private fun placeBlurBackdrop() {
        val content = rootLayout ?: return
        if (!useBackdropBlur()) { if (blurBackdrop.isShowing) blurBackdrop.hide(); return }
        // Mid-layout or hidden for a moment: leave the backdrop as it is.
        if (!(inputViewShownForTest ?: isInputViewShown) || !content.isShown || content.height == 0 || content.width == 0) return
        val wasShowing = blurBackdrop.isShowing
        val loc = IntArray(2); content.getLocationOnScreen(loc)
        val r = android.graphics.Rect(loc[0], loc[1], loc[0] + content.width, loc[1] + content.height)
        if (!blurBackdrop.show(window?.window?.decorView?.windowToken ?: backdropTokenForTest, r, 26f * resources.displayMetrics.density, blurRadiusPx())) {
            blurDebug += ", backdrop refused"
            backdropRefused = true
            applyCurrentTheme()
        } else if (!wasShowing) applyCurrentTheme() // the glass can clear up now that the blur is there
    }

    /** Tests: backdrop window state. */
    fun backdropForTest(): Pair<Boolean, Int> = blurBackdrop.isShowing to blurBackdrop.createdCount
    /** Tests: the harness has no real IME window (no token, never "shown"). */
    var backdropTokenForTest: android.os.IBinder? = null
    var inputViewShownForTest: Boolean? = null


    /** Tests: dictation shows [partial] live, then recognises [final] (commands included). */
    fun dictateForTest(partial: String, final: String) {
        voiceDictationEngine.onPartialTextRecognized?.invoke(partial)
        voiceDictationEngine.speakForTest(final)
    }

    /**
     * A blur is really behind the glass right now: the window blur once the window was
     * measured keyboard-sized (and the radius set), or the backdrop window while it shows.
     * Until then the glass stays frosted — "blur allowed" alone used to make the panel
     * 88% see-through with nothing blurring behind it (it looked like plain transparency).
     */
    private fun hasRealBlur() = isWindowBlurActive() || (useBackdropBlur() && blurBackdrop.isShowing)

    /** For the Settings status line: what the glass is doing on this phone right now. */
    enum class BlurStatus { WORKING, WAITING, OFF_IN_SETTINGS, OFF_BY_ANDROID, UNSUPPORTED }

    /** Short technical note for testers (Settings shows it when blur isn't running). */
    @Volatile var blurDebug: String = "keyboard not measured yet"
        private set

    fun blurStatus(): BlurStatus {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return BlurStatus.UNSUPPORTED
        if (!::themeResolver.isInitialized) return BlurStatus.WAITING
        val cfg = appearance()
        if (!cfg.glassBackground || !cfg.glassBlur) return BlurStatus.OFF_IN_SETTINGS
        if (!blurWanted()) return BlurStatus.OFF_BY_ANDROID
        return if (hasRealBlur()) BlurStatus.WORKING else BlurStatus.WAITING
    }

    /** Tests: pretend the system does (or doesn't) support cross-window blur. */
    var crossWindowBlurForTest: Boolean? = null

    /** True when the blur rectangle (the window) is about the keyboard's size. */
    fun isWindowBlurActive(): Boolean = useWindowBlur() && blurWindowVerified

    /** Tests: the blur that applies now ("window", "backdrop" or "none"). */
    fun blurModeForTest(): String = when { useWindowBlur() -> "window"; useBackdropBlur() -> "backdrop"; else -> "none" }

    /** Tests: the panel colour actually drawn behind the keys. */
    fun panelFillForTest(): Int = panelDrawable?.fillColor ?: 0

    /**
     * Liquid Glass blur: Android 12+ can blur what is behind a window (the app under the
     * keyboard). It needs the window to be exactly keyboard-sized, so in this mode the
     * IME window wraps its content instead of using the full-height window from the
     * bottom-gap fix. Off when the user turns blur off, when Liquid Glass is off, or when
     * the system disables cross-window blur (e.g. battery saver).
     */
    private fun useWindowBlur(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !::themeResolver.isInitialized) return false
        val cfg = appearance()
        if (!cfg.glassBackground || !cfg.glassBlur || isFloating()) return false
        return blurWanted() && !windowTooTall
    }

    /** Liquid Glass with blur is on and the system allows cross-window blur right now. */
    private fun blurWanted(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !::themeResolver.isInitialized) return false
        val cfg = appearance()
        if (!cfg.glassBackground || !cfg.glassBlur || isFullscreenMode) return false
        crossWindowBlurForTest?.let { return it }
        val wm = getSystemService(WindowManager::class.java) ?: return false
        return try { wm.isCrossWindowBlurEnabled } catch (_: Throwable) { false }
    }

    /** Transparent window background whose rounded shape the system blur follows. */
    private fun blurShapeDrawable() = android.graphics.drawable.GradientDrawable().apply {
        setColor(0x01FFFFFF)
        cornerRadius = 26f * resources.displayMetrics.density
    }

    @Suppress("DEPRECATION")
    private fun applySystemBarColors() {
        val win = window?.window ?: return
        // Solid keyboards: opaque so the navigation-bar area cannot read as a gap.
        // Liquid Glass: the same see-through glass colour as the panel.
        val bg = if (appearance().glassBackground) currentTheme.keyboardBackground else opaqueBackground()
        bottomGapDrawable.color = bg
        // Pre-Android 15: the system draws the nav bar outside our window, so tint it.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            win.navigationBarColor = bg
        }
        WindowInsetsControllerCompat(win, win.decorView).isAppearanceLightNavigationBars = !currentTheme.isDark
    }

    /** App language the keyboard's own text (panels, menus) was built in. */
    private var builtLanguage = ""

    override fun onCreateInputView(): View {
        com.bmcodz.keyboard.i18n.I18n.init(this)
        // Start reading the dictionary now, so the seconds of parsing overlap with the user
        // finding the field instead of with their first word. Already loaded or loading: a no-op
        // (v7.50).
        dictionaryEngine.setLanguage(currentLanguage)
        builtLanguage = com.bmcodz.keyboard.i18n.I18n.current
        // Panels are built lazily inside the old view tree: start them afresh.
        emojiPickerView = null; clipboardDrawerView = null; writingToolsView = null; translatePanel = null
              configureWindowTranslucency(window?.window)
        currentTheme = resolveThemeForKeyboard()
        val density = resources.displayMetrics.density

        val frame = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        rootFrame = frame

        panelDrawable = LiquidGlassPanelDrawable(density)
        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
            background = panelDrawable
        }
        // The backdrop follows the panel through every layout (coalesced per frame).
        rootLayout?.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateBlurBackdrop() }
        frame.addView(rootLayout)

        keyPopupOverlayView = com.bmcodz.keyboard.view.KeyPopupOverlayView(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            setTheme(currentTheme)
        }
        frame.addView(keyPopupOverlayView)

        // Language data downloading (tiny APK): covers the keyboard, swallows touches.
        languageOverlay = com.bmcodz.keyboard.view.LanguageDownloadOverlay(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 0, Gravity.BOTTOM)
            applyTheme(currentTheme)
            onRetry = { ensureLanguagePacks(currentLanguage, userAsked = true) }
            onUsePrevious = { languageBeforeDownload?.let { prev -> languageBeforeDownload = null; onLanguageSelected(prev) } }
        }
        frame.addView(languageOverlay)
        rootLayout?.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> sizeLanguageOverlay(v) }

        // 0. Grab handle (floating keyboard only): drag it to move the keyboard anywhere.
        floatHandle = FloatHandleView(this).apply {
            // A generous grab area (the pill is small, the strip you can drag is not).
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (26 * density).toInt())
            visibility = View.GONE
            onMoved = { dx, dy -> moveFloatingKeyboard(dx, dy) }
            onReleased = { saveFloatingPosition() }
        }
        rootLayout?.addView(floatHandle)

        // 0b. Resize grabber: a thin strip at the very top of the keyboard, only when the
        // option is on and the keyboard is docked. It is the only new chrome (v7.8).
        val rh = ResizeHandleView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (18 * density).toInt())
            visibility = View.GONE
            onResize = { dy -> dragKeyboardHeight(dy) }
            onFinished = { finishKeyboardHeightDrag() }
        }
        resizeHandle = rh
        rootLayout?.addView(rh, 0)

        // 1. Prediction bar
        suggestionStripView = SuggestionStripView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (46 * density).toInt())
            onCandidateSelected = { candidate -> commitCandidate(candidate) }
            onQuickPasteSelected = { pasteText ->
                currentInputConnection?.commitText(pasteText, 1)
                clipPasted(pasteText)
            }
            onClipboardRequested = { showClipboardDrawer() }
            onToolsRequested = { toggleToolsPanel() }
            onStatusTapped = {
                // tr("Download the offline voice model…") and similar hints open Settings.
                if (!voiceDictationEngine.isDictationActive) openSettings()
            }
            onWritingToolsRequested = { openWritingTools() }
            onSwipe = if (preferences.swipeUndoRedo) { dir -> undoRedo(redo = dir > 0) } else null
        }
        // The prediction bar and the tools panel share one row, so opening the tools swaps
        // them in place instead of floating a capsule over the keyboard.
        val host = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (46 * density).toInt())
        }
        suggestionStripView?.let { strip ->
            host.addView(
                strip,
                FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            )
        }
        stripHost = host
        rootLayout?.addView(host)

        // 3. Content: emoji / clipboard panels stacked above the key area
        contentContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        keyboardView = BMKKeyboardView(this).apply {
            actionListener = this@BMKInputMethodService
            audioHapticFeedback = this@BMKInputMethodService.audioHapticFeedback
            preferences = this@BMKInputMethodService.preferences
            popupOverlay = keyPopupOverlayView
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        contentContainer?.addView(keyboardView)
        rootLayout?.addView(contentContainer)

        val container = rootFrame ?: rootLayout!!
        ViewCompat.setOnApplyWindowInsetsListener(container) { _, insets ->
            container.post { updateBottomGap() }
            insets
        }
        container.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateBottomGap() }
        container.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                ViewCompat.requestApplyInsets(v)
                v.post { updateBottomGap() }
            }
            override fun onViewDetachedFromWindow(v: View) {}
        })

        updateKeyboardLayout()
        applyCurrentTheme()
        // The colour emoji font is about 34 MB; parse it off the main thread now so the first
        // tap on the emoji key does not stall the keyboard (v7.6).
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            com.bmcodz.keyboard.emoji.EmojiTextView.getBundledTypeface(this@BMKInputMethodService)
        }
        return container
    }

    override fun setInputView(view: View?) {
        super.setInputView(view)
        expandSoftInputWindow(view)
    }

    /**
     * Expands the SoftInputWindow to the full screen height and bottom-anchors the
     * input area, the approach used by simple-keyboard / HeliBoard / OpenBoard.
     *
     * Depending on Android version, OEM and navigation mode, the system may place the
     * IME window above the system navigation bar, leaving a transparent system-owned
     * strip under the keyboard that cannot be painted from inside the IME (issue #1).
     * A full-height window always reaches the physical bottom edge, and with the
     * keyboard content bottom-anchored inside it, the whole area under the key rows
     * belongs to our own view tree and is painted by the keyboard background itself.
     */
    private fun expandSoftInputWindow(inputView: View?) {
        val win = window?.window ?: return
        val blur = useWindowBlur()
        val winParams = win.attributes
        val winHeight = if (blur) ViewGroup.LayoutParams.WRAP_CONTENT else ViewGroup.LayoutParams.MATCH_PARENT
        if (winParams.height != winHeight) {
            winParams.height = winHeight
            win.attributes = winParams
        }
        if (inputView == null) return
        // In non-fullscreen mode the input area and our input view expand to the whole
        // window and sit at its bottom; in fullscreen mode they stay wrap-content so the
        // extracted-text area can coexist above. See setInputView and the framework's
        // internal input_method layout.
        val layoutHeight =
            if (isFullscreenMode || blur) ViewGroup.LayoutParams.WRAP_CONTENT
            else ViewGroup.LayoutParams.MATCH_PARENT
        val inputArea = win.findViewById<View?>(android.R.id.inputArea)
        if (inputArea != null) {
            anchorInputAreaToBottom(inputArea, layoutHeight)
        }
        val lp = inputView.layoutParams
        if (lp != null && lp.height != layoutHeight) {
            lp.height = layoutHeight
            inputView.layoutParams = lp
        }
    }

    private fun anchorInputAreaToBottom(inputArea: View, height: Int) {
        when (val lp = inputArea.layoutParams) {
            is LinearLayout.LayoutParams -> {
                if (lp.height != height || lp.gravity != Gravity.BOTTOM) {
                    lp.height = height
                    lp.gravity = Gravity.BOTTOM
                    inputArea.layoutParams = lp
                }
            }
            is FrameLayout.LayoutParams -> {
                if (lp.height != height || lp.gravity != Gravity.BOTTOM) {
                    lp.height = height
                    lp.gravity = Gravity.BOTTOM
                    inputArea.layoutParams = lp
                }
            }
            else -> {
                if (lp.height != height) {
                    lp.height = height
                    inputArea.layoutParams = lp
                }
            }
        }
    }

    /** The keyboard's last laid-out height, for insets asked before the next layout. */
    private var lastKeyboardHeight = 0

    override fun onComputeInsets(outInsets: InputMethodService.Insets) {
        super.onComputeInsets(outInsets)
        // The window now covers the whole screen (see expandSoftInputWindow); apps must
        // still be told that only the region below the keyboard content is occupied, and
        // only that region may intercept touches, so taps above the keyboard reach the
        // app and adjust-resize apps only shrink by the visible keyboard height.
        val content = rootLayout ?: return
        if (!content.isAttachedToWindow || content.height == 0) {
            // Not laid out yet: report the height it's about to have, so apps (Instagram's
            // comment box…) move up with the keyboard right away instead of a moment later.
            val decorH = window?.window?.decorView?.height ?: 0
            // Never fall back to the framework's guess here: with our full-height window it
            // can claim the whole screen for a moment, and apps that move their text box
            // only while the keyboard slides in (Instagram) then put it in the wrong place.
            val expected = content.measuredHeight.takeIf { it > 0 } ?: lastKeyboardHeight.takeIf { it > 0 } ?: return
            val top = (if (window?.window?.attributes?.height == ViewGroup.LayoutParams.MATCH_PARENT) decorH - expected else 0).coerceAtLeast(0)
            if (isFloating() || decorH == 0) return
            outInsets.contentTopInsets = top
            outInsets.visibleTopInsets = top
            outInsets.touchableInsets = InputMethodService.Insets.TOUCHABLE_INSETS_REGION
            outInsets.touchableRegion.set(0, top, content.measuredWidth, top + expected)
            return
        }
        content.getLocationInWindow(locationBuf)
        if (isFloating()) {
            // Floating: the app keeps its full height and stays usable around the keyboard;
            // only the keyboard itself catches touches.
            val full = window?.window?.decorView?.height ?: return
            outInsets.contentTopInsets = full
            outInsets.visibleTopInsets = full
            outInsets.touchableInsets = InputMethodService.Insets.TOUCHABLE_INSETS_REGION
            outInsets.touchableRegion.set(locationBuf[0], locationBuf[1], locationBuf[0] + content.width, locationBuf[1] + content.height)
            return
        }
        val visibleTop = locationBuf[1].coerceAtLeast(0)
        val visibleBottom = visibleTop + content.height
        lastKeyboardHeight = content.height
        outInsets.contentTopInsets = visibleTop
        outInsets.visibleTopInsets = visibleTop
        if (content.isShown) {
            outInsets.touchableInsets = InputMethodService.Insets.TOUCHABLE_INSETS_REGION
            outInsets.touchableRegion.set(0, visibleTop, content.width, visibleBottom)
        }
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        punctSpaceRemoved = null
        super.onStartInput(attribute, restarting)
        wordBuffer.clear()
        currentWordTouches.clear()
        suggestionStripView?.clearSuggestions()
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        if (!restarting) editHistory.clear()
        // Every time the keyboard is shown: if this language is not in memory, start reading it
        // now rather than on the first keystroke (v7.50). Already loaded: a no-op.
        dictionaryEngine.setLanguage(currentLanguage)
        ensureLanguagePacks(currentLanguage)
        if (!restarting) com.bmcodz.keyboard.settings.FirstRun.restoreAfterUpdate(this, preferences)
        editingFrom = null
        // App Language changed in Settings: rebuild the keyboard's text in the new language.
        com.bmcodz.keyboard.i18n.I18n.init(this)
        if (com.bmcodz.keyboard.i18n.I18n.current != builtLanguage && rootLayout != null) setInputView(onCreateInputView())
        super.onStartInputView(info, restarting)
        appearanceCache = null
        // Coming back from Settings: resolve and repaint here rather than trusting that whatever
        // changed while the keyboard was hidden reached it. This is the one path that always runs
        // when the keyboard is shown, so a colour picked in Settings can no longer stay behind
        // until a different field is focused (v7.18).
        currentTheme = resolveThemeForKeyboard()
        if (rootLayout != null) applyCurrentTheme()
        rootFrame?.post { updateBottomGap() }

        val imeAction = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val noEnterAction = ((info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        returnActionId = if (noEnterAction) EditorInfo.IME_ACTION_NONE else imeAction
        returnActionLabel = when (returnActionId) {
            EditorInfo.IME_ACTION_GO -> "go"
            EditorInfo.IME_ACTION_SEARCH -> "search"
            EditorInfo.IME_ACTION_SEND -> "send"
            EditorInfo.IME_ACTION_NEXT -> "next"
            EditorInfo.IME_ACTION_DONE -> "done"
            else -> "return"
        }

        val inputType = info?.inputType ?: 0
        val isCapSentences = (inputType and EditorInfo.TYPE_TEXT_FLAG_CAP_SENTENCES) != 0
        val isCapWords = (inputType and EditorInfo.TYPE_TEXT_FLAG_CAP_WORDS) != 0
        val isCapCharacters = (inputType and EditorInfo.TYPE_TEXT_FLAG_CAP_CHARACTERS) != 0
        val inputClass = inputType and EditorInfo.TYPE_MASK_CLASS
        val inputVariation = inputType and EditorInfo.TYPE_MASK_VARIATION
        val noCapVariation = inputVariation == EditorInfo.TYPE_TEXT_VARIATION_URI ||
            inputVariation == EditorInfo.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            inputVariation == EditorInfo.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
            inputVariation == EditorInfo.TYPE_TEXT_VARIATION_PASSWORD ||
            inputVariation == EditorInfo.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            inputVariation == EditorInfo.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        autoCapEligibleField = inputClass == EditorInfo.TYPE_CLASS_TEXT && !noCapVariation
        // Password fields: the same three variations the caps check already knows, used now for
        // predictions, learning and the clipboard as well (v7.6).
        fieldIsPassword = inputClass == EditorInfo.TYPE_CLASS_TEXT && (
            inputVariation == EditorInfo.TYPE_TEXT_VARIATION_PASSWORD ||
                inputVariation == EditorInfo.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                inputVariation == EditorInfo.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)
        clipboardHelper.sensitiveField = { fieldIsPassword }
        fieldNoLearning = ((info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
        if (!restarting) fieldIncognitoOff = false
        fieldKind = if (inputClass != EditorInfo.TYPE_CLASS_TEXT) KeyboardLayoutFactory.FIELD_TEXT else when (inputVariation) {
            EditorInfo.TYPE_TEXT_VARIATION_URI -> KeyboardLayoutFactory.FIELD_URL
            EditorInfo.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, EditorInfo.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> KeyboardLayoutFactory.FIELD_EMAIL
            else -> KeyboardLayoutFactory.FIELD_TEXT
        }
        val autoCapWanted = preferences.autoCapitalizationEnabled && autoCapEligibleField
        val textBeforeCursor = try { currentInputConnection?.getTextBeforeCursor(48, 0)?.toString() } catch (e: Exception) { null }

        // Number / phone fields open on the 123 page like iOS.
        val numericField = inputClass == EditorInfo.TYPE_CLASS_NUMBER || inputClass == EditorInfo.TYPE_CLASS_PHONE
        currentMode = when {
            numericField -> KeyboardMode.NUMERIC
            // Auto-Capitalization off wins over the app's own caps hints (issue #5).
            !autoCapWanted -> KeyboardMode.LOWERCASE
            isCapCharacters -> KeyboardMode.CAPS_LOCK
            isCapWords -> KeyboardMode.UPPERCASE
            isCapSentences || autoCapWanted ->
                if (isAtSentenceStart(textBeforeCursor)) KeyboardMode.UPPERCASE else KeyboardMode.LOWERCASE
            else -> KeyboardMode.LOWERCASE
        }

        applyNonVisualSettings()

        currentTheme = resolveThemeForKeyboard()
        configureWindowTranslucency(window?.window)
        expandSoftInputWindow(rootFrame)
        applyCurrentTheme()
        updateKeyboardLayout()
        showMainKeyboard()
        updateNextWordPredictions()
        // Coming back from the microphone permission screen: start what the user asked for.
        if (dictationAfterPermission && voiceDictationEngine.hasAudioPermission()) {
            dictationAfterPermission = false
            mainHandler.postDelayed({ startDictation() }, 250)
        }
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        // Coalesced: one snapshot per pause instead of one per cursor move, which used to ask
        // the app for the whole text of the field on every typed character (v7.6).
        if (preferences.swipeUndoRedo) {
            mainHandler.removeCallbacks(historyTick)
            mainHandler.postDelayed(historyTick, 350)
        }
        // "word ." → "word." leaves the cursor where it was; any other move ends the backspace undo.
        if (punctSpaceRemoved != null && (newSelStart != oldSelStart || newSelEnd != newSelStart)) punctSpaceRemoved = null
        // The revert suppression only lives until the cursor moves; the 400 ms guard keeps our own
        // commit's selection callback from cancelling it immediately.
        if (suppressedShortcut != null && System.currentTimeMillis() - suppressedAt > 400 &&
            (newSelStart != oldSelStart || newSelEnd != newSelStart)) suppressedShortcut = null
        // Cursor moved away from a word being composed (Korean / Japanese / Chinese): keep it as it is.
        if (isComposing() && (newSelStart != newSelEnd || newSelEnd != candidatesEnd)) resetComposition(commit = true)
        // Cursor moved by the user while live dictation words are showing: they step aside.
        if (liveDictation.showingLive && (newSelStart != newSelEnd || newSelEnd != candidatesEnd)) liveDictation.userEdited()
        if (keyboardView?.isTrackpadMode == true) return
        noticeAppPaste()
        if (newSelStart == newSelEnd && wordBuffer.isEmpty()) {
            checkCursorWordForSuggestions()
            refreshAutoCapitalization()
        } else {
        }
    }

    // ---------------------------------------------------------------- learning from fixes

    /** A typo the user backspaced into to fix by hand (set when the word is reopened). */
    private var editingFrom: String? = null

    /**
     * The user fixed [editingFrom] themselves and ended up with [finalWord]: if the old
     * one wasn't a word and the new one is (and they start alike), learn that fix.
     */
    private fun learnFromEdit(finalWord: String) {
        if (fieldIsPassword) { editingFrom = null; return }
        val from = editingFrom ?: return
        editingFrom = null
        val to = finalWord.trim()
        if (to.isEmpty() || from.equals(to, true) || to.any { !(it.isLetter() || it == '\'') }) return
        if (from[0].lowercaseChar() != to[0].lowercaseChar()) return
        if (dictionaryEngine.isKnownWord(from) || !dictionaryEngine.isKnownWord(to)) return
        dictionaryEngine.learnFix(from, to)
    }

    // ---------------------------------------------------------------- paste offer

    /** The last clip pasted (from the bar, the clipboard panel or the app's own Paste). */
    private var pastedClip: String? = null
    private var clipOfferedAt = 0L
    private val expireQuickPaste = Runnable { suggestionStripView?.showQuickPaste(null) }

    /** A clip was pasted: stop offering it (it isn't offered again after page switches). */
    private fun clipPasted(text: String) {
        pastedClip = text
        mainHandler.removeCallbacks(expireQuickPaste)
        suggestionStripView?.showQuickPaste(null)
    }

    /** The app pasted the offered clip itself (its own Paste menu): it shows up before the cursor. */
    private fun noticeAppPaste() {
        val offered = suggestionStripView?.quickPasteText ?: return
        val probe = offered.takeLast(64)
        val before = try { currentInputConnection?.getTextBeforeCursor(probe.length, 0)?.toString() } catch (_: Exception) { null } ?: return
        if (before == probe) clipPasted(offered)
    }

    /** Tests: the clip the bar is offering. */
    fun quickPasteForTest(): String? = suggestionStripView?.quickPasteText

    /** Word around the cursor whose fixes are showing in the prediction bar. */
    private var cursorWordFix: Pair<Int, Int>? = null // (chars before cursor, chars after)

    /**
     * Cursor moved into a misspelled word (or one that was just autocorrected): show
     * fixes in the prediction bar — tapping one replaces the whole word. No pop-ups.
     */
    private fun checkCursorWordForSuggestions() {
        cursorWordFix = null
        if (fieldIsPassword) return
        try {
            val ic = currentInputConnection ?: return
            val textBefore = ic.getTextBeforeCursor(40, 0)?.toString() ?: ""
            val textAfter = ic.getTextAfterCursor(40, 0)?.toString() ?: ""
            val wordBefore = textBefore.takeLastWhile { it.isLetter() || it == '\'' }
            val wordAfter = textAfter.takeWhile { it.isLetter() || it == '\'' }
            val currentWord = wordBefore + wordAfter
            if (currentWord.length < 2 || wordAfter.isEmpty() && wordBefore.isEmpty()) return
            // Only inside a word (not right after it while typing on).
            if (wordAfter.isEmpty()) return
            val undoRecord = dictionaryEngine.undoManager.shouldUndoOnDelete(textBefore)
            if (dictionaryEngine.isKnownWord(currentWord) && undoRecord == null) return
            val fixes = dictionaryEngine.getFuzzySuggestions(currentWord, limit = 3).toMutableList()
            undoRecord?.originalTyped?.let { if (it !in fixes) fixes.add(0, it) }
            if (fixes.isEmpty()) return
            cursorWordFix = wordBefore.length to wordAfter.length
            suggestionStripView?.setSuggestions(com.bmcodz.keyboard.dictionary.AutocorrectResult(
                centerCandidate = fixes[0], leftCandidate = fixes.getOrNull(1) ?: "", rightCandidate = fixes.getOrNull(2) ?: "",
                isExactMatch = true, rawTypedWord = ""
            ))
        } catch (e: Exception) {
            Log.e(tag, "checkCursorWordForSuggestions handled safely", e)
        }
    }

    /**
     * Fixes the keyboard "floating" above the bottom of the screen (issue #1, follow-up).
     *
     * The framework does not place the navigation-bar area consistently across Android
     * versions, OEMs and navigation modes:
     *  - Android 13+ gesture nav (Pixel, GrapheneOS, ...): a transparent navigation-bar
     *    frame is reserved *inside* the IME window below our input view.
     *  - Other builds / navigation modes: the IME window already ends above the system
     *    navigation bar, which the system draws below our window.
     *
     * The previous window-relative math could not tell these two cases apart: when the
     * window already ended above the navigation bar it re-added the navigation inset as
     * padding, inflating the empty strip under the key rows (reported on Pixel 7 /
     * GrapheneOS even with 3-button navigation). All geometry is therefore measured
     * on screen now:
     *  1. lift the key rows only over the part that really overlaps the system
     *     navigation area,
     *  2. paint everything below our view that lives inside our window with an opaque
     *     keyboard colour (the semi-transparent canvas colour read as an empty strip
     *     over app content), and
     *  3. log the measured geometry, including the system-owned distance between our
     *     window and the physical screen bottom that cannot be painted from inside the
     *     IME, so remaining cases can be diagnosed straight from a bug report.
     *
     * Together with expandSoftInputWindow() the window itself always covers the strip
     * under the key rows, so case 2 applies everywhere.
     */
    private fun updateBottomGap() {
        val win = window?.window ?: return
        val decor = win.decorView
        val frame = rootFrame ?: return
        val root = rootLayout ?: return
        if (!frame.isAttachedToWindow || frame.height == 0 || decor.height == 0) {
            // Views are not laid out yet; retry on the next frame (guarded so a
            // never-laid-out window cannot loop forever).
            if (!gapRetryPending) {
                gapRetryPending = true
                decor.post {
                    gapRetryPending = false
                    updateBottomGap()
                }
            }
            return
        }

        if (isFloating()) {
            if (root.paddingBottom != 0) root.setPadding(root.paddingLeft, root.paddingTop, root.paddingRight, 0)
            if (bottomGapDrawable.fillTop != Int.MAX_VALUE) { bottomGapDrawable.fillTop = Int.MAX_VALUE; bottomGapDrawable.invalidateSelf() }
            return
        }
        frame.getLocationOnScreen(screenBuf)
        val contentScreenBottom = screenBuf[1] + frame.height
        decor.getLocationOnScreen(screenBuf)
        val decorScreenBottom = screenBuf[1] + decor.height
        val screenBottom = realScreenHeight()

        // Navigation-bar inset as observed inside our window (0 when the system keeps
        // the navigation bar outside of the IME window).
        val navInset = ViewCompat.getRootWindowInsets(decor)
            ?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0

        // 1. Pad only the part of our view that really sits under the system nav area —
        //    unless the user asked the keys to use that space (gesture navigation only).
        val navOverlap = (contentScreenBottom - (screenBottom - navInset)).coerceIn(0, navInset)
        val overlap = (navOverlap * gestureAreaKept()).roundToInt()
        if (root.paddingBottom != overlap) {
            root.setPadding(root.paddingLeft, root.paddingTop, root.paddingRight, overlap)
        }

        // 2. Fill everything below our content that is still inside our window.
        frame.getLocationInWindow(locationBuf)
        val contentBottom = locationBuf[1] + frame.height
        if (bottomGapDrawable.fillTop != contentBottom) {
            bottomGapDrawable.fillTop = contentBottom
            bottomGapDrawable.invalidateSelf()
        }

        // 3. Diagnostics (issue #1): log the measured geometry whenever it changes.
        //    Capture with: adb logcat -s BMKInputMethodService
        val belowWindow = (screenBottom - decorScreenBottom).coerceAtLeast(0)
        if (overlap != lastLoggedOverlap || belowWindow != lastLoggedBelowWindow ||
            contentScreenBottom != lastLoggedContentBottom
        ) {
            Log.i(
                tag,
                "updateBottomGap: view=${frame.width}x${frame.height} " +
                    "contentBottomOnScreen=$contentScreenBottom " +
                    "decorBottomOnScreen=$decorScreenBottom screenBottom=$screenBottom " +
                    "navInset=$navInset keyLiftPadding=$overlap belowWindowUnpaintable=$belowWindow"
            )
            lastLoggedOverlap = overlap
            lastLoggedBelowWindow = belowWindow
            lastLoggedContentBottom = contentScreenBottom
        }
    }

    /**
     * Share of the gesture-bar area kept empty under the keys (Space Below the Keys). With
     * the three navigation buttons that space belongs to the buttons, so it's always kept.
     */
    // ---------------------------------------------------------------- floating keyboard

    private var floatHandle: FloatHandleView? = null
    /** The resize grabber (Tools panel › Resize Keyboard). */
    private var resizeHandle: ResizeHandleView? = null
    /** The height the drag started from, so a long drag stays smooth. */
    private var dragFactorStart = 0f
    /** Pixels the finger has travelled since the drag began (the handle reports per-event deltas). */
    private var dragDy = 0f

    /** Floating keyboard (Settings › Size & Position, or the keyboard menu); phones only. */
    fun isFloating(): Boolean = preferences.floatingKeyboard && !isWideScreen()

    /** Size, position and look for docked or floating mode. */
    private fun applyFloating() {
        val root = rootLayout ?: return
        val lp = root.layoutParams as? FrameLayout.LayoutParams ?: return
        val floating = isFloating()
        val d = resources.displayMetrics.density
        if (floating) {
            val sw = resources.displayMetrics.widthPixels
            val w = (sw * preferences.floatingWidthPercent / 100f).toInt()
            lp.width = w
            lp.gravity = Gravity.BOTTOM or Gravity.START
            lp.leftMargin = ((sw - w) * preferences.floatingX).toInt()
            val maxBottom = (resources.displayMetrics.heightPixels * 0.6f).toInt()
            lp.bottomMargin = (preferences.floatingBottomDp * d).toInt().coerceIn(0, maxBottom)
        } else {
            lp.width = FrameLayout.LayoutParams.MATCH_PARENT
            lp.gravity = Gravity.BOTTOM
            lp.leftMargin = 0; lp.bottomMargin = 0
        }
        root.layoutParams = lp
        floatHandle?.visibility = if (floating) View.VISIBLE else View.GONE
        floatHandle?.dark = currentTheme.isDark
        // Resizing only makes sense docked: a floating keyboard is sized by its width.
        resizeHandle?.visibility = if (!floating && preferences.resizeHandle) View.VISIBLE else View.GONE
        resizeHandle?.dark = currentTheme.isDark
        panelDrawable?.roundAllCorners = floating
        rootFrame?.post { updateBottomGap() }
    }

    /**
     * The handle was dragged: move the height by exactly the pixels the finger moved, bounded by
     * the floor the height setting uses and by the screen cap, and draw it without writing a
     * preference on every frame (v7.8).
     */
    private fun dragKeyboardHeight(dy: Float) {
        val kv = keyboardView ?: return
        // The handle reports how far the finger moved since the last event, so the travel has to be
        // added up here: feeding a per-event delta into the factor made every move start again from
        // the drag's origin, which is why the keyboard jumped one small step and then sat still
        // (v7.13). With the running total, one pixel of finger is one pixel of keyboard.
        if (dragFactorStart <= 0f) {
            dragFactorStart = kv.currentHeightFactor()
            dragDy = 0f
        }
        val base = kv.keysBaseHeightPx()
        if (base <= 0f) return
        dragDy += dy
        kv.dragHeightFactor = (dragFactorStart - dragDy / base).coerceIn(kv.minHeightFactor(), kv.maxHeightFactor())
        kv.requestLayout()
    }

    /** Released: write it to the same preference the Settings slider uses, in this orientation. */
    private fun finishKeyboardHeightDrag() {
        val kv = keyboardView ?: return
        val f = kv.dragHeightFactor
        dragFactorStart = 0f
        dragDy = 0f
        if (f == null) return
        if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            preferences.landscapeHeightFactor = f
        } else {
            preferences.keyboardHeightFactor = f
        }
        // dragHeightFactor is cleared by the layout pass that follows the preference change,
        // so the keyboard does not flick back to the old size in between.
    }

    private fun moveFloatingKeyboard(dx: Float, dy: Float) {
        val root = rootLayout ?: return
        val lp = root.layoutParams as? FrameLayout.LayoutParams ?: return
        val sw = resources.displayMetrics.widthPixels
        val maxBottom = (resources.displayMetrics.heightPixels * 0.6f).toInt()
        lp.leftMargin = (lp.leftMargin + dx.toInt()).coerceIn(0, (sw - root.width).coerceAtLeast(0))
        lp.bottomMargin = (lp.bottomMargin - dy.toInt()).coerceIn(0, maxBottom)
        root.layoutParams = lp
    }

    private fun saveFloatingPosition() {
        val root = rootLayout ?: return
        val lp = root.layoutParams as? FrameLayout.LayoutParams ?: return
        val free = resources.displayMetrics.widthPixels - root.width
        preferences.floatingX = if (free > 0) lp.leftMargin.toFloat() / free else 0.5f
        preferences.floatingBottomDp = (lp.bottomMargin / resources.displayMetrics.density).toInt()
        // Dragged down to where it sits when docked: dock it, no menu needed (v7.8).
        if (isNearDockedSpot(lp, root)) dockWithAnimation(root, lp)
    }

    /** Close enough to the docked spot: at the bottom edge, and over the middle of the screen. */
    private fun isNearDockedSpot(lp: FrameLayout.LayoutParams, root: View): Boolean {
        val d = resources.displayMetrics.density
        val w = resources.displayMetrics.widthPixels
        val centreX = lp.leftMargin + root.width / 2f
        return lp.bottomMargin <= (SNAP_TO_DOCK_DP * d) &&
            kotlin.math.abs(centreX - w / 2f) <= w * 0.25f
    }

    /**
     * Slides the floating keyboard into the docked spot, then turns floating off. The last
     * frame already has the docked geometry, so applyFloating() lands on it without a jump.
     */
    private fun dockWithAnimation(root: View, lp: FrameLayout.LayoutParams) {
        dockAnim?.cancel()
        val fromW = root.width
        val fromLeft = lp.leftMargin
        val fromBottom = lp.bottomMargin
        val toW = resources.displayMetrics.widthPixels
        val anim = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 170
            interpolator = android.view.animation.DecelerateInterpolator()
            addUpdateListener { a ->
                val t = a.animatedValue as Float
                lp.width = (fromW + (toW - fromW) * t).toInt()
                lp.leftMargin = (fromLeft * (1f - t)).toInt()
                lp.bottomMargin = (fromBottom * (1f - t)).toInt()
                root.layoutParams = lp
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    preferences.floatingKeyboard = false
                    updateKeyboardLayout()
                    saveFloatingPositionDocked()
                }
            })
            start()
        }
        dockAnim = anim
    }

    /** The docked keyboard's own place is the default: the next float starts where iOS does. */
    private fun saveFloatingPositionDocked() {
        preferences.floatingBottomDp = DEFAULT_FLOAT_BOTTOM_DP
    }

    private var dockAnim: android.animation.ValueAnimator? = null

    /** Tests: where the keyboard panel is, in window pixels (left, top, width, height). */
    fun keyboardRectForTest(): IntArray {
        val r = rootLayout ?: return intArrayOf()
        val loc = IntArray(2); r.getLocationInWindow(loc)
        return intArrayOf(loc[0], loc[1], r.width, r.height)
    }

    fun gestureAreaKept(): Float =
        if (gestureNavigationNow()) preferences.spaceBelowPercent / 100f else 1f

    /**
     * Gesture navigation, from what the window reports: a navigation area with no tappable
     * buttons in it is a gesture handle (works on every brand), else the system setting.
     */
    private fun gestureNavigationNow(): Boolean {
        gestureNavigationForTest?.let { return it }
        val insets = window?.window?.decorView?.let { ViewCompat.getRootWindowInsets(it) }
        if (insets != null) {
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            val tappable = insets.getInsets(WindowInsetsCompat.Type.tappableElement()).bottom
            if (nav > 0) return tappable == 0
        }
        return usesGestureNavigation(this)
    }

    /** Physical height, in pixels, of the display this IME is currently shown on. */
    @Suppress("DEPRECATION")
    private fun realScreenHeight(): Int {
        val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            ?: return resources.displayMetrics.heightPixels
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            wm.maximumWindowMetrics.bounds.height()
        } else {
            val metrics = DisplayMetrics()
            wm.defaultDisplay?.getRealMetrics(metrics)
            if (metrics.heightPixels > 0) metrics.heightPixels else resources.displayMetrics.heightPixels
        }
    }

    /**
     * Opaque variant of the (semi-transparent) keyboard background, used for the
     * navigation-bar area: compositing the canvas colour over white/black gives the
     * strip the same solid look as the keyboard instead of a see-through wash.
     */
    private fun opaqueBackground(): Int = ColorUtils.compositeColors(
        currentTheme.keyboardBackground,
        if (currentTheme.isDark) Color.BLACK else Color.WHITE
    )
        /**
     * The ThemeColors the keyboard should actually draw with right now.
     *
     * Default: whatever [themeResolver] resolved for the current [KeyboardPreferences.themeMode].
     * If a BM Store theme is active ([KeyboardPreferences.activeStoreThemeId] not blank) and is
     * still installed, its colours are layered over the base dark/light palette; every field the
     * store theme doesn't provide is inherited from the base. If the id is blank or the theme is
     * no longer on disk (e.g. uninstalled from another screen), we return the base unchanged —
     * never a half-mapped theme — so the existing appearance system is untouched.
     */
    private fun resolvedTheme(base: ThemeColors): ThemeColors {
        if (preferences.themeMode != ThemeMode.STORE) return base
        val id = preferences.activeStoreThemeId
        if (id.isBlank()) return base
        val installed = BMKThemeRepository.bmkFindInstalled(this, id) ?: return base
        return installed.toThemeColors(base)
    }

    /** Full pipeline: base → store overlay → appearance (Glass/Custom Look/etc.) → Blue Accents. */
    private fun resolveThemeForKeyboard(): ThemeColors {
        val base = themeResolver.resolveBase(preferences.themeMode)
        val withStore = resolvedTheme(base)
        val appearance = appearance()
        // The accent comes from the appearance config, the same place the glass tint does, so a
        // colour picked in Settings arrives here by the one route that already works (v7.19).
        return ThemeEngine.finish(ThemeEngine.apply(withStore, appearance), appearance, preferences.blueAccents)
    }

    /**
     * Re-applies colours and all theme-dependent view state. Safe to call at any time; also
     * the entry point the BM Store uses to refresh the live keyboard after Apply.
     */
    fun refreshStoreTheme() {
        appearanceCache = null
        currentTheme = resolveThemeForKeyboard()
        if (rootLayout?.isAttachedToWindow == true) {
            configureWindowTranslucency(window?.window)
            expandSoftInputWindow(rootFrame)
            applyCurrentTheme()
            updateKeyboardLayout()
            rootFrame?.post { updateBottomGap() }
        }
    }

    /**
     * Restyles the live keyboard now, on request from Settings: the accent, a loaded theme file
     * and the Colour Editor all land here. The colours are repainted even while the keyboard is
     * behind Settings, so it is already correct when it comes back; the layout is only rebuilt
     * while it is actually showing (v7.18).
     */
    fun refreshLookNow() {
        appearanceCache = null
        currentTheme = resolveThemeForKeyboard()
        if (rootLayout == null) return
        configureWindowTranslucency(window?.window)
        expandSoftInputWindow(rootFrame)
        applyCurrentTheme()
        if (isInputViewShown) {
            applyNonVisualSettings()
            updateKeyboardLayout()
            rootFrame?.post { updateBottomGap() }
        }
    }

    private fun applyCurrentTheme() {
        updateBlurBackdrop()
        val appearance = appearance()
        // Background priority: 1) Custom Background, 2) Store Theme, 3) default files.
        val customBg = if (preferences.customBackgroundEnabled && preferences.customBackgroundPath.isNotBlank()) {
            com.bmcodz.keyboard.theme.KeyboardBackgrounds.bitmapAt(preferences.customBackgroundPath)
        } else null
        val storeTheme = if (preferences.activeStoreThemeId.isNotBlank())
            BMKThemeRepository.bmkFindInstalled(this, preferences.activeStoreThemeId) else null
        val storeBg = storeTheme?.let { BMKThemeApplier.bmkBackgroundBitmap(it) }
        val bgImage = customBg ?: storeBg
            ?: com.bmcodz.keyboard.theme.KeyboardBackgrounds.bitmap(this@BMKInputMethodService,
                resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
        panelDrawable?.apply {
            // Without any blur, see-through glass would show sharp text behind the keys:
            // keep it frosted, but still follow the Transparency slider (default look as
            // before, 100% → about 30% opaque).
            fillColor = if (appearance.glassBackground && !hasRealBlur())
                com.bmcodz.keyboard.theme.ColorMath.withAlpha(currentTheme.keyboardBackground, frostedAlpha(appearance.glassTransparency))
            else if (appearance.glassBackground) {
                // Even with blur "on", some phones (HyperOS) accept the blur and then don't draw
                // it; never so clear that sharp text behind reads through the keys.
                val bg = currentTheme.keyboardBackground
                // (Still a little clearer than the frosted look, so the Transparency slider keeps working.)
                val floor = minOf(MIN_BLUR_ALPHA, frostedAlpha(appearance.glassTransparency) - 0x10)
                com.bmcodz.keyboard.theme.ColorMath.withAlpha(bg, maxOf(android.graphics.Color.alpha(bg), floor))
            } else currentTheme.keyboardBackground
            highlightColor = currentTheme.panelHighlight
            // Your background picture, under a layer that keeps the keys readable.
            // Priority: Custom Background → Store Theme → Default portrait/landscape file.
            image = bgImage
            imageFitCenter = preferences.customBackgroundEnabled && preferences.customBackgroundPath.isNotBlank() && preferences.customBackgroundScale == "fit"
            // Your own picture keeps the framing you chose (drag + pinch on the Appearance page);
            // a store or default picture is always drawn centred.
            val framing = preferences.customBackgroundEnabled && preferences.customBackgroundPath.isNotBlank() && customBg != null
            imageZoom = if (framing) preferences.customBackgroundZoom else 1f
            imageOffsetX = if (framing) preferences.customBackgroundOffsetX else 0f
            imageOffsetY = if (framing) preferences.customBackgroundOffsetY else 0f
            imageScrim = com.bmcodz.keyboard.theme.ColorMath.withAlpha(
                if (currentTheme.isDark) 0xFF000000.toInt() else 0xFFFFFFFF.toInt(), preferences.backgroundDim * 255 / 100)
        }
        rootLayout?.outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
        rootLayout?.clipToOutline = true
        applySystemBarColors()

        keyboardView?.applyTheme(currentTheme)
        // BM Store themes: show the downloaded background and key-face textures. Color themes
        // have no bitmaps, so they keep the normal panel background and the palette above.
        if (storeTheme != null) {
            val bgBitmap = BMKThemeApplier.bmkBackgroundBitmap(storeTheme)
            if (bgBitmap != null) {
                // Only when Custom Background is NOT active: Custom takes priority per
                // bgImage above, which already covers store/default fallback.
                if (!(preferences.customBackgroundEnabled && preferences.customBackgroundPath.isNotBlank())) {
                    // Draw the theme picture through the panel drawable itself. It is clipped to the
                    // keyboard's rounded bounds and centre-cropped there, and it reports no intrinsic
                    // size, so the 1080x1920 bitmap can never enlarge the wrap-content keyboard.
                    panelDrawable?.image = bgBitmap
                    panelDrawable?.imageScrim = 0
                }
            }
            // Always keep the panel as the view background (never the raw bitmap).
            rootLayout?.background = panelDrawable
            rootLayout?.minimumHeight = 0
            val keyBitmap = BMKThemeApplier.bmkKeyFaceBitmap(storeTheme)
            keyboardView?.setStoreKeyFace(keyBitmap)
        } else {
            rootLayout?.background = panelDrawable
            rootLayout?.minimumHeight = 0
            keyboardView?.setStoreKeyFace(null)
        }
        keyboardView?.appearance = appearance()
        suggestionStripView?.applyTheme(currentTheme)
        suggestionStripView?.showOrb = preferences.writingToolsEnabled
        // With the tools icon in the bar it takes the clipboard's place, and the clipboard
        // itself moves into the panel (its first icon), so nothing is lost.
        val toolsInBar = preferences.toolsButtonInBar
        suggestionStripView?.showClipboardButton = preferences.showClipboardButton && !toolsInBar
        suggestionStripView?.showToolsButton = toolsInBar
        toolsPanelView?.applyTheme(currentTheme)
        emojiPickerView?.applyTheme(currentTheme)
        emojiPickerView?.showMic = preferences.dictationEnabled && preferences.showMicKey
        clipboardDrawerView?.historyEnabled = preferences.clipboardHistoryEnabled
        clipboardDrawerView?.applyTheme(currentTheme)
        writingToolsView?.applyTheme(currentTheme)
        translatePanel?.applyTheme(currentTheme)
        keyPopupOverlayView?.setTheme(currentTheme)
    }

    private fun isShortLandscape() =
        resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE &&
            resources.configuration.screenHeightDp < 500

    /**
     * Foldable inner screens and tablets. Landscape phones are wide too, but should keep a
     * full-width keyboard like the iPhone, so this looks at the smallest screen side.
     */
    // Both: a tablet in split screen is still a tablet by its smallest width, but its window
    // may be phone-narrow, and a phone in landscape is wide without being a tablet (v7.6).
    private fun isWideScreen() = resources.configuration.smallestScreenWidthDp >= 600 &&
        resources.configuration.screenWidthDp >= 600

    private fun languageTag(lang: LanguageLayout) = when (lang) {
        LanguageLayout.CHINESE_PINYIN -> "拼"
        LanguageLayout.JAPANESE -> "日"
        LanguageLayout.KOREAN -> "한"
        else -> lang.localeCode.substringBefore('_').uppercase()
    }

    private fun updateKeyboardLayout() {
        val langs = preferences.enabledLanguages
        val multi = langs.size > 1
        val shortLand = isShortLandscape()
        val wide = isWideScreen()
        val split = wide && preferences.splitKeyboard
        val emojiInRowPref = preferences.emojiKeyInRow
        val tools = toolsKeyOn(shortLand)
        com.bmcodz.keyboard.view.Motion.apply(preferences.animationSpeed, preferences.keyFont)
        KeyboardLayoutFactory.arabicIndicDigits = preferences.arabicIndicDigits
        // The preference is the truth now: a finished drag hands over to it here.
        keyboardView?.dragHeightFactor = null
        val layout = KeyboardLayoutFactory.createLayout(
            language = currentLanguage,
            mode = currentMode,
            oneHandedMode = if (wide || isFloating()) OneHandedMode.NORMAL else oneHandedMode,
            returnKeyLabel = when {
                emojiSearchActive -> "search"
                translateActive -> "insert"
                wtDescribeActive -> "go"
                else -> returnActionLabel
            },
            showNumberRow = preferences.showNumberRow,
            showPeriodKey = preferences.showPeriodKey,
            showCommaKey = preferences.showCommaKey,
            // Tools Key: one ⋮ key (in the mic's place) instead of globe, emoji and mic in the row.
            emojiInRow = !tools && (shortLand || emojiInRowPref || !preferences.keysBelowKeyboard),
            dictationInRow = tools || (shortLand || !preferences.keysBelowKeyboard) && micSlotShown(),
            // 2+ keyboards with the emoji key under the keys: the globe moves next to 123.
            globeInRow = !tools && multi && !shortLand && (!preferences.keysBelowKeyboard || !emojiInRowPref),
            numberHints = preferences.longPressNumbers,
            split = split,
            remap = preferences.keyRemap,
            customSymbols = preferences.customSymbols,
            gboardSymbols = preferences.gboardSymbols,
            customRows = preferences.customLetterRows(currentLanguage),
            fieldKind = if (preferences.webKeys && !emojiSearchActive && !translateActive && !wtDescribeActive) fieldKind else KeyboardLayoutFactory.FIELD_TEXT,
            symbolHints = preferences.symbolHints,
            customHints = preferences.customHints,
            customLetters = preferences.customPage("letters_" + currentLanguage.name),
            customNumbers = preferences.customPage("numbers"),
            customSymbolPage = preferences.customPage("symbols")
        ).apply {
            // Space Below the Keys also tightens the bar of icons under the keys (46 → 32 dp;
            // the icons shrink with it).
            barHeightDp = if (shortLand) 0f else 32f + 14f * preferences.spaceBelowPercent / 100f
            barLeftKey = when {
                !preferences.keysBelowKeyboard -> null
                // Emoji moved into the row: the globe keeps the corner (one keyboard: it opens the menu).
                emojiInRowPref -> KeyType.GLOBE
                else -> KeyType.EMOJI
            }
            barShowsMic = micSlotShown() && preferences.keysBelowKeyboard
            micIsTranslate = !tools && translateKeyOn()
            micIsTools = tools
            barShowsLayoutMenu = wide
            // Nothing left in the bar under the keys (emoji key moved in, mic hidden): collapse it.
            if (!shortLand && barLeftKey == null && !barShowsMic && !wide) barHeightDp = 14f * preferences.spaceBelowPercent / 100f
            autoNarrow = wide && !preferences.keyboardWidthManual
            originalKeySize = preferences.originalKeySize
            keysBottomPaddingDp = 2f + 4f * preferences.spaceBelowPercent / 100f
            widthFraction = preferences.keyboardWidthPercent / 100f
            horizontalBias = preferences.keyboardHorizontalBias / 100f
            spaceTag = if (multi) languageTag(currentLanguage) else null
            spaceText = preferences.spaceBarText.takeIf { it.isNotBlank() }
            val land = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            extraSideDp = (if (land && preferences.landscapeSidePaddingDp >= 0) preferences.landscapeSidePaddingDp else preferences.sidePaddingDp).toFloat()
        }
        keyboardView?.layout = layout
        applyFloating()
    }

    // ---------------------------------------------------------------- panels

    /** Height the emoji / clipboard panels take so the keyboard does not jump. */
    private fun panelHeight(): Int {
        val strip = suggestionStripView?.height?.takeIf { it > 0 } ?: (46 * resources.displayMetrics.density).toInt()
        val keys = keyboardView?.height?.takeIf { it > 0 } ?: keyboardView?.measuredHeight ?: 0
        return if (keys > 0) strip + keys else (300 * resources.displayMetrics.density).toInt()
    }

    private fun setPanelHeight(v: View?, h: Int) {
        val lp = v?.layoutParams ?: return
        if (lp.height != h) { lp.height = h; v.layoutParams = lp }
    }

    // ---------------------------------------------------------------- lazily built pages
    // The emoji page loads a 34 MB colour-emoji font and the other pages are rarely used,
    // so none of them are created until first opened (faster start, less memory).

    private fun ensureEmojiPicker(): EmojiPickerView {
        emojiPickerView?.let { return it }
        val density = resources.displayMetrics.density
        emojiPickerView = EmojiPickerView(this).apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (300 * density).toInt())
            setRecents(preferences.recentEmojis)
            onRecentsChanged = { used -> if (!isIncognito()) used.forEach { preferences.recordEmojiUse(it) } }
            onEmojiSelected = { emoji -> currentInputConnection?.commitText(emoji, 1) }
            onEmojiLarpRequested = { emoji ->
                val handled = com.bmcodz.keyboard.emoji.EmojiStickerHelper.commitEmojiSticker(
                    this@BMKInputMethodService, currentInputConnection, currentInputEditorInfo, emoji
                )
                if (!handled && com.bmcodz.keyboard.emoji.EmojiStickerHelper.copyStickerToClipboard(this@BMKInputMethodService, emoji)) {
                    android.widget.Toast.makeText(this@BMKInputMethodService, tr("Emoji sticker copied"), android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            onStickerSelected = { pack, sticker -> sendSticker(pack, sticker) }
            onManageStickers = { openStickerSettings() }
            onBackspaceClicked = { onDelete() }
            onBackToAlphaClicked = { showMainKeyboard() }
            onGlobeClicked = {
                if (preferences.enabledLanguages.size > 1) { showMainKeyboard(); onLanguageSwitch() } else showMainKeyboard()
            }
            onDictationClicked = { showMainKeyboard(); toggleDictation() }
            onSearchRequested = { startEmojiSearch() }
            onSearchClosed = { endEmojiSearch() }
            onOpenStoreRequested = { openSettingsOnStoreTab() }
            onWhatsAppImportRequested = { kind ->
                com.bmcodz.keyboard.settings.ui.SettingsStart.pendingOpenStickerImport = kind
                openSettings()
            }
            onStickerImportRequested = { showStickerImport() }
        }

        contentContainer?.addView(emojiPickerView, 0)
        emojiPickerView!!.applyTheme(currentTheme)
        emojiPickerView!!.showMic = preferences.dictationEnabled && preferences.showMicKey
        return emojiPickerView!!
    }

    /** Opens Settings with the BM Store on the Stickers tab (tab 3). */
    private fun openSettingsOnStoreTab() {
        com.bmcodz.keyboard.settings.ui.SettingsStart.pendingStoreTab = 3
        openSettings()
    }

    private fun ensureClipboard(): ClipboardDrawerView {
        clipboardDrawerView?.let { return it }
        val density = resources.displayMetrics.density
        clipboardDrawerView = ClipboardDrawerView(this).apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (300 * density).toInt())
            bindHelper(clipboardHelper)
            onClipSelected = { text ->
                currentInputConnection?.commitText(text, 1)
                clipPasted(text)
                showMainKeyboard()
            }
            onCloseRequested = { showMainKeyboard() }
        }

        contentContainer?.addView(clipboardDrawerView, 0)
        clipboardDrawerView!!.historyEnabled = preferences.clipboardHistoryEnabled
        clipboardDrawerView!!.applyTheme(currentTheme)
        return clipboardDrawerView!!
    }

    private fun ensureWritingTools(): WritingToolsPanelView {
        writingToolsView?.let { return it }
        val v = WritingToolsPanelView(this).apply {
            speller = dictionaryEngine.proofreadSpeller()
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (300 * resources.displayMetrics.density).toInt())
            applyTheme(currentTheme)
            onClose = { showMainKeyboard() }
            onDescribeRequested = { startWritingToolsDescribe() }
            // Sent or backed out of the prompt: put the panel back to full height and the keys away.
            onDescribeFinished = { endWritingToolsDescribe(submit = false) }
            onReplace = { result -> replaceWithWritingToolsResult(result) }
            onInsert = { result -> insertWritingToolsResult(result) }
            // Translate is the keyboard's own Translate mode, with the text it was given: one
            // translator in the app, one set of packs, and it works offline.
            onTranslateRequested = { text -> startTranslate(text) }
        }
        writingToolsView = v
        contentContainer?.addView(v, 0)
        return v
    }

    /** Siri button: Writing Tools page for the selection or the text before the cursor. */
    private fun openWritingTools() {
        val ic = currentInputConnection
        val selected = ic?.getSelectedText(0)?.toString().orEmpty()
        // Read more than the cap so the paragraph start is really found (this used to read
        // 1000 and then ask for the last 1500, so long paragraphs were cut in half).
        val before = ic?.getTextBeforeCursor(4000, 0)?.toString().orEmpty()
        wtSelection = selected.isNotBlank()
        wtSource = if (wtSelection) selected else before.trim().let { t ->
            // Use the current paragraph so long documents are not sent whole.
            t.substring(t.lastIndexOf("\n\n").let { if (it < 0) 0 else it + 2 }).takeLast(1500)
        }
        val v = ensureWritingTools()
        // The panel says on screen whether Replace will swap the selection or the paragraph
        // before the cursor, so it has to know which one this is.
        v.open(wtSource, wtSelection)
        showPanel(v)
    }

    private fun replaceWithWritingToolsResult(result: String) {
        val ic = currentInputConnection ?: return
        if (wtSelection) {
            ic.commitText(result, 1)
        } else if (wtSource.isNotEmpty()) {
            val before = ic.getTextBeforeCursor(wtSource.length + 16, 0)?.toString().orEmpty()
            val trailing = before.length - before.trimEnd().length
            // The field changed while the sheet was open (the user typed, the app rewrote it):
            // insert at the cursor instead of deleting a length we only think is still there.
            if (!before.trimEnd().endsWith(wtSource)) {
                ic.commitText(result, 1)
                wordBuffer.clear()
                showMainKeyboard()
                updateNextWordPredictions()
                return
            }
            ic.deleteSurroundingText(wtSource.length + trailing, 0)
            ic.commitText(result, 1)
        } else {
            ic.commitText(result, 1)
        }
        wordBuffer.clear()
        showMainKeyboard()
        updateNextWordPredictions()
    }

    /** Insert: the answer goes in at the cursor; nothing that is already there is removed. */
    private fun insertWritingToolsResult(result: String) {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(1, 0)?.toString().orEmpty()
        val lead = if (before.isNotEmpty() && !before.last().isWhitespace()) " " else ""
        ic.commitText(lead + result, 1)
        wordBuffer.clear()
        showMainKeyboard()
        updateNextWordPredictions()
    }

    private fun startWritingToolsDescribe() {
        val v = writingToolsView ?: return
        wtDescribeActive = true
        v.beginDescribe()
        v.setPadding(0, 0, 0, 0)
        setPanelHeight(v, (108 * resources.displayMetrics.density).toInt())
        currentMode = KeyboardMode.LOWERCASE
        updateKeyboardLayout()
        keyboardView?.visibility = View.VISIBLE
    }

    private fun endWritingToolsDescribe(submit: Boolean) {
        if (!wtDescribeActive) return
        wtDescribeActive = false
        val v = writingToolsView ?: return
        updateKeyboardLayout()
        showPanel(v)
        if (submit) v.submitInstruction() else v.endDescribe()
    }

    // ---------------------------------------------------------------- sticker import (v7.10)
    //
    // Telegram and Signal packs are fetched by code that was already in the app but had no
    // caller (stickers/telegram, stickers/signal, and StickerLink which reads both address
    // forms). This adds the way in, and nothing else: the downloaders are called as they are.

    private fun ensureStickerImport(): StickerImportView {
        stickerImportView?.let { return it }
        val v = StickerImportView(this, currentTheme).apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0)
            onClose = { endStickerImport() }
            onPaste = { pasteIntoStickerImport() }
            onSubmit = { link, token -> runStickerImport(link, token) }
        }
        stickerImportView = v
        // The panel sits above the keys; if the content container is not there yet, the frame is
        // the next best parent (and being last, it draws on top).
        val host = contentContainer
        if (host != null) host.addView(v, 0) else rootFrame?.addView(v)
        return v
    }

    /** The sheet takes the panel's place; the keys stay up, because they are the field. */
    private fun showStickerImport() {
        val v = ensureStickerImport()
        v.applyTheme(currentTheme)
        v.begin()
        // The tools panel lives in the same row as the suggestions; close it, or the sheet and
        // the panel fight over the strip above the keys (v7.13).
        closeToolsPanel()
        v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, 0)
        setPanelHeight(v, (128 * resources.displayMetrics.density).toInt())
        // The sheet is built GONE and this is the only place that shows it. Without this line the
        // panel is measured and laid out but never drawn, and the emoji page is already hidden, so
        // a tap on Import looked like "the keyboard came back and nothing happened" (v7.10 fix).
        v.visibility = View.VISIBLE
        emojiPickerView?.visibility = View.GONE
        clipboardDrawerView?.visibility = View.GONE
        writingToolsView?.visibility = View.GONE
        // The emoji page hides the bar above the keys; bring it back with the sheet.
        stripHost?.visibility = if (translateActive) View.GONE else View.VISIBLE
        currentMode = KeyboardMode.LOWERCASE
        updateKeyboardLayout()
        keyboardView?.visibility = View.VISIBLE
    }

    /** Done or Cancel: back to the sticker browser, with any new pack in it. */
    private fun endStickerImport() {
        stickerImportJob?.cancel()
        stickerImportJob = null
        val v = stickerImportView ?: return
        v.endTyping()
        v.visibility = View.GONE
        val picker = emojiPickerView
        if (picker != null) {
            picker.showStickers()
            showPanel(picker)
        } else {
            showMainKeyboard()
        }
    }

    private fun pasteIntoStickerImport() {
        val v = stickerImportView ?: return
        val text = try {
            (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                .primaryClip?.getItemAt(0)?.text?.toString()
        } catch (e: Exception) {
            null
        }
        if (text.isNullOrBlank()) {
            v.setStatus(tr("Nothing to paste"))
        } else {
            v.setPasted(text)
        }
    }

    private fun runStickerImport(link: String, token: String) {
        val v = stickerImportView ?: return
        when (val target = StickerLink.resolve(link)) {
            is StickerLinkTarget.Telegram -> importTelegramFrom(v, target.setName, token)
            is StickerLinkTarget.Signal -> importSignal(v, target.packId, target.packKey)
            StickerLinkTarget.Insecure -> v.setStatus(tr("That link is not https, so it was not opened"))
            StickerLinkTarget.None ->
                // The other way in: the set's own name, typed instead of pasted.
                if (TelegramStickerSet.isSetName(link)) importTelegramFrom(v, link.trim(), token)
                else v.setStatus(tr("Paste a Telegram or Signal sticker link"))
        }
    }

    /** Telegram fetches a set with the user's own bot token, so ask for it before anything else. */
    private fun importTelegramFrom(v: StickerImportView, name: String, token: String) {
        val key = TelegramStickerSet.tokenOrNull(token)
        if (key == null) {
            v.showTokenStep(name)
            v.setStatus(tr("Telegram needs your own bot token, from @BotFather"))
            return
        }
        importTelegram(v, key, name)
    }

    private fun importTelegram(v: StickerImportView, token: String, name: String) {
        val store = StickerPackStore.get(this)
        stickerImportJob?.cancel()
        stickerImportJob = stickerImportScope.launch {
            v.setBusy(true)
            v.setStatus(tr("Looking up the pack…"))
            val set = try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    TelegramStickerDownloads.stickerSet(token, name)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // Never the exception's own message: the address carries the bot token.
                v.setBusy(false)
                v.setStatus(tr("Couldn't reach Telegram"))
                return@launch
            }
            when (set) {
                is TelegramStickerDownloads.SetOutcome.Ok -> {
                    val result = try {
                        TelegramStickerDownloads.import(
                            store, token, set.set, name, cacheDir, null
                        ) { phase, done, total ->
                            val line = if (phase == TelegramStickerDownloads.Phase.DOWNLOADING)
                                tr("Downloading") + " " + done + "/" + total
                            else tr("Adding…")
                            mainHandler.post { v.setStatus(line) }
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        v.setBusy(false)
                        v.setStatus(tr("Couldn't import that pack"))
                        return@launch
                    }
                    v.setBusy(false)
                    v.setStatus(stickerImportMessage(result))
                    if (result is StickerImportResult.Imported) v.setFinished()
                }
                TelegramStickerDownloads.SetOutcome.NotFound -> {
                    v.setBusy(false)
                    v.setStatus(tr("Telegram has no sticker set by that name"))
                }
                TelegramStickerDownloads.SetOutcome.BadToken -> {
                    v.setBusy(false)
                    v.setStatus(tr("Telegram refused that bot token"))
                }
                is TelegramStickerDownloads.SetOutcome.Failed -> {
                    v.setBusy(false)
                    v.setStatus(tr("Couldn't reach Telegram"))
                }
            }
        }
    }

    private fun importSignal(v: StickerImportView, packId: String, packKey: String) {
        val store = StickerPackStore.get(this)
        stickerImportJob?.cancel()
        stickerImportJob = stickerImportScope.launch {
            v.setBusy(true)
            v.setStatus(tr("Opening the pack…"))
            val manifest = try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    SignalStickerDownloads.manifest(packId, packKey, cacheDir)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // Never the exception's own message: the address carries the pack key.
                v.setBusy(false)
                v.setStatus(tr("Couldn't reach Signal"))
                return@launch
            }
            when (manifest) {
                is SignalStickerDownloads.ManifestOutcome.Ok -> {
                    val result = try {
                        SignalStickerDownloads.import(
                            store, packId, packKey, manifest.manifest, "Signal", cacheDir, null
                        ) { phase, done, total ->
                            val line = if (phase == SignalStickerDownloads.Phase.DOWNLOADING)
                                tr("Downloading") + " " + done + "/" + total
                            else tr("Adding…")
                            mainHandler.post { v.setStatus(line) }
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        v.setBusy(false)
                        v.setStatus(tr("Couldn't import that pack"))
                        return@launch
                    }
                    v.setBusy(false)
                    v.setStatus(stickerImportMessage(result))
                    if (result is StickerImportResult.Imported) v.setFinished()
                }
                SignalStickerDownloads.ManifestOutcome.NotFound -> {
                    v.setBusy(false)
                    v.setStatus(tr("Signal has no pack at that link"))
                }
                SignalStickerDownloads.ManifestOutcome.BadKey -> {
                    v.setBusy(false)
                    v.setStatus(tr("That pack key doesn't open the pack"))
                }
                is SignalStickerDownloads.ManifestOutcome.Failed -> {
                    v.setBusy(false)
                    v.setStatus(tr("Couldn't reach Signal"))
                }
            }
        }
    }

    /** One line for every way an import can end. */
    private fun stickerImportMessage(result: StickerImportResult): String = when (result) {
        is StickerImportResult.Imported -> tr("Added to your stickers")
        is StickerImportResult.NoStickers -> tr("That pack has nothing this keyboard can show")
        StickerImportResult.TooManyPacks -> tr("Too many packs. Delete one first")
        StickerImportResult.NotAStickerPack -> tr("That isn't a sticker pack")
        StickerImportResult.Failed -> tr("The pack could not be read")
    }

    /** Shows one full-size page (emoji / clipboard / Writing Tools) in place of the keys. */
    private fun showPanel(panel: View) {
        val h = panelHeight()
        val inset = keyboardView?.let { (it.bottomInset + preferences.bottomSpacingDp * resources.displayMetrics.density).toInt() } ?: 0
        setPanelHeight(panel, h)
        panel.setPadding(0, 0, 0, inset)
        for (other in listOf(emojiPickerView, clipboardDrawerView, writingToolsView)) if (other !== panel) other?.visibility = View.GONE
        keyboardView?.visibility = View.GONE
        closeToolsPanel()
        stripHost?.visibility = View.GONE
        translatePanel?.visibility = View.GONE
        panel.visibility = View.VISIBLE
    }

    private fun showMainKeyboard() {
        stickerImportView?.let { if (it.visibility == View.VISIBLE) { it.endTyping(); it.visibility = View.GONE } }
        if (emojiSearchActive) endEmojiSearch(relayout = false)
        if (wtDescribeActive) { wtDescribeActive = false; updateKeyboardLayout() }
        writingToolsView?.close()
        keyboardView?.visibility = View.VISIBLE
        emojiPickerView?.visibility = View.GONE
        clipboardDrawerView?.visibility = View.GONE
        writingToolsView?.visibility = View.GONE
        closeToolsPanel()
        stripHost?.visibility = if (translateActive) View.GONE else View.VISIBLE
        translatePanel?.visibility = if (translateActive) View.VISIBLE else View.GONE
    }

    private fun showEmojiPicker() {
        val picker = ensureEmojiPicker()
        picker.setRecents(preferences.recentEmojis.take(32))
        picker.showGlobe = preferences.enabledLanguages.size > 1
        picker.showFromStart()
        // Every time the panel opens, until the font is on the phone: ask for it here (v7.9).
        picker.checkEmojiFont()
        showPanel(picker)
    }

    private fun showClipboardDrawer() {
        val c = ensureClipboard()
        c.refreshClips()
        showPanel(c)
    }

    /** iOS emoji search: search field + one row of results above the letter keyboard. */
    private fun startEmojiSearch() {
        emojiSearchActive = true
        ensureEmojiPicker().beginSearch()
        emojiPickerView?.setPadding(0, 0, 0, 0)
        setPanelHeight(emojiPickerView, (104 * resources.displayMetrics.density).toInt())
        currentMode = KeyboardMode.LOWERCASE
        updateKeyboardLayout()
        keyboardView?.visibility = View.VISIBLE
    }

    private fun endEmojiSearch(relayout: Boolean = true) {
        if (!emojiSearchActive) return
        emojiSearchActive = false
        emojiPickerView?.endSearch()
        if (relayout) {
            updateKeyboardLayout()
            showEmojiPicker()
        } else {
            updateKeyboardLayout()
        }
    }

    // ---------------------------------------------------------------- KeyboardActionListener

    override fun onKey(key: KeyDefinition) {
        // The import sheet is typing: space and Return belong to it (v7.10).
        if (stickerImportView?.typing == true) {
            when (key.keyType) {
                KeyType.SPACE -> stickerImportView?.appendChar(" ")
                KeyType.RETURN -> stickerImportView?.submit()
                else -> Unit
            }
            return
        }
        // Typing means the tools are done: the panel closes and the suggestions come back.
        // (The ⋮ key itself toggles the panel, so it is left alone here.)
        if (toolsPanelOpen && !(key.keyType == KeyType.DICTATION && keyboardView?.layout?.micIsTools == true)) closeToolsPanel()
        if (translateActive) {
            when (key.keyType) {
                KeyType.SPACE -> { translatePanel?.append(" "); retranslate() }
                KeyType.RETURN -> insertTranslation()
                else -> Unit
            }
            if (key.keyType == KeyType.SPACE || key.keyType == KeyType.RETURN) return
        }
        val ic = currentInputConnection ?: return

        if (wtDescribeActive) {
            when (key.keyType) {
                KeyType.SPACE -> writingToolsView?.appendInstruction(" ")
                KeyType.RETURN -> endWritingToolsDescribe(submit = true)
                else -> Unit
            }
            return
        }
        if (emojiSearchActive) {
            when (key.keyType) {
                KeyType.SPACE -> emojiPickerView?.appendSearch(" ")
                KeyType.RETURN -> endEmojiSearch()
                else -> Unit
            }
            return
        }

        if ((key.keyType == KeyType.SPACE || key.keyType == KeyType.RETURN) && composeEnd(space = key.keyType == KeyType.SPACE)) return

        when (key.keyType) {
            KeyType.SPACE -> {
                val now = android.os.SystemClock.uptimeMillis()
                // Double tap space for period
                val spaceBefore = ic.getTextBeforeCursor(2, 0)?.toString().orEmpty()
                // Our own record of "the last key was a space right after a word" decides; what the
                // app reports only vetoes when it clearly disagrees (some apps answer late).
                val appAgrees = spaceBefore.length < 2 || (spaceBefore[1] == ' ' && spaceBefore[0].isLetterOrDigit())
                if (preferences.doubleSpacePeriodEnabled && lastKeyWasSpace && spaceFollowedWord && (now - lastSpacePressTime < 700) &&
                    wordBuffer.isEmpty() && appAgrees) {
                    ic.deleteSurroundingText(1, 0)
                    ic.commitText(". ", 1)
                    lastSpacePressTime = 0
                    spaceFollowedWord = false
                    currentMode = KeyboardMode.UPPERCASE
                    updateKeyboardLayout()
                    updateNextWordPredictions()
                    return
                }
                spaceFollowedWord = !lastKeyWasSpace && (wordBuffer.isNotEmpty() || spaceBefore.lastOrNull()?.isLetterOrDigit() == true)
                lastSpacePressTime = now
                lastKeyWasSpace = true
                // iOS: a space after punctuation typed on the 123 / #+= page goes back to letters
                // (after digits it stays, for "10 20 30").
                if ((currentMode == KeyboardMode.NUMERIC || currentMode == KeyboardMode.SYMBOL) &&
                    spaceBefore.lastOrNull()?.let { !it.isDigit() && !it.isWhitespace() } == true) {
                    currentMode = KeyboardMode.LOWERCASE
                    updateKeyboardLayout()
                }

                if (autocorrectPendingWord(" ")) return
                val textBefore = ic.getTextBeforeCursor(100, 0)?.toString() ?: ""
                val previousWords = extractPreviousWords(textBefore)

                if (wordBuffer.isNotEmpty()) {
                    val typed = wordBuffer.toString()
                    dictionaryEngine.onWordCommitted(typed, previousWords = previousWords)
                    learnFromEdit(typed)
                } else editingFrom = null
                ic.commitText(" ", 1)
                applyContextFix()
                wordBuffer.clear()
                currentWordTouches.clear()
                updateNextWordPredictions()
                refreshAutoCapitalization()
            }

            KeyType.RETURN -> {
                lastKeyWasSpace = false
                autocorrectPendingWord("")
                if (returnActionId != EditorInfo.IME_ACTION_NONE && returnActionId != EditorInfo.IME_ACTION_UNSPECIFIED) {
                    ic.performEditorAction(returnActionId)
                } else {
                    ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                    ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
                }
                wordBuffer.clear()
                currentWordTouches.clear()
                suggestionStripView?.clearSuggestions()
                // New line (or the field sent and cleared): sentence-start predictions, like iOS,
                // once the app has applied the Enter.
                keyboardView?.post { refreshAutoCapitalization(); updateNextWordPredictions() }
            }

            KeyType.DICTATION -> if (keyboardView?.layout?.micIsTools == true) showToolsBar(key) else if (translateKeyOn()) { if (translateActive) endTranslate() else startTranslate() } else toggleDictation()

            else -> {}
        }
    }

    override fun onText(text: String, touchX: Float, touchY: Float) {
        if (stickerImportView?.typing == true) {
            stickerImportView?.appendChar(text)
            return
        }
        lastGlideWord = null
        cursorWordFix = null
        if (wtDescribeActive) {
            writingToolsView?.appendInstruction(text)
            if (currentMode == KeyboardMode.UPPERCASE) { currentMode = KeyboardMode.LOWERCASE; updateKeyboardLayout() }
            return
        }
        if (emojiSearchActive) {
            emojiPickerView?.appendSearch(text)
            return
        }
        if (translateActive) {
            translatePanel?.append(text)
            retranslate()
            if (currentMode == KeyboardMode.UPPERCASE) { currentMode = KeyboardMode.LOWERCASE; updateKeyboardLayout() }
            return
        }
        if (composeText(text)) return
        // Typing while dictating (iOS): keep listening; the live words step aside.
        if (voiceDictationEngine.isDictationActive) liveDictation.userEdited()
        lastKeyWasSpace = false
        val ic = currentInputConnection ?: return
        punctSpaceRemoved = null
        // "word ." → "word.": punctuation typed after a space hugs the word (iOS / Gboard), so
        // a space from a suggestion, glide or autocorrect never ends up before it. French keeps
        // its space before ! and ? (French typography); ; and : are left alone so ":)" still works. Backspace right after puts the space back.
        if (text.length == 1 && text[0] in SPACE_HUGGING_PUNCT && wordBuffer.isEmpty() &&
            !(preferences.activeLanguage == LanguageLayout.AZERTY && text[0] in "!?")) {
            val before = ic.getTextBeforeCursor(3, 0)?.toString().orEmpty()
            val selected = ic.getSelectedText(0)
            if (before.length >= 2 && before.last() == ' ' && before[before.length - 2].let { it.isLetterOrDigit() || it in ")\"'’”»" } &&
                selected.isNullOrEmpty()) {
                ic.beginBatchEdit()
                ic.deleteSurroundingText(1, 0)
                ic.commitText(text, 1)
                ic.endBatchEdit()
                punctSpaceRemoved = text[0]
                wordBuffer.clear(); currentWordTouches.clear()
                if (text[0] in ".!?" && currentMode != KeyboardMode.NUMERIC && currentMode != KeyboardMode.SYMBOL) {
                    currentMode = KeyboardMode.UPPERCASE; updateKeyboardLayout()
                } else refreshAutoCapitalization()
                updateNextWordPredictions()
                return
            }
        }
        // Punctuation ends the word: autocorrect it first ("helo," → "hello,").
        if (text.length == 1 && text[0] in ".,!?;:" && autocorrectPendingWord(text)) {
            if (text[0] in ".!?" && currentMode != KeyboardMode.NUMERIC && currentMode != KeyboardMode.SYMBOL) { currentMode = KeyboardMode.UPPERCASE; updateKeyboardLayout() }
            return
        }
        ic.commitText(text, 1)
        if (text.length == 1 && text[0] in ".,!?") applyContextFix()

        if (text.length == 1 && (text[0].isLetter() || text[0] == '\'')) {
            wordKeyMatrix()
            if (touchX >= 0f && touchY >= 0f) {
                currentWordTouches.add(com.bmcodz.keyboard.dictionary.TouchPoint(text[0], touchX, touchY))
            }
            wordBuffer.append(text)
            updateSuggestions()

            if (currentMode == KeyboardMode.UPPERCASE) {
                currentMode = KeyboardMode.LOWERCASE
                updateKeyboardLayout()
            }
        } else {
            wordBuffer.clear()
            currentWordTouches.clear()
            updateNextWordPredictions()
            // iOS returns to letters after typing a space-ending symbol like "'" on the 123 page
            if (currentMode == KeyboardMode.NUMERIC && text == "'") onModeChange(KeyboardMode.LOWERCASE)
            refreshAutoCapitalization()
        }
    }

    /** The punctuation that just took the place of a space ("word ." → "word."), for backspace. */
    private var punctSpaceRemoved: Char? = null

    override fun onDelete() {
        if (stickerImportView?.typing == true) {
            stickerImportView?.backspace()
            return
        }
        cursorWordFix = null
        if (wtDescribeActive) {
            writingToolsView?.deleteInstructionChar()
            return
        }
        if (emojiSearchActive) {
            emojiPickerView?.deleteSearchChar()
            return
        }
        if (translateActive) {
            translatePanel?.deleteChar()
            retranslate()
            return
        }
        if (composeDelete()) return
        if (voiceDictationEngine.isDictationActive) liveDictation.userEdited()
        val ic = currentInputConnection ?: return
        val textBefore = ic.getTextBeforeCursor(100, 0)?.toString() ?: ""
        // Backspace right after "word ." became "word.": back to "word " (the space comes back).
        punctSpaceRemoved?.let { p ->
            punctSpaceRemoved = null
            if (textBefore.endsWith(p) && ic.getSelectedText(0).isNullOrEmpty()) {
                ic.beginBatchEdit(); ic.deleteSurroundingText(1, 0); ic.commitText(" ", 1); ic.endBatchEdit()
                refreshAutoCapitalization()
                updateNextWordPredictions()
                return
            }
        }

        // iOS: the first Backspace right after a shortcut expanded takes the whole phrase away and
        // puts the shortcut back, so "عنوان" is editable again instead of the address being eaten
        // one letter at a time. Only while nothing has been typed since (the phrase still ends the
        // text) and only for a few seconds (v7.35).
        shortcutUndo?.let { undo ->
            shortcutUndo = null
            if (System.currentTimeMillis() - undo.at <= 3500 && wordBuffer.isEmpty() && ic.getSelectedText(0).isNullOrEmpty()) {
                val at = textBefore.lastIndexOf(undo.phrase)
                val tail = if (at >= 0) textBefore.substring(at + undo.phrase.length) else ""
                val oneSeparator = tail.isEmpty() || (tail.length == 1 && !tail[0].isLetterOrDigit())
                if (at >= 0 && oneSeparator) {
                    ic.beginBatchEdit()
                    ic.deleteSurroundingText(undo.phrase.length + tail.length, 0)
                    ic.commitText(undo.typed, 1)
                    ic.endBatchEdit()
                    wordBuffer.clear()
                    currentWordTouches.clear()
                    wordBuffer.append(undo.typed)
                    suppressedShortcut = undo.typed.trim().lowercase()
                    suppressedAt = System.currentTimeMillis()
                    updateSuggestions()
                    refreshAutoCapitalization()
                    return
                }
            }
        }

        // iOS: backspace right after an autocorrection restores what was typed
        val undoRecord = dictionaryEngine.undoManager.shouldUndoOnDelete(textBefore)
        if (undoRecord != null) {
            val replacedWithSpace = undoRecord.autocorrectedTo + " "
            val len = if (textBefore.endsWith(replacedWithSpace)) replacedWithSpace.length else undoRecord.autocorrectedTo.length
            ic.deleteSurroundingText(len, 0)
            ic.commitText(undoRecord.originalTyped, 1)
            if (!fieldIsPassword) dictionaryEngine.learnWordNow(undoRecord.originalTyped)
            wordBuffer.clear()
            currentWordTouches.clear()
            wordBuffer.append(undoRecord.originalTyped)
            updateSuggestions()
            return
        }

        val selected = ic.getSelectedText(0)
        var deleted = 0
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else if (textBefore.isEmpty()) {
            // Nothing before the cursor (or the app hides it): send a real DEL key event.
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
        } else {
            // Delete whole surrogate pairs / emoji so they never break in half.
            val count = if (textBefore.length >= 2 && Character.isLowSurrogate(textBefore.last())) 2 else 1
            ic.deleteSurroundingText(count, 0)
            deleted = count
        }

        if (currentWordTouches.isNotEmpty()) currentWordTouches.removeAt(currentWordTouches.size - 1)
        if (wordBuffer.isNotEmpty()) {
            wordBuffer.deleteCharAt(wordBuffer.length - 1)
            updateSuggestions()
        } else {
            // Backspacing into a word (e.g. to fix a typo): it's the word being typed again,
            // so the bar shows fixes and completions for it instead of next-word guesses (iOS).
            val now = if (deleted > 0) textBefore.dropLast(deleted) else ""
            val after = try { ic.getTextAfterCursor(1, 0)?.toString().orEmpty() } catch (_: Exception) { "" }
            val word = now.takeLastWhile { it.isLetter() || it == '\'' }
            if (word.isNotEmpty() && word.length <= 32 && (after.isEmpty() || !after[0].isLetter()) && !composerLanguage()) {
                currentWordTouches.clear()
                if (editingFrom == null) editingFrom = word
                wordBuffer.append(word)
                updateSuggestions()
            } else {
                updateNextWordPredictions()
            }
            keyboardView?.post { refreshAutoCapitalization() }
        }
    }

    override fun onShiftToggle() {
        val now = System.currentTimeMillis()
        currentMode = when (currentMode) {
            KeyboardMode.LOWERCASE -> KeyboardMode.UPPERCASE
            KeyboardMode.UPPERCASE -> if (now - lastShiftPressTime < 300) KeyboardMode.CAPS_LOCK else KeyboardMode.LOWERCASE
            KeyboardMode.CAPS_LOCK -> KeyboardMode.LOWERCASE
            else -> KeyboardMode.LOWERCASE
        }
        lastShiftPressTime = now
        updateKeyboardLayout()
    }

    /**
     * Returns true when the next typed letter should start a capitalized word:
     * at the start of a field or line, or right after sentence-ending punctuation.
     * Common abbreviations ("z.B.", "e.g.", "b.") are deliberately not treated as sentence ends.
     */
    private fun isAtSentenceStart(textBefore: String?): Boolean {
        if (textBefore.isNullOrEmpty()) return true
        val trimmed = textBefore.trimEnd(' ')
        // The cursor must sit at a word boundary (text ends in a space or newline); otherwise we are mid-word
        if (trimmed.isEmpty()) return true
        if (trimmed.last() != '\n' && trimmed.length == textBefore.length) return false
        var i = trimmed.length - 1
        // Skip trailing closing quotes and brackets so `."` or `?)` still count as sentence ends
        while (i >= 0 && (trimmed[i] == '"' || trimmed[i] == '“' || trimmed[i] == '”' ||
                trimmed[i] == '»' || trimmed[i] == '›' || trimmed[i] == '’' ||
                trimmed[i] == '\'' || trimmed[i] == ')' || trimmed[i] == ']')
        ) i--
        if (i < 0) return false
        val c = trimmed[i]
        if (c == '\n') return true
        if (c == '!' || c == '?' || c == '…' || c == '‼' || c == '⁇') return true
        if (c == '.') {
            // Heuristic abbreviation guard: ".<letter>." (z.B., e.g.) or single-letter "b."
            if (i >= 2 && trimmed[i - 1].isLetter() && trimmed[i - 2] == '.') return false
            if (i == 1 && trimmed[0].isLetter()) return false
            return true
        }
        return false
    }

    /**
     * Re-evaluates the shift state from the text around the cursor and lights the
     * shift key up when the next word should be capitalized (Gboard/iOS behaviour).
     * Manual CAPS_LOCK and symbol/number layouts are never touched.
     */
    private fun refreshAutoCapitalization() {
        if (currentMode == KeyboardMode.CAPS_LOCK ||
            currentMode == KeyboardMode.NUMERIC ||
            currentMode == KeyboardMode.SYMBOL
        ) return
        val wanted = preferences.autoCapitalizationEnabled && autoCapEligibleField
        val shouldCap = wanted && isAtSentenceStart(
            try {
                currentInputConnection?.getTextBeforeCursor(48, 0)?.toString()
            } catch (e: Exception) {
                null
            }
        )
        val newMode = if (shouldCap) KeyboardMode.UPPERCASE else KeyboardMode.LOWERCASE
        if (newMode != currentMode) {
            currentMode = newMode
            updateKeyboardLayout()
        }
    }

    override fun onModeChange(mode: KeyboardMode) {
        currentMode = mode
        updateKeyboardLayout()
    }

    /** Globe tap: next keyboard in the user's list (iOS). With one keyboard, open the menu. */
    override fun onLanguageSwitch() {
        if (isComposing()) resetComposition(commit = true)
        val langs = preferences.enabledLanguages
        if (langs.size <= 1) {
            keyboardView?.layout?.let { onGlobeLongPress(RectF(it.globeButtonBounds)) }
            return
        }
        val next = langs[(langs.indexOf(currentLanguage) + 1).mod(langs.size)]
        onLanguageSelected(next)
    }

    override fun onLanguageSelected(language: LanguageLayout) {
        if (isComposing()) resetComposition(commit = true)
        if (language != currentLanguage) languageBeforeDownload = currentLanguage
        currentLanguage = language
        ensureLanguagePacks(language)
        preferences.activeLanguage = currentLanguage
        dictionaryEngine.setLanguage(currentLanguage)
        updateSecondaryLanguages()
        updateKeyboardLayout()
    }

    override fun onCurrentInputMethodSubtypeChanged(newSubtype: InputMethodSubtype?) {
        super.onCurrentInputMethodSubtypeChanged(newSubtype)
        // Follow the subtype selected in the system input settings (e.g. German).
        val locale = newSubtype?.locale?.takeIf { it.isNotBlank() } ?: return
        val layout = LanguageLayout.fromLocale(locale)
        if (layout != currentLanguage) {
            val langs = preferences.enabledLanguages
            if (layout !in langs) preferences.enabledLanguages = langs + layout
            onLanguageSelected(layout)
        }
    }

    override fun onOneHandedModeChange(oneHandedMode: OneHandedMode) {
        this.oneHandedMode = oneHandedMode
        preferences.oneHandedMode = oneHandedMode
        updateKeyboardLayout()
    }

    override fun onEmojiPickerRequested() = showEmojiPicker()

    override fun onStickerPickerRequested() {
        // Open the emoji picker, then switch it to sticker mode immediately.
        showEmojiPicker()
        emojiPickerView?.showStickers()
    }

    override fun onAccentBar(items: List<String>?, selectedIndex: Int) {
        suggestionStripView?.showAccentBar(items, selectedIndex)
    }

    override fun accentIndexAt(screenX: Float): Int? = suggestionStripView?.accentIndexAtScreenX(screenX)

    /** Globe / emoji held: the iOS keyboard menu (SS: Keyboard Settings…, languages, Emoji…). */
    override fun onGlobeLongPress(anchor: RectF) {
        val kv = keyboardView ?: return
        openMenu?.dismiss()
        val menu = BMKContextMenu(this, currentTheme)
            .item(tr("Keyboard Settings…")) { openSettings() }
        for (lang in preferences.enabledLanguages) {
            menu.item(lang.localName, selected = lang == currentLanguage) { onLanguageSelected(lang) }
        }
        menu.item("Emoji") { showEmojiPicker() }
        if (preferences.translationEnabled) menu.item("Translate") { startTranslate() }
        if (preferences.dictationEnabled && !preferences.showMicKey) menu.item("Dictation") { startDictation() }
        menu.item("Clipboard") { showClipboardDrawer() }
        if (!isWideScreen()) menu.item(if (preferences.floatingKeyboard) "Dock Keyboard" else "Floating Keyboard") { toggleFloating() }
        menu.item(tr("Keyboard Feedback…")) {
            openUrl("https://github.com/BMCodz/BMKeyboard/issues")
        }
        if (!isWideScreen()) {
            menu.iconItem("ic_kb_left", oneHandedMode == OneHandedMode.LEFT_DOCKED, tr("Left-handed keyboard")) {
                onOneHandedModeChange(OneHandedMode.LEFT_DOCKED)
            }
            menu.iconItem("ic_kb_full", oneHandedMode == OneHandedMode.NORMAL, tr("Full keyboard")) {
                onOneHandedModeChange(OneHandedMode.NORMAL)
            }
            menu.iconItem("ic_kb_right", oneHandedMode == OneHandedMode.RIGHT_DOCKED, tr("Right-handed keyboard")) {
                onOneHandedModeChange(OneHandedMode.RIGHT_DOCKED)
            }
        }
        openMenu = menu
        menu.show(kv, anchor.left, anchor.top)
    }

    /** "⋯" on foldables / tablets: Split or Full keyboard (iPhone Duo style). */
    override fun onLayoutMenuRequested(anchor: RectF) {
        val kv = keyboardView ?: return
        openMenu?.dismiss()
        val split = preferences.splitKeyboard
        val d = resources.displayMetrics.density
        openMenu = BMKContextMenu(this, currentTheme)
            .item("Full", selected = !split) { preferences.splitKeyboard = false; updateKeyboardLayout() }
            .item("Split", selected = split) { preferences.splitKeyboard = true; updateKeyboardLayout() }
            .also { it.show(kv, anchor.centerX() - 90 * d, anchor.top, widthDp = 180) }
    }

    /** Two-finger trackpad selection: the fixed end and the moving end (absolute offsets). */
    private var selectAnchor = -1
    private var selectEnd = -1
    /** Drag Selected Text: the block being moved, or null. */
    private var dragText: String? = null

    private fun selectionNow(): Triple<Int, Int, Int>? {
        val ex = currentInputConnection?.getExtractedText(android.view.inputmethod.ExtractedTextRequest(), 0) ?: return null
        val len = ex.startOffset + (ex.text?.length ?: return null)
        return Triple(ex.startOffset + ex.selectionStart, ex.startOffset + ex.selectionEnd, len)
    }

    override fun onTrackpadSelecting(active: Boolean) {
        if (!active) { selectAnchor = -1; selectEnd = -1; return }
        dragText = null
        val (a, b, _) = selectionNow() ?: return
        selectAnchor = minOf(a, b); selectEnd = maxOf(a, b)
    }

    /** Where the dragged text started, to tidy the spaces it leaves behind. */
    private var dragFrom = -1

    /** Dropping moved words: one space where they were, a space on each side where they land (iOS). */
    private fun finishTextDrag() {
        val text = dragText ?: return
        val from = dragFrom
        dragText = null; dragFrom = -1
        if (from < 0) return
        val st = fieldState() ?: return
        val at = minOf(st.selStart, st.selEnd)
        if (at == from || at < 0 || at + text.length > st.text.length || st.text.substring(at, at + text.length) != text) return
        val edits = com.bmcodz.keyboard.service.MoveTidy.edits(st.text, at, text.length, from)
        if (edits.isEmpty()) return
        val ic = currentInputConnection ?: return
        var start = at
        ic.beginBatchEdit()
        for (e in edits) {
            ic.setSelection(e.pos, e.pos + e.delete)
            ic.commitText(e.insert, 1)
            if (e.pos < start || (e.pos == start && e.insert.isNotEmpty())) start += e.insert.length - e.delete
        }
        ic.setSelection(start, start + text.length)
        ic.endBatchEdit()
    }

    /** Moves the selected text by [steps] characters without touching the clipboard. */
    private fun dragSelection(steps: Int): Boolean {
        val text = dragText ?: return false
        val ic = currentInputConnection ?: return false
        val (a, b, len) = selectionNow() ?: return false
        val start = minOf(a, b)
        val target = (start + steps).coerceIn(0, len - text.length)
        if (target == start) return true
        ic.beginBatchEdit()
        ic.setSelection(start, start + text.length)
        ic.commitText("", 1)
        ic.setSelection(target, target)
        ic.commitText(text, 1)
        ic.setSelection(target, target + text.length)
        ic.endBatchEdit()
        audioHapticFeedback.performHapticFeedback(SoundType.STANDARD, preferences.hapticsEnabled, preferences.hapticsIntensity)
        return true
    }

    private val editHistory = EditHistory()
    private val historyTick = Runnable { recordHistory() }

    private fun fieldState(): EditHistory.State? {
        val req = android.view.inputmethod.ExtractedTextRequest().apply { hintMaxChars = 20_000 }
        val ex = currentInputConnection?.getExtractedText(req, 0) ?: return null
        if (ex.startOffset != 0 || ex.partialStartOffset > 0) return null
        val t = ex.text?.toString() ?: return null
        return EditHistory.State(t, ex.selectionStart, ex.selectionEnd)
    }

    private fun recordHistory() { fieldState()?.let { editHistory.observe(it) } }

    /**
     * Swipe Gestures: undo / redo one word, delete run or paste. Uses the keyboard's own
     * history of this field; falls back to the app's Ctrl+Z / Ctrl+Shift+Z.
     */
    fun undoRedo(redo: Boolean) {
        val ic = currentInputConnection ?: return
        if (isComposing()) resetComposition(commit = true)
        val target = if (redo) editHistory.redo() else editHistory.undo()
        val current = fieldState()
        if (target != null && current != null) {
            ic.beginBatchEdit()
            ic.setSelection(0, current.text.length)
            ic.commitText(target.text, 1)
            ic.setSelection(target.selStart, target.selEnd)
            ic.endBatchEdit()
            wordBuffer.clear()
            mainHandler.postDelayed({ reopenWordOrPredict(); refreshAutoCapitalization() }, 40)
            return
        }
        val meta = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON or
            (if (redo) KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON else 0)
        val now = android.os.SystemClock.uptimeMillis()
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_Z, 0, meta))
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_Z, 0, meta))
        wordBuffer.clear()
        mainHandler.postDelayed({ updateNextWordPredictions(); refreshAutoCapitalization() }, 40)
    }

    /**
     * After undo / redo the cursor can land right after a word: like backspacing into it,
     * the bar shows completions and fixes for that word; otherwise next-word predictions.
     */
    private fun reopenWordOrPredict() {
        val ic = currentInputConnection ?: return
        val before = try { ic.getTextBeforeCursor(40, 0)?.toString().orEmpty() } catch (_: Exception) { "" }
        val after = try { ic.getTextAfterCursor(1, 0)?.toString().orEmpty() } catch (_: Exception) { "" }
        val word = before.takeLastWhile { it.isLetter() || it == '\'' }
        if (word.isNotEmpty() && word.length <= 32 && (after.isEmpty() || !after[0].isLetter()) && !composerLanguage()) {
            currentWordTouches.clear()
            wordBuffer.clear(); wordBuffer.append(word)
            updateSuggestions()
        } else updateNextWordPredictions()
    }

    override fun onCursorMoved(deltaSteps: Int) {
        val ic = currentInputConnection ?: return
        if (dragSelection(deltaSteps)) return
        if (selectAnchor >= 0) {
            val len = selectionNow()?.third ?: return
            val end = (selectEnd + deltaSteps).coerceIn(0, len)
            if (end != selectEnd) {
                selectEnd = end
                ic.setSelection(minOf(selectAnchor, end), maxOf(selectAnchor, end))
                audioHapticFeedback.performHapticFeedback(SoundType.STANDARD, preferences.hapticsEnabled, preferences.hapticsIntensity)
            }
            return
        }
        val textBefore = ic.getTextBeforeCursor(1000, 0) ?: ""
        val textAfter = ic.getTextAfterCursor(1000, 0) ?: ""
        if (textBefore.isEmpty() && textAfter.isEmpty()) {
            // Apps that hide their text still understand arrow keys.
            val code = if (deltaSteps < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
            repeat(kotlin.math.abs(deltaSteps)) { sendDownUpKeyEvents(code) }
            return
        }
        val extracted = ic.getExtractedText(android.view.inputmethod.ExtractedTextRequest(), 0)
        val currentPos = extracted?.let { it.startOffset + it.selectionStart } ?: textBefore.length
        val minPos = currentPos - textBefore.length
        val target = (currentPos + deltaSteps).coerceIn(minPos, currentPos + textAfter.length)
        if (target != currentPos) {
            ic.setSelection(target, target)
            if (keyboardView?.isTrackpadMode == true) mainHandler.post { updateLoupe() }
            audioHapticFeedback.performHapticFeedback(SoundType.STANDARD, preferences.hapticsEnabled, preferences.hapticsIntensity)
        }
    }

    override fun onCursorMovedVertical(lines: Int) {
        val code = if (lines < 0) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN
        repeat(kotlin.math.abs(lines)) { sendDownUpKeyEvents(code) }
        mainHandler.postDelayed({ if (keyboardView?.isTrackpadMode == true) updateLoupe() }, 30)
        audioHapticFeedback.performHapticFeedback(SoundType.STANDARD, preferences.hapticsEnabled, preferences.hapticsIntensity)
    }

    /** Last caret position reported by the app (screen px): x, line top, line bottom. */
    private var caretOnScreen: FloatArray? = null
    private val caretBuf = FloatArray(2)

    /**
     * Refreshes the cursor loupe. When the app reports where its caret is, the loupe
     * floats right above it (iOS); otherwise it shows in the prediction bar.
     */
    private fun updateLoupe() {
        val ic = currentInputConnection
        val before = ic?.getTextBeforeCursor(24, 0)?.toString().orEmpty()
        val after = ic?.getTextAfterCursor(24, 0)?.toString().orEmpty()
        val caret = caretOnScreen
        val overlay = keyPopupOverlayView
        if (caret != null && overlay != null && overlay.isAttachedToWindow) {
            overlay.getLocationOnScreen(locationBuf)
            val top = caret[1] - locationBuf[1]
            // Only when the caret is above the keyboard (inside our full-height window).
            if (top >= 0f && top < (rootLayout?.top ?: 0)) {
                overlay.showCursorLoupe(caret[0] - locationBuf[0], top, caret[2] - caret[1], before, after)
                suggestionStripView?.showLoupe(null)
                return
            }
        }
        overlay?.hideCursorLoupe()
        suggestionStripView?.showLoupe(before, after)
    }

    override fun onUpdateCursorAnchorInfo(info: android.view.inputmethod.CursorAnchorInfo) {
        super.onUpdateCursorAnchorInfo(info)
        val x = info.insertionMarkerHorizontal
        if (x.isNaN()) { caretOnScreen = null; return }
        // Local → screen coordinates with the app's matrix.
        val m = info.matrix
        caretBuf[0] = x; caretBuf[1] = info.insertionMarkerTop
        m.mapPoints(caretBuf)
        val sx = caretBuf[0]; val sTop = caretBuf[1]
        caretBuf[0] = x; caretBuf[1] = info.insertionMarkerBottom
        m.mapPoints(caretBuf)
        caretOnScreen = floatArrayOf(sx, sTop, caretBuf[1])
        if (keyboardView?.isTrackpadMode == true) updateLoupe()
    }

    /** Ask the app to report its caret position while the trackpad is on (and only then). */
    private fun monitorCursor(on: Boolean) {
        val ic = currentInputConnection ?: return
        try {
            ic.requestCursorUpdates(
                if (on) android.view.inputmethod.InputConnection.CURSOR_UPDATE_IMMEDIATE or
                    android.view.inputmethod.InputConnection.CURSOR_UPDATE_MONITOR else 0
            )
        } catch (_: Exception) {}
        if (!on) caretOnScreen = null
    }

    override fun onTrackpadStateChanged(active: Boolean) {
        monitorCursor(active)
        selectAnchor = -1; selectEnd = -1
        if (!active) finishTextDrag()
        dragText = if (active && preferences.dragSelectedText) currentInputConnection?.getSelectedText(0)?.toString()?.takeIf { it.isNotEmpty() } else null
        dragFrom = if (dragText != null) selectionNow()?.let { minOf(it.first, it.second) } ?: -1 else -1
        if (active) updateLoupe() else { suggestionStripView?.showLoupe(null); keyPopupOverlayView?.hideCursorLoupe() }
        if (!active) {
            wordBuffer.clear()
            currentWordTouches.clear()
            updateNextWordPredictions()
            refreshAutoCapitalization()
        }
    }

    /** Word inserted by the last swipe, so tapping an alternative in the bar swaps it. */
    private var lastGlideWord: String? = null

    override fun onGlideTypingCompleted(candidates: List<String>) {
        if (candidates.isEmpty()) return
        if (translateActive) {
            val p = translatePanel ?: return
            p.append((if (p.sourceText.isNotEmpty() && !p.sourceText.endsWith(" ")) " " else "") + candidates.first() + " ")
            retranslate()
            return
        }
        val ic = currentInputConnection ?: return
        if (currentMode == KeyboardMode.NUMERIC || currentMode == KeyboardMode.SYMBOL) {
            ic.commitText(candidates.first(), 1)
            return
        }
        fun cased(w: String) = when (currentMode) {
            KeyboardMode.CAPS_LOCK -> w.uppercase()
            KeyboardMode.UPPERCASE -> w.replaceFirstChar { it.uppercaseChar() }
            else -> if (w == "i" || w.startsWith("i'")) w.replaceFirstChar { it.uppercaseChar() } else w
        }
        val words = candidates.map { cased(it) }
        // A swiped word gets a space before it if it would otherwise touch the previous word.
        val before = ic.getTextBeforeCursor(1, 0)?.toString().orEmpty()
        val lead = if (before.isNotEmpty() && !before.last().isWhitespace() && before.last() !in "([{\"'“‘/@#") " " else ""
        val top = words.first()
        ic.commitText("$lead$top ", 1)
        lastGlideWord = "$top "
        val textBefore = ic.getTextBeforeCursor(100, 0)?.toString() ?: ""
        dictionaryEngine.onWordCommitted(top, previousWords = extractPreviousWords(textBefore).dropLast(1))
        wordBuffer.clear()
        currentWordTouches.clear()
        if (currentMode == KeyboardMode.UPPERCASE) { currentMode = KeyboardMode.LOWERCASE; updateKeyboardLayout() }
        // iOS shows the other guesses so a wrong swipe is one tap to fix.
        val alts = words.drop(1)
        if (alts.isNotEmpty() && preferences.predictiveTextEnabled) {
            suggestionStripView?.setSuggestions(com.bmcodz.keyboard.dictionary.AutocorrectResult(
                centerCandidate = alts.getOrNull(0) ?: "", leftCandidate = top, rightCandidate = alts.getOrNull(1) ?: "",
                isExactMatch = true, rawTypedWord = ""
            ))
        } else {
            updateNextWordPredictions()
        }
    }

    override fun getGlideDecoder() = dictionaryEngine.glideDecoder()

    override fun getGlideContext(): ((String) -> Long)? {
        val textBefore = currentInputConnection?.getTextBeforeCursor(100, 0)?.toString() ?: return null
        if (textBefore.isNotEmpty() && !textBefore.last().isWhitespace()) return null
        return dictionaryEngine.glideContext(extractPreviousWords(textBefore).lastOrNull())
    }

    override fun getDictionaryTrie(): Trie? {
        return dictionaryEngine.getTrie(currentLanguage)
    }

    /** iOS-style wrong-word fixes from context once a word ends ("your welcome" → "you're welcome"). */
    private fun applyContextFix() {
        if (!preferences.autocorrectEnabled || currentLanguage != LanguageLayout.QWERTY) return
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(60, 0)?.toString() ?: return
        val (n, repl) = com.bmcodz.keyboard.dictionary.ContextFixes.fix(before) ?: return
        ic.beginBatchEdit(); ic.deleteSurroundingText(n, 0); ic.commitText(repl, 1); ic.endBatchEdit()
    }

    // Drag left from ⌫ to delete whole words.
    private var swipeAnchor = -1
    private var swipeLen = 0

    override fun onDeleteSwipe(words: Int) {
        val ic = currentInputConnection ?: return
        if (swipeAnchor < 0) {
            if (isComposing()) resetComposition(commit = true)
            val et = ic.getExtractedText(android.view.inputmethod.ExtractedTextRequest(), 0)
            swipeAnchor = if (et != null) et.startOffset + et.selectionEnd else -1
            if (swipeAnchor < 0) return
        }
        swipeLen = wordsBackLength(fullTextBeforeAnchor(ic), words)
        ic.setSelection(swipeAnchor - swipeLen, swipeAnchor)
    }

    override fun onDeleteSwipeEnd(delete: Boolean) {
        val ic = currentInputConnection
        if (ic != null && swipeAnchor >= 0) {
            if (delete && swipeLen > 0) { ic.setSelection(swipeAnchor - swipeLen, swipeAnchor); ic.commitText("", 1) }
            else ic.setSelection(swipeAnchor, swipeAnchor)
        }
        swipeAnchor = -1; swipeLen = 0
        wordBuffer.clear(); currentWordTouches.clear()
        updateNextWordPredictions()
        refreshAutoCapitalization()
    }

    private fun fullTextBeforeAnchor(ic: android.view.inputmethod.InputConnection): String {
        val et = ic.getExtractedText(android.view.inputmethod.ExtractedTextRequest().apply { hintMaxChars = 4000 }, 0) ?: return ""
        val end = (swipeAnchor - et.startOffset).coerceIn(0, et.text.length)
        return et.text.substring(0, end)
    }

    /** Length of the last [words] words (with the spaces before each) at the end of [before]. */
    private fun wordsBackLength(before: String, words: Int): Int {
        var i = before.length
        repeat(words) {
            while (i > 0 && before[i - 1].isWhitespace()) i--
            if (i > 0 && !before[i - 1].isLetterOrDigit()) { while (i > 0 && !before[i - 1].isLetterOrDigit() && !before[i - 1].isWhitespace()) i-- }
            else while (i > 0 && (before[i - 1].isLetterOrDigit() || before[i - 1] == '\'')) i--
        }
        return before.length - i
    }

    /** Set by the space bar, cleared by any other key (double-space period needs two in a row). */
    private var lastKeyWasSpace = false

    /**
     * Autocorrects the word being typed when it ends: on space, on punctuation (". , ! ? ; :")
     * and on return, like iOS. Commits the fix followed by [separator] and returns true when
     * it changed something (the caller then doesn't type the separator itself).
     */
    /** Letter positions the current word was typed on (the 123 page may be showing now). */
    private var letterKeyMatrix: Map<Char, com.bmcodz.keyboard.dictionary.KeyCenter>? = null

    private fun wordKeyMatrix(): Map<Char, com.bmcodz.keyboard.dictionary.KeyCenter>? {
        val l = keyboardView?.layout
        val letters = l != null && (l.mode == KeyboardMode.LOWERCASE || l.mode == KeyboardMode.UPPERCASE || l.mode == KeyboardMode.CAPS_LOCK)
        if (letters) letterKeyMatrix = l!!.keyMatrix
        return letterKeyMatrix ?: if (letters) l!!.keyMatrix else null
    }

    /** The last space typed came straight after a word (so a second one makes a period). */
    private var spaceFollowedWord = false

    /**
     * The shortcut the last expansion replaced, and when: the first Backspace after it puts the
     * shortcut back and takes the whole phrase away, the way iOS does (v7.35).
     */
    private data class ShortcutUndo(val typed: String, val phrase: String, val at: Long)
    private var shortcutUndo: ShortcutUndo? = null

    /**
     * The shortcut the user just put back with Backspace: the space after that revert must leave the
     * word as typed instead of expanding it again, because by then they want the word itself. It is
     * one occurrence only — cleared the moment that word ends (v7.36).
     */
    private var suppressedShortcut: String? = null
    private var suppressedAt = 0L

    private fun autocorrectPendingWord(separator: String): Boolean {
        val ic = currentInputConnection ?: return false
        if (wordBuffer.isEmpty()) return false
        val textBefore = ic.getTextBeforeCursor(100, 0)?.toString() ?: ""
        val previousWords = extractPreviousWords(textBefore)
        val typed = wordBuffer.toString()
        if (!textBefore.endsWith(typed)) return false
        // A word the user just reverted stays as typed: no expansion, and the record is done.
        val suppressed = suppressedShortcut
        if (suppressed != null) {
            suppressedShortcut = null
            if (typed.trim().lowercase() == suppressed) return false
        }
        val result = dictionaryEngine.getSuggestions(
            rawInput = typed,
            previousWords = previousWords,
            autocorrectEnabled = preferences.autocorrectEnabled,
            touchPoints = currentWordTouches.takeIf { it.size == wordBuffer.length },
            keyMatrix = wordKeyMatrix()
        )
        // A shortcut expands even with autocorrect switched off: the user asked for that exact
        // word, so it is not a guess about their typing (v7.35).
        val shortcut = result.shortcutReplacement
        if (shortcut == null && !preferences.autocorrectEnabled) return false
        if (result.centerCandidate.isEmpty() || result.centerCandidate == typed) return false
        if (shortcut == null && !result.isAutocorrectCandidate) return false
        // A corrected word at the start of a sentence gets its capital like the layout would give it.
        val replacement = if (isAtSentenceStart(textBefore.dropLast(typed.length)) && autoCapEligibleField)
            result.centerCandidate.replaceFirstChar { if (it == 'ß') 'ẞ' else it.uppercaseChar() }
        else result.centerCandidate
        // Two-word places: "new york" → "New York", "san francisco" → "San Francisco".
        val prevWord = previousWords.lastOrNull()
        val before = textBefore.dropLast(typed.length)
        val fixPrev = replacement.first().isUpperCase() && dictionaryEngine.properForm(typed) != null &&
            prevWord != null && prevWord.lowercase() in PLACE_PREFIXES && prevWord == prevWord.lowercase() && before.endsWith("$prevWord ")
        ic.beginBatchEdit()
        if (fixPrev) {
            ic.deleteSurroundingText(typed.length + prevWord!!.length + 1, 0)
            ic.commitText(prevWord.replaceFirstChar { it.uppercaseChar() } + " " + replacement + separator, 1)
        } else {
            ic.deleteSurroundingText(typed.length, 0)
            ic.commitText(replacement + separator, 1)
        }
        ic.endBatchEdit()
        applyContextFix()
        if (shortcut != null) {
            // Remembered here rather than in the autocorrect undo: that one also marks the word as
            // "never correct this", which a shortcut must not be.
            shortcutUndo = ShortcutUndo(typed, replacement, System.currentTimeMillis())
        } else {
            shortcutUndo = null
            dictionaryEngine.undoManager.recordReplacement(typed, replacement)
            dictionaryEngine.onWordCommitted(replacement, previousWords = previousWords)
            learnFromEdit(replacement)
        }
        wordBuffer.clear()
        currentWordTouches.clear()
        updateNextWordPredictions()
        refreshAutoCapitalization()
        return true
    }

    private fun commitCandidate(candidate: String) {
        val ic = currentInputConnection ?: return
        if (composeSelect(candidate)) return
        // An emoji picked from the prediction bar counts as used too.
        if (candidate.isNotEmpty() && candidate.codePoints().allMatch { Character.getType(it) == Character.OTHER_SYMBOL.toInt() || it == 0xFE0F || it == 0x200D || Character.getType(it) == Character.NON_SPACING_MARK.toInt() || it in 0x1F3FB..0x1F3FF })
            if (!isIncognito() && !fieldIsPassword) preferences.recordEmojiUse(candidate)
        cursorWordFix?.let { (before, after) ->
            // Replace the word the cursor is in.
            cursorWordFix = null
            ic.beginBatchEdit()
            ic.deleteSurroundingText(before, after)
            ic.commitText(candidate, 1)
            ic.endBatchEdit()
            dictionaryEngine.onWordCommitted(candidate)
            updateNextWordPredictions()
            return
        }
        val glided = lastGlideWord
        lastGlideWord = null
        if (glided != null && wordBuffer.isEmpty() &&
            ic.getTextBeforeCursor(glided.length, 0)?.toString() == glided
        ) {
            // Swap the swiped word for the alternative the user picked.
            if (candidate == glided.trim()) { updateNextWordPredictions(); return }
            ic.deleteSurroundingText(glided.length, 0)
            ic.commitText("$candidate ", 1)
            updateNextWordPredictions()
            return
        }
        // Tapping exactly what you typed (the quoted word in the bar) means "it's a word".
        if (fieldIsPassword) {
            // Nothing learned from a password field.
        } else if (wordBuffer.isNotEmpty() && candidate == wordBuffer.toString()) dictionaryEngine.learnWordNow(candidate)
        // Picking a fix for a non-word: remember it, so that typo is fixed by itself next time.
        else if (wordBuffer.isNotEmpty() && !dictionaryEngine.isKnownWord(wordBuffer.toString()) && candidate.all { it.isLetter() || it == '\'' })
            dictionaryEngine.learnFix(wordBuffer.toString(), candidate)
        learnFromEdit(candidate)
        if (wordBuffer.isNotEmpty()) {
            ic.deleteSurroundingText(wordBuffer.length, 0)
        }
        ic.commitText(candidate + " ", 1)
        val textBefore = ic.getTextBeforeCursor(100, 0)?.toString() ?: ""
        val previousWords = extractPreviousWords(textBefore)
        dictionaryEngine.onWordCommitted(candidate, previousWords = previousWords.dropLast(1))
        wordBuffer.clear()
        currentWordTouches.clear()
        updateNextWordPredictions()
    }

    private fun updateSuggestions() {
        updateSuggestionsNow()
        refreshDictionaryNotice()
    }

    /**
     * When the language has no words at all (no pack on the phone and no list he imported), the
     * strip says so once instead of sitting silent, which is what made the keyboard feel broken
     * (v7.44).
     */
    private fun refreshDictionaryNotice() {
        val strip = suggestionStripView ?: return
        if (strip.hasSuggestions()) { strip.showNotice(null); return }
        val lang = currentLanguage
        if (dictionaryEngine.hasDictionary(lang)) {
            // Reading is not the same as missing, and the two must never look alike (v7.50).
            // English is bundled, so it never says "loading": its bar is empty for a moment at
            // most, and a notice there would be noise.
            if (!dictionaryEngine.isLoading(lang) || dictionaryEngine.isUsable || isBundledDictionary(lang)) {
                strip.showNotice(null)
            } else {
                strip.showNotice(tr("Loading {0} dictionary…").replace("{0}", lang.localName))
            }
            return
        }
        strip.showNotice(tr("Download the {0} dictionary").replace("{0}", lang.localName))
    }

    /** True when a language's word list ships in the APK rather than downloading. */
    private fun isBundledDictionary(lang: LanguageLayout): Boolean {
        val file = com.bmcodz.keyboard.dictionary.DictionaryEngine.wordListFor(lang) ?: return true
        return !com.bmcodz.keyboard.settings.Packs.isPack(this, "dictionaries/$file")
    }

    private fun updateSuggestionsNow() {
        // A password field gets no strip: what would show there was learned from everything
        // else the user has typed (v7.6).
        if (fieldIsPassword) { suggestionStripView?.clearSuggestions(); return }
        if (!preferences.predictiveTextEnabled || wordBuffer.isEmpty()) {
            updateNextWordPredictions()
            return
        }
        val ic = currentInputConnection ?: return
        val textBefore = ic.getTextBeforeCursor(100, 0)?.toString() ?: ""
        val previousWords = extractPreviousWords(textBefore)
        val keyMatrix = wordKeyMatrix()
        val result = dictionaryEngine.getSuggestions(
            rawInput = wordBuffer.toString(),
            previousWords = previousWords,
            autocorrectEnabled = preferences.autocorrectEnabled,
            touchPoints = currentWordTouches.takeIf { it.size == wordBuffer.length },
            keyMatrix = keyMatrix
        )
        suggestionStripView?.setSuggestions(result)
        // What the keyboard was asked and what it answered, for the diagnostics page (v7.49).
        com.bmcodz.keyboard.settings.KeyboardStatus.noteSuggestion(
            word = wordBuffer.toString(),
            candidates = listOf(result.leftCandidate, result.centerCandidate, result.rightCandidate).count { it.isNotBlank() },
            shortcut = result.shortcutReplacement,
            center = result.centerCandidate,
        )
        writeStatusSnapshot()
    }

    /**
     * Leaves a tiny snapshot of this process for the Settings process, which cannot see this
     * engine at all when the two run apart. Best-effort, throttled, and never on a crash path.
     */
    private fun writeStatusSnapshot(force: Boolean = false) {
        try {
            val now = android.os.SystemClock.elapsedRealtime()
            if (!force && now - lastStatusWrite < 2000L) return
            lastStatusWrite = now
            val lang = currentLanguage
            val report = dictionaryEngine.loadReport(lang)
            val sb = StringBuilder()
            sb.appendLine("BM Keyboard (keyboard process)")
            sb.appendLine("time: " + com.bmcodz.keyboard.settings.KeyboardStatus.stamp())
            sb.appendLine("language: " + lang.name + " (" + lang.localeCode + ")")
            sb.appendLine("engine ready: " + dictionaryEngine.isReady + "   usable: " + dictionaryEngine.isUsable +
                "   loading: " + dictionaryEngine.isLoading(lang))
            if (report == null) sb.appendLine("last load: not recorded")
            else sb.appendLine("last load: lexicon=" + report.lexiconSize +
                "  next words=" + (if (report.nextWordsLoaded) "loaded" else "EMPTY") +
                "  imported as dictionary=" + report.importedAsDictionary +
                "  pack on disk=" + report.packOnDisk + " (" + report.packBytes + " bytes)")
            sb.appendLine("failure: " + (report?.failure ?: "none"))
            sb.appendLine("typing: autocorrect=" + preferences.autocorrectEnabled +
                "  predictive=" + preferences.predictiveTextEnabled +
                "  autoCap=" + preferences.autoCapitalizationEnabled +
                "  spellCheck=" + preferences.spellCheckEnabled)
            sb.appendLine("gestures: glide=" + preferences.gestureTypingEnabled +
                "  trail=" + preferences.showGlideTrail +
                "  doubleSpace=" + preferences.doubleSpacePeriodEnabled +
                "  spaceTrackpad=" + preferences.spacebarTrackpadEnabled)
            sb.appendLine("recent suggestions:")
            for (line in com.bmcodz.keyboard.settings.KeyboardStatus.suggestions()) sb.appendLine("  " + line)
            com.bmcodz.keyboard.settings.KeyboardStatus.writeIme(this, sb.toString())
        } catch (_: Throwable) {
            // A status file is never worth a crash while someone is typing.
        }
    }

    private fun updateNextWordPredictions() {
        updateNextWordPredictionsNow()
        refreshDictionaryNotice()
    }

    private fun updateNextWordPredictionsNow() {
        if (fieldIsPassword) { suggestionStripView?.clearSuggestions(); return }
        if (!preferences.predictiveTextEnabled) {
            suggestionStripView?.clearSuggestions()
            return
        }
        val ic = currentInputConnection ?: return
        val textBefore = ic.getTextBeforeCursor(100, 0)?.toString() ?: ""
        // Mid-word (cursor right after letters) there is nothing to predict yet.
        if (textBefore.isNotEmpty() && (textBefore.last().isLetterOrDigit())) {
            suggestionStripView?.clearSuggestions()
            return
        }
        val previousWords = extractPreviousWords(textBefore)
        val nextResult = dictionaryEngine.getSuggestions(
            rawInput = "",
            previousWords = previousWords,
            autocorrectEnabled = preferences.autocorrectEnabled
        )
        suggestionStripView?.setSuggestions(nextResult)
    }

    /**
     * Context words for prediction: the words of the current sentence before the cursor,
     * without the word being typed (that one is what we are predicting). Works for
     * accented letters (é, ñ, ü …) too.
     */
    private fun extractPreviousWords(text: String): List<String> {
        var t = text
        val typing = wordBuffer.toString()
        if (typing.isNotEmpty() && t.endsWith(typing)) t = t.dropLast(typing.length)
        val sentenceStart = t.indexOfLast { it == '.' || it == '!' || it == '?' || it == '\n' }
        if (sentenceStart >= 0) t = t.substring(sentenceStart + 1)
        return t.split(WORD_SPLIT).filter { it.isNotBlank() }.takeLast(4)
    }

    companion object {
        /** Punctuation that takes the place of a space typed just before it ("word ." → "word."). */
        const val SPACE_HUGGING_PUNCT = ".,!?"

        /** Gesture navigation (swipe bar) rather than the three navigation buttons. */
        @JvmStatic var gestureNavigationForTest: Boolean? = null

        fun usesGestureNavigation(context: Context): Boolean {
            gestureNavigationForTest?.let { return it }
            return try {
                android.provider.Settings.Secure.getInt(context.contentResolver, "navigation_mode", -1) == 2 ||
                    // Xiaomi / HyperOS full-screen gestures
                    android.provider.Settings.Global.getInt(context.contentResolver, "force_fsg_nav_bar", 0) == 1
            } catch (_: Exception) { false }
        }

        /** The keyboard while it runs (Settings shows its blur status). */
        @Volatile var running: java.lang.ref.WeakReference<BMKInputMethodService>? = null
            private set

        private val JA_PARTICLES = setOf("は", "を", "が", "に", "で", "と", "も", "の", "へ", "や", "か", "ね", "よ", "から", "まで", "より", "けど", "です", "ます")
        private val PLACE_PREFIXES = setOf("new", "san", "los", "las", "el", "hong", "saint", "st", "north", "south", "east", "west",
            "united", "sri", "costa", "puerto", "rio", "buenos", "abu", "kuala", "cape", "great", "santa", "le", "la", "de")

        /** The window may exceed the keyboard by the navigation bar, not by a screenful. */
        /** Lowest panel opacity with blur on (in case the phone doesn't really blur). */
        const val MIN_BLUR_ALPHA = 0x9E

        /** Panel opacity without blur (see [frostedAlpha]). */
        fun frostedAlpha(transparency: Float): Int {
            // Never so clear that sharp text behind reads through (that looks broken, not
            // like glass): 0% → opaque, default 45% → ~87%, 100% → ~58%.
            val t = transparency.coerceIn(0f, 1f)
            return (255 * (1f - 0.42f * t * kotlin.math.sqrt(t))).toInt().coerceIn(0x94, 0xFF)
        }

        fun blurFitsWindow(windowHeight: Int, keyboardHeight: Int, density: Float): Boolean =
            windowHeight - keyboardHeight <= (72 * density).toInt()
        private val WORD_SPLIT = Regex("[^\\p{L}\\p{M}'0-9]+")
    }

    // ---------------------------------------------------------------- helpers

    /** Text of the sentence being typed (for inline translation). */
    // ---------------------------------------------------------------- Korean / Japanese / Chinese input

    private val hangul = com.bmcodz.keyboard.ime.HangulComposer()
    /** Japanese: romaji (and leftover kana) being typed; Chinese: pinyin letters. */
    private val reading = StringBuilder()
    private var cjkCandidates: List<com.bmcodz.keyboard.ime.CjkConverter.Candidate> = emptyList()
    @Volatile private var jaDict: com.bmcodz.keyboard.ime.CjkConverter? = null
    @Volatile private var zhDict: com.bmcodz.keyboard.ime.CjkConverter? = null

    private fun composerLanguage() = currentLanguage == LanguageLayout.KOREAN || currentLanguage == LanguageLayout.JAPANESE ||
        currentLanguage == LanguageLayout.CHINESE_PINYIN

    fun isComposing() = !hangul.isEmpty || reading.isNotEmpty()

    private fun cjkDict(): com.bmcodz.keyboard.ime.CjkConverter? {
        val ja = currentLanguage == LanguageLayout.JAPANESE
        (if (ja) jaDict else zhDict)?.let { return it }
        val path = if (ja) "dictionaries/ja_kana.txt" else "dictionaries/zh_pinyin.txt"
        return try {
            val input = com.bmcodz.keyboard.settings.Packs.open(this, path)
            if (input == null) {
                // Not downloaded yet (tiny APK): fetch it; candidates show once it's here.
                com.bmcodz.keyboard.settings.Packs.download(this, path)
                return null
            }
            input.use { com.bmcodz.keyboard.ime.CjkConverter.load(it) }.also { if (ja) jaDict = it else zhDict = it }
        } catch (_: Exception) { null }
    }

    /** What the user sees in the text field for the Japanese / Chinese reading. */
    private fun readingDisplay(): String =
        if (currentLanguage == LanguageLayout.JAPANESE) com.bmcodz.keyboard.ime.KanaConverter.toHiragana(reading.toString()) else reading.toString()

    private fun showComposition() {
        val ic = currentInputConnection ?: return
        if (currentLanguage == LanguageLayout.KOREAN) { ic.setComposingText(hangul.composing, 1); return }
        ic.setComposingText(readingDisplay(), 1)
        // Candidates: dictionary words, then the kana / katakana themselves (Japanese).
        val key = if (currentLanguage == LanguageLayout.JAPANESE) com.bmcodz.keyboard.ime.KanaConverter.toHiragana(reading.toString(), finish = true)
            else reading.toString().lowercase()
        val words = ArrayList(cjkDict()?.candidates(key) ?: emptyList())
        if (currentLanguage == LanguageLayout.JAPANESE && key.isNotEmpty()) {
            val kana = com.bmcodz.keyboard.ime.CjkConverter.Candidate(key, key.length)
            // Particles and single kana stay kana first ("は", "を", "が" …).
            if (key.length == 1 || key in JA_PARTICLES) words.add(0, kana) else words += kana
            words += com.bmcodz.keyboard.ime.CjkConverter.Candidate(com.bmcodz.keyboard.ime.KanaConverter.toKatakana(key), key.length)
        }
        cjkCandidates = words.distinctBy { it.text }
        val c = cjkCandidates.map { it.text }
        suggestionStripView?.setSuggestions(com.bmcodz.keyboard.dictionary.AutocorrectResult(
            centerCandidate = c.getOrNull(0) ?: "", leftCandidate = c.getOrNull(1) ?: "", rightCandidate = c.getOrNull(2) ?: "",
            isExactMatch = true, rawTypedWord = ""))
    }

    /** Tests: the conversion candidates on offer. */
    fun compositionCandidatesForTest(): List<String> = cjkCandidates.map { it.text }

    private fun composeText(text: String): Boolean {
        if (!composerLanguage() || text.length != 1) { if (isComposing()) resetComposition(commit = true); return false }
        val c = text[0]
        val ic = currentInputConnection ?: return false
        if (currentLanguage == LanguageLayout.KOREAN) {
            if (!hangul.handles(c)) { resetComposition(commit = true); return false }
            val done = hangul.input(c)
            ic.beginBatchEdit()
            if (done.isNotEmpty()) ic.commitText(done, 1)
            ic.setComposingText(hangul.composing, 1)
            ic.endBatchEdit()
        } else {
            val letter = c.isLetter() && c.lowercaseChar() in 'a'..'z' || (c == '-' && currentLanguage == LanguageLayout.JAPANESE && reading.isNotEmpty()) ||
                (c == '\'' && reading.isNotEmpty())
            if (!letter) { resetComposition(commit = true); return false }
            reading.append(c.lowercaseChar())
            showComposition()
        }
        if (currentMode == KeyboardMode.UPPERCASE) { currentMode = KeyboardMode.LOWERCASE; updateKeyboardLayout() }
        return true
    }

    private fun composeDelete(): Boolean {
        if (!isComposing()) return false
        val ic = currentInputConnection ?: return false
        if (currentLanguage == LanguageLayout.KOREAN) {
            hangul.backspace()
            ic.setComposingText(hangul.composing, 1)
            if (hangul.isEmpty) ic.finishComposingText()
        } else {
            reading.setLength(reading.length - 1)
            if (reading.isEmpty()) { ic.setComposingText("", 1); ic.finishComposingText(); cjkCandidates = emptyList(); updateNextWordPredictions() }
            else showComposition()
        }
        return true
    }

    /** Space: Japanese / Chinese convert to the first candidate; Korean finishes the syllable. Return: keep the reading. */
    private fun composeEnd(space: Boolean): Boolean {
        if (!isComposing()) return false
        val ic = currentInputConnection ?: return false
        if (currentLanguage == LanguageLayout.KOREAN) {
            ic.commitText(hangul.flush() + if (space) " " else "", 1)
            return space
        }
        if (space && cjkCandidates.isNotEmpty()) { composeSelect(cjkCandidates.first().text); return true }
        resetComposition(commit = true)
        return space.also { if (it) ic.commitText(" ", 1) }
    }

    /** A candidate was picked: commit it and keep converting what's left of the reading. */
    private fun composeSelect(word: String): Boolean {
        if (reading.isEmpty()) return false
        val ic = currentInputConnection ?: return false
        val cand = cjkCandidates.firstOrNull { it.text == word } ?: return false
        val ja = currentLanguage == LanguageLayout.JAPANESE
        val fullKey = if (ja) com.bmcodz.keyboard.ime.KanaConverter.toHiragana(reading.toString(), finish = true) else reading.toString()
        val rest = fullKey.drop(cand.consumes)
        ic.commitText(word, 1)
        reading.setLength(0); reading.append(rest)
        if (reading.isNotEmpty()) showComposition() else { cjkCandidates = emptyList(); suggestionStripView?.clearSuggestions() }
        return true
    }

    private fun resetComposition(commit: Boolean) {
        val ic = currentInputConnection
        if (currentLanguage == LanguageLayout.KOREAN || !hangul.isEmpty) {
            val t = hangul.flush(); if (commit && t.isNotEmpty()) ic?.commitText(t, 1)
        }
        if (reading.isNotEmpty()) {
            val t = if (currentLanguage == LanguageLayout.JAPANESE) com.bmcodz.keyboard.ime.KanaConverter.toHiragana(reading.toString(), finish = true) else reading.toString()
            reading.setLength(0)
            if (commit) ic?.commitText(t, 1) else ic?.setComposingText("", 1)
        }
        ic?.finishComposingText()
        cjkCandidates = emptyList()
    }

    // ---------------------------------------------------------------- Translate

    /** On-device translation (ML Kit); tests swap in a fake. */
    var translator: com.bmcodz.keyboard.translate.KeyboardTranslator = com.bmcodz.keyboard.translate.MlKitTranslator()
    private var translatePanel: com.bmcodz.keyboard.view.TranslatePanelView? = null
    /** Translate takes up to this much pasted text at once. */
    private val TRANSLATE_MAX_CHARS = 5000
    private var translateActive = false
    private var translateFrom = "en"
    private var translateTo = "es"
    /** Sticker import (v7.10): the sheet above the keys, and the one import running in it. */
    private var stickerImportView: StickerImportView? = null
    private var stickerImportJob: kotlinx.coroutines.Job? = null
    private val stickerImportScope =
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)

    private val translateScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)
    private var translateJob: kotlinx.coroutines.Job? = null
    private var translateReady = false

    fun isTranslateActive() = translateActive

    /** Tests: the dictionary for the active language has loaded. */
    fun dictionaryReadyForTest() = dictionaryEngine.isReady
    fun panelImageForTest(): android.graphics.Bitmap? = panelDrawable?.image

    /** Tests: tap a word in the prediction bar. */
    fun tapSuggestionForTest(word: String) = commitCandidate(word)
    fun translatePanelForTest() = translatePanel
    fun emojiPickerForTest() = emojiPickerView

    private var languageOverlay: com.bmcodz.keyboard.view.LanguageDownloadOverlay? = null
    /** The language to go back to if a download fails. */
    private var languageBeforeDownload: LanguageLayout? = null

    private fun sizeLanguageOverlay(panel: View) {
        val o = languageOverlay ?: return
        val lp = o.layoutParams as FrameLayout.LayoutParams
        if (lp.height != panel.height || o.translationY != panel.translationY) {
            lp.height = panel.height; o.layoutParams = lp
            o.translationX = panel.translationX; o.translationY = panel.translationY
        }
    }

    /**
     * Tiny APK: a language's word list and predictions download when the user switches to
     * it (not before). Until they're here the keyboard is covered by "Downloading…" and
     * can't be typed on or closed with Back; a failed download offers Try Again or the
     * previous language.
     */
    fun ensureLanguagePacks(language: LanguageLayout, userAsked: Boolean = false) {
        val missing = com.bmcodz.keyboard.dictionary.DictionaryEngine.packsFor(language)
            .filter { com.bmcodz.keyboard.settings.Packs.isPack(this, it) && !com.bmcodz.keyboard.settings.Packs.isAvailable(this, it) }
        val o = languageOverlay ?: return
        if (missing.isEmpty()) { if (o.isShowing) o.hide(); return }
        rootLayout?.let { sizeLanguageOverlay(it) }
        o.applyTheme(currentTheme)
        val mb = missing.sumOf { com.bmcodz.keyboard.settings.Packs.sizeMb(this, it) }
        // Nobody asked for this download: don't spend mobile data on it. The card offers it,
        // so a tap is the consent (v7.6).
        if (!userAsked && !com.bmcodz.keyboard.settings.Packs.unmetered(this)) {
            o.showNeedsWifi(language.shortName, mb, languageBeforeDownload?.shortName)
            return
        }
        o.showDownloading(language.shortName, mb)
        var left = missing.size
        var ok = true
        for (p in missing) com.bmcodz.keyboard.settings.Packs.download(this, p) { done ->
            if (!done) ok = false
            if (--left > 0) return@download
            if (language != currentLanguage) return@download
            if (ok) {
                o.hide()
                languageBeforeDownload = null
                jaDict = null; zhDict = null
                dictionaryEngine.reloadLanguage(language)
                updateKeyboardLayout()
            } else o.showFailed(language.shortName, languageBeforeDownload?.shortName)
        }
    }

    /** Tests: the download card. */
    fun languageOverlayForTest() = languageOverlay

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // While a language downloads, Back doesn't close the keyboard (it would come back half-loaded).
        if (keyCode == KeyEvent.KEYCODE_BACK && languageOverlay?.isShowing == true && languageOverlay?.failed == false) return true
        return super.onKeyDown(keyCode, event)
    }

    /** Settings › Translate Button: the mic key opens Translate instead. */
    private fun translateKeyOn() = preferences.translateKey && preferences.translationEnabled
    /** Tools Key: only without the bar under the keys (and not in short landscape, which has no room). */
    private fun toolsKeyOn(shortLand: Boolean) = preferences.toolsKey && !preferences.keysBelowKeyboard && !shortLand

    /** The ⋮ key's tools: they open in the prediction bar's own row, not in a floating capsule. */
    fun showToolsBar(@Suppress("UNUSED_PARAMETER") key: KeyDefinition?) {
        toggleToolsPanel()
    }

    /** Opens the tools panel over the prediction bar, or closes it when it is already open. */
    fun toggleToolsPanel() {
        if (toolsPanelOpen) closeToolsPanel() else openToolsPanel()
    }

    private fun openToolsPanel() {
        if (toolsPanelOpen) return
        val host = stripHost ?: return
        if (translateActive || emojiSearchActive || wtDescribeActive) return
        if (host.visibility != View.VISIBLE) return
        openMenu?.dismiss()
        val panel = ensureToolsPanel()
        buildToolsPanel(panel)
        toolsPanelOpen = true
        panel.visibility = View.VISIBLE
        panel.animateIn()
        suggestionStripView?.animate()?.alpha(0f)?.setDuration(Motion.durationMs(180))?.start()
    }

    /** Closes the panel and brings the suggestions back. Safe to call when it is closed. */
    fun closeToolsPanel() {
        if (!toolsPanelOpen) return
        toolsPanelOpen = false
        toolsPanelView?.animateOut()
        suggestionStripView?.animate()?.alpha(1f)?.setDuration(Motion.durationMs(180))?.start()
        mainHandler.postDelayed({
            if (!toolsPanelOpen) toolsPanelView?.visibility = View.GONE
        }, Motion.durationMs(220) + 20)
    }

    private fun ensureToolsPanel(): ToolsPanelView {
        // The input view can be rebuilt (app language change): the panel follows the new row.
        toolsPanelView?.let { if (it.parent === stripHost) return it }
        val panel = ToolsPanelView(this, currentTheme).apply {
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            stayOpen = { preferences.toolsPanelStayOpen }
            onCloseRequested = { closeToolsPanel() }
        }
        stripHost?.addView(panel)
        toolsPanelView = panel
        return panel
    }

    /** The panel's icons: the clipboard and the stickers first, then the tools he picked. */
    private fun buildToolsPanel(panel: ToolsPanelView) {
        panel.clear()
        val ids = LinkedHashSet<String>()
        ids.add("clipboard")
        ids.add("sticker")
        ids.addAll(preferences.toolbarTools)
        for (id in ids) addTool(panel, id)
        panel.refreshStates()
    }

    /** One tool of Settings › Toolbar (ToolCatalog id); tools that can't be used here are left out. */
    private fun addTool(sink: com.bmcodz.keyboard.view.ToolSink, id: String) {
        val item = com.bmcodz.keyboard.view.ToolCatalog.byId(id) ?: return
        when (id) {
            "globe" -> if (preferences.enabledLanguages.size > 1) sink.addTool(item.icon, tr("Next Keyboard")) { onLanguageSwitch() }
            "emoji" -> sink.addTool(item.icon, tr("Emoji")) { showEmojiPicker() }
            "sticker" -> sink.addTool(item.icon, tr("Stickers")) { onStickerPickerRequested() }
            "dictation" -> if (preferences.dictationEnabled) sink.addTool(item.icon, tr("Dictation")) { toggleDictation() }
            // Always on the bar (v7.14): tapping it turns Translate on if it was off, so the
            // tool the user asked for is never missing from the panel.
            "translate" -> sink.addTool(item.icon, tr("Translate")) {
                if (!preferences.translationEnabled) preferences.translationEnabled = true
                if (translateActive) endTranslate() else startTranslate()
            }
            "clipboard" -> if (preferences.clipboardHistoryEnabled) sink.addTool(item.icon, tr("Clipboard")) { showClipboardDrawer() }
            "float" -> if (!isWideScreen()) sink.addTool(item.icon, tr(if (preferences.floatingKeyboard) "Dock Keyboard" else "Floating Keyboard")) { toggleFloating() }
            "resize" -> sink.addTool(item.icon, tr(item.label), keepOpen = true, active = { preferences.resizeHandle }) {
                preferences.resizeHandle = !preferences.resizeHandle
                // Show or hide the grabber straight away.
                updateKeyboardLayout()
            }
            "settings" -> sink.addTool(item.icon, tr("Keyboard Settings…")) { openSettings() }
            "autocorrect" -> sink.addTool(item.icon, tr(item.label), keepOpen = true, active = { preferences.autocorrectEnabled }) {
                preferences.autocorrectEnabled = !preferences.autocorrectEnabled
            }
            "incognito" -> sink.addTool(item.icon, tr(item.label), keepOpen = true, active = { isIncognito() }) {
                if (isIncognito()) {
                    if (preferences.incognitoMode) preferences.incognitoMode = false
                    // Still on because this field asked for it: off for this field only.
                    if (isIncognito()) fieldIncognitoOff = true
                } else { fieldIncognitoOff = false; preferences.incognitoMode = true }
                applyIncognito()
            }
            else -> sink.addTool(item.icon, tr(item.label)) { runEditTool(id) }
        }
    }

    /** Editing tools of the ⋮ bar: arrows, word / page jumps, cut, copy, paste, select. */
    fun runEditTool(id: String) {
        val ic = currentInputConnection ?: return
        if (isComposing()) resetComposition(commit = true)
        wordBuffer.clear(); currentWordTouches.clear()
        fun key(code: Int, ctrl: Boolean = false) {
            val meta = if (ctrl) KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON else 0
            val now = android.os.SystemClock.uptimeMillis()
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0, meta))
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0, meta))
        }
        when (id) {
            "undo" -> { undoRedo(redo = false); return }
            "redo" -> { undoRedo(redo = true); return }
            "cut" -> ic.performContextMenuAction(android.R.id.cut)
            "copy" -> ic.performContextMenuAction(android.R.id.copy)
            "paste" -> ic.performContextMenuAction(android.R.id.paste)
            "select_all" -> ic.performContextMenuAction(android.R.id.selectAll)
            "select_word" -> {
                val (a, _, _) = selectionNow() ?: return
                val before = ic.getTextBeforeCursor(64, 0)?.toString().orEmpty()
                val after = ic.getTextAfterCursor(64, 0)?.toString().orEmpty()
                fun w(c: Char) = c.isLetterOrDigit() || c == '\'' || c == '’' || c == '_'
                var start = a - before.takeLastWhile(::w).length
                var end = a + after.takeWhile(::w).length
                // Between words: take the word before the cursor.
                if (start == end) { val prev = before.trimEnd(); end = a - (before.length - prev.length); start = end - prev.takeLastWhile(::w).length }
                if (end > start) ic.setSelection(start, end)
            }
            "left" -> key(KeyEvent.KEYCODE_DPAD_LEFT)
            "right" -> key(KeyEvent.KEYCODE_DPAD_RIGHT)
            "up" -> key(KeyEvent.KEYCODE_DPAD_UP)
            "down" -> key(KeyEvent.KEYCODE_DPAD_DOWN)
            "word_left" -> key(KeyEvent.KEYCODE_DPAD_LEFT, ctrl = true)
            "word_right" -> key(KeyEvent.KEYCODE_DPAD_RIGHT, ctrl = true)
            "page_up" -> key(KeyEvent.KEYCODE_PAGE_UP)
            "page_down" -> key(KeyEvent.KEYCODE_PAGE_DOWN)
            "text_start" -> if (selectionNow() != null) ic.setSelection(0, 0) else key(KeyEvent.KEYCODE_MOVE_HOME, ctrl = true)
            "text_end" -> selectionNow()?.let { ic.setSelection(it.third, it.third) } ?: key(KeyEvent.KEYCODE_MOVE_END, ctrl = true)
            else -> return
        }
        audioHapticFeedback.performHapticFeedback(SoundType.STANDARD, preferences.hapticsEnabled, preferences.hapticsIntensity)
        mainHandler.postDelayed({ updateNextWordPredictions(); refreshAutoCapitalization() }, 40)
    }

    /** The field asked not to learn (private tabs), or Incognito is on. */
    private var fieldNoLearning = false
    /** The field is a password field: no predictions, no learning, no clipboard capture. */
    private var fieldIsPassword = false
    /** Incognito turned off from the tools bar in a field that asked for it. */
    private var fieldIncognitoOff = false
    fun isIncognito() = preferences.incognitoMode || (preferences.autoIncognito && fieldNoLearning && !fieldIncognitoOff)
    private fun applyIncognito() {
        dictionaryEngine.incognito = isIncognito()
        suggestionStripView?.incognito = isIncognito()
        // Dictation included: in Incognito the recogniser is asked to stay on the device.
        voiceDictationEngine.preferOffline = isIncognito()
    }

    private fun toggleFloating() {
        preferences.floatingKeyboard = !preferences.floatingKeyboard
        configureWindowTranslucency(window?.window)
        expandSoftInputWindow(rootFrame)
        updateKeyboardLayout()
        applyCurrentTheme()
    }
    private fun micSlotShown() = translateKeyOn() || (preferences.dictationEnabled && preferences.showMicKey)

    /** Translate mode (keyboard menu › Translate): a glass card replaces the prediction bar while in use. */
    fun startTranslate(text: String? = null) {
        // Opening Translate with text also turns the feature on: the user asked for it.
        if (text != null && !preferences.translationEnabled) preferences.translationEnabled = true
        if (!preferences.translationEnabled) return
        showMainKeyboard()
        val panel = translatePanel ?: com.bmcodz.keyboard.view.TranslatePanelView(this, currentTheme).also { p ->
            p.onClose = { endTranslate() }
            p.onSwap = { setTranslateLanguages(translateTo, translateFrom) }
            p.onInsert = { insertTranslation() }
            p.onPickLanguage = { target, anchor -> pickTranslateLanguage(target, anchor) }
            p.canPaste = { clipboardText()?.isNotBlank() == true }
            p.onPaste = {
                clipboardText()?.takeIf { it.isNotBlank() }?.let { t ->
                    p.setSource(t.take(TRANSLATE_MAX_CHARS)); retranslate(immediate = true)
                }
            }
            val index = rootLayout?.indexOfChild(stripHost)?.takeIf { it >= 0 }?.plus(1) ?: 0
            rootLayout?.addView(p, index, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            translatePanel = p
        }
        translateActive = true
        panel.clear()
        panel.applyTheme(currentTheme)
        // Start from the app language (App Language in Settings), whichever it is; with
        // the app in English, from the language the keyboard is typing in.
        val global = preferences.appLanguage.takeIf { it != "system" }?.let { com.bmcodz.keyboard.i18n.I18n.resolve(it) }
        val (from, to) = com.bmcodz.keyboard.translate.TranslateLanguages.defaults(
            preferences.translationSourceLang, preferences.translationTargetChoice, global,
            com.bmcodz.keyboard.i18n.I18n.current, currentLanguage.localeCode)
        setTranslateLanguages(from, to)
        // Text handed over from the AI panel: translate it straight away instead of an empty box.
        text?.takeIf { it.isNotBlank() }?.let { panel.setSource(it.take(TRANSLATE_MAX_CHARS)) }
        closeToolsPanel()
        stripHost?.visibility = View.GONE
        panel.visibility = View.VISIBLE
        updateKeyboardLayout()
        if (!text.isNullOrBlank()) retranslate(immediate = true)
    }

    fun endTranslate() {
        translateActive = false
        translateJob?.cancel()
        translatePanel?.visibility = View.GONE
        stripHost?.visibility = View.VISIBLE
        updateKeyboardLayout()
        updateNextWordPredictions()
    }

    private fun setTranslateLanguages(from: String, to: String) {
        translateFrom = from; translateTo = to
        translatePanel?.setLanguages(from, to)
        translateReady = false
        val name = com.bmcodz.keyboard.translate.TranslateLanguages.name(if (from == "en") to else from)
        translateJob?.cancel()
        translateJob = translateScope.launch {
            // Only show tr("Downloading…") if the packs aren't on the phone yet (takes a moment).
            val hint = launch { kotlinx.coroutines.delay(350); translatePanel?.showDownloading(name) }
            try {
                translator.prepare(from, to)
                hint.cancel()
                translateReady = true
                translatePanel?.showTranslation("")
                retranslate(immediate = true)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: Exception) {
                hint.cancel()
                translatePanel?.showError(if (e is IllegalArgumentException) e.message ?: tr("Not supported") else tr("Couldn't download {0}. Connect to the internet once, then try again.").replace("{0}", name))
            }
        }
    }

    private fun retranslate(immediate: Boolean = false) {
        val panel = translatePanel ?: return
        if (!translateReady) return
        val text = panel.sourceText
        translateJob?.cancel()
        if (text.isBlank()) { panel.showTranslation(""); return }
        translateJob = translateScope.launch {
            if (!immediate) kotlinx.coroutines.delay(220)
            try {
                val out = translator.translate(text.trim(), translateFrom, translateTo)
                translatePanel?.showTranslation(out)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (_: Exception) { translatePanel?.showError(tr("Couldn't translate this.")) }
        }
    }

    /** Text on the clipboard (for Translate's Paste), or null. */
    private fun clipboardText(): String? = try {
        (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).primaryClip
            ?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
    } catch (_: Exception) { null }

    private fun insertTranslation() {
        val panel = translatePanel ?: return
        val out = panel.translationText.trim()
        if (out.isEmpty()) return
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(1, 0)?.toString().orEmpty()
        val lead = if (before.isNotEmpty() && !before.last().isWhitespace()) " " else ""
        ic.commitText("$lead$out ", 1)
        panel.clear()
    }

    private fun pickTranslateLanguage(target: Boolean, anchor: View) {
        val root = rootFrame ?: return
        val current = if (target) translateTo else translateFrom
        val menu = BMKContextMenu(this, currentTheme)
        val codes = (listOf(current) + com.bmcodz.keyboard.translate.TranslateLanguages.codes).distinct().take(12)
        for (c in codes) menu.item(com.bmcodz.keyboard.translate.TranslateLanguages.name(c), selected = c == current) {
            if (target) { preferences.translationTargetLang = c; setTranslateLanguages(translateFrom, c) }
            else setTranslateLanguages(c, translateTo)
        }
        val loc = IntArray(2); anchor.getLocationInWindow(loc)
        val rl = IntArray(2); root.getLocationInWindow(rl)
        openMenu?.dismiss()
        openMenu = menu
        menu.show(root, (loc[0] - rl[0]).toFloat(), (loc[1] - rl[1] + anchor.height).toFloat(), widthDp = 220, below = true)
    }

    private fun currentSentence(): String {
        val before = try { currentInputConnection?.getTextBeforeCursor(300, 0)?.toString() ?: "" } catch (_: Exception) { "" }
        val cut = before.indexOfLast { it == '.' || it == '!' || it == '?' || it == '\n' }
        return before.substring(cut + 1).trimStart()
    }

    private fun openSettings() {
        try {
            startActivity(Intent(this, BMKSettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {}
    }

    /** Settings › Stickers, where packs are imported and managed. */
    private fun openStickerSettings() {
        try {
            startActivity(
                Intent(this, BMKSettingsActivity::class.java)
                    .putExtra("open_stickers", true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {}
    }

    /**
     * Sends [sticker] from [pack] into the focused field.
     *
     * The original file goes out whenever the field takes its type. Square
     * copies (512×512 WebP for WhatsApp and Messenger) and GIFs (an animated
     * WebP where the field takes GIF but not WhatsApp's type) are built in the
     * background and cached; the stored sticker is never modified. A field
     * that takes no image type gets the original on the clipboard, so a tap is
     * never a silent no-op.
     */
    private fun sendSticker(pack: StickerPack, sticker: CustomSticker) {
        val file = StickerPackStore.get(this).fileFor(pack.id, sticker)
        if (file == null || !file.isFile) {
            Toast.makeText(this, tr("Sticker unavailable"), Toast.LENGTH_SHORT).show()
            return
        }
        val info = currentInputEditorInfo
        val ic = currentInputConnection
        if (ic == null || info == null) return

        val chosen = StickerSender.choose(info, sticker.mime)
        if (chosen == null) {
            if (StickerSender.copyToClipboard(this, file, sticker.mime)) {
                Toast.makeText(this, tr("Sticker copied"), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, tr("Can't send sticker here"), Toast.LENGTH_SHORT).show()
            }
            return
        }

        val asGif = sticker.animated &&
            MediaMime.animatedGoesAsGif(chosen, StickerSender.takes(info, MediaMime.GIF))
        val square = !asGif && StickerSender.needsSquare(info, chosen)
        if (!asGif && !square) {
            commitSticker(ic, info, file, chosen)
            return
        }

        Thread {
            val derived = if (asGif) {
                StickerDerivativeCache.gif(this, file)
            } else {
                StickerDerivativeCache.square(this, file)
            }
            val mime = if (asGif) MediaMime.GIF else chosen
            mainHandler.post {
                // The field may have changed while the copy was being made.
                if (currentInputConnection !== ic) return@post
                commitSticker(ic, info, derived ?: file, if (derived == null) chosen else mime)
            }
        }.start()
    }

    /** Commits one sticker file; reports only a refusal, since success shows in the app. */
    private fun commitSticker(
        ic: InputConnection,
        info: EditorInfo,
        file: java.io.File,
        mime: String,
    ) {
        val ok = StickerSender.commit(this, ic, info, file, mime)
        if (!ok) Toast.makeText(this, tr("Can't send sticker here"), Toast.LENGTH_SHORT).show()
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {}
    }

    /** Set while the permission screen is up; dictation starts when the keyboard is back. */
    private var dictationAfterPermission = false

    private fun requestAudioPermission() {
        val intent = Intent(this, BMKDictationPermissionActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        dictationAfterPermission = true
        BMKDictationPermissionActivity.onPermissionResult = { granted ->
            if (!granted) dictationAfterPermission = false
        }
        startActivity(intent)
    }

    /** Shows a short message in the prediction bar for a few seconds. */
    private fun showStripMessage(message: String) {
        suggestionStripView?.setDictationStatus(message)
        mainHandler.removeCallbacks(clearStripMessage)
        mainHandler.postDelayed(clearStripMessage, 4500)
    }

    private val clearStripMessage = Runnable {
        if (!voiceDictationEngine.isDictationActive) suggestionStripView?.setDictationStatus(null)
    }

    private fun toggleDictation() {
        if (!preferences.dictationEnabled) return
        if (voiceDictationEngine.isDictationActive) {
            voiceDictationEngine.stopListening()
            setDictationUi(false)
        } else if (!voiceDictationEngine.hasAudioPermission()) {
            requestAudioPermission()
        } else {
            startDictation()
        }
    }

    private fun startDictation() {
        showMainKeyboard()
        voiceDictationEngine.startListening(currentLanguage.localeCode.replace('_', '-'))
        if (voiceDictationEngine.isDictationActive) {
            keyboardView?.dictationActive = true
        }
    }

    private fun setDictationUi(active: Boolean) {
        if (!active) liveDictation.stop()
        keyboardView?.dictationActive = active
        suggestionStripView?.setDictationStatus(if (active) "Listening…" else null)
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        com.bmcodz.keyboard.view.BMKContextMenu.dismissAll()
        com.bmcodz.keyboard.view.ToolsBar.dismissAll()
        closeToolsPanel()
        // Battery: never keep the mic / dictation restart loop alive once hidden.
        if (voiceDictationEngine.isDictationActive) voiceDictationEngine.stopListening()
        if (!dictationAfterPermission) setDictationUi(false)
        openMenu?.dismiss()
        if (emojiSearchActive) endEmojiSearch(relayout = false)
        if (translateActive) endTranslate()
        if (isComposing()) resetComposition(commit = true)
        wtDescribeActive = false
        writingToolsView?.close()
        suggestionStripView?.showAccentBar(null, -1)
        suggestionStripView?.showLoupe(null)
        keyPopupOverlayView?.hideCursorLoupe()
        keyboardView?.cancelPendingTouchWork()
        dockAnim?.cancel()
        blurBackdrop.hide()
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        com.bmcodz.keyboard.view.BMKContextMenu.dismissAll()
        com.bmcodz.keyboard.view.ToolsBar.dismissAll()
        closeToolsPanel()
        blurBackdrop.hide()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Dark mode, a font-size change, a fold or a split-screen resize: restyle in place
        // instead of waiting for the keyboard to be hidden and shown again (v7.6).
        appearanceCache = null
        currentTheme = resolveThemeForKeyboard()
        configureWindowTranslucency(window?.window)
        expandSoftInputWindow(rootFrame)
        applyCurrentTheme()
        updateKeyboardLayout()
        rootFrame?.post { updateBottomGap() }
    }

    override fun onDestroy() {
        getSharedPreferences("bmk_prefs", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(prefListener)
        mainHandler.removeCallbacksAndMessages(null)
        clipboardHelper.stopListening()
        voiceDictationEngine.destroy()
        audioHapticFeedback.release()
        blurBackdrop.hide()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) blurListener?.let { l ->
            try { getSystemService(WindowManager::class.java)?.removeCrossWindowBlurEnabledListener(l) } catch (_: Throwable) {}
        }
        if (running?.get() === this) running = null
        translator.close()
        super.onDestroy()
    }
}

