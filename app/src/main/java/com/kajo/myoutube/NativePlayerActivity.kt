package com.kajo.myoutube

import android.app.Activity
import android.content.ComponentName
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.PlayerView
import com.google.common.util.concurrent.ListenableFuture

class NativePlayerActivity : Activity() {
    private lateinit var playerView: PlayerView
    private lateinit var statusView: TextView
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val loadingTimeout = Runnable {
        if (!isFinishing && statusView.visibility == android.view.View.VISIBLE) {
            statusView.text = "Video is taking too long to load. Go back and try again."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(android.R.color.black)

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        playerView = PlayerView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            useController = true
            setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
        }
        statusView = TextView(this).apply {
            text = "Loading video…"
            setTextColor(Color.WHITE)
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(40, 24, 40, 24)
        }
        root.addView(playerView)
        root.addView(statusView, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))
        setContentView(root)
        mainHandler.postDelayed(loadingTimeout, 30_000L)

        val token = SessionToken(this, ComponentName(this, LibreTubePlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        controllerFuture = future
        future.addListener({
            if (!isFinishing && !isDestroyed) {
                runCatching {
                    val controller = future.get()
                    playerView.player = controller
                    controller.addListener(object : Player.Listener {
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (playbackState == Player.STATE_READY) {
                                mainHandler.removeCallbacks(loadingTimeout)
                                statusView.visibility = android.view.View.GONE
                            } else if (playbackState == Player.STATE_BUFFERING) {
                                statusView.visibility = android.view.View.VISIBLE
                                statusView.text = "Loading video…"
                            }
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            mainHandler.removeCallbacks(loadingTimeout)
                            statusView.visibility = android.view.View.VISIBLE
                            statusView.text = "Couldn't play this video. Go back and try another video."
                            android.util.Log.e("mYouTubeNativePlayer", "Native playback error: ${error.errorCodeName}", error)
                        }
                    })
                    if (controller.playbackState == Player.STATE_READY) {
                        statusView.visibility = android.view.View.GONE
                        mainHandler.removeCallbacks(loadingTimeout)
                    }
                }.onFailure {
                    android.util.Log.e("mYouTubeNativePlayer", "Player connection failed", it)
                    statusView.text = "Couldn't connect to the video player. Go back and try again."
                }
            }
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onStop() {
        playerView.player = null
        super.onStop()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(loadingTimeout)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        super.onDestroy()
    }
}
