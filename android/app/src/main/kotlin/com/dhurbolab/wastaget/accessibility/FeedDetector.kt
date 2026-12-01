package com.dhurbolab.wastaget.accessibility

import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class FeedDetector {
    fun detectFeed(
        packageName: String,
        rootNode: AccessibilityNodeInfo?,
        event: AccessibilityEvent
    ): FeedResult {
        val adapter = AppDetectionRegistry.getAdapter(packageName)
            ?: return FeedResult(
                isFeedActive = false,
                isExplicitlyNonFeed = true,
                feedType = null,
                isExperimental = false
            )

        val isNonFeed = adapter.isExplicitlyNonFeed(rootNode, event)
        if (isNonFeed) {
            return FeedResult(
                isFeedActive = false,
                isExplicitlyNonFeed = true,
                feedType = null,
                isExperimental = adapter.isExperimental
            )
        }

        val isActive = adapter.isShortVideoFeed(rootNode, event)
        return FeedResult(
            isFeedActive = isActive,
            isExplicitlyNonFeed = false,
            feedType = if (isActive) adapter.getFeedType() else null,
            isExperimental = adapter.isExperimental
        )
    }
}

data class FeedResult(
    val isFeedActive: Boolean,
    val isExplicitlyNonFeed: Boolean = false,
    val feedType: String?,
    val isExperimental: Boolean
)
