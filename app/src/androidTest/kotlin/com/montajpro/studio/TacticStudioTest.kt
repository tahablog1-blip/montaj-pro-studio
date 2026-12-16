package com.montajpro.studio

import android.app.UiAutomation
import android.graphics.Color
import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.montajpro.core.model.Clip
import com.montajpro.core.model.Track
import com.montajpro.core.model.TrackType
import com.montajpro.core.tactics.RingStyle
import com.montajpro.core.tactics.TacticKind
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

/** The default drawing yellow, as a screen or a decoded video shows it. */
private fun Int.isYellow() = Color.red(this) > 170 && Color.green(this) > 140 && Color.blue(this) < 120

/**
 * The tactical studio used the way an analyst would: a match video is chosen from the home screen,
 * a ring, an arrow and a free zone are put on it by touch, the ring is made to move, the layers are
 * handled, and the exported file is looked at.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class TacticStudioTest {

    @get:Rule(order = 0)
    val device = DeviceSetup()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app by lazy { EditorRobot(compose) }
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    private lateinit var projectId: String

    @Test
    fun tacticStudio() {
        step("60-open") { open() }
        step("61-ring") { ring() }
        step("62-arrow-and-zone") { arrowAndZone() }
        step("63-movement") { movement() }
        step("64-layers") { layers() }
        step("65-landscape") { landscape() }
        step("66-editor") { editorAndBack() }
        step("67-export") { export() }
        step("68-verify-output") { verifyOutput() }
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

    private fun elements(): List<Pair<Track, Clip>> = app.load(projectId).tracks
        .filter { it.type == TrackType.TACTIC }
        .flatMap { track -> track.clips.map { track to it } }

    private fun element(kind: TacticKind): Clip = elements().map { it.second }.single { it.tactic?.kind == kind }

    /** Colours of the picture as it is on the screen, sampled over the part of it between the given heights. */
    private fun stageCount(from: Float, to: Float, wanted: (Int) -> Boolean): Int {
        val bounds = compose.onNodeWithTag("tactics-stage").fetchSemanticsNode().boundsInWindow
        val screen = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        var count = 0
        var y = bounds.top + bounds.height * from
        while (y < bounds.top + bounds.height * to) {
            var x = bounds.left + 2
            while (x < bounds.right - 2) {
                if (wanted(screen.getPixel(x.toInt(), y.toInt()))) count++
                x += 3
            }
            y += 3
        }
        return count
    }

    private fun tap(x: Float, y: Float) {
        compose.onNodeWithTag("tactics-touch").performTouchInput { click(Offset(width * x, height * y)) }
        compose.waitForIdle()
    }

    private fun drag(fromX: Float, fromY: Float, toX: Float, toY: Float) {
        compose.onNodeWithTag("tactics-touch").performTouchInput {
            swipe(Offset(width * fromX, height * fromY), Offset(width * toX, height * toY), 400)
        }
        compose.waitForIdle()
    }

    private fun press(tag: String) {
        app.awaitTag(tag)
        compose.onNodeWithTag(tag).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun choose(group: String, tool: String) {
        press("tactics-group-$group")
        press("tactics-tool-$tool")
        app.awaitTag("tactics-placing")
    }

    private fun open() {
        app.awaitTag("home-new")
        val before = app.projectIds()
        app.click("home-tactics")
        app.awaitTag("picker-tab-VIDEO")
        app.pick(TestMedia.A, TestMedia.B)
        app.awaitTag("tactics-studio")
        app.awaitTag("tactics-tools")
        projectId = (app.projectIds() - before).single()
        app.await("the video in the studio", 60_000) { stageCount(0.3f, 0.7f) { it.isRed() } > 500 }
        // The tool cards draw their pictures off the main thread.
        Thread.sleep(1_500)
        app.screenshot("tactics-tools-players")
        listOf("ARROWS", "LINES", "ZONES", "TEXT").forEach { group ->
            press("tactics-group-$group")
            Thread.sleep(1_000)
            app.screenshot("tactics-tools-${group.lowercase()}")
        }
        press("tactics-group-PLAYERS")
    }

    private fun ring() {
        choose("PLAYERS", "PLAYER_RING")
        app.screenshot("tactics-placing-ring")
        // A lens above the finger helps to aim, and the ring goes where the finger is lifted.
        compose.onNodeWithTag("tactics-touch").performTouchInput {
            down(Offset(width * 0.5f, height * 0.7f))
            moveTo(Offset(width * 0.5f, height * 0.75f))
        }
        app.awaitTag("tactics-loupe-picture", 60_000)
        compose.waitForIdle()
        Thread.sleep(700)
        app.screenshot("tactics-placing-lens")
        compose.onNodeWithTag("tactics-touch").performTouchInput { up() }
        compose.waitForIdle()
        app.awaitTag("tactics-properties")
        app.awaitSaved(projectId, "the ring") { elements().size == 1 }
        app.await("the ring on the picture") { stageCount(0.65f, 0.85f) { it.isYellow() } > 20 }
        app.screenshot("tactics-ring-shape")
        press("tactics-ring-${RingStyle.DOUBLE.name}")
        app.awaitSaved(projectId, "the double ring") { element(TacticKind.CIRCLE).tactic?.ring == RingStyle.DOUBLE }
        press("tactics-tab-MOTION")
        app.screenshot("tactics-ring-motion")
        press("tactics-tab-SHAPE")
        app.click("tactics-deselect")
        app.awaitTag("tactics-tools")
    }

    private fun arrowAndZone() {
        choose("ARROWS", "ARROW_PASS")
        drag(0.2f, 0.55f, 0.8f, 0.4f)
        app.awaitTag("tactics-properties")
        app.screenshot("tactics-arrow")
        app.click("tactics-deselect")

        choose("ZONES", "ZONE_FREE")
        tap(0.2f, 0.1f)
        tap(0.8f, 0.12f)
        tap(0.7f, 0.28f)
        tap(0.25f, 0.26f)
        app.screenshot("tactics-zone-points")
        press("tactics-points-done")
        app.awaitTag("tactics-properties")
        app.awaitSaved(projectId, "three elements") { elements().size == 3 }
        val zone = element(TacticKind.ZONE).tactic!!
        assertEquals("A point was lost", 4, zone.pointCount)
        val arrow = element(TacticKind.ARROW).tactic!!
        assertTrue("The arrow does not go the way it was drawn: ${arrow.points}", arrow.points[0] < arrow.points[2])
        app.screenshot("tactics-zone")
        app.click("tactics-deselect")
    }

    private fun movement() {
        // Touching the ring picks it.
        tap(0.5f, 0.75f)
        app.awaitTag("tactics-properties")
        press("tactics-tab-TIME")
        press("tactics-key-add")
        app.awaitSaved(projectId, "the first position") { element(TacticKind.CIRCLE).tactic?.keys?.size == 1 }
        app.screenshot("tactics-time-tab")
        // One second later the ring is dragged to where the player now is.
        repeat(30) { compose.onNodeWithTag("tactics-next-frame").performClick() }
        compose.waitForIdle()
        drag(0.5f, 0.75f, 0.72f, 0.78f)
        app.awaitSaved(projectId, "the second position") { element(TacticKind.CIRCLE).tactic?.keys?.size == 2 }
        val keys = element(TacticKind.CIRCLE).tactic!!.keys
        assertTrue("The ring did not move right: $keys", keys[1].points[0] > keys[0].points[0] + 0.1f)
        app.screenshot("tactics-ring-moved")
        app.click("tactics-deselect")

        compose.onNodeWithTag("tactics-play").performClick()
        Thread.sleep(700)
        app.screenshot("tactics-playing")
        // The film is six seconds long: it comes to its end by itself.
        Thread.sleep(7_000)
    }

    private fun layers() {
        app.click("tactics-list")
        app.awaitTag("tactics-elements")
        app.await("three rows") { compose.onAllNodesWithTag("tactics-element").fetchSemanticsNodes().size == 3 }
        app.screenshot("tactics-element-list")
        // The first row is the element drawn on top: the zone, added last.
        compose.onAllNodesWithTag("tactics-element-eye").onFirst().performClick()
        app.awaitSaved(projectId, "the hidden layer") { elements().count { it.first.muted } == 1 }
        compose.onAllNodesWithTag("tactics-element-eye").onFirst().performClick()
        app.awaitSaved(projectId, "the layer shown again") { elements().none { it.first.muted } }
        compose.onAllNodesWithTag("tactics-element-delete").onFirst().performClick()
        app.awaitSaved(projectId, "the deletion") { elements().size == 2 }
        app.click("tactics-undo")
        app.awaitSaved(projectId, "the undo") { elements().size == 3 }
        app.click("tactics-list-close")
        app.awaitTag("tactics-tools")
    }

    private fun landscape() {
        val automation = instrumentation.uiAutomation
        // Stopped inside the first, red clip: the picture has to survive turning the phone.
        compose.onNodeWithTag("tactics-seek").performTouchInput { click(Offset(width * 0.2f, height / 2f)) }
        app.await("the first clip") { pictureIsRed() }
        try {
            automation.setRotation(UiAutomation.ROTATION_FREEZE_90)
            Thread.sleep(2_500)
            compose.waitForIdle()
            app.awaitTag("tactics-tools")
            app.await("the picture after turning") { pictureIsRed() }
            app.screenshot("tactics-landscape-tools")
            app.click("tactics-list")
            // A row is chosen by its name; its middle holds the buttons.
            compose.onAllNodesWithTag("tactics-element").onFirst()
                .performTouchInput { click(Offset(width / 2f, height * 0.2f)) }
            app.awaitTag("tactics-properties")
            Thread.sleep(1_000)
            app.screenshot("tactics-landscape-properties")
            app.click("tactics-deselect")
        } finally {
            automation.setRotation(UiAutomation.ROTATION_FREEZE_0)
            Thread.sleep(2_500)
            automation.setRotation(UiAutomation.ROTATION_UNFREEZE)
        }
        compose.waitForIdle()
        app.await("the picture after turning back") { pictureIsRed() }
    }

    /** Whether the video can be seen near the left edge of the stage, clear of what is drawn on it. */
    private fun pictureIsRed(): Boolean {
        val stage = compose.onNodeWithTag("tactics-stage").fetchSemanticsNode().boundsInWindow
        val screen = instrumentation.uiAutomation.takeScreenshot() ?: return false
        val x = (stage.left + stage.width * 0.06f).toInt().coerceIn(0, screen.width - 1)
        val y = (stage.top + stage.height * 0.5f).toInt().coerceIn(0, screen.height - 1)
        return screen.getPixel(x, y).isRed()
    }

    private fun editorAndBack() {
        // Opened from the home screen, leaving the studio goes on to the editor.
        app.click("tactics-back")
        app.awaitTag("timeline")
        app.await("the analysis lanes") { compose.onAllNodesWithTag("lane-TACTIC").fetchSemanticsNodes().size >= 1 }
        // The editor's own picture comes up with the drawing's video under it.
        app.awaitFilledPreview("after leaving the studio", 60_000)
        app.screenshot("tactics-in-editor")
        app.tool("tactics")
        app.awaitTag("tactics-tools")
        app.click("tactics-list")
        app.await("the same three") { compose.onAllNodesWithTag("tactics-element").fetchSemanticsNodes().size == 3 }
        app.click("tactics-list-close")
        // A change here must still be there after going back to the editor and its own autosave.
        choose("TEXT", "LABEL")
        tap(0.5f, 0.9f)
        app.awaitSaved(projectId, "the words") { elements().size == 4 }
        app.back()
        app.awaitTag("tactics-tools")
        app.back()
        app.awaitTag("timeline")
        Thread.sleep(12_000)
        assertEquals("The editor wrote over the studio's work", 4, elements().size)
        // Everything done in the studio is one step to take back in the editor, and to bring again.
        app.click("editor-undo")
        app.awaitSaved(projectId, "the undo in the editor") { elements().size == 3 }
        app.click("editor-redo")
        app.awaitSaved(projectId, "the redo in the editor") { elements().size == 4 }
        app.tool("tactics")
        app.awaitTag("tactics-tools")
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
        val during = video.frame(2.0)
        app.save("tactics-frame-2000ms", during)
        var yellow = 0
        var drawn = 0
        for (y in 0 until during.height step 2) {
            for (x in 0 until during.width step 2) {
                val pixel = during.getPixel(x, y)
                if (!pixel.isRed()) drawn++
                // The ring moved right and lies in the lower part of the picture.
                if (y > during.height * 0.68f && y < during.height * 0.85f && x > during.width / 2 && pixel.isYellow()) {
                    yellow++
                }
            }
        }
        assertTrue("The moved ring is not in the exported file: $yellow", yellow > 20)
        assertTrue("Too little of the drawing is in the exported file: $drawn", drawn > 300)
        // The see-through zone has to come out as light as it was drawn, not darkened a second time.
        val zone = during.getPixel(during.width / 2, (during.height * 0.18f).toInt())
        val seen = "${Color.red(zone)}, ${Color.green(zone)}, ${Color.blue(zone)}"
        assertTrue("The zone is darker than the studio showed it: $seen", Color.red(zone) > 232)
        assertTrue("The zone is not in the exported file: $seen", Color.green(zone) + Color.blue(zone) > 12)
        // The elements lasted four seconds; after them the second clip is plain green.
        val after = video.frame(5.0)
        app.save("tactics-frame-5000ms", after)
        var left = 0
        for (y in 0 until after.height step 2) {
            for (x in 0 until after.width step 2) if (!after.getPixel(x, y).isGreen()) left++
        }
        assertTrue("The drawing outlived its time: $left", left < 100)
    }
}
