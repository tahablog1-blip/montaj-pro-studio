package com.montajpro.studio

import android.util.Log
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.montajpro.core.library.StockProvider
import com.montajpro.core.library.StockType
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.TrackType
import com.montajpro.studio.support.DeviceSetup
import com.montajpro.studio.support.EditorRobot
import com.montajpro.ui.R
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The free library against the real services: nothing before consent, a project made from a NASA
 * picture, an Openverse sound added to it, the credits shown at export, a video download, and the
 * message shown without a connection. It fails when a service is down or refuses the runner.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class FreeLibraryTest {

    @get:Rule(order = 0)
    val device = DeviceSetup(importMedia = false)

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app by lazy { EditorRobot(compose) }
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext

    /** The activity's own words: the test runs the app in Arabic. */
    private fun words(id: Int) = compose.activity.getString(id)
    private val inspect by lazy {
        EntryPointAccessors.fromApplication(context.applicationContext, InspectionEntryPoint::class.java)
    }

    private lateinit var projectId: String

    @Test
    fun freeLibrary() {
        // A previous run of this test may have left its consent behind.
        context.getSharedPreferences("library", 0).edit().clear().commit()
        step("40-library-consent") { consent() }
        step("41-library-photo") { projectFromNasaPicture() }
        step("42-library-sound") { soundFromOpenverse() }
        step("43-library-credits") { creditsAtExport() }
        step("44-library-video") { video() }
        step("45-library-offline") { offline() }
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

    private fun consent() {
        app.click("home-new")
        app.click("picker-tab-LIBRARY")
        app.awaitTag("stock-allow")
        assertFalse("The library must not open before consent", app.exists("stock-search"))
        app.screenshot("library-consent")
        app.click("stock-allow")
        app.awaitTag("stock-search")
    }

    private fun projectFromNasaPicture() {
        val before = app.projectIds()
        app.click("stock-type-PHOTO")
        app.click("stock-provider-NASA")
        suggest("MOON")
        awaitResults("NASA pictures")
        settle()
        app.screenshot("library-nasa-photos")
        details("library-nasa-photo-details")
        val chosen = downloadOneOfThree()
        app.screenshot("library-nasa-photo-added")
        app.click("picker-confirm")
        app.awaitTag("timeline", 60_000)
        projectId = (app.projectIds() - before).single()
        val media = checkNotNull(app.load(projectId).mainTrack.clips.single().media)
        assertEquals(MediaKind.IMAGE, media.kind)
        val credit = runBlocking { inspect.credits().all() }.single { it.uri == media.uri }
        assertEquals(StockProvider.NASA, credit.provider)
        Log.i("Acceptance", "Result $chosen: ${media.name} ${media.width}x${media.height} ${credit.text()}")
        app.awaitPreview()
        app.screenshot("library-photo-on-timeline")
    }

    private fun soundFromOpenverse() {
        app.tool("deselect", ifPresent = true)
        app.tool("music")
        app.click("picker-tab-LIBRARY")
        app.click("stock-type-SOUND")
        app.click("stock-provider-OPENVERSE")
        // The shelf and service were just changed; the suggestion starts the search there.
        suggest("RAIN")
        awaitResults("Openverse sounds")
        app.screenshot("library-openverse-sounds")
        details("library-openverse-sound-details")
        downloadOneOfThree()
        app.screenshot("library-sound-added")
        app.click("picker-confirm")
        app.awaitTag("timeline")
        val project = app.awaitSaved(projectId, "the sound") { project ->
            project.tracks.any { it.type == TrackType.MUSIC && it.clips.isNotEmpty() }
        }
        val media = checkNotNull(project.tracks.first { it.type == TrackType.MUSIC }.clips.single().media)
        assertEquals(MediaKind.AUDIO, media.kind)
        assertTrue("A sound without length", media.durationUs > 0)
        val credit = runBlocking { inspect.credits().all() }.single { it.uri == media.uri }
        assertEquals(StockProvider.OPENVERSE, credit.provider)
        assertTrue("The commercial filter let ${credit.license.label} through", credit.license.commercialAllowed)
        Log.i("Acceptance", "Sound: ${media.name} ${media.durationUs} us, ${credit.license.label}")
    }

    private fun creditsAtExport() {
        app.tool("deselect", ifPresent = true)
        app.click("editor-export")
        app.awaitTag("export-start")
        app.awaitTag("export-credits")
        // NASA asks to be named, so its picture must be in the words to publish.
        val owed = runBlocking { inspect.credits().all() }.last { it.provider == StockProvider.NASA }
        val shown = hasText(owed.sourcePage, substring = true) and hasAnyAncestor(hasTestTag("export-credits"))
        compose.onNode(shown).performScrollTo()
        app.screenshot("library-export-credits")
        app.back()
        app.awaitTag("timeline")
        app.tool("deselect", ifPresent = true)
        app.back()
        app.awaitTag("home-new")
    }

    /** The video shelf on screen, then one real download through the same code the button uses. */
    private fun video() {
        app.click("home-new")
        app.click("picker-tab-LIBRARY")
        app.awaitTag("stock-search")
        app.click("stock-type-VIDEO")
        suggest("EARTH")
        awaitResults("NASA videos")
        settle()
        app.screenshot("library-nasa-videos")
        app.click("stock-item-0")
        app.awaitTag("stock-details-get")
        // Time for the preview to resolve and start; the picture is kept for a person to judge.
        Thread.sleep(12_000)
        app.screenshot("library-nasa-video-preview")
        close()

        val media = runBlocking {
            val results = inspect.stockCatalog().search(StockProvider.NASA, StockType.VIDEO, "earth from space", 1, true)
            val sized = results.items.take(12).mapNotNull { item ->
                runCatching { inspect.stockCatalog().fileSize(item) }.getOrNull()?.let { item to it }
            }
            Log.i("Acceptance", "Video sizes: ${sized.joinToString { "${it.first.id}=${it.second}" }}")
            val (item, size) = checkNotNull(sized.minByOrNull { it.second }) { "No video states its size" }
            Log.i("Acceptance", "Downloading ${item.id} of $size bytes")
            inspect.stockDownloader().download(item) {}
        }
        assertEquals(MediaKind.VIDEO, media.kind)
        assertTrue("A video without length or size", media.durationUs > 0 && media.width > 0)
        Log.i("Acceptance", "Video: ${media.name} ${media.width}x${media.height} ${media.durationUs} us")
    }

    private fun offline() {
        try {
            shell("svc wifi disable")
            shell("svc data disable")
            Thread.sleep(5_000)
            suggest("SUN")
            val expected = words(R.string.stock_error_offline)
            app.await("the offline message", 60_000) { note() == expected }
            app.screenshot("library-offline")
        } finally {
            shell("svc wifi enable")
            shell("svc data enable")
        }
    }

    private fun shell(command: String) {
        instrumentation.uiAutomation.executeShellCommand(command).use { descriptor ->
            android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).readBytes()
        }
    }

    private fun note(): String? = compose.onAllNodesWithTag("stock-note").fetchSemanticsNodes()
        .firstOrNull()?.config?.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }

    /** The later suggestions start outside the screen. */
    private fun suggest(name: String) {
        app.awaitTag("stock-suggest-$name")
        compose.onNodeWithTag("stock-suggest-$name").performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun close() {
        compose.onNodeWithTag("stock-details-close").performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun awaitResults(what: String) {
        val verdicts = listOf(
            R.string.stock_error_offline, R.string.stock_error_limit,
            R.string.stock_error_service, R.string.stock_no_results,
        ).map(::words)
        app.await("$what to be listed", 90_000) { app.exists("stock-item-0") || note() in verdicts }
        assertTrue("$what: the screen says \"${note()}\"", app.exists("stock-item-0"))
    }

    /** Lets thumbnails arrive before a picture of the screen is taken. */
    private fun settle() = Thread.sleep(8_000)

    private fun details(picture: String) {
        app.click("stock-item-0")
        app.awaitTag("stock-details-get")
        Thread.sleep(8_000)
        app.screenshot(picture)
        close()
    }

    private fun confirmEnabled(): Boolean {
        val node = compose.onAllNodesWithTag("picker-confirm").fetchSemanticsNodes().firstOrNull() ?: return false
        return !node.config.contains(SemanticsProperties.Disabled)
    }

    /** Services list some files that no longer exist, so the next result is tried after a failure. */
    private fun downloadOneOfThree(): Int {
        for (index in 0 until 3) {
            if (!app.exists("stock-get-$index")) break
            compose.onNodeWithTag("stock-get-$index").performClick()
            // The button is disabled while downloading and until something is selected.
            Thread.sleep(1_500)
            var waited = 0
            while (!confirmEnabled() && waited < 240 && downloading()) {
                Thread.sleep(1_000)
                waited++
            }
            compose.waitForIdle()
            if (confirmEnabled()) return index
            Log.w("Acceptance", "Result $index could not be downloaded")
            app.screenshot("library-download-failed-$index")
        }
        throw AssertionError("None of the first results could be downloaded")
    }

    private fun downloading(): Boolean {
        val label = words(R.string.stock_cancel)
        return compose.onAllNodes(hasContentDescription(label)).fetchSemanticsNodes().isNotEmpty()
    }
}
