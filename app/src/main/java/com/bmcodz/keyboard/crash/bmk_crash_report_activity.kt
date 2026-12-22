/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.crash

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bmcodz.keyboard.i18n.tr
import com.bmcodz.keyboard.settings.ui.BMKBackClosesOverlay
import com.bmcodz.keyboard.settings.ui.BMKDarkText
import com.bmcodz.keyboard.settings.ui.BMKDarkTextSecondary
import com.bmcodz.keyboard.settings.ui.BMKLightText
import com.bmcodz.keyboard.settings.ui.BMKLightTextSecondary
import com.bmcodz.keyboard.settings.ui.BMKActivityIndicator
import com.bmcodz.keyboard.settings.ui.CompactDialogText
import com.bmcodz.keyboard.settings.ui.GlassCapsuleButton
import com.bmcodz.keyboard.settings.ui.glassCard
import com.bmcodz.keyboard.settings.ui.glassEdge
import com.bmcodz.keyboard.settings.ui.keepTapsInside
import com.bmcodz.keyboard.settings.ui.sendTelegramText
import com.bmcodz.keyboard.settings.ui.tapOutsideToClose
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The question after a crash: sorry, here is what happened, send it to me or not.
 *
 * It runs in its own process (`:crash`) and its own task, so it still draws after the keyboard's
 * process is gone, and it never traps anyone: Back, a tap outside, "Not now" and "Close" all end
 * it. Everything is wrapped so that a failure inside the reporter cannot become a second crash —
 * if anything at all goes wrong it simply finishes (v7.29).
 */
class BMKCrashReportActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val host = this
        try {
            setContent {
                CrashQuestion(onClose = { host.finish() }, onOpenApp = {
                    runCatching {
                        val launch = host.packageManager.getLaunchIntentForPackage(host.packageName)
                        if (launch != null) {
                            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            host.startActivity(launch)
                        }
                    }
                    host.finish()
                })
            }
        } catch (_: Throwable) {
            // The reporter must never be the thing that crashes the app again.
            finish()
        }
    }
}

@Composable
private fun CrashQuestion(onClose: () -> Unit, onOpenApp: () -> Unit) = CompactDialogText {
    // Back closes this, not whatever is behind it.
    BMKBackClosesOverlay(onClose)
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val text = if (dark) BMKDarkText else BMKLightText
    val sub = if (dark) BMKDarkTextSecondary else BMKLightTextSecondary

    // v8.21: nothing is asked of the person who saw the crash. The report goes to the developer on
    // its own, in the background, and the one thing on screen is a way back to the keyboard.
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val log = runCatching { BMKCrashGuard.logFile(context).readText().take(3800) }
                .getOrDefault("")
            if (log.isNotBlank()) {
                val sent = runCatching { sendTelegramText(log) }.getOrDefault(false)
                // Only a report that arrived is thrown away; a failed one stays for the next crash.
                if (sent) runCatching { BMKCrashGuard.logFile(context).delete() }
            }
        }
    }

    Box(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .tapOutsideToClose(onClose)
    ) {
        Column(
            Modifier.align(Alignment.BottomCenter).systemBarsPadding()
                .padding(12.dp).widthIn(max = 440.dp).fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(glassCard(dark).copy(alpha = if (dark) 0.98f else 0.985f))
                .border(0.8.dp, glassEdge(dark), RoundedCornerShape(28.dp))
                .keepTapsInside()
                .padding(20.dp)
        ) {
            // The drag handle every sheet in the app has.
            Box(
                Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (dark) Color(0x33FFFFFF) else Color(0x22000000))
            )
            Spacer(Modifier.height(14.dp))
            Text(tr("Something went wrong."), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = text)
            Spacer(Modifier.height(4.dp))
            Text(
                tr("Sorry, something unexpected went wrong. I am looking into it."),
                fontSize = 14.sp, color = sub
            )
            Spacer(Modifier.height(16.dp))
            GlassCapsuleButton(
                tr("Open BM Keyboard"), onOpenApp,
                Modifier.fillMaxWidth().height(46.dp), prominent = true,
            )
            Spacer(Modifier.height(6.dp))
        }
    }
}
