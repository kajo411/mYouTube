package com.kajo.myoutube.browser

object DomainGuard {
    private val allowedRoots = setOf(
        "youtube.com", "youtube-nocookie.com", "googlevideo.com", "ytimg.com",
        "ggpht.com", "google.com", "googleapis.com", "gstatic.com",
        "googleusercontent.com"
    )

    fun isAllowed(host: String): Boolean {
        val normalized = host.lowercase().trimEnd('.')
        return normalized == "m.youtube.com" ||
            allowedRoots.any { normalized == it || normalized.endsWith(".$it") } ||
            normalized == "youtu.be"
    }

    fun isGoogleSignIn(host: String): Boolean {
        val normalized = host.lowercase()
        return normalized == "accounts.google.com" ||
            normalized == "myaccount.google.com"
    }
}
