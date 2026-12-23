package com.kajo.myoutube.extensions.adblock

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.util.Log

/**
 * Built-in Brave ad-blocking extension.
 *
 * The Rust engine is never loaded in the main application process. Requests
 * are evaluated through a Binder interface exposed by BraveAdBlockService.
 */
object BraveAdBlockExtension {
    private const val TAG = "mYouTube-BraveExtension"

    // YouTube's signed media segments and playback configuration must never be
    // blocked by generic filter lists. Keep this allowlist narrow so normal
    // Brave ad/tracker filtering remains active for other destinations.
    private val playbackHosts = setOf(
        "googlevideo.com",
        "youtubei.googleapis.com",
        "youtube.googleapis.com"
    )

    private fun isPlaybackHost(url: String): Boolean {
        val host = runCatching { android.net.Uri.parse(url).host?.lowercase() }.getOrNull()
            ?: return false
        return playbackHosts.any { host == it || host.endsWith(".$it") }
    }

    @Volatile private var remote: IBraveAdBlockService? = null
    @Volatile private var isBound = false
    @Volatile private var currentDocumentUrl = ""

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            remote = IBraveAdBlockService.Stub.asInterface(binder)
            Log.i(TAG, "Brave adblock extension connected")
        }

        override fun onServiceDisconnected(name: ComponentName) {
            remote = null
            Log.w(TAG, "Brave adblock process disconnected")
        }

        override fun onBindingDied(name: ComponentName) {
            remote = null
            isBound = false
            Log.e(TAG, "Brave adblock binding died")
        }

        override fun onNullBinding(name: ComponentName) {
            remote = null
            isBound = false
            Log.e(TAG, "Brave adblock service returned a null binding")
        }
    }

    fun initialize(context: Context) {
        if (isBound) return
        synchronized(this) {
            if (isBound) return
            val appContext = context.applicationContext
            val intent = Intent(appContext, BraveAdBlockService::class.java)
            isBound = runCatching {
                appContext.bindService(intent, connection, Context.BIND_AUTO_CREATE)
            }.onFailure {
                Log.e(TAG, "Could not bind Brave adblock process", it)
            }.getOrDefault(false)
        }
    }

    fun onPageStarted(url: String) {
        currentDocumentUrl = url
    }

    fun shouldBlock(requestUrl: String, referer: String, acceptHeader: String): Boolean {
        if (isPlaybackHost(requestUrl)) return false
        val service = remote ?: return false
        val documentUrl = referer.ifBlank { currentDocumentUrl.ifBlank { requestUrl } }
        return runCatching {
            service.shouldBlock(requestUrl, documentUrl, acceptHeader)
        }.onFailure {
            Log.w(TAG, "Brave adblock request check failed", it)
        }.getOrDefault(false)
    }
}
