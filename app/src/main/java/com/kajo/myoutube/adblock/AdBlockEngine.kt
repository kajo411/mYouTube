package com.kajo.myoutube.adblock

import android.content.res.AssetManager
import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

/**
 * Lightweight WebView network filter supporting a safe subset of ABP syntax.
 * Unsupported rules are ignored rather than interpreted broadly.
 */
object AdBlockEngine {
    private data class NetworkRule(
        val host: String?,
        val pathPrefix: String?,
        val urlPrefix: String?,
        val exception: Boolean
    ) {
        fun matches(hostValue: String, pathValue: String, urlValue: String): Boolean {
            if (urlPrefix != null) return urlValue.startsWith(urlPrefix, ignoreCase = true)
            val ruleHost = host ?: return false
            if (hostValue != ruleHost && !hostValue.endsWith(".$ruleHost")) return false
            return pathPrefix == null || pathValue.startsWith(pathPrefix, ignoreCase = true)
        }
    }

    @Volatile private var hageziHosts: Set<String> = emptySet()
    @Volatile private var networkRules: List<NetworkRule> = emptyList()

    private val protectedHosts = setOf(
        "youtube.com", "youtube-nocookie.com", "googlevideo.com", "ytimg.com",
        "ggpht.com", "youtubei.googleapis.com", "youtube.googleapis.com",
        "accounts.google.com", "gstatic.com", "googleusercontent.com"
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

    private val validDomain = Regex("^[a-z0-9.-]{1,253}$")
    private val blockedPathMarkers = listOf(
        "/pagead/ads", "/pagead/lvz", "/api/stats/ads", "/get_midroll_info",
        "/ptracking", "/pagead/gen_204"
    )

    fun loadFilterRules(assets: AssetManager) {
        runCatching {
            val parsed = ArrayList<NetworkRule>(256)
            listOf("myoutube-filters.txt", "easylist.txt", "easyprivacy.txt").forEach { file ->
                runCatching {
                    assets.open(file).bufferedReader().useLines { lines ->
                        lines.forEach { raw -> parseRule(raw)?.let(parsed::add) }
                    }
                }
            }
            networkRules = parsed.distinct()
        }
    }

    private fun parseRule(raw: String): NetworkRule? {
        var line = raw.trim()
        if (line.isEmpty() || line.startsWith("!") || line.startsWith("[") ||
            line.startsWith("#") || line.startsWith("/")
        ) return null

        val exception = line.startsWith("@@")
        if (exception) line = line.removePrefix("@@")

        // Strip ABP options such as $script,third-party before parsing the URL pattern.
        line = line.substringBefore('$').trim()
        if (line.isEmpty()) return null

        if (line.startsWith("||")) {
            val body = line.removePrefix("||")
            val slash = body.indexOf('/')
            val domainPart = if (slash >= 0) body.substring(0, slash) else body
            val domain = domainPart.removeSuffix("^").lowercase()
            if (!validDomain.matches(domain) || domain.startsWith(".") ||
                domain.endsWith(".") || domain.contains("..")
            ) return null

            val path = if (slash >= 0) {
                body.substring(slash).substringBefore('^').takeIf { it.isNotEmpty() }
            } else null
            return NetworkRule(domain, path, null, exception)
        }

        if (line.startsWith("|https://") || line.startsWith("|http://")) {
            val prefix = line.removePrefix("|")
            if (prefix.any { it.isWhitespace() }) return null
            return NetworkRule(null, null, prefix, exception)
        }
        return null
    }

    fun loadHaGeZiBlocklist(assets: AssetManager) {
        runCatching {
            val parsed = HashSet<String>(180_000)
            assets.open("hagezi-pro-domains.txt").bufferedReader().useLines { lines ->
                lines.forEach { raw ->
                    val domain = raw.trim().lowercase()
                    if (domain.isNotEmpty() && validDomain.matches(domain) &&
                        !domain.startsWith('.') && !domain.endsWith('.') &&
                        !domain.contains("..") && !isProtectedHost(domain)
                    ) parsed.add(domain)
                }
            }
            if (parsed.size >= 10_000) hageziHosts = parsed
        }
    }

    fun shouldBlock(url: String): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "http" && scheme != "https") return false
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        val path = uri.encodedPath.orEmpty().ifEmpty { "/" }

        val isYoutubeOrGoogle = host == "youtube.com" || host.endsWith(".youtube.com") ||
            host == "google.com" || host.endsWith(".google.com")
        val isFirstPartyAdEndpoint = isYoutubeOrGoogle &&
            blockedPathMarkers.any { path.lowercase().contains(it) }

        val rules = networkRules

        // Exceptions must be evaluated before protection so ABP allow-rules retain
        // their intended precedence on every host.
        if (rules.any { it.exception && it.matches(host, path, url) }) return false

        // YouTube and Google also serve essential playback, thumbnails, and account
        // traffic. Never apply broad host-only rules to these protected domains.
        // Only explicit first-party ad endpoints and path-scoped filter rules may
        // match there; this keeps ordinary media requests out of the block path.
        if (isProtectedHost(host)) {
            if (isFirstPartyAdEndpoint) return true
            return rules.any { !it.exception && it.pathPrefix != null && it.matches(host, path, url) }
        }

        if (rules.any { !it.exception && it.matches(host, path, url) }) return true
        if (blockedHosts.any { host == it || host.endsWith(".$it") } || isInHaGeZiList(host)) {
            return true
        }
        return false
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
