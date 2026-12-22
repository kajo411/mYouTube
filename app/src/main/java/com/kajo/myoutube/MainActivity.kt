package com.kajo.myoutube

import android.content.Intent
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.widget.FrameLayout
import com.example.liquidglass.GlassMaterial
import com.example.liquidglass.LiquidGlassView
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.ServiceInfo
import android.app.PictureInPictureParams
import android.os.Build
import android.util.Rational
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.kajo.myoutube.browser.DomainGuard
import com.kajo.myoutube.browser.WindowGuard
import com.kajo.myoutube.adblock.AdBlockEngine
import io.github.edsuns.adfilter.AdFilter

class MainActivity : Activity() {
    private lateinit var webView: WebView
    private lateinit var offlinePanel: LinearLayout
    private val settingsPrefs by lazy { getSharedPreferences("myoutube_settings", MODE_PRIVATE) }
    private val adGuardFilter by lazy { AdFilter.get() }
    private val homeUrl = "https://m.youtube.com/"
    @Volatile private var videoIsPlaying = false
    private val statusBarHandler = Handler(Looper.getMainLooper())
    private val statusBarCheck = object : Runnable {
        override fun run() {
            updateStatusBarIconContrast()
            statusBarHandler.postDelayed(this, 1500L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Start with an opaque native surface before the webpage provides its own color.
        window.statusBarColor = Color.BLACK
        setStatusBarDarkIcons(false)
        buildUi()
        configureWebView()
        if (savedInstanceState == null) loadHome() else webView.restoreState(savedInstanceState)
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            val verticalInset = (4 * resources.displayMetrics.density).toInt()
            setPadding(0, verticalInset, 0, verticalInset)
        }
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            val verticalInset = (2 * resources.displayMetrics.density).toInt()
            setPadding(0, verticalInset, 0, verticalInset)
            setBackgroundColor(Color.TRANSPARENT)
            elevation = 0f
        }
        fun action(key: String, iconRes: Int, description: String, callback: () -> Unit) {
            val button = ImageButton(this).apply {
                setImageResource(iconRes)
                imageTintList = android.content.res.ColorStateList.valueOf(
                    NativeUi.onSurface(this@MainActivity)
                )
                contentDescription = description
                scaleType = android.widget.ImageView.ScaleType.CENTER
                val selectable = android.util.TypedValue()
                if (theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, selectable, true)) {
                    setBackgroundResource(selectable.resourceId)
                } else {
                    setBackgroundColor(Color.TRANSPARENT)
                }
                setPadding(0, 0, 0, 0)
                setOnClickListener { callback() }
            }
            toolbar.addView(button, LinearLayout.LayoutParams(
                0, (48 * resources.displayMetrics.density).toInt(), 1f
            ))
        }
        action("back", R.drawable.ic_arrow_back, "Kembali") {
            if (webView.canGoBack()) webView.goBack()
        }
        action("reload", R.drawable.ic_refresh, "Muat ulang") { loadHomeOrCurrent() }
        action("home", R.drawable.ic_home, "Beranda") { loadHome() }
        action("settings", R.drawable.ic_settings, "Setelan") {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        val glassToolbar = LiquidGlassView(this).apply {
            material = GlassMaterial.REGULAR
            cornerRadius = 28f * resources.displayMetrics.density
            blurAmount = 0.11f
            saturation = 148f
            aberrationIntensity = 1.1f
            dispersionStrength = 0.06f
            bevelWidth = 18f
            refractionHeight = 14f
            enableAdaptiveTint = true
            enableSensorHighlight = true
            enableDynamicBackground = true
            glassTint = 0x20FFFFFF
            setBackgroundColor(Color.TRANSPARENT)
            clipChildren = false
            addView(toolbar, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ))
        }
        webView = WebView(this)
        root.addView(webView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        offlinePanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val inset = (24 * resources.displayMetrics.density).toInt()
            setPadding(inset, inset, inset, inset)
            visibility = View.GONE
            setBackgroundColor(NativeUi.surfaceContainer(this@MainActivity))
            addView(TextView(this@MainActivity).apply {
                text = "Koneksi internet tidak tersedia"
                textSize = 18f
                gravity = Gravity.CENTER
                setTextColor(NativeUi.onSurface(this@MainActivity))
            })
            addView(Button(this@MainActivity).apply {
                text = "Coba lagi"
                NativeUi.styleButton(this)
                setOnClickListener { loadHomeOrCurrent() }
            })
        }
        root.addView(offlinePanel, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        // Keep the navigation toolbar anchored at the bottom, below the WebView.
        root.addView(glassToolbar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (64 * resources.displayMetrics.density).toInt()
        ).apply {
            leftMargin = (12 * resources.displayMetrics.density).toInt()
            rightMargin = (12 * resources.displayMetrics.density).toInt()
            topMargin = (8 * resources.displayMetrics.density).toInt()
        })
        setContentView(root)
        // The WebView is a bounded hardware-backed backdrop. The root is an
        // ancestor source, so the glass bar samples the live YouTube page behind it.
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        glassToolbar.backdropSource = root
    }

    override fun onResume() {
        super.onResume()
        statusBarHandler.removeCallbacks(statusBarCheck)
        statusBarHandler.post(statusBarCheck)
        updateStatusBarIconContrast()
        if (::webView.isInitialized) {
            applyPlaybackAndDarkSettings()
            if (settingsPrefs.getBoolean("request_pip", false)) {
                settingsPrefs.edit().putBoolean("request_pip", false).apply()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    settingsPrefs.getBoolean("pip_enabled", true)
                ) {
                    enterPipWithDetectedVideo()
                }
            }
        }
    }


    private fun configureWebView() {
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
        webView.settings.javaScriptEnabled = true
        webView.settings.mediaPlaybackRequiresUserGesture = !settingsPrefs.getBoolean("background_playback", true)
        webView.addJavascriptInterface(PlaybackBridge(), "MyoutubePlayback")
        // Use Android's default sans-serif as the WebView generic font fallback.
        webView.settings.setStandardFontFamily("sans-serif")
        webView.settings.setSansSerifFontFamily("sans-serif")
        webView.settings.domStorageEnabled = true
        webView.settings.loadsImagesAutomatically = true
        webView.settings.setSupportMultipleWindows(false)
        webView.settings.javaScriptCanOpenWindowsAutomatically = false
        webView.settings.allowFileAccess = false
        webView.settings.allowContentAccess = false
        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): android.webkit.WebResourceResponse? {
                // Only filter network subresources. Never block a page navigation,
                // which keeps YouTube navigation and sign-in flows unaffected.
                if (!settingsPrefs.getBoolean("adblock_enabled", true) || request.isForMainFrame) {
                    return null
                }
                // AdGuard-compatible rules are evaluated first. Keep the conservative
                // host/path matcher as a fallback for requests not covered by a list.
                val adGuardResponse = runCatching {
                    adGuardFilter.shouldIntercept(view, request).resourceResponse
                }.getOrNull()
                if (adGuardResponse != null) return adGuardResponse
                return if (AdBlockEngine.shouldBlock(request.url.toString())) {
                    AdBlockEngine.emptyResponse()
                } else null
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                if (uri.scheme != "https") return true
                val host = uri.host ?: return true
                if (DomainGuard.isGoogleSignIn(host)) {
                    openExternalSignIn(uri)
                    return true
                }
                return !DomainGuard.isAllowed(host)
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                offlinePanel.visibility = View.GONE
                webView.visibility = View.VISIBLE
                if (settingsPrefs.getBoolean("adblock_enabled", true)) {
                    runCatching { adGuardFilter.performScript(view, url) }
                }
                updateStatusBarIconContrast()
            }

            override fun onPageFinished(view: WebView, url: String) {
                applySystemFontToWebPage(url)
                applyForcedDarkToPage(url)
                applyAdBlockCosmetics(url)
                installPlaybackLifecycleHooks(url)
                updatePipParamsFromVideo()
                updateStatusBarIconContrast()
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError
            ) {
                if (request.isForMainFrame && !hasInternet()) showOffline()
            }
        }
        // Register AdGuard cosmetic/scriptlet bridges before the first page load.
        runCatching { adGuardFilter.setupWebView(webView) }
        webView.setDownloadListener { _, _, _, _, _ ->
            Toast.makeText(this, "Unduhan dinonaktifkan di mode kiosk.", Toast.LENGTH_SHORT).show()
        }
        WebSettingsCompat.setSafeBrowsingEnabled(webView.settings, true)
        applyPlaybackAndDarkSettings()
        webView.setOnCreateContextMenuListener { menu, _, _ -> menu.clear() }
        WindowGuard.disablePopups(webView)
        webView.setBackgroundColor(NativeUi.surface(this))
        webView.visibility = View.VISIBLE
        WebView.setWebContentsDebuggingEnabled(false)
        webView.setInitialScale(0)
        webView.settings.userAgentString = webView.settings.userAgentString
    }

    /**
     * Applies the device UI font to YouTube text while preserving icon and SVG fonts.
     * The injected stylesheet also styles elements added later by YouTube's dynamic UI.
     */
    private fun applySystemFontToWebPage(url: String) {
        val host = Uri.parse(url).host.orEmpty().lowercase()
        if (host != "youtube.com" && !host.endsWith(".youtube.com")) return

        val script = """
            (function() {
              var styleId = 'myoutube-system-font';
              var css = 'body, body *:not(yt-icon):not(yt-icon *):not(.material-icons):not([class*="icon"]):not(svg):not(svg *) {' +
                'font-family: system-ui, -apple-system, BlinkMacSystemFont, Roboto, sans-serif !important;' +
              '}';
              var style = document.getElementById(styleId);
              if (!style) {
                style = document.createElement('style');
                style.id = styleId;
                (document.head || document.documentElement).appendChild(style);
              }
              style.textContent = css;
            })();
        """.trimIndent()
        webView.evaluateJavascript(script, null)
    }

    /**
     * Hides known YouTube ad placements in the page UI. This complements network
     * filtering; it cannot guarantee removal of ads stitched into video streams.
     */
    private fun applyAdBlockCosmetics(url: String) {
        if (!settingsPrefs.getBoolean("adblock_enabled", true)) return
        val host = Uri.parse(url).host.orEmpty().lowercase()
        if (host != "youtube.com" && !host.endsWith(".youtube.com")) return

        val script = """
            (function() {
              if (window.__myoutubeAdBlockInstalled) return;
              window.__myoutubeAdBlockInstalled = true;
              var css = [
                '.video-ads', '.ytp-ad-module', '.ytp-ad-overlay-container',
                '.ytp-ad-overlay-slot', '#player-ads', 'ytd-display-ad-renderer',
                'ytd-promoted-sparkles-web-renderer', 'ytd-ad-slot-renderer',
                'ytd-in-feed-ad-layout-renderer', 'ytm-promoted-sparkles-web-renderer',
                'ytm-companion-slot'
              ].join(',') + '{display:none!important;visibility:hidden!important;max-height:0!important}';
              function installStyle() {
                if (document.getElementById('myoutube-adblock-style')) return;
                var style = document.createElement('style');
                style.id = 'myoutube-adblock-style';
                style.textContent = css;
                (document.head || document.documentElement).appendChild(style);
              }
              installStyle();
              new MutationObserver(installStyle).observe(document.documentElement, {
                childList: true, subtree: true
              });
            })();
        """.trimIndent()
        webView.evaluateJavascript(script, null)
    }

    private fun installPlaybackLifecycleHooks(url: String) {
        val host = Uri.parse(url).host.orEmpty().lowercase()
        if (host != "youtube.com" && !host.endsWith(".youtube.com")) return
        val enabled = settingsPrefs.getBoolean("background_playback", true)
        val script = """
            (function() {
              if (window.__myoutubePlaybackHooks) return;
              window.__myoutubePlaybackHooks = true;
              document.addEventListener('play', function(e) {
                if (e.target && e.target.tagName === 'VIDEO' && window.MyoutubePlayback) {
                  window.MyoutubePlayback.onPlay();
                }
              }, true);
              document.addEventListener('pause', function(e) {
                if (e.target && e.target.tagName === 'VIDEO' && window.MyoutubePlayback) {
                  window.MyoutubePlayback.onPause();
                }
              }, true);
              document.addEventListener('ended', function(e) {
                if (e.target && e.target.tagName === 'VIDEO' && window.MyoutubePlayback) {
                  window.MyoutubePlayback.onPause();
                }
              }, true);
            })();
        """.trimIndent()
        if (enabled) webView.evaluateJavascript(script, null)
        else stopPlaybackKeepAlive()
    }

    inner class PlaybackBridge {
        @JavascriptInterface fun onPlay() {
            runOnUiThread {
                if (!settingsPrefs.getBoolean("background_playback", true)) return@runOnUiThread
                videoIsPlaying = true
                startPlaybackKeepAlive()
                updatePipParamsFromVideo()
            }
        }
        @JavascriptInterface fun onPause() {
            runOnUiThread {
                videoIsPlaying = false
                stopPlaybackKeepAlive()
                updatePipParamsFromVideo()
            }
        }
    }

    private fun startPlaybackKeepAlive() {
        val intent = Intent(this, PlaybackKeepAliveService::class.java)
            .setAction(PlaybackKeepAliveService.ACTION_START)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent)
            else startService(intent)
        } catch (_: Exception) {
            // Android may reject background service starts; foreground playback remains best effort.
        }
    }

    private fun stopPlaybackKeepAlive() {
        val intent = Intent(this, PlaybackKeepAliveService::class.java)
            .setAction(PlaybackKeepAliveService.ACTION_STOP)
        try { startService(intent) } catch (_: Exception) { stopService(intent) }
    }

    private fun updatePipParamsFromVideo() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !settingsPrefs.getBoolean("pip_enabled", true)) return
        webView.evaluateJavascript(
            "(function(){var v=document.querySelector('video');return v&&v.videoWidth>0&&v.videoHeight>0?(v.videoWidth+'/'+v.videoHeight):'16/9';})()"
        ) { value ->
            val ratioText = value?.trim()?.trim('"') ?: "16/9"
            val parts = ratioText.split('/')
            val width = parts.getOrNull(0)?.toIntOrNull() ?: 16
            val height = parts.getOrNull(1)?.toIntOrNull() ?: 9
            val ratio = (width.toFloat() / height.coerceAtLeast(1)).coerceIn(1f / 2.39f, 2.39f)
            val builder = PictureInPictureParams.Builder()
                .setAspectRatio(Rational((ratio * 1000).toInt().coerceAtLeast(1), 1000))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                builder.setSeamlessResizeEnabled(true)
                builder.setAutoEnterEnabled(videoIsPlaying)
            }
            setPictureInPictureParams(builder.build())
        }
    }

    private fun enterPipWithDetectedVideo() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        webView.evaluateJavascript(
            "(function(){var v=document.querySelector('video');return v&&v.videoWidth>0&&v.videoHeight>0?(v.videoWidth+'/'+v.videoHeight):'16/9';})()"
        ) { value ->
            val parts = (value?.trim()?.trim('"') ?: "16/9").split('/')
            val width = parts.getOrNull(0)?.toIntOrNull() ?: 16
            val height = parts.getOrNull(1)?.toIntOrNull() ?: 9
            val ratio = (width.toFloat() / height.coerceAtLeast(1)).coerceIn(1f / 2.39f, 2.39f)
            val builder = PictureInPictureParams.Builder()
                .setAspectRatio(Rational((ratio * 1000).toInt().coerceAtLeast(1), 1000))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) builder.setSeamlessResizeEnabled(true)
            enterPictureInPictureMode(builder.build())
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S &&
            settingsPrefs.getBoolean("pip_enabled", true) && videoIsPlaying
        ) enterPipWithDetectedVideo()
    }

    private fun applyPlaybackAndDarkSettings() {
        webView.settings.mediaPlaybackRequiresUserGesture =
            !settingsPrefs.getBoolean("background_playback", true)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
            val mode = if (settingsPrefs.getBoolean("force_dark", true)) {
                WebSettingsCompat.FORCE_DARK_ON
            } else {
                WebSettingsCompat.FORCE_DARK_OFF
            }
            WebSettingsCompat.setForceDark(webView.settings, mode)
        }
    }

    private fun applyForcedDarkToPage(url: String) {
        if (!settingsPrefs.getBoolean("force_dark", true)) return
        val script = """
            (function() {
              var id = 'myoutube-color-scheme';
              var style = document.getElementById(id);
              if (!style) {
                style = document.createElement('style');
                style.id = id;
                (document.head || document.documentElement).appendChild(style);
              }
              style.textContent = 'html { color-scheme: dark; }';
            })();
        """.trimIndent()
        webView.evaluateJavascript(script, null)
    }

    /** Keep the system status bar solid black with light icons. */
    private fun updateStatusBarIconContrast() {
        window.statusBarColor = Color.BLACK
        setStatusBarDarkIcons(false)
    }

    private fun setStatusBarDarkIcons(useDarkIcons: Boolean) {
        val decor = window.decorView
        val flags = decor.systemUiVisibility
        val lightFlag = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        decor.systemUiVisibility = if (useDarkIcons) {
            flags or lightFlag
        } else {
            flags and lightFlag.inv()
        }
    }

    private fun openExternalSignIn(uri: Uri) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
            Toast.makeText(
                this,
                "Login dibuka di browser. Kembali ke mYouTube setelah selesai; sesi mungkin tidak otomatis tersinkron.",
                Toast.LENGTH_LONG
            ).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Browser untuk login tidak ditemukan.", Toast.LENGTH_LONG).show()
        }
    }

    private fun loadHome() = loadUrl(homeUrl)

    private fun loadHomeOrCurrent() {
        if (!hasInternet()) {
            showOffline()
            return
        }
        val current = webView.url
        if (current != null && DomainGuard.isAllowed(Uri.parse(current).host.orEmpty())) {
            webView.reload()
        } else loadHome()
    }

    private fun loadUrl(url: String) {
        if (!hasInternet()) {
            showOffline()
            return
        }
        webView.loadUrl(url)
    }

    private fun showOffline() {
        webView.visibility = View.GONE
        offlinePanel.visibility = View.VISIBLE
        // Match system icon contrast to the native offline surface.
        setStatusBarDarkIcons(false)
    }

    private fun hasInternet(): Boolean {
        val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        webView.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onBackPressed() {
        if (offlinePanel.visibility == View.VISIBLE) {
            offlinePanel.visibility = View.GONE
            webView.visibility = View.VISIBLE
        } else if (webView.canGoBack()) {
            webView.goBack()
        } else {
            // Keep the WebView and its current YouTube page alive when leaving
            // from the root page. The launcher can bring this same task back.
            moveTaskToBack(true)
        }
    }

    override fun onPause() {
        statusBarHandler.removeCallbacks(statusBarCheck)
        super.onPause()
    }

    override fun onDestroy() {
        statusBarHandler.removeCallbacks(statusBarCheck)
        webView.stopLoading()
        webView.destroy()
        super.onDestroy()
    }
}
