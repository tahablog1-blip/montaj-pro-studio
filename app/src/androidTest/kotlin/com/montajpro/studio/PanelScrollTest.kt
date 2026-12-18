package com.montajpro.studio

import android.util.Log
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import com.montajpro.core.audio.CrowdMoment
import com.montajpro.core.audio.CrowdReactions
import com.montajpro.core.audio.MadeSound
import com.montajpro.studio.support.DeviceSetup
import com.montajpro.studio.support.scrollToIfCan
import com.montajpro.studio.support.EditorRobot
import com.montajpro.studio.support.TestMedia
import com.montajpro.ui.MpChoiceTags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Every panel under the player must reach its last row on a phone screen: the list slides
 * instead of being cut off below the screen.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class PanelScrollTest {

    @get:Rule(order = 0)
    val device = DeviceSetup()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app by lazy { EditorRobot(compose) }

    @Test
    fun pagesFoldIntoSectionsAndMenus() {
        step("96-pages-settings") {
            app.awaitTag("home-templates")
            app.click("nav-settings")
            app.awaitTag("settings-general")
            // Export defaults start folded; opening them shows the menus, and a menu sets a value.
            app.choose("settings-export-header")
            app.awaitTag("settings-export")
            app.choose("settings-fps-25")
            app.await("25 frames to be chosen") {
                compose.onAllNodes(hasStateDescriptionContaining("25")).fetchSemanticsNodes().isNotEmpty()
            }
            app.choose("settings-fps-30")
            app.choose("settings-about-header")
            app.awaitTag("settings-about")
            seeLast("settings-about")
        }
        step("97-pages-quran") {
            app.click("nav-quran")
            app.awaitTag("quran-section-passage")
            app.awaitChoice("quran-reciter-${com.montajpro.core.quran.RECITERS.first().id}")
            seeLast("quran-section-options")
        }
    }

    private fun hasStateDescriptionContaining(text: String) = SemanticsMatcher("shows $text") {
        it.config.getOrNull(SemanticsProperties.StateDescription)?.contains(text) == true &&
            it.config.getOrNull(MpChoiceTags)?.any { tag -> tag.startsWith("settings-fps-") } == true
    }

    @Test
    fun panelsReachTheirLastRow() {
        step("90-scroll-start") { createProject() }
        step("91-scroll-crowd-library") {
            open("stands", "crowd-panel")
            app.click("crowd-tab-library")
            compose.onNodeWithTag("crowd-kind-${CrowdMoment.GOAL.name.lowercase()}").scrollToIfCan().performSemanticsAction(SemanticsActions.OnClick)
            seeLast("crowd-sound-${CrowdReactions.of(CrowdMoment.GOAL).last().id}")
            compose.onNodeWithTag("crowd-kind-${CrowdMoment.CHANT.name.lowercase()}").scrollToIfCan().performSemanticsAction(SemanticsActions.OnClick)
            // The strip slides sideways, so the press goes to the button itself wherever it sits.
            app.await("the chant sounds") { app.exists("crowd-sound-${CrowdReactions.of(CrowdMoment.CHANT).first().id}") }
            seeLast("crowd-sound-${CrowdReactions.of(CrowdMoment.CHANT).last().id}")
        }
        step("92-scroll-crowd-moments") {
            app.click("crowd-tab-moments")
            seeLast("crowd-place")
            app.click("panel-close")
        }
        step("93-scroll-stadium-sounds") {
            open("stadium-sounds", "sounds-panel")
            seeLast("sound-${MadeSound.entries.last().name.lowercase()}")
            app.click("panel-close")
        }
        step("94-scroll-beat") {
            open("beat-sync", "beat-panel")
            seeLast("beat-mark")
            app.click("panel-close")
        }
        step("95-scroll-record") {
            open("record", "record-panel")
            seeLast("record-button")
        }
    }

    private fun open(tool: String, panel: String) {
        app.tool("deselect", ifPresent = true)
        app.tool(tool)
        app.awaitTag(panel)
    }

    private fun seeLast(tag: String) {
        app.awaitTag(tag)
        compose.onNodeWithTag(tag).scrollToIfCan().assertIsDisplayed()
    }

    private fun createProject() {
        app.awaitTag("home-new")
        app.click("home-new")
        app.awaitTag("picker-tab-VIDEO")
        app.click("media-${TestMedia.A.file}")
        app.await("the film to be selected") { app.isSelected("media-${TestMedia.A.file}") }
        app.click("picker-confirm")
        app.awaitTag("timeline")
        app.await("one clip") { app.clips("VIDEO").isNotEmpty() }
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
}
