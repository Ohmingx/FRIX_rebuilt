package com.example.frictionapp

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process

object UsageStatsHelper {
    private const val TAG = "UsageStatsHelper"

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun isInstagramForeground(context: Context): Boolean {
        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return false

        val endTime = System.currentTimeMillis()
        val startTime = endTime - 1_800_000L
        val events = usageStatsManager.queryEvents(startTime, endTime) ?: return false

        val event = UsageEvents.Event()
        var lastResumedTime = 0L
        var lastPausedTime = 0L
        var lastResumedPackage: String? = null
        var lastPausedPackage: String? = null

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    lastResumedPackage = pkg
                    lastResumedTime = event.timeStamp
                }
                UsageEvents.Event.ACTIVITY_PAUSED -> {
                    lastPausedPackage = pkg
                    lastPausedTime = event.timeStamp
                }
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.KEYGUARD_SHOWN -> {
                    if (event.timeStamp >= lastResumedTime) {
                        lastResumedPackage = null
                    }
                }
            }
        }

        if (lastResumedPackage == Constants.INSTAGRAM_PACKAGE) {
            return lastPausedPackage != Constants.INSTAGRAM_PACKAGE ||
                lastPausedTime < lastResumedTime
        }

        if (lastResumedPackage == null) {
            val stats = usageStatsManager.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY,
                endTime - 10_000L,
                endTime
            )
            if (!stats.isNullOrEmpty()) {
                val mostRecent = stats.maxByOrNull { it.lastTimeUsed }
                if (mostRecent != null &&
                    mostRecent.packageName == Constants.INSTAGRAM_PACKAGE &&
                    endTime - mostRecent.lastTimeUsed < 5_000L
                ) {
                    return true
                }
            }
        }

        return false
    }
}
