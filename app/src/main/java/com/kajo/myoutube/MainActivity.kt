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

class MainActivity : Activity() {
    private lateinit var webView: WebView
    private lateinit var offlinePanel: LinearLayout
    private val settingsPrefs by lazy { getSharedPreferences("myoutube_settings", MODE_PRIVATE) }
    private val homeUrl = "https://m.youtube.com/"
    private val darkReaderSource by lazy(LazyThreadSafetyMode.NONE) {
        assets.open("darkreader.min.js").bufferedReader(Charsets.UTF_8).use { it.readText() }
    }
    @Volatile private var videoIsPlaying = false
    @Volatile private var activityInBackground = false
    private val statusBarHandler = Handler(Looper.getMainLooper())
    private val statusBarCheck = object : Runnable {
        override fun run() {
            updateStatusBarIconContrast()
            statusBarHandler.postDelayed(this, 1500L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // mYouTube runs with every built-in feature enabled; Settings is intentionally hidden.
        settingsPrefs.edit()
            .putBoolean("adblock_enabled", true)
            .putBoolean("force_dark", true)
            .putBoolean("background_playback", true)
            .putBoolean("pip_enabled", true)
            .apply()
        // Start with an opaque native surface before the webpage provides its own color.
        window.statusBarColor = Color.BLACK
        setStatusBarDarkIcons(false)
        AdBlockEngine.loadHaGeZiBlocklist(assets)
        buildUi()
        configureWebView()
        if (savedInstanceState == null) loadHome() else webView.restoreState(savedInstanceState)
    }

    private fun buildUi() {
        val density = resources.displayMetrics.density
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            clipChildren = false
            clipToPadding = false
        }

        // Keep YouTube edge-to-edge behind the bottom navigation treatment.
        webView = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
        }
        root.addView(webView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        // A subtle black fade rises from the bottom and disappears into the page.
        val bottomFade = View(this).apply {
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,
                intArrayOf(0xF5000000.toInt(), 0xD9000000.toInt(), 0x75000000, 0x00000000)
            )
            isClickable = false
            isFocusable = false
        }
        root.addView(bottomFade, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            (148 * density).toInt(),
            Gravity.BOTTOM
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
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        // Restore the original wide, evenly-spaced three-action toolbar.
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding((4 * density).toInt(), (2 * density).toInt(),
                (4 * density).toInt(), (2 * density).toInt())
            setBackgroundColor(Color.TRANSPARENT)
            clipChildren = false
        }
        fun action(iconRes: Int, description: String, callback: () -> Unit) {
            val button = ImageButton(this).apply {
                setImageResource(iconRes)
                imageTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
                contentDescription = description
                scaleType = android.widget.ImageView.ScaleType.CENTER
                val selectable = android.util.TypedValue()
                if (theme.resolveAttribute(
                        android.R.attr.selectableItemBackgroundBorderless, selectable, true
                    )
                ) setBackgroundResource(selectable.resourceId)
                else setBackgroundColor(Color.TRANSPARENT)
                setPadding(0, 0, 0, 0)
                setOnClickListener { callback() }
            }
            toolbar.addView(button, LinearLayout.LayoutParams(
                0, (48 * density).toInt(), 1f
            ))
        }
        action(R.drawable.ic_arrow_back, "Back") {
            if (webView.canGoBack()) webView.goBack()
        }
        action(R.drawable.ic_refresh, "Reload") { loadHomeOrCurrent() }
        action(R.drawable.ic_home, "Home") { loadHome() }

        val glassToolbar = LiquidGlassView(this).apply {
            material = GlassMaterial.REGULAR
            cornerRadius = 26f * density
            blurAmount = 0.28f
            saturation = 180f
            aberrationIntensity = 0.55f
            dispersionStrength = 0.025f
            bevelWidth = 11f
            refractionHeight = 8f
            enableAdaptiveTint = true
            enableSensorHighlight = true
            enableDynamicBackground = true
            glassTint = 0x28FFFFFF
            setBackgroundColor(Color.TRANSPARENT)
            clipChildren = false
            clipToPadding = false
            addView(toolbar, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ))
        }
        root.addView(glassToolbar, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            (64 * density).toInt(),
            Gravity.BOTTOM
        ).apply {
            leftMargin = (12 * density).toInt()
            rightMargin = (12 * density).toInt()
            bottomMargin = (8 * density).toInt()
        })

        setContentView(root)
        // The glass surface samples the live webpage behind it.
        glassToolbar.backdropSource = root
    }

    override fun onResume() {
        super.onResume()
        activityInBackground = false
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
                updateStatusBarIconContrast()
            }

            override fun onPageFinished(view: WebView, url: String) {
                applySystemFontToWebPage(url)
                applyDarkReaderToPage(url)
                applyAdBlockCosmetics(url)
                installPlaybackLifecycleHooks(url)
                installBackgroundPlaybackCompatibility(url)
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
                '.ytp-ad-overlay-slot', '.ytp-ad-player-overlay', '.ytp-ad-image-overlay',
                '.ytp-ad-text-overlay', '.ytp-ad-skip-button-container', '#player-ads',
                'ytd-display-ad-renderer', 'ytd-promoted-sparkles-web-renderer',
                'ytd-ad-slot-renderer', 'ytd-in-feed-ad-layout-renderer',
                'ytd-banner-promo-renderer', 'ytd-mealbar-promo-renderer',
                'ytd-statement-banner-renderer', 'ytm-promoted-sparkles-web-renderer',
                'ytm-companion-slot', 'ytm-ad', 'ytm-promoted-video-renderer',
                'ytm-promoted-sparkles-text-search-renderer'
              ].join(',') + '{display:none!important;visibility:hidden!important;max-height:0!important}';
              function installStyle() {
                var style = document.getElementById('myoutube-adblock-style');
                if (!style) {
                  style = document.createElement('style');
                  style.id = 'myoutube-adblock-style';
                  (document.head || document.documentElement).appendChild(style);
                }
                if (style.textContent !== css) style.textContent = css;
              }
              installStyle();
              new MutationObserver(function() {
                if (!document.getElementById('myoutube-adblock-style')) installStyle();
              }).observe(document.documentElement, { childList: true, subtree: true });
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

    /**
     * Keeps YouTube's page lifecycle visible while Android backgrounds the WebView.
     * Adapted from alkisqwe/Youtube-Background (CC0-1.0).
     */
    private fun installBackgroundPlaybackCompatibility(url: String) {
        if (!settingsPrefs.getBoolean("background_playback", true)) return
        val host = Uri.parse(url).host.orEmpty().lowercase()
        if (host != "youtube.com" && !host.endsWith(".youtube.com") &&
            host != "youtube-nocookie.com" && !host.endsWith(".youtube-nocookie.com")
        ) return

        val script = """
            (function() {
              if (window.__myoutubeBackgroundCompatibility) return;
              window.__myoutubeBackgroundCompatibility = true;

              // Android WebView can report the document as hidden when the app is backgrounded.
              try {
                Object.defineProperties(document, {
                  hidden: { configurable: true, get: function() { return false; } },
                  visibilityState: { configurable: true, get: function() { return 'visible'; } }
                });
              } catch (error) {
                console.warn('mYouTube: visibility override unavailable', error);
              }

              // Prevent page listeners from pausing media solely due to a visibility transition.
              function suppressBackgroundVisibility(event) {
                event.stopImmediatePropagation();
                event.stopPropagation();
              }
              document.addEventListener('visibilitychange', suppressBackgroundVisibility, true);
              window.addEventListener('visibilitychange', suppressBackgroundVisibility, true);
              document.addEventListener('freeze', suppressBackgroundVisibility, true);
              window.addEventListener('freeze', suppressBackgroundVisibility, true);

              // Keep YouTube's activity watchdog alive using the same lightweight Alt-key pulse
              // used by the upstream extension. This does not synthesize touch or click input.
              function sendAltPulse() {
                [ 'keydown', 'keyup' ].forEach(function(type) {
                  document.dispatchEvent(new KeyboardEvent(type, {
                    bubbles: true,
                    cancelable: true,
                    key: 'Alt',
                    code: 'AltLeft',
                    keyCode: 18,
                    which: 18
                  }));
                });
              }
              function schedulePulse() {
                var jitter = Math.floor(Math.random() * 10000) - 5000;
                window.setTimeout(function() {
                  sendAltPulse();
                  schedulePulse();
                }, Math.max(60000 + jitter, 1000));
              }
              schedulePulse();
            })();
        """.trimIndent()
        webView.evaluateJavascript(script, null)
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
                if (activityInBackground && settingsPrefs.getBoolean("background_playback", true)) {
                    startPlaybackKeepAlive()
                    webView.postDelayed({
                        if (activityInBackground && settingsPrefs.getBoolean("background_playback", true)) {
                            webView.evaluateJavascript(
                                "(function(){var v=document.querySelector('video');if(v&&v.paused&&!v.ended){var p=v.play();if(p&&p.catch)p.catch(function(){});}})()",
                                null
                            )
                        }
                    }, 450L)
                } else {
                    videoIsPlaying = false
                    stopPlaybackKeepAlive()
                }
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
            // Dark Reader is the only page dark-mode engine; prevent WebView double-inversion.
            WebSettingsCompat.setForceDark(webView.settings, WebSettingsCompat.FORCE_DARK_OFF)
        }
    }

    /**
     * Runs the official Dark Reader API inside YouTube's WebView document.
     * The engine is bundled locally by CI, so page styling does not depend on a CDN.
     */
    private fun applyDarkReaderToPage(url: String) {
        if (!settingsPrefs.getBoolean("force_dark", true)) return
        val host = Uri.parse(url).host.orEmpty().lowercase()
        if (host != "youtube.com" && !host.endsWith(".youtube.com")) return

        try {
            val script = """
                (function() {
                  if (window.__myoutubeDarkReaderEnabled) return;
                  try {
                    ${darkReaderSource}
                    if (!window.DarkReader || typeof window.DarkReader.enable !== 'function') return;
                    window.DarkReader.enable({
                      mode: 1,
                      brightness: 100,
                      contrast: 90,
                      sepia: 0,
                      darkSchemeBackgroundColor: '#000000',
                      darkSchemeTextColor: '#ffffff',
                      darkSchemeBorderColor: '#222222',
                      darkSchemeScrollbarColor: '#333333',
                      darkSchemeSelectionColor: '#264f78'
                    });
                    document.documentElement.style.colorScheme = 'dark';
                    var blackStyleId = 'myoutube-amoled-black';
                    var blackCss = 'html,body,ytm-app,ytm-browse,ytm-mobile-topbar-renderer,ytm-single-column-watch-next-results-renderer,#page-manager,#content,ytd-app,ytd-page-manager,ytd-browse,ytd-watch-flexy,ytd-two-column-browse-results-renderer{background-color:#000!important;}ytm-app,ytd-app{--yt-spec-base-background:#000!important;--yt-spec-raised-background:#000!important;--yt-spec-menu-background:#080808!important;--yt-spec-general-background-a:#000!important;--yt-spec-general-background-b:#000!important;--yt-spec-general-background-c:#000!important;}';
                    function installBlackSurface() {
                      var style = document.getElementById(blackStyleId);
                      if (!style) {
                        style = document.createElement('style');
                        style.id = blackStyleId;
                        (document.head || document.documentElement).appendChild(style);
                      }
                      if (style.textContent !== blackCss) style.textContent = blackCss;
                    }
                    installBlackSurface();
                    if (!window.__myoutubeAmoledObserver && document.documentElement) {
                      window.__myoutubeAmoledObserver = new MutationObserver(installBlackSurface);
                      window.__myoutubeAmoledObserver.observe(document.documentElement, {childList:true,subtree:true});
                    }
                    window.__myoutubeDarkReaderEnabled = true;
                  } catch (error) {
                    console.warn('mYouTube: Dark Reader could not be enabled', error);
                  }
                })();
            """.trimIndent()
            webView.evaluateJavascript(script, null)
        } catch (error: Exception) {
            android.util.Log.w("mYouTube", "Unable to load bundled Dark Reader", error)
        }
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
        activityInBackground = true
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
