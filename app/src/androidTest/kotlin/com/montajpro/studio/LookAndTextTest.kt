package com.montajpro.studio

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.montajpro.core.model.ColorAdjustment
import com.montajpro.core.model.ColorFilter
import com.montajpro.core.model.EdgeMotion
import com.montajpro.core.model.EffectValue
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.TransformValue
import com.montajpro.core.model.TransitionKind
import com.montajpro.core.model.VisualEffect
import com.montajpro.studio.support.DeviceSetup
import com.montajpro.studio.support.EditorRobot
import com.montajpro.studio.support.ExportedVideo
import com.montajpro.studio.support.TestMedia
import com.montajpro.studio.support.isBlue
import com.montajpro.studio.support.isGreen
import com.montajpro.ui.CaptionFonts
import com.montajpro.ui.R
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val CAPTION = "أهلاً وسهلاً"
private const val PRESET = "اختبار"
private val FONT_NAMES = listOf("Cairo", "Tajawal", "Amiri", "Reem Kufi", "Lalezar", "Vibes", "Marhey")

private fun brightness(pixel: Int): Int = (Color.red(pixel) + Color.green(pixel) + Color.blue(pixel)) / 3

private fun isGrey(pixel: Int): Boolean = brightness(pixel) > 30 &&
    abs(Color.red(pixel) - Color.green(pixel)) < 24 &&
    abs(Color.green(pixel) - Color.blue(pixel)) < 24

private fun isYellow(pixel: Int): Boolean =
    Color.red(pixel) > 180 && Color.green(pixel) > 130 && Color.blue(pixel) < 110

/** How many pixels between two heights, as fractions, satisfy [matches]. */
private fun Bitmap.count(from: Float, to: Float, matches: (Int) -> Boolean): Int {
    var count = 0
    for (y in (height * from).toInt() until (height * to).toInt() step 2) {
        for (x in 0 until width step 2) if (matches(getPixel(x, y))) count++
    }
    return count
}

/**
 * Filters, effects and their keyframes, colour, movement, a transition and a fully styled caption,
 * chosen on the real app and then looked for in the exported file.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class LookAndTextTest {

    @get:Rule(order = 0)
    val device = DeviceSetup()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app by lazy { EditorRobot(compose) }
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private lateinit var projectId: String

    @Test
    fun looksMotionAndText() {
        step("20-start") { createProject() }
        step("21-filter-and-effect") { filterAndEffect() }
        step("21b-effect-keyframes-and-preset") { effectKeyframesAndPreset() }
        step("22-adjust-colour") { adjustColour() }
        step("23-clip-motion") { clipMotion() }
        step("24-transition") { transition() }
        step("25-caption-style") { styleCaption() }
        step("26-caption-drag") { dragCaption() }
        step("27-export") { export() }
        step("28-verify-output") { verifyOutput() }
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
        app.pick(TestMedia.A, TestMedia.B, TestMedia.C)
        app.awaitTag("timeline")
        projectId = (app.projectIds() - before).single()
        app.zoomOut(2)
        app.await("three clips") { app.clips("VIDEO").size == 3 }
        app.awaitPreview()
    }

    private fun scrollAndClick(tag: String) {
        app.awaitTag(tag)
        compose.onNodeWithTag(tag).performScrollTo().performClick()
    }

    private fun filterAndEffect() {
        app.click("clip-VIDEO-0")
        app.tool("filters")
        app.awaitTag("filter-grid")
        compose.onNodeWithTag("filter-grid").performScrollToNode(hasTestTag("filter-${ColorFilter.MONO.name}"))
        app.click("filter-${ColorFilter.MONO.name}")
        app.await("the filter to be marked") { app.isSelected("filter-MONO") }
        app.screenshot("panel-filters")

        scrollAndClick("look-tab-EFFECTS")
        app.awaitTag("effect-grid")
        app.screenshot("panel-effects")
        compose.onNodeWithTag("effect-grid").performScrollToNode(hasTestTag("effect-VIGNETTE"))
        app.click("effect-VIGNETTE")
        app.await("the effect to be marked") { app.isSelected("effect-VIGNETTE") }
        app.screenshot("panel-effects-applied")

        // The red clip must now be grey in the preview, with darker corners.
        app.await("the preview to show both", 60_000) {
            val middle = app.previewPixel(0.5f, 0.3f)
            val corner = app.previewPixel(0.07f, 0.07f)
            isGrey(middle) && brightness(corner) < brightness(middle) * 0.75
        }
        app.awaitSaved(projectId, "the filter and effect") { project ->
            val clip = project.mainTrack.clips[0]
            clip.color.filter == ColorFilter.MONO && clip.effects.map { it.type } == listOf(VisualEffect.VIGNETTE)
        }
    }

    private fun setSlider(tag: String, to: Float) {
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress) and hasAnyAncestor(hasTestTag(tag)))
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(to) }
        compose.waitForIdle()
    }

    private fun seekInClip(ms: Int) {
        compose.onNodeWithTag("clip-scrubber")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(ms.toFloat()) }
        compose.waitForIdle()
    }

    private fun cornerToMiddle(): Float =
        brightness(app.previewPixel(0.07f, 0.07f)).toFloat() / brightness(app.previewPixel(0.5f, 0.3f)).coerceAtLeast(1)

    private fun near(timeUs: Long, ms: Int): Boolean = abs(timeUs - ms * 1_000L) < 60_000

    /** The vignette is full until 1.6 s into the clip and gone by 2.4 s. */
    private fun effectKeyframesAndPreset() {
        app.click("effect-settings")
        app.awaitTag("effect-settings-list")
        setSlider("slider-STRENGTH", 100f)
        setSlider("slider-OPACITY", 90f)
        seekInClip(1_600)
        scrollAndClick("key-STRENGTH")
        app.await("a keyframe at the playhead") { app.isSelected("key-STRENGTH") }
        seekInClip(2_400)
        setSlider("slider-STRENGTH", 1f)
        app.awaitSaved(projectId, "the keyframes") { project ->
            val effect = project.mainTrack.clips[0].effects.single()
            val keys = effect.keys[EffectValue.STRENGTH].orEmpty()
            effect.opacityPercent == 90 && keys.map { it.value } == listOf(100, 1) &&
                near(keys[0].timeUs, 1_600) && near(keys[1].timeUs, 2_400)
        }
        app.await("the preview to lose the vignette at the second keyframe", 60_000) { cornerToMiddle() > 0.85f }
        scrollAndClick("key-previous")
        app.await("the vignette back at the first keyframe", 60_000) { cornerToMiddle() < 0.75f }
        app.screenshot("panel-effect-settings")

        scrollAndClick("preset-save")
        compose.onNode(hasSetTextAction()).performTextInput(PRESET)
        compose.onNodeWithText(compose.activity.getString(R.string.common_save)).performClick()
        app.await("the preset to be listed") { app.exists("preset-$PRESET") }
        app.screenshot("panel-presets")
        scrollAndClick("effect-settings-back")
        app.awaitTag("effect-grid")
    }

    private fun adjustColour() {
        scrollAndClick("look-tab-COLOR")
        val brightnessSlider = compose.activity.getString(R.string.adjust_brightness)
        compose.onNodeWithContentDescription(brightnessSlider)
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(30f) }
        app.screenshot("panel-adjust")
        app.awaitSaved(projectId, "the brightness") {
            it.mainTrack.clips[0].color.value(ColorAdjustment.BRIGHTNESS) == 30
        }
        scrollAndClick("look-reset-colors")
        app.awaitSaved(projectId, "the reset") { it.mainTrack.clips[0].color.adjustments.isEmpty() }
        app.click("panel-close")
    }

    private fun clipMotion() {
        app.tool("deselect")
        app.goToStart()
        app.click("clip-VIDEO-2")
        app.tool("motion")
        app.click("motion-enter-FADE")
        app.await("the movement to be marked") { app.isSelected("motion-enter-FADE") }
        app.screenshot("panel-motion")
        app.awaitSaved(projectId, "the movement") { it.mainTrack.clips[2].motion.enter == EdgeMotion.FADE }

        // By hand: the picture rests until 1.5 s into the clip, then leaves to the right.
        scrollAndClick("motion-manual")
        seekInClip(1_500)
        scrollAndClick("key-tf-X")
        app.await("a keyframe at the playhead") { app.isSelected("key-tf-X") }
        seekInClip(2_900)
        setSlider("slider-tf-X", 100f)
        app.awaitSaved(projectId, "the position keyframes") { project ->
            val keys = project.mainTrack.clips[2].transformKeys[TransformValue.X].orEmpty()
            keys.map { it.value } == listOf(0, 100) && near(keys[0].timeUs, 1_500) && near(keys[1].timeUs, 2_900)
        }
        app.screenshot("panel-transform")
        app.click("panel-close")
    }

    private fun transition() {
        app.tool("deselect")
        app.goToStart()
        app.click("clip-VIDEO-1")
        app.tool("transition")
        compose.onNodeWithTag("transition-grid").performScrollToNode(hasTestTag("transition-FADE_BLACK"))
        app.click("transition-FADE_BLACK")
        app.await("the transition to be marked") { app.isSelected("transition-FADE_BLACK") }
        // Choosing it plays the change once, ending on the second clip.
        app.await("the change to be played", 60_000) { app.playheadMs() >= 3_900 }
        app.await("the second clip after the change", 60_000) { app.previewPixel(0.5f, 0.3f).isGreen() }
        app.screenshot("panel-transitions")
        app.awaitSaved(projectId, "the transition") {
            it.mainTrack.clips[1].transition.kind == TransitionKind.FADE_BLACK
        }
        app.click("panel-close")
    }

    private fun caption(): TextStyleSpec? =
        app.load(projectId).tracks.filter { it.type == TrackType.TEXT }.flatMap { it.clips }
            .singleOrNull()?.textStyle

    private fun awaitCaption(what: String, condition: (TextStyleSpec) -> Boolean) {
        app.await("autosave of $what", 30_000) { caption()?.let(condition) == true }
    }

    private fun chooseFont(id: String) {
        compose.onNodeWithTag("font-grid").performScrollToNode(hasTestTag("font-$id"))
        app.click("font-$id")
        awaitCaption("the font $id") { it.font == id }
    }

    private fun textTab(name: String) {
        compose.onNodeWithTag("text-tab-$name").performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun styleCaption() {
        app.tool("deselect")
        app.goToStart()
        app.tool("text")
        app.awaitTag("text-input")
        compose.onNodeWithTag("text-input").performTextInput(CAPTION)
        app.await("the keyboard to open") { app.keyboardVisible() }
        compose.onNodeWithTag("text-add").performScrollTo().performClick()
        app.await("the keyboard to close") { !app.keyboardVisible() }
        awaitCaption("the new caption") { true }

        textTab("FONT")
        app.awaitTag("font-grid")
        // Every family loads: each one is brought on screen, which creates its typeface.
        CaptionFonts.all.forEach { font ->
            compose.onNodeWithTag("font-grid").performScrollToNode(hasTestTag("font-${font.id}"))
            app.awaitTag("font-${font.id}")
        }
        // Fonts are chosen by their look: none of their names is written anywhere.
        FONT_NAMES.forEach { name ->
            assertTrue("$name is written", compose.onAllNodes(hasText(name)).fetchSemanticsNodes().isEmpty())
        }
        app.screenshot("panel-text-fonts-end")
        chooseFont("marhey")
        app.screenshot("panel-text-fonts")
        chooseFont("amiri")

        textTab("COLOR")
        scrollAndClick("color-fill-FBBF24")
        awaitCaption("the colour") { it.colorArgb == 0xFFFBBF24 }
        app.screenshot("panel-text-colour")

        textTab("OUTLINE")
        scrollAndClick("color-stroke-000000")
        awaitCaption("the outline") { it.strokePermille > 0 }

        textTab("SHADOW")
        app.screenshot("panel-text-shadow")

        textTab("BACKGROUND")
        scrollAndClick("color-background-1D4ED8")
        awaitCaption("the background") { it.backgroundArgb ushr 24 != 0L }
        app.screenshot("panel-text-background")

        textTab("LAYOUT")
        app.screenshot("panel-text-layout")

        textTab("MOTION")
        app.click("motion-enter-FADE")
        app.screenshot("panel-text-motion")
        app.await("autosave of the caption's movement", 30_000) {
            app.load(projectId).tracks.filter { it.type == TrackType.TEXT }.flatMap { it.clips }
                .single().motion.enter == EdgeMotion.FADE
        }
        textTab("TEXT")
    }

    private fun dragCaption() {
        // Choosing the entrance plays it; the outline is back once that has finished.
        Thread.sleep(3_000)
        app.awaitTag("caption-stage")
        compose.onNodeWithTag("caption-stage").performTouchInput {
            swipe(center, Offset(centerX, centerY + height * 0.22f), durationMillis = 500)
        }
        app.screenshot("caption-dragged")
        awaitCaption("the new position") { it.posYPermille in 660..780 }
        assertEquals("Dragging straight down must stay centred", 500, caption()!!.posXPermille)
        app.click("panel-close")
    }

    private fun export() {
        app.click("editor-export")
        app.awaitTag("export-start")
        val small = hasText("480p", substring = true) and hasAnyAncestor(hasTestTag("export-resolution"))
        compose.onNode(small).performScrollTo().performClick()
        // The choice is stored before it counts: export only once the screen shows it.
        val chosen = small and isSelected()
        app.await("480p to be chosen") { compose.onAllNodes(chosen).fetchSemanticsNodes().isNotEmpty() }
        app.click("export-start")
        app.await("the export to finish", 480_000) {
            app.exists("export-done") || app.exists("export-error")
        }
        assertTrue("The export reported an error (see screenshot)", app.exists("export-done"))
    }

    private fun verifyOutput() {
        val video = checkNotNull(ExportedVideo.newest(context)) { "Nothing in Movies/MontajPro" }
        fun frame(seconds: Double): Bitmap = video.frame(seconds).also {
            app.save("looks-frame-${(seconds * 1000).toLong()}ms", it)
        }
        fun Bitmap.at(x: Float, y: Float): Int = getPixel((width * x).toInt(), (height * y).toInt())

        // First clip, red at source: grey by the filter, dark corners by the effect.
        val first = frame(1.5)
        val middle = first.at(0.5f, 0.3f)
        val corner = first.at(0.05f, 0.05f)
        assertTrue("Not grey: ${Integer.toHexString(middle)}", isGrey(middle))
        assertTrue(
            "No vignette: middle ${brightness(middle)}, corner ${brightness(corner)}",
            brightness(corner) < brightness(middle) * 0.75,
        )

        // The caption: yellow letters on blue, dragged below the middle.
        val yellow = first.count(0.62f, 0.82f, ::isYellow)
        assertTrue("No yellow letters where the caption was put: $yellow", yellow > 25)
        val blue = first.count(0.62f, 0.82f) { Color.blue(it) > 120 && Color.blue(it) > Color.red(it) + 60 }
        assertTrue("No blue background behind the caption: $blue", blue > 100)
        assertEquals("Caption drawn in the wrong place", 0, first.count(0.1f, 0.45f, ::isYellow))

        // The effect's keyframes have taken the vignette away by now.
        val later = frame(2.6)
        assertTrue(
            "Vignette not animated: middle ${brightness(later.at(0.5f, 0.3f))}, " +
                "corner ${brightness(later.at(0.05f, 0.05f))}",
            brightness(later.at(0.05f, 0.05f)) > brightness(later.at(0.5f, 0.3f)) * 0.85,
        )

        // The change between the first two clips passes through black.
        val cut = frame(3.0).at(0.5f, 0.3f)
        assertTrue("No dip to black at the cut: ${Integer.toHexString(cut)}", brightness(cut) < 45)

        // The second clip is untouched once the change is over.
        val second = frame(4.5)
        assertTrue("Second clip altered: ${Integer.toHexString(second.at(0.5f, 0.3f))}", second.at(0.5f, 0.3f).isGreen())
        assertTrue("Second clip's corner altered", second.at(0.05f, 0.05f).isGreen())
        assertEquals("Caption outlived its time", 0, second.count(0.62f, 0.82f, ::isYellow))

        // The third clip fades in.
        val fading = frame(6.05).at(0.5f, 0.3f)
        assertTrue("No fade at the start of the third clip: ${Integer.toHexString(fading)}", Color.blue(fading) < 170)
        val settled = frame(7.5).at(0.5f, 0.3f)
        assertTrue("Third clip altered after its fade: ${Integer.toHexString(settled)}", settled.isBlue())

        // Its position keyframes then carry it off the frame.
        val gone = frame(8.8).at(0.5f, 0.3f)
        assertTrue("The third clip did not move: ${Integer.toHexString(gone)}", brightness(gone) < 45)
    }
}
