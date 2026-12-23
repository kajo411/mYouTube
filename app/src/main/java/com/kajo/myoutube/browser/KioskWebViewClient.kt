package com.kajo.myoutube.browser

import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.kajo.myoutube.adblock.BraveAdBlock
import java.io.ByteArrayInputStream

class KioskWebViewClient(
    private val onExternalSignIn: (android.net.Uri) -> Unit
) : WebViewClient() {
    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest
    ): WebResourceResponse? {
        val pageUrl = view.url ?: request.url.toString()
        val accept = if (request.isForMainFrame) "document" else request.requestHeaders["Accept"]
        return if (BraveAdBlock.shouldBlock(request.url.toString(), pageUrl, accept)) {
            WebResourceResponse(
                "text/plain",
                "utf-8",
                204,
                "No Content",
                emptyMap(),
                ByteArrayInputStream(ByteArray(0))
            )
        } else null
    }
}
