package com.montajpro.studio

import android.graphics.BitmapFactory
import android.graphics.Color
import android.provider.MediaStore
import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.montajpro.core.model.Clip
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.TrackType
import com.montajpro.core.tactics.TacticGeometry
import com.montajpro.core.tactics.TacticKind
import com.montajpro.studio.support.DeviceSetup
import com.montajpro.studio.support.EditorRobot
import com.montajpro.studio.support.TestMedia
import com.montajpro.studio.support.scrollToIfCan
import com.montajpro.ui.R
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Where the walker of the first frame is touched, and where her feet are, in parts of the picture. */
private const val HER_X = 0.482f
private const val HER_Y = 0.868f
private const val HER_FEET_X = 0.485f
private const val HER_FEET_Y = 0.99f

/**
 * A tactical analysis on a photo: a still of people walking is chosen from the home screen, an
 * arrow is drawn on it, one of the people is followed, and the drawing is saved as a picture over
 * the photo.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class TacticPhotoTest {

    @get:Rule(order = 0)
    val device = DeviceSetup()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app by lazy { EditorRobot(compose) }

    private lateinit var projectId: String

    @Test
    fun anAnalysisOnAPhoto() {
        step("90-photo-open") { open() }
        step("91-photo-arrow") { arrow() }
        step("92-photo-follow") { follow() }
        step("93-photo-png") { png() }
    }

    private fun step(name: String, body: () -> Unit) {
        try {
            body()
        } catch (e: Throwable) {
            Log.e("Acceptance", "FAIL $name", e)
            app.screenshot("failed-$name")
            throw AssertionError("Step $name failed: ${e.message}", e)
        }
        app.screenshot("step-$name")
        Log.i("Acceptance", "PASS $name")
    }

    private fun elements(): List<Clip> = app.load(projectId).tracks
        .filter { it.type == TrackType.TACTIC }
        .flatMap { it.clips }

    private fun open() {
        TestMedia.WALK_PHOTO.ensureImported()
        app.awaitTag("home-new")
        val before = app.projectIds()
        app.click("home-tactics")
        app.awaitTag("picker-tab-VIDEO")
        // Photos are offered beside the videos.
        app.click("picker-tab-IMAGE")
        app.awaitTag("picker-grid")
        compose.onNodeWithTag("picker-grid").performScrollToNode(hasTestTag("media-${TestMedia.WALK_PHOTO.file}"))
        app.pick(TestMedia.WALK_PHOTO)
        app.awaitTag("tactics-studio")
        app.awaitTag("tactics-tools")
        projectId = (app.projectIds() - before).single()
        val still = app.load(projectId).mainTrack.clips.single()
        assertEquals(MediaKind.IMAGE, still.media?.kind)
        assertEquals("The photo should stay ten seconds", 10_000_000L, still.durationUs)
    }

    private fun arrow() {
        app.choose("tactics-group-ARROWS")
        app.choose("tactics-tool-ARROW_PASS")
        app.awaitTag("tactics-placing")
        compose.onNodeWithTag("tactics-touch").performTouchInput {
            swipe(Offset(width * 0.2f, height * 0.4f), Offset(width * 0.8f, height * 0.3f), 400)
        }
        compose.waitForIdle()
        app.awaitTag("tactics-properties")
        app.awaitSaved(projectId, "the arrow") { project ->
            project.tracks.any { track -> track.clips.any { it.tactic?.kind == TacticKind.ARROW } }
        }
        app.press("tactics-deselect")
        app.awaitTag("tactics-tools")
    }

    private fun follow() {
        compose.onNodeWithTag("tactics-follow-new").scrollToIfCan().performClick()
        app.awaitTag("tactics-follow")
        compose.onNodeWithTag("tactics-touch").performTouchInput { click(Offset(width * HER_X, height * HER_Y)) }
        compose.waitForIdle()
        app.await("following to finish", 420_000) { !app.exists("tactics-follow") }
        app.awaitTag("tactics-follow-note")
        app.screenshot("photo-follow-done")
        app.awaitSaved(projectId, "the ring on the walker") { project ->
            project.tracks.any { track -> track.clips.any { it.tactic?.kind == TacticKind.CIRCLE } }
        }
        val ring = elements().single { it.tactic?.kind == TacticKind.CIRCLE }
        val spec = checkNotNull(ring.tactic)
        Log.i("Acceptance", "Photo ring: start=${ring.startUs} length=${ring.durationUs} keys=${spec.keys.size}")
        assertTrue("Followed for only ${ring.durationUs} us", ring.durationUs > 8_000_000)
        for (atUs in listOf(0L, ring.durationUs / 2, ring.durationUs - 100_000)) {
            val at = TacticGeometry.pointsAt(spec, atUs)
            assertTrue(
                "At $atUs us the ring is at ${at[0]}, ${at[1]} and she stands at $HER_FEET_X, $HER_FEET_Y",
                abs(at[0] - HER_FEET_X) < 0.05f && abs(at[1] - HER_FEET_Y) < 0.05f,
            )
        }
        if (app.exists("tactics-deselect")) app.press("tactics-deselect")
    }

    private fun png() {
        // The picture is saved from the studio's menu, beside the guides.
        app.click("tactics-guides-toggle")
        app.awaitTag("tactics-png-picture")
        app.click("tactics-png-picture")
        app.await("the picture saved", 30_000) { app.existsText(R.string.tactics_png_saved) }
        val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
            arrayOf("montaj-pro-tactic-%"),
            "${MediaStore.MediaColumns.DISPLAY_NAME} DESC",
        )?.use { if (it.moveToFirst()) android.content.ContentUris.withAppendedId(collection, it.getLong(0)) else null }
        checkNotNull(uri) { "No saved picture in the gallery" }
        val picture = checkNotNull(resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }) { "Unreadable picture" }
        app.save("photo-png", picture)
        // The photo is wider than high, and it is there under the drawings, not a black ground.
        assertTrue("The picture is ${picture.width}x${picture.height}", picture.width > picture.height)
        var lit = 0
        var all = 0
        for (y in 0 until picture.height step 8) {
            for (x in 0 until picture.width step 8) {
                val c = picture.getPixel(x, y)
                if (Color.red(c) + Color.green(c) + Color.blue(c) > 120) lit++
                all++
            }
        }
        assertTrue("Only $lit of $all samples show the photo", lit > all * 0.6)
    }
}
