package com.example.frictionapp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MonitoringService : Service() {

    private var pollJob: Job? = null
    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)

    companion object {
        const val ACTION_START = "com.example.frictionapp.START_MONITORING"
        const val ACTION_STOP = "com.example.frictionapp.STOP_MONITORING"
        const val CHANNEL_ID = "frix_monitoring_channel"
        const val NOTIF_ID = 2
        private const val TAG = "MonitoringService"

        @Volatile
        var isRunning: Boolean = false
            private set
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        Log.d(TAG, "MonitoringService created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "onStartCommand action=${intent?.action}")
        if (intent?.action == ACTION_STOP) {
            stopMonitoring()
            return START_NOT_STICKY
        }
        startForegroundServiceNotification()
        startMonitoringLoop()
        return START_STICKY
    }

    private fun startForegroundServiceNotification() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
        isRunning = true
        setMonitoringPreference(true)
    }

    private fun startMonitoringLoop() {
        if (pollJob?.isActive == true) return
        pollJob = serviceScope.launch {
            Log.d(TAG, "Polling loop started (interval: ${Constants.MONITOR_POLL_INTERVAL_MS}ms)")
            while (isActive) {
                delay(Constants.MONITOR_POLL_INTERVAL_MS)
                if (!isActive) break

                val isForeground = UsageStatsHelper.isInstagramForeground(applicationContext)
                Log.d(TAG, "Instagram foreground: $isForeground")

                if (isForeground) {
                    val prefs = getSharedPreferences(Constants.PREFS_NAME, MODE_PRIVATE)
                    val currentUsage = prefs.getLong(Constants.KEY_USAGE_SECONDS, 0L)
                    val updatedUsage = currentUsage + 3L
                    prefs.edit().putLong(Constants.KEY_USAGE_SECONDS, updatedUsage).apply()
                    Log.d(TAG, "Instagram usage updated: $updatedUsage seconds")

                    val limit = prefs.getLong(
                        Constants.KEY_USAGE_LIMIT_SECONDS,
                        Constants.DEFAULT_LIMIT_SECONDS
                    )
                    val autoBlockTriggered =
                        prefs.getBoolean(Constants.KEY_AUTO_BLOCK_TRIGGERED, false)

                    if (updatedUsage >= limit &&
                        !autoBlockTriggered &&
                        !BlockingVpnService.isRunning
                    ) {
                        Log.d(
                            TAG,
                            "Usage limit reached ($updatedUsage >= $limit). Triggering automatic VPN block."
                        )
                        if (VpnService.prepare(applicationContext) == null) {
                            prefs.edit().putBoolean(Constants.KEY_AUTO_BLOCK_TRIGGERED, true).apply()
                            val vpnIntent = Intent(
                                applicationContext,
                                BlockingVpnService::class.java
                            ).apply {
                                action = BlockingVpnService.ACTION_START
                            }
                            ContextCompat.startForegroundService(applicationContext, vpnIntent)
                        } else {
                            Log.w(TAG, "VPN consent not granted; cannot auto-start VPN.")
                        }
                    }
                }
            }
        }
    }

    private fun stopMonitoring() {
        Log.d(TAG, "Stopping MonitoringService")
        pollJob?.cancel()
        serviceJob.cancel()
        isRunning = false
        setMonitoringPreference(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        Log.d(TAG, "MonitoringService destroyed")
        pollJob?.cancel()
        serviceJob.cancel()
        isRunning = false
        setMonitoringPreference(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun setMonitoringPreference(active: Boolean) {
        val prefs = getSharedPreferences(Constants.PREFS_NAME, MODE_PRIVATE)
        prefs.edit().putBoolean(Constants.KEY_IS_MONITORING, active).apply()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "FRIX Usage Monitor",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Notifies when Instagram usage monitoring is active"
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val launchIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("FRIX Monitoring Active")
            .setContentText("Monitoring Instagram foreground usage")
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }
}
