package com.example.frictionapp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream

class BlockingVpnService : VpnService() {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)
    private var tunInterface: ParcelFileDescriptor? = null

    companion object {
        const val ACTION_START = "com.example.frictionapp.START_VPN"
        const val ACTION_STOP = "com.example.frictionapp.STOP_VPN"
        const val CHANNEL_ID = "vpn_block_channel"
        const val NOTIF_ID = 1
        private const val TAG = "BlockingVpnService"

        @Volatile
        var isRunning: Boolean = false
            private set
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        Log.d(TAG, "Service created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        Log.d(TAG, "onStartCommand action=$action")

        if (action == ACTION_STOP) {
            Log.d(TAG, "STOP_VPN received")
            teardownVpn()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        if (action == ACTION_START || action == null) {
            startForegroundNotification()
            startVpnTunnel()
        }

        return START_NOT_STICKY
    }

    private fun startForegroundNotification() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun startVpnTunnel() {
        if (tunInterface != null) {
            Log.d(TAG, "VPN already established - ignoring duplicate START")
            return
        }

        try {
            val builder = Builder()
            builder.setSession("FrictionVPN")
            builder.addAddress("10.0.0.1", 32)
            builder.addAddress("fd00::1", 128)
            builder.addRoute("0.0.0.0", 0)
            builder.addRoute("::", 0)
            builder.addDnsServer("8.8.8.8")

            try {
                builder.addAllowedApplication(Constants.INSTAGRAM_PACKAGE)
                Log.d(TAG, "Allowed application added: ${Constants.INSTAGRAM_PACKAGE}")
            } catch (e: PackageManager.NameNotFoundException) {
                Log.e(TAG, "Instagram not installed - cannot start VPN", e)
                stopSelf()
                return
            }

            tunInterface = builder.establish()
            if (tunInterface == null) {
                Log.e(TAG, "VPN establish() returned null")
                stopSelf()
            } else {
                Log.d(TAG, "TUN interface established - starting packet discard loop")
                isRunning = true
                startDiscardLoop()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to establish VPN tunnel", e)
            teardownVpn()
            stopSelf()
        }
    }

    private fun startDiscardLoop() {
        val tun = tunInterface ?: return
        serviceScope.launch {
            Log.d(TAG, "Discard loop started on ${Thread.currentThread().name}")
            val buffer = ByteArray(32768)
            try {
                FileInputStream(tun.fileDescriptor).use { stream ->
                    while (isActive) {
                        val bytesRead = stream.read(buffer)
                        if (bytesRead < 0) {
                            Log.d(TAG, "EOF on TUN")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Discard loop ended: ${e.javaClass.simpleName}")
            }
            Log.d(TAG, "Discard loop exited")
        }
    }

    private fun teardownVpn() {
        isRunning = false
        Log.d(TAG, "teardownVpn()")
        serviceJob.cancel()
        tunInterface?.let {
            try {
                it.close()
                Log.d(TAG, "TUN interface closed")
            } catch (e: Exception) {
                Log.d(TAG, "Error closing TUN: ${e.message}")
            }
        }
        tunInterface = null
    }

    override fun onDestroy() {
        Log.d(TAG, "onDestroy - tearing down VPN tunnel")
        teardownVpn()
        super.onDestroy()
        Log.d(TAG, "VPN tunnel torn down")
    }

    override fun onRevoke() {
        Log.d(TAG, "VPN permission revoked by system")
        teardownVpn()
        stopSelf()
        super.onRevoke()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Instagram Blocker",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shown while Instagram network access is blocked"
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Instagram Blocked")
            .setContentText("Instagram cannot access the internet.")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .build()
    }
}

