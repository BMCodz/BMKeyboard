/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard

import android.app.Application
import com.bmcodz.keyboard.crash.BMKCrashGuard

/**
 * The app's process entry point, added for one reason: the crash handler has to be installed
 * before anything else runs. Everything else in the app still initialises where it always did
 * (the keyboard service, the activities, the update job), so this class does nothing but that,
 * and it does it inside a runCatching so a failure there cannot stop the app from starting.
 */
class BMKApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching { BMKCrashGuard.install(this) }
    }
}
