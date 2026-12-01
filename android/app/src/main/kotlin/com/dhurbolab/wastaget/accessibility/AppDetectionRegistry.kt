package com.dhurbolab.wastaget.accessibility

import com.dhurbolab.wastaget.accessibility.adapters.*

object AppDetectionRegistry {
    private val adapters = mutableMapOf<String, AppAdapter>()

    init {
        registerAdapter(InstagramAdapter("com.instagram.android"))
        registerAdapter(InstagramAdapter("com.instagram.lite"))
        registerAdapter(FacebookAdapter("com.facebook.katana"))
        registerAdapter(FacebookAdapter("com.facebook.lite"))
        registerAdapter(YouTubeAdapter())
        registerAdapter(TikTokAdapter("com.zhiliaoapp.musically"))
        registerAdapter(TikTokAdapter("com.zhiliaoapp.musically.go"))
        registerAdapter(LikeeAdapter())
        registerAdapter(SnapchatAdapter())
    }

    fun registerAdapter(adapter: AppAdapter) {
        adapters[adapter.packageName] = adapter
    }

    fun getAdapter(packageName: String): AppAdapter? {
        return adapters[packageName]
    }

    fun isSupportedPackage(packageName: String): Boolean {
        return adapters.containsKey(packageName)
    }

    fun getAllSupportedPackages(): Set<String> {
        return adapters.keys
    }

    fun getSupportedAppCapabilities(): List<Map<String, Any>> {
        return adapters.values.map {
            mapOf(
                "packageName" to it.packageName,
                "appName" to it.appName,
                "isReelsSupported" to it.isReelsSupported,
                "isExperimental" to it.isExperimental,
                "feedType" to it.getFeedType()
            )
        }
    }
}

