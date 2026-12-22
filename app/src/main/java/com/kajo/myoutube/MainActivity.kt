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
import android.view.Gravity
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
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
    private lateinit var brandLabel: TextView
    private val homeUrl = "https://m.youtube.com/"
    private val toolbarButtons = mutableMapOf<String, Button>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        configureWebView()
        if (savedInstanceState == null) loadHome() else webView.restoreState(savedInstanceState)
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(7, 11, 18))
            setPadding(8, 8, 8, 8)
        }
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(5, 5, 5, 5)
            GlassUi.surface(this, 20f, true)
        }
        fun action(key: String, label: String, callback: () -> Unit) {
            val button = Button(this).apply {
                text = label
                isAllCaps = false
                GlassUi.button(this, 14f)
                setOnClickListener { callback() }
            }
            toolbarButtons[key] = button
            toolbar.addView(button, LinearLayout.LayoutParams(0, 48, 1f))
        }
        action("back", "Kembali") { if (webView.canGoBack()) webView.goBack() }
        action("reload", "Muat ulang") { loadHomeOrCurrent() }
        action("home", "Beranda") { loadHome() }
        action("settings", "Setelan") {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        brandLabel = TextView(this).apply {
            text = getSharedPreferences("personalization", MODE_PRIVATE)
                .getString("browser_name", "mYouTube") ?: "mYouTube"
            textSize = 18f
            setTextColor(Color.WHITE)
            setPadding(16, 10, 16, 10)
            gravity = Gravity.CENTER_VERTICAL
            GlassUi.surface(this, 18f, true)
        }
        val brandContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, 7)
        }
        brandContainer.addView(brandLabel)
        root.addView(brandContainer)
        webView = WebView(this)
        root.addView(webView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        offlinePanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 24, 24, 24)
            visibility = View.GONE
            setPadding(28, 28, 28, 28)
            GlassUi.surface(this, 26f, true)
            addView(TextView(this@MainActivity).apply {
                text = "Koneksi internet tidak tersedia"
                textSize = 18f
                gravity = Gravity.CENTER
                GlassUi.text(this)
            })
            addView(Button(this@MainActivity).apply {
                text = "Coba lagi"
                GlassUi.button(this)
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
        brandLabel.text = getSharedPreferences("personalization", MODE_PRIVATE)
            .getString("browser_name", "mYouTube") ?: "mYouTube"
        applyCustomToolbarIcons()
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
            button.setCompoundDrawables(null, drawable, null, null)
            button.compoundDrawablePadding = (2 * density).toInt()
        }
    }

    private fun configureWebView() {
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
        webView.settings.javaScriptEnabled = true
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
                val host = uri.host ?: return true
                if (DomainGuard.isGoogleSignIn(host)) {
                    openExternalSignIn(uri)
                    return true
                }
                return !DomainGuard.isAllowed(host) || uri.scheme != "https"
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                offlinePanel.visibility = View.GONE
                webView.visibility = View.VISIBLE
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
        webView.setBackgroundColor(Color.rgb(5, 8, 13))
        webView.visibility = View.VISIBLE
        WebView.setWebContentsDebuggingEnabled(false)
        webView.setInitialScale(0)
        webView.settings.userAgentString = webView.settings.userAgentString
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
        } else if (webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        webView.stopLoading()
        webView.destroy()
        super.onDestroy()
    }
}
