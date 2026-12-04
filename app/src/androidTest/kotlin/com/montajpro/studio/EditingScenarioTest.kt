package com.montajpro.studio

import android.media.MediaPlayer
import android.util.Log
import android.view.View
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType
import com.montajpro.studio.support.DeviceSetup
import com.montajpro.studio.support.EditorRobot
import com.montajpro.studio.support.ExportedVideo
import com.montajpro.studio.support.TestMedia
import com.montajpro.studio.support.captionPixels
import com.montajpro.studio.support.isBlue
import com.montajpro.studio.support.isGreen
import com.montajpro.studio.support.isRed
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val CAPTION = "مرحباً بكم في مونتاج برو"
const val EXPECTED_FILE = "expected-project.json"

/**
 * The Phase 1 acceptance journey, in order, on the real app. Each step is logged under the tag
 * "Acceptance". Step 13 (reopening after the app was closed) is [ReopenTest], in a new process.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class EditingScenarioTest {

    @get:Rule(order = 0)
    val device = DeviceSetup()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app by lazy { EditorRobot(compose) }
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private lateinit var projectId: String

    @Test
    fun phaseOneJourney() {
        step("01-create-project") { createProject() }
        step("02-import-three-videos") { importThreeVideos() }
        step("03-reorder") { reorder() }
        step("04-trim") { trim() }
        step("05-split-and-delete") { splitAndDelete() }
        step("06-arabic-text") { addArabicText() }
        step("07-music") { addMusic() }
        step("08-playhead-and-preview") { movePlayheadAndPlay() }
        step("09-undo-redo") { undoRedo() }
        step("10-export") { export() }
        step("11-play-output") { playOutput() }
        step("12-verify-output") { verifyOutput() }
        step("12b-save-and-leave") { leaveAndRecord() }
    }

    private fun step(name: String, body: () -> Unit) {
        try {
            body()
        } catch (e: Throwable) {
            Log.e("Acceptance", "FAIL $name", e)
            app.screenshot("failed-$name")
            throw AssertionError("Acceptance step $name failed: ${e.message}", e)
        }
        app.screenshot("step-$name")
        Log.i("Acceptance", "PASS $name")
    }

    private fun createProject() {
        app.awaitTag("home-new")
        // The journey is meant to be walked in Arabic; never pass it silently in another language.
        val configuration = compose.activity.resources.configuration
        assertEquals("ar", configuration.locales[0].language)
        assertEquals(View.LAYOUT_DIRECTION_RTL, configuration.layoutDirection)
        app.screenshot("home-empty")
        app.click("home-new")
        app.awaitTag("picker-tab-VIDEO")
    }

    private fun importThreeVideos() {
        val before = app.projectIds()
        app.screenshot("picker")
        app.pick(TestMedia.A, TestMedia.B, TestMedia.C)
        app.awaitTag("timeline")
        projectId = (app.projectIds() - before).single()
        app.zoomOut(2)
        app.await("three clips") { app.clips("VIDEO").size == 3 }
        assertEquals(listOf(TestMedia.A.file, TestMedia.B.file, TestMedia.C.file), app.videoNames())
        app.clips("VIDEO").forEach { assertTrue("Unexpected length $it", it.seconds in 2.9..3.1) }
        app.awaitPreview()
    }

    private fun reorder() {
        app.click("clip-VIDEO-2")
        app.tool("earlier")
        val order = listOf(TestMedia.A.file, TestMedia.C.file, TestMedia.B.file)
        app.await("the order a, c, b") { app.videoNames() == order }
    }

    private fun trim() {
        app.goToEnd()
        app.click("clip-VIDEO-2")
        app.stepFrames(30, forward = false)
        app.tool("trim-end")
        app.await("the last clip to be one second shorter") { app.clips("VIDEO")[2].seconds in 1.8..2.1 }
    }

    private fun splitAndDelete() {
        app.tool("deselect")
        app.goToStart()
        app.stepFrames(30)
        app.tool("split")
        app.await("four clips") { app.clips("VIDEO").size == 4 }
        assertEquals(1.0, app.clips("VIDEO")[0].seconds, 0.001)
        // The split leaves the second half selected.
        app.tool("delete")
        app.await("three clips") { app.clips("VIDEO").size == 3 }
        assertEquals(listOf(TestMedia.A.file, TestMedia.C.file, TestMedia.B.file), app.videoNames())
        assertEquals(1.0, app.clips("VIDEO")[0].seconds, 0.001)
    }

    private fun addArabicText() {
        app.goToStart()
        app.tool("text")
        app.awaitTag("text-input")
        compose.onNodeWithTag("text-input").performTextInput(CAPTION)
        // As a person would: the button is pressed once the keyboard is there. Pressing it earlier
        // lets a slow device open the keyboard after it was asked to close.
        app.await("the keyboard to open") { app.keyboardVisible() }
        compose.onNodeWithTag("text-add").performScrollTo().performClick()
        app.await("the keyboard to close") { !app.keyboardVisible() }
        app.awaitFilledPreview("after the keyboard closed")
        // The panel stays on the new caption, in the timeline's place, until it is closed.
        app.screenshot("caption-added")
        app.click("panel-close")
        app.await("the caption on the timeline") { app.clips("TEXT").size == 1 }
        assertEquals(CAPTION, app.clips("TEXT").single().name)
    }

    private fun addMusic() {
        app.tool("deselect")
        app.goToStart()
        app.tool("music")
        app.awaitTag("media-${TestMedia.MUSIC.file}")
        app.pick(TestMedia.MUSIC)
        app.await("the music on the timeline") { app.clips("MUSIC").size == 1 }
        assertTrue(app.clips("MUSIC").single().seconds in 11.8..12.2)
        app.awaitFilledPreview("after the media picker closed")
    }

    private fun movePlayheadAndPlay() {
        app.tool("deselect")
        app.goToStart()
        // Dragging the ruler moves the content under the fixed playhead.
        compose.onNodeWithTag("timeline").performTouchInput {
            swipe(Offset(width * 0.85f, 16f), Offset(width * 0.45f, 16f), durationMillis = 600)
        }
        app.await("the playhead to follow the drag") { app.playheadMs() > 500 }

        app.goToStart()
        app.stepFrames(15)
        assertEquals(500L, app.playheadMs())
        // The preview must show the real first clip (solid red), not a placeholder.
        app.await("the preview to show the first clip", 30_000) { app.previewPixel(0.2f, 0.2f).isRed() }

        app.click("editor-play")
        app.await("playback to advance", 60_000) { app.playheadMs() >= 1_500 }
        app.click("editor-play")
    }

    private fun undoRedo() {
        app.click("editor-undo") // music
        app.await("music removed") { app.clips("MUSIC").isEmpty() }
        app.click("editor-undo") // caption
        app.await("caption removed") { app.clips("TEXT").isEmpty() }
        app.click("editor-undo") // delete
        app.goToStart()
        app.await("the deleted part back") { app.clips("VIDEO").size == 4 }

        app.click("editor-redo")
        app.await("delete redone") { app.clips("VIDEO").size == 3 }
        app.click("editor-redo")
        app.await("caption redone") { app.clips("TEXT").size == 1 }
        app.click("editor-redo")
        app.await("music redone") { app.clips("MUSIC").size == 1 }

        // Proves the autosave on its own, while the editor stays open.
        app.awaitSaved(projectId, "the finished timeline") { it.isFinishedEdit() }
    }

    private fun Project.isFinishedEdit(): Boolean =
        mainTrack.clips.map { it.media?.name } == listOf(TestMedia.A.file, TestMedia.C.file, TestMedia.B.file) &&
            tracks.filter { it.type == TrackType.TEXT }.flatMap { it.clips }.map { it.text } == listOf(CAPTION) &&
            tracks.filter { it.type == TrackType.MUSIC }.flatMap { it.clips }.size == 1

    private fun export() {
        app.click("editor-export")
        app.awaitTag("export-start")
        val small = hasText("480p", substring = true) and hasAnyAncestor(hasTestTag("export-resolution"))
        compose.onNode(small).performScrollTo().performClick()
        // The choice is stored before it counts: export only once the screen shows it.
        val chosen = small and isSelected()
        app.await("480p to be chosen") { compose.onAllNodes(chosen).fetchSemanticsNodes().isNotEmpty() }
        app.screenshot("export-options")
        app.click("export-start")
        app.await("the export to finish", 360_000) {
            app.exists("export-done") || app.exists("export-error")
        }
        assertTrue("The export reported an error (see screenshot)", app.exists("export-done"))
    }

    private fun playOutput() {
        val video = checkNotNull(ExportedVideo.newest(context)) { "Nothing in Movies/MontajPro" }
        val finished = CountDownLatch(1)
        val player = MediaPlayer()
        try {
            player.setDataSource(context, video.uri)
            player.setOnCompletionListener { finished.countDown() }
            player.prepare()
            player.start()
            Thread.sleep(2_000)
            assertTrue("Playback did not advance", player.currentPosition > 500)
            assertTrue("Playback did not reach the end", finished.await(40, TimeUnit.SECONDS))
        } finally {
            player.release()
        }
    }

    private fun verifyOutput() {
        val video = checkNotNull(ExportedVideo.newest(context))
        val project = app.load(projectId)
        val info = video.info()
        Log.i("Acceptance", "Output: $info, project ${project.durationUs / 1000} ms")

        assertEquals("video/avc", info.videoMime)
        assertEquals("audio/mp4a-latm", info.audioMime)
        assertEquals(480, info.width)
        assertTrue("Height ${info.height}", info.height in 852..856)
        assertEquals((project.durationUs / 1000).toDouble(), info.durationMs.toDouble(), 200.0)

        val caption = project.tracks.single { it.type == TrackType.TEXT }.clips.single()
        val captionFrom = caption.startUs / 1e6
        val captionTo = caption.endUs / 1e6

        // Picture and its timing: each clip's own colour just inside both of its edges.
        for (clip in project.mainTrack.clips) {
            val name = clip.media?.name
            val from = clip.startUs / 1e6
            val to = clip.endUs / 1e6
            for (second in listOf(from + 0.2, (from + to) / 2, to - 0.2)) {
                val frame = video.frame(second)
                app.save("frame-${(second * 1000).toLong()}ms", frame)
                val corner = frame.getPixel(frame.width / 10, frame.height / 10)
                val matches = when (name) {
                    TestMedia.A.file -> corner.isRed()
                    TestMedia.B.file -> corner.isGreen()
                    else -> corner.isBlue()
                }
                assertTrue("At ${second}s expected $name, got #${Integer.toHexString(corner)}", matches)

                if (second > captionFrom + 0.1 && second < captionTo - 0.1) {
                    assertTrue("No caption at ${second}s", frame.captionPixels() > 40)
                } else if (second > captionTo + 0.1) {
                    assertTrue("Caption still visible at ${second}s", frame.captionPixels() < 5)
                }
            }
        }

        // Sound: each clip's tone in its own time, and the music underneath all of it.
        val sound = video.sound()
        assertEquals(project.durationUs / 1e6, sound.seconds, 0.25)
        val tones = mapOf(TestMedia.A.file to 440, TestMedia.B.file to 660, TestMedia.C.file to 880)
        for (clip in project.mainTrack.clips) {
            val middle = (clip.startUs + clip.endUs) / 2e6
            val own = tones.getValue(clip.media!!.name)
            val levels = (tones.values + 220).associateWith { sound.level(it, middle - 0.3, middle + 0.3) }
            Log.i("Acceptance", "Levels at ${middle}s: $levels")
            assertTrue("Clip sound missing at ${middle}s: $levels", levels.getValue(own) > 0.03)
            assertTrue("Music missing at ${middle}s: $levels", levels.getValue(220) > 0.03)
            tones.values.filter { it != own }.forEach { other ->
                assertTrue("Wrong clip audible at ${middle}s: $levels", levels.getValue(other) < levels.getValue(own) / 4)
            }
        }
    }

    private fun leaveAndRecord() {
        app.back() // from the export result to the editor
        app.awaitTag("editor-export")
        app.back() // to the home screen
        app.awaitTag("project-row")
        val project = app.awaitSaved(projectId, "the final project") { it.isFinishedEdit() }
        assertNotNull(project)
        File(context.filesDir, EXPECTED_FILE).writeText(ProjectCodec.encode(project.copy(updatedAtMs = 0)))
    }
}
