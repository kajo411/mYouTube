package com.kajo.myoutube.extensions

import android.content.Context
import android.util.Log
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import com.kajo.myoutube.CommunityVideoTools
import io.github.edsuns.adfilter.AdFilter

/**
 * Registry and lifecycle for extensions embedded in the mYouTube APK.
 * Modules are bundled, automatically enabled, and isolated from one another.
 * No extension UI or external executable packages are used.
 */
object EmbeddedExtensionManager {
    private const val TAG = "mYouTubeExtensions"
    private const val FILTER_CHECK_INTERVAL_MS = 7L * 24L * 60L * 60L * 1000L
    private const val FILTER_PREFS = "myoutube_adblock"
    private const val LAST_FILTER_CHECK = "last_filter_check"

    private val filterSubscriptions = listOf(
        "AdGuard Base" to "https://filters.adtidy.org/extension/chromium/filters/2.txt",
        "EasyList" to "https://easylist.to/easylist/easylist.txt",
        "EasyPrivacy" to "https://easylist.to/easylist/easyprivacy.txt"
    )

    @Volatile
    private var adFilter: AdFilter? = null

    /**
     * Create the native filtering engine, enable it, and install its filter
     * subscriptions in the background through the library's WorkManager jobs.
     */
    @Synchronized
    fun initialize(context: Context) {
        if (adFilter != null) return

        runCatching {
            val appContext = context.applicationContext
            val filter = AdFilter.create(appContext)
            adFilter = filter

            val viewModel = filter.viewModel
            viewModel.isEnabled.value = true

            val now = System.currentTimeMillis()
            val prefs = appContext.getSharedPreferences(FILTER_PREFS, Context.MODE_PRIVATE)
            val lastCheck = prefs.getLong(LAST_FILTER_CHECK, 0L)
            val shouldRefresh = now - lastCheck >= FILTER_CHECK_INTERVAL_MS

            filterSubscriptions.forEach { (name, url) ->
                val subscription = viewModel.addFilter(name, url)
                if (!subscription.hasDownloaded() || shouldRefresh) {
                    viewModel.download(subscription.id)
                }
            }

            if (shouldRefresh) {
                prefs.edit().putLong(LAST_FILTER_CHECK, now).apply()
            }
        }.onFailure {
            adFilter = null
            Log.w(TAG, "The embedded ad-filter engine could not be initialized", it)
        }
    }

    /** Install the library's element-hiding and scriptlet JavaScript bridges. */
    fun setupWebView(webView: WebView) {
        runCatching { adFilter?.setupWebView(webView) }
            .onFailure { Log.w(TAG, "Unable to attach ad-filter bridges", it) }
    }

    /** Apply the native network filter to WebView subresource requests. */
    fun shouldIntercept(
        webView: WebView,
        request: WebResourceRequest
    ): WebResourceResponse? = runCatching {
        adFilter?.shouldIntercept(webView, request)?.resourceResponse
    }.onFailure {
        Log.w(TAG, "Ad-filter request evaluation failed", it)
    }.getOrNull()

    /** Run element-hiding and scriptlet rules for the newly loaded page. */
    fun onPageStarted(webView: WebView, url: String) {
        runCatching { adFilter?.performScript(webView, url) }
            .onFailure { Log.w(TAG, "Ad-filter page scripts failed", it) }
    }

    /** Notify page-aware extensions after each completed navigation. */
    fun onPageFinished(context: Context, webView: WebView, url: String) {
        runCatching {
            CommunityVideoTools.install(context, webView, url)
        }.onFailure {
            Log.w(TAG, "Community video tools could not be installed", it)
        }
    }
}
