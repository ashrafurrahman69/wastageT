package com.dhurbolab.wastaget.accessibility.adapters

import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class LikeeAdapter : AppAdapter {
    override val packageName: String = "video.like"
    override val appName: String = "Likee"
    override val isExperimental: Boolean = true
    override val isReelsSupported: Boolean = true

    override fun isExplicitlyNonFeed(rootNode: AccessibilityNodeInfo?, event: AccessibilityEvent): Boolean {
        if (rootNode == null) return false
        return hasMatchingNode(rootNode, listOf("live_room", "comment_dialog", "chat_window"), getScreenBounds(rootNode))
    }

    override fun isShortVideoFeed(rootNode: AccessibilityNodeInfo?, event: AccessibilityEvent): Boolean {
        if (rootNode == null) return false

        val screenBounds = getScreenBounds(rootNode)
        if (hasMatchingNode(rootNode, listOf("live_room", "comment_dialog", "chat_window"), screenBounds)) {
            return false
        }

        val likeeIndicators = listOf(
            "video_player",
            "video_feed",
            "view_pager",
            "main_view_pager"
        )
        return hasMatchingNode(rootNode, likeeIndicators, screenBounds)
    }

    override fun extractVideoSignature(rootNode: AccessibilityNodeInfo?, event: AccessibilityEvent): String? {
        val nodeToInspect = rootNode ?: event.source ?: return null

        val uniqueStrings = extractUniqueContentStrings(nodeToInspect, maxNodes = 160)
        if (uniqueStrings.isNotEmpty()) {
            val fingerprint = uniqueStrings.take(3).joinToString("||")
            return "likee_${fingerprint.hashCode()}"
        }

        val source = event.source
        if (source != null) {
            val rect = Rect()
            source.getBoundsInScreen(rect)
            if (rect.height() > 300) {
                return "likee_${rect.top}_${rect.bottom}_${source.viewIdResourceName}"
            }
        }
        return null
    }

    override fun getFeedType(): String = "Likee Video"

    private fun hasMatchingNode(node: AccessibilityNodeInfo, identifiers: List<String>, screenBounds: Rect): Boolean {
        if (!isContainerOnScreen(node, screenBounds)) return false
        val viewId = node.viewIdResourceName
        if (viewId != null) {
            for (id in identifiers) {
                if (viewId.contains(id, ignoreCase = true)) return true
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (hasMatchingNode(child, identifiers, screenBounds)) return true
        }
        return false
    }
}
