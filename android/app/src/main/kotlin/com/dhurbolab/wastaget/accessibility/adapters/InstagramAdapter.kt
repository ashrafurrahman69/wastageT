package com.dhurbolab.wastaget.accessibility.adapters

import android.graphics.Rect
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class InstagramAdapter(
    override val packageName: String = "com.instagram.android"
) : AppAdapter {
    override val appName: String = if (packageName.contains("lite")) "Instagram Lite" else "Instagram"
    override val isExperimental: Boolean = packageName.contains("lite")
    override val isReelsSupported: Boolean = true

    companion object {
        private const val TAG = "InstagramAdapter"

        private val IG_REEL_INDICATORS = listOf(
            "clips_viewer",
            "reel_viewer",
            "clips_video_container",
            "layout_clips_item",
            "clips_media_component",
            "clips_caption_component",
            "clips_swipe_refresh",
            "reel_root",
            "clips_item_view"
        )

        private val IG_BOILERPLATE = setOf(
            "like", "liked", "unlike",
            "comment", "comments", "view all comments", "add a comment", "add a comment...",
            "share", "send", "save", "saves", "saved",
            "more", "see more", "see less", "options", "more options",
            "audio", "original audio", "remix", "remix this reel",
            "follow", "following", "subscribe", "subscribed",
            "double tap to play or pause", "pause video", "play video",
            "mute", "unmute", "volume",
            "sponsored", "sponsored reel by", "paid partnership",
            "home", "explore", "profile", "notifications", "reels", "create"
        )
    }

    override fun isExplicitlyNonFeed(rootNode: AccessibilityNodeInfo?, event: AccessibilityEvent): Boolean {
        if (rootNode == null) return false

        if (hasAnyMatchingKeyword(
                rootNode,
                listOf("direct_thread", "direct_inbox", "profile_pager", "feed_tab", "Stories"),
                maxNodes = 90
            )
        ) {
            return true
        }

        // Check bottom navigation tabs: Home / Search / Profile explicitly selected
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
                    val desc = (node.contentDescription?.toString() ?: node.text?.toString() ?: "").lowercase()
                    val selected = node.isSelected || desc.startsWith("selected")
                    if (selected && (desc.contains("home") || desc.contains("search") || desc.contains("profile") || desc.contains("explore"))) {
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
            return eventClass.contains("Clips", ignoreCase = true) ||
                eventClass.contains("Reel", ignoreCase = true)
        }

        // 1. Check non-feed surfaces FIRST (prevents Home feed "Reel by ..." cards from counting!)
        if (isExplicitlyNonFeed(rootNode, event)) {
            return false
        }

        // 2. Fullscreen Reels indicators
        if (hasAnyMatchingKeyword(rootNode, IG_REEL_INDICATORS, maxNodes = 200)) {
            return true
        }

        // 3. Check if Reels tab is selected OR vertical action rail is present
        val screenBounds = getScreenBounds(rootNode)
        val minRightX = (screenBounds.width() * 0.72f).toInt()
        val minTopY = (screenBounds.height() * 0.30f).toInt()
        var hasLikeRight = false
        var hasCommentRight = false

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(rootNode)
        var inspected = 0

        while (queue.isNotEmpty() && inspected < 180) {
            val node = queue.removeFirst()
            inspected++
            if (node != rootNode && !isContainerOnScreen(node, screenBounds)) continue

            if (isContentNodeVisible(node, screenBounds)) {
                val desc = node.contentDescription?.toString()?.trim()?.lowercase() ?: ""
                if (desc.contains("reels") && (node.isSelected || desc.startsWith("selected"))) {
                    return true
                }

                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (rect.left > minRightX && rect.top > minTopY) {
                    if (desc.contains("like")) hasLikeRight = true
                    if (desc.contains("comment")) hasCommentRight = true
                }
            }

            if (hasLikeRight && hasCommentRight) return true

            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                queue.add(child)
            }
        }

        return eventClass.contains("Clips", ignoreCase = true)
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

            if (isContentNodeVisible(node, screenBounds)) {
                val text = node.text?.toString()?.trim()?.lowercase() ?: ""
                val desc = node.contentDescription?.toString()?.trim()?.lowercase() ?: ""

                if (desc.startsWith("sponsored reel by") || desc == "sponsored" ||
                    text == "sponsored" || text == "paid partnership" ||
                    (node.isClickable && (text == "shop now" || text == "install now" || text == "learn more" || text == "download" ||
                        desc == "shop now" || desc == "install now" || desc == "learn more" || desc == "download"))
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

        val creatorPrefix = if (!creator.isNullOrEmpty()) {
            cleanString(creator).take(20).ifEmpty { null }
        } else {
            null
        }

        val cleanCaption = if (!caption.isNullOrEmpty()) cleanString(caption).take(25).ifEmpty { null } else null

        if (creatorPrefix != null && cleanCaption != null) {
            val sig = "${creatorPrefix}_$cleanCaption"
            Log.i(TAG, "extractVideoSignature: Creator+Caption -> $sig")
            return sig
        }

        if (cleanCaption != null && cleanCaption.length >= 6) {
            val sig = "ig_cap_$cleanCaption"
            Log.i(TAG, "extractVideoSignature: Caption -> $sig")
            return sig
        }

        val contentStrings = extractUniqueContentStrings(nodeToInspect, maxNodes = 160)
        if (contentStrings.isNotEmpty()) {
            val valid = contentStrings.filter { !IG_BOILERPLATE.contains(it.lowercase()) && cleanString(it).length >= 3 }
            if (valid.isNotEmpty()) {
                val fingerprint = valid.take(3).joinToString("||")
                val prefix = creatorPrefix ?: "ig"
                return "${prefix}_${fingerprint.hashCode()}"
            }
        }

        if (creatorPrefix != null) {
            return "ig_$creatorPrefix"
        }

        return null
    }

    override fun getFeedType(): String = "Instagram Reels"

    private fun extractCreator(root: AccessibilityNodeInfo, screenBounds: Rect): String? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var inspected = 0

        while (queue.isNotEmpty() && inspected < 200) {
            val node = queue.removeFirst()
            inspected++

            if (node != root && !isContainerOnScreen(node, screenBounds)) {
                continue
            }

            if (isContentNodeVisible(node, screenBounds)) {
                val desc = node.contentDescription?.toString()?.trim()
                if (!desc.isNullOrEmpty()) {
                    if (desc.startsWith("Reel by ", ignoreCase = true)) {
                        val name = desc.substring(8).split("•", ",", "-")[0].trim()
                        if (name.isNotEmpty()) return name
                    }
                    if (desc.startsWith("Sponsored Reel by ", ignoreCase = true)) {
                        val name = desc.substring(18).split("•", ",", "-")[0].trim()
                        if (name.isNotEmpty()) return name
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
        val minTopY = (screenH * 0.30f).toInt()
        val maxBottomY = (screenH * 0.92f).toInt()
        val maxLeftX = (screenW * 0.78f).toInt()

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var inspected = 0
        val candidates = mutableListOf<String>()

        while (queue.isNotEmpty() && inspected < 200) {
            val node = queue.removeFirst()
            inspected++

            if (node != root && !isContainerOnScreen(node, screenBounds)) {
                continue
            }

            if (isContentNodeVisible(node, screenBounds)) {
                val text = node.text?.toString()?.trim()
                if (!text.isNullOrEmpty() &&
                    text.length >= 6 &&
                    !IG_BOILERPLATE.contains(text.lowercase()) &&
                    (creatorName == null || !text.equals(creatorName, ignoreCase = true))
                ) {
                    val rect = Rect()
                    node.getBoundsInScreen(rect)
                    if (rect.top > minTopY && rect.bottom < maxBottomY && rect.left < maxLeftX) {
                        candidates.add(text)
                    }
                }
            }

            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                queue.add(child)
            }
        }

        return candidates.maxByOrNull { it.length }
    }

    private fun cleanString(input: String): String {
        return input.lowercase().replace(Regex("[^a-z0-9\u0980-\u09FF]"), "")
    }
}
