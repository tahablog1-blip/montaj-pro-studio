package com.montajpro.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.montajpro.core.engine.TimelineEditor
import com.montajpro.core.export.ExportMath
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.TransitionKind
import com.montajpro.core.render.RenderPlanner
import com.montajpro.core.render.TextCue
import com.montajpro.core.templates.MontageTemplate
import com.montajpro.core.templates.TemplateBuilder
import com.montajpro.core.templates.TemplateCatalog
import com.montajpro.core.templates.TemplateChoice
import com.montajpro.rendering.DrawnText
import com.montajpro.rendering.TextRenderer
import com.montajpro.studio.support.DeviceSetup
import com.montajpro.studio.support.EditorRobot
import com.montajpro.studio.support.ExportedVideo
import com.montajpro.studio.support.TestMedia
import com.montajpro.studio.support.keepPicture
import com.montajpro.ui.R
import dagger.hilt.android.EntryPointAccessors
import java.util.UUID
import kotlin.math.abs
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val RETYPED = "رحلة العمر"
private const val DARK_SUM = 60
private const val RETYPED_PICTURES = 12

/**
 * Ready-made templates: every one lays out its words inside the frame with the real fonts, and one
 * of them is taken from the gallery to an exported film.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class TemplateFlowTest {

    @get:Rule(order = 0)
    val device = DeviceSetup()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app by lazy { EditorRobot(compose) }
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext

    private lateinit var projectId: String

    // region the words of every template

    /** Draws every template at three moments and fails when captions leave the frame or collide. */
    @Test
    fun everyTemplateKeepsItsWordsInTheFrameAndApart() {
        val renderer = EntryPointAccessors.fromApplication(context.applicationContext, InspectionEntryPoint::class.java)
            .textRenderer()
        val problems = mutableListOf<String>()
        TemplateCatalog.all.forEach { template ->
            listOf(true, false).forEach { arabic -> problems += layoutProblems(template, arabic, renderer) }
        }
        TemplateCatalog.all.chunked(4).forEachIndexed { page, group ->
            keepPicture("template-sheet-${page + 1}", sheet(group, renderer))
        }
        problems.forEach { Log.w("Acceptance", "Template layout: $it") }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    private fun sample(template: MontageTemplate, arabic: Boolean): Project {
        val shots = maxOf(4, template.minShots).coerceAtMost(template.maxShots)
        val media = (1..shots).map { MediaRef("file:///sample$it.png", "sample$it", MediaKind.IMAGE, 0, 1080, 1920) }
        val editor = TimelineEditor { UUID.randomUUID().toString() }
        return TemplateBuilder(editor).build(Project("sheet", "sheet"), template, TemplateChoice(media, arabic = arabic))
    }

    private fun box(cue: TextCue, renderer: TextRenderer, width: Int, height: Int): RectF {
        val size = renderer.measure(cue.text, cue.style, width, height)
        val x = width * cue.style.posXPermille / 1000f
        val y = height * cue.style.posYPermille / 1000f
        return RectF(x - size.width / 2, y - size.height / 2, x + size.width / 2, y + size.height / 2)
    }

    private fun layoutProblems(template: MontageTemplate, arabic: Boolean, renderer: TextRenderer): List<String> {
        val project = sample(template, arabic)
        val size = ExportMath.frameSize(project, 540)
        val cues = checkNotNull(RenderPlanner.plan(project)).texts
        val problems = mutableListOf<String>()
        val name = "${template.id} (${if (arabic) "ar" else "en"})"
        val boxes = cues.map { it to box(it, renderer, size.width, size.height) }
        boxes.forEachIndexed { index, (cue, place) ->
            if (place.left < -1 || place.top < -1 || place.right > size.width + 1 || place.bottom > size.height + 1) {
                problems += "$name: '${cue.text}' leaves the frame $place in ${size.width}x${size.height}"
            }
            boxes.drop(index + 1).forEach { (other, otherPlace) ->
                val together = cue.startUs < other.endUs && other.startUs < cue.endUs
                if (together && RectF.intersects(place, otherPlace)) {
                    problems += "$name: '${cue.text}' covers '${other.text}'"
                }
            }
        }
        return problems
    }

    /** One row for each template: its first, second and last shot with the words standing on them. */
    private fun sheet(templates: List<MontageTemplate>, renderer: TextRenderer): Bitmap {
        val cell = 360
        val title = 36
        val sheet = Bitmap.createBitmap(cell * 3, (cell + title) * templates.size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.rgb(15, 15, 18))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        templates.forEachIndexed { row, template ->
            val top = row * (cell + title)
            paint.shader = null
            paint.color = Color.WHITE
            paint.textSize = 24f
            canvas.drawText(template.id, 12f, top + 28f, paint)
            val project = sample(template, true)
            val clips = project.mainTrack.clips
            val cues = checkNotNull(RenderPlanner.plan(project)).texts
            val (w, h) = template.aspect.w to template.aspect.h
            val width = if (w >= h) cell - 8 else (cell - 8) * w / h
            val height = if (w >= h) (cell - 8) * h / w else cell - 8
            listOf(clips[0], clips[min(1, clips.lastIndex)], clips.last()).forEachIndexed { column, clip ->
                val at = (clip.startUs + clip.endUs) / 2
                val left = column * cell + (cell - width) / 2f
                val y = top + title + (cell - height) / 2f
                paint.shader = LinearGradient(
                    left, y, left, y + height,
                    template.topArgb.toInt(), template.bottomArgb.toInt(), Shader.TileMode.CLAMP,
                )
                canvas.drawRect(left, y, left + width, y + height, paint)
                val words = cues.filter { at >= it.startUs && at < it.endUs }.map { DrawnText(it.text, it.style) }
                if (words.isNotEmpty()) {
                    val layer = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    renderer.draw(layer, words)
                    canvas.drawBitmap(layer, left, y, null)
                    layer.recycle()
                }
            }
        }
        return sheet
    }

    // endregion

    // region from the gallery to a film

    @Test
    fun aTemplateBecomesAFilm() {
        step("50-template-gallery") { gallery() }
        step("51-template-preview") { preview() }
        step("52-template-too-few") { tooFew() }
        step("53-template-project") { project() }
        step("54-template-fill") { fill() }
        step("55-template-export") { export() }
        step("56-template-frames") { verifyOutput() }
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

    private fun gallery() {
        app.click("home-templates")
        app.awaitTag("template-social.hook")
        settle(4_000)
        app.screenshot("template-gallery")
        for (category in listOf("BUSINESS", "VLOG", "LEARN", "OCCASION", "CHANNEL")) {
            category(category)
            settle(2_500)
            app.screenshot("template-gallery-${category.lowercase()}")
        }
        category("SOCIAL")
        compose.onNodeWithTag("templates-grid").performScrollToNode(hasTestTag("template-social.cinematic"))
        app.click("template-social.cinematic")
    }

    private fun category(name: String) {
        compose.onNodeWithTag("templates-category-$name").performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun preview() {
        app.awaitTag("template-preview", 60_000)
        app.await("the sample film to be drawn", 90_000) { lit(0.5f to 0.5f, 0.1f to 0.5f) }
        app.screenshot("template-preview-1")
        settle(2_500)
        app.screenshot("template-preview-2")
        compose.onNodeWithTag("template-text-title").performScrollTo().performTextReplacement(RETYPED)
        // The film loops: it is photographed through a whole turn, so that its first shot is
        // seen again with the new words on it.
        repeat(RETYPED_PICTURES) {
            settle(1_500)
            app.screenshot("template-preview-retyped-$it")
        }
    }

    private fun tooFew() {
        app.click("template-use")
        choose(TestMedia.A)
        app.click("picker-confirm")
        val expected = compose.activity.getString(R.string.template_too_few, 2, 1)
        app.await("the message about too few") { app.exists("template-use") }
        compose.onNodeWithText(expected).assertExists()
        // The player was given up to the picker; the sample film has to be built again.
        app.await("the preview to come back", 60_000) { lit(0.5f to 0.5f, 0.1f to 0.5f) }
        app.screenshot("template-preview-back")
    }

    private fun project() {
        val before = app.projectIds()
        app.click("template-use")
        choose(TestMedia.A)
        app.click("picker-tab-IMAGE")
        choose(TestMedia.PHOTO)
        app.click("picker-confirm")
        app.awaitTag("timeline", 60_000)
        projectId = (app.projectIds() - before).single()
        val made = app.load(projectId)
        assertEquals(AspectRatio.R16_9, made.aspect)
        val clips = made.mainTrack.clips
        assertEquals(listOf(TestMedia.A.file, TestMedia.PHOTO.file), clips.map { it.media?.name })
        assertTrue("A shot does not fill the frame", clips.all { it.fillFrame })
        assertEquals(TransitionKind.MIX_DISSOLVE, clips[1].transition?.kind)
        // The text tracks can be saved a moment after the editor opens, so wait for them.
        fun words(p: Project) = p.tracks.filter { it.type == TrackType.TEXT }.flatMap { it.clips }.mapNotNull { it.text }
        app.awaitSaved(projectId, "the retyped title") { RETYPED in words(it) }
    }

    /** The editor's own button shows the bars and takes them away again. */
    private fun fill() {
        app.awaitPreview()
        app.await("the picture to reach the sides", 30_000) { editorSidesLit() }
        app.click("clip-VIDEO-0")
        app.tool("fill")
        app.awaitSaved(projectId, "the whole picture") { !it.mainTrack.clips[0].fillFrame }
        app.await("bars beside the picture", 30_000) { !editorSidesLit() }
        app.screenshot("template-editor-bars")
        app.tool("fill")
        app.awaitSaved(projectId, "the filled frame") { it.mainTrack.clips[0].fillFrame }
        app.await("the picture to reach the sides again", 30_000) { editorSidesLit() }
        app.screenshot("template-editor-filled")
        app.tool("deselect", ifPresent = true)
    }

    private fun export() {
        app.click("editor-export")
        app.awaitTag("export-start")
        val small = hasText("480p", substring = true) and hasAnyAncestor(hasTestTag("export-resolution"))
        compose.onNode(small).performScrollTo().performClick()
        app.await("480p to be chosen") { compose.onAllNodes(small and isSelected()).fetchSemanticsNodes().isNotEmpty() }
        app.click("export-start")
        app.await("the export to finish", 360_000) { app.exists("export-done") || app.exists("export-error") }
        assertTrue("The export reported an error (see screenshot)", app.exists("export-done"))
    }

    private fun verifyOutput() {
        val video = checkNotNull(ExportedVideo.newest(context)) { "Nothing in Movies/MontajPro" }
        val info = video.info()
        val wanted = app.load(projectId).durationUs / 1000
        Log.i("Acceptance", "Template export: $info, project $wanted ms")
        assertTrue("Not a wide film: $info", info.width > info.height)
        assertTrue("Wrong length: $info", abs(info.durationMs - wanted) < 400)
        // The clips are upright and the film is wide: only cropping can reach the sides.
        listOf("film" to 1.0, "photo" to wanted / 1000.0 - 1.2).forEach { (name, seconds) ->
            val frame = video.frame(seconds)
            keepPicture("template-frame-$name", frame)
            for (x in listOf(0.03f, 0.97f)) {
                val pixel = frame.getPixel((x * (frame.width - 1)).toInt(), frame.height / 2)
                assertTrue("A bar at the side of the $name frame", sum(pixel) > DARK_SUM)
            }
        }
    }

    private fun choose(media: TestMedia) {
        val tag = "media-${media.file}"
        app.click(tag)
        app.await("${media.file} to be selected") { app.isSelected(tag) }
    }

    private fun sum(pixel: Int) = Color.red(pixel) + Color.green(pixel) + Color.blue(pixel)

    /** True when every point of the wide picture inside [tag] is lit. */
    private fun lit(tag: String, points: List<Pair<Float, Float>>): Boolean {
        val bounds = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInWindow
        val width = min(bounds.width, bounds.height * 16f / 9f)
        val height = width * 9f / 16f
        val screen = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        return points.all { (x, y) ->
            val pixel = screen.getPixel(
                (bounds.center.x + (x - 0.5f) * width).toInt(),
                (bounds.center.y + (y - 0.5f) * height).toInt(),
            )
            sum(pixel) > DARK_SUM
        }
    }

    private fun lit(vararg points: Pair<Float, Float>): Boolean = lit("template-preview", points.toList())

    private fun editorSidesLit(): Boolean = lit("preview", listOf(0.04f to 0.5f, 0.96f to 0.5f))

    /** Lets drawing happen before the screen is photographed; frames are only drawn while synced. */
    private fun settle(milliseconds: Long) {
        val until = SystemClock.uptimeMillis() + milliseconds
        while (SystemClock.uptimeMillis() < until) {
            Thread.sleep(100)
            compose.waitForIdle()
        }
    }

    // endregion
}
