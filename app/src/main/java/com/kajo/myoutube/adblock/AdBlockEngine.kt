package com.kajo.myoutube.adblock

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

/**
 * Lightweight always-on request filter. It is intentionally conservative:
 * YouTube shares infrastructure between ads and playback, so this is not a
 * full EasyList/uBlock replacement and cannot guarantee removal of every ad.
 */
object AdBlockEngine {
    private val blockedHosts = setOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "adservice.google.com", "adnxs.com", "adsrvr.org"
    )
    private val blockedMarkers = listOf("/pagead/", "doubleclick", "googlesyndication")

    fun shouldBlock(url: String): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        return blockedHosts.any { host == it || host.endsWith(".$it") } ||
            blockedMarkers.any { url.contains(it, ignoreCase = true) }
    }

    fun emptyResponse(): WebResourceResponse = WebResourceResponse(
        "text/plain", "utf-8", 204, "No Content", emptyMap(),
        ByteArrayInputStream(ByteArray(0))
    )
}
