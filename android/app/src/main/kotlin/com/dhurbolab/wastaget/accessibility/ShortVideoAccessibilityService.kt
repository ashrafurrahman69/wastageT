package com.dhurbolab.wastaget.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.dhurbolab.wastaget.tracking.SessionManager

class ShortVideoAccessibilityService : AccessibilityService(), VideoCountListener {

    companion object {
        private const val TAG = "ShortVideoA11yService"
        var isServiceRunning = false
            private set
        var instance: ShortVideoAccessibilityService? = null
            private set
    }

    private lateinit var transitionDetector: VideoTransitionDetector
    private var lastContentChangeMs = 0L
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingSettledRunnable: Runnable? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        isServiceRunning = true

        // Ensure SessionManager (DB, overlay, tracked packages) is always initialized
        // even if Android restarts this service before MainActivity / UsageTrackingService runs.
        SessionManager.init(this)

        transitionDetector = VideoTransitionDetector(this)

        try {
            val info = serviceInfo ?: AccessibilityServiceInfo()
            info.flags = info.flags or
                    AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                    AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                    AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
            info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                    AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or
                    AccessibilityEvent.TYPE_VIEW_SCROLLED or
                    AccessibilityEvent.TYPE_VIEW_SELECTED
            info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            info.notificationTimeout = 80
            serviceInfo = info
        } catch (e: Exception) {
            Log.e(TAG, "Error configuring serviceInfo: ${e.message}")
        }

        Log.i(TAG, "ShortVideoAccessibilityService successfully connected and active.")
        SessionManager.notifyAccessibilityStatusChanged(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val packageName = event.packageName?.toString() ?: return
        if (!AppDetectionRegistry.isSupportedPackage(packageName)) {
            return
        }

        // Ensure SessionManager stays initialized and respect user's tracked app selection
        SessionManager.init(this)
        if (!SessionManager.isPackageTracked(packageName)) {
            return
        }

        // Keep real-time tracking session active for the foreground social media package
        SessionManager.onAccessibilityPackageActive(packageName)

        val eventType = event.eventType
        val now = System.currentTimeMillis()

        // Schedule a post-scroll settled check whenever user swipes or when a scroll-window event is throttled
        if (eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED ||
            eventType == AccessibilityEvent.TYPE_VIEW_SELECTED
        ) {
            scheduleSettledWindowCheck(packageName, 240L)
        }

        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            val minInterval = if (transitionDetector.hasPendingScrollTransition) 120L else 220L
            if (now - lastContentChangeMs < minInterval) {
                scheduleSettledWindowCheck(packageName, 180L)
                return
            }
            lastContentChangeMs = now
        }

        when (eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_SCROLLED,
            AccessibilityEvent.TYPE_VIEW_SELECTED -> {
                val rootNode = findRootNode(packageName, event)
                transitionDetector.processAccessibilityEvent(event, rootNode)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun scheduleSettledWindowCheck(packageName: String, delayMs: Long) {
        pendingSettledRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            if (!isServiceRunning || !::transitionDetector.isInitialized) return@Runnable
            val rootNode = findActivePackageRoot(packageName) ?: return@Runnable
            val syntheticEvent = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED).apply {
                this.packageName = packageName
            }
            try {
                transitionDetector.processAccessibilityEvent(syntheticEvent, rootNode)
            } finally {
                try {
                    syntheticEvent.recycle()
                } catch (_: Exception) {}
            }
        }
        pendingSettledRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun findActivePackageRoot(packageName: String): AccessibilityNodeInfo? {
        try {
            val activeRoot = rootInActiveWindow
            if (activeRoot != null && activeRoot.packageName?.toString() == packageName) {
                return activeRoot
            }
        } catch (_: Exception) {}

        try {
            val windowList = windows
            if (!windowList.isNullOrEmpty()) {
                for (w in windowList) {
                    val root = w.root
                    if (root != null && root.packageName?.toString() == packageName) {
                        return root
                    }
                }
            }
        } catch (_: Exception) {}

        return null
    }

    private fun findRootNode(
        packageName: String,
        event: AccessibilityEvent
    ): AccessibilityNodeInfo? {
        findActivePackageRoot(packageName)?.let { return it }

        try {
            var curr = event.source
            var safety = 0
            while (curr?.parent != null && safety < 35) {
                curr = curr.parent
                safety++
            }
            if (curr != null && curr.packageName?.toString() == packageName) return curr
        } catch (_: Exception) {}

        val activeRoot = try { rootInActiveWindow } catch (_: Exception) { null }
        if (activeRoot != null && activeRoot.packageName?.toString() == packageName) {
            return activeRoot
        }
        val source = event.source
        return if (source != null && source.packageName?.toString() == packageName) source else null
    }

    override fun onInterrupt() {
        Log.w(TAG, "ShortVideoAccessibilityService interrupted.")
    }

    override fun onDestroy() {
        super.onDestroy()
        pendingSettledRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingSettledRunnable = null
        if (::transitionDetector.isInitialized) {
            transitionDetector.onServiceStopped()
        }
        isServiceRunning = false
        instance = null
        SessionManager.notifyAccessibilityStatusChanged(false)
        Log.i(TAG, "ShortVideoAccessibilityService destroyed.")
    }

    override fun onVideoCounted(event: VideoCountEventPayload) {
        Log.d(TAG, "Received confirmed video event: ${event.feedType} (${event.packageName})")
        SessionManager.recordVideoCount(event)
    }

    override fun onFeedStatusChanged(packageName: String, isFeedActive: Boolean, feedType: String?) {
        SessionManager.updateFeedStatus(packageName, isFeedActive, feedType)
    }
}
