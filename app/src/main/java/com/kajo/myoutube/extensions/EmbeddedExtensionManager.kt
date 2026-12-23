package com.kajo.myoutube.extensions

import android.content.Context
import android.net.Uri
import android.util.Log
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import com.kajo.myoutube.CommunityVideoTools
import org.json.JSONObject
import org.mlm.adblock.AdblockEngine
import org.mlm.adblock.RequestTypeMapper
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * APK-bundled extension registry. Extensions are always enabled and have no
 * external package manager or user-facing extension screen.
 */
object EmbeddedExtensionManager {
    private const val TAG = "mYouTubeExtensions"
    private const val PREFS = "myoutube_adblock"
    private const val LAST_UPDATE = "last_filter_update"
    private const val UPDATE_INTERVAL_MS = 7L * 24L * 60L * 60L * 1000L
    private const val MAX_FILTER_BYTES = 12 * 1024 * 1024

    private val subscriptions = linkedMapOf(
        "adguard-base.txt" to "https://filters.adtidy.org/extension/chromium/filters/2.txt",
        "easylist.txt" to "https://easylist.to/easylist/easylist.txt",
        "easyprivacy.txt" to "https://easylist.to/easylist/easyprivacy.txt"
    )
    private val worker = Executors.newSingleThreadExecutor { task ->
        Thread(task, "mYouTube-AdBlock").apply { isDaemon = true }
    }
    private val engineLock = Any()

    @Volatile private var engine: AdblockEngine? = null
    @Volatile private var currentPageUrl: String = ""
    @Volatile private var initializationStarted = false

    fun initialize(context: Context) {
        if (initializationStarted) return
        synchronized(this) {
            if (initializationStarted) return
            initializationStarted = true
        }
        val appContext = context.applicationContext
        worker.execute {
            try {
                val cacheDir = File(appContext.filesDir, "adblock").apply { mkdirs() }
                val cachedRules = readCachedRules(cacheDir)
                if (cachedRules.isNotBlank()) {
                    buildAndPublish(appContext, cachedRules)
                }

                val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val lastUpdate = prefs.getLong(LAST_UPDATE, 0L)
                val cacheComplete = subscriptions.keys.all { name ->
                    File(cacheDir, name).let { it.isFile && it.length() > 0L }
                }
                if (cachedRules.isBlank() || !cacheComplete ||
                    System.currentTimeMillis() - lastUpdate >= UPDATE_INTERVAL_MS
                ) {
                    val refreshed = downloadSubscriptions(cacheDir)
                    if (refreshed.isNotBlank()) {
                        buildAndPublish(appContext, refreshed)
                        val completeAfterRefresh = subscriptions.keys.all { name ->
                            File(cacheDir, name).let { it.isFile && it.length() > 0L }
                        }
                        if (completeAfterRefresh) {
                            prefs.edit().putLong(LAST_UPDATE, System.currentTimeMillis()).apply()
                        }
                    } else if (cachedRules.isBlank()) {
                        Log.w(TAG, "No filter lists could be loaded; ad blocking remains inactive")
                    }
                }
            } catch (error: Throwable) {
                Log.e(TAG, "AdBlock initialization failed", error)
            }
        }
    }

    private fun readCachedRules(cacheDir: File): String =
        subscriptions.keys.map { File(cacheDir, it) }
            .filter { it.isFile && it.length() in 1L..MAX_FILTER_BYTES.toLong() }
            .mapNotNull { file -> runCatching { file.readText(Charsets.UTF_8) }.getOrNull() }
            .filter { it.isNotBlank() }
            .joinToString("\n")

    private fun downloadSubscriptions(cacheDir: File): String {
        subscriptions.forEach { (fileName, address) ->
            val target = File(cacheDir, fileName)
            try {
                val connection = URL(address).openConnection() as HttpURLConnection
                connection.connectTimeout = 12_000
                connection.readTimeout = 20_000
                connection.setRequestProperty("User-Agent", "mYouTube/2.01 AdBlock")
                connection.instanceFollowRedirects = true
                try {
                    connection.connect()
                    if (connection.responseCode in 200..299) {
                        val bytes = connection.inputStream.use { input ->
                            val output = java.io.ByteArrayOutputStream()
                            val buffer = ByteArray(16 * 1024)
                            var total = 0
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                total += count
                                if (total > MAX_FILTER_BYTES) throw IllegalStateException("Filter list exceeds size limit")
                                output.write(buffer, 0, count)
                            }
                            output.toByteArray()
                        }
                        val text = bytes.toString(Charsets.UTF_8)
                        if (text.contains("!") || text.contains("||") || text.contains("@@")) {
                            target.writeBytes(bytes)
                        }
                    }
                } finally {
                    connection.disconnect()
                }
            } catch (error: Throwable) {
                Log.w(TAG, "Could not update $fileName; cached copy will be retained", error)
            }
        }
        return readCachedRules(cacheDir)
    }

    private fun buildAndPublish(appContext: Context, rules: String) {
        val candidate = AdblockEngine.create()
        val loaded = runCatching {
            check(candidate.loadFilterList(rules)) { "Native filter engine rejected filter data" }
            // Load the Brave-compatible scriptlet and redirect resources bundled by the AAR.
            // This enables filter rules that depend on +js(...) and $redirect.
            val resources = appContext.assets.open("adblock/resources.json")
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            check(candidate.loadResources(resources)) { "Native filter engine rejected scriptlet resources" }
        }.onFailure {
            Log.e(TAG, "Could not load filter rules", it)
        }.isSuccess

        if (!loaded) {
            candidate.close()
            return
        }

        synchronized(engineLock) {
            val previous = engine
            engine = candidate
            previous?.close()
        }
    }

    fun shouldIntercept(request: WebResourceRequest): WebResourceResponse? {
        if (request.isForMainFrame) return null
        if (engine == null) return null
        val requestUrl = request.url.toString()
        val sourceUrl = request.requestHeaders.entries
            .firstOrNull { it.key.equals("Referer", ignoreCase = true) }
            ?.value?.takeIf { it.isNotBlank() }
            ?: currentPageUrl.ifBlank { requestUrl }
        val acceptHeader = request.requestHeaders.entries
            .firstOrNull { it.key.equals("Accept", ignoreCase = true) }?.value
        val requestType = RequestTypeMapper.from(request.url, acceptHeader)

        val blocked = synchronized(engineLock) {
            engine?.checkNetworkRequest(requestUrl, sourceUrl, requestType)?.matched ?: false
        }
        if (!blocked) return null

        return WebResourceResponse(
            "text/plain",
            "UTF-8",
            ByteArrayInputStream(ByteArray(0))
        )
    }

    fun onPageStarted(webView: WebView, url: String) {
        currentPageUrl = url
        val cosmetic = synchronized(engineLock) {
            engine?.cosmeticResources(url)
        } ?: return

        val css = JSONObject.quote(cosmetic.css())
        val script = buildString {
            append("(function(){try{var s=document.createElement('style');s.textContent=")
            append(css)
            append(";(document.head||document.documentElement).appendChild(s);}catch(e){}})();")
            if (cosmetic.js.isNotBlank()) {
                append("\n")
                append(cosmetic.js)
            }
        }
        webView.evaluateJavascript(script, null)
    }

    fun onPageFinished(context: Context, webView: WebView, url: String) {
        runCatching { CommunityVideoTools.install(context, webView, url) }
            .onFailure { Log.w(TAG, "Community video tools could not be installed", it) }
    }
}
