package com.kajo.myoutube

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.media.MediaCodecList
import android.media.MediaFormat
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

/** Optional native player for direct video URLs shared by the user. */
@UnstableApi
class HdrPlayerActivity : Activity() {
    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var urlInput: EditText
    private lateinit var status: TextView
    private lateinit var capabilityInfo: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        window.decorView.systemUiVisibility =
            window.decorView.systemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()

        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(dp(16), dp(14), dp(16), dp(12))
        }
        root.addView(TextView(this).apply {
            text = "HDR Video Player"
            textSize = 22f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, dp(6))
        })
        root.addView(TextView(this).apply {
            text = "Play a direct video URL. HDR output depends on the video, decoder, Android device, and display."
            textSize = 13f
            setTextColor(0xFFBDBDBD.toInt())
            setPadding(0, 0, 0, dp(12))
        })
        urlInput = EditText(this).apply {
            hint = "https://example.com/video.mp4"
            setSingleLine(true)
            textSize = 14f
            setTextColor(Color.WHITE)
            setHintTextColor(0xFF888888.toInt())
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundColor(0xFF202020.toInt())
            setText(extractSharedUrl(intent))
        }
        root.addView(urlInput, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(52)
        ))

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, dp(10))
        }
        actions.addView(Button(this).apply {
            text = "Play"
            setOnClickListener { playUrl(urlInput.text.toString()) }
        })
        actions.addView(Button(this).apply {
            text = "Stop"
            setOnClickListener { player?.stop(); status.text = "Playback stopped." }
        })
        root.addView(actions)

        playerView = PlayerView(this).apply {
            useController = true
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
            setShutterBackgroundColor(Color.BLACK)
            setBackgroundColor(Color.BLACK)
        }
        root.addView(playerView, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        status = TextView(this).apply {
            text = "Ready. Share a direct video URL to mYouTube or paste one above."
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(0, dp(10), 0, dp(6))
        }
        root.addView(status)
        capabilityInfo = TextView(this).apply {
            textSize = 12f
            setTextColor(0xFFBDBDBD.toInt())
            text = readHdrCapabilities()
            setPadding(0, 0, 0, dp(6))
        }
        root.addView(ScrollView(this).apply {
            addView(capabilityInfo)
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(92)
        ))
        root.addView(Button(this).apply {
            text = "Open mYouTube"
            setOnClickListener {
                startActivity(Intent(this@HdrPlayerActivity, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                })
            }
        })
        setContentView(root)
    }

    private fun extractSharedUrl(source: Intent?): String {
        if (source?.action != Intent.ACTION_SEND) return ""
        val shared = source.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        return Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE).find(shared)?.value.orEmpty()
    }

    private fun readHdrCapabilities(): String {
        val hdrTypes = if (android.os.Build.VERSION.SDK_INT >= 24) {
            window.decorView.display?.hdrCapabilities?.supportedHdrTypes?.toSet().orEmpty()
        } else emptySet()
        val hdr10 = hdrTypes.contains(android.view.Display.HdrCapabilities.HDR_TYPE_HDR10)
        val hdr10Plus = hdrTypes.contains(android.view.Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS)
        val dolbyVision = hdrTypes.contains(android.view.Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION)
        val hevcMain10 = runCatching {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_HEVC, 3840, 2160)
            format.setInteger(MediaFormat.KEY_PROFILE, android.media.MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10)
            MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(format) != null
        }.getOrDefault(false)
        return "Display: HDR10 ${yesNo(hdr10)} · HDR10+ ${yesNo(hdr10Plus)} · Dolby Vision ${yesNo(dolbyVision)}\n" +
            "HEVC Main10 decoder: ${yesNo(hevcMain10)}\n" +
            "Capability detection is not proof that a specific stream is HDR."
    }

    private fun yesNo(value: Boolean) = if (value) "supported" else "not detected"

    private fun inspectVideoTracks(tracks: Tracks) {
        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_VIDEO || group.length == 0) continue

            val selectedIndex = (0 until group.length).firstOrNull { group.isTrackSelected(it) }
            val supportedIndex = (0 until group.length).firstOrNull { group.isTrackSupported(it) }
            val index = selectedIndex ?: supportedIndex ?: 0
            val format = group.getTrackFormat(index)
            val transfer = format.colorInfo?.colorTransfer
            val hdr = when {
                format.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION -> "Dolby Vision"
                transfer == C.COLOR_TRANSFER_ST2084 -> "HDR10 / PQ"
                transfer == C.COLOR_TRANSFER_HLG -> "HLG"
                transfer == C.COLOR_TRANSFER_SDR -> "SDR"
                else -> "HDR metadata unavailable"
            }
            val selection = when {
                selectedIndex != null -> "selected"
                supportedIndex != null -> "supported, not selected"
                else -> "unsupported by this decoder"
            }
            val codec = format.codecs ?: format.sampleMimeType ?: "unknown codec"
            status.text = "Video track: $hdr · ${format.width}×${format.height} · $codec · $selection"
            return
        }
        status.text = "Playback is active, but no video track metadata is exposed by the player."
    }

    private fun playUrl(raw: String) {
        val uri = runCatching { Uri.parse(raw.trim()) }.getOrNull()
        if (uri == null || uri.scheme !in setOf("http", "https") || uri.host.isNullOrBlank()) {
            status.text = "Enter a valid direct HTTP or HTTPS video URL."
            return
        }
        val current = player ?: ExoPlayer.Builder(this).build().also {
            player = it
            playerView.player = it
            it.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    when (playbackState) {
                        Player.STATE_BUFFERING -> status.text = "Buffering…"
                        Player.STATE_READY -> {
                            if (it.isPlaying) status.text = "Playing. Reading selected video track…"
                            inspectVideoTracks(it.currentTracks)
                        }
                        Player.STATE_ENDED -> status.text = "Playback finished."
                        Player.STATE_IDLE -> status.text = "Player idle."
                    }
                }

                override fun onTracksChanged(tracks: Tracks) {
                    inspectVideoTracks(tracks)
                }

                override fun onPlayerError(error: PlaybackException) {
                    status.text = "Playback error: ${error.errorCodeName}"
                }
            })
        }
        status.text = "Preparing video…"
        current.setMediaItem(MediaItem.fromUri(uri))
        current.prepare()
        current.playWhenReady = true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val sharedUrl = extractSharedUrl(intent)
        if (sharedUrl.isNotBlank()) {
            urlInput.setText(sharedUrl)
            playUrl(sharedUrl)
        }
    }

    override fun onStop() {
        player?.pause()
        super.onStop()
    }

    override fun onDestroy() {
        playerView.player = null
        player?.release()
        player = null
        super.onDestroy()
    }
}
