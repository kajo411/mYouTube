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
        private val protectedHosts = setOf(
            "youtube.com",
            "youtube-nocookie.com",
            "googlevideo.com",
            "ytimg.com",
            "ggpht.com",
            "youtubei.googleapis.com",
            "youtube.googleapis.com",
            "accounts.google.com",
            "gstatic.com",
            "googleusercontent.com"
        )
        private val validDomain = Regex("^[a-z0-9.-]{1,253}$")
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
                val requestType = RequestTypeMapper.from(
                    requestUri,
                    acceptHeader.takeIf { it.isNotBlank() }
                )
                synchronized(engineLock) {
                    activeEngine.checkNetworkRequest(
                        requestUrl,
                        documentUrl.ifBlank { requestUrl },
                        requestType
                    )?.matched == true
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
        val rules = buildString {
            appendAssetRules("easylist.txt")
            appendAssetRules("easyprivacy.txt")
            appendHaGeZiRules()
        }
        check(rules.isNotBlank()) { "No adblock filter rules were bundled" }

        val candidate = AdblockEngine.create()
        try {
            check(candidate.loadFilterList(rules)) {
                "Brave adblock-rust rejected the bundled filter rules"
            }
            return candidate
        } catch (error: Throwable) {
            runCatching { candidate.close() }
            throw error
        }
    }

    private fun StringBuilder.appendAssetRules(fileName: String) {
        runCatching {
            assets.open(fileName).bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { line ->
                    append(line)
                    append('\n')
                }
            }
        }.onFailure {
            Log.w(TAG, "Optional filter asset $fileName could not be read", it)
        }
    }

    private fun StringBuilder.appendHaGeZiRules() {
        runCatching {
            assets.open("hagezi-pro-domains.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { raw ->
                    val domain = raw.trim().lowercase()
                    val isProtected = protectedHosts.any {
                        domain == it || domain.endsWith(".$it")
                    }
                    if (
                        domain.isNotEmpty() &&
                        validDomain.matches(domain) &&
                        !domain.startsWith(".") &&
                        !domain.endsWith(".") &&
                        !domain.contains("..") &&
                        !isProtected
                    ) {
                        append("||")
                        append(domain)
                        append("^\\n")
                    }
                }
            }
        }.onFailure {
            Log.w(TAG, "Optional HaGeZi filter asset could not be read", it)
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
