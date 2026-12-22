package com.kajo.myoutube

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/**
 * Keeps the WebView renderer process eligible to continue active HTML5 media
 * while the app is backgrounded. The actual audio remains owned by YouTube's
 * HTML5 media element inside WebView.
 */
class PlaybackKeepAliveService : Service() {
    companion object {
        const val ACTION_START = "com.kajo.myoutube.playback.START"
        const val ACTION_STOP = "com.kajo.myoutube.playback.STOP"
        private const val CHANNEL_ID = "myoutube_playback"
        private const val NOTIFICATION_ID = 4102
    }

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Pemutaran mYouTube",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Menjaga pemutaran video saat aplikasi di latar belakang." }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE)
                else @Suppress("DEPRECATION") stopForeground(true)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                val openApp = PendingIntent.getActivity(
                    this, 0, Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Notification.Builder(this, CHANNEL_ID)
                } else {
                    Notification.Builder(this)
                }
                val notification = builder
                    .setSmallIcon(android.R.drawable.ic_media_play)
                    .setContentTitle("mYouTube sedang memutar")
                    .setContentText("Audio dapat tetap berjalan saat aplikasi diminimalkan.")
                    .setContentIntent(openApp)
                    .setOngoing(true)
                    .setCategory(Notification.CATEGORY_TRANSPORT)
                    .build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
