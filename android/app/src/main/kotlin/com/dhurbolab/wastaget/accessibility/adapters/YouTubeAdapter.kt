package com.dhurbolab.wastaget.accessibility.adapters

import android.graphics.Rect
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class YouTubeAdapter : AppAdapter {
    override val packageName: String = "com.google.android.youtube"
    override val appName: String = "YouTube"
    override val isExperimental: Boolean = false
    override val isReelsSupported: Boolean = true

    companion object {
        private const val TAG = "YouTubeAdapter"

        private val SHORTS_CONTAINER_IDS = listOf(
            "reel_recycler",
            "shorts_player",
            "reel_player_fragment",
            "reel_player_page_container",
            "reel_watch_fragment",
            "reel_watch",
            "reel_player",
            "shorts_container",
            "reel_feed_layout",
            "reel_view_pager",
            "shorts_video",
            "reel_progress_bar",
            "reel_time_bar"
        )

        private val YT_IGNORE_TOKENS = setOf(
            "like", "liked", "dislike", "disliked",
            "comment", "comments", "share", "remix", "save", "saved",
            "subscribe", "subscribed", "unsubscribe", "join",
            "shorts", "home", "subscriptions", "you", "library", "explore",
            "create", "search", "cast", "more", "more options",
            "sound", "original sound", "sound used", "live", "sponsored", "ad",
            "pause video", "play video", "mute", "unmute", "captions"
        )
    }

    override fun isExplicitlyNonFeed(rootNode: AccessibilityNodeInfo?, event: AccessibilityEvent): Boolean {
        if (rootNode == null) return false

        val screenBounds = getScreenBounds(rootNode)
        val minRightX = (screenBounds.width() * 0.68f).toInt()

        // Inspect full hierarchy first: when a Short is opened from Home / Subscriptions / Search,
        // the underlying Home/Subscriptions tab stays marked selected underneath the Shorts player!
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(rootNode)
        var inspected = 0
        var hasBrowseShelf = false
        var hasShortsContainer = false
        var hasRegularWatchPageMarker = false
        var hasNonShortsSelectedTab = false
        var hasShortsSelectedTab = false
        var hasLikeRight = false
        var hasCommentRight = false

        while (queue.isNotEmpty() && inspected < 340) {
            val node = queue.removeFirst()
            inspected++

            if (node != rootNode && !isContainerOnScreen(node, screenBounds)) {
                continue
            }

            val viewId = node.viewIdResourceName ?: ""
            for (id in SHORTS_CONTAINER_IDS) {
                if (viewId.contains(id, ignoreCase = true)) {
                    hasShortsContainer = true
                }
            }
            if (viewId.contains("shorts_shelf_root", ignoreCase = true) ||
                viewId.contains("browse_results", ignoreCase = true)
            ) {
                hasBrowseShelf = true
            }

            if (isContentNodeVisible(node, screenBounds)) {
                val desc = node.contentDescription?.toString()?.trim() ?: ""
                val text = node.text?.toString()?.trim() ?: ""
                val descLower = desc.lowercase()
                val textLower = text.lowercase()

                val isSelectedTab = node.isSelected || descLower.startsWith("selected")
                if (isSelectedTab) {
                    if (descLower.contains("shorts") || textLower == "shorts") {
                        hasShortsSelectedTab = true
                    } else if (descLower.contains("home") || descLower.contains("subscriptions") ||
                        descLower.contains("you,") || descLower.contains("library") || descLower.contains("explore")
                    ) {
                        hasNonShortsSelectedTab = true
                    }
                }

                // Normal long-form watch page actions (absent in Shorts)
                if (textLower == "save to playlist" || textLower == "up next" ||
                    textLower == "clip" || textLower == "download"
                ) {
                    hasRegularWatchPageMarker = true
                }

                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (rect.left > minRightX) {
                    if (descLower.startsWith("like") || descLower.contains("like this") ||
                        descLower.contains("পছন্দ") || textLower == "like"
                    ) {
                        hasLikeRight = true
                    }
                    if (descLower.contains("comment") || descLower.contains("মন্তব্য") ||
                        textLower == "comment"
                    ) {
                        hasCommentRight = true
                    }
                }
            }

            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                queue.add(child)
            }
        }

        if (hasShortsContainer || hasShortsSelectedTab || (hasLikeRight && hasCommentRight)) {
            return false
        }
        return hasNonShortsSelectedTab || hasBrowseShelf || hasRegularWatchPageMarker
    }

    override fun isShortVideoFeed(rootNode: AccessibilityNodeInfo?, event: AccessibilityEvent): Boolean {
        if (rootNode == null) {
            val cls = event.className?.toString() ?: ""
            return cls.contains("ReelWatch", ignoreCase = true) || cls.contains("Shorts", ignoreCase = true)
        }

        if (isExplicitlyNonFeed(rootNode, event)) {
            return false
        }

        val screenBounds = getScreenBounds(rootNode)

        // 1. Definitive Shorts player / ViewPager container IDs
        if (hasMatchingVisibleNode(rootNode, SHORTS_CONTAINER_IDS, screenBounds)) {
            return true
        }

        // 2. Shorts tab explicitly selected OR "Sound used" marker + vertical right action bar
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(rootNode)
        var inspected = 0
        var hasSoundUsed = false
        var hasLikeRight = false
        var hasCommentRight = false
        val minRightX = (screenBounds.width() * 0.68f).toInt()

        while (queue.isNotEmpty() && inspected < 340) {
            val node = queue.removeFirst()
            inspected++

            if (node != rootNode && !isContainerOnScreen(node, screenBounds)) {
                continue
            }

            if (isContentNodeVisible(node, screenBounds)) {
                val desc = node.contentDescription?.toString()?.trim()?.lowercase() ?: ""
                val text = node.text?.toString()?.trim()?.lowercase() ?: ""

                if ((desc.contains("shorts") || text == "shorts") &&
                    (node.isSelected || desc.startsWith("selected"))
                ) {
                    return true
                }

                if (desc.contains("sound used") || text.contains("sound used") ||
                    desc.contains("original sound") || text.contains("original sound")
                ) {
                    hasSoundUsed = true
                }

                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (rect.left > minRightX) {
                    if (desc.startsWith("like") || desc.contains("like this") ||
                        desc.contains("পছন্দ") || text == "like"
                    ) {
                        hasLikeRight = true
                    }
                    if (desc.contains("comment") || desc.contains("মন্তব্য") ||
                        text == "comment"
                    ) {
                        hasCommentRight = true
                    }
                }
            }

            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                queue.add(child)
            }
        }

        return hasSoundUsed || (hasLikeRight && hasCommentRight)
    }

    override fun isAdvertisement(rootNode: AccessibilityNodeInfo?, event: AccessibilityEvent): Boolean {
        val nodeToInspect = rootNode ?: event.source ?: return false
        val screenBounds = getScreenBounds(nodeToInspect)

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(nodeToInspect)

        var inspected = 0
        while (queue.isNotEmpty() && inspected < 150) {
            val node = queue.removeFirst()
            inspected++

            if (node != nodeToInspect && !isContainerOnScreen(node, screenBounds)) {
                continue
            }

            val viewId = node.viewIdResourceName ?: ""
            if (isContentNodeVisible(node, screenBounds)) {
                if (viewId.contains("ad_badge", ignoreCase = true) ||
                    viewId.contains("ad_layout", ignoreCase = true) ||
                    viewId.contains("skip_ad", ignoreCase = true) ||
                    viewId.contains("companion_ad", ignoreCase = true)
                ) {
                    return true
                }

                val text = node.text?.toString()?.trim()?.lowercase() ?: ""
                val desc = node.contentDescription?.toString()?.trim()?.lowercase() ?: ""

                if (text == "ad" || text.startsWith("ad •") || text == "sponsored" || text == "বিজ্ঞাপন" ||
                    desc == "ad" || desc.startsWith("ad •") || desc == "sponsored" || desc == "বিজ্ঞাপন" ||
                    text == "visit advertiser" || desc == "visit advertiser" ||
                    (node.isClickable && (text == "install" || text == "install now" || text == "shop now" || text == "learn more" ||
                        desc == "install" || desc == "install now" || desc == "shop now" || desc == "learn more"))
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
        val screenW = screenBounds.width()
        val screenH = screenBounds.height()
        val minTopY = (screenH * 0.35f).toInt()
        val maxBottomY = (screenH * 0.96f).toInt()
        val maxRightX = (screenW * 0.80f).toInt()

        var channelHandle: String? = null
        val textTitleCandidates = mutableListOf<String>()
        val descTitleCandidates = mutableListOf<String>()

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(nodeToInspect)
        var inspected = 0

        while (queue.isNotEmpty() && inspected < 350) {
            val node = queue.removeFirst()
            inspected++

            if (node != nodeToInspect && !isContainerOnScreen(node, screenBounds)) {
                continue
            }

            if (isContentNodeVisible(node, screenBounds)) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                val text = node.text?.toString()?.trim() ?: ""
                val desc = node.contentDescription?.toString()?.trim() ?: ""
                val viewId = node.viewIdResourceName ?: ""

                if (rect.centerY() in minTopY..maxBottomY && rect.centerX() in 0..maxRightX) {
                    if (text.startsWith("@") && text.length >= 2) {
                        channelHandle = text
                    } else if (desc.startsWith("@") && desc.length >= 2) {
                        channelHandle = desc.split(" ", "\n", "•")[0]
                    } else if ((viewId.contains("channel", true) || viewId.contains("author", true)) &&
                        text.isNotEmpty() && !isYtBoilerplate(text)
                    ) {
                        channelHandle = text
                    } else if (desc.contains("Go to channel", ignoreCase = true)) {
                        val cleaned = desc.replace("Go to channel", "", ignoreCase = true).trim()
                        if (cleaned.isNotEmpty() && !isYtBoilerplate(cleaned)) channelHandle = cleaned
                    } else if (desc.startsWith("Subscribe to ", ignoreCase = true)) {
                        val cleaned = desc.substring(13).trim()
                        if (cleaned.isNotEmpty() && !isYtBoilerplate(cleaned)) channelHandle = cleaned
                    } else if (text.isNotEmpty() && !isYtBoilerplate(text) && text != channelHandle) {
                        textTitleCandidates.add(text)
                    } else if (desc.isNotEmpty() && !isYtBoilerplate(desc) && desc != channelHandle &&
                        !desc.contains(", tab ", ignoreCase = true)
                    ) {
                        descTitleCandidates.add(desc)
                    }
                }
            }

            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                queue.add(child)
            }
        }

        val creatorPrefix = channelHandle?.let { cleanString(it).take(20).ifEmpty { null } }
        val bestTitle = textTitleCandidates.maxByOrNull { it.length }
            ?: descTitleCandidates.maxByOrNull { it.length }
        val cleanTitle = bestTitle?.let { cleanString(it).take(28).ifEmpty { null } }

        if (creatorPrefix != null && cleanTitle != null) {
            val sig = "${creatorPrefix}_$cleanTitle"
            Log.i(TAG, "extractVideoSignature: Creator+Title -> $sig")
            return sig
        }

        if (cleanTitle != null && cleanTitle.length >= 6) {
            val sig = "yt_cap_$cleanTitle"
            Log.i(TAG, "extractVideoSignature: Title -> $sig")
            return sig
        }

        val uniqueStrings = extractUniqueContentStrings(nodeToInspect, maxNodes = 320)
        if (uniqueStrings.isNotEmpty()) {
            val filtered = uniqueStrings.filter { !isYtBoilerplate(it) && cleanString(it).length >= 3 }
            if (filtered.isNotEmpty()) {
                val fingerprint = filtered.take(3).joinToString("||")
                val prefix = creatorPrefix ?: "yt"
                val sig = "${prefix}_${fingerprint.hashCode()}"
                Log.i(TAG, "extractVideoSignature: VisibleStrings -> $sig")
                return sig
            }
        }

        if (creatorPrefix != null) {
            return "yt_$creatorPrefix"
        }

        return null
    }

    override fun getFeedType(): String = "YouTube Shorts"

    private fun isYtBoilerplate(str: String): Boolean {
        val normalized = str.lowercase().replace(Regex("\\s+"), " ").trim()
        if (YT_IGNORE_TOKENS.contains(normalized)) return true
        if (normalized.contains(", tab ") && normalized.contains(" of ")) return true
        if (normalized.startsWith("selected.") && normalized.contains("tab")) return true
        if (normalized.matches(Regex("""^[\d.,]+[kKmMbB]?$"""))) return true
        if (normalized.matches(Regex("""^\d+:\d+(\s*/\s*\d+:\d+)?$"""))) return true
        if (normalized.startsWith("sound used") || normalized.contains("go to channel")) return true
        if (normalized.startsWith("subscribe to ")) return true
        if (normalized == "please wait" || normalized == "loading" || normalized == "loading...") return true
        if (normalized.contains("contains music") || normalized.startsWith("original sound")) return true
        if (normalized.matches(Regex("""^\d+\s+minutes?.*seconds?.*$"""))) return true
        if (normalized.contains("seconds of") && normalized.contains("minute")) return true
        if (normalized.contains("double tap") || normalized.contains("seek slider")) return true
        return false
    }

    private fun cleanString(input: String): String {
        return input.lowercase().replace(Regex("[^a-z0-9\u0980-\u09FF]"), "")
    }

    private fun hasMatchingVisibleNode(
        root: AccessibilityNodeInfo,
        identifiers: List<String>,
        screenBounds: Rect
    ): Boolean {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var inspected = 0

        while (queue.isNotEmpty() && inspected < 340) {
            val node = queue.removeFirst()
            inspected++

            if (node != root && !isContainerOnScreen(node, screenBounds)) {
                continue
            }

            if (node.isVisibleToUser) {
                val viewId = node.viewIdResourceName
                if (viewId != null) {
                    for (id in identifiers) {
                        if (viewId.contains(id, ignoreCase = true)) return true
                    }
                }
                val desc = node.contentDescription
                if (desc != null) {
                    for (id in identifiers) {
                        if (desc.contains(id, ignoreCase = true)) return true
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
}
