/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings.ui

import android.app.Activity
import android.app.ActivityManager
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.bmcodz.keyboard.dictionary.DictionaryEngine
import com.bmcodz.keyboard.i18n.tr
import com.bmcodz.keyboard.layout.LanguageLayout
import com.bmcodz.keyboard.settings.KeyboardPreferences
import com.bmcodz.keyboard.settings.Packs
import com.bmcodz.keyboard.writingtools.AiErrors
import com.bmcodz.keyboard.writingtools.AiPresets
import com.bmcodz.keyboard.writingtools.GeminiWritingToolsClient
import com.bmcodz.keyboard.writingtools.WritingToolsPanelView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * First run: one thought per screen, one action per screen.
 *
 * Welcome → switch the keyboard on → pick it → Arabic and English are ready → everything that has
 * to be downloaded (translation, the dictionaries, the iPhone emoji font) on one page → the AI
 * Assistant, offered with the steps written out → done. The two Android steps read the system's
 * own answer while they are on screen and bring the app back by themselves once he has switched
 * the keyboard on, so nothing here can tick when it is not true and he never has to find his own
 * way back from Android's settings.
 */
@Composable
fun OnboardingScreen(
    prefs: KeyboardPreferences,
    onFinish: (iosEmoji: Boolean) -> Unit,
) {
    val context = LocalContext.current
    var step by remember { mutableStateOf(OnbStep.Welcome) }
    val emojiReady = { Packs.isAvailable(context, Packs.EMOJI_FONT) }

    // Back walks the flow backwards instead of closing the activity on a half-finished first
    // run: on Welcome it finishes the setup the way Skip does, on any other step it returns to
    // the one before. A press is never swallowed and the app is never left unconfigured behind
    // an activity that closed itself (v7.14).
    androidx.activity.compose.BackHandler(enabled = true) {
        step = when (step) {
            OnbStep.Welcome -> { onFinish(emojiReady()); OnbStep.Welcome }
            OnbStep.Enable -> OnbStep.Welcome
            OnbStep.Pick -> OnbStep.Enable
            OnbStep.Languages -> OnbStep.Pick
            OnbStep.Downloads -> OnbStep.Languages
            OnbStep.Ai -> OnbStep.Downloads
            OnbStep.Done -> OnbStep.Ai
        }
    }

    when (step) {
        OnbStep.Welcome -> OnbPage(
            step = 0, total = 6,
            title = "Let's set it up",
            line = "Three taps and the keyboard is yours.",
            primary = "Start",
            onPrimary = { step = OnbStep.Enable },
            secondary = "Skip",
            onSecondary = { onFinish(emojiReady()) }
        ) {
            WelcomeArt()
        }

        OnbStep.Enable -> EnableStep(onDone = { step = OnbStep.Pick })

        OnbStep.Pick -> PickStep(onDone = { step = OnbStep.Languages })

        OnbStep.Languages -> LanguagesStep(prefs, onNext = { step = OnbStep.Downloads })

        OnbStep.Downloads -> DownloadsStep(prefs, onNext = { step = OnbStep.Ai })

        OnbStep.Ai -> AiStep(prefs, onNext = { step = OnbStep.Done })

        OnbStep.Done -> OnbPage(
            step = 6, total = 6,
            title = "The keyboard is ready to use",
            line = "Open any app, tap a text field, and type. Everything else can be changed later in Settings.",
            primary = "Start Typing",
            onPrimary = { onFinish(emojiReady()) }
        ) {
            WelcomeArt()
        }
    }
}

private enum class OnbStep { Welcome, Enable, Pick, Languages, Downloads, Ai, Done }

@Composable
private fun WelcomeArt() {
    val context = LocalContext.current
    val icon = remember {
        runCatching {
            context.packageManager.getApplicationIcon(context.packageName).toBitmap(144, 144).asImageBitmap()
        }.getOrNull()
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (icon != null) {
            Image(
                icon, contentDescription = null,
                modifier = Modifier.size(96.dp).clip(RoundedCornerShape(22.dp))
            )
        }
    }
}

// ------------------------------------------------------------------ Android's own two steps

/**
 * Android's keyboard list, with our row lit up.
 *
 * The switch is watched two ways at once: every 400 ms while he is over in Android's list, and
 * the instant this screen is back in front. When the tick appears the app comes back to the
 * front by itself (see [KeyboardSetup.bringToFront]) and the flow moves on with no tap. If the
 * phone refuses the jump, nothing is lost: the screen is already one tick ahead and the resume
 * check completes the step the moment he comes back on his own.
 */
@Composable
private fun EnableStep(onDone: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity
    var enabled by remember { mutableStateOf(KeyboardSetup.imeEnabled(context)) }
    var leaving by remember { mutableStateOf(false) }

    fun finish() {
        if (leaving) return
        leaving = true
        onDone()
    }

    OnbResumed {
        if (!leaving) {
            enabled = KeyboardSetup.imeEnabled(context)
            if (enabled) finish()
        }
    }

    LaunchedEffect(Unit) {
        while (!leaving) {
            val now = KeyboardSetup.imeEnabled(context)
            if (now && !enabled) {
                enabled = true
                KeyboardSetup.bringToFront(activity)
                // Long enough for Android's own screen to slide away, short enough that the flow
                // does not feel stuck on a step he already finished.
                delay(320)
                finish()
                return@LaunchedEffect
            }
            enabled = now
            delay(400)
        }
    }

    val icon = remember(context) { iconFor(context) }

    OnbPage(
        step = 1, total = 6,
        title = if (enabled) "It's on" else "Turn it on",
        line = "Android needs the keyboard switched on before it can type. You come back here by yourself.",
        primary = if (enabled) "Next" else "Open Keyboard Settings",
        onPrimary = { if (enabled) finish() else KeyboardSetup.openKeyboardSettings(context) },
        primaryEnabled = true
    ) {
        OnbSpotlight(
            icon = icon,
            rowTitle = KeyboardSetup.appLabel(context),
            rowSubtitle = if (enabled) "It's on" else "Turn this on",
            checked = enabled,
            hint = "Here"
        )
    }
}

/**
 * The list where the keyboard is chosen. It opens on its own when this step appears, because
 * that is the one thing left to do, and it closes back onto this screen the moment he picks it.
 */
@Composable
private fun PickStep(onDone: () -> Unit) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(KeyboardSetup.imeSelected(context)) }
    var leaving by remember { mutableStateOf(false) }
    var asked by remember { mutableStateOf(false) }

    fun finish() {
        if (leaving) return
        leaving = true
        onDone()
    }

    // The list itself: shown once, straight away, so choosing is one tap from here.
    LaunchedEffect(Unit) {
        if (!selected && !asked) {
            asked = true
            delay(220)
            KeyboardSetup.showPicker(context)
        }
    }

    OnbResumed {
        if (!leaving) {
            selected = KeyboardSetup.imeSelected(context)
            if (selected) finish()
        }
    }

    LaunchedEffect(Unit) {
        while (!leaving) {
            val now = KeyboardSetup.imeSelected(context)
            if (now && !selected) {
                selected = true
                delay(220)
                finish()
                return@LaunchedEffect
            }
            selected = now
            delay(400)
        }
    }

    val icon = remember(context) { iconFor(context) }

    OnbPage(
        step = 2, total = 6,
        title = if (selected) "It's your keyboard" else "Choose it",
        line = "The list opens: pick this keyboard.",
        primary = if (selected) "Next" else "Open the List",
        onPrimary = { if (selected) finish() else KeyboardSetup.showPicker(context) },
        secondary = if (selected) null else "Open Settings",
        onSecondary = if (selected) null else ({ KeyboardSetup.openKeyboardSettings(context) })
    ) {
        OnbSpotlight(
            icon = icon,
            rowTitle = KeyboardSetup.appLabel(context),
            rowSubtitle = if (selected) "It's your keyboard" else "Pick this one",
            checked = selected,
            hint = "This one"
        )
    }
}

/** Runs [onResume] every time the screen comes back to the front (returning from Android's list). */
@Composable
private fun OnbResumed(onResume: () -> Unit) {
    val context = LocalContext.current
    val owner = context as? LifecycleOwner
    DisposableEffect(owner) {
        if (owner == null) return@DisposableEffect onDispose { }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) onResume()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

/** The app's own icon, the way Android draws it in the system list. */
private fun iconFor(context: Context): ImageBitmap? = runCatching {
    context.packageManager.getApplicationIcon(context.packageName).toBitmap(96, 96).asImageBitmap()
}.getOrNull()

// ------------------------------------------------------------------ languages

@Composable
private fun LanguagesStep(prefs: KeyboardPreferences, onNext: () -> Unit) {
    var showPicker by remember { mutableStateOf(false) }

    // Both are on, without reordering what he already had: Arabic and English are the two the
    // keyboard is built around, and a third is only ever added on purpose.
    LaunchedEffect(Unit) {
        val have = prefs.enabledLanguages
        val want = ArrayList<LanguageLayout>(have)
        if (LanguageLayout.ARABIC !in want) want.add(LanguageLayout.ARABIC)
        if (LanguageLayout.QWERTY !in want) want.add(LanguageLayout.QWERTY)
        if (want.size != have.size) prefs.enabledLanguages = want
    }

    OnbPage(
        step = 3, total = 6,
        title = "Arabic and English are ready",
        line = "Both are on. Add another only if you want one.",
        primary = "Continue",
        onPrimary = onNext,
        secondary = "More languages",
        onSecondary = { showPicker = true }
    ) {
        Column(Modifier.fillMaxWidth()) {
            LanguageRow(LanguageLayout.QWERTY.localName, "Ready")
            Spacer(Modifier.height(8.dp))
            LanguageRow(LanguageLayout.ARABIC.localName, "Ready")
        }
    }

    if (showPicker) {
        val options = LanguageLayout.entries.map { it.localName }
        val selected = prefs.enabledLanguages.map { LanguageLayout.entries.indexOf(it) }
            .filter { it >= 0 }.toSet()
        BMKMultiSelectSheet(
            title = "Keyboards",
            options = options,
            selected = selected,
            onDone = { picked ->
                val list = picked.sorted().mapNotNull { LanguageLayout.entries.getOrNull(it) }
                    .ifEmpty { listOf(LanguageLayout.QWERTY) }
                prefs.enabledLanguages = list
                if (prefs.activeLanguage !in list) prefs.activeLanguage = list.first()
                showPicker = false
            }
        )
    }
}

@Composable
private fun LanguageRow(name: String, note: String) {
    val dark = isSystemInDarkTheme()
    val text = if (dark) BMKDarkText else BMKLightText
    val sub = if (dark) BMKDarkTextSecondary else BMKLightTextSecondary
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(glassCard(dark))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = text, modifier = Modifier.weight(1f))
        Text("✓", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = BMKGreen)
        Spacer(Modifier.width(6.dp))
        Text(note, fontSize = 12.5.sp, color = sub)
    }
}

// ------------------------------------------------------------------ the one downloads page

/** One thing that has to come down, on the single page that asks for all of them. */
private data class OnbDownload(
    val id: String,
    val kind: Kind,
    val langName: String,
    val packs: List<String>,
) {
    enum class Kind { Translate, Language, Emoji }
}

/**
 * Everything the keyboard downloads, in one place (v7.15).
 *
 * Translation used to be its own step and the dictionaries and the emoji font another, so the
 * same person answered the same question twice. This is one list with one progress model, one
 * primary action and one Continue: each row carries its own state (not started, downloading,
 * done, or failed with its own Retry), so one bad file never holds up the rest, and Continue is
 * always there for a row he does not want to wait for.
 *
 * The downloads themselves are the app's own: ML Kit for the translation packs (the same
 * machinery the Translate panel uses) and [Packs] for the dictionaries and the emoji font, with
 * their checksums and their error handling untouched.
 */
@Composable
private fun DownloadsStep(prefs: KeyboardPreferences, onNext: () -> Unit) {
    val context = LocalContext.current
    val translator = remember { com.bmcodz.keyboard.translate.MlKitTranslator() }
    // Closed when the step leaves the screen: an ML Kit client holds a model in memory.
    DisposableEffect(Unit) { onDispose { translator.close() } }
    val scope = rememberCoroutineScope()

    val items = remember {
        val out = ArrayList<OnbDownload>()
        out.add(OnbDownload("translate", OnbDownload.Kind.Translate, "", emptyList()))
        for (lang in prefs.enabledLanguages) {
            val packs = DictionaryEngine.packsFor(lang).filter { !Packs.isAvailable(context, it) }
            if (packs.isNotEmpty()) out.add(OnbDownload("lang:" + lang.name, OnbDownload.Kind.Language, lang.localName, packs))
        }
        if (!Packs.isAvailable(context, Packs.EMOJI_FONT)) {
            out.add(OnbDownload("emoji", OnbDownload.Kind.Emoji, "", listOf(Packs.EMOJI_FONT)))
        }
        out
    }

    val states = remember { mutableStateMapOf<String, OnbRowState>() }
    val progress = remember { mutableStateMapOf<String, Int>() }
    var running by remember { mutableStateOf(false) }

    fun rowState(item: OnbDownload): OnbRowState = states[item.id] ?: OnbRowState.Idle

    /** Downloads [only] (one row's Retry), or every row still to do (the page's Download). */
    fun runThese(only: OnbDownload? = null) {
        if (running) return
        running = true
        scope.launch {
            for (item in if (only != null) listOf(only) else items) {
                if (rowState(item) == OnbRowState.Done) continue
                states[item.id] = OnbRowState.Running
                progress[item.id] = 0
                val ok = when (item.kind) {
                    // Both directions of the pair. The two models are shared, so the second call
                    // finds them already on the phone and returns at once.
                    OnbDownload.Kind.Translate -> runCatching {
                        translator.prepare("ar", "en")
                        translator.prepare("en", "ar")
                    }.isSuccess
                    else -> downloadPacks(context, item.packs) { pct -> progress[item.id] = pct }
                }
                progress[item.id] = if (ok) 100 else progress[item.id] ?: 0
                states[item.id] = if (ok) OnbRowState.Done else OnbRowState.Failed
                if (ok) when (item.kind) {
                    OnbDownload.Kind.Translate -> prefs.translationEnabled = true
                    OnbDownload.Kind.Emoji -> com.bmcodz.keyboard.emoji.EmojiTextView.reset()
                    OnbDownload.Kind.Language -> Unit
                }
            }
            running = false
        }
    }

    val allDone = items.all { rowState(it) == OnbRowState.Done }
    val anyFailed = items.any { rowState(it) == OnbRowState.Failed }
    val anyLeft = items.any { rowState(it) == OnbRowState.Idle }
    val overall = if (items.isEmpty()) 100 else items.sumOf {
        when (rowState(it)) {
            OnbRowState.Done -> 100
            OnbRowState.Running -> progress[it.id] ?: 0
            else -> 0
        }
    } / items.size

    OnbPage(
        step = 4, total = 6,
        title = when {
            items.isEmpty() -> "Nothing to download"
            allDone -> "Downloaded"
            else -> "Download what makes it smart"
        },
        line = when {
            items.isEmpty() -> "Everything is already on this phone."
            allDone -> "Translation works offline, the dictionary fixes words as you type, and the iPhone emoji shows in every app."
            else -> "One page, three downloads. You can skip any of them and add it later from Settings."
        },
        primary = when {
            items.isEmpty() -> "Continue"
            running -> overall.toString() + "%"
            allDone -> "Continue"
            anyFailed -> "Retry"
            anyLeft -> "Download"
            else -> "Continue"
        },
        onPrimary = {
            when {
                items.isEmpty() -> onNext()
                running -> Unit
                allDone -> onNext()
                anyFailed -> runThese()
                anyLeft -> runThese()
                else -> onNext()
            }
        },
        primaryEnabled = !running,
        secondary = if (running || allDone || items.isEmpty()) null else "Not now",
        onSecondary = if (running || allDone || items.isEmpty()) null else ({ onNext() })
    ) {
        Column(Modifier.fillMaxWidth()) {
            for (item in items) {
                val title = when (item.kind) {
                    OnbDownload.Kind.Translate -> "Translate offline"
                    OnbDownload.Kind.Language -> tr("Dictionary") + " · " + item.langName
                    OnbDownload.Kind.Emoji -> "iPhone emoji"
                }
                val base = when (item.kind) {
                    OnbDownload.Kind.Translate -> "Arabic ↔ English, on the phone"
                    OnbDownload.Kind.Language -> "Autocorrect and suggestions"
                    OnbDownload.Kind.Emoji -> "Apple-style emoji in the keyboard"
                }
                val sizeMb = if (item.kind == OnbDownload.Kind.Translate) 30
                else item.packs.sumOf { Packs.sizeMb(context, it) }
                val detail = base + " · " + sizeMb.toString() + " " + tr("MB")
                OnbInstallRow(
                    title = title,
                    detail = detail,
                    state = rowState(item),
                    progress = progress[item.id] ?: 0,
                    // ML Kit does not report a percentage while a model downloads, so that row
                    // slides instead of inventing a number.
                    indeterminate = item.kind == OnbDownload.Kind.Translate,
                    onRetry = { runThese(item) }
                )
                Spacer(Modifier.height(10.dp))
            }
            if (anyFailed && !running) {
                Text(
                    "Some files didn't download. Retry them, or carry on and add them later.",
                    fontSize = 12.5.sp,
                    color = if (isSystemInDarkTheme()) BMKDarkTextSecondary else BMKLightTextSecondary,
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
                )
            }
        }
    }
}

/** Downloads [packs] one after another, reporting the whole set as one percentage. */
private suspend fun downloadPacks(context: Context, packs: List<String>, onPct: (Int) -> Unit): Boolean =
    suspendCancellableCoroutine { cont ->
        var index = 0
        var allOk = true
        fun next() {
            if (index >= packs.size) { if (cont.isActive) cont.resume(allOk); return }
            val path = packs[index]
            Packs.download(context, path,
                onProgress = { pct -> onPct(((index * 100) + pct) / packs.size.coerceAtLeast(1)) },
                done = { ok ->
                    if (!ok) allOk = false
                    index += 1
                    onPct((index * 100) / packs.size.coerceAtLeast(1))
                    next()
                })
        }
        next()
    }

// ------------------------------------------------------------------ the AI Assistant

private enum class AiState { Off, Checking, Active, Failed }

/**
 * The AI Assistant, offered once, after the downloads (v7.15).
 *
 * AI is optional and the keyboard is complete without it, so this step never blocks: the four
 * steps are written out for a person who has never made an API key, the key can be pasted
 * straight from the clipboard, and it is checked against the service itself before the screen
 * says it is on. Skip leaves everything working and the AI panel offers the same setup later.
 */
@Composable
private fun AiStep(prefs: KeyboardPreferences, onNext: () -> Unit) {
    val context = LocalContext.current
    val client = remember { GeminiWritingToolsClient(context) }
    DisposableEffect(Unit) { onDispose { client.cancel() } }
    val scope = rememberCoroutineScope()

    var typed by remember { mutableStateOf("") }
    var state by remember { mutableStateOf(AiState.Off) }
    var message by remember { mutableStateOf<String?>(null) }

    fun check(raw: String) {
        if (state == AiState.Checking) return
        val key = WritingToolsPanelView.apiKeyIn(raw)
        if (key == null) {
            state = AiState.Failed
            message = if (raw.isBlank()) tr("Paste the key first.") else tr("That doesn't look like an API key. Copy only the key.")
            return
        }
        typed = key
        state = AiState.Checking
        message = null
        scope.launch {
            val service = WritingToolsPanelView.keyService(key) ?: "gemini"
            val preset = if (service == "gemini") null else AiPresets.byId(service)
            val result = client.listModels(service, key, preset?.baseUrl ?: "")
            if (result.isSuccess) {
                if (preset == null) {
                    prefs.geminiApiKey = key
                    prefs.aiProvider = "gemini"
                } else {
                    prefs.customAiBaseUrl = preset.baseUrl
                    prefs.customAiModel = preset.model
                    prefs.customAiKey = key
                    prefs.aiPreset = preset.id
                    prefs.aiProvider = "custom"
                }
                prefs.writingToolsSetupDeclined = false
                state = AiState.Active
                message = null
            } else {
                val e = result.exceptionOrNull()
                val offline = e != null && AiErrors.kind(e) == AiErrors.Kind.OFFLINE
                if (offline) {
                    // Saved, but not checked: the key is kept and the keyboard will use it the
                    // moment there is a connection. Saying "active" here would be a guess.
                    if (preset == null) {
                        prefs.geminiApiKey = key
                        prefs.aiProvider = "gemini"
                    } else {
                        prefs.customAiBaseUrl = preset.baseUrl
                        prefs.customAiModel = preset.model
                        prefs.customAiKey = key
                        prefs.aiPreset = preset.id
                        prefs.aiProvider = "custom"
                    }
                    prefs.writingToolsSetupDeclined = false
                    state = AiState.Active
                    message = tr("Saved. It couldn't be checked without a connection, so it turns on when the phone is online.")
                } else {
                    state = AiState.Failed
                    message = e?.let { AiErrors.message(it) }
                }
            }
        }
    }

    val active = state == AiState.Active
    val checking = state == AiState.Checking

    OnbPage(
        step = 5, total = 6,
        title = if (active) "BM AI Assistant is on" else "Turn on BM AI Assistant",
        line = if (active) "Proofread, rewrite, shorten and summarize from the keyboard. You can change the service later in Settings."
        else "Optional. The keyboard works without it; with it, the sparkle in the prediction bar can fix and rewrite what you type.",
        primary = when {
            active -> "Continue"
            checking -> "Checking…"
            else -> "Check Key"
        },
        onPrimary = { if (active) onNext() else check(typed) },
        primaryEnabled = !checking,
        secondary = if (active) null else "Skip",
        onSecondary = if (active) null else ({ onNext() })
    ) {
        Column(Modifier.fillMaxWidth()) {
            AiStepRow("1", "Open the link and sign in with a Google account.")
            AiStepRow("2", "Create a free API key, then copy it.")
            AiStepRow("3", "Come back here and paste it below.")
            AiStepRow("4", "It turns green when it is on.")
            Spacer(Modifier.height(12.dp))
            val dark = isSystemInDarkTheme()
            val text = if (dark) BMKDarkText else BMKLightText
            Box(
                Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp))
                    .background(glassCard(dark))
                    .border(0.8.dp, glassEdge(dark), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextField(
                    value = typed,
                    onValueChange = { typed = it.trim() },
                    singleLine = true,
                    textStyle = TextStyle(color = text, fontSize = 15.sp),
                    cursorBrush = SolidColor(glassAccent(dark)),
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (typed.isEmpty()) {
                            Text("Paste your key here", fontSize = 15.sp,
                                color = if (dark) BMKDarkTextSecondary else BMKLightTextSecondary)
                        }
                        inner()
                    }
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassCapsuleButton("Open the Link", {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://aistudio.google.com/app/apikey"))
                        )
                    }
                }, Modifier.weight(1f).height(38.dp))
                GlassCapsuleButton("Paste", {
                    check(clipboardText(context) ?: "")
                }, Modifier.weight(1f).height(38.dp))
            }
            message?.let { m ->
                Spacer(Modifier.height(10.dp))
                Text(
                    m, fontSize = 12.5.sp,
                    color = when {
                        state == AiState.Failed -> Color(0xFFFF453A)
                        active -> BMKGreen
                        dark -> BMKDarkTextSecondary
                        else -> BMKLightTextSecondary
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (active) {
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("✓", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = BMKGreen)
                    Spacer(Modifier.width(8.dp))
                    Text("AI Assistant is active", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = BMKGreen)
                }
            }
        }
    }
}

@Composable
private fun AiStepRow(number: String, text: String) {
    val dark = isSystemInDarkTheme()
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(22.dp).clip(RoundedCornerShape(50)).background(glassAccent(dark).copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Text(number, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = glassAccent(dark))
        }
        Spacer(Modifier.width(10.dp))
        Text(text, fontSize = 14.sp, color = if (dark) BMKDarkText else BMKLightText, modifier = Modifier.weight(1f))
    }
}

/** What the clipboard holds right now, as one line of text. */
private fun clipboardText(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = runCatching { cm.primaryClip }.getOrNull() ?: return null
    if (clip.itemCount == 0) return null
    val parts = ArrayList<String>()
    for (i in 0 until clip.itemCount) {
        val item = clip.getItemAt(i)
        runCatching { item.coerceToText(context)?.toString() }.getOrNull()?.let { parts.add(it) }
        runCatching { item.text?.toString() }.getOrNull()?.let { parts.add(it) }
    }
    return parts.firstOrNull { it.isNotBlank() }?.trim()?.takeIf { it.isNotEmpty() }
}

/**
 * The system's own answer about this keyboard. Nothing here guesses: the enabled list and the
 * default input method are read from Android, so the tick cannot lie.
 */
internal object KeyboardSetup {

    fun appLabel(context: Context): String = runCatching {
        val pm = context.packageManager
        val info = pm.getApplicationInfo(context.packageName, 0)
        pm.getApplicationLabel(info).toString()
    }.getOrDefault("Keyboard")

    private fun manager(context: Context): InputMethodManager? =
        context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager

    private fun ourId(context: Context): String? = manager(context)?.inputMethodList
        ?.firstOrNull { it.packageName == context.packageName }?.id

    fun imeEnabled(context: Context): Boolean =
        manager(context)?.enabledInputMethodList?.any { it.packageName == context.packageName } == true

    fun imeSelected(context: Context): Boolean {
        val id = ourId(context) ?: return false
        val current = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        }.getOrNull()
        return current == id
    }

    fun openKeyboardSettings(context: Context) {
        val intent = Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun showPicker(context: Context) {
        runCatching { manager(context)?.showInputMethodPicker() }
    }

    /**
     * Comes back to this app from Android's own keyboard list (v7.15).
     *
     * Android 10 and up refuses a background activity start, so the app's own task is moved to
     * the front instead (REORDER_TASKS, a normal permission). When even that is refused - some
     * builds are stricter - nothing is lost: the step is already watching for the keyboard to be
     * on and finishes the moment he comes back on his own.
     */
    fun bringToFront(activity: Activity?) {
        activity ?: return
        val am = activity.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val moved = runCatching {
            val manager = am ?: return@runCatching false
            manager.moveTaskToFront(activity.taskId, 0)
            true
        }.getOrDefault(false)
        if (!moved) {
            runCatching {
                activity.startActivity(
                    Intent(activity, activity.javaClass).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                )
            }
        }
    }
}
