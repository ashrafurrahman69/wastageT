package com.dhurbolab.wastaget.tracking

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.util.Log

class UsageAccessManager(private val context: Context) {

    private val usageStatsManager =
        context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager

    fun hasUsageAccessPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun openUsageAccessSettings() {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }

    /**
     * Determines the currently active foreground application package using UsageEvents.
     */
    fun getForegroundAppPackage(): String? {
        val manager = usageStatsManager ?: return null
        val now = System.currentTimeMillis()
        val events = manager.queryEvents(now - 10 * 60 * 1000L, now)
        val event = UsageEvents.Event()

        var currentForegroundPackage: String? = null
        var lastResumedPackage: String? = null
        var lastEventTime = 0L

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    currentForegroundPackage = event.packageName
                    lastResumedPackage = event.packageName
                    lastEventTime = event.timeStamp
                }
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> {
                    if (event.packageName == currentForegroundPackage) {
                        currentForegroundPackage = null
                    }
                }
            }
        }

        // Return current active package or most recent resumed package
        if (currentForegroundPackage != null) {
            return currentForegroundPackage
        }
        if (lastResumedPackage != null && (now - lastEventTime) < 60000L) {
            return lastResumedPackage
        }

        // Fallback: queryUsageStats for top app
        val stats = manager.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY,
            now - 120000L,
            now
        )
        val topApp = stats.maxByOrNull { it.lastTimeUsed }
        return topApp?.packageName
    }
}
