package com.kajo.myoutube.adblock

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

/**
 * Conservative network filter plus YouTube ad-request rules.
 * Never blocks googlevideo.com: video and ad media can share that infrastructure.
 */
object AdBlockEngine {
    private val blockedHosts = setOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "adservice.google.com", "adnxs.com", "adsrvr.org", "adform.net",
        "advertising.com", "amazon-adsystem.com", "criteo.com", "criteo.net",
        "taboola.com", "outbrain.com", "moatads.com", "pubmatic.com",
        "rubiconproject.com", "openx.net", "casalemedia.com", "smartadserver.com",
        "serving-sys.com", "zedo.com", "adsafeprotected.com", "sharethrough.com",
        "bidswitch.net", " lijit.com".trim(), "33across.com", "undertone.com",
        "yieldmo.com", " a-mo.net".trim(), " sonobi.com".trim(), "imrworldwide.com",
        " scorecardresearch.com".trim(), " quantserve.com".trim(), " bluekai.com".trim(),
        "krxd.net", "demdex.net", "rlcdn.com", "tapad.com", " agkn.com".trim(),
        " casalemedia.com".trim(), " gumgum.com".trim(), " adroll.com".trim(),
        "adsymptotic.com", "bidswitch.net", "smartadserver.com",
        "ad.gt", "adcolony.com", "applovin.com", "unity3d.com", "unityads.unity3d.com",
        "inmobi.com", " inmobi.net".trim(), "vungle.com", "liftoff.io", " chartboost.com".trim(),
        " ironsrc.com".trim(), "supersonic.com", " fyber.com".trim(), "smaato.net",
        " loopme.com".trim(), " sharethrough.com".trim(), " teads.tv".trim(), "exelator.com",
        "ads-twitter.com", "ads.linkedin.com", "analytics.yahoo.com", "ads.yahoo.com",
        "adserver.yahoo.com", "pixel.facebook.com", "an.facebook.com", "connect.facebook.net"
    )

    // These paths are ad-specific endpoints on YouTube/Google hosts. Keep the
    // matching narrow; never block general player, manifest, or googlevideo URLs.
    private val blockedPathMarkers = listOf(
        "/pagead/ads", "/pagead/lvz", "/api/stats/ads", "/get_midroll_info",
        "/ptracking", "/pagead/gen_204"
    )

    fun shouldBlock(url: String): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "http" && scheme != "https") return false
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        if (blockedHosts.any { host == it || host.endsWith(".$it") }) return true

        val isYoutubeOrGoogle = host == "youtube.com" || host.endsWith(".youtube.com") ||
            host == "google.com" || host.endsWith(".google.com")
        return isYoutubeOrGoogle && blockedPathMarkers.any {
            uri.path.orEmpty().lowercase().contains(it)
        }
    }

    fun emptyResponse(): WebResourceResponse = WebResourceResponse(
        "text/plain", "utf-8", 204, "No Content", emptyMap(),
        ByteArrayInputStream(ByteArray(0))
    )
}
