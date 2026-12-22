package com.kajo.myoutube

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.MediaSession
import com.kajo.myoutube.browser.DomainGuard

class MainActivity : Activity() {
    private lateinit var geckoView: GeckoView
    private lateinit var session: GeckoSession
    private lateinit var offlinePanel: LinearLayout
    private var canGoBack = false
    private var receiverRegistered = false
    private var activeMediaSession: MediaSession? = null
    @Volatile private var videoIsPlaying = false
    private val settingsPrefs by lazy { getSharedPreferences("myoutube_settings", MODE_PRIVATE) }
    private val homeUrl = "https://m.youtube.com/"

    private val mediaCommandReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                PlaybackKeepAliveService.ACTION_MEDIA_PLAY -> activeMediaSession?.play()
                PlaybackKeepAliveService.ACTION_MEDIA_PAUSE -> activeMediaSession?.pause()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settingsPrefs.edit()
            .putBoolean("adblock_enabled", true)
            .putBoolean("force_dark", true)
            .putBoolean("background_playback", true)
            .putBoolean("pip_enabled", false)
            .apply()
        window.statusBarColor = Color.BLACK
        setStatusBarDarkIcons()
        buildUi()
        initializeGecko()
        registerMediaCommandReceiver()
    }

    private fun buildUi() {
        val density = resources.displayMetrics.density
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            clipChildren = false
            clipToPadding = false
        }
        geckoView = GeckoView(this).apply { setBackgroundColor(Color.BLACK) }
        root.addView(geckoView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))
        offlinePanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val inset = (24 * density).toInt()
            setPadding(inset, inset, inset, inset)
            visibility = View.GONE
            setBackgroundColor(NativeUi.surfaceContainer(this@MainActivity))
            addView(TextView(this@MainActivity).apply {
                text = "No internet connection"
                textSize = 18f
                gravity = Gravity.CENTER
                setTextColor(NativeUi.onSurface(this@MainActivity))
            })
            addView(Button(this@MainActivity).apply {
                text = "Try again"
                NativeUi.styleButton(this)
                setOnClickListener { loadHomeOrCurrent() }
            })
        }
        root.addView(offlinePanel, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))
        setContentView(root)
    }

    private fun initializeGecko() {
        val runtime = geckoRuntime ?: run {
            val blocking = ContentBlocking.Settings.Builder()
                .enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.STRICT)
                .build()
            val runtimeSettings = GeckoRuntimeSettings.Builder()
                .contentBlocking(blocking)
                .preferredColorScheme(GeckoRuntimeSettings.COLOR_SCHEME_DARK)
                .build()
            GeckoRuntime.create(applicationContext, runtimeSettings).also { geckoRuntime = it }
        }

        session = GeckoSession()
        session.setContentDelegate(object : GeckoSession.ContentDelegate {})
        session.setNavigationDelegate(object : GeckoSession.NavigationDelegate {
            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny>? {
                val uri = runCatching { Uri.parse(request.uri) }.getOrNull()
                    ?: return GeckoResult.deny()
                val host = uri.host.orEmpty().lowercase()
                if (uri.scheme != "https") return GeckoResult.deny()
                if (DomainGuard.isGoogleSignIn(host)) {
                    openExternalSignIn(uri)
                    return GeckoResult.deny()
                }
                if (!DomainGuard.isAllowed(host)) return GeckoResult.deny()
                return null
            }

            override fun onCanGoBack(session: GeckoSession, value: Boolean) {
                canGoBack = value
            }

            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: List<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                url?.let(::persistLastPage)
            }
        })
        session.setProgressDelegate(object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                runOnUiThread {
                    offlinePanel.visibility = View.GONE
                    geckoView.visibility = View.VISIBLE
                    setStatusBarDarkIcons()
                    persistLastPage(url)
                }
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                if (!success && !hasInternet()) runOnUiThread { showOffline() }
            }
        })
        session.setMediaSessionDelegate(object : MediaSession.Delegate {
            override fun onActivated(session: GeckoSession, mediaSession: MediaSession) {
                activeMediaSession = mediaSession
            }
            override fun onDeactivated(session: GeckoSession, mediaSession: MediaSession) {
                if (activeMediaSession === mediaSession) activeMediaSession = null
            }
            override fun onMetadata(session: GeckoSession, mediaSession: MediaSession, meta: MediaSession.Metadata) {
                updateMediaSessionMetadata(
                    meta.title?.takeIf { it.isNotBlank() } ?: "YouTube",
                    meta.artist?.takeIf { it.isNotBlank() } ?: "mYouTube",
                    0L
                )
            }
            override fun onPlay(session: GeckoSession, mediaSession: MediaSession) {
                videoIsPlaying = true
                startPlaybackKeepAlive()
                updateMediaPlaybackState(true)
                session.setActive(true)
            }
            override fun onPause(session: GeckoSession, mediaSession: MediaSession) {
                videoIsPlaying = false
                updateMediaPlaybackState(false)
            }
            override fun onStop(session: GeckoSession, mediaSession: MediaSession) {
                videoIsPlaying = false
                updateMediaPlaybackState(false)
            }
        })
        session.open(runtime)
        geckoView.setSession(session)
        session.setActive(true)
        session.setFocused(true)

        // Install the built-in extension before the first navigation so content
        // styling and request filtering are active from the initial document.
        runtime.webExtensionController.ensureBuiltIn(
            "resource://android/assets/web_extensions/myoutube/",
            "myoutube-core@kajo.app"
        ).accept(
            { _ ->
                if (!isFinishing && !isDestroyed) restoreLastPage()
            },
            { error ->
                android.util.Log.e("mYouTube", "Gecko core extension installation failed", error)
                if (!isFinishing && !isDestroyed) restoreLastPage()
            }
        )
    }

    private fun registerMediaCommandReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(PlaybackKeepAliveService.ACTION_MEDIA_PLAY)
            addAction(PlaybackKeepAliveService.ACTION_MEDIA_PAUSE)
        }
        ContextCompat.registerReceiver(this, mediaCommandReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        receiverRegistered = true
    }

    private fun updateMediaPlaybackState(playing: Boolean) {
        val intent = Intent(this, PlaybackKeepAliveService::class.java)
            .setAction(PlaybackKeepAliveService.ACTION_STATE)
            .putExtra(PlaybackKeepAliveService.EXTRA_PLAYING, playing)
        runCatching { startService(intent) }
    }

    private fun updateMediaSessionMetadata(title: String, artist: String, durationMs: Long) {
        val intent = Intent(this, PlaybackKeepAliveService::class.java)
            .setAction(PlaybackKeepAliveService.ACTION_METADATA)
            .putExtra(PlaybackKeepAliveService.EXTRA_TITLE, title.take(180))
            .putExtra(PlaybackKeepAliveService.EXTRA_ARTIST, artist.take(120))
            .putExtra(PlaybackKeepAliveService.EXTRA_DURATION, durationMs.coerceAtLeast(0L))
        runCatching { startService(intent) }
    }

    private fun startPlaybackKeepAlive() {
        val intent = Intent(this, PlaybackKeepAliveService::class.java).setAction(PlaybackKeepAliveService.ACTION_START)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
        } catch (_: Exception) { }
    }

    private fun openExternalSignIn(uri: Uri) {
        try {
            androidx.browser.customtabs.CustomTabsIntent.Builder().setShowTitle(false).build().launchUrl(this, uri)
        } catch (_: Exception) {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }.onFailure {
                Toast.makeText(this, "A browser for Google sign-in could not be opened.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun persistLastPage(url: String) {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return
        val host = uri.host.orEmpty().lowercase()
        if (uri.scheme == "https" && DomainGuard.isAllowed(host) &&
            (host == "youtube.com" || host.endsWith(".youtube.com"))
        ) settingsPrefs.edit().putString("last_page_url", uri.toString()).apply()
    }

    private fun restoreLastPage() {
        val saved = settingsPrefs.getString("last_page_url", null)
        val uri = saved?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val host = uri?.host.orEmpty().lowercase()
        val target = if (uri != null && uri.scheme == "https" && DomainGuard.isAllowed(host) &&
            (host == "youtube.com" || host.endsWith(".youtube.com"))
        ) uri.toString() else homeUrl
        loadUrl(target)
    }

    private fun loadHomeOrCurrent() {
        if (!hasInternet()) { showOffline(); return }
        if (session.isOpen) session.reload() else loadUrl(homeUrl)
    }

    private fun loadUrl(url: String) {
        if (!hasInternet()) { showOffline(); return }
        if (!session.isOpen) {
            session.open(geckoRuntime ?: return)
            geckoView.setSession(session)
        }
        session.loadUri(url)
    }

    private fun showOffline() {
        geckoView.visibility = View.GONE
        offlinePanel.visibility = View.VISIBLE
        setStatusBarDarkIcons()
    }

    private fun hasInternet(): Boolean {
        val manager = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun setStatusBarDarkIcons() {
        window.statusBarColor = Color.BLACK
        val decor = window.decorView
        decor.systemUiVisibility = decor.systemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
    }

    override fun onResume() {
        super.onResume()
        if (::session.isInitialized && session.isOpen) {
            session.setActive(true)
            session.setFocused(true)
        }
        setStatusBarDarkIcons()
    }

    override fun onPause() {
        if (::session.isInitialized && session.isOpen) {
            session.setFocused(false)
            session.setActive(videoIsPlaying)
            session.flushSessionState()
        }
        super.onPause()
    }

    override fun onBackPressed() {
        if (offlinePanel.visibility == View.VISIBLE) {
            offlinePanel.visibility = View.GONE
            geckoView.visibility = View.VISIBLE
        } else if (canGoBack) {
            session.goBack()
        } else {
            moveTaskToBack(true)
        }
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            runCatching { unregisterReceiver(mediaCommandReceiver) }
            receiverRegistered = false
        }
        if (::session.isInitialized && session.isOpen) {
            session.setActive(false)
            session.close()
        }
        super.onDestroy()
    }

    companion object {
        @Volatile private var geckoRuntime: GeckoRuntime? = null
    }
}
