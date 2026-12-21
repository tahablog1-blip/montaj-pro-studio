package com.montajpro.studio

import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import com.montajpro.studio.support.DeviceSetup
import com.montajpro.studio.support.EditorRobot
import com.montajpro.studio.support.keepPicture
import com.montajpro.ui.MpColors
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The bottom bar moves between the four main screens, and the light look reaches them. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class NavigationTest {

    @get:Rule(order = 0)
    val device = DeviceSetup(importMedia = false)

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun theBottomBarOpensEachPlaceAndTheLightLookIsUsed() {
        val app = EditorRobot(compose)
        app.awaitTag("home-templates")

        app.click("nav-templates")
        app.awaitTag("templates-import")
        app.click("nav-quran")
        app.awaitTag("nav-quran")
        app.click("nav-settings")
        app.awaitTag("settings-theme-light")
        try {
            app.click("settings-theme-light")
            app.await("the light look") { MpColors.isLight }
            keepPicture("settings-light", compose.onRoot().captureToImage().asAndroidBitmap())
            app.click("nav-home")
            app.awaitTag("home-templates")
            assertTrue("The home screen should be light", MpColors.isLight)
            keepPicture("home-light", compose.onRoot().captureToImage().asAndroidBitmap())
        } finally {
            app.click("nav-settings")
            app.click("settings-theme-dark")
            app.await("the dark look") { !MpColors.isLight }
        }
        app.click("nav-home")
        app.awaitTag("home-templates")
        assertFalse(MpColors.isLight)
    }
}
