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
        return EmbeddedExtensionManager.shouldIntercept(request)
    }
}
