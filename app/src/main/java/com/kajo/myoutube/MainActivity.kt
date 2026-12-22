package com.kajo.myoutube

import android.content.Intent
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import java.io.File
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
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.app.Activity
import androidx.webkit.WebSettingsCompat
import com.kajo.myoutube.browser.DomainGuard
import com.kajo.myoutube.browser.WindowGuard
import com.kajo.myoutube.adblock.AdBlockEngine

class MainActivity : Activity() {
    private lateinit var webView: WebView
    private lateinit var offlinePanel: LinearLayout
    private val homeUrl = "https://m.youtube.com/"
    private val toolbarButtons = mutableMapOf<String, ImageButton>()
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
        window.statusBarColor = NativeUi.surface(this)
        buildUi()
        configureWebView()
        if (savedInstanceState == null) loadHome() else webView.restoreState(savedInstanceState)
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(NativeUi.surface(this@MainActivity))
            val inset = (8 * resources.displayMetrics.density).toInt()
            setPadding(inset, inset, inset, inset)
        }
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            val inset = (4 * resources.displayMetrics.density).toInt()
            setPadding(inset, inset, inset, inset)
            setBackgroundColor(NativeUi.surfaceContainer(this@MainActivity))
            elevation = 2 * resources.displayMetrics.density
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
            toolbarButtons[key] = button
            toolbar.addView(button, LinearLayout.LayoutParams(
                0, (56 * resources.displayMetrics.density).toInt(), 1f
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
        root.addView(toolbar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = (8 * resources.displayMetrics.density).toInt() })
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        statusBarHandler.removeCallbacks(statusBarCheck)
        statusBarHandler.post(statusBarCheck)
        applyCustomToolbarIcons()
        updateStatusBarIconContrast()
    }

    private fun applyCustomToolbarIcons() {
        val prefs = getSharedPreferences("personalization", MODE_PRIVATE)
        val pack = prefs.getString("icon_pack", "")?.takeIf { it.isNotBlank() } ?: return
        val folder = File(filesDir, "iconpacks/$pack")
        val density = resources.displayMetrics.density
        toolbarButtons.forEach { (key, button) ->
            val iconFile = File(folder, "$key.png")
            if (!iconFile.isFile) return@forEach
            val bitmap = BitmapFactory.decodeFile(iconFile.absolutePath) ?: return@forEach
            val size = (22 * density).toInt()
            val scaled = Bitmap.createScaledBitmap(bitmap, size, size, true)
            val drawable = BitmapDrawable(resources, scaled).apply {
                setBounds(0, 0, size, size)
            }
            button.setImageDrawable(drawable)
            button.imageTintList = null
        }
    }

    private fun configureWebView() {
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
        webView.settings.javaScriptEnabled = true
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
                return if (AdBlockEngine.shouldBlock(request.url.toString())) AdBlockEngine.emptyResponse() else null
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
     * Chooses only the status-bar icon contrast. The status-bar background is
     * intentionally left untouched so the existing edge/background treatment remains intact.
     */
    private fun updateStatusBarIconContrast() {
        if (!::webView.isInitialized || webView.visibility != View.VISIBLE) return
        val script = """
            (function() {
              function parseColor(value) {
                var m = value && value.match(/rgba?\(([^)]+)\)/);
                if (!m) return null;
                var p = m[1].split(',').map(function(v){ return parseFloat(v); });
                if (p.length < 3) return null;
                return { r:p[0], g:p[1], b:p[2], a:p.length > 3 ? p[3] : 1 };
              }
              function findOpaque(el) {
                while (el) {
                  var color = parseColor(getComputedStyle(el).backgroundColor);
                  if (color && color.a > 0.55) return color;
                  el = el.parentElement;
                }
                return null;
              }
              var target = document.elementFromPoint(Math.max(1, window.innerWidth / 2), 8) || document.body;
              var color = findOpaque(target) || findOpaque(document.body);
              var meta = document.querySelector('meta[name="theme-color"]');
              if (!color && meta) {
                var hex = meta.content.match(/^#([0-9a-f]{6})$/i);
                if (hex) color = {
                  r:parseInt(hex[1].slice(0,2),16),
                  g:parseInt(hex[1].slice(2,4),16),
                  b:parseInt(hex[1].slice(4,6),16), a:1
                };
              }
              if (!color) color = {r:255,g:255,b:255,a:1};
              var rgb = [color.r,color.g,color.b].map(function(v) {
                return Math.max(0, Math.min(255, Math.round(v)));
              });
              var linear = rgb.map(function(v) {
                v = v / 255;
                return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
              });
              var luminance = 0.2126*linear[0] + 0.7152*linear[1] + 0.0722*linear[2];
              return '#' + rgb.map(function(v){return v.toString(16).padStart(2,'0');}).join('') +
                '|' + (luminance > 0.52 ? 'light' : 'dark');
            })();
        """.trimIndent()
        webView.evaluateJavascript(script) { result ->
            val value = result?.trim('"') ?: return@evaluateJavascript
            val parts = value.split('|')
            if (parts.size == 2) {
                try {
                    window.statusBarColor = Color.parseColor(parts[0])
                    setStatusBarDarkIcons(parts[1] == "light")
                } catch (_: IllegalArgumentException) {
                    // Keep the last valid status-bar appearance if page color parsing fails.
                }
            }
        }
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
        setStatusBarDarkIcons(!NativeUi.isDark(this))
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
