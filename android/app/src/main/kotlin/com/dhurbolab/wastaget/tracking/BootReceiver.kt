package com.dhurbolab.wastaget.tracking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return

        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val prefs = context.getSharedPreferences("wastaget_service_prefs", Context.MODE_PRIVATE)
            val shouldRun = prefs.getBoolean("service_active", false)

            if (shouldRun) {
                Log.i("BootReceiver", "Device reboot detected, restoring WastageT tracking service.")
                UsageTrackingService.startService(context)
            }
        }
    }
}

