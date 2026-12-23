package com.kajo.myoutube

import android.content.Intent
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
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
import androidx.core.content.ContextCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.WebViewCompat
import androidx.webkit.Profile
import com.kajo.myoutube.browser.DomainGuard
import com.kajo.myoutube.extensions.EmbeddedExtensionManager

class MainActivity : Activity() {
    private lateinit var webView: WebView
    private lateinit var offlinePanel: LinearLayout
    private lateinit var rootContainer: FrameLayout
    private var customVideoView: View? = null
    private var customVideoViewCallback: WebChromeClient.CustomViewCallback? = null
    private var customVideoViewExiting = false
    private var previousSystemUiVisibility = 0
    private var previousRequestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    private var mediaCommandReceiverRegistered = false
    private val mediaCommandReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val script = when (intent?.action) {
                PlaybackKeepAliveService.ACTION_MEDIA_PLAY ->
                    "(function(){var v=document.querySelector('video');if(v){var p=v.play();if(p&&p.catch)p.catch(function(){});}})()"
                PlaybackKeepAliveService.ACTION_MEDIA_PAUSE ->
                    "(function(){var v=document.querySelector('video');if(v)v.pause();})()"
                else -> return
            }
            if (::webView.isInitialized) webView.evaluateJavascript(script, null)
        }
    }
    private val settingsPrefs by lazy { getSharedPreferences("mytmusic_settings", MODE_PRIVATE) }
    private val homeUrl = "https://music.youtube.com/"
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
        // Keep the launch window and both system bars black before WebView draws its first frame.
        window.setBackgroundDrawableResource(android.R.color.black)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        window.decorView.systemUiVisibility =
            window.decorView.systemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
        setStatusBarDarkIcons(false)
        // Parse the large optional host list off the UI thread so the first frame is not blocked.
        Thread({
            EmbeddedExtensionManager.initialize(applicationContext)
        }, "mytMusic-AdBlockInit").apply {
            isDaemon = true
            start()
        }
        buildUi()
        configureWebView()
        registerMediaCommandReceiver()
        if (savedInstanceState != null) {
            val restored = webView.restoreState(savedInstanceState)
            if (restored == null) restoreLastPage()
        } else {
            restoreLastPage()
        }
    }

    private fun buildUi() {
        val density = resources.displayMetrics.density
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            clipChildren = false
            clipToPadding = false
        }
        rootContainer = root

        // Keep YouTube edge-to-edge behind the bottom navigation treatment.
        webView = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            // Keep the WebView renderer at foreground priority while media is playing in background.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, false)
            }
        }
        root.addView(webView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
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

        // No custom splash: show the AMOLED-black WebView surface immediately.

        // Toolbar and bottom fade are intentionally removed for a clean full-screen view.

        setContentView(root)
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
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)
        // Keep WebView's normal persistent HTTP cache and site storage enabled.
        webView.settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
        webView.settings.databaseEnabled = true
        webView.settings.javaScriptEnabled = true
        installBackgroundPlaybackDocumentStartScript()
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
        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                showCustomVideoView(view, callback)
            }

            override fun onShowCustomView(view: View, requestedOrientation: Int, callback: CustomViewCallback) {
                showCustomVideoView(view, callback)
            }

            override fun onHideCustomView() {
                exitCustomVideoView()
            }
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): android.webkit.WebResourceResponse? {
                // Only filter network subresources. Never block a page navigation,
                // which keeps YouTube navigation and sign-in flows unaffected.
                // AdBlock is mandatory for every request, including top-level ad redirects.
                val headers = request.requestHeaders
                val referer = headers.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value.orEmpty()
                val accept = headers.entries.firstOrNull { it.key.equals("Accept", ignoreCase = true) }?.value.orEmpty()
                return if (EmbeddedExtensionManager.shouldBlock(request.url.toString(), referer, accept)) {
                    EmbeddedExtensionManager.emptyResponse()
                } else null
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                if (uri.scheme != "https") return true
                val host = uri.host ?: return true
                // Keep Google sign-in inside this WebView so its cookies and
                // YouTube's authenticated session share the same persistent profile.
                return !DomainGuard.isAllowed(host)
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                EmbeddedExtensionManager.onPageStarted(url)
                persistLastPage(url)
                offlinePanel.visibility = View.GONE
                webView.visibility = View.INVISIBLE
                updateStatusBarIconContrast()
            }

            override fun onPageFinished(view: WebView, url: String) {
                applySystemFontToWebPage(url)
                applyDarkReaderToPage(url)
                applyAdBlockCosmetics(url)
                EmbeddedExtensionManager.onPageFinished(this@MainActivity, view, url)
                installPlaybackLifecycleHooks(url)
                installBackgroundPlaybackCompatibility(url)
                installSyncedLyrics(url)
                updatePipParamsFromVideo()
                updateStatusBarIconContrast()
                // Keep the root's AMOLED-black surface visible until the page has
                // completed its first styled draw; this prevents a white WebView flash.
                if (view.url == url) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        view.postVisualStateCallback(0L, object : WebView.VisualStateCallback() {
                            override fun onComplete(requestId: Long) {
                                view.visibility = View.VISIBLE
                            }
                        })
                    } else {
                        view.visibility = View.VISIBLE
                    }
                }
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
        // Popup windows stay disabled via WebSettings above. Do not call WindowGuard here:
        // it replaces WebChromeClient and silently removes the fullscreen callbacks.
        // Keep the WebView's pre-render surface AMOLED black, regardless of system light mode.
        webView.setBackgroundColor(Color.BLACK)
        webView.visibility = View.INVISIBLE
        WebView.setWebContentsDebuggingEnabled(false)
        webView.setInitialScale(0)
        webView.settings.userAgentString = webView.settings.userAgentString
        warmUpYouTubeConnections()
    }

    /**
     * Optional synchronized lyrics overlay backed by LRCLIB timed lyrics.
     * YouTube Music remains responsible for all audio playback and queue handling.
     */
    private fun installSyncedLyrics(url: String) {
        val host = Uri.parse(url).host.orEmpty().lowercase()
        if (host != "music.youtube.com" && !host.endsWith(".music.youtube.com")) return
        val script = """
            (function() {
              if (window.__mytMusicLyricsInstalled) return;
              window.__mytMusicLyricsInstalled = true;
              var style=document.createElement('style');
              style.textContent='#mytm-lyrics-toggle{position:fixed;z-index:2147483646;right:16px;bottom:24px;border:1px solid #ffffff30;border-radius:24px;padding:11px 16px;background:#202020dd;color:#fff;font:600 13px system-ui;backdrop-filter:blur(18px)}#mytm-lyrics-panel{position:fixed;z-index:2147483647;left:12px;right:12px;bottom:76px;max-height:62vh;display:none;flex-direction:column;overflow:hidden;border:1px solid #ffffff22;border-radius:22px;background:#090909ed;color:#fff;box-shadow:0 12px 40px #0009;backdrop-filter:blur(24px);font-family:system-ui}#mytm-lyrics-head{display:flex;align-items:center;justify-content:space-between;padding:14px 16px;border-bottom:1px solid #ffffff18;font-size:13px}#mytm-lyrics-actions{display:flex;gap:6px;align-items:center;flex-wrap:wrap}#mytm-lyrics-actions button{border:1px solid #ffffff25;border-radius:14px;background:#ffffff12;color:#fff;padding:6px 9px}#mytm-lyrics-list{overflow:auto;padding:24px 20px;scroll-behavior:smooth;text-align:center}#mytm-lyrics-list .line{padding:8px 4px;color:#888;font-size:18px;font-weight:600;line-height:1.45;transition:color .18s,font-size .18s}#mytm-lyrics-list .active{color:#fff;font-size:23px;text-shadow:0 0 18px #ffffff55}#mytm-lyrics-status{padding:18px;text-align:center;color:#aaa;font-size:13px}';
              (document.head||document.documentElement).appendChild(style);
              var toggle=document.createElement('button');toggle.id='mytm-lyrics-toggle';toggle.textContent='♫ Lyrics';
              var panel=document.createElement('section');panel.id='mytm-lyrics-panel';
              panel.innerHTML='<div id="mytm-lyrics-head"><b>Synced Lyrics</b><div id="mytm-lyrics-actions"><button id="mytm-offset-minus">−0.5s</button><button id="mytm-offset-plus">+0.5s</button><button id="mytm-font-minus">A−</button><button id="mytm-font-plus">A+</button><button id="mytm-lyrics-close">×</button></div></div><div id="mytm-lyrics-status">Find lyrics for the current song…</div><div id="mytm-lyrics-list"></div>';
              document.documentElement.appendChild(toggle);document.documentElement.appendChild(panel);
              var status=panel.querySelector('#mytm-lyrics-status'),list=panel.querySelector('#mytm-lyrics-list');
              var lines=[],active=-1,offset=Number(localStorage.getItem('mytmLyricsOffset')||0),fontSize=Number(localStorage.getItem('mytmLyricsFontSize')||18),lastKey='';
              function media(){return Array.from(document.querySelectorAll('video,audio')).find(function(v){return !v.paused&&isFinite(v.currentTime)})||document.querySelector('video,audio');}
              function metadata(){
                var title=document.querySelector('ytmusic-player-bar .title, .title.ytmusic-player-bar')?.textContent?.trim()||document.title.replace(/\\s*[-|].*$/,'').trim();
                var artist=document.querySelector('ytmusic-player-bar .byline, .byline.ytmusic-player-bar')?.textContent?.trim()||'';
                return {title:title,artist:artist};
              }
              function parseLrc(raw){return raw.split(/\\r?\\n/).map(function(line){var m=line.match(/^\\[(\\d{2}):(\\d{2})(?:\\.(\\d{1,3}))?\\](.*)$/);if(!m)return null;var f=m[3]?Number('0.'+m[3]):0;return {time:Number(m[1])*60+Number(m[2])+f,text:m[4].trim()};}).filter(function(x){return x&&x.text;}).sort(function(a,b){return a.time-b.time;});}
              async function loadLyrics(force){
                var meta=metadata(),key=meta.title+'|'+meta.artist;if(!meta.title||(!force&&key===lastKey))return;
                lastKey=key;lines=[];active=-1;list.innerHTML='';status.textContent='Looking for synchronized lyrics…';
                try{
                  var params=new URLSearchParams({track_name:meta.title});if(meta.artist)params.set('artist_name',meta.artist.split(/[·,]/)[0].trim());
                  var m=media();if(m&&m.duration)params.set('duration',String(Math.round(m.duration)));
                  var response=await fetch('https://lrclib.net/api/get?'+params.toString(),{headers:{'Accept':'application/json'}});
                  if(!response.ok)throw new Error('No exact match');var data=await response.json();if(!data.syncedLyrics)throw new Error('Timed lyrics unavailable');
                  lines=parseLrc(data.syncedLyrics);if(!lines.length)throw new Error('No timed lines');status.textContent='';
                  list.innerHTML=lines.map(function(x,i){return '<div class="line" data-index="'+i+'"></div>';}).join('');
                  Array.from(list.children).forEach(function(el,i){el.textContent=lines[i].text;el.style.fontSize=fontSize+'px';});
                }catch(e){status.textContent='Synchronized lyrics are unavailable for this track.';}
              }
              function sync(){if(panel.style.display==='none'||!lines.length)return;var m=media();if(!m||!isFinite(m.currentTime))return;var t=m.currentTime-offset,next=-1;for(var i=0;i<lines.length;i++){if(lines[i].time<=t)next=i;else break;}if(next!==active&&next>=0){active=next;Array.from(list.children).forEach(function(el,i){el.classList.toggle('active',i===active);});var el=list.children[active];if(el)el.scrollIntoView({behavior:'smooth',block:'center'});}}
              toggle.onclick=function(){panel.style.display=panel.style.display==='flex'?'none':'flex';if(panel.style.display==='flex')loadLyrics(false);};
              panel.querySelector('#mytm-lyrics-close').onclick=function(){panel.style.display='none';};
              panel.querySelector('#mytm-offset-minus').onclick=function(){offset-=0.5;localStorage.setItem('mytmLyricsOffset',String(offset));};
              panel.querySelector('#mytm-offset-plus').onclick=function(){offset+=0.5;localStorage.setItem('mytmLyricsOffset',String(offset));};
              panel.querySelector('#mytm-font-minus').onclick=function(){fontSize=Math.max(12,fontSize-2);Array.from(list.children).forEach(function(x){x.style.fontSize=fontSize+'px';});localStorage.setItem('mytmLyricsFontSize',String(fontSize));};
              panel.querySelector('#mytm-font-plus').onclick=function(){fontSize=Math.min(32,fontSize+2);Array.from(list.children).forEach(function(x){x.style.fontSize=fontSize+'px';});localStorage.setItem('mytmLyricsFontSize',String(fontSize));};
              setInterval(function(){sync();if(panel.style.display==='flex')loadLyrics(false);},250);
              document.addEventListener('yt-navigate-finish',function(){lastKey='';if(panel.style.display==='flex')loadLyrics(true);});
            })();
        """.trimIndent()
        webView.evaluateJavascript(script, null)
    }

    /**
     * Opens a small number of YouTube origins before playback needs them.
     * This only warms DNS/TLS connections; YouTube still controls media buffering
     * and adaptive quality. Older WebView providers safely fall back without it.
     */
    @androidx.annotation.OptIn(markerClass = [Profile.ExperimentalPreconnect::class])
    private fun warmUpYouTubeConnections() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) ||
            !WebViewFeature.isFeatureSupported(WebViewFeature.PRECONNECT)
        ) return

        runCatching {
            val profile = WebViewCompat.getProfile(webView)
            listOf(
                "https://music.youtube.com",
                "https://youtubei.googleapis.com"
            ).forEach { origin ->
                runCatching { profile.preconnect(origin) }
                    .onFailure {
                        android.util.Log.w("mYouTube", "YouTube preconnect skipped for $origin", it)
                    }
            }
        }.onFailure {
            android.util.Log.w("mYouTube", "YouTube connection warm-up unavailable", it)
        }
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
              // Set only the inherited page font. Forcing fonts on every YouTube
              // control can change player-menu metrics and popup positioning.
              var css = 'body {font-family: system-ui, -apple-system, BlinkMacSystemFont, Roboto, sans-serif !important;}';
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
    /**
     * Applies lightweight cosmetic filters to YouTube placements. Network rules are
     * handled separately by AdBlockEngine; stream-delivered ads cannot be guaranteed.
     */
    private fun applyAdBlockCosmetics(url: String) {
        val host = Uri.parse(url).host.orEmpty().lowercase()
        if (host != "youtube.com" && !host.endsWith(".youtube.com")) return

        val script = """
            (function() {
              var styleId = 'myoutube-adblock-style';
              var css = [
                '.video-ads', '.ytp-ad-module', '.ytp-ad-overlay-container',
                '.ytp-ad-overlay-slot', '.ytp-ad-player-overlay', '.ytp-ad-image-overlay',
                '.ytp-ad-text-overlay', '.ytp-ad-preview-container',
                '.ytp-ad-message-container', '.ytp-ad-action-interstitial',
                '.ytp-ad-player-overlay-instream-info', '#player-ads', '#masthead-ad',
                'ytd-display-ad-renderer', 'ytd-promoted-sparkles-web-renderer',
                'ytd-promoted-video-renderer', 'ytd-ad-slot-renderer',
                'ytd-in-feed-ad-layout-renderer', 'ytd-companion-slot-renderer',
                'ytd-action-companion-ad-renderer', 'ytd-banner-promo-renderer',
                'ytd-mealbar-promo-renderer', 'ytd-statement-banner-renderer',
                'ytm-promoted-sparkles-web-renderer', 'ytm-companion-slot',
                'ytm-companion-ad-renderer', 'ytm-ad', 'ytm-promoted-video-renderer',
                'ytm-promoted-sparkles-text-search-renderer'
              ].join(',') + '{display:none!important;visibility:hidden!important;max-height:0!important;min-height:0!important}';
               // Hide the video surface while YouTube explicitly reports an active ad.
               css += '.html5-video-player.ad-showing .html5-video-container,' +
                 '.html5-video-player.ad-interrupting .html5-video-container{' +
                 'opacity:0!important;visibility:hidden!important}';

              function installStyle() {
                var root = document.head || document.documentElement;
                if (!root) return;
                var style = document.getElementById(styleId);
                if (!style) {
                  style = document.createElement('style');
                  style.id = styleId;
                  root.appendChild(style);
                }
                if (style.textContent !== css) style.textContent = css;
              }

              // Click only YouTube's explicit ad-skip control. Never skip arbitrary player buttons.
              function trySkipAd() {
                // Only act on controls that are explicitly part of YouTube's ad UI.
                // This avoids clicking ordinary player, navigation, or page buttons.
                var player = document.querySelector('.html5-video-player');
                var adActive = !!(player && (
                  player.classList.contains('ad-showing') ||
                  player.classList.contains('ad-interrupting')
                ));
                var video = player && player.querySelector('video');
                if (adActive && video) {
                  if (!video.dataset.myoutubeAdMuteState) {
                    video.dataset.myoutubeAdMuteState = video.muted ? 'muted' : 'unmuted';
                    video.dataset.myoutubeAdVolume = String(video.volume);
                  }
                  // Mute unavoidable in-stream ads and attempt a guarded seek to their end.
                  video.muted = true;
                  video.volume = 0;
                  try {
                    if (Number.isFinite(video.duration) && video.duration > 0 &&
                        video.currentTime < video.duration - 0.25) {
                      video.currentTime = Math.max(0, video.duration - 0.1);
                    }
                  } catch (_) {}
                } else if (video && video.dataset.myoutubeAdMuteState) {
                  video.muted = video.dataset.myoutubeAdMuteState === 'muted';
                  var previousVolume = Number(video.dataset.myoutubeAdVolume);
                  if (Number.isFinite(previousVolume)) video.volume = previousVolume;
                  delete video.dataset.myoutubeAdMuteState;
                  delete video.dataset.myoutubeAdVolume;
                }

                var selectors = [
                  '.ytp-ad-skip-button-slot button',
                  '.ytp-ad-skip-button-slot [role="button"]',
                  '.ytp-ad-skip-button-container button',
                  'button.ytp-ad-skip-button',
                  'button.ytp-skip-ad-button',
                  'button.ytp-ad-skip-button-modern',
                  '.ytp-ad-player-overlay button[aria-label*="skip" i]',
                  '.ytp-ad-player-overlay [role="button"][aria-label*="skip" i]',
                  'button[aria-label*="Skip ad" i]',
                  'button[title*="Skip ad" i]'
                ];
                var buttons = player ? player.querySelectorAll(selectors.join(',')) : [];
                for (var i = 0; i < buttons.length; i++) {
                  var button = buttons[i];
                  var rect = button.getBoundingClientRect();
                  var style = window.getComputedStyle(button);
                  var label = ((button.getAttribute('aria-label') || '') + ' ' +
                    (button.getAttribute('title') || '') + ' ' +
                    (button.innerText || '')).toLowerCase();
                  var inAdControl = !!button.closest(
                    '.ytp-ad-skip-button-slot,.ytp-ad-skip-button-container,.ytp-ad-player-overlay'
                  );
                  var isSkipAd = inAdControl ||
                    (adActive && (label.indexOf('skip ad') >= 0 || label.indexOf('skip ads') >= 0));
                  if (isSkipAd && rect.width > 0 && rect.height > 0 &&
                      style.display !== 'none' && style.visibility !== 'hidden' &&
                      style.pointerEvents !== 'none' && !button.disabled) {
                    button.click();
                    return true;
                  }
                }
                return false;
              }

              installStyle();
              trySkipAd();
              if (!window.__myoutubeAdSkipTimer) {
                // A slightly slower, player-scoped scan avoids repeatedly walking
                // YouTube's entire page while video playback is active.
                window.__myoutubeAdSkipTimer = window.setInterval(trySkipAd, 600);
              }
              if (!window.__myoutubeAdBlockObserver && document.documentElement) {
                var skipScanTimer = 0;
                window.__myoutubeAdBlockObserver = new MutationObserver(function() {
                  if (!document.getElementById(styleId)) installStyle();
                  if (skipScanTimer) window.clearTimeout(skipScanTimer);
                  skipScanTimer = window.setTimeout(function() {
                    skipScanTimer = 0;
                    trySkipAd();
                  }, 150);
                });
                window.__myoutubeAdBlockObserver.observe(document.documentElement, {
                  childList: true,
                  subtree: true
                });
              }
              window.addEventListener('yt-navigate-finish', installStyle, true);
              window.addEventListener('yt-page-data-updated', installStyle, true);
            })();
        """.trimIndent()
        webView.evaluateJavascript(script, null)
    }

    private fun installPlaybackLifecycleHooks(url: String) {
        val host = Uri.parse(url).host.orEmpty().lowercase()
        if (host != "youtube.com" && !host.endsWith(".youtube.com")) return
        val enabled = settingsPrefs.getBoolean("background_playback", true)
        // Keep only the media lifecycle bridge. YouTube's native player controls
        // remain untouched; mYouTube no longer injects a playback-speed button.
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
    private fun installBackgroundPlaybackDocumentStartScript() {
        if (!settingsPrefs.getBoolean("background_playback", true)) return
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            android.util.Log.w("mYouTube", "Document-start scripts are unavailable; using page-finished fallback")
            return
        }
        val script = """
            (function() {
              if (window.__myoutubeBackgroundCompatibility) return;
              window.__myoutubeBackgroundCompatibility = true;
              try {
                Object.defineProperties(document, {
                  hidden: { configurable: true, get: function() { return false; } },
                  visibilityState: { configurable: true, get: function() { return 'visible'; } }
                });
              } catch (error) {
                console.warn('mYouTube: early visibility override unavailable', error);
              }
              function suppressBackgroundVisibility(event) {
                event.stopImmediatePropagation();
                event.stopPropagation();
              }
              document.addEventListener('visibilitychange', suppressBackgroundVisibility, true);
              window.addEventListener('visibilitychange', suppressBackgroundVisibility, true);
              document.addEventListener('freeze', suppressBackgroundVisibility, true);
              window.addEventListener('freeze', suppressBackgroundVisibility, true);
            })();
        """.trimIndent()
        runCatching {
            WebViewCompat.addDocumentStartJavaScript(
                webView,
                script,
                setOf(
                    "https://youtube.com",
                    "https://*.youtube.com",
                    "https://youtube-nocookie.com",
                    "https://*.youtube-nocookie.com"
                )
            )
        }.onFailure {
            android.util.Log.w("mYouTube", "Unable to register document-start playback hook", it)
        }
    }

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

    private fun registerMediaCommandReceiver() {
        if (mediaCommandReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(PlaybackKeepAliveService.ACTION_MEDIA_PLAY)
            addAction(PlaybackKeepAliveService.ACTION_MEDIA_PAUSE)
        }
        ContextCompat.registerReceiver(
            this,
            mediaCommandReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        mediaCommandReceiverRegistered = true
    }

    private fun updateMediaPlaybackState(playing: Boolean) {
        val intent = Intent(this, PlaybackKeepAliveService::class.java)
            .setAction(PlaybackKeepAliveService.ACTION_STATE)
            .putExtra(PlaybackKeepAliveService.EXTRA_PLAYING, playing)
        try { startService(intent) } catch (_: Exception) { }
    }

    private fun updateMediaSessionMetadata(title: String, artist: String, durationMs: Long) {
        val intent = Intent(this, PlaybackKeepAliveService::class.java)
            .setAction(PlaybackKeepAliveService.ACTION_METADATA)
            .putExtra(PlaybackKeepAliveService.EXTRA_TITLE, title.take(180))
            .putExtra(PlaybackKeepAliveService.EXTRA_ARTIST, artist.take(120))
            .putExtra(PlaybackKeepAliveService.EXTRA_DURATION, durationMs.coerceAtLeast(0L))
        try {
            startService(intent)
        } catch (_: Exception) {
            // Metadata is best-effort; the playback foreground service owns session state.
        }
    }

    inner class PlaybackBridge {
        @JavascriptInterface fun onMetadata(title: String?, artist: String?, durationMs: Double) {
            runOnUiThread {
                if (!settingsPrefs.getBoolean("background_playback", true)) return@runOnUiThread
                updateMediaSessionMetadata(
                    title?.takeIf { it.isNotBlank() } ?: "YouTube",
                    artist?.takeIf { it.isNotBlank() } ?: "mYouTube",
                    durationMs.toLong()
                )
            }
        }
        @JavascriptInterface fun onPlay() {
            runOnUiThread {
                if (!settingsPrefs.getBoolean("background_playback", true)) return@runOnUiThread
                videoIsPlaying = true
                startPlaybackKeepAlive()
                webView.evaluateJavascript(
                    "(function(){var v=document.querySelector('video');var t=document.querySelector('h1')?.textContent||document.title||'YouTube';var c=document.querySelector('#owner-name a, ytm-slim-owner-renderer a, .ytp-title-link')?.textContent||'YouTube';MyoutubePlayback.onMetadata(t,c,v&&isFinite(v.duration)?v.duration*1000:0);})()",
                    null
                )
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
                    // Keep the paused media session available so the notification can resume playback.
                    updateMediaPlaybackState(false)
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
                // Manual entry lets the WebView prepare the video-only PiP layout first.
                builder.setSeamlessResizeEnabled(true)
                builder.setAutoEnterEnabled(false)
            }
            setPictureInPictureParams(builder.build())
        }
    }

    private fun enterPipWithDetectedVideo() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            !settingsPrefs.getBoolean("pip_enabled", true) ||
            isInPictureInPictureMode
        ) return

        // Keep PiP native and deliberately simple. Injecting page-wide CSS into a
        // WebView immediately before PiP can destabilize the renderer on some devices.
        val script = "(function(){var v=document.querySelector('video');return v&&v.videoWidth>0&&v.videoHeight>0?(v.videoWidth+'/'+v.videoHeight):'no-video';})()"
        webView.evaluateJavascript(script) { value ->
            val ratioText = value?.trim()?.trim('"') ?: "no-video"
            if (ratioText == "no-video") return@evaluateJavascript

            val parts = ratioText.split('/')
            val width = parts.getOrNull(0)?.toIntOrNull() ?: 16
            val height = parts.getOrNull(1)?.toIntOrNull() ?: 9
            val ratio = (width.toFloat() / height.coerceAtLeast(1)).coerceIn(1f / 2.39f, 2.39f)
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational((ratio * 1000).toInt().coerceAtLeast(1), 1000))
                .apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        setSeamlessResizeEnabled(true)
                        setAutoEnterEnabled(false)
                    }
                }
                .build()

            runCatching {
                if (!isFinishing && !isDestroyed && !isInPictureInPictureMode) {
                    enterPictureInPictureMode(params)
                }
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: android.content.res.Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        // Do not mutate the YouTube DOM while Android is changing window modes.
        // The WebView remains untouched, avoiding the previous renderer crash path.
    }

    override fun onUserLeaveHint() {
        // This callback happens before the Activity loses foreground state. Mark it
        // immediately so YouTube's ensuing pause event is treated as backgrounding,
        // not as an intentional user pause.
        activityInBackground = true
        if (videoIsPlaying && settingsPrefs.getBoolean("background_playback", true)) {
            startPlaybackKeepAlive()
        }
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            settingsPrefs.getBoolean("pip_enabled", true) &&
            videoIsPlaying &&
            !isInPictureInPictureMode
        ) {
            enterPipWithDetectedVideo()
        }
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
        val pageUri = Uri.parse(url)
        val host = pageUri.host.orEmpty().lowercase()
        if (host != "youtube.com" && !host.endsWith(".youtube.com")) return

        // Leave YouTube's video player styling native. Dark Reader can interfere with
        // player popup geometry and WebGL-based Ambient Mode rendering.
        if (pageUri.path == "/watch") {
            val playerThemeScript = """
                (function(){
                  try {
                    if (window.DarkReader && typeof window.DarkReader.disable === 'function') {
                      window.DarkReader.disable();
                    }
                    window.__myoutubeDarkReaderEnabled = false;
                    var id = 'myoutube-player-native-dark';
                    var css = ':root{color-scheme:dark!important;--yt-spec-base-background:#000!important;--yt-spec-raised-background:#000!important;--yt-spec-menu-background:#000!important;--yt-spec-general-background-a:#000!important;--yt-spec-general-background-b:#000!important;--yt-spec-general-background-c:#000!important;--yt-spec-badge-chip-background:#111!important;}html,body,ytd-app,ytd-watch-flexy,ytm-app,ytd-page-manager,#page-manager,#content,ytd-watch-flexy #columns,ytd-watch-flexy #primary,ytd-watch-flexy #secondary,ytd-watch-metadata,ytd-comments,ytd-comments#comments,ytd-item-section-renderer,ytd-engagement-panel-section-list-renderer,tp-yt-paper-dialog,tp-yt-iron-dropdown,ytd-menu-popup-renderer,ytd-multi-page-menu-renderer{background-color:#000!important;color-scheme:dark!important;}ytd-watch-flexy #secondary-inner,ytd-watch-flexy #related,ytd-watch-flexy #chat-container,ytd-watch-flexy #panels{background:#000!important;}';
                    var style = document.getElementById(id);
                    if (!style) {
                      style = document.createElement('style');
                      style.id = id;
                      (document.head || document.documentElement).appendChild(style);
                    }
                    style.textContent = css;
                  } catch (e) { console.warn('mYouTube player theme fallback', e); }
                })();
            """.trimIndent()
            webView.evaluateJavascript(playerThemeScript, null)
            return
        }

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
                    var blackCss = ':root{color-scheme:dark!important;--yt-spec-base-background:#000!important;--yt-spec-raised-background:#000!important;--yt-spec-menu-background:#000!important;--yt-spec-general-background-a:#000!important;--yt-spec-general-background-b:#000!important;--yt-spec-general-background-c:#000!important;--yt-spec-badge-chip-background:#111!important;}html,body,ytm-app,ytm-browse,ytm-mobile-topbar-renderer,ytm-single-column-watch-next-results-renderer,#page-manager,#content,ytd-app,ytd-page-manager,ytd-browse,ytd-watch-flexy,ytd-two-column-browse-results-renderer,ytd-rich-grid-renderer,ytd-rich-section-renderer,ytd-item-section-renderer,ytd-comments,ytd-comments#comments,ytd-watch-metadata,ytd-engagement-panel-section-list-renderer,tp-yt-paper-dialog,tp-yt-iron-dropdown,ytd-menu-popup-renderer,ytd-multi-page-menu-renderer{background-color:#000!important;}ytm-app,ytd-app,ytd-watch-flexy{--yt-spec-base-background:#000!important;--yt-spec-raised-background:#000!important;--yt-spec-menu-background:#000!important;--yt-spec-general-background-a:#000!important;--yt-spec-general-background-b:#000!important;--yt-spec-general-background-c:#000!important;}ytd-watch-flexy #columns,ytd-watch-flexy #primary,ytd-watch-flexy #secondary,ytd-watch-flexy #secondary-inner,ytd-watch-flexy #related,ytd-watch-flexy #chat-container,ytd-watch-flexy #panels{background:#000!important;}';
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

    private fun persistLastPage(url: String) {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return
        val host = uri.host.orEmpty().lowercase()
        if (uri.scheme == "https" && DomainGuard.isAllowed(host) &&
            (host == "youtube.com" || host.endsWith(".youtube.com"))
        ) {
            settingsPrefs.edit().putString("last_page_url", uri.toString()).apply()
        }
    }

    private fun restoreLastPage() {
        val saved = settingsPrefs.getString("last_page_url", null)
        val uri = saved?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val host = uri?.host.orEmpty().lowercase()
        if (uri != null && uri.scheme == "https" && DomainGuard.isAllowed(host) &&
            (host == "youtube.com" || host.endsWith(".youtube.com"))
        ) {
            loadUrl(uri.toString())
        } else {
            loadHome()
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

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Some WebView/YouTube fullscreen transitions briefly regain window focus
        // after Android restores system bars. Re-apply immersive mode while video is open.
        if (hasFocus && customVideoView != null) {
            hideSystemBarsForVideo()
        }
    }

    private fun hideSystemBarsForVideo() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.let { controller ->
                controller.systemBarsBehavior =
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsets.Type.systemBars())
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                (View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
        }
    }

    private fun showCustomVideoView(
        view: View,
        callback: WebChromeClient.CustomViewCallback
    ) {
        if (customVideoView != null) {
            callback.onCustomViewHidden()
            return
        }
        customVideoView = view
        customVideoViewCallback = callback
        customVideoViewExiting = false
        previousSystemUiVisibility = window.decorView.systemUiVisibility
        previousRequestedOrientation = requestedOrientation
        webView.visibility = View.GONE

        // Keep the fullscreen surface on a hardware layer while it fades in.
        // A short alpha-only transition avoids scaling the video texture during
        // its first layout, which can cause visible judder on slower devices.
        view.alpha = 0f
        view.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        rootContainer.addView(
            view,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        hideSystemBarsForVideo()
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        view.animate()
            .alpha(1f)
            .setDuration(220L)
            .setInterpolator(android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f))
            .withEndAction { view.setLayerType(View.LAYER_TYPE_NONE, null) }
            .start()
    }

    private fun exitCustomVideoView() {
        val view = customVideoView ?: return
        if (customVideoViewExiting) return
        customVideoViewExiting = true

        // Fade the video surface out before detaching it so the return to the
        // inline player does not look like an abrupt frame replacement.
        view.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        view.animate()
            .alpha(0f)
            .setDuration(150L)
            .setInterpolator(android.view.animation.PathInterpolator(0.4f, 0f, 1f, 1f))
            .withEndAction {
                rootContainer.removeView(view)
                view.alpha = 1f
                view.setLayerType(View.LAYER_TYPE_NONE, null)
                customVideoView = null
                customVideoViewExiting = false
                webView.visibility = View.VISIBLE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    window.insetsController?.show(WindowInsets.Type.systemBars())
                }
                window.decorView.systemUiVisibility = previousSystemUiVisibility
                requestedOrientation = previousRequestedOrientation
                customVideoViewCallback?.onCustomViewHidden()
                customVideoViewCallback = null
                updateStatusBarIconContrast()
            }
            .start()
    }

    override fun onBackPressed() {
        if (customVideoView != null) {
            exitCustomVideoView()
        } else if (offlinePanel.visibility == View.VISIBLE) {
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
        // Persist the WebView cookie jar when leaving the app.
        runCatching { CookieManager.getInstance().flush() }
        super.onPause()
    }

    override fun onDestroy() {
        if (mediaCommandReceiverRegistered) {
            runCatching { unregisterReceiver(mediaCommandReceiver) }
            mediaCommandReceiverRegistered = false
        }
        statusBarHandler.removeCallbacks(statusBarCheck)
        runCatching { CookieManager.getInstance().flush() }
        webView.stopLoading()
        webView.destroy()
        super.onDestroy()
    }
}
