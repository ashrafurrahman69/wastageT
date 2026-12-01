package com.dhurbolab.wastaget.accessibility.adapters

import android.graphics.Rect
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class TikTokAdapter(
    override val packageName: String = "com.zhiliaoapp.musically"
) : AppAdapter {
    override val appName: String = if (packageName.contains("go")) "TikTok Lite" else "TikTok"
    override val isExperimental: Boolean = packageName.contains("go")
    override val isReelsSupported: Boolean = true

    companion object {
        private const val TAG = "TikTokAdapter"

        private val TT_IGNORE_TOKENS = setOf(
            "stem", "community", "following", "for you", "foryou",
            "home", "friends", "inbox", "profile", "live", "shop", "now",
            "search", "search tiktok", "full screen", "fullscreen",
            "like", "liked", "unlike", "react", "reactions",
            "comment", "comments", "add comment", "add comment...", "view comments",
            "share", "shares", "repost", "save", "saves", "saved", "bookmark", "bookmarks",
            "favorite", "favorites", "add to favorites",
            "more", "see more", "see less", "less", "options", "more options",
            "see translation", "translate",
            "paid partnership", "sponsored", "ad", "promoted", "বিজ্ঞাপন",
            "follow", "following", "followed",
            "double tap to like", "tap to see comments", "tap to watch live",
            "mute", "unmute", "volume",
            "original sound", "contains music", "video"
        )

        private val TT_AD_CTAS = setOf(
            "shop now", "install now", "install", "download", "learn more",
            "sign up", "order now", "get offer", "apply now", "visit website"
        )
    }

    override fun isExplicitlyNonFeed(rootNode: AccessibilityNodeInfo?, event: AccessibilityEvent): Boolean {
        if (rootNode == null) return false

        val nonFeedKeywords = listOf(
            "direct_message", "message_chat_view", "edit_profile", "privacy_settings",
            "comment_panel", "inbox_activity", "search_result"
        )
        if (hasAnyMatchingKeyword(rootNode, nonFeedKeywords, maxNodes = 80)) {
            return true
        }

        // Check if bottom navigation tab Inbox / Profile / Shop is explicitly selected
        val screenBounds = getScreenBounds(rootNode)
        val minBottomY = (screenBounds.height() * 0.85f).toInt()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(rootNode)
        var inspected = 0

        while (queue.isNotEmpty() && inspected < 120) {
            val node = queue.removeFirst()
            inspected++
            if (node != rootNode && !isContainerOnScreen(node, screenBounds)) continue

            if (isContentNodeVisible(node, screenBounds)) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (rect.top >= minBottomY) {
                    val label = (node.contentDescription?.toString() ?: node.text?.toString() ?: "").lowercase()
                    val selected = node.isSelected || label.startsWith("selected")
                    if (selected && (label.contains("inbox") || label.contains("profile") || label.contains("shop"))) {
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

    override fun isShortVideoFeed(rootNode: AccessibilityNodeInfo?, event: AccessibilityEvent): Boolean {
        val eventClass = event.className?.toString() ?: ""

        if (rootNode == null) {
            return eventClass.contains("Aweme", ignoreCase = true) ||
                eventClass.contains("Feed", ignoreCase = true)
        }

        if (isExplicitlyNonFeed(rootNode, event)) {
            return false
        }

        val screenBounds = getScreenBounds(rootNode)
        val screenW = screenBounds.width()
        val screenH = screenBounds.height()
        val minRightX = (screenW * 0.72f).toInt()
        val minTopY = (screenH * 0.25f).toInt()

        var hasFeedTab = false
        var hasLikeRight = false
        var hasCommentRight = false

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(rootNode)
        var inspected = 0

        while (queue.isNotEmpty() && inspected < 200) {
            val node = queue.removeFirst()
            inspected++

            if (node != rootNode && !isContainerOnScreen(node, screenBounds)) {
                continue
            }

            if (isContentNodeVisible(node, screenBounds)) {
                val text = node.text?.toString()?.trim()?.lowercase() ?: ""
                val desc = node.contentDescription?.toString()?.trim()?.lowercase() ?: ""
                val rect = Rect()
                node.getBoundsInScreen(rect)

                if (rect.top < (screenH * 0.16f) &&
                    (text == "for you" || text == "following" || text == "friends" || text == "stem" ||
                     desc.contains("for you") || desc.contains("following"))
                ) {
                    hasFeedTab = true
                }

                if (rect.left > minRightX && rect.top > minTopY) {
                    if (desc.contains("like") || text.contains("like")) hasLikeRight = true
                    if (desc.contains("comment") || text.contains("comment")) hasCommentRight = true
                }
            }

            if (hasFeedTab || (hasLikeRight && hasCommentRight)) return true

            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                queue.add(child)
            }
        }

        return eventClass.contains("Aweme", ignoreCase = true) ||
            eventClass.contains("Feed", ignoreCase = true)
    }

    override fun isAdvertisement(rootNode: AccessibilityNodeInfo?, event: AccessibilityEvent): Boolean {
        val nodeToInspect = rootNode ?: event.source ?: return false
        val screenBounds = getScreenBounds(nodeToInspect)

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(nodeToInspect)

        var inspected = 0
        while (queue.isNotEmpty() && inspected < 160) {
            val node = queue.removeFirst()
            inspected++

            if (node != nodeToInspect && !isContainerOnScreen(node, screenBounds)) {
                continue
            }

            if (isContentNodeVisible(node, screenBounds)) {
                val viewId = node.viewIdResourceName ?: ""
                if (viewId.contains("ad_layout", ignoreCase = true) ||
                    viewId.contains("ad_banner", ignoreCase = true) ||
                    viewId.contains("commercial", ignoreCase = true) ||
                    viewId.contains("sponsor", ignoreCase = true)
                ) {
                    return true
                }

                val text = node.text?.toString()?.trim()?.lowercase() ?: ""
                val desc = node.contentDescription?.toString()?.trim()?.lowercase() ?: ""

                if (text == "sponsored" || text == "ad" || text == "promoted" || text == "paid partnership" || text == "বিজ্ঞাপন" ||
                    desc == "sponsored" || desc == "ad" || desc == "promoted" || desc == "paid partnership" || desc == "বিজ্ঞাপন" ||
                    (node.isClickable && (TT_AD_CTAS.contains(text) || TT_AD_CTAS.contains(desc)))
                ) {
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

    override fun extractVideoSignature(rootNode: AccessibilityNodeInfo?, event: AccessibilityEvent): String? {
        val nodeToInspect = rootNode ?: event.source ?: return null

        if (isAdvertisement(nodeToInspect, event)) {
            return null
        }

        val screenBounds = getScreenBounds(nodeToInspect)
        val creator = extractCreator(nodeToInspect, screenBounds)
        val caption = extractCaption(nodeToInspect, creator, screenBounds)
        val audioTitle = extractAudioTitle(nodeToInspect, screenBounds)

        val creatorPrefix = if (!creator.isNullOrEmpty() && isValidCreator(creator)) {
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
            val sig = "tt_cap_$cleanCaption"
            Log.i(TAG, "extractVideoSignature: Caption -> $sig")
            return sig
        }

        val bottomStrings = extractBottomLeftStrings(nodeToInspect, screenBounds)
        if (bottomStrings.isNotEmpty()) {
            val summary = bottomStrings.take(2).joinToString("_") { cleanString(it).take(15) }
            if (summary.length >= 4) {
                val prefix = creatorPrefix ?: "tt"
                val sig = "${prefix}_$summary"
                Log.i(TAG, "extractVideoSignature: ViewportStrings -> $sig")
                return sig
            }
        }

        if (creatorPrefix != null) {
            val sig = "tt_$creatorPrefix"
            Log.i(TAG, "extractVideoSignature: CreatorOnly -> $sig")
            return sig
        }

        return null
    }

    override fun getFeedType(): String = if (packageName.contains("go")) "TikTok Lite" else "TikTok Video"

    private fun extractCreator(root: AccessibilityNodeInfo, screenBounds: Rect): String? {
        val screenW = screenBounds.width()
        val screenH = screenBounds.height()
        val minTopY = (screenH * 0.25f).toInt()
        val maxBottomY = (screenH * 0.92f).toInt()
        val maxLeftX = (screenW * 0.78f).toInt()
        val minAvatarX = (screenW * 0.72f).toInt()

        try {
            val titleNodes = root.findAccessibilityNodeInfosByViewId("$packageName:id/title")
            val activeTitle = titleNodes.firstOrNull { node ->
                if (!isContentNodeVisible(node, screenBounds)) return@firstOrNull false
                val rect = Rect()
                node.getBoundsInScreen(rect)
                rect.top in minTopY..maxBottomY && rect.left < maxLeftX
            }
            val text = activeTitle?.text?.toString()?.trim()
            if (!text.isNullOrEmpty() && isValidCreator(text)) {
                return text
            }
        } catch (_: Exception) {}

        try {
            val avatarNodes = root.findAccessibilityNodeInfosByViewId("$packageName:id/user_avatar")
            val activeAvatar = avatarNodes.firstOrNull { node ->
                if (!isContentNodeVisible(node, screenBounds)) return@firstOrNull false
                val rect = Rect()
                node.getBoundsInScreen(rect)
                rect.top in minTopY..maxBottomY && rect.left > minAvatarX
            }
            val desc = activeAvatar?.contentDescription?.toString()?.trim()
            if (!desc.isNullOrEmpty()) {
                val cleaned = desc.replace("profile", "", ignoreCase = true).trim()
                if (isValidCreator(cleaned)) {
                    return cleaned
                }
            }
        } catch (_: Exception) {}

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var inspected = 0

        while (queue.isNotEmpty() && inspected < 220) {
            val node = queue.removeFirst()
            inspected++

            if (node != root && !isContainerOnScreen(node, screenBounds)) {
                continue
            }

            if (isContentNodeVisible(node, screenBounds)) {
                val rect = Rect()
                node.getBoundsInScreen(rect)

                if (rect.top in (screenH * 0.45f).toInt()..maxBottomY && rect.left < maxLeftX) {
                    val text = node.text?.toString()?.trim()
                    if (!text.isNullOrEmpty() && isValidCreator(text)) {
                        if (text.startsWith("@") || (node.isClickable && text.length <= 32)) {
                            return text
                        }
                    }

                    val desc = node.contentDescription?.toString()?.trim()
                    if (!desc.isNullOrEmpty()) {
                        if (desc.startsWith("@") || desc.contains("profile", ignoreCase = true)) {
                            val cleaned = desc.replace("profile", "", ignoreCase = true).trim()
                            if (isValidCreator(cleaned)) return cleaned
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

    private fun extractCaption(root: AccessibilityNodeInfo, creatorName: String?, screenBounds: Rect): String? {
        val screenW = screenBounds.width()
        val screenH = screenBounds.height()
        val minTopY = (screenH * 0.45f).toInt()
        val maxBottomY = (screenH * 0.90f).toInt()
        val maxLeftX = (screenW * 0.78f).toInt()

        try {
            val descNodes = root.findAccessibilityNodeInfosByViewId("$packageName:id/desc")
            val activeDesc = descNodes.firstOrNull { node ->
                if (!isContentNodeVisible(node, screenBounds)) return@firstOrNull false
                val rect = Rect()
                node.getBoundsInScreen(rect)
                rect.top in minTopY..maxBottomY && rect.left < maxLeftX
            }
            val text = activeDesc?.text?.toString()?.trim()
            if (!text.isNullOrEmpty() &&
                text.length >= 4 &&
                !isBoilerplateText(text) &&
                (creatorName == null || !text.equals(creatorName, ignoreCase = true))
            ) {
                return text
            }
        } catch (_: Exception) {}

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        val potentialCaptions = mutableListOf<String>()
        var inspected = 0

        while (queue.isNotEmpty() && inspected < 220) {
            val node = queue.removeFirst()
            inspected++

            if (node != root && !isContainerOnScreen(node, screenBounds)) {
                continue
            }

            if (isContentNodeVisible(node, screenBounds)) {
                val rect = Rect()
                node.getBoundsInScreen(rect)

                if (rect.top in minTopY..maxBottomY && rect.left < maxLeftX) {
                    val text = node.text?.toString()?.trim()
                    if (!text.isNullOrEmpty() &&
                        text.length >= 4 &&
                        !isBoilerplateText(text) &&
                        (creatorName == null || !text.equals(creatorName, ignoreCase = true))
                    ) {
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

    private fun extractAudioTitle(root: AccessibilityNodeInfo, screenBounds: Rect): String? {
        val screenH = screenBounds.height()
        val minTopY = (screenH * 0.50f).toInt()
        val maxBottomY = (screenH * 0.92f).toInt()

        try {
            val audioNodes = root.findAccessibilityNodeInfosByViewId("$packageName:id/pq1")
            val activeAudio = audioNodes.firstOrNull { isContentNodeVisible(it, screenBounds) }
            val desc = activeAudio?.contentDescription?.toString()?.trim()
            if (!desc.isNullOrEmpty()) {
                return desc.replace("Sound:", "", ignoreCase = true).trim()
            }
            val text = activeAudio?.text?.toString()?.trim()
            if (!text.isNullOrEmpty()) {
                return text
            }
        } catch (_: Exception) {}

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var inspected = 0

        while (queue.isNotEmpty() && inspected < 140) {
            val node = queue.removeFirst()
            inspected++

            if (node != root && !isContainerOnScreen(node, screenBounds)) {
                continue
            }

            if (isContentNodeVisible(node, screenBounds)) {
                val rect = Rect()
                node.getBoundsInScreen(rect)

                if (rect.top in minTopY..maxBottomY) {
                    val text = node.text?.toString()?.trim()
                    if (!text.isNullOrEmpty() &&
                        (text.contains("original sound", ignoreCase = true) ||
                         text.contains("Contains:", ignoreCase = true) ||
                         text.contains("Playlist", ignoreCase = true) ||
                         text.contains("♫") || text.contains("♪"))
                    ) {
                        return text
                    }

                    val desc = node.contentDescription?.toString()?.trim()
                    if (!desc.isNullOrEmpty() &&
                        (desc.contains("original sound", ignoreCase = true) ||
                         desc.contains("Contains:", ignoreCase = true) ||
                         desc.contains("Playlist", ignoreCase = true) ||
                         desc.contains("music", ignoreCase = true))
                    ) {
                        return desc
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

    private fun extractBottomLeftStrings(root: AccessibilityNodeInfo, screenBounds: Rect): List<String> {
        val screenW = screenBounds.width()
        val screenH = screenBounds.height()
        val minTopY = (screenH * 0.25f).toInt()
        val maxBottomY = (screenH * 0.89f).toInt()
        val maxLeftX = (screenW * 0.78f).toInt()

        val collected = mutableListOf<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var inspected = 0

        while (queue.isNotEmpty() && inspected < 160) {
            val node = queue.removeFirst()
            inspected++

            if (node != root && !isContainerOnScreen(node, screenBounds)) {
                continue
            }

            if (isContentNodeVisible(node, screenBounds)) {
                val rect = Rect()
                node.getBoundsInScreen(rect)

                if (rect.top in minTopY..maxBottomY && rect.left < maxLeftX) {
                    val text = node.text?.toString()?.trim()
                    if (!text.isNullOrEmpty() && !isBoilerplateText(text)) {
                        collected.add(text)
                    }
                }
            }

            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                queue.add(child)
            }
        }
        return collected
    }

    private fun isValidCreator(str: String): Boolean {
        if (isBoilerplateText(str)) return false
        if (str.length < 2 || str.length > 50) return false
        if (str.matches(Regex("""^[\d.,]+[kKmMbB]?$"""))) return false
        if (str.matches(Regex("""^\d+\s*(h|hr|hrs|m|min|mins|d|w|y|s)(\s+ago)?$"""))) return false
        return true
    }

    private fun isBoilerplateText(str: String): Boolean {
        val normalized = str.lowercase().replace(Regex("\\s+"), " ").trim()
        if (TT_IGNORE_TOKENS.contains(normalized)) return true
        if (TT_AD_CTAS.contains(normalized)) return true
        if (normalized.startsWith("search:") || normalized.startsWith("search ·")) return true

        if (normalized.contains("like") && (normalized.contains("k") || normalized.contains("m") || normalized.matches(Regex(""".*\d+.*""")))) return true
        if (normalized.contains("comment") && (normalized.contains("k") || normalized.contains("m") || normalized.matches(Regex(""".*\d+.*""")))) return true
        if (normalized.contains("share") && (normalized.contains("k") || normalized.contains("m") || normalized.matches(Regex(""".*\d+.*""")))) return true
        if (normalized.contains("save") && normalized.matches(Regex(""".*\d+.*"""))) return true

        if (normalized.matches(Regex("""^[\d.,]+(\s*(k|m|b|likes|comments|shares|saves|views))?$"""))) return true
        if (normalized.matches(Regex("""^\d+:\d+(\s*(/\s*\d+:\d+))?$"""))) return true
        if (normalized.matches(Regex("""^\d+\s*(h|hr|hrs|m|min|mins|d|w|y|s|sec|secs)(\s+ago)?$"""))) return true
        if (normalized == "just now" || normalized == "yesterday") return true

        return false
    }

    private fun cleanString(input: String): String {
        return input.lowercase().replace(Regex("[^a-z0-9\u0980-\u09FF]"), "")
    }
}
