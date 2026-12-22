package com.kajo.myoutube

import android.app.Application
import io.github.edsuns.adfilter.AdFilter

/**
 * Initializes the AdGuard-compatible WebView filter engine and its subscriptions.
 * Filter lists are downloaded by the library's WorkManager jobs.
 */
class MyoutubeApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        runCatching {
            val filter = AdFilter.create(this)
            val viewModel = filter.viewModel
            val now = System.currentTimeMillis()
            val updatePrefs = getSharedPreferences("adguard_filter_updates", MODE_PRIVATE)
            val lastAttempt = updatePrefs.getLong("last_attempt", 0L)
            val updateInterval = 24L * 60L * 60L * 1000L

            if (!filter.hasInstallation) {
                val subscriptions = listOf(
                    "AdGuard Base" to "https://filters.adtidy.org/extension/chromium/filters/2.txt",
                    "AdGuard Tracking Protection" to "https://filters.adtidy.org/extension/chromium/filters/3.txt"
                )
                subscriptions.forEach { (name, url) ->
                    val subscription = viewModel.addFilter(name, url)
                    viewModel.download(subscription.id)
                }
                updatePrefs.edit().putLong("last_attempt", now).apply()
            } else if (now - lastAttempt >= updateInterval) {
                viewModel.filters.value?.values?.forEach { subscription ->
                    viewModel.download(subscription.id)
                }
                updatePrefs.edit().putLong("last_attempt", now).apply()
            }
        }
    }
}
