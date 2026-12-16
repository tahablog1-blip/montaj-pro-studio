package com.montajpro.studio

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.montajpro.core.model.Clip
import com.montajpro.core.model.TrackType
import com.montajpro.core.tactics.TacticGeometry
import com.montajpro.core.tactics.TacticKind
import com.montajpro.studio.support.DeviceSetup
import com.montajpro.studio.support.EditorRobot
import com.montajpro.studio.support.ExportedVideo
import com.montajpro.studio.support.TestMedia
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Where the woman who is followed stands in the first picture, as parts of the frame. */
private const val HER_X = 0.482f
private const val HER_Y = 0.868f

/** Grass with nobody on it. */
private const val EMPTY_X = 0.2f
private const val LENS_SETTLE_MS = 700L
private const val EMPTY_Y = 0.72f

/** Her feet at some moments, as found on a computer with the same model and tracker. */
private val HER_FEET = listOf(
    Triple(0L, 0.485f, 0.99f),
    Triple(1_900_000L, 0.497f, 0.955f),
    Triple(3_400_000L, 0.473f, 0.91f),
)

private fun Int.isRingYellow() = Color.red(this) > 170 && Color.green(this) > 140 && Color.blue(this) < 120

private fun Int.isGrass() = Color.green(this) in 50..140 && Color.green(this) > Color.red(this) &&
    Color.green(this) - Color.blue(this) > 30

/** A part of a picture, in parts of its width and height. */
private data class Part(val left: Float, val top: Float, val right: Float, val bottom: Float)

/**
 * Following a player the way an analyst would: a clip of people walking is opened in the tactical
 * studio, one of them is touched, and the ring that results is expected to go where she goes, in
 * the project, on the screen and in the exported file. The clip is four seconds of the pedestrian
 * sample that comes with OpenCV.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class PlayerTrackingTest {

    @get:Rule(order = 0)
    val device = DeviceSetup()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app by lazy { EditorRobot(compose) }
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    private lateinit var projectId: String

    @Test
    fun playerTracking() {
        step("80-open") { open() }
        step("80b-auto") { autoPanel() }
        step("80c-coach") { coachPanel() }
        step("81-nobody") { nobody() }
        step("82-follow") { follow() }
        step("83-undo") { undoAndRedo() }
        step("84-on-screen") { onScreen() }
        step("85-export") { export() }
        step("86-verify-output") { verifyOutput() }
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

    private fun tap(x: Float, y: Float) {
        compose.onNodeWithTag("tactics-touch").performTouchInput { click(Offset(width * x, height * y)) }
        compose.waitForIdle()
    }

    /** How many pixels of [part] of the picture on screen are [wanted]. */
    private fun stageCount(part: Part, wanted: (Int) -> Boolean): Int {
        val stage = compose.onNodeWithTag("tactics-stage").fetchSemanticsNode().boundsInWindow
        val screen = instrumentation.uiAutomation.takeScreenshot() ?: return 0
        var count = 0
        var y = stage.top + stage.height * part.top
        while (y < stage.top + stage.height * part.bottom - 1) {
            var x = stage.left + stage.width * part.left
            while (x < stage.left + stage.width * part.right - 1) {
                if (wanted(screen.getPixel(x.toInt(), y.toInt()))) count++
                x += 2
            }
            y += 2
        }
        return count
    }

    private fun open() {
        TestMedia.WALK.ensureImported()
        app.awaitTag("home-new")
        val before = app.projectIds()
        app.click("home-tactics")
        app.awaitTag("picker-tab-VIDEO")
        app.awaitTag("picker-grid")
        compose.onNodeWithTag("picker-grid").performScrollToNode(hasTestTag("media-${TestMedia.WALK.file}"))
        app.pick(TestMedia.WALK)
        app.awaitTag("tactics-studio")
        app.awaitTag("tactics-tools")
        projectId = (app.projectIds() - before).single()
        app.await("the video in the studio", 60_000) { stageCount(Part(0.1f, 0.6f, 0.4f, 0.9f)) { it.isGrass() } > 500 }
    }

    /** The ready-made analysis offers its plays and waits for a touch on the side to analyse. */
    private fun autoPanel() {
        compose.onNodeWithTag("tactics-auto-card").performScrollTo().performClick()
        app.awaitTag("tactics-follow")
        app.awaitTag("tactics-auto-FULL")
        compose.onNodeWithTag("tactics-auto-PRESS").performScrollTo().performClick()
        compose.waitForIdle()
        // The way the players will be marked can be chosen before the touch.
        compose.onNodeWithTag("tactics-mark-SPOTLIGHT").performScrollTo().performClick()
        compose.waitForIdle()
        app.screenshot("auto-pick")
        compose.onNodeWithTag("tactics-follow-cancel").performScrollTo().performClick()
        app.awaitTag("tactics-tools")
        assertEquals("Something was added before a touch", 0, elements().size)
    }

    /** The AI reading opens, shows what it would send, and cannot run before a key is saved. */
    private fun coachPanel() {
        compose.onNodeWithTag("coach-card").performScrollTo().performClick()
        app.awaitTag("coach-notice")
        app.awaitTag("coach-key")
        compose.onNodeWithTag("coach-provider-GROQ").performScrollTo().performClick()
        compose.onNodeWithTag("coach-notice").assertExists()
        compose.onNodeWithTag("coach-provider-CLAUDE").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("coach-run").performScrollTo().assertIsNotEnabled()
        app.screenshot("coach-panel")
        compose.onNodeWithTag("coach-close").performClick()
        app.awaitTag("tactics-tools")
        assertEquals("Something was added by the AI panel", 0, elements().size)
    }

    private fun nobody() {
        compose.onNodeWithTag("tactics-follow-new").performScrollTo().performClick()
        app.awaitTag("tactics-follow")
        app.screenshot("track-pick")
        // While the finger is down a lens shows the picture under it, and the choice is made on lifting.
        compose.onNodeWithTag("tactics-touch").performTouchInput {
            down(Offset(width * EMPTY_X, height * EMPTY_Y))
            moveBy(Offset(6f, 0f))
        }
        app.awaitTag("tactics-loupe")
        // It shows the frame read from the video itself, whatever the screen lets be copied.
        app.awaitTag("tactics-loupe-picture", 120_000)
        // The lens is in the tree before it reaches the screen: let it be drawn before the picture.
        compose.waitForIdle()
        Thread.sleep(LENS_SETTLE_MS)
        app.screenshot("track-lens")
        app.save("track-lens-node", compose.onNodeWithTag("tactics-loupe").captureToImage().asAndroidBitmap())
        compose.onNodeWithTag("tactics-touch").performTouchInput { up() }
        compose.waitForIdle()
        // It says that nobody is there, and goes on waiting for a better touch.
        app.awaitTag("tactics-follow-note", 180_000)
        app.screenshot("track-nobody")
        assertTrue("It stopped waiting for a touch", app.exists("tactics-follow"))
        assertEquals("Something was added for nobody", 0, elements().size)
    }

    private fun follow() {
        tap(HER_X, HER_Y)
        // A phone takes some seconds; an emulator, which has no fast processor to run on, longer.
        app.await("following to finish", 420_000) { !app.exists("tactics-follow") }
        app.awaitTag("tactics-follow-note")
        app.screenshot("track-done")
        app.awaitTag("tactics-properties")
        app.awaitSaved(projectId, "the ring that follows") { elements().size == 1 }
        val ring = elements().single()
        val spec = checkNotNull(ring.tactic)
        Log.i("Acceptance", "Followed: start=${ring.startUs} length=${ring.durationUs} keys=${spec.keys}")
        assertEquals(TacticKind.CIRCLE, spec.kind)
        assertEquals("The ring does not begin where she was touched", 0L, ring.startUs)
        assertTrue("Followed for only ${ring.durationUs} us", ring.durationUs > 3_500_000)
        assertTrue("Too few positions: ${spec.keys.size}", spec.keys.size > 5)
        for ((atUs, x, y) in HER_FEET) {
            val at = TacticGeometry.pointsAt(spec, atUs)
            assertTrue(
                "At $atUs us the ring is at ${at[0]}, ${at[1]} and she is at $x, $y",
                abs(at[0] - x) < 0.04f && abs(at[1] - y) < 0.03f,
            )
        }
    }

    private fun undoAndRedo() {
        app.click("tactics-undo")
        app.awaitSaved(projectId, "the undo") { elements().isEmpty() }
        app.click("tactics-redo")
        app.awaitSaved(projectId, "the redo") { elements().size == 1 }
    }

    private fun onScreen() {
        // Halfway through the film, where her feet are a little way up from the bottom edge.
        compose.onNodeWithTag("tactics-seek").performTouchInput { click(Offset(width * 0.5f, height / 2f)) }
        compose.waitForIdle()
        app.await("the ring at her feet") { stageCount(Part(0.38f, 0.85f, 0.6f, 1f)) { it.isRingYellow() } > 40 }
        Thread.sleep(1_000)
    }

    private fun export() {
        app.click("tactics-export")
        app.awaitTag("export-start")
        val small = hasText("480p", substring = true) and hasAnyAncestor(hasTestTag("export-resolution"))
        compose.onNode(small).performScrollTo().performClick()
        val chosen = small and isSelected()
        app.await("480p to be chosen") { compose.onAllNodes(chosen).fetchSemanticsNodes().isNotEmpty() }
        app.click("export-start")
        app.await("the export to finish", 480_000) {
            app.exists("export-done") || app.exists("export-error")
        }
        assertTrue("The export reported an error (see screenshot)", app.exists("export-done"))
    }

    private fun verifyOutput() {
        val video = checkNotNull(ExportedVideo.newest(instrumentation.targetContext)) { "Nothing in Movies/MontajPro" }
        val spec = checkNotNull(elements().single().tactic)
        // Not earlier: her feet start at the very edge, where half the ring is outside the picture.
        val early = video.frame(2.0)
        val late = video.frame(3.5)
        app.save("track-frame-2000ms", early)
        app.save("track-frame-3500ms", late)
        val first = ringIn(early, TacticGeometry.pointsAt(spec, 2_000_000))
        val second = ringIn(late, TacticGeometry.pointsAt(spec, 3_500_000))
        // She walks away from the camera, so her feet and the ring go up the picture.
        assertTrue("The ring in the file did not move with her: $first then $second", second < first - 0.025f)
    }

    /** The height of the ring found in the file around [feet], which must be where the project has it. */
    private fun ringIn(frame: Bitmap, feet: List<Float>): Float {
        val (x, y) = feet
        var count = 0
        var sumX = 0L
        var sumY = 0L
        for (row in ((y - 0.07f) * frame.height).toInt().coerceAtLeast(0) until
            ((y + 0.07f) * frame.height).toInt().coerceAtMost(frame.height)) {
            for (column in ((x - 0.09f) * frame.width).toInt() until ((x + 0.09f) * frame.width).toInt()) {
                if (frame.getPixel(column, row).isRingYellow()) {
                    count++
                    sumX += column
                    sumY += row
                }
            }
        }
        assertTrue("No ring in the exported file around $x, $y: $count yellow pixels", count > 100)
        val seenX = sumX.toFloat() / count / frame.width
        val seenY = sumY.toFloat() / count / frame.height
        assertTrue("The ring is at $seenX, $seenY in the file and at $x, $y in the project",
            abs(seenX - x) < 0.03f && abs(seenY - y) < 0.035f)
        return seenY
    }
}
