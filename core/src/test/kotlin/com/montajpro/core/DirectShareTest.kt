package com.montajpro.core

import com.montajpro.core.export.DirectShare
import com.montajpro.core.export.ShareTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DirectShareTest {
    @Test
    fun theMainTikTokAppComesFirst() {
        val phone = setOf("com.ss.android.ugc.trill", "com.zhiliaoapp.musically")
        assertEquals("com.zhiliaoapp.musically", DirectShare.installed(ShareTarget.TIKTOK) { it in phone })
    }

    @Test
    fun anotherTikTokAppIsUsedWhenTheMainOneIsMissing() {
        assertEquals("com.zhiliaoapp.musically.go", DirectShare.installed(ShareTarget.TIKTOK) { it == "com.zhiliaoapp.musically.go" })
    }

    @Test
    fun nothingWhenTheAppIsNotInstalled() {
        assertNull(DirectShare.installed(ShareTarget.TIKTOK) { false })
        assertNull(DirectShare.installed(ShareTarget.YOUTUBE) { it.startsWith("com.zhiliaoapp") })
    }
}
