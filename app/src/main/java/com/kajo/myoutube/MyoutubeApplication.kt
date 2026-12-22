package com.kajo.myoutube

import android.app.Application
import io.github.edsuns.adfilter.AdFilter

class MyoutubeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val filter = AdFilter.create(this)
        val prefs = getSharedPreferences("myoutube_settings", MODE_PRIVATE)
        filter.viewModel.isEnabled.value = prefs.getBoolean("adblock_enabled", true)

        if (!filter.hasInstallation) {
            val subscriptions = listOf(
                "AdGuard Base" to "https://filters.adtidy.org/extension/chromium/filters/2.txt",
                "EasyPrivacy Lite" to "https://filters.adtidy.org/extension/chromium/filters/118_optimized.txt"
            )
            subscriptions.forEach { (name, url) ->
                val item = filter.viewModel.addFilter(name, url)
                filter.viewModel.download(item.id)
            }
        }
    }
}
