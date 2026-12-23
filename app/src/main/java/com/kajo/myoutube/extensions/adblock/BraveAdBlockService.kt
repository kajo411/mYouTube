package com.kajo.myoutube.extensions.adblock

import android.app.Service
import android.content.Intent
import android.net.Uri
import android.os.IBinder
import android.util.Log
import org.mlm.adblock.AdblockEngine
import org.mlm.adblock.RequestTypeMapper

/**
 * Hosts Brave's Rust engine in a separate Android process.
 * A native crash in this service must not terminate the WebView process.
 */
class BraveAdBlockService : Service() {
    companion object {
        private const val TAG = "mYouTube-BraveEngine"
        private val playbackHosts = setOf(
            "googlevideo.com",
            "youtubei.googleapis.com",
            "youtube.googleapis.com"
        )
    }

    private val engineLock = Any()
    @Volatile private var engine: AdblockEngine? = null

    private val binder = object : IBraveAdBlockService.Stub() {
        override fun isReady(): Boolean = engine != null

        override fun shouldBlock(
            requestUrl: String,
            documentUrl: String,
            acceptHeader: String
        ): Boolean {
            val activeEngine = engine ?: return false
            return runCatching {
                val requestUri = Uri.parse(requestUrl)
                val host = requestUri.host?.lowercase().orEmpty()
                if (playbackHosts.any { host == it || host.endsWith(".$it") }) return false
                val requestType = RequestTypeMapper.from(
                    requestUri,
                    acceptHeader.takeIf { it.isNotBlank() }
                )
                synchronized(engineLock) {
                    activeEngine.checkNetworkRequest(
                        requestUrl,
                        documentUrl.ifBlank { requestUrl },
                        requestType
                    ).matched
                }
            }.onFailure {
                Log.w(TAG, "Native request evaluation failed", it)
            }.getOrDefault(false)
        }
    }

    override fun onCreate() {
        super.onCreate()
        // Initialization is synchronous only inside this dedicated process.
        // The application's UI thread and WebView never load the native library.
        runCatching { createEngine() }
            .onSuccess { engine = it; Log.i(TAG, "Brave adblock engine ready") }
            .onFailure { Log.e(TAG, "Brave adblock engine initialization failed", it) }
    }

    private fun createEngine(): AdblockEngine {
        val filterText = assets.open("brave-default-filters.txt")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        check(filterText.isNotBlank()) { "Brave default filter catalog is empty" }

        val candidate = AdblockEngine.create()
        try {
            check(candidate.loadFilterList(filterText)) {
                "Brave adblock-rust rejected the default filter catalog"
            }

            // The wrapper bundles Brave's scriptlet and redirect resources as an AAR asset.
            runCatching {
                assets.open("adblock/resources.json")
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
            }.getOrNull()?.let { resources ->
                runCatching { candidate.loadResources(resources) }
                    .onFailure { Log.w(TAG, "Optional Brave resources could not be loaded", it) }
            }
            return candidate
        } catch (error: Throwable) {
            runCatching { candidate.close() }
            throw error
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        synchronized(engineLock) {
            runCatching { engine?.close() }
            engine = null
        }
        super.onDestroy()
    }
}
