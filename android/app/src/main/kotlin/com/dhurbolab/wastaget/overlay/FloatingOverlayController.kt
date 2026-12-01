package com.dhurbolab.wastaget.overlay

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.dhurbolab.wastaget.MainActivity
import java.util.Locale
import kotlin.math.abs

class FloatingOverlayController(private val context: Context) {

    companion object {
        private const val TAG = "FloatingOverlayCtrl"
        private const val PREFS_NAME = "wastaget_overlay_prefs"
        private const val KEY_POS_X = "overlay_x"
        private const val KEY_POS_Y = "overlay_y"
        private const val KEY_SHOW_TOTAL = "overlay_show_total"
        private const val KEY_SHOW_VIDEOS = "overlay_show_videos"
    }

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private var rootOverlayView: FrameLayout? = null
    private var compactView: View? = null
    private var mascotView: WastageMascotView? = null
    private var expandedView: LinearLayout? = null

    // Subviews in expanded mode
    private var tvExpAppName: TextView? = null
    private var tvExpSessionTime: TextView? = null
    private var tvExpTodayAppLabel: TextView? = null
    private var tvExpTodayAppTime: TextView? = null
    private var tvExpAppVideosLabel: TextView? = null
    private var tvExpAppVideos: TextView? = null
    private var tvExpTodayTotalTime: TextView? = null
    private var tvExpTotalVideos: TextView? = null

    private var isExpanded = false
    private var isVisible = false

    private var interventionView: InterventionStickerView? = null
    private var isInterventionVisible = false

    private lateinit var layoutParams: WindowManager.LayoutParams

    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var isDragging = false

    private val dp = { value: Int -> (value * context.resources.displayMetrics.density).toInt() }

    var showTotalTimePreference: Boolean = true
    var showVideoCounterPreference: Boolean = true

    init {
        showTotalTimePreference = prefs.getBoolean(KEY_SHOW_TOTAL, true)
        showVideoCounterPreference = prefs.getBoolean(KEY_SHOW_VIDEOS, true)
    }

    fun hasOverlayPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }

    fun showOverlay(packageName: String, appName: String) {
        if (!hasOverlayPermission()) {
            Log.w(TAG, "Overlay permission not granted; cannot display bubble.")
            return
        }

        Handler(Looper.getMainLooper()).post {
            if (rootOverlayView == null) {
                createOverlayView()
            }

            if (!isVisible && rootOverlayView != null) {
                try {
                    windowManager.addView(rootOverlayView, layoutParams)
                    isVisible = true
                    Log.i(TAG, "Floating overlay attached to window.")
                } catch (e: Exception) {
                    Log.e(TAG, "Error adding overlay view: ${e.message}")
                }
            }

            isExpanded = false
            compactView?.visibility = View.VISIBLE
            expandedView?.visibility = View.GONE
            updateActiveAppLabels(appName)
        }
    }

    fun hideOverlay() {
        Handler(Looper.getMainLooper()).post {
            if (isVisible && rootOverlayView != null) {
                try {
                    windowManager.removeView(rootOverlayView)
                    isVisible = false
                    Log.i(TAG, "Floating overlay detached from window.")
                } catch (e: Exception) {
                    Log.e(TAG, "Error removing overlay view: ${e.message}")
                }
            }
        }
    }

    /**
     * Shows a beautiful centered Intervention Sticker reality-check card on the user's screen.
     * Uses OpenRouter free AI models for dynamic, personalized reality-check messages.
     */
    fun showInterventionSticker(
        level: InterventionStickerView.StageLevel,
        reelsCount: Int,
        totalSocialMediaMs: Long,
        customMessage: String? = null
    ) {
        if (!hasOverlayPermission()) return

        if (customMessage != null) {
            showStickerInternal(level, reelsCount, totalSocialMediaMs, customMessage)
            return
        }

        // Query AI message (with instant cached fallback)
        com.dhurbolab.wastaget.ai.OpenRouterAiService.getInstance(context).getRealityCheckMessage(
            level = level,
            reelsCount = reelsCount,
            timeMs = totalSocialMediaMs
        ) { aiMessage ->
            showStickerInternal(level, reelsCount, totalSocialMediaMs, aiMessage)
        }
    }

    private fun showStickerInternal(
        level: InterventionStickerView.StageLevel,
        reelsCount: Int,
        totalSocialMediaMs: Long,
        message: String
    ) {
        Handler(Looper.getMainLooper()).post {
            if (isInterventionVisible && interventionView != null) {
                return@post
            }

            val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            val stickerParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                overlayType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
            }

            val view = InterventionStickerView(context) {
                hideInterventionSticker()
            }
            view.bindData(level, reelsCount, totalSocialMediaMs, message)
            interventionView = view

            try {
                windowManager.addView(view, stickerParams)
                isInterventionVisible = true
                Log.i(TAG, "Intervention sticker card attached to window: level=$level")
            } catch (e: Exception) {
                Log.e(TAG, "Error showing intervention sticker: ${e.message}")
            }
        }
    }

    fun hideInterventionSticker() {
        Handler(Looper.getMainLooper()).post {
            if (isInterventionVisible && interventionView != null) {
                try {
                    windowManager.removeView(interventionView)
                    Log.i(TAG, "Intervention sticker card dismissed.")
                } catch (e: Exception) {
                    // view detached
                }
                interventionView = null
                isInterventionVisible = false
            }
        }
    }

    fun updateOverlay(
        packageName: String,
        appName: String,
        sessionDurationMs: Long,
        todayAppDurationMs: Long,
        todayTotalDurationMs: Long,
        todayAppVideoCount: Int,
        todayTotalVideoCount: Int,
        isFeedActive: Boolean,
        feedType: String?
    ) {
        if (!isVisible) return

        Handler(Looper.getMainLooper()).post {
            // Always formatted as hr:min:sec (HH:mm:ss)
            val formattedSession = formatDuration(sessionDurationMs)
            val formattedTodayApp = formatDuration(todayAppDurationMs)
            val formattedTodayTotal = formatDuration(todayTotalDurationMs)

            // 1. Update Compact View (Living Mascot Sitting on Counter Capsule)
            mascotView?.timeText = formattedTodayTotal
            mascotView?.videoCount = todayTotalVideoCount
            mascotView?.isFeedActive = isFeedActive

            // 2. Update Expanded View
            updateActiveAppLabels(appName)
            tvExpSessionTime?.text = formattedSession
            tvExpTodayAppTime?.text = formattedTodayApp
            tvExpAppVideos?.text = if (feedType != null) "$todayAppVideoCount ($feedType)" else "$todayAppVideoCount"
            tvExpTodayTotalTime?.text = formattedTodayTotal
            tvExpTotalVideos?.text = "$todayTotalVideoCount"
        }
    }

    private fun updateActiveAppLabels(appName: String) {
        tvExpAppName?.text = appName
        tvExpTodayAppLabel?.text = "Today in $appName"
        tvExpAppVideosLabel?.text = "$appName Videos"
    }

    private fun createOverlayView() {
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val density = context.resources.displayMetrics.density
        val dp = { value: Int -> (value * density).toInt() }

        val displayMetrics = context.resources.displayMetrics
        val screenW = displayMetrics.widthPixels
        val screenH = displayMetrics.heightPixels

        val rawX = prefs.getInt(KEY_POS_X, screenW - dp(105))
        val rawY = prefs.getInt(KEY_POS_Y, dp(180))

        // Ensure overlay is ALWAYS safely within the visible screen area
        val savedX = rawX.coerceIn(dp(4), (screenW - dp(100)).coerceAtLeast(dp(20)))
        val savedY = rawY.coerceIn(dp(40), (screenH - dp(90)).coerceAtLeast(dp(40)))

        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = savedX
            y = savedY
        }

        rootOverlayView = FrameLayout(context).apply {
            setOnTouchListener { _, event ->
                handleTouchEvent(event)
            }
        }

        // =========================================================================
        // 1. Build Compact View (Ultra-Clean Transparent Floating HUD)
        // =========================================================================
        mascotView = WastageMascotView(context)
        compactView = mascotView

        // =========================================================================
        // 2. Build Expanded View (App Detail Card with Transparent Glass Design)
        // =========================================================================
        expandedView = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            visibility = View.GONE

            val bg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(Color.parseColor("#D90A0E17")) // 85% opacity obsidian glass
                setStroke(dp(1), Color.parseColor("#60A5FA")) // Vibrant blue accent border
            }
            background = bg

            // Header Row: App Name + Collapse Icon
            val headerRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL

                tvExpAppName = TextView(context).apply {
                    text = "Social App"
                    setTextColor(Color.WHITE)
                    textSize = 15f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                }
                val nameParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                addView(tvExpAppName, nameParams)

                val btnCollapse = TextView(context).apply {
                    text = "✕"
                    setTextColor(Color.parseColor("#94A3B8"))
                    textSize = 16f
                    setPadding(dp(8), dp(2), dp(8), dp(2))
                    setOnClickListener {
                        toggleExpand(false)
                    }
                }
                addView(btnCollapse)
            }
            addView(headerRow)

            // Divider
            addView(createDivider(dp))

            // --- Section 1: Current App Details ---
            val rowSession = createInfoRow("This Session", "00:00:00").also {
                tvExpSessionTime = it.second
            }
            addView(rowSession.first)

            val rowTodayApp = createInfoRow("Today in App", "00:00:00").also {
                tvExpTodayAppLabel = it.first.getChildAt(0) as TextView
                tvExpTodayAppTime = it.second
            }
            addView(rowTodayApp.first)

            val rowAppVideos = createInfoRow("App Videos", "0").also {
                tvExpAppVideosLabel = it.first.getChildAt(0) as TextView
                tvExpAppVideos = it.second
            }
            addView(rowAppVideos.first)

            // Divider
            addView(createDivider(dp))

            // --- Section 2: Combined Total Social Media ---
            val rowTodayTotal = createInfoRow("Total Social Today", "00:00:00").also {
                tvExpTodayTotalTime = it.second
            }
            addView(rowTodayTotal.first)

            val rowTotalVideos = createInfoRow("Total Videos Today", "0").also {
                tvExpTotalVideos = it.second
            }
            addView(rowTotalVideos.first)

            // Footer Button: Open WastageT Dashboard
            val btnOpenDashboard = TextView(context).apply {
                text = "⚡ Open WastageT Dashboard →"
                setTextColor(Color.WHITE)
                textSize = 12.5f
                setTypeface(null, android.graphics.Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(8), dp(12), dp(8))
                val btnBg = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(20).toFloat()
                    setColor(Color.parseColor("#3038BDF8"))
                    setStroke(dp(1), Color.parseColor("#38BDF8"))
                }
                background = btnBg
                setOnClickListener {
                    val openIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    context.startActivity(openIntent)
                    toggleExpand(false)
                }
            }
            val btnParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
            addView(btnOpenDashboard, btnParams)
        }

        rootOverlayView?.addView(compactView)
        rootOverlayView?.addView(expandedView)
    }

    private fun createDivider(dp: (Int) -> Int): View {
        return View(context).apply {
            setBackgroundColor(Color.parseColor("#26334D"))
            val divParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply {
                topMargin = dp(6)
                bottomMargin = dp(6)
            }
            layoutParams = divParams
        }
    }

    private fun createInfoRow(label: String, initialValue: String): Pair<LinearLayout, TextView> {
        val density = context.resources.displayMetrics.density
        val dp = { value: Int -> (value * density).toInt() }

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(3), 0, dp(3))

            val tvLabel = TextView(context).apply {
                text = label
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 12f
            }
            val labelParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(tvLabel, labelParams)

            val tvVal = TextView(context).apply {
                text = initialValue
                setTextColor(Color.WHITE)
                textSize = 12f
                setTypeface(null, android.graphics.Typeface.BOLD)
            }
            addView(tvVal)
        }
        val tvValRef = row.getChildAt(1) as TextView
        return Pair(row, tvValRef)
    }

    private fun toggleExpand(expand: Boolean) {
        isExpanded = expand
        if (isExpanded) {
            compactView?.visibility = View.GONE
            expandedView?.visibility = View.VISIBLE
        } else {
            expandedView?.visibility = View.GONE
            compactView?.visibility = View.VISIBLE
        }
        try {
            windowManager.updateViewLayout(rootOverlayView, layoutParams)
        } catch (e: Exception) {
            // view layout update
        }
    }

    private fun handleTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                initialX = layoutParams.x
                initialY = layoutParams.y
                initialTouchX = event.rawX
                initialTouchY = event.rawY
                isDragging = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = (event.rawX - initialTouchX).toInt()
                val dy = (event.rawY - initialTouchY).toInt()

                if (abs(dx) > 10 || abs(dy) > 10) {
                    isDragging = true
                }

                if (isDragging) {
                    val displayMetrics = context.resources.displayMetrics
                    val screenWidth = displayMetrics.widthPixels
                    val screenHeight = displayMetrics.heightPixels
                    val viewWidth = rootOverlayView?.width ?: 0
                    val viewHeight = rootOverlayView?.height ?: 0

                    val maxX = (screenWidth - viewWidth.coerceAtLeast(dp(80))).coerceAtLeast(0)
                    val maxY = (screenHeight - viewHeight.coerceAtLeast(dp(36))).coerceAtLeast(0)

                    // Allow free dragging anywhere on screen strictly within visible boundaries
                    layoutParams.x = (initialX + dx).coerceIn(0, maxX)
                    layoutParams.y = (initialY + dy).coerceIn(0, maxY)
                    try {
                        windowManager.updateViewLayout(rootOverlayView, layoutParams)
                    } catch (e: Exception) {
                        // ignore layout update race
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (isDragging) {
                    // Save exact position anywhere the user drops it (no auto-snapping to edges)
                    prefs.edit()
                        .putInt(KEY_POS_X, layoutParams.x)
                        .putInt(KEY_POS_Y, layoutParams.y)
                        .apply()
                } else {
                    // Tap event -> toggle expanded / compact mode!
                    toggleExpand(!isExpanded)
                }
                return true
            }
        }
        return false
    }

    /**
     * Formats duration strictly as hr:min:sec (HH:mm:ss).
     */
    private fun formatDuration(durationMs: Long): String {
        val totalSecs = (durationMs / 1000).coerceAtLeast(0)
        val hours = totalSecs / 3600
        val minutes = (totalSecs % 3600) / 60
        val seconds = totalSecs % 60

        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }
}
