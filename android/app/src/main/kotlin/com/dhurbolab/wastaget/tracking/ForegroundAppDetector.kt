package com.dhurbolab.wastaget.tracking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.util.Log

interface ForegroundAppListener {
    fun onForegroundAppChanged(packageName: String?)
    fun onDeviceScreenStateChanged(isInteractive: Boolean)
}

class ForegroundAppDetector(
    private val context: Context,
    private val listener: ForegroundAppListener
) {
    private val usageAccessManager = UsageAccessManager(context)
    private val handler = Handler(Looper.getMainLooper())
    private var isRunning = false
    private var lastPackage: String? = null
    private var isScreenInteractive = true

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                    listener.onDeviceScreenStateChanged(false)
                }
                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT -> {
                    isScreenInteractive = true
                    listener.onDeviceScreenStateChanged(true)
                }
            }
        }
    }

    private val pollingRunnable = object : Runnable {
        override fun run() {
            if (!isRunning) return

            if (isScreenInteractive) {
                val currentPkg = usageAccessManager.getForegroundAppPackage()
                if (currentPkg != lastPackage) {
                    lastPackage = currentPkg
                    listener.onForegroundAppChanged(currentPkg)
                }
            }

            handler.postDelayed(this, 1000L)
        }
    }

    fun start() {
        if (isRunning) return
        isRunning = true

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        context.registerReceiver(screenReceiver, filter)

        handler.post(pollingRunnable)
    }

    fun stop() {
        if (!isRunning) return
        isRunning = false
        handler.removeCallbacks(pollingRunnable)
        try {
            context.unregisterReceiver(screenReceiver)
        } catch (e: Exception) {
            // Already unregistered
        }
        lastPackage = null
    }
}

