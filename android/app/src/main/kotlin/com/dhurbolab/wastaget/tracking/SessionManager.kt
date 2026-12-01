package com.dhurbolab.wastaget.tracking

import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.dhurbolab.wastaget.accessibility.VideoCountEventPayload
import com.dhurbolab.wastaget.overlay.FloatingOverlayController
import com.dhurbolab.wastaget.overlay.InterventionStickerView
import io.flutter.plugin.common.EventChannel
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.random.Random

object SessionManager : ForegroundAppListener {

    private const val TAG = "SessionManager"
    private const val PREFS_CYCLE = "wastaget_cycle_prefs"
    private const val KEY_CYCLE_HOUR = "cycle_start_hour"
    private const val KEY_CYCLE_MINUTE = "cycle_start_minute"
    private const val PREFS_MILESTONES = "wastaget_milestones_prefs"
    private const val KEY_MILESTONE_CYCLE = "milestone_cycle_key"
    private const val KEY_REEL_MILESTONES = "alerted_reel_milestones"
    private const val KEY_TIME_MILESTONES = "alerted_time_milestones"
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    var cycleStartHour: Int = 0
        private set
    var cycleStartMinute: Int = 0
        private set
    private var currentCycleDateKey: String = ""

    private var appContext: Context? = null
    private var dbHelper: SessionDatabaseHelper? = null
    var overlayController: FloatingOverlayController? = null
        private set

    // Tracked package names set by user
    val trackedPackages = CopyOnWriteArraySet<String>()

    // Current active session state
    var activePackage: String? = null
        private set
    var activeAppName: String = ""
        private set
    private var sessionStartWallTime: Long = 0L
    private var sessionStartElapsedRealtime: Long = 0L
    private var currentSessionDurationMs: Long = 0L

    var isFeedActive: Boolean = false
        private set
    var currentFeedType: String? = null
        private set

    // Wellbeing goals
    var dailyTimeGoalMinutes: Int = 120
    var dailyVideoGoal: Int = 100
    val perAppLimits = mutableMapOf<String, Int>() // pkg -> minutes

    private val alertedTimeLimits = mutableSetOf<String>()
    private val alertedVideoLimits = mutableSetOf<String>()

    // Intervention milestones & random surprise tracking
    private val alertedReelMilestones = mutableSetOf<Int>()
    private val alertedTimeMilestones = mutableSetOf<Int>()
    private var lastInterventionTimestampMs: Long = 0L
    private var nextRandomInterventionMinutes: Long = 0L

    // Flutter event sink
    var flutterEventSink: EventChannel.EventSink? = null

    private val handler = Handler(Looper.getMainLooper())
    private var isTimerRunning = false
    private var lastAccessibilityEventTimeMs: Long = 0L

    private val secondTickRunnable = object : Runnable {
        override fun run() {
            if (!isTimerRunning) return

            val nowElapsed = SystemClock.elapsedRealtime()
            if (activePackage != null && sessionStartElapsedRealtime > 0L) {
                currentSessionDurationMs = nowElapsed - sessionStartElapsedRealtime

                val todayDateKey = getTodayDateKey()
                if (currentCycleDateKey.isNotEmpty() && todayDateKey != currentCycleDateKey) {
                    handleCycleRollover(todayDateKey)
                } else if (currentCycleDateKey.isEmpty()) {
                    currentCycleDateKey = todayDateKey
                }

                val helper = dbHelper
                val storedTodayAppMs = if (helper != null) helper.getTodayAppUsageMs(todayDateKey, activePackage!!) else 0L
                val storedTodayTotalMs = if (helper != null) helper.getTodayUsageMs(todayDateKey) else 0L
                val todayAppVideoCount = if (helper != null) helper.getTodayAppVideosCount(todayDateKey, activePackage!!) else 0
                val todayTotalVideoCount = if (helper != null) helper.getTodayVideosCount(todayDateKey) else 0

                val totalTodayAppMs = storedTodayAppMs + currentSessionDurationMs
                val totalTodaySocialMs = storedTodayTotalMs + currentSessionDurationMs

                // Update system overlay
                overlayController?.updateOverlay(
                    packageName = activePackage!!,
                    appName = activeAppName,
                    sessionDurationMs = currentSessionDurationMs,
                    todayAppDurationMs = totalTodayAppMs,
                    todayTotalDurationMs = totalTodaySocialMs,
                    todayAppVideoCount = todayAppVideoCount,
                    todayTotalVideoCount = todayTotalVideoCount,
                    isFeedActive = isFeedActive,
                    feedType = currentFeedType
                )

                // Dispatch state to Flutter EventChannel
                dispatchLiveStateToFlutter(
                    sessionDurationMs = currentSessionDurationMs,
                    todayAppMs = totalTodayAppMs,
                    todayTotalMs = totalTodaySocialMs,
                    todayVideos = todayAppVideoCount
                )

                // Check wellbeing limits
                checkLimits(totalTodayAppMs, totalTodaySocialMs, todayTotalVideoCount)

                // Check intervention sticker milestones & random surprise alerts
                checkInterventionTriggers(totalTodaySocialMs, todayTotalVideoCount)
            }

            handler.postDelayed(this, 1000L)
        }
    }

    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
        if (dbHelper == null) {
            dbHelper = SessionDatabaseHelper(context.applicationContext)
        }
        if (overlayController == null) {
            overlayController = FloatingOverlayController(context.applicationContext)
        }

        // Load saved 24h cycle reset time
        val cyclePrefs = context.applicationContext.getSharedPreferences(PREFS_CYCLE, Context.MODE_PRIVATE)
        cycleStartHour = cyclePrefs.getInt(KEY_CYCLE_HOUR, 0).coerceIn(0, 23)
        cycleStartMinute = cyclePrefs.getInt(KEY_CYCLE_MINUTE, 0).coerceIn(0, 59)
        if (currentCycleDateKey.isEmpty()) {
            currentCycleDateKey = getTodayDateKey()
        }
        loadPersistedMilestones(context.applicationContext)

        // Load saved tracked apps from DB first, or fall back to defaults if empty
        if (trackedPackages.isEmpty()) {
            val saved = dbHelper?.getSelectedTrackedPackages() ?: emptyList()
            if (saved.isNotEmpty()) {
                trackedPackages.addAll(saved)
            } else {
                trackedPackages.addAll(listOf(
                    "com.instagram.android",
                    "com.instagram.lite",
                    "com.facebook.katana",
                    "com.facebook.lite",
                    "com.google.android.youtube",
                    "com.zhiliaoapp.musically",
                    "com.zhiliaoapp.musically.go",
                    "video.like",
                    "com.snapchat.android"
                ))
            }
        }
    }

    fun isPackageTracked(packageName: String): Boolean {
        return if (trackedPackages.isNotEmpty()) {
            trackedPackages.contains(packageName)
        } else {
            com.dhurbolab.wastaget.accessibility.AppDetectionRegistry.isSupportedPackage(packageName)
        }
    }

    fun setOverlayController(controller: FloatingOverlayController) {
        overlayController = controller
    }

    fun onAccessibilityPackageActive(packageName: String) {
        val isSupported = if (trackedPackages.isNotEmpty()) {
            trackedPackages.contains(packageName)
        } else {
            com.dhurbolab.wastaget.accessibility.AppDetectionRegistry.isSupportedPackage(packageName)
        }
        if (!isSupported) return
        lastAccessibilityEventTimeMs = SystemClock.elapsedRealtime()

        if (activePackage != packageName) {
            endCurrentSession("APP_SWITCHED")
            startNewSession(packageName)
        }
    }

    override fun onForegroundAppChanged(packageName: String?) {
        Log.d(TAG, "Foreground app changed to: $packageName")
        if (packageName == null) {
            if (activePackage != null && SystemClock.elapsedRealtime() - lastAccessibilityEventTimeMs < 15000L) {
                // Keep session active; user is currently interacting with or viewing the tracked app
                return
            }
            endCurrentSession("APP_UNKNOWN")
            overlayController?.hideOverlay()
            return
        }

        // Ignore our own app from overlay
        if (packageName == appContext?.packageName) {
            endCurrentSession("OPENED_WASTAGET")
            overlayController?.hideOverlay()
            return
        }

        val isSupported = if (trackedPackages.isNotEmpty()) {
            trackedPackages.contains(packageName)
        } else {
            com.dhurbolab.wastaget.accessibility.AppDetectionRegistry.isSupportedPackage(packageName)
        }

        if (isSupported) {
            // Tracked social media app!
            if (activePackage != packageName) {
                // End previous session if different app
                endCurrentSession("APP_SWITCHED")
                startNewSession(packageName)
            }
        } else {
            // Untracked app (Home launcher, WhatsApp, browser, etc.)
            endCurrentSession("APP_EXITED")
            overlayController?.hideOverlay()
        }
    }

    override fun onDeviceScreenStateChanged(isInteractive: Boolean) {
        if (!isInteractive) {
            Log.d(TAG, "Screen off/non-interactive, pausing active session.")
            endCurrentSession("SCREEN_OFF")
            overlayController?.hideOverlay()
        }
    }

    private fun startNewSession(packageName: String) {
        val todayKey = getTodayDateKey()
        if (currentCycleDateKey.isNotEmpty() && todayKey != currentCycleDateKey) {
            clearDailyAlertState()
            currentCycleDateKey = todayKey
        } else if (currentCycleDateKey.isEmpty()) {
            currentCycleDateKey = todayKey
        }

        activePackage = packageName
        activeAppName = getAppLabel(packageName)
        sessionStartWallTime = System.currentTimeMillis()
        sessionStartElapsedRealtime = SystemClock.elapsedRealtime()
        currentSessionDurationMs = 0L

        Log.i(TAG, "Started session for $packageName ($activeAppName)")
        startTickTimer()
        overlayController?.showOverlay(packageName, activeAppName)
    }

    private fun endCurrentSession(reason: String) {
        val pkg = activePackage ?: return
        val startWall = sessionStartWallTime
        val startElapsed = sessionStartElapsedRealtime
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()

        val durationMs = if (startElapsed > 0L) (nowElapsed - startElapsed) else 0L

        // Save session if lasted at least 1.5 seconds to ignore momentary bounce
        if (durationMs >= 1500L) {
            val sessionId = UUID.randomUUID().toString()
            val dateKey = getCycleDateKey(startWall)
            dbHelper?.insertSession(
                id = sessionId,
                packageName = pkg,
                appName = activeAppName,
                startWall = startWall,
                endWall = nowWall,
                durationMs = durationMs,
                dateKey = dateKey,
                source = "USAGE_EVENTS_MONITOR",
                reason = reason
            )
            Log.i(TAG, "Saved session for $pkg: ${durationMs / 1000}s, reason: $reason")
        }

        activePackage = null
        activeAppName = ""
        sessionStartWallTime = 0L
        sessionStartElapsedRealtime = 0L
        currentSessionDurationMs = 0L
        isFeedActive = false
        currentFeedType = null
        stopTickTimer()

        // Notify Flutter that tracking is inactive
        dispatchSessionEndedToFlutter()
    }

    fun recordVideoCount(event: VideoCountEventPayload) {
        val todayDateKey = getCycleDateKey(event.timestamp)
        if (currentCycleDateKey.isNotEmpty() && todayDateKey != currentCycleDateKey) {
            handleCycleRollover(todayDateKey)
        } else if (currentCycleDateKey.isEmpty()) {
            currentCycleDateKey = todayDateKey
        }

        dbHelper?.insertVideoCountEvent(
            id = event.eventId,
            packageName = event.packageName,
            feedType = event.feedType,
            timestamp = event.timestamp,
            dateKey = todayDateKey,
            method = event.detectionMethod,
            confidence = event.confidenceCategory,
            dedupKey = event.deduplicationKey
        )

        // Immediately update overlay with new video count
        val helper = dbHelper
        val pkg = activePackage ?: event.packageName
        val todayAppVideoCount = if (helper != null) helper.getTodayAppVideosCount(todayDateKey, pkg) else 0
        val todayTotalVideoCount = if (helper != null) helper.getTodayVideosCount(todayDateKey) else 0
        val storedAppMs = if (helper != null) helper.getTodayAppUsageMs(todayDateKey, pkg) else 0L
        val storedTotalMs = if (helper != null) helper.getTodayUsageMs(todayDateKey) else 0L

        overlayController?.updateOverlay(
            packageName = pkg,
            appName = activeAppName.ifEmpty { getAppLabel(pkg) },
            sessionDurationMs = currentSessionDurationMs,
            todayAppDurationMs = storedAppMs + currentSessionDurationMs,
            todayTotalDurationMs = storedTotalMs + currentSessionDurationMs,
            todayAppVideoCount = todayAppVideoCount,
            todayTotalVideoCount = todayTotalVideoCount,
            isFeedActive = isFeedActive,
            feedType = currentFeedType ?: event.feedType
        )

        // Check intervention triggers (reels milestone)
        checkInterventionTriggers(storedTotalMs + currentSessionDurationMs, todayTotalVideoCount)

        // Notify Flutter
        mainHandlerPost {
            try {
                flutterEventSink?.success(mapOf(
                    "type" to "VIDEO_COUNTED",
                    "eventId" to event.eventId,
                    "packageName" to event.packageName,
                    "feedType" to event.feedType,
                    "timestamp" to event.timestamp,
                    "confidence" to event.confidenceCategory
                ))
            } catch (e: Exception) {
                // Flutter sink disconnected
            }
        }
    }

    fun updateFeedStatus(packageName: String, isActive: Boolean, feedType: String?) {
        if (activePackage == packageName) {
            isFeedActive = isActive
            currentFeedType = feedType
        }
    }

    fun notifyAccessibilityStatusChanged(enabled: Boolean) {
        mainHandlerPost {
            try {
                flutterEventSink?.success(mapOf(
                    "type" to "ACCESSIBILITY_STATUS",
                    "enabled" to enabled
                ))
            } catch (e: Exception) {
                // Flutter sink disconnected
            }
        }
    }

    private fun startTickTimer() {
        if (!isTimerRunning) {
            isTimerRunning = true
            handler.post(secondTickRunnable)
        }
    }

    private fun stopTickTimer() {
        isTimerRunning = false
        handler.removeCallbacks(secondTickRunnable)
    }

    private fun checkLimits(todayAppMs: Long, todayTotalMs: Long, todayVideos: Int) {
        val pkg = activePackage ?: return

        // 1. Check total social daily limit
        val totalLimitMs = dailyTimeGoalMinutes * 60 * 1000L
        if (totalLimitMs > 0 && todayTotalMs >= totalLimitMs && !alertedTimeLimits.contains("TOTAL")) {
            alertedTimeLimits.add("TOTAL")
            triggerLimitNotification(
                title = "Daily Social Media Limit Reached!",
                message = "You have used ${todayTotalMs / 60000} minutes of social media today. Time to take a break!"
            )
        }

        // 2. Check per-app limit
        val appLimitMinutes = perAppLimits[pkg] ?: 0
        if (appLimitMinutes > 0) {
            val appLimitMs = appLimitMinutes * 60 * 1000L
            if (todayAppMs >= appLimitMs && !alertedTimeLimits.contains(pkg)) {
                alertedTimeLimits.add(pkg)
                triggerLimitNotification(
                    title = "$activeAppName Limit Reached!",
                    message = "You have reached your daily limit of $appLimitMinutes minutes on $activeAppName."
                )
            }
        }

        // 3. Check video count limit
        if (dailyVideoGoal > 0 && todayVideos >= dailyVideoGoal && !alertedVideoLimits.contains("TOTAL_VIDEOS")) {
            alertedVideoLimits.add("TOTAL_VIDEOS")
            triggerLimitNotification(
                title = "Short Videos Limit Reached!",
                message = "You have watched $todayVideos short videos today! Consider stepping away."
            )
        }
    }

    private fun computeStageLevel(minutesSpent: Int, todayVideos: Int): InterventionStickerView.StageLevel {
        return when {
            minutesSpent >= 90 || todayVideos >= 60 -> InterventionStickerView.StageLevel.CRITICAL
            minutesSpent >= 45 || todayVideos >= 35 -> InterventionStickerView.StageLevel.WARNING
            else -> InterventionStickerView.StageLevel.GENTLE
        }
    }

    private fun checkInterventionTriggers(todayTotalSocialMs: Long, todayVideos: Int) {
        val nowElapsed = SystemClock.elapsedRealtime()
        // Cooldown: at least 90s between intervention popups
        if (nowElapsed - lastInterventionTimestampMs < 90_000L) {
            return
        }

        val minutesSpent = (todayTotalSocialMs / 60000).toInt()
        val actualLevel = computeStageLevel(minutesSpent, todayVideos)

        // 1. Reel Milestone Triggers (15, 35, 60 reels)
        // Only trigger the highest reached & un-alerted milestone, and mark all lower ones as passed
        // so an app restart at e.g. 764 reels never replays 15 -> 35 -> 60 backwards!
        val reelMilestones = listOf(15, 35, 60)
        val unalertedPassedReels = reelMilestones.filter { todayVideos >= it && !alertedReelMilestones.contains(it) }
        if (unalertedPassedReels.isNotEmpty()) {
            val highestMilestone = unalertedPassedReels.last()
            unalertedPassedReels.forEach { alertedReelMilestones.add(it) }
            savePersistedMilestones()
            lastInterventionTimestampMs = nowElapsed
            Log.i(TAG, "Triggered intervention sticker for reel milestone: $highestMilestone reels (actual=$todayVideos, level=$actualLevel)")
            overlayController?.showInterventionSticker(
                level = actualLevel,
                reelsCount = todayVideos,
                totalSocialMediaMs = todayTotalSocialMs
            )
            return
        }

        // 2. Fixed Screen-time Milestone Triggers (Every 30 minutes: 30m, 60m, 90m, 120m...)
        val current30MinBracket = minutesSpent / 30
        if (current30MinBracket > 0 && !alertedTimeMilestones.contains(current30MinBracket)) {
            // Mark all prior 30-min brackets as passed so restarts don't replay earlier hours
            for (b in 1..current30MinBracket) {
                alertedTimeMilestones.add(b)
            }
            savePersistedMilestones()
            lastInterventionTimestampMs = nowElapsed
            Log.i(TAG, "Triggered intervention sticker for screen time bracket: ${current30MinBracket * 30} mins (actual=${minutesSpent}m, level=$actualLevel)")
            overlayController?.showInterventionSticker(
                level = actualLevel,
                reelsCount = todayVideos,
                totalSocialMediaMs = todayTotalSocialMs
            )
            return
        }

        // 3. Random Surprise Time Trigger
        val aiService = appContext?.let { com.dhurbolab.wastaget.ai.OpenRouterAiService.getInstance(it) }
        val isRandomEnabled = aiService?.isRandomTriggerEnabled ?: true
        if (isRandomEnabled) {
            if (nextRandomInterventionMinutes == 0L) {
                nextRandomInterventionMinutes = (minutesSpent + Random.nextLong(12, 22))
            }

            if (minutesSpent >= nextRandomInterventionMinutes && minutesSpent > 5) {
                lastInterventionTimestampMs = nowElapsed
                nextRandomInterventionMinutes = minutesSpent + Random.nextLong(15, 25)

                Log.i(TAG, "Triggered random surprise AI intervention sticker (level=$actualLevel, min=$minutesSpent, reels=$todayVideos)")
                overlayController?.showInterventionSticker(
                    level = actualLevel,
                    reelsCount = todayVideos,
                    totalSocialMediaMs = todayTotalSocialMs
                )
            }
        }
    }

    private fun triggerLimitNotification(title: String, message: String) {
        appContext?.let {
            NotificationHelper.showLimitAlertNotification(it, title, message)
        }
        mainHandlerPost {
            try {
                flutterEventSink?.success(mapOf(
                    "type" to "LIMIT_REACHED",
                    "title" to title,
                    "message" to message
                ))
            } catch (e: Exception) {
                // sink disconnected
            }
        }
    }

    private fun dispatchLiveStateToFlutter(
        sessionDurationMs: Long,
        todayAppMs: Long,
        todayTotalMs: Long,
        todayVideos: Int
    ) {
        mainHandlerPost {
            try {
                flutterEventSink?.success(mapOf(
                    "type" to "TICK",
                    "activePackage" to activePackage,
                    "activeAppName" to activeAppName,
                    "sessionDurationMs" to sessionDurationMs,
                    "todayAppDurationMs" to todayAppMs,
                    "todayTotalDurationMs" to todayTotalMs,
                    "todayVideoCount" to todayVideos,
                    "isFeedActive" to isFeedActive,
                    "feedType" to (currentFeedType ?: "")
                ))
            } catch (e: Exception) {
                // Sink not active
            }
        }
    }

    private fun dispatchSessionEndedToFlutter() {
        mainHandlerPost {
            try {
                flutterEventSink?.success(mapOf(
                    "type" to "SESSION_ENDED"
                ))
            } catch (e: Exception) {
                // sink disconnected
            }
        }
    }

    fun getLiveTrackingState(): Map<String, Any?> {
        val pkg = activePackage
        val todayDateKey = getTodayDateKey()
        val helper = dbHelper
        val storedAppMs = if (pkg != null && helper != null) helper.getTodayAppUsageMs(todayDateKey, pkg) else 0L
        val storedTotalMs = if (helper != null) helper.getTodayUsageMs(todayDateKey) else 0L
        val todayVideos = if (pkg != null && helper != null) helper.getTodayAppVideosCount(todayDateKey, pkg) else 0

        return mapOf(
            "activePackage" to pkg,
            "activeAppName" to activeAppName,
            "sessionDurationMs" to currentSessionDurationMs,
            "todayAppDurationMs" to (storedAppMs + currentSessionDurationMs),
            "todayTotalDurationMs" to (storedTotalMs + currentSessionDurationMs),
            "todayVideoCount" to todayVideos,
            "isFeedActive" to isFeedActive,
            "feedType" to currentFeedType
        )
    }

    private fun getAppLabel(packageName: String): String {
        return try {
            val pm = appContext?.packageManager ?: return packageName
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        } catch (e: Exception) {
            when (packageName) {
                "com.instagram.android" -> "Instagram"
                "com.facebook.katana" -> "Facebook"
                "com.google.android.youtube" -> "YouTube"
                "com.zhiliaoapp.musically" -> "TikTok"
                "video.like" -> "Likee"
                "com.snapchat.android" -> "Snapchat"
                else -> packageName
            }
        }
    }

    fun setCycleStartTime(hour: Int, minute: Int) {
        cycleStartHour = hour.coerceIn(0, 23)
        cycleStartMinute = minute.coerceIn(0, 59)
        appContext?.getSharedPreferences(PREFS_CYCLE, Context.MODE_PRIVATE)
            ?.edit()
            ?.putInt(KEY_CYCLE_HOUR, cycleStartHour)
            ?.putInt(KEY_CYCLE_MINUTE, cycleStartMinute)
            ?.commit()
        val newCycleKey = getTodayDateKey()
        val cycleChanged = newCycleKey != currentCycleDateKey
        currentCycleDateKey = newCycleKey
        if (cycleChanged) {
            appContext?.let { loadPersistedMilestones(it) }
        }

        val pkg = activePackage
        if (pkg != null) {
            if (sessionStartWallTime > 0L && getCycleDateKey(sessionStartWallTime) != newCycleKey) {
                endCurrentSession("CYCLE_TIME_CHANGED")
                startNewSession(pkg)
            } else {
                val helper = dbHelper
                val storedAppMs = helper?.getTodayAppUsageMs(newCycleKey, pkg) ?: 0L
                val storedTotalMs = helper?.getTodayUsageMs(newCycleKey) ?: 0L
                val todayAppVideoCount = helper?.getTodayAppVideosCount(newCycleKey, pkg) ?: 0
                val todayTotalVideoCount = helper?.getTodayVideosCount(newCycleKey) ?: 0
                overlayController?.updateOverlay(
                    packageName = pkg,
                    appName = activeAppName.ifEmpty { getAppLabel(pkg) },
                    sessionDurationMs = currentSessionDurationMs,
                    todayAppDurationMs = storedAppMs + currentSessionDurationMs,
                    todayTotalDurationMs = storedTotalMs + currentSessionDurationMs,
                    todayAppVideoCount = todayAppVideoCount,
                    todayTotalVideoCount = todayTotalVideoCount,
                    isFeedActive = isFeedActive,
                    feedType = currentFeedType
                )
            }
        }
        Log.i(TAG, "Updated 24h cycle start time to %02d:%02d (cycleKey=%s)".format(cycleStartHour, cycleStartMinute, currentCycleDateKey))
    }

    fun getCycleStartTime(): Map<String, Int> {
        return mapOf("hour" to cycleStartHour, "minute" to cycleStartMinute)
    }

    fun clearDailyAlertState() {
        alertedTimeLimits.clear()
        alertedVideoLimits.clear()
        alertedReelMilestones.clear()
        alertedTimeMilestones.clear()
        lastInterventionTimestampMs = 0L
        nextRandomInterventionMinutes = 0L
        currentCycleDateKey = getTodayDateKey()
        appContext?.getSharedPreferences(PREFS_MILESTONES, Context.MODE_PRIVATE)
            ?.edit()
            ?.clear()
            ?.putString(KEY_MILESTONE_CYCLE, currentCycleDateKey)
            ?.apply()
    }

    private fun loadPersistedMilestones(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_MILESTONES, Context.MODE_PRIVATE)
        val savedCycle = prefs.getString(KEY_MILESTONE_CYCLE, "") ?: ""
        if (savedCycle != currentCycleDateKey) {
            alertedReelMilestones.clear()
            alertedTimeMilestones.clear()
            prefs.edit()
                .clear()
                .putString(KEY_MILESTONE_CYCLE, currentCycleDateKey)
                .apply()
            return
        }

        val savedReels = prefs.getStringSet(KEY_REEL_MILESTONES, emptySet()) ?: emptySet()
        savedReels.mapNotNullTo(alertedReelMilestones) { it.toIntOrNull() }

        val savedTimes = prefs.getStringSet(KEY_TIME_MILESTONES, emptySet()) ?: emptySet()
        savedTimes.mapNotNullTo(alertedTimeMilestones) { it.toIntOrNull() }
    }

    private fun savePersistedMilestones() {
        val ctx = appContext ?: return
        ctx.getSharedPreferences(PREFS_MILESTONES, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MILESTONE_CYCLE, currentCycleDateKey)
            .putStringSet(KEY_REEL_MILESTONES, alertedReelMilestones.map { it.toString() }.toSet())
            .putStringSet(KEY_TIME_MILESTONES, alertedTimeMilestones.map { it.toString() }.toSet())
            .apply()
    }

    private fun handleCycleRollover(newCycleKey: String) {
        val pkg = activePackage
        val prevFeedActive = isFeedActive
        val prevFeedType = currentFeedType

        Log.i(TAG, "24h Cycle rollover triggered! $currentCycleDateKey -> $newCycleKey")
        if (pkg != null) {
            endCurrentSession("CYCLE_RESET")
        }
        clearDailyAlertState()
        currentCycleDateKey = newCycleKey

        if (pkg != null) {
            startNewSession(pkg)
            isFeedActive = prevFeedActive
            currentFeedType = prevFeedType
        }

        mainHandlerPost {
            try {
                flutterEventSink?.success(mapOf("type" to "CYCLE_RESET", "cycleKey" to newCycleKey))
            } catch (_: Exception) {}
        }
    }

    fun getCycleDateKey(timestampMs: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = timestampMs
        cal.add(Calendar.HOUR_OF_DAY, -cycleStartHour)
        cal.add(Calendar.MINUTE, -cycleStartMinute)
        return dateFormat.format(cal.time)
    }

    fun getTodayDateKey(): String {
        return getCycleDateKey(System.currentTimeMillis())
    }

    private fun mainHandlerPost(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            handler.post(block)
        }
    }

    fun onServiceDestroyed() {
        endCurrentSession("SERVICE_STOPPED")
        overlayController?.hideOverlay()
        stopTickTimer()
    }
}

