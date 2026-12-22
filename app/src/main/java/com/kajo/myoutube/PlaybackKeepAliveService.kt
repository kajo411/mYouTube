package com.kajo.myoutube

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat

/**
 * Keeps WebView media alive and publishes its playback state as an Android media session.
 */
class PlaybackKeepAliveService : Service() {
    companion object {
        const val ACTION_START = "com.kajo.myoutube.playback.START"
        const val ACTION_STOP = "com.kajo.myoutube.playback.STOP"
        const val ACTION_METADATA = "com.kajo.myoutube.playback.METADATA"
        const val ACTION_STATE = "com.kajo.myoutube.playback.STATE"
        const val EXTRA_PLAYING = "playing"
        const val ACTION_MEDIA_PLAY = "com.kajo.myoutube.playback.MEDIA_PLAY"
        const val ACTION_MEDIA_PAUSE = "com.kajo.myoutube.playback.MEDIA_PAUSE"
        const val EXTRA_TITLE = "title"
        const val EXTRA_ARTIST = "artist"
        const val EXTRA_DURATION = "duration"
        private const val CHANNEL_ID = "myoutube_playback"
        private const val NOTIFICATION_ID = 4102
    }

    private lateinit var mediaSession: MediaSessionCompat
    private var title = "YouTube"
    private var artist = "mYouTube"
    private var durationMs = 0L
    private var isPlaying = true
    private var playbackWakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "mYouTube media playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Media playback controls for mYouTube." }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        mediaSession = MediaSessionCompat(this, "mYouTube").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    isPlaying = true
                    sendMediaCommand(ACTION_MEDIA_PLAY)
                    publishPlaybackState()
                    publishNotification()
                }

                override fun onPause() {
                    isPlaying = false
                    sendMediaCommand(ACTION_MEDIA_PAUSE)
                    publishPlaybackState()
                    publishNotification()
                }

                override fun onStop() {
                    isPlaying = false
                    sendMediaCommand(ACTION_MEDIA_PAUSE)
                    publishPlaybackState()
                    publishNotification()
                }
            })
            setFlags(
                MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or
                    MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS
            )
            isActive = true
        }
        publishMetadata()
        publishPlaybackState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                releasePlaybackWakeLock()
                if (::mediaSession.isInitialized) {
                    mediaSession.isActive = false
                    mediaSession.release()
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE)
                else stopForeground(true)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STATE -> {
                isPlaying = intent.getBooleanExtra(EXTRA_PLAYING, isPlaying)
                if (isPlaying) acquirePlaybackWakeLock() else releasePlaybackWakeLock()
                publishPlaybackState()
                publishNotification()
            }
            ACTION_METADATA -> {
                title = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: title
                artist = intent.getStringExtra(EXTRA_ARTIST)?.takeIf { it.isNotBlank() } ?: artist
                durationMs = intent.getLongExtra(EXTRA_DURATION, durationMs).coerceAtLeast(0L)
                publishMetadata()
                publishNotification()
            }
            ACTION_START, null -> {
                isPlaying = true
                acquirePlaybackWakeLock()
                publishPlaybackState()
                publishNotification()
            }
        }
        return START_NOT_STICKY
    }

    private fun acquirePlaybackWakeLock() {
        if (playbackWakeLock?.isHeld == true) return
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        playbackWakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mYouTube:Playback").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun releasePlaybackWakeLock() {
        playbackWakeLock?.let { lock ->
            if (lock.isHeld) lock.release()
        }
        playbackWakeLock = null
    }

    private fun publishMetadata() {
        if (!::mediaSession.isInitialized) return
        mediaSession.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, artist)
                .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, "mYouTube")
                .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, durationMs)
                .build()
        )
    }

    private fun publishPlaybackState() {
        if (!::mediaSession.isInitialized) return
        val actions = PlaybackStateCompat.ACTION_PLAY or
            PlaybackStateCompat.ACTION_PAUSE or PlaybackStateCompat.ACTION_PLAY_PAUSE or
            PlaybackStateCompat.ACTION_STOP
        mediaSession.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(actions)
                .setState(
                    if (isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED,
                    PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN,
                    if (isPlaying) 1f else 0f
                )
                .build()
        )
    }

    private fun sendMediaCommand(action: String) {
        sendBroadcast(Intent(action).setPackage(packageName))
    }

    private fun publishNotification() {
        if (!::mediaSession.isInitialized) return
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = androidx.core.app.NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(artist)
            .setContentIntent(openApp)
            .setOngoing(isPlaying)
            .setVisibility(androidx.core.app.NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(androidx.core.app.NotificationCompat.CATEGORY_TRANSPORT)
            .setStyle(
                androidx.media.app.NotificationCompat.MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0)
            )
            .addAction(
                androidx.core.app.NotificationCompat.Action(
                    if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                    if (isPlaying) "Pause" else "Play",
                    createMediaActionPendingIntent(if (isPlaying) ACTION_MEDIA_PAUSE else ACTION_MEDIA_PLAY)
                )
            )
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createMediaActionPendingIntent(action: String): PendingIntent {
        val intent = Intent(this, MediaActionReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            this,
            if (action == ACTION_MEDIA_PLAY) 1 else 2,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    override fun onDestroy() {
        releasePlaybackWakeLock()
        if (::mediaSession.isInitialized) {
            mediaSession.isActive = false
            mediaSession.release()
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
