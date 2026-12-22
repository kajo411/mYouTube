package com.kajo.myoutube.browser

import android.webkit.WebView
import android.webkit.WebChromeClient

object WindowGuard {
    fun disablePopups(webView: WebView) {
        webView.settings.setSupportMultipleWindows(false)
        webView.settings.javaScriptCanOpenWindowsAutomatically = false
        webView.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean = false
        }
    }
}
