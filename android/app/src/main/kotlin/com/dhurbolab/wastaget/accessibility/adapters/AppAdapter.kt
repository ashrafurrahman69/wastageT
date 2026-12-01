package com.dhurbolab.wastaget.accessibility.adapters

import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

interface AppAdapter {
    val packageName: String
    val appName: String
    val isExperimental: Boolean
    val isReelsSupported: Boolean

    /**
     * Inspects accessibility nodes and event metadata to determine whether the user
     * is currently in a short-form video feed (e.g. Reels, Shorts, Watch) and not in normal text chats,
     * status composers, or settings.
     */
    fun isShortVideoFeed(rootNode: AccessibilityNodeInfo?, event: AccessibilityEvent): Boolean

    /**
     * Returns true ONLY when the screen is definitively a non-video surface (e.g., News Feed,
     * Home browse, Direct Messages, Profile, or Settings). Helps VideoTransitionDetector distinguish
     * genuine feed exit from momentary single-frame loading/transition states.
     */
    fun isExplicitlyNonFeed(rootNode: AccessibilityNodeInfo?, event: AccessibilityEvent): Boolean = false

    /**
     * Extracts a stable, unique signature for the active video item currently visible on screen.
     * Uses creator handle, caption snippet, and audio title fingerprints to distinguish
     * between distinct consecutive videos without collecting sensitive user inputs.
     */
    fun extractVideoSignature(rootNode: AccessibilityNodeInfo?, event: AccessibilityEvent): String?

    /**
     * Returns the human-readable feed category (e.g. "Instagram Reels", "YouTube Shorts", "Facebook Reels").
     */
    fun getFeedType(): String

    /**
     * Determines whether the active screen or video item is an Advertisement / Sponsored post / Commercial CTA.
     * Ads must NEVER be counted as user video views.
     */
    fun isAdvertisement(rootNode: AccessibilityNodeInfo?, event: AccessibilityEvent): Boolean = false

    /**
     * Computes the root window bounds (falling back to 1080x2400 if unavailable).
     */
    fun getScreenBounds(root: AccessibilityNodeInfo): Rect {
        val rect = Rect()
        root.getBoundsInScreen(rect)
        return if (rect.width() > 100 && rect.height() > 100) {
            rect
        } else {
            Rect(0, 0, 1080, 2400)
        }
    }

    /**
     * Returns true if a node has non-empty bounds intersecting the visible screen.
     * Also returns true if bounds haven't been laid out yet (0,0,0,0) only for containers,
     * while rejecting off-screen ViewPager / RecyclerView preloaded pages.
     */
    fun isContainerOnScreen(node: AccessibilityNodeInfo, screenBounds: Rect): Boolean {
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (rect.width() <= 0 || rect.height() <= 0) return true
        val overlapW = minOf(rect.right, screenBounds.right) - maxOf(rect.left, screenBounds.left)
        val overlapH = minOf(rect.bottom, screenBounds.bottom) - maxOf(rect.top, screenBounds.top)
        if (overlapW <= 0 || overlapH <= 0) return false
        val minReqW = minOf(rect.width(), 12)
        val minReqH = minOf(rect.height(), 12)
        return overlapW >= minReqW && overlapH >= minReqH
    }

    /**
     * Returns true if a leaf/content node is actually visible to the user inside the viewport.
     */
    fun isContentNodeVisible(node: AccessibilityNodeInfo, screenBounds: Rect): Boolean {
        if (!node.isVisibleToUser) return false
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (rect.width() <= 0 || rect.height() <= 0) return false
        if (screenBounds.contains(rect.centerX(), rect.centerY())) return true
        val overlapW = minOf(rect.right, screenBounds.right) - maxOf(rect.left, screenBounds.left)
        val overlapH = minOf(rect.bottom, screenBounds.bottom) - maxOf(rect.top, screenBounds.top)
        return overlapW > 0 && overlapH > 0 &&
            overlapW >= (rect.width() * 0.45f) &&
            overlapH >= (rect.height() * 0.45f)
    }

    /**
     * Traverses the node hierarchy using BFS (queue) up to maxNodes and checks if any visible node's
     * text, contentDescription, or viewId contains any of the specified keywords (case-insensitive).
     */
    fun hasAnyMatchingKeyword(
        node: AccessibilityNodeInfo?,
        keywords: List<String>,
        maxNodes: Int = 180,
        maxDepth: Int = 16
    ): Boolean {
        if (node == null) return false
        val screenBounds = getScreenBounds(node)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(node)
        val limit = maxOf(maxNodes, maxDepth * 15)
        var inspected = 0

        while (queue.isNotEmpty() && inspected < limit) {
            val current = queue.removeFirst()
            inspected++

            if (current != node && !isContainerOnScreen(current, screenBounds)) {
                continue
            }

            if (current.isVisibleToUser) {
                val text = current.text?.toString()
                val desc = current.contentDescription?.toString()
                val viewId = current.viewIdResourceName

                for (kw in keywords) {
                    if (text != null && text.contains(kw, ignoreCase = true)) return true
                    if (desc != null && desc.contains(kw, ignoreCase = true)) return true
                    if (viewId != null && viewId.contains(kw, ignoreCase = true)) return true
                }
            }

            for (i in 0 until current.childCount) {
                val child = current.getChild(i) ?: continue
                queue.add(child)
            }
        }
        return false
    }

    /**
     * Traverses the visible node hierarchy using BFS (queue) up to maxNodes and collects unique
     * text/contentDescription items while filtering out offscreen ViewPager items and UI chrome.
     */
    fun extractUniqueContentStrings(
        node: AccessibilityNodeInfo?,
        maxNodes: Int = 200,
        maxDepth: Int = 24
    ): List<String> {
        if (node == null) return emptyList()
        val screenBounds = getScreenBounds(node)
        val collected = mutableListOf<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(node)
        val limit = maxOf(maxNodes, maxDepth * 15)
        var inspected = 0

        while (queue.isNotEmpty() && inspected < limit) {
            val current = queue.removeFirst()
            inspected++

            if (current != node && !isContainerOnScreen(current, screenBounds)) {
                continue
            }

            if (isContentNodeVisible(current, screenBounds)) {
                val text = current.text?.toString()?.trim()
                val desc = current.contentDescription?.toString()?.trim()

                if (!text.isNullOrEmpty() && !isBoilerplate(text)) {
                    if (!collected.contains(text)) {
                        collected.add(text)
                    }
                }
                if (!desc.isNullOrEmpty() && !isBoilerplate(desc) && desc != text) {
                    if (!collected.contains(desc)) {
                        collected.add(desc)
                    }
                }
            }

            for (i in 0 until current.childCount) {
                val child = current.getChild(i) ?: continue
                queue.add(child)
            }
        }
        return collected
    }

    private fun isBoilerplate(str: String): Boolean {
        val normalized = str.lowercase().replace(Regex("\\s+"), " ").trim()
        val boilerplate = setOf(
            "like", "liked", "unlike",
            "dislike", "disliked",
            "comment", "comments", "add comment", "add a comment", "add a comment...",
            "write a comment", "write a comment...",
            "share", "send", "save", "saves", "saved",
            "more", "see more", "see less", "less", "options", "more options",
            "back", "close", "search", "search facebook", "facebook",
            "audio", "original audio", "original sound", "sound used", "remix", "remix this reel",
            "follow", "following", "subscribe", "subscribed", "join",
            "double tap to play or pause", "pause video", "play video",
            "double-tap to play or pause", "double-tap to play", "double tap to like",
            "mute", "unmute", "volume",
            "home", "explore", "profile", "notifications", "menu", "you", "subscriptions",
            "watch", "video", "videos", "reels", "reel", "shorts", "for you", "foryou",
            "send in messenger", "copy link", "report", "report post",
            "create", "post", "story", "stories", "live",
            "marketplace", "groups", "gaming", "feeds", "shop", "friends", "inbox",
            "লাইক", "পছন্দ", "মন্তব্য", "শেয়ার", "অনুসরণ করুন", "অনুসরণ করছেন",
            "রিল", "রিলস", "অরিজিনাল অডিও", "রিমিক্স", "বার্তা পাঠান"
        )
        if (boilerplate.contains(normalized)) return true

        // Filter Android Accessibility tab-bar labels like "Home, tab 1 of 5" / "Selected. Shorts, tab 2 of 5"
        if (normalized.contains(", tab ") && normalized.contains(" of ")) return true
        if (normalized.startsWith("selected.") && normalized.contains("tab")) return true

        // Filter pure counts like "1.2M", "54K", "123", "4.8"
        if (normalized.matches(Regex("""^[\d.,]+[kKmMbB]?$"""))) return true

        // Filter button+count labels like "save 210 saves", "210 saves", "like 10k", "1.2k comments"
        if (normalized.matches(Regex("""^(save|like|dislike|comment|share|view|react|repost|favorite)[a-z]*\s+[\d.,]+[kmb]?(\s+[a-z]+)?$"""))) return true
        if (normalized.matches(Regex("""^[\d.,]+[kmb]?\s+(saves|save|likes|like|dislikes|comments|comment|shares|share|views|reactions|reposts)$"""))) return true

        // Filter timestamps like "2 hrs", "1d", "3w ago", "just now", "0:12 / 0:45"
        if (normalized.matches(Regex("""^\d+\s*(h|hr|hrs|m|min|mins|d|w|y|s|sec|secs)(\s+ago)?$"""))) return true
        if (normalized.matches(Regex("""^\d+:\d+(\s*/\s*\d+:\d+)?$"""))) return true
        if (normalized == "just now" || normalized == "yesterday") return true

        // Filter tab descriptions like "Watch, tab 2 of 6" or "Home, tab 1 of 5"
        if (normalized.contains("tab ") && normalized.contains(" of ")) return true

        return false
    }
}
