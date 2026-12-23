package com.kajo.myoutube.extensions

import android.content.Context
import android.content.res.AssetManager
import android.webkit.WebResourceResponse
import android.webkit.WebView
import com.kajo.myoutube.CommunityVideoTools
import com.kajo.myoutube.adblock.AdBlockEngine
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Registry and lifecycle for extensions embedded in the mYouTube APK.
 * Modules are bundled, automatically enabled, and isolated from one another.
 * No external packages, downloaded executable code, or extension UI are used.
 */
object EmbeddedExtensionManager {
    private data class BuiltInExtension(
        val id: String,
        val initialize: ((AssetManager) -> Unit)? = null,
        val onPageFinished: ((Context, WebView, String) -> Unit)? = null
    )

    private val initialized = AtomicBoolean(false)
    private val extensions = listOf(
        BuiltInExtension(
            id = "adblock",
            initialize = { assets ->
                AdBlockEngine.loadFilterRules(assets)
                AdBlockEngine.loadHaGeZiBlocklist(assets)
            }
        ),
        BuiltInExtension(
            id = "sponsorblock-dearrow",
            onPageFinished = { context, webView, url ->
                CommunityVideoTools.install(context, webView, url)
            }
        )
    )

    /** Load bundled extension data once; caller should invoke off the UI thread. */
    fun initialize(assets: AssetManager) {
        if (!initialized.compareAndSet(false, true)) return
        extensions.forEach { extension ->
            runCatching { extension.initialize?.invoke(assets) }
        }
    }

    /** Network interception entry point for the embedded ad-blocking module. */
    fun shouldBlock(url: String): Boolean =
        runCatching { AdBlockEngine.shouldBlock(url) }.getOrDefault(false)

    fun emptyResponse(): WebResourceResponse = AdBlockEngine.emptyResponse()

    /** Notify page-aware extensions after each completed navigation. */
    fun onPageFinished(context: Context, webView: WebView, url: String) {
        extensions.forEach { extension ->
            runCatching { extension.onPageFinished?.invoke(context, webView, url) }
        }
    }
}
