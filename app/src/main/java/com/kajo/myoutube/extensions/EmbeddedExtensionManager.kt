package com.kajo.myoutube.extensions

import android.content.Context
import android.content.res.AssetManager
import android.net.Uri
import android.webkit.WebResourceResponse
import android.webkit.WebView
import com.kajo.myoutube.CommunityVideoTools
import com.kajo.myoutube.adblock.AdBlockEngine
import org.mlm.adblock.AdblockEngine
import org.mlm.adblock.RequestTypeMapper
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
    private val braveInitializationStarted = AtomicBoolean(false)
    @Volatile private var braveEngine: AdblockEngine? = null
    @Volatile private var currentPageUrl: String = ""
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
        initializeBraveEngine(assets)
    }

    /**
     * Load the native engine from already-bundled filter data on the existing
     * background initializer. If JNI or filter loading fails, the legacy engine
     * remains active and WebView startup continues normally.
     */
    private fun initializeBraveEngine(assets: AssetManager) {
        if (!braveInitializationStarted.compareAndSet(false, true)) return
        val filterText = listOf("adguard-base.txt", "easylist.txt", "easyprivacy.txt")
            .mapNotNull { name ->
                runCatching {
                    assets.open(name).bufferedReader(Charsets.UTF_8).use { it.readText() }
                }.getOrNull()?.takeIf { it.isNotBlank() }
            }
            .joinToString("\n")
        if (filterText.isBlank()) return

        val candidate = runCatching { AdblockEngine.create() }.getOrNull() ?: return
        val loaded = runCatching { candidate.loadFilterList(filterText) }.getOrDefault(false)
        if (loaded) {
            braveEngine = candidate
        } else {
            runCatching { candidate.close() }
        }
    }

    /** Network interception entry point. Native errors fall back to the old parser. */
    fun shouldBlock(url: String): Boolean {
        val native = braveEngine
        if (native != null) {
            val blocked = runCatching {
                val uri = Uri.parse(url)
                val requestType = RequestTypeMapper.from(uri, null)
                native.checkNetworkRequest(
                    url,
                    currentPageUrl.ifBlank { url },
                    requestType
                ).matched
            }
            if (blocked.isSuccess) return blocked.getOrDefault(false)
        }
        return runCatching { AdBlockEngine.shouldBlock(url) }.getOrDefault(false)
    }

    fun emptyResponse(): WebResourceResponse = AdBlockEngine.emptyResponse()

    /** Notify page-aware extensions after each completed navigation. */
    fun onPageFinished(context: Context, webView: WebView, url: String) {
        currentPageUrl = url
        extensions.forEach { extension ->
            runCatching { extension.onPageFinished?.invoke(context, webView, url) }
        }
    }
}
