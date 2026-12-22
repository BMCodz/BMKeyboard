/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bmcodz.keyboard.dictionary.DictionaryEngine
import com.bmcodz.keyboard.i18n.tr
import com.bmcodz.keyboard.settings.KeyboardPreferences
import com.bmcodz.keyboard.settings.Packs
import kotlinx.coroutines.delay

/**
 * The download nudge (v7.12): if he turned the emoji font or the Arabic dictionary down during the
 * first run, Settings asks once each time it opens - not every few seconds, and never again once the
 * thing is on the phone.
 *
 * After two refusals it backs off to once a day. The alert is the same iOS card the rest of Settings
 * uses, over a blurred page (Android 12 and up; below that the scrim is what is left).
 */
object DownloadNudge {

    /** What is still missing, in the order it should be offered. */
    data class Missing(
        val dictionaryPacks: List<String>,
        val dictionaryMb: Int,
        val emoji: Boolean,
        val emojiMb: Int,
    ) {
        val anything: Boolean get() = dictionaryPacks.isNotEmpty() || emoji
    }

    const val DAY_MS = 24L * 60L * 60L * 1000L

    fun missing(context: Context, prefs: KeyboardPreferences): Missing {
        val packs = ArrayList<String>()
        for (lang in prefs.enabledLanguages) {
            DictionaryEngine.packsFor(lang).forEach { if (!Packs.isAvailable(context, it)) packs.add(it) }
        }
        val dictionaryMb = packs.sumOf { Packs.sizeMb(context, it) }
        val emoji = !Packs.isAvailable(context, Packs.EMOJI_FONT)
        return Missing(packs.distinct(), dictionaryMb, emoji, Packs.sizeMb(context, Packs.EMOJI_FONT))
    }

    /**
     * True when the alert should come up on this visit to Settings. Nothing to ask for, or the
     * first run (which asks in its own way), or a "Hide for a day" that has not run out: no.
     *
     * "Not now" writes nothing at all, so the next visit to Settings asks again; the screen keeps
     * its own once-per-session guard so a dismissal cannot bounce the sheet back up in a loop.
     */
    fun shouldShow(context: Context, prefs: KeyboardPreferences): Boolean {
        if (!prefs.onboardingDone) return false
        val m = missing(context, prefs)
        if (!m.anything) {
            // Everything is on the phone: the question is over for good.
            if (!prefs.nudgeOff) prefs.nudgeOff = true
            return false
        }
        if (prefs.nudgeOff) return false
        return System.currentTimeMillis() >= prefs.nudgeSnoozeUntilMs
    }

    /** Kept for the caller that records a showing: there is nothing to store any more. */
    fun noteShown(prefs: KeyboardPreferences) {
    }

    /** "Not now": deliberately writes nothing, so it comes back at the next natural moment. */
    fun noteDismissedOnce(prefs: KeyboardPreferences) {
    }

    /** "Hide for a day": no nudge again until this time tomorrow, remembered across a restart. */
    fun noteHiddenForDay(prefs: KeyboardPreferences) {
        prefs.nudgeSnoozeUntilMs = System.currentTimeMillis() + DAY_MS
    }

    fun noteFinished(prefs: KeyboardPreferences, stillMissing: Boolean) {
        if (!stillMissing) prefs.nudgeOff = true
    }
}

/**
 * The alert itself. It downloads where it stands: the bar fills, the percentage counts, and it
 * closes by itself when the last file lands.
 */
@Composable
fun DownloadNudgeSheet(
    context: Context,
    missing: DownloadNudge.Missing,
    /** Not now, the close button or Back: nothing is remembered, the next visit asks again. */
    onClose: () -> Unit,
    /** Hide for a day: remembered for 24 hours, across a restart. */
    onHideForDay: () -> Unit,
) {
    // Back closes the nudge exactly as its close button does; it never leaves Settings.
    BMKBackClosesOverlay(onClose)
    val dark = isSystemInDarkTheme()
    val cardBg = if (dark) Color(0xFC2C2C2E) else Color(0xFCF2F2F2)
    val textColor = if (dark) BMKDarkText else BMKLightText
    val subColor = if (dark) BMKDarkTextSecondary else BMKLightTextSecondary
    val accent = glassAccent(dark)

    var running by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    val packs = remember { missing.dictionaryPacks + if (missing.emoji) listOf(Packs.EMOJI_FONT) else emptyList() }

    fun start() {
        if (running || packs.isEmpty()) return
        running = true
        var index = 0
        fun next() {
            if (index >= packs.size) {
                running = false
                finished = true
                DownloadNudge.noteFinished(KeyboardPreferences(context), DownloadNudge.missing(context, KeyboardPreferences(context)).anything)
                return
            }
            val path = packs[index]
            Packs.download(context, path,
                onProgress = { pct ->
                    // The whole set reads as one bar: finished files count as 100 each.
                    progress = ((index * 100) + pct) / packs.size
                },
                done = { ok ->
                    index += 1
                    progress = (index * 100) / packs.size
                    if (ok) next() else running = false
                })
        }
        next()
    }

    LaunchedEffect(finished) {
        if (finished) {
            delay(1100)
            onClose()
        }
    }

    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .systemBarsPadding()
                .padding(24.dp)
                .width(290.dp)
                .fillMaxHeight(0.8f, keepShort = true)
                .clip(RoundedCornerShape(16.dp))
                .background(cardBg)
                .padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "Two downloads are waiting",
                fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = textColor,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "They make the keyboard do more. Nothing is charged and nothing else is downloaded.",
                fontSize = 13.sp, color = subColor, textAlign = TextAlign.Center, lineHeight = 17.sp
            )
            Spacer(Modifier.height(14.dp))

            if (missing.dictionaryPacks.isNotEmpty()) {
                NudgeItem(
                    "Arabic dictionary",
                    "Fixes words as you type" + " · " + missing.dictionaryMb.toString() + " " + tr("MB"),
                    done = Packs.isAvailable(context, missing.dictionaryPacks.first()),
                    text = textColor, sub = subColor
                )
                Spacer(Modifier.height(8.dp))
            }
            if (missing.emoji) {
                NudgeItem(
                    "iPhone emoji",
                    "Apple-style emoji in every app" + " · " + missing.emojiMb.toString() + " " + tr("MB"),
                    done = Packs.isAvailable(context, Packs.EMOJI_FONT),
                    text = textColor, sub = subColor
                )
            }

            if (running || finished) {
                Spacer(Modifier.height(14.dp))
                Box(
                    Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50))
                        .background(glassCapsule(dark))
                ) {
                    Box(
                        Modifier.fillMaxWidth(if (finished) 1f else (progress.coerceIn(0, 100)).toFloat() / 100f)
                            .height(4.dp).clip(RoundedCornerShape(50))
                            .background(if (finished) BMKGreen else accent)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (finished) tr("Done") else tr("Downloading…") + " " + progress.toString() + "%",
                    fontSize = 12.5.sp, fontWeight = FontWeight.Medium,
                    color = if (finished) BMKGreen else accent
                )
            }

            Spacer(Modifier.height(16.dp))
            if (!running && !finished) {
                GlassCapsuleButton(tr("Download now"), { start() }, Modifier.fillMaxWidth().height(42.dp), prominent = true)
                Spacer(Modifier.height(8.dp))
                // Not now: this once only. Nothing is written, so it asks again next time.
                GlassCapsuleButton(tr("Not now"), onClose, Modifier.fillMaxWidth().height(40.dp))
                Spacer(Modifier.height(4.dp))
                // Hide for a day: the only choice that is remembered, and only for 24 hours.
                GlassCapsuleButton(tr("Hide for a day"), onHideForDay, Modifier.fillMaxWidth().height(36.dp))
            } else if (finished) {
                GlassCapsuleButton(tr("Done"), onClose, Modifier.fillMaxWidth().height(42.dp), prominent = true)
            }
        }
    }
}

@Composable
private fun NudgeItem(title: String, detail: String, done: Boolean, text: Color, sub: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = text)
            Text(detail, fontSize = 12.sp, color = sub)
        }
        if (done) Text("✓", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = BMKGreen)
    }
}
