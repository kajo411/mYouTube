package com.kajo.myoutube.adblock

import android.content.res.AssetManager
import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

/**
 * Conservative built-in filters plus a host-only subset of HaGeZi Multi PRO.
 * YouTube media hosts are explicitly protected because ads and video can share
 * first-party delivery infrastructure.
 */
object AdBlockEngine {
    @Volatile
    private var hageziHosts: Set<String> = emptySet()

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

    private val blockedHosts = setOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "adservice.google.com", "adnxs.com", "adsrvr.org", "adform.net",
        "advertising.com", "amazon-adsystem.com", "criteo.com", "criteo.net",
        "taboola.com", "outbrain.com", "moatads.com", "pubmatic.com",
        "rubiconproject.com", "openx.net", "casalemedia.com", "smartadserver.com",
        "serving-sys.com", "zedo.com", "adsafeprotected.com", "sharethrough.com",
        "bidswitch.net", "lijit.com", "33across.com", "undertone.com",
        "yieldmo.com", "a-mo.net", "sonobi.com", "imrworldwide.com",
        "scorecardresearch.com", "quantserve.com", "bluekai.com", "krxd.net",
        "demdex.net", "rlcdn.com", "tapad.com", "agkn.com", "gumgum.com",
        "adroll.com", "adsymptotic.com", "ad.gt", "adcolony.com", "applovin.com",
        "unity3d.com", "unityads.unity3d.com", "inmobi.com", "inmobi.net",
        "vungle.com", "liftoff.io", "chartboost.com", "ironsrc.com",
        "supersonic.com", "fyber.com", "smaato.net", "loopme.com", "teads.tv",
        "exelator.com", "ads-twitter.com", "ads.linkedin.com",
        "analytics.yahoo.com", "ads.yahoo.com", "adserver.yahoo.com",
        "pixel.facebook.com", "an.facebook.com", "connect.facebook.net"
    )

    // Only plain, host-anchored rules are imported from HaGeZi. Rules with
    // options, exceptions, regexes, or cosmetic syntax are intentionally skipped.
    private val validDomain = Regex("^[a-z0-9.-]{1,253}$")

    // These paths are ad-specific endpoints on YouTube/Google hosts. Keep the
    // matching narrow; never block general player, manifest, or googlevideo URLs.
    private val blockedPathMarkers = listOf(
        "/pagead/ads", "/pagead/lvz", "/api/stats/ads", "/get_midroll_info",
        "/ptracking", "/pagead/gen_204"
    )

    fun loadHaGeZiBlocklist(assets: AssetManager) {
        runCatching {
            val parsed = HashSet<String>(180_000)
            assets.open("hagezi-pro-domains.txt").bufferedReader().useLines { lines ->
                lines.forEach { raw ->
                    val domain = raw.trim().lowercase()
                    if (
                        domain.isNotEmpty() &&
                        validDomain.matches(domain) &&
                        !domain.startsWith('.') &&
                        !domain.endsWith('.') &&
                        !domain.contains("..") &&
                        !isProtectedHost(domain)
                    ) {
                        parsed.add(domain)
                    }
                }
            }
            if (parsed.size >= 10_000) {
                hageziHosts = parsed
            }
        }
    }

    fun shouldBlock(url: String): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "http" && scheme != "https") return false
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false

        val protected = isProtectedHost(host)
        if (!protected && (
            blockedHosts.any { host == it || host.endsWith(".$it") } ||
                isInHaGeZiList(host)
        )) {
            return true
        }

        val isYoutubeOrGoogle = host == "youtube.com" || host.endsWith(".youtube.com") ||
            host == "google.com" || host.endsWith(".google.com")
        return isYoutubeOrGoogle && blockedPathMarkers.any {
            uri.path.orEmpty().lowercase().contains(it)
        }
    }

    private fun isInHaGeZiList(host: String): Boolean {
        var candidate = host
        while (candidate.isNotEmpty()) {
            if (hageziHosts.contains(candidate)) return true
            val dot = candidate.indexOf('.')
            if (dot < 0) break
            candidate = candidate.substring(dot + 1)
        }
        return false
    }

    private fun isProtectedHost(host: String): Boolean =
        protectedHosts.any { host == it || host.endsWith(".$it") }

    fun emptyResponse(): WebResourceResponse = WebResourceResponse(
        "text/plain", "utf-8", 204, "No Content", emptyMap(),
        ByteArrayInputStream(ByteArray(0))
    )
}
