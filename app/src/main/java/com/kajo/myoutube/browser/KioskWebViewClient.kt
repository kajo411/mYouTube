package com.kajo.myoutube.browser

import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.kajo.myoutube.extensions.EmbeddedExtensionManager

class KioskWebViewClient(
    private val onExternalSignIn: (android.net.Uri) -> Unit
) : WebViewClient() {
    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest
    ): WebResourceResponse? {
        val headers = request.requestHeaders
        val referer = headers.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value.orEmpty()
        val accept = headers.entries.firstOrNull { it.key.equals("Accept", ignoreCase = true) }?.value.orEmpty()
        return if (EmbeddedExtensionManager.shouldBlock(request.url.toString(), referer, accept)) {
            EmbeddedExtensionManager.emptyResponse()
        } else null
    }
}
