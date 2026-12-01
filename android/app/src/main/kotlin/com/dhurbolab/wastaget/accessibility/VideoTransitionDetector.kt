package com.dhurbolab.wastaget.accessibility

import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.text.SimpleDateFormat
import java.util.*

data class VideoCountEventPayload(
    val eventId: String,
    val packageName: String,
    val feedType: String,
    val timestamp: Long,
    val localDateKey: String,
    val detectionMethod: String,
    val confidenceCategory: String, // "CONFIRMED", "PROBABLE", "EXPERIMENTAL"
    val deduplicationKey: String
)

interface VideoCountListener {
    fun onVideoCounted(event: VideoCountEventPayload)
    fun onFeedStatusChanged(packageName: String, isFeedActive: Boolean, feedType: String?)
}

class VideoTransitionDetector(
    private val listener: VideoCountListener
) {
    companion object {
        private const val TAG = "VideoTransitionDetector"
        private const val MIN_DWELL_TIME_MS = 750L // 750ms dwell confirms genuine video view
        private const val AMBIGUOUS_EXIT_GRACE_MS = 3500L // Hold during loading/playback transitions
        private const val CANDIDATE_SETTLE_PROTECT_MS = 650L // Protect pending candidate from 1-frame scroll bounce
        private const val DEDUP_SUPPRESS_WINDOW_MS = 45_000L // Suppress identical video replays within 45s
        private const val SCROLL_GESTURE_WINDOW_MS = 2_500L // Recent scroll/selection window

        private val GENERIC_SIG_PREFIXES = setOf("fb", "yt", "tt", "ig", "snap", "likee")
    }

    private val feedDetector = FeedDetector()
    private val mainHandler = Handler(Looper.getMainLooper())

    // Currently confirmed video signature displayed on screen (LOCKED state)
    private var confirmedSignature: String? = null
    private var lastConfirmedTimestampMs: Long = 0L

    // Candidate video signature undergoing the dwell timer test
    private var candidateSignature: String? = null
    private var candidateStartTimeMs: Long = 0L

    // Timestamp of most recent scroll/swipe/window-change gesture
    private var lastScrollGestureTimeMs: Long = 0L

    // Used by accessibility service throttling to accelerate post-scroll checks
    val hasPendingScrollTransition: Boolean
        get() = (System.currentTimeMillis() - lastScrollGestureTimeMs) < 2000L

    private var currentPackage: String? = null
    private var isFeedActive = false
    private var lastFeedActiveTimestamp = 0L
    private var pendingConfirmationRunnable: Runnable? = null
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    // Cache to suppress duplicate triggers on the exact same video within 45 seconds
    private val recentConfirmedSignatures = object : LinkedHashMap<String, Long>(40, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean {
            return size > 40
        }
    }

    fun processAccessibilityEvent(
        event: AccessibilityEvent,
        rootNode: AccessibilityNodeInfo?
    ) {
        val packageName = event.packageName?.toString() ?: return
        if (!AppDetectionRegistry.isSupportedPackage(packageName)) {
            return
        }

        val eventType = event.eventType
        val nowMs = System.currentTimeMillis()

        // 1. Package change detection
        if (currentPackage != packageName) {
            currentPackage = packageName
            resetVideoState()
        }

        // 2. Record gesture timestamps BEFORE feed evaluation so enter/swipe frames carry scroll context
        when (eventType) {
            AccessibilityEvent.TYPE_VIEW_SCROLLED,
            AccessibilityEvent.TYPE_VIEW_SELECTED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                lastScrollGestureTimeMs = nowMs
            }
        }

        // 3. Feed Detection (Reels / Shorts screen active check)
        val feedResult = feedDetector.detectFeed(packageName, rootNode, event)
        if (feedResult.isFeedActive) {
            lastFeedActiveTimestamp = nowMs
            if (!isFeedActive) {
                isFeedActive = true
                lastScrollGestureTimeMs = nowMs
                Log.i(TAG, "Entered short-video feed on $packageName (${feedResult.feedType})")
            }
            listener.onFeedStatusChanged(packageName, true, feedResult.feedType ?: "Short Video")
        } else {
            // If definitively on News Feed, Home browse, Search, Inbox, or Profile -> exit IMMEDIATELY
            if (feedResult.isExplicitlyNonFeed) {
                if (isFeedActive) {
                    isFeedActive = false
                    Log.i(TAG, "Exited short-video feed on $packageName (explicit non-video surface)")
                    listener.onFeedStatusChanged(packageName, false, null)
                    resetVideoState()
                }
                return
            }

            // Ambiguous frame (e.g. loading spinner / transient animation between swipes):
            // Keep confirmed state briefly for AMBIGUOUS_EXIT_GRACE_MS so we don't double-count the same reel
            if (isFeedActive && (nowMs - lastFeedActiveTimestamp) > AMBIGUOUS_EXIT_GRACE_MS) {
                isFeedActive = false
                Log.i(TAG, "Exited short-video feed on $packageName (grace timeout)")
                listener.onFeedStatusChanged(packageName, false, null)
                resetVideoState()
            }
            return
        }

        if (!isFeedActive) {
            return
        }

        val adapter = AppDetectionRegistry.getAdapter(packageName) ?: return

        // 4. ADVERTISEMENT / SPONSORED FILTER:
        if (adapter.isAdvertisement(rootNode, event)) {
            Log.i(TAG, "Skipping advertisement/sponsored item on ${adapter.appName}")
            cancelPendingCandidate()
            return
        }

        // 5. Extract video signature from visible on-screen nodes
        val signature = adapter.extractVideoSignature(rootNode, event)
        if (signature == null) {
            return
        }

        // 6. If the signature matches the ALREADY CONFIRMED video:
        // If we just started evaluating a new candidate (< 650ms), treat a 1-frame bounce-back as
        // mid-scroll animation jitter rather than cancelling the new video's dwell timer.
        if (signature == confirmedSignature) {
            if (candidateSignature != null && (nowMs - candidateStartTimeMs) < CANDIDATE_SETTLE_PROTECT_MS) {
                return
            }
            cancelPendingCandidate()
            return
        }

        // 7. Same-video late-render / UI-mutation guard:
        // If confirmedSignature and the new signature share the SAME real creator (e.g. caption finished loading
        // or user tapped "See more") AND there was no scroll gesture (or confirmed < 3s ago), update in-place
        // instead of counting the same video twice!
        val activeConfirmed = confirmedSignature
        if (activeConfirmed != null) {
            val prevCreator = extractRealCreatorPrefix(activeConfirmed)
            val newCreator = extractRealCreatorPrefix(signature)
            val recentGesture = (nowMs - lastScrollGestureTimeMs) <= SCROLL_GESTURE_WINDOW_MS
            val justConfirmed = (nowMs - lastConfirmedTimestampMs) < 3000L

            if (prevCreator != null && prevCreator == newCreator && !recentGesture && justConfirmed) {
                Log.d(TAG, "In-place signature refinement for $prevCreator: $activeConfirmed -> $signature (not double-counting)")
                confirmedSignature = signature
                recentConfirmedSignatures[signature] = nowMs
                cancelPendingCandidate()
                return
            }
        }

        // 8. Check recent deduplication cache: if this exact video was confirmed < 45 seconds ago, ignore
        val lastSeen = recentConfirmedSignatures[signature]
        if (lastSeen != null && (nowMs - lastSeen) < DEDUP_SUPPRESS_WINDOW_MS) {
            if (candidateSignature != null && (nowMs - candidateStartTimeMs) < CANDIDATE_SETTLE_PROTECT_MS) {
                return
            }
            // Update confirmedSignature back to this video so it locks again
            confirmedSignature = signature
            cancelPendingCandidate()
            return
        }

        // If this signature is already being evaluated as a candidate, let its dwell timer complete
        if (signature == candidateSignature) {
            return
        }

        // 9. New video candidate identified!
        Log.i(TAG, "New video candidate: $signature on ${adapter.appName}")

        val oldCandidate = candidateSignature
        val oldCreator = oldCandidate?.let { extractRealCreatorPrefix(it) }
        val newCreator = extractRealCreatorPrefix(signature)
        val isSameCreatorCandidate = oldCreator != null && oldCreator == newCreator

        pendingConfirmationRunnable?.let {
            mainHandler.removeCallbacks(it)
            pendingConfirmationRunnable = null
        }

        val hasRecentScroll = (nowMs - lastScrollGestureTimeMs) <= SCROLL_GESTURE_WINDOW_MS
        if (candidateStartTimeMs == 0L || (hasRecentScroll && !isSameCreatorCandidate) || !isSameCreatorCandidate) {
            candidateStartTimeMs = nowMs
        }
        candidateSignature = signature

        val remainingDelayMs = (MIN_DWELL_TIME_MS - (nowMs - candidateStartTimeMs)).coerceIn(250L, MIN_DWELL_TIME_MS)

        val candidateRunnable = Runnable {
            if ((candidateSignature == signature || (isSameCreatorCandidate && candidateSignature != null)) && isFeedActive) {
                val finalSig = candidateSignature ?: signature
                val countTimestamp = System.currentTimeMillis()

                // Final safety dedup check before recording
                val recentTs = recentConfirmedSignatures[finalSig]
                if (recentTs != null && (countTimestamp - recentTs) < DEDUP_SUPPRESS_WINDOW_MS) {
                    confirmedSignature = finalSig
                    candidateSignature = null
                    candidateStartTimeMs = 0L
                    return@Runnable
                }

                confirmedSignature = finalSig
                lastConfirmedTimestampMs = countTimestamp
                candidateSignature = null
                candidateStartTimeMs = 0L

                val dateKey = com.dhurbolab.wastaget.tracking.SessionManager.getCycleDateKey(countTimestamp)
                val dedupKey = "${packageName}_${finalSig}_${countTimestamp / 30000}"
                recentConfirmedSignatures[finalSig] = countTimestamp

                val feedType = adapter.getFeedType()
                val confidence = if (adapter.isExperimental) "EXPERIMENTAL" else "CONFIRMED"

                val payload = VideoCountEventPayload(
                    eventId = UUID.randomUUID().toString(),
                    packageName = packageName,
                    feedType = feedType,
                    timestamp = countTimestamp,
                    localDateKey = dateKey,
                    detectionMethod = "ACCESSIBILITY_FINGERPRINT_TRANSITION",
                    confidenceCategory = confidence,
                    deduplicationKey = dedupKey
                )

                Log.i(TAG, ">>> VIDEO COUNT CONFIRMED: $feedType ($packageName), signature: $finalSig")
                listener.onVideoCounted(payload)
            }
        }

        pendingConfirmationRunnable = candidateRunnable
        mainHandler.postDelayed(candidateRunnable, remainingDelayMs)
    }

    /**
     * Extracts the creator handle prefix from a signature ONLY if it represents a real creator
     * (i.e. excludes generic platform prefixes like "fb", "yt", "tt", "ig", "snap", "likee").
     */
    private fun extractRealCreatorPrefix(signature: String): String? {
        if (!signature.contains("_")) return null
        val prefix = signature.substringBefore("_")
        if (prefix.length < 3 || GENERIC_SIG_PREFIXES.contains(prefix)) {
            return null
        }
        return prefix
    }

    private fun cancelPendingCandidate() {
        pendingConfirmationRunnable?.let {
            mainHandler.removeCallbacks(it)
            pendingConfirmationRunnable = null
        }
        candidateSignature = null
        candidateStartTimeMs = 0L
    }

    private fun resetVideoState() {
        cancelPendingCandidate()
        confirmedSignature = null
        lastConfirmedTimestampMs = 0L
        candidateSignature = null
        lastScrollGestureTimeMs = 0L
        isFeedActive = false
    }

    fun onServiceStopped() {
        resetVideoState()
        recentConfirmedSignatures.clear()
        lastFeedActiveTimestamp = 0L
    }
}
