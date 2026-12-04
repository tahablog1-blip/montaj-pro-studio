package com.montajpro.studio

import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import com.montajpro.studio.support.DeviceSetup
import com.montajpro.studio.support.EditorRobot
import com.montajpro.studio.support.TestMedia
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The touch gestures of the timeline, which the acceptance journey replaces with buttons. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class GestureTest {

    @get:Rule(order = 0)
    val device = DeviceSetup()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun dragToReorderAndDragToTrim() {
        val app = EditorRobot(compose)
        val original = listOf(TestMedia.A.file, TestMedia.B.file, TestMedia.C.file)
        app.click("home-new")
        app.awaitTag("picker-tab-VIDEO")
        app.pick(TestMedia.A, TestMedia.B, TestMedia.C)
        app.awaitTag("timeline")
        app.zoomOut(2)
        app.await("three clips") { app.videoNames() == original }

        // Long press the third clip and drop it before the first.
        compose.onNodeWithTag("clip-VIDEO-2").performTouchInput {
            val distance = width * 2.4f
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 200)
            move()
            repeat(12) { moveBy(Offset(-distance / 12, 0f)) }
            up()
        }
        app.await("the dragged clip to be first") {
            app.videoNames() == listOf(TestMedia.C.file, TestMedia.A.file, TestMedia.B.file)
        }
        app.click("editor-undo")
        app.await("the original order") { app.videoNames() == original }

        // Drag the end handle of the first clip inwards.
        app.click("clip-VIDEO-0")
        app.awaitTag("trim-end")
        compose.onNodeWithTag("trim-end").performTouchInput {
            swipeLeft(startX = centerX, endX = centerX - width, durationMillis = 500)
        }
        app.await("the first clip to be shorter") { app.clips("VIDEO")[0].seconds < 2.7 }
        // A whole gesture is a single undo step.
        app.click("editor-undo")
        app.await("the full length back") { app.clips("VIDEO")[0].seconds > 2.9 }
        assertEquals(original, app.videoNames())
        app.screenshot("gestures")
        Log.i("Acceptance", "PASS gestures")
    }
}
