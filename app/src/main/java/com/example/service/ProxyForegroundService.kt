package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.BurpDroidApplication
import com.example.MainActivity
import com.example.R
import java.util.Locale

class ProxyForegroundService : Service() {

    private var explicitStopHandled = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val container = (application as BurpDroidApplication).container
        when (intent?.action) {
            ACTION_STOP -> {
                explicitStopHandled = true
                performSafeShutdown(container)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_EMERGENCY_RESTORE -> {
                explicitStopHandled = true
                performSafeShutdown(container)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                explicitStopHandled = false
                val cfg = container.preferences.proxyConfig.value
                val notification = buildNotification("${cfg.bindHost}:${cfg.port}")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                container.proxyServer.start(cfg)
            }
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val container = (application as BurpDroidApplication).container
        if (!explicitStopHandled) {
            performSafeShutdown(container)
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        val container = (application as BurpDroidApplication).container
        if (!explicitStopHandled) {
            performSafeShutdown(container)
        }
        super.onDestroy()
    }

    private fun performSafeShutdown(container: com.example.di.AppContainer) {
        // 1. Release all paused intercepted requests so clients never hang
        container.interceptManager.forwardAll()
        // 2. Stop the proxy socket server
        container.proxyServer.stop()
        // 3. Deterministically restore ONLY BurpDroid's own tracked proxy/iptables changes
        //    so other browsers/apps immediately retain working internet access.
        container.magiskRootManager.cleanupOnServiceStopBlocking()
    }

    private fun localizedContext(): Context {
        val lang = (application as BurpDroidApplication).container.preferences.languageCode.value
        val locale = if (lang.startsWith("ar")) Locale.forLanguageTag("ar") else Locale.ENGLISH
        val config = Configuration(resources.configuration)
        config.setLocale(locale)
        return createConfigurationContext(config)
    }

    private fun buildNotification(endpoint: String): Notification {
        val lctx = localizedContext()
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, ProxyForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val restoreIntent = PendingIntent.getService(
            this, 2,
            Intent(this, ProxyForegroundService::class.java).apply { action = ACTION_EMERGENCY_RESTORE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val contentText = lctx.getString(R.string.proxy_service_listening, endpoint)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle(lctx.getString(R.string.proxy_service_title))
            .setContentText(contentText)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, lctx.getString(R.string.proxy_service_stop), stopIntent)
            .addAction(0, lctx.getString(R.string.proxy_service_restore), restoreIntent)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val lctx = localizedContext()
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                lctx.getString(R.string.proxy_service_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = lctx.getString(R.string.proxy_service_channel_desc)
            }
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "burpdroid_proxy_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.example.action.START_PROXY"
        const val ACTION_STOP = "com.example.action.STOP_PROXY"
        const val ACTION_EMERGENCY_RESTORE = "com.example.action.EMERGENCY_RESTORE"

        fun start(context: Context) {
            val intent = Intent(context, ProxyForegroundService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
            else context.startService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, ProxyForegroundService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }
    }
}
