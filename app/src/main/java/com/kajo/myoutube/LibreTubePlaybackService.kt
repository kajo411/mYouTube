package com.kajo.myoutube

import android.app.Service
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.io.IOException
import java.util.concurrent.Executors

@UnstableApi
class LibreTubePlaybackService : MediaSessionService() {
    companion object {
        const val ACTION_PLAY = "com.kajo.myoutube.libretube.PLAY"
        const val EXTRA_URL = "video_url"
        const val EXTRA_TITLE = "video_title"
        const val EXTRA_ARTIST = "video_artist"
        private const val TAG = "mYouTubeNativePlayer"
        private const val PLAYER_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:135.0) Gecko/20100101 Firefox/135.0"
    }

    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private val resolverExecutor = Executors.newSingleThreadExecutor()

    override fun onCreate() {
        super.onCreate()
        NewPipe.init(MYouTubeExtractorDownloader())
        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(PLAYER_USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
        val mediaSourceFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(dataSourceFactory)
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
            .also { exoPlayer ->
                exoPlayer.addListener(object : androidx.media3.common.Player.Listener {
                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        Log.e(TAG, "Media3 playback failed: ${error.errorCodeName}", error)
                    }
                })
            }
        mediaSession = MediaSession.Builder(this, player!!).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_PLAY) {
            val url = intent.getStringExtra(EXTRA_URL)
            val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
            val artist = intent.getStringExtra(EXTRA_ARTIST).orEmpty()
            if (!url.isNullOrBlank()) resolveAndPlay(url, title, artist)
        }
        super.onStartCommand(intent, flags, startId)
        return Service.START_NOT_STICKY
    }

    private fun resolveAndPlay(url: String, pageTitle: String, pageArtist: String) {
        resolverExecutor.execute {
            try {
                Log.i(TAG, "Resolving YouTube stream")
                val info = StreamInfo.getInfo(url)
                Log.i(TAG, "Extractor returned ${info.videoStreams.size} muxed video streams")
                val muxed = info.videoStreams.maxByOrNull { it.height }
                val mediaUrl = muxed?.content ?: info.hlsUrl ?: info.dashMpdUrl
                    ?: throw IOException("No playable muxed, HLS, or DASH stream was returned")
                Log.i(TAG, "Resolved stream: height=${muxed?.height ?: 0}, hls=${!info.hlsUrl.isNullOrBlank()}, dash=${!info.dashMpdUrl.isNullOrBlank()}")
                val title = info.name.takeIf { it.isNotBlank() } ?: pageTitle
                val artist = info.uploaderName.takeIf { it.isNotBlank() } ?: pageArtist
                val item = MediaItem.Builder()
                    .setUri(Uri.parse(mediaUrl))
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(artist).build())
                    .build()
                player?.let {
                    it.setMediaItem(item)
                    it.prepare()
                    it.playWhenReady = true
                } ?: throw IOException("Media3 player is not initialized")
            } catch (error: Exception) {
                Log.e(TAG, "Stream extraction failed", error)
                stopSelf()
            }
        }
    }

    override fun onDestroy() {
        resolverExecutor.shutdownNow()
        mediaSession?.release()
        mediaSession = null
        player?.release()
        player = null
        super.onDestroy()
    }
}

private class MYouTubeExtractorDownloader : Downloader() {
    private val client = OkHttpClient.Builder().build()

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: Request): Response {
        val builder = okhttp3.Request.Builder()
            .url(request.url())
            .method(request.httpMethod(), request.dataToSend()?.toRequestBody())
            .header("User-Agent", USER_AGENT)
        request.headers().forEach { (name, values) ->
            builder.removeHeader(name)
            values.forEach { builder.addHeader(name, it) }
        }
        client.newCall(builder.build()).execute().use { response ->
            if (response.code == 429) throw ReCaptchaException("YouTube requested a challenge", request.url())
            return Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                response.body.string(),
                response.request.url.toString()
            )
        }
    }

    companion object {
        private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:135.0) Gecko/20100101 Firefox/135.0"
    }
}
