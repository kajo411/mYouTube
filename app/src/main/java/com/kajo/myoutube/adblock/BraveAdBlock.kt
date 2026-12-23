package com.kajo.myoutube.adblock

import android.content.res.AssetManager
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import org.json.JSONObject
import org.mlm.adblock.AdblockEngine
import org.mlm.adblock.RequestTypeMapper
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Thin WebView adapter for Brave's native adblock-rust engine.
 * No custom parser, host list, cosmetic rules, or fallback blocker is used.
 */
object BraveAdBlock {
    private val initializationStarted = AtomicBoolean(false)

    @Volatile
    private var engine: AdblockEngine? = null

    fun initialize(assets: AssetManager) {
        if (!initializationStarted.compareAndSet(false, true)) return

        val filterText = runCatching {
            assets.open("brave-default-filters.txt")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return

        val candidate = runCatching { AdblockEngine.create() }.getOrNull() ?: return
        val loaded = runCatching { candidate.loadFilterList(filterText) }.getOrDefault(false)
        if (!loaded) {
            runCatching { candidate.close() }
            return
        }

        // The wrapper ships Brave's native scriptlet and redirect resources as an AAR asset.
        runCatching {
            assets.open("adblock/resources.json")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
        }.getOrNull()?.let { resources ->
            runCatching { candidate.loadResources(resources) }
        }

        engine = candidate
    }

    fun shouldBlock(url: String, sourceUrl: String, acceptHeader: String?): Boolean {
        val activeEngine = engine ?: return false
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val requestType = RequestTypeMapper.from(uri, acceptHeader)
        return activeEngine.checkNetworkRequest(url, sourceUrl, requestType).matched
    }

    /** Apply only cosmetic selectors and scriptlets produced by Brave's native engine. */
    fun applyCosmetics(webView: WebView, pageUrl: String) {
        val activeEngine = engine ?: return
        val cosmetics = activeEngine.cosmeticResources(pageUrl) ?: return
        val css = cosmetics.css()
        val pageKey = JSONObject.quote(pageUrl)

        if (css.isNotBlank()) {
            val cssValue = JSONObject.quote(css)
            val installCss = """
                (function() {
                  if (window.__braveNativeAdblockPage === $pageKey) return;
                  window.__braveNativeAdblockPage = $pageKey;
                  var id = 'brave-native-adblock-cosmetics';
                  var style = document.getElementById(id);
                  if (!style) {
                    style = document.createElement('style');
                    style.id = id;
                    (document.head || document.documentElement).appendChild(style);
                  }
                  style.textContent = $cssValue;
                })();
            """.trimIndent()
            webView.evaluateJavascript(installCss, null)
        }

        if (cosmetics.js.isNotBlank()) {
            webView.evaluateJavascript(cosmetics.js, null)
        }
    }
}
