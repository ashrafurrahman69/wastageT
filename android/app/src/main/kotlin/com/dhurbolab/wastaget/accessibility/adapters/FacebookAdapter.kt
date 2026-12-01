package com.dhurbolab.wastaget.accessibility.adapters

import android.graphics.Rect
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * FacebookAdapter
 *
 * Implements high-precision Facebook Reels & Watch video detection.
 * Strictly isolates full-screen Reels viewer from regular News Feed,
 * excludes off-screen ViewPager preloads, filters UI chrome ("Save 210 saves"),
 * and completely excludes Advertisements and Sponsored posts.
 */
class FacebookAdapter(
    override val packageName: String = "com.facebook.katana"
) : AppAdapter {
    override val appName: String = if (packageName.contains("lite")) "Facebook Lite" else "Facebook"
    override val isExperimental: Boolean = packageName.contains("lite")
    override val isReelsSupported: Boolean = true

    companion object {
        private const val TAG = "FacebookAdapter"

        private val REEL_VIEW_ID_PATTERNS = listOf(
            "fb_shorts",
            "reels_video",
            "rich_video_player",
            "video_container",
            "shorts_viewer",
            "clips_viewer"
        )

        private val FB_IGNORE_TOKENS = setOf(
            "like", "liked", "unlike", "reactions", "react",
            "comment", "comments", "view comments", "add a comment", "add comment",
            "share", "shares", "send", "send in messenger", "copy link",
            "send message", "send message...", "message", "বার্তা পাঠান",
            "whatsapp", "call now", "shop now", "learn more", "sign up", "download",
            "save", "saves", "saved",
            "remix", "remix this reel", "try remix",
            "original audio", "audio",
            "follow", "following", "followed", "অনুসরণ করুন",
            "meta verified", "verified", "suggested for you", "join",
            "see more", "see less", "more", "see translation", "more videos", "reels and short videos",
            "sponsored", "sponsored ", "paid partnership", "বিজ্ঞাপন",
            "more options", "options", "report",
            "back", "close", "search", "search facebook",
            "double tap to play or pause", "double-tap to play", "double-tap to play or pause",
            "mute", "unmute", "volume",
            "home", "video", "videos", "watch", "reels", "reel",
            "marketplace", "friends", "notifications", "menu",
            "write a comment", "write a comment...", "মন্তব্য লিখুন"
        )

        private val AD_CTA_KEYWORDS = setOf(
            "shop now", "install now", "install", "download", "learn more",
            "sign up", "apply now", "book now", "order now", "get offer",
            "get quote", "play game", "contact us", "send whatsapp message",
            "open app", "call now", "subscribe now", "use app", "get directions"
        )
    }

    override fun isExplicitlyNonFeed(rootNode: AccessibilityNodeInfo?, event: AccessibilityEvent): Boolean {
        if (rootNode == null) return false
        return isNewsFeed(rootNode)
    }

    override fun isShortVideoFeed(rootNode: AccessibilityNodeInfo?, event: AccessibilityEvent): Boolean {
        val eventClass = event.className?.toString() ?: ""

        if (rootNode == null) {
            return eventClass.contains("FbShortsViewerFragment", ignoreCase = true) ||
                eventClass.contains("ReelsViewerFragment", ignoreCase = true) ||
                eventClass.contains("FbShortsUnifiedViewerActivity", ignoreCase = true)
        }

        // 1. Exclude News Feed & browse surfaces first
        if (isNewsFeed(rootNode)) {
            return false
        }

        // 2. Fast-path check from explicit fullscreen Reels fragments (when not in News Feed)
        if (eventClass.contains("FbShortsViewerFragment", ignoreCase = true) ||
            eventClass.contains("ReelsViewerFragment", ignoreCase = true) ||
            eventClass.contains("FbShortsUnifiedViewerActivity", ignoreCase = true)
        ) {
            return true
        }

        // 3. Fullscreen Reels indicators
        if (hasFullScreenReelContainer(rootNode)) {
            return true
        }

        if (hasVerticalReelActionRail(rootNode)) {
            return true
        }

        val hasReelMarker = hasAnyMatchingKeyword(
            rootNode,
            listOf(
                "Original audio", "অরিজিনাল অডিও",
                "Remix this reel", "রিমিক্স",
                "Reel by ", "রিল করেছেন "
            ),
            maxNodes = 220
        )
        if (hasReelMarker) {
            return true
        }

        return false
    }

    /**
     * Detects if the current screen is Facebook's News Feed / Home tab / Stories browse.
     */
    private fun isNewsFeed(root: AccessibilityNodeInfo): Boolean {
        if (hasAnyMatchingKeyword(root, listOf("Selected. Tab 1 of", "News Feed", "ফিড"), maxNodes = 80)) {
            return true
        }

        // Check tab 1 / Home ONLY when explicitly selected (unselected "Tab 1 of 6" can remain in tree during Reels)
        val screenBounds = getScreenBounds(root)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var inspected = 0
        while (queue.isNotEmpty() && inspected < 80) {
            val node = queue.removeFirst()
            inspected++
            if (node != root && !isContainerOnScreen(node, screenBounds)) continue
            if (isContentNodeVisible(node, screenBounds)) {
                val desc = node.contentDescription?.toString()?.lowercase() ?: ""
                val text = node.text?.toString()?.lowercase() ?: ""
                val isSelectedTab = node.isSelected || desc.startsWith("selected")
                if (isSelectedTab && (desc.contains("tab 1 of") || desc.contains("home") || text == "home")) {
                    return true
                }
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                queue.add(child)
            }
        }

        val newsFeedTopTokens = listOf(
            "What's on your mind?", "আপনি কী ভাবছেন?", "মনের কথা লিখুন",
            "Search Facebook", "ফেসবুকে খুঁজুন",
            "Create story", "Your story", "স্টোরি তৈরি করুন"
        )
        if (hasAnyMatchingKeyword(root, newsFeedTopTokens, maxNodes = 80)) {
            return true
        }

        if (!hasFullScreenReelContainer(root) && !hasVerticalReelActionRail(root) && hasHorizontalPostActionBar(root)) {
            return true
        }

        return false
    }

    /**
     * In Facebook News Feed, post cards have a horizontal action bar where Like, Comment, and Share
     * are on the same horizontal level across the width of the post card.
     */
    private fun hasHorizontalPostActionBar(root: AccessibilityNodeInfo): Boolean {
        val screenBounds = getScreenBounds(root)
        val screenW = screenBounds.width()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        var likeTop = -1
        var commentTop = -1
        var likeLeft = -1
        var commentLeft = -1
        var inspected = 0

        while (queue.isNotEmpty() && inspected < 140) {
            val node = queue.removeFirst()
            inspected++

            if (node != root && !isContainerOnScreen(node, screenBounds)) {
                continue
            }

            if (isContentNodeVisible(node, screenBounds)) {
                val desc = node.contentDescription?.toString()?.trim()?.lowercase() ?: ""
                val text = node.text?.toString()?.trim()?.lowercase() ?: ""

                if (desc == "like" || desc == "লাইক" || desc.startsWith("like ") || desc.startsWith("like button") ||
                    text == "like" || text == "লাইক"
                ) {
                    val rect = Rect()
                    node.getBoundsInScreen(rect)
                    likeTop = rect.top
                    likeLeft = rect.left
                }
                if (desc == "comment" || desc == "মন্তব্য" || desc.startsWith("comment ") || desc.startsWith("comment button") ||
                    text == "comment" || text == "মন্তব্য"
                ) {
                    val rect = Rect()
                    node.getBoundsInScreen(rect)
                    commentTop = rect.top
                    commentLeft = rect.left
                }

                if (likeTop > 0 && commentTop > 0 && kotlin.math.abs(likeTop - commentTop) < 60) {
                    if (likeLeft < (screenW * 0.38f) && commentLeft > (screenW * 0.32f)) {
                        return true
                    }
                }
            }

            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                queue.add(child)
            }
        }
        return false
    }

    /**
     * In full-screen Reels viewer, the action rail is stacked vertically on the far right side.
     */
    private fun hasVerticalReelActionRail(root: AccessibilityNodeInfo): Boolean {
        val screenBounds = getScreenBounds(root)
        val screenW = screenBounds.width()
        val screenH = screenBounds.height()
        val minRightX = (screenW * 0.62f).toInt()
        val minTopY = (screenH * 0.20f).toInt()
        val maxBottomY = (screenH * 0.97f).toInt()

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        var foundLikeRight = false
        var foundCommentRight = false
        var inspected = 0

        while (queue.isNotEmpty() && inspected < 180) {
            val node = queue.removeFirst()
            inspected++

            if (node != root && !isContainerOnScreen(node, screenBounds)) {
                continue
            }

            if (isContentNodeVisible(node, screenBounds)) {
                val rect = Rect()
                node.getBoundsInScreen(rect)

                if (rect.left > minRightX && rect.top > minTopY && rect.bottom < maxBottomY) {
                    val desc = node.contentDescription?.toString()?.lowercase() ?: ""
                    val text = node.text?.toString()?.lowercase() ?: ""

                    if (desc.contains("like") || desc.contains("লাইক") || desc.contains("reaction") ||
                        text.contains("like") || text.contains("লাইক")
                    ) {
                        foundLikeRight = true
                    }
                    if (desc.contains("comment") || desc.contains("মন্তব্য") ||
                        text.contains("comment") || text.contains("মন্তব্য")
                    ) {
                        foundCommentRight = true
                    }
                }

                if (foundLikeRight && foundCommentRight) return true
            }

            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                queue.add(child)
            }
        }
        return false
    }

    override fun isAdvertisement(rootNode: AccessibilityNodeInfo?, event: AccessibilityEvent): Boolean {
        val nodeToInspect = rootNode ?: event.source ?: return false
        val screenBounds = getScreenBounds(nodeToInspect)

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(nodeToInspect)

        var inspected = 0
        while (queue.isNotEmpty() && inspected < 200) {
            val node = queue.removeFirst()
            inspected++

            // Critical: ignore off-screen preloaded ViewPager pages so an upcoming sponsored reel
            // doesn't block counting the currently visible organic reel!
            if (node != nodeToInspect && !isContainerOnScreen(node, screenBounds)) {
                continue
            }

            if (isContentNodeVisible(node, screenBounds)) {
                val text = node.text?.toString()?.trim() ?: ""
                val desc = node.contentDescription?.toString()?.trim() ?: ""

                if (isSponsoredToken(text) || isSponsoredToken(desc)) {
                    return true
                }

                if (node.isClickable && (isAdCallToAction(text) || isAdCallToAction(desc))) {
                    return true
                }
            }

            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                queue.add(child)
            }
        }
        return false
    }

    private fun isSponsoredToken(str: String): Boolean {
        if (str.isEmpty()) return false
        val lower = str.lowercase().replace(Regex("\\s+"), " ").trim()
        return lower == "sponsored" ||
               lower == "sponsored." ||
               lower.startsWith("sponsored ") ||
               lower.startsWith("sponsored ·") ||
               lower == "বিজ্ঞাপন" ||
               lower.startsWith("বিজ্ঞাপন ") ||
               lower == "paid partnership" ||
               lower.startsWith("paid partnership with") ||
               lower.contains("sponsored reel by") ||
               lower == "advertisement"
    }

    private fun isAdCallToAction(str: String): Boolean {
        if (str.isEmpty()) return false
        val lower = str.lowercase().replace(Regex("\\s+"), " ").trim()
        return AD_CTA_KEYWORDS.contains(lower)
    }

    override fun extractVideoSignature(rootNode: AccessibilityNodeInfo?, event: AccessibilityEvent): String? {
        val nodeToInspect = rootNode ?: event.source ?: return null

        if (isAdvertisement(nodeToInspect, event)) {
            return null
        }

        val creator = extractCreator(nodeToInspect)
        val caption = extractCaption(nodeToInspect, creator)
        val audioTitle = extractAudioTitle(nodeToInspect)

        val creatorPrefix = if (!creator.isNullOrEmpty() && isValidCreatorCandidate(creator)) {
            cleanString(creator).take(20).ifEmpty { null }
        } else {
            null
        }

        val cleanCaption = if (!caption.isNullOrEmpty()) cleanString(caption).take(25).ifEmpty { null } else null
        val cleanAudio = if (!audioTitle.isNullOrEmpty()) cleanString(audioTitle).take(20).ifEmpty { null } else null

        if (creatorPrefix != null && cleanCaption != null) {
            val sig = "${creatorPrefix}_$cleanCaption"
            Log.i(TAG, "extractVideoSignature: Creator+Caption -> $sig")
            return sig
        }

        if (creatorPrefix != null && cleanAudio != null) {
            val sig = "${creatorPrefix}_aud_$cleanAudio"
            Log.i(TAG, "extractVideoSignature: Creator+Audio -> $sig")
            return sig
        }

        if (cleanCaption != null && cleanCaption.length >= 6) {
            val sig = "fb_cap_$cleanCaption"
            Log.i(TAG, "extractVideoSignature: Caption -> $sig")
            return sig
        }

        val contentStrings = extractUniqueContentStrings(nodeToInspect, maxNodes = 180)
        if (contentStrings.isNotEmpty()) {
            val validTokens = contentStrings.filter { !isBoilerplateText(it) && cleanString(it).length >= 3 }
            if (validTokens.isNotEmpty()) {
                val tokenSummary = validTokens.take(3).joinToString("_") { cleanString(it).take(12) }
                val prefix = creatorPrefix ?: "fb"
                val sig = "${prefix}_$tokenSummary"
                Log.i(TAG, "extractVideoSignature: ContentTokens -> $sig")
                return sig
            }
        }

        if (creatorPrefix != null) {
            val sig = "fb_$creatorPrefix"
            Log.i(TAG, "extractVideoSignature: CreatorOnly -> $sig")
            return sig
        }

        if (contentStrings.isNotEmpty()) {
            val hash = contentStrings.take(3).joinToString("||").hashCode()
            val sig = "fb_hash_$hash"
            Log.i(TAG, "extractVideoSignature: HashFallback -> $sig")
            return sig
        }

        return null
    }

    override fun getFeedType(): String = "Facebook Reels"

    private fun hasFullScreenReelContainer(root: AccessibilityNodeInfo): Boolean {
        return hasAnyMatchingViewId(root, REEL_VIEW_ID_PATTERNS)
    }

    private fun hasAnyMatchingViewId(root: AccessibilityNodeInfo, patterns: List<String>): Boolean {
        val screenBounds = getScreenBounds(root)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        var inspected = 0
        while (queue.isNotEmpty() && inspected < 100) {
            val current = queue.removeFirst()
            inspected++

            if (current != root && !isContainerOnScreen(current, screenBounds)) {
                continue
            }

            val viewId = current.viewIdResourceName
            if (viewId != null) {
                for (p in patterns) {
                    if (viewId.contains(p, ignoreCase = true)) return true
                }
            }

            for (i in 0 until current.childCount) {
                val child = current.getChild(i) ?: continue
                queue.add(child)
            }
        }
        return false
    }

    private fun extractCreator(root: AccessibilityNodeInfo): String? {
        val screenBounds = getScreenBounds(root)
        val screenW = screenBounds.width()
        val screenH = screenBounds.height()
        val maxLeftX = (screenW * 0.78f).toInt()
        val minTopY = (screenH * 0.30f).toInt()
        val maxBottomY = (screenH * 0.96f).toInt()

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        var inspected = 0
        while (queue.isNotEmpty() && inspected < 260) {
            val node = queue.removeFirst()
            inspected++

            if (node != root && !isContainerOnScreen(node, screenBounds)) {
                continue
            }

            if (isContentNodeVisible(node, screenBounds)) {
                val desc = node.contentDescription?.toString()?.trim()
                if (!desc.isNullOrEmpty()) {
                    if (desc.contains("Reel by ", ignoreCase = true)) {
                        val idx = desc.indexOf("Reel by ", ignoreCase = true)
                        val name = desc.substring(idx + 8).split("•", ",", "-", "\n")[0].trim()
                        if (name.isNotEmpty() && isValidCreatorCandidate(name)) return name
                    }
                    if (desc.contains("রিল করেছেন ", ignoreCase = true)) {
                        val idx = desc.indexOf("রিল করেছেন ", ignoreCase = true)
                        val name = desc.substring(idx + 11).split("•", ",", "-", "\n")[0].trim()
                        if (name.isNotEmpty() && isValidCreatorCandidate(name)) return name
                    }
                }

                val text = node.text?.toString()?.trim()
                if (!text.isNullOrEmpty()) {
                    val cleanedName = text.split("•", ",", "-", "\n", "Privacy", "privacy")[0].trim()
                    if (isValidCreatorCandidate(cleanedName) &&
                        !cleanedName.startsWith("#") &&
                        cleanedName.split(Regex("\\s+")).size <= 5
                    ) {
                        val rect = Rect()
                        node.getBoundsInScreen(rect)
                        if (rect.centerY() in minTopY..maxBottomY && rect.centerX() in 0..maxLeftX) {
                            return cleanedName
                        }
                    }
                }
            }

            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                queue.add(child)
            }
        }
        return null
    }

    private fun extractCaption(root: AccessibilityNodeInfo, creatorName: String?): String? {
        val screenBounds = getScreenBounds(root)
        val screenW = screenBounds.width()
        val screenH = screenBounds.height()
        // Strictly restrict caption search away from the far-right action rail (Like/Comment/Share/Save)
        val maxLeftX = (screenW * 0.76f).toInt()
        val minTopY = (screenH * 0.30f).toInt()
        val maxBottomY = (screenH * 0.94f).toInt()

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        val potentialCaptions = mutableListOf<String>()
        var inspected = 0

        while (queue.isNotEmpty() && inspected < 260) {
            val node = queue.removeFirst()
            inspected++

            if (node != root && !isContainerOnScreen(node, screenBounds)) {
                continue
            }

            if (isContentNodeVisible(node, screenBounds)) {
                val text = node.text?.toString()?.trim()
                if (!text.isNullOrEmpty() &&
                    text.length >= 4 &&
                    !isBoilerplateText(text) &&
                    (creatorName == null || !text.equals(creatorName, ignoreCase = true))
                ) {
                    val rect = Rect()
                    node.getBoundsInScreen(rect)
                    if (rect.centerY() in minTopY..maxBottomY && rect.centerX() in 0..maxLeftX) {
                        potentialCaptions.add(text)
                    }
                }
            }

            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                queue.add(child)
            }
        }

        return potentialCaptions.maxByOrNull { it.length }
    }

    private fun extractAudioTitle(root: AccessibilityNodeInfo): String? {
        val screenBounds = getScreenBounds(root)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        var inspected = 0
        while (queue.isNotEmpty() && inspected < 120) {
            val node = queue.removeFirst()
            inspected++

            if (node != root && !isContainerOnScreen(node, screenBounds)) {
                continue
            }

            if (isContentNodeVisible(node, screenBounds)) {
                val desc = node.contentDescription?.toString()?.trim()
                if (!desc.isNullOrEmpty() &&
                    (desc.contains("Original audio", ignoreCase = true) ||
                     desc.contains("অরিজিনাল অডিও", ignoreCase = true))
                ) {
                    return desc
                }

                val text = node.text?.toString()?.trim()
                if (!text.isNullOrEmpty() &&
                    (text.contains("Original audio", ignoreCase = true) ||
                     text.contains("অরিজিনাল অডিও", ignoreCase = true))
                ) {
                    return text
                }
            }

            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                queue.add(child)
            }
        }
        return null
    }

    private fun isValidCreatorCandidate(str: String): Boolean {
        if (isBoilerplateText(str)) return false
        if (isSponsoredToken(str)) return false
        if (isAdCallToAction(str)) return false
        if (str.length < 2 || str.length > 50) return false
        if (str.matches(Regex("""^[\d.,]+[kKmMbB]?$"""))) return false
        if (str.matches(Regex("""^\d+\s*(h|hr|hrs|m|min|mins|d|w|y|s)(\s+ago)?$"""))) return false
        return true
    }

    private fun isBoilerplateText(str: String): Boolean {
        val normalized = str.lowercase().replace(Regex("\\s+"), " ").trim()
        if (FB_IGNORE_TOKENS.contains(normalized)) return true
        if (AD_CTA_KEYWORDS.contains(normalized)) return true

        if (normalized.contains("privacy setting") || normalized.contains("shared with") || normalized == "public") return true

        // Catch multiline or concatenated counters like "Save 210 saves", "178 saves", "Like 10K", "1.2K comments"
        if (normalized.matches(Regex("""^(save|like|comment|share|view|react|follow)[a-z]*\s+[\d.,]+[kmb]?(\s+[a-z]+)?$"""))) return true
        if (normalized.matches(Regex("""^[\d.,]+[kmb]?\s+(saves|save|likes|like|comments|comment|shares|share|views|reactions)$"""))) return true

        if (normalized.contains("share") && (normalized.contains("k") || normalized.contains("m") || normalized.matches(Regex(""".*\d+.*""")))) return true
        if (normalized.contains("like") && (normalized.contains("k") || normalized.contains("m") || normalized.matches(Regex(""".*\d+.*""")))) return true
        if (normalized.contains("comment") && (normalized.contains("k") || normalized.contains("m") || normalized.matches(Regex(""".*\d+.*""")))) return true
        if (normalized.contains("save") && normalized.matches(Regex(""".*\d+.*"""))) return true

        if (normalized.matches(Regex("""^[\d.,]+(\s*(k|m|b|likes|comments|shares|saves|views|reactions))?$"""))) return true
        if (normalized.matches(Regex("""^\d+:\d+(\s*(/\s*\d+:\d+))?$"""))) return true
        if (normalized.matches(Regex("""^\d+\s*(h|hr|hrs|m|min|mins|d|w|y|s|sec|secs)(\s+ago)?$"""))) return true
        if (normalized == "just now" || normalized == "yesterday") return true

        return false
    }

    private fun cleanString(input: String): String {
        return input.lowercase().replace(Regex("[^a-z0-9\u0980-\u09FF]"), "")
    }
}
