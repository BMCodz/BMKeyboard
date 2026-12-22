/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * Battery-friendly background auto-update: runs at most every 12 h, only with network,
 * only when the battery isn't low, and (by default) only on unmetered Wi-Fi.
 */
class BMKUpdateJobService : JobService() {

    companion object {
        private const val JOB_ID = 4200
        private const val TAG = "BMKUpdateJobService"

        /** Schedules or cancels the periodic job to match the user's toggle. Cheap to call often. */
        fun sync(context: Context) {
            val prefs = KeyboardPreferences(context)
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            if (!prefs.autoUpdateEnabled) {
                scheduler.cancel(JOB_ID)
                return
            }
            val network = if (prefs.autoUpdateWifiOnly) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY
            val existing = scheduler.getPendingJob(JOB_ID)
            if (existing != null && existing.networkType == network) return
            val job = JobInfo.Builder(JOB_ID, ComponentName(context, BMKUpdateJobService::class.java))
                .setRequiredNetworkType(network)
                .setRequiresBatteryNotLow(true)
                .setPersisted(true)
                .setPeriodic(TimeUnit.HOURS.toMillis(12), TimeUnit.HOURS.toMillis(2))
                .build()
            try {
                scheduler.schedule(job)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to schedule update job", e)
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val prefs = KeyboardPreferences(this)
        if (!prefs.autoUpdateEnabled) return false
        work = scope.launch {
            try {
                val info = AppUpdateChecker.checkBlocking(AppUpdateChecker.currentVersionName(this@BMKUpdateJobService), AppUpdateChecker.isDebugBuild(this@BMKUpdateJobService))
                prefs.lastKnownLatestVersion = info.latestVersion
                prefs.lastUpdateCheckAt = System.currentTimeMillis()
                // Nothing is downloaded here. The job says an update is out; the tap opens Settings,
                // where the notice carries the link the owner put in update.json and the browser
                // does the rest (v7.13: no APK ever arrives behind the user's back).
                if (info.hasUpdate) {
                    UpdateNotifier.notifyUpdateAvailable(
                        this@BMKUpdateJobService,
                        Intent(this@BMKUpdateJobService, BMKSettingsActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Background update check failed: ${e.message}")
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true // retry later
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
