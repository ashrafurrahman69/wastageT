package com.dhurbolab.wastaget

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.NonNull
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dhurbolab.wastaget.accessibility.AppDetectionRegistry
import com.dhurbolab.wastaget.accessibility.ShortVideoAccessibilityService
import com.dhurbolab.wastaget.overlay.FloatingOverlayController
import com.dhurbolab.wastaget.tracking.SessionManager
import com.dhurbolab.wastaget.tracking.UsageAccessManager
import com.dhurbolab.wastaget.tracking.UsageTrackingService
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel
import java.io.ByteArrayOutputStream

class MainActivity : FlutterActivity() {

    companion object {
        private const val METHOD_CHANNEL = "com.dhurbolab.wastaget/tracking"
        private const val EVENT_CHANNEL = "com.dhurbolab.wastaget/tracking_events"
    }

    private lateinit var usageAccessManager: UsageAccessManager
    private lateinit var overlayController: FloatingOverlayController

    override fun configureFlutterEngine(@NonNull flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        usageAccessManager = UsageAccessManager(this)
        SessionManager.init(this)
        overlayController = SessionManager.overlayController ?: FloatingOverlayController(this)

        // 1. Method Channel
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, METHOD_CHANNEL).setMethodCallHandler { call, result ->
            when (call.method) {
                "checkPermissions" -> {
                    val permissions = checkAllPermissions()
                    result.success(permissions)
                }
                "requestUsageAccess" -> {
                    usageAccessManager.openUsageAccessSettings()
                    result.success(true)
                }
                "requestOverlayPermission" -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        ).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        startActivity(intent)
                    }
                    result.success(true)
                }
                "requestAccessibilityPermission" -> {
                    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    startActivity(intent)
                    result.success(true)
                }
                "requestBatteryOptimization" -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        try {
                            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                data = Uri.parse("package:$packageName")
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            startActivity(intent)
                        } catch (e: Exception) {
                            val fallbackIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            startActivity(fallbackIntent)
                        }
                    }
                    result.success(true)
                }
                "requestNotificationPermission" -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
                    }
                    result.success(true)
                }
                "getInstalledApps" -> {
                    Thread {
                        val apps = getInstalledLauncherApps()
                        runOnUiThread {
                            result.success(apps)
                        }
                    }.start()
                }
                "startTrackingService" -> {
                    UsageTrackingService.startService(this)
                    result.success(true)
                }
                "stopTrackingService" -> {
                    UsageTrackingService.stopService(this)
                    result.success(true)
                }
                "isTrackingActive" -> {
                    result.success(UsageTrackingService.isServiceRunning)
                }
                "updateTrackedApps" -> {
                    val packages = call.argument<List<String>>("packages") ?: emptyList()
                    if (packages.isNotEmpty()) {
                        SessionManager.trackedPackages.clear()
                        SessionManager.trackedPackages.addAll(packages)
                    }
                    result.success(true)
                }
                "testShowOverlay" -> {
                    SessionManager.overlayController?.showOverlay("com.facebook.katana", "Facebook")
                    SessionManager.overlayController?.updateOverlay(
                        packageName = "com.facebook.katana",
                        appName = "Facebook",
                        sessionDurationMs = 125000L,
                        todayAppDurationMs = 345000L,
                        todayTotalDurationMs = 780000L,
                        todayAppVideoCount = 5,
                        todayTotalVideoCount = 14,
                        isFeedActive = true,
                        feedType = "Reels"
                    )
                    result.success(true)
                }
                "testShowInterventionSticker" -> {
                    val levelStr = call.argument<String>("level") ?: "GENTLE"
                    val reels = (call.argument<Number>("reels"))?.toInt() ?: 15
                    val timeMs = (call.argument<Number>("timeMs"))?.toLong() ?: 1800000L
                    val level = when (levelStr) {
                        "WARNING" -> com.dhurbolab.wastaget.overlay.InterventionStickerView.StageLevel.WARNING
                        "CRITICAL" -> com.dhurbolab.wastaget.overlay.InterventionStickerView.StageLevel.CRITICAL
                        else -> com.dhurbolab.wastaget.overlay.InterventionStickerView.StageLevel.GENTLE
                    }
                    SessionManager.overlayController?.showInterventionSticker(
                        level = level,
                        reelsCount = reels,
                        totalSocialMediaMs = timeMs
                    )
                    result.success(true)
                }
                "updateGoals" -> {
                    val timeGoal = call.argument<Int>("dailyTimeGoalMinutes") ?: 120
                    val videoGoal = call.argument<Int>("dailyVideoGoal") ?: 100
                    val limitsMap = call.argument<Map<String, Int>>("perAppLimits") ?: emptyMap()

                    SessionManager.dailyTimeGoalMinutes = timeGoal
                    SessionManager.dailyVideoGoal = videoGoal
                    SessionManager.perAppLimits.clear()
                    SessionManager.perAppLimits.putAll(limitsMap)
                    result.success(true)
                }
                "getLiveTrackingState" -> {
                    result.success(SessionManager.getLiveTrackingState())
                }
                "setCycleStartTime" -> {
                    val hour = (call.argument<Number>("hour"))?.toInt() ?: 0
                    val minute = (call.argument<Number>("minute"))?.toInt() ?: 0
                    SessionManager.setCycleStartTime(hour, minute)
                    result.success(true)
                }
                "getCycleStartTime" -> {
                    result.success(SessionManager.getCycleStartTime())
                }
                "clearNativeTrackingState" -> {
                    SessionManager.clearDailyAlertState()
                    result.success(true)
                }
                "setStickerLanguage" -> {
                    val lang = call.argument<String>("language") ?: "en"
                    com.dhurbolab.wastaget.ai.OpenRouterAiService.getInstance(this).stickerLanguage = lang
                    result.success(true)
                }
                "getStickerLanguage" -> {
                    result.success(com.dhurbolab.wastaget.ai.OpenRouterAiService.getInstance(this).stickerLanguage)
                }
                "triggerNativeLimitNotification" -> {
                    val title = call.argument<String>("title") ?: "Limit Reached"
                    val message = call.argument<String>("message") ?: "Time to take a break!"
                    com.dhurbolab.wastaget.tracking.NotificationHelper.showLimitAlertNotification(this, title, message)
                    result.success(true)
                }
                else -> result.notImplemented()
            }
        }

        // 2. Event Channel for live tracking ticks and reel events
        EventChannel(flutterEngine.dartExecutor.binaryMessenger, EVENT_CHANNEL).setStreamHandler(
            object : EventChannel.StreamHandler {
                override fun onListen(arguments: Any?, events: EventChannel.EventSink?) {
                    SessionManager.flutterEventSink = events
                }

                override fun onCancel(arguments: Any?) {
                    SessionManager.flutterEventSink = null
                }
            }
        )
    }

    override fun onDestroy() {
        SessionManager.flutterEventSink = null
        super.onDestroy()
    }

    private fun checkAllPermissions(): Map<String, Boolean> {
        val hasUsage = usageAccessManager.hasUsageAccessPermission()
        val hasOverlay = overlayController.hasOverlayPermission()
        val hasAccessibility = ShortVideoAccessibilityService.isServiceRunning

        val hasNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(this).areNotificationsEnabled()
        }

        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isBatteryIgnored = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && powerManager != null) {
            powerManager.isIgnoringBatteryOptimizations(packageName)
        } else {
            true
        }

        return mapOf(
            "usageAccess" to hasUsage,
            "overlay" to hasOverlay,
            "accessibility" to hasAccessibility,
            "notifications" to hasNotifications,
            "batteryOptimizationIgnored" to isBatteryIgnored
        )
    }

    private fun getInstalledLauncherApps(): List<Map<String, Any>> {
        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolveInfos = pm.queryIntentActivities(mainIntent, 0)
        val knownSocialPackages = setOf(
            "com.instagram.android",
            "com.instagram.lite",
            "com.facebook.katana",
            "com.facebook.lite",
            "com.google.android.youtube",
            "com.zhiliaoapp.musically",
            "com.zhiliaoapp.musically.go",
            "video.like",
            "com.snapchat.android",
            "com.twitter.android",
            "com.reddit.frontpage",
            "com.pinterest",
            "com.linkedin.android",
            "org.telegram.messenger",
            "com.whatsapp"
        )

        val appList = mutableListOf<Map<String, Any>>()
        val seenPackages = mutableSetOf<String>()

        for (resolveInfo in resolveInfos) {
            val pkg = resolveInfo.activityInfo.packageName
            if (pkg == packageName || seenPackages.contains(pkg)) continue
            seenPackages.add(pkg)

            val appName = resolveInfo.loadLabel(pm).toString()
            val isKnownSocial = knownSocialPackages.contains(pkg) ||
                    appName.contains("social", ignoreCase = true) ||
                    appName.contains("video", ignoreCase = true) ||
                    appName.contains("tube", ignoreCase = true)

            val adapter = AppDetectionRegistry.getAdapter(pkg)
            val reelsSupported = adapter?.isReelsSupported ?: false
            val isExperimental = adapter?.isExperimental ?: false

            // Extract icon bytes as compressed PNG
            val iconDrawable = resolveInfo.loadIcon(pm)
            val iconBytes = drawableToByteArray(iconDrawable)

            appList.add(
                mapOf(
                    "packageName" to pkg,
                    "appName" to appName,
                    "isSocialCandidate" to isKnownSocial,
                    "reelsSupported" to reelsSupported,
                    "isExperimental" to isExperimental,
                    "iconBytes" to (iconBytes ?: ByteArray(0))
                )
            )
        }

        // Sort: known social media apps first, then alphabetically
        appList.sortWith(compareByDescending<Map<String, Any>> { it["isSocialCandidate"] as Boolean }
            .thenBy { it["appName"] as String })

        return appList
    }

    private fun drawableToByteArray(drawable: Drawable): ByteArray? {
        return try {
            val bitmap = if (drawable is BitmapDrawable && drawable.bitmap != null) {
                drawable.bitmap
            } else {
                val width = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else 96
                val height = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else 96
                val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                drawable.setBounds(0, 0, canvas.width, canvas.height)
                drawable.draw(canvas)
                bmp
            }

            // Downscale to 72x72 to avoid heavy memory transfer over platform channel
            val scaledBmp = Bitmap.createScaledBitmap(bitmap, 72, 72, true)
            val stream = ByteArrayOutputStream()
            scaledBmp.compress(Bitmap.CompressFormat.PNG, 90, stream)
            stream.toByteArray()
        } catch (e: Exception) {
            null
        }
    }
}
