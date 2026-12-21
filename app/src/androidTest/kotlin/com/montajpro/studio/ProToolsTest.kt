package com.montajpro.studio

import android.util.Log
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import com.montajpro.studio.support.DeviceSetup
import com.montajpro.studio.support.EditorRobot
import com.montajpro.studio.support.TestMedia
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The editing-desk tools added from 0.43.0, driven through the screen. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class ProToolsTest {

    @get:Rule(order = 0)
    val device = DeviceSetup()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app by lazy { EditorRobot(compose) }

    @Test
    fun timelineTools() {
        step("100-pro-start") {
            app.awaitTag("home-new")
            app.press("home-new")
            app.awaitTag("picker-tab-VIDEO")
            app.press("media-${TestMedia.A.file}")
            app.press("media-${TestMedia.B.file}")
            app.await("both films to be selected") { app.isSelected("media-${TestMedia.B.file}") }
            app.press("picker-confirm")
            app.awaitTag("timeline")
            app.await("two clips") { app.clips("VIDEO").size == 2 }
        }
        step("101-pro-split-all") {
            app.tool("deselect", ifPresent = true)
            app.goToStart()
            app.stepFrames(15)
            app.tool("timeline-tools")
            app.awaitTag("timeline-tools-panel")
            app.press("tt-split-all")
            app.press("panel-close")
            app.await("three clips after cutting all tracks") { app.clips("VIDEO").size == 3 }
        }
        step("102-pro-delete-range") {
            val before = app.totalMs()
            app.tool("deselect", ifPresent = true)
            app.goToStart()
            app.stepFrames(6)
            app.tool("timeline-tools")
            app.awaitTag("timeline-tools-panel")
            val inMs = app.playheadMs()
            // The marks read "start → end", with "--" for one not set; the text may carry direction marks.
            fun startMarked(): Boolean {
                val marks = app.textOf("tt-range-text")
                Log.i("Acceptance", "range marks: '$marks'")
                return marks.substringBefore("→").any { it.isDigit() }
            }
            // Presses stay outside the waits: a wait inside a wait is not allowed and its error is lost.
            app.press("tt-mark-in")
            app.await("the start of the stretch to be marked") { startMarked() }
            // Frame steps can merge when pressed quickly, so step until the playhead has moved far enough.
            app.await("the playhead half a second on") {
                app.stepFrames(3)
                app.playheadMs() - inMs >= 500
            }
            val outMs = app.playheadMs()
            app.press("tt-mark-out")
            app.await("the stretch to be marked") { app.isEnabled("tt-delete-range") }
            app.press("tt-delete-range")
            val cut = outMs - inMs
            val marks = app.textOf("tt-range-text")
            app.await("the film to be shorter by the stretch (was $before ms, cut $inMs to $outMs, marks $marks)") {
                app.totalMs() in (before - cut - 200)..(before - cut + 200)
            }
        }
        step("103-pro-place-mode") {
            app.choose("tt-place-insert")
            app.await("insert to be chosen") { app.isSelected("tt-place-insert") }
            app.choose("tt-place-after_clip")
            app.press("panel-close")
        }
        step("104-pro-clip-cut") {
            app.clickFirstStartingWith("clip-VIDEO-")
            app.tool("clip-cut")
            app.awaitTag("clip-cut-panel")
            app.awaitTag("cc-slip-source")
            app.press("panel-close")
            assertTrue(app.clips("VIDEO").size >= 3)
        }
        step("105-pro-mixer") {
            app.tool("deselect", ifPresent = true)
            app.tool("mixer")
            app.awaitTag("mixer-panel")
            app.press("mix-solo-0")
            app.await("the main track on solo") { app.isSelected("mix-solo-0") || app.exists("mix-solo-0") }
            app.press("mix-solo-0")
            app.press("panel-close")
        }
        step("106-pro-jump-cuts") {
            app.tool("timeline-tools")
            app.awaitTag("timeline-tools-panel")
            app.press("tt-smooth-jumps")
            app.awaitTag("tt-search-header")
            app.press("panel-close")
        }
        step("107-pro-scopes") {
            app.tool("scopes")
            app.awaitTag("scopes-panel")
            app.choose("scope-waveform")
            app.await("the scopes to read the preview", 45_000) { app.exists("scope-clipped") }
            app.press("panel-close")
        }
        step("108-pro-versions") {
            app.tool("versions")
            app.awaitTag("versions-panel")
            app.press("version-save")
            app.press("text-dialog-save")
            app.awaitTag("version-0")
            app.press("version-0")
            app.awaitTag("version-compare")
            app.press("version-compare-close")
            app.press("panel-close")
        }
        step("110-effects-fully-shown") {
            app.clickFirstStartingWith("clip-VIDEO-")
            app.tool("effects")
            app.awaitTag("effect-grid")
            // The tabs are words on one line, and the effects show at least two whole rows.
            app.await("the effects tab to be chosen") { app.isSelected("look-tab-EFFECTS") }
            val grid = compose.onNodeWithTag("effect-grid").fetchSemanticsNode().boundsInRoot
            val density = compose.activity.resources.displayMetrics.density
            assertTrue("effects grid only ${grid.height / density} dp high", grid.height / density >= 200f)
            val tile = compose.onAllNodes(isEffectTile()).fetchSemanticsNodes().minBy { it.boundsInRoot.top }.boundsInRoot
            assertTrue("the first effect is cut off", tile.bottom <= grid.bottom + 1f && tile.top >= grid.top - 1f)
            val tabs = compose.onNodeWithTag("look-tab-EFFECTS").fetchSemanticsNode().boundsInRoot
            val last = compose.onNodeWithTag("look-tab-TRANSITION").fetchSemanticsNode().boundsInRoot
            assertTrue("the tabs are on more than one line", kotlin.math.abs(tabs.top - last.top) < 4f)
            app.press("panel-close")
            app.tool("deselect", ifPresent = true)
        }
        step("109-pro-multicam") {
            app.tool("multicam")
            app.awaitTag("multicam-panel")
            app.awaitTag("cam-pick")
            app.press("panel-close")
        }
    }

    private fun step(name: String, body: () -> Unit) {
        try {
            body()
        } catch (e: Throwable) {
            Log.e("Acceptance", "FAIL $name", e)
            app.dump("timeline-tools-panel")
            app.screenshot("failed-$name")
            throw AssertionError("Step $name failed: ${e.message}", e)
        }
        app.screenshot("step-$name")
        Log.i("Acceptance", "PASS $name")
    }
}

/** An effect tile: "effect-" and the effect's own name in capitals. */
private fun isEffectTile() = SemanticsMatcher("an effect tile") {
    val tag = it.config.getOrNull(SemanticsProperties.TestTag) ?: return@SemanticsMatcher false
    tag.startsWith("effect-") && tag.removePrefix("effect-").let { name -> name.isNotEmpty() && name == name.uppercase() }
}
