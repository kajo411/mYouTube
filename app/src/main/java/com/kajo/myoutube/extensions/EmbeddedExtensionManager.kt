package com.kajo.myoutube.extensions

import android.content.Context
import android.webkit.WebResourceResponse
import android.webkit.WebView
import com.kajo.myoutube.CommunityVideoTools
import com.kajo.myoutube.extensions.adblock.BraveAdBlockExtension
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Registry and lifecycle for extensions embedded in the mYouTube APK.
 * Extensions are bundled and automatically enabled; no external package
 * installation or user-facing extension manager is required.
 */
object EmbeddedExtensionManager {
    private val initialized = AtomicBoolean(false)

    fun initialize(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        BraveAdBlockExtension.initialize(context.applicationContext)
    }

    /** Network filtering is delegated to the Brave extension process. */
    fun shouldBlock(requestUrl: String, referer: String, acceptHeader: String): Boolean =
        BraveAdBlockExtension.shouldBlock(requestUrl, referer, acceptHeader)

    fun emptyResponse(): WebResourceResponse = WebResourceResponse(
        "text/plain",
        "utf-8",
        204,
        "No Content",
        emptyMap(),
        ByteArrayInputStream(ByteArray(0))
    )

    fun onPageStarted(url: String) {
        BraveAdBlockExtension.onPageStarted(url)
    }

    /** Page-aware extensions run in the WebView only after navigation completes. */
    fun onPageFinished(context: Context, webView: WebView, url: String) {
        runCatching { CommunityVideoTools.install(context, webView, url) }
    }
}
