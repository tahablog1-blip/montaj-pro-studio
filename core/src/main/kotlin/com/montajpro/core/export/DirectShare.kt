package com.montajpro.core.export

/**
 * Apps a finished video can be sent to directly. Each opens its own posting screen with the video
 * already in it; nothing is posted until the user posts it there. The app names are Android
 * package names; a phone may have any one of them.
 */
enum class ShareTarget(val packages: List<String>) {
    /** TikTok's main app, its app for some Asian countries, and TikTok Lite. */
    TIKTOK(listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go")),
    YOUTUBE(listOf("com.google.android.youtube")),
}

object DirectShare {
    /** The first of [target]'s apps on this phone, or null when none is installed. */
    fun installed(target: ShareTarget, isInstalled: (String) -> Boolean): String? =
        target.packages.firstOrNull(isInstalled)
}
