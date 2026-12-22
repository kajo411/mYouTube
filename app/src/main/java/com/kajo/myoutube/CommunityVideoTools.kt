package com.kajo.myoutube

import android.content.Context
import android.net.Uri
import android.webkit.WebView

/**
 * Lightweight SponsorBlock and DeArrow integration for YouTube's WebView.
 * API lookups use the official K-anonymity hash-prefix endpoints.
 */
object CommunityVideoTools {
    fun install(context: Context, webView: WebView, url: String) {
        val host = runCatching { Uri.parse(url).host.orEmpty().lowercase() }.getOrDefault("")
        if (host != "youtube.com" && !host.endsWith(".youtube.com")) return
        val script = runCatching {
            context.assets.open("community-video-tools.js")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
        }.getOrNull() ?: return
        webView.evaluateJavascript(script, null)
    }
}
