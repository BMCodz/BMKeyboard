/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.crash

import android.content.Context
import android.content.Intent
import android.os.Looper
import com.bmcodz.keyboard.settings.ui.reportMetadata
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Catches a crash, writes it down, and puts a question in front of the person who saw it.
 *
 * Nothing is sent on its own: the report is written to the app's cache and the person is asked,
 * once, whether it should go to the developer. The activity that asks lives in its own process
 * (`:crash`, set in the manifest) because this one is about to be killed — an activity in a dying
 * process would never get to draw (v7.29).
 */
object BMKCrashGuard {

    private const val PREFS = "bmk_crash"
    private const val KEY_SIGNATURE = "last_signature"
    private const val KEY_SHOWN_AT = "last_shown_at"
    /** The same crash twice inside this window writes a log but does not ask again. */
    private const val LOOP_WINDOW_MS = 30_000L
    private const val LOG_NAME = "last_crash.txt"

    /** Installs the handler. Called once, from [com.bmcodz.keyboard.BMKApplication]. */
    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // Everything here is best-effort: a failure while reporting a failure must not change
            // what happens next, which is the previous handler doing its normal work.
            runCatching { record(app, thread, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    /** The file the report was written to. The activity reads it; nothing else does. */
    fun logFile(context: Context): File = File(File(context.cacheDir, "crash"), LOG_NAME)

    private fun record(context: Context, thread: Thread, error: Throwable) {
        val text = buildLog(context, thread, error)
        runCatching {
            val file = logFile(context)
            file.parentFile?.mkdirs()
            file.writeText(text)
        }
        // A permission the user denied, or a security refusal from the platform, is their phone
        // being their phone rather than a bug in the app: it is written down but not asked about.
        if (error is SecurityException) return
        if (askedRecently(context, error)) return
        startReportActivity(context)
    }

    /** One report per crash, and not the same one twice in a row within the window. */
    private fun askedRecently(context: Context, error: Throwable): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val signature = signatureOf(error)
        val now = System.currentTimeMillis()
        val sameAndRecent = prefs.getString(KEY_SIGNATURE, null) == signature &&
            now - prefs.getLong(KEY_SHOWN_AT, 0L) < LOOP_WINDOW_MS
        prefs.edit().putString(KEY_SIGNATURE, signature).putLong(KEY_SHOWN_AT, now).apply()
        return sameAndRecent
    }

    /** The exception plus where it happened: enough to tell two crashes apart, short enough to store. */
    fun signatureOf(error: Throwable): String {
        val where = error.stackTrace.take(3)
            .joinToString("|") { "${it.className}.${it.methodName}:${it.lineNumber}" }
        return error.javaClass.name + "|" + where
    }

    private fun buildLog(context: Context, thread: Thread, error: Throwable): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val onMain = Looper.getMainLooper().thread === thread
        return buildString {
            appendLine(reportMetadata(context))
            appendLine("Thread: ${thread.name} (${if (onMain) "foreground" else "background"})")
            appendLine()
            append(trace)
        }
    }

    private fun startReportActivity(context: Context) {
        runCatching {
            context.startActivity(
                Intent(context, BMKCrashReportActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
