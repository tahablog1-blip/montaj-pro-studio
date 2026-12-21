package com.montajpro.studio.support

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.util.Log
import android.view.WindowInsets
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import com.montajpro.core.domain.ProjectRepository
import com.montajpro.core.model.Project
import com.montajpro.studio.InspectionEntryPoint
import com.montajpro.studio.MainActivity
import com.montajpro.ui.MpChoiceTags
import com.montajpro.ui.R
import dagger.hilt.android.EntryPointAccessors
import java.io.File
import kotlin.math.min
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

typealias MontajRule = AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>

/** A clip as the timeline announces it. Only clips on screen exist. */
data class UiClip(val name: String, val seconds: Double)

private val TIME = Regex("""(\d{2}):(\d{2})\.(\d)""")

private const val LAYOUT_SETTLE_MS = 1_500L
private const val BLACK_SUM = 60

/** Near the sides, in the upper part of the picture: the preview's own buttons sit at the bottom. */
private val FRAME_EDGES = listOf(0.05f to 0.05f, 0.95f to 0.05f, 0.05f to 0.55f, 0.95f to 0.55f)

private fun milliseconds(match: MatchResult): Long {
    val (minutes, seconds, tenths) = match.destructured
    return minutes.toLong() * 60_000 + seconds.toLong() * 1_000 + tenths.toLong() * 100
}

/** Keeps a picture where the acceptance script collects them. */
fun keepPicture(name: String, bitmap: Bitmap) {
    val files = InstrumentationRegistry.getInstrumentation().targetContext.filesDir
    val folder = File(files, "screenshots").apply { mkdirs() }
    File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
}

fun repository(): ProjectRepository = EntryPointAccessors.fromApplication(
    InstrumentationRegistry.getInstrumentation().targetContext.applicationContext,
    InspectionEntryPoint::class.java,
).projects()

/** Drives the app the way a person would and reports what it shows and what it saved. */
class EditorRobot(private val rule: MontajRule) {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val projects = repository()

    // region waiting and clicking

    fun exists(tag: String): Boolean = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    fun await(what: String, timeoutMs: Long = 30_000, condition: () -> Boolean) {
        try {
            rule.waitUntil(timeoutMs) { condition() }
        } catch (e: ComposeTimeoutException) {
            // Not an Exception: Compose's timeout derives straight from Throwable.
            throw AssertionError("Timed out waiting for $what", e)
        }
    }

    fun awaitTag(tag: String, timeoutMs: Long = 30_000) = await("'$tag'", timeoutMs) { exists(tag) }

    private fun menuHolding(tag: String) = SemanticsMatcher("a menu holding $tag") {
        it.config.getOrNull(MpChoiceTags)?.contains(tag) == true
    }

    private fun menuExists(tag: String): Boolean = rule.onAllNodes(menuHolding(tag)).fetchSemanticsNodes().isNotEmpty()

    /** Waits for a choice, shown as a chip or folded in a closed menu. */
    fun awaitChoice(tag: String, timeoutMs: Long = 30_000) =
        await("the choice '$tag'", timeoutMs) { exists(tag) || menuExists(tag) }

    /** Sets the export to 480p and waits until the screen shows it. */
    fun chooseSmallExport() {
        val tag = "export-resolution-P480"
        choose(tag)
        val shown = SemanticsMatcher("480p shown") {
            it.config.getOrNull(MpChoiceTags)?.contains(tag) == true &&
                it.config.getOrNull(SemanticsProperties.StateDescription)?.contains("480p") == true
        }
        await("480p to be chosen") { rule.onAllNodes(shown).fetchSemanticsNodes().isNotEmpty() }
    }

    /** Picks a choice: a chip is pressed, a menu is opened first. */
    fun choose(tag: String) {
        awaitChoice(tag)
        if (!exists(tag)) {
            rule.onNode(menuHolding(tag)).scrollToIfCan().performClick()
            awaitTag(tag)
            rule.onNodeWithTag(tag).performClick()
        } else {
            rule.onNodeWithTag(tag).scrollToIfCan().performClick()
        }
        rule.waitForIdle()
    }

    fun click(tag: String) {
        awaitTag(tag)
        rule.onNodeWithTag(tag).performClick()
    }

    fun textOf(tag: String): String = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
        ?.config?.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty()

    /** Writes the controls under [tag] to the log, to see what a failed step was looking at. */
    fun dump(tag: String) {
        runCatching { rule.onNodeWithTag(tag, useUnmergedTree = true).printToLog("Acceptance", maxDepth = 12) }
    }

    fun isEnabled(tag: String): Boolean = rule.onAllNodesWithTag(tag).fetchSemanticsNodes()
        .firstOrNull()?.config?.contains(SemanticsProperties.Disabled) == false

    /** Like [click], first scrolling a panel so the control is on screen, where a touch can reach it. */
    fun press(tag: String) {
        awaitTag(tag)
        // The control's own click: a touch on a control the panel has not scrolled into view is lost.
        rule.onNodeWithTag(tag).scrollToIfCan().performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    /** With [ifPresent], a tool that is not on the bar is left alone. */
    fun tool(id: String, ifPresent: Boolean = false) {
        rule.waitForIdle()
        if (ifPresent && !exists("tool-$id")) return
        awaitTag("tool-$id")
        rule.onNodeWithTag("tool-$id").performScrollTo().assertIsEnabled().performClick()
    }

    fun back() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    fun isSelected(tag: String): Boolean = rule.onAllNodesWithTag(tag).fetchSemanticsNodes()
        .firstOrNull()?.config?.getOrNull(SemanticsProperties.Selected) == true

    /** Picks files in the order given, waiting for each one to pass the decoder check. */
    fun pick(vararg media: TestMedia) {
        for (item in media) {
            val tag = "media-${item.file}"
            click(tag)
            await("${item.file} to be selected") { isSelected(tag) }
        }
        click("picker-confirm")
    }

    fun keyboardVisible(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return rule.activity.window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true
    }

    // endregion

    // region timeline

    fun clips(type: String): List<UiClip> {
        val prefix = "clip-$type-"
        val matcher = SemanticsMatcher("test tag starts with $prefix") {
            it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefix) == true
        }
        return rule.onAllNodes(matcher).fetchSemanticsNodes()
            .sortedBy { it.config[SemanticsProperties.TestTag].removePrefix(prefix).toInt() }
            .map { node ->
                val description = node.config[SemanticsProperties.ContentDescription].joinToString()
                val time = checkNotNull(TIME.findAll(description).lastOrNull()) { "No duration in $description" }
                UiClip(description.substringBefore('،').substringBefore(',').trim(), milliseconds(time) / 1000.0)
            }
    }

    fun videoNames(): List<String> = clips("VIDEO").map { it.name }

    private fun times(): List<Long> {
        val node = rule.onNodeWithTag("editor-time").fetchSemanticsNode()
        val text = node.config[SemanticsProperties.Text].joinToString { it.text }
        return TIME.findAll(text).map(::milliseconds).toList()
    }

    fun playheadMs(): Long = times()[0]

    fun totalMs(): Long = times()[1]

    private fun tagStarting(prefix: String) = SemanticsMatcher("test tag starts with $prefix") {
        it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefix) == true
    }

    fun existsStartingWith(prefix: String): Boolean = rule.onAllNodes(tagStarting(prefix)).fetchSemanticsNodes().isNotEmpty()

    fun clickFirstStartingWith(prefix: String) {
        rule.onAllNodes(tagStarting(prefix))[0].performClick()
        rule.waitForIdle()
    }

    fun existsText(id: Int): Boolean =
        rule.onAllNodesWithText(rule.activity.getString(id), substring = true).fetchSemanticsNodes().isNotEmpty()

    /** Presses the button that shows the words of [id], such as a dialog's Save. */
    fun clickText(id: Int) {
        rule.waitForIdle()
        rule.onNodeWithText(rule.activity.getString(id)).performClick()
        rule.waitForIdle()
    }

    private fun clickDescription(id: Int) =
        rule.onNodeWithContentDescription(rule.activity.getString(id)).performClick()

    fun goToStart() {
        clickDescription(R.string.editor_to_start)
        await("the playhead at the start") { playheadMs() == 0L }
    }

    fun goToEnd() {
        await("the playhead at the end") {
            clickDescription(R.string.editor_to_end)
            rule.waitForIdle()
            playheadMs() == totalMs()
        }
    }

    fun stepFrames(count: Int, forward: Boolean = true) {
        val tag = if (forward) "editor-next-frame" else "editor-prev-frame"
        repeat(count) { rule.onNodeWithTag(tag).performClick() }
        rule.waitForIdle()
    }

    /** Seeking only works once the player holds the composition. */
    fun awaitPreview() {
        awaitTag("editor-time")
        await("the preview to accept seeking", 60_000) {
            stepFrames(3)
            playheadMs() >= 100
        }
        goToStart()
    }

    fun zoomOut(times: Int) = repeat(times) { click("editor-zoom-out") }

    /** Colour on screen at a point of the 9:16 picture inside the preview, as fractions. */
    fun previewPixel(x: Float, y: Float): Int = previewPixels(listOf(x to y)).single()

    fun previewPixels(points: List<Pair<Float, Float>>): List<Int> {
        val bounds = rule.onNodeWithTag("preview").fetchSemanticsNode().boundsInWindow
        val height = min(bounds.height, bounds.width * 16f / 9f)
        val width = height * 9f / 16f
        val screen = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        return points.map { (x, y) ->
            screen.getPixel(
                (bounds.center.x + (x - 0.5f) * width).toInt(),
                (bounds.center.y + (y - 0.5f) * height).toInt(),
            )
        }
    }

    /**
     * Waits for the picture to reach the edges of its frame, which every test video does. The layout
     * is given time to settle first (the keyboard closing is not something Compose waits for), and
     * nothing is touched meanwhile, so a picture left at an old size stays that way and fails.
     */
    fun awaitFilledPreview(what: String, timeoutMs: Long = 20_000) {
        Thread.sleep(LAYOUT_SETTLE_MS)
        await("the picture to fill the preview $what", timeoutMs) {
            previewPixels(FRAME_EDGES).all { Color.red(it) + Color.green(it) + Color.blue(it) > BLACK_SUM }
        }
    }

    // endregion

    // region storage

    fun projectIds(): Set<String> = runBlocking { projects.observeProjects().first() }.map { it.id }.toSet()

    fun load(id: String): Project = runBlocking { checkNotNull(projects.load(id)) { "Project $id is not stored" } }

    /** Waits for the app's own autosave: the test never saves anything itself. */
    fun awaitSaved(id: String, what: String, condition: (Project) -> Boolean): Project {
        var latest = load(id)
        await("autosave of $what", 30_000) {
            latest = load(id)
            condition(latest)
        }
        return latest
    }

    // endregion

    /** Best effort: a missing picture must not hide the real result of a test. */
    fun screenshot(name: String) {
        runCatching {
            val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
            save(name, bitmap)
        }.onFailure { Log.w("Acceptance", "No screenshot for $name", it) }
    }

    fun save(name: String, bitmap: Bitmap) = keepPicture(name, bitmap)
}
