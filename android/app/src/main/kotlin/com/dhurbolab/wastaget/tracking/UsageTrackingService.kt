package com.dhurbolab.wastaget.tracking

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.util.Log

class UsageTrackingService : Service() {

    companion object {
        private const val TAG = "UsageTrackingService"
        var isServiceRunning = false
            private set

        const val ACTION_START = "com.dhurbolab.wastaget.START_TRACKING"
        const val ACTION_STOP = "com.dhurbolab.wastaget.STOP_TRACKING"

        fun startService(context: Context) {
            val intent = Intent(context, UsageTrackingService::class.java).apply {
                action = ACTION_START
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, UsageTrackingService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private var foregroundAppDetector: ForegroundAppDetector? = null

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "Creating UsageTrackingService...")
        SessionManager.init(this)

        val notification = NotificationHelper.buildForegroundNotification(
            this,
            "Monitoring screen time & digital wellbeing"
        )
        startForeground(NotificationHelper.NOTIFICATION_TRACKING_ID, notification)

        foregroundAppDetector = ForegroundAppDetector(this, SessionManager).also {
            it.start()
        }

        isServiceRunning = true

        // Mark in prefs that tracking is enabled
        getSharedPreferences("wastaget_service_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("service_active", true)
            .apply()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            Log.i(TAG, "Received ACTION_STOP, stopping tracking service.")
            stopSelf()
            return START_NOT_STICKY
        }

        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.i(TAG, "Destroying UsageTrackingService...")
        foregroundAppDetector?.stop()
        foregroundAppDetector = null

        SessionManager.onServiceDestroyed()
        isServiceRunning = false

        getSharedPreferences("wastaget_service_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("service_active", false)
            .apply()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

