package com.montajpro.studio

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.montajpro.core.model.TransitionKind
import com.montajpro.studio.support.DeviceSetup
import com.montajpro.studio.support.EditorRobot
import com.montajpro.studio.support.ExportedVideo
import com.montajpro.studio.support.TestMedia
import com.montajpro.studio.support.isGreen
import com.montajpro.studio.support.isRed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private fun isYellow(pixel: Int): Boolean =
    Color.red(pixel) > 170 && Color.green(pixel) > 150 && Color.blue(pixel) < 110

private fun hex(pixel: Int): String = Integer.toHexString(pixel)

private fun Bitmap.at(x: Float, y: Float): Int = getPixel((width * x).toInt(), (height * y).toInt())

/**
 * A film, a photograph and another film (red, yellow, green) with a mixing change at each cut,
 * chosen from the buttons on the timeline and then looked for in the exported file: in the middle
 * of a change both clips must be in the same frame.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class MixTransitionTest {

    @get:Rule(order = 0)
    val device = DeviceSetup()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app by lazy { EditorRobot(compose) }
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private lateinit var projectId: String

    @Test
    fun mixingTransitions() {
        step("30-mix-start") { createProject() }
        step("31-mix-push") { chooseAtCut(1, TransitionKind.MIX_PUSH_LEFT) }
        step("32-mix-preview") { lookInsidePreview() }
        step("33-mix-dissolve") { chooseAtCut(2, TransitionKind.MIX_DISSOLVE) }
        step("34-mix-export") { export() }
        step("35-mix-verify") { verifyOutput() }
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

    private fun createProject() {
        app.awaitTag("home-new")
        val before = app.projectIds()
        app.click("home-new")
        app.awaitTag("picker-tab-VIDEO")
        // The order of choosing is the order on the timeline: film, photograph, film.
        app.click("media-${TestMedia.A.file}")
        app.await("the first film to be selected") { app.isSelected("media-${TestMedia.A.file}") }
        app.click("picker-tab-IMAGE")
        app.click("media-${TestMedia.PHOTO.file}")
        app.await("the photograph to be selected") { app.isSelected("media-${TestMedia.PHOTO.file}") }
        app.click("picker-tab-VIDEO")
        app.click("media-${TestMedia.B.file}")
        app.await("the second film to be selected") { app.isSelected("media-${TestMedia.B.file}") }
        app.click("picker-confirm")
        app.awaitTag("timeline")
        projectId = (app.projectIds() - before).single()
        app.zoomOut(2)
        app.await("three clips") { app.clips("VIDEO").size == 3 }
        app.awaitPreview()
        app.screenshot("mix-timeline-before")
    }

    private fun starts(): List<Long> = app.load(projectId).mainTrack.clips.map { it.startUs }

    private fun chooseAtCut(cut: Int, kind: TransitionKind) {
        app.tool("deselect", ifPresent = true)
        app.goToStart()
        app.click("cut-$cut")
        app.awaitTag("transition-grid")
        compose.onNodeWithTag("transition-grid").performScrollToNode(hasTestTag("transition-${kind.name}"))
        app.screenshot("mix-picker-$cut")
        app.click("transition-${kind.name}")
        app.await("the change to be marked") { app.isSelected("transition-${kind.name}") }
        app.awaitSaved(projectId, "the change") { it.mainTrack.clips[cut].transition.kind == kind }
        // Choosing it plays it once, from before the cut to after it.
        val end = starts()[cut] / 1_000 + 900
        app.await("the change to be played", 60_000) { app.playheadMs() >= end }
        app.click("panel-close")
    }

    /**
     * Looks at the preview inside the change: first by stepping there from the clip before, then
     * while it plays. What it showed is logged and kept as pictures to look at; the exported file is
     * what is asserted.
     */
    private fun lookInsidePreview() {
        val cut = starts()[1] / 1_000
        fun stepTo(ms: Long) {
            val frames = ((ms - app.playheadMs()) * 30 / 1_000).toInt()
            app.stepFrames(kotlin.math.abs(frames).coerceAtMost(150), forward = frames > 0)
            Thread.sleep(2_000)
        }
        fun look(what: String) {
            val left = app.previewPixel(0.2f, 0.3f)
            val right = app.previewPixel(0.8f, 0.3f)
            Log.i("Acceptance", "Preview $what at ${app.playheadMs()} ms: left ${hex(left)}, right ${hex(right)}")
            app.screenshot("mix-preview-$what")
        }
        stepTo(cut + 300)
        look("stepped-back")
        stepTo(cut - 100)
        look("before-cut")
        stepTo(cut + 300)
        look("stepped-forward")

        stepTo(cut - 900)
        compose.onNodeWithTag("editor-play").performClick()
        val seen = mutableListOf<String>()
        var both = false
        val deadline = System.currentTimeMillis() + 20_000
        while (app.playheadMs() < cut + 900 && System.currentTimeMillis() < deadline) {
            compose.mainClock.advanceTimeBy(30)
            val left = app.previewPixel(0.2f, 0.3f)
            val right = app.previewPixel(0.8f, 0.3f)
            seen += "${app.playheadMs()}:${hex(left)}/${hex(right)}"
            if (!both && left.isRed() && isYellow(right)) {
                both = true
                app.screenshot("mix-preview-playing")
            }
        }
        compose.onNodeWithTag("editor-play").performClick()
        Log.i("Acceptance", "Preview playing showed both: $both. Seen ${seen.joinToString(" ")}")
    }

    private fun export() {
        app.tool("deselect", ifPresent = true)
        app.screenshot("mix-timeline-after")
        app.click("editor-export")
        app.awaitTag("export-start")
        val small = hasText("480p", substring = true) and hasAnyAncestor(hasTestTag("export-resolution"))
        compose.onNode(small).performScrollTo().performClick()
        val chosen: SemanticsMatcher = small and isSelected()
        app.await("480p to be chosen") { compose.onAllNodes(chosen).fetchSemanticsNodes().isNotEmpty() }
        app.click("export-start")
        app.await("the export to finish", 360_000) {
            app.exists("export-done") || app.exists("export-error")
        }
        assertTrue("The export reported an error (see screenshot)", app.exists("export-done"))
    }

    private fun verifyOutput() {
        val video = checkNotNull(ExportedVideo.newest(context)) { "Nothing in Movies/MontajPro" }
        val (_, photo, last) = starts().map { it / 1_000_000.0 }
        fun frame(name: String, seconds: Double): Pair<Int, Int> {
            val picture = video.frame(seconds)
            app.save("mix-frame-$name", picture)
            val left = picture.at(0.2f, 0.3f)
            val right = picture.at(0.8f, 0.3f)
            Log.i("Acceptance", "Frame $name at $seconds s: left ${hex(left)}, right ${hex(right)}")
            return left to right
        }
        assertEquals("three clips", 3, starts().size)

        val before = frame("1-before", photo - 0.2)
        assertTrue("Not the first film: ${hex(before.first)}", before.first.isRed() && before.second.isRed())

        // Half way through a push the old picture fills the left half and the new one the right.
        val pushing = frame("2-push", photo + 0.3)
        assertTrue("The old film is not on the left: ${hex(pushing.first)}", pushing.first.isRed())
        assertTrue("The photograph is not on the right: ${hex(pushing.second)}", isYellow(pushing.second))

        val still = frame("3-photo", photo + 1.2)
        assertTrue("Not the photograph: ${hex(still.first)}", isYellow(still.first) && isYellow(still.second))

        // Half way through a dissolve from yellow to green, the red of the yellow is half gone.
        val (dissolving, _) = frame("4-dissolve", last + 0.3)
        assertTrue(
            "Not a blend of the two: ${hex(dissolving)}",
            Color.red(dissolving) in 60..200 && Color.green(dissolving) > 150 && Color.blue(dissolving) < 90,
        )

        val after = frame("5-after", last + 1.2)
        assertTrue("Not the second film: ${hex(after.first)}", after.first.isGreen() && after.second.isGreen())
    }
}
