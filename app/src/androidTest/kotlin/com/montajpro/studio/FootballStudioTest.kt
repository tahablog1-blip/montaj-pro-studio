package com.montajpro.studio

import android.content.ContentUris
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.MediaStore
import android.util.Log
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.montajpro.core.graphics.EnterMotion
import com.montajpro.core.graphics.GraphicCategory
import com.montajpro.core.graphics.TextField
import com.montajpro.core.model.Clip
import com.montajpro.core.model.TrackType
import com.montajpro.studio.support.DeviceSetup
import com.montajpro.studio.support.EditorRobot
import com.montajpro.studio.support.ExportedVideo
import com.montajpro.studio.support.TestMedia
import com.montajpro.studio.support.isGreen
import com.montajpro.studio.support.isRed
import com.montajpro.ui.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val HOME = "الصقور"
private const val AWAY = "النمور"
private const val TITLE = "قمة الجولة"
private const val SAVED = "تصميمي"

/** How much of the band where a score bar sits is no longer the clip's own plain colour. */
private fun Bitmap.drawnOver(plain: (Int) -> Boolean): Int {
    var count = 0
    for (y in height * 55 / 100 until height * 85 / 100 step 2) {
        for (x in 0 until width step 2) if (!plain(getPixel(x, y))) count++
    }
    return count
}

/**
 * The football graphics studio used the way a person would: the match is typed once, a design is
 * added over the video and changed, a summary is built and undone, and the exported file is looked at.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class FootballStudioTest {

    @get:Rule(order = 0)
    val device = DeviceSetup()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app by lazy { EditorRobot(compose) }
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private lateinit var projectId: String

    @Test
    fun footballStudio() {
        step("40-start") { createProject() }
        step("41-browse") { browse() }
        step("42-match") { matchData() }
        step("43-add") { addScoreBar() }
        step("44-edit") { editGraphic() }
        step("45-highlights") { highlights() }
        step("46-export") { export() }
        step("47-verify-output") { verifyOutput() }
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
        app.pick(TestMedia.A, TestMedia.B)
        app.awaitTag("timeline")
        projectId = (app.projectIds() - before).single()
        app.zoomOut(2)
        app.await("two clips") { app.clips("VIDEO").size == 2 }
        app.awaitPreview()
    }

    private fun graphics(): List<Clip> =
        app.load(projectId).tracks.filter { it.type == TrackType.GRAPHIC }.flatMap { it.clips }

    private fun showCard(id: String) {
        compose.onNodeWithTag("fb-grid").performScrollToNode(hasTestTag("fb-card-$id"))
        compose.waitForIdle()
    }

    /** Scrolls the grid until something in it is really on screen: a click outside does nothing. */
    private fun reveal(tag: String) {
        compose.onNodeWithTag("fb-grid").performScrollToNode(hasTestTag(tag))
        compose.onNodeWithTag(tag).performScrollTo()
        compose.waitForIdle()
    }

    private fun press(tag: String) {
        reveal(tag)
        app.click(tag)
    }

    private fun tab(name: String) {
        compose.onNodeWithTag("fb-tabs").performScrollToNode(hasTestTag("fb-tab-$name"))
        app.click("fb-tab-$name")
        app.await("the $name tab") { app.isSelected("fb-tab-$name") }
    }

    /**
     * The moving thumbnails need a moment to draw before a picture of them is worth keeping. Their
     * loop waits on the test's own clock, which stands still unless it is moved along.
     */
    private fun settle() = repeat(15) {
        Thread.sleep(100)
        compose.mainClock.advanceTimeBy(100)
    }

    private fun browse() {
        app.tool("football")
        app.awaitTag("football-studio")
        app.awaitTag("fb-grid")
        app.awaitTag("fb-card-score.wings")
        settle()
        app.screenshot("football-featured")
        showCard("score.bar")

        GraphicCategory.entries.forEach { category ->
            tab(category.name)
            app.awaitTag("fb-count")
            settle()
            app.screenshot("football-tab-${category.name.lowercase()}")
        }

        // A search looks through every kind of design.
        tab("featured")
        compose.onNodeWithTag("fb-search").performTextInput("شريط")
        compose.waitForIdle()
        showCard("score.bar")
        settle()
        app.screenshot("football-search")

        // Choosing a tab puts the keyboard away, so that it does not stay over the designs.
        tab("featured")
        app.await("the keyboard to close") { !app.keyboardVisible() }

        // Styles are folded away until asked for.
        press("fb-filters")
        compose.onNodeWithTag("fb-style-NEON").performScrollTo().performClick()
        compose.waitForIdle()
        app.screenshot("football-filters")
        compose.onNodeWithTag("fb-style-all").performScrollTo().performClick()
        press("fb-filters")
        app.await("the styles to fold away") { !app.exists("fb-style-all") }

        press("fb-favorite-score.bar")
        tab("favorites")
        app.awaitTag("fb-card-score.bar")
        reveal("fb-add-score.bar")
        settle()
        app.screenshot("football-favorites")
        tab("featured")

        // One design large, then two side by side.
        press("fb-compare-score.bar")
        press("fb-compare-event.burst")
        app.awaitTag("fb-detail")
        settle()
        app.screenshot("football-compare")
        app.click("fb-detail-close")
        app.await("the grid again") { !app.exists("fb-detail") }
    }

    private fun matchData() {
        app.click("fb-open-match")
        app.awaitTag("fb-match")
        compose.onNodeWithTag("fb-competition").performTextReplacement("الدوري التجريبي")
        compose.onNodeWithTag("fb-match-list").performScrollToNode(hasTestTag("fb-home-name"))
        compose.onNodeWithTag("fb-home-name").performTextReplacement(HOME)
        compose.onNodeWithTag("fb-match-list").performScrollToNode(hasTestTag("fb-home-score-plus"))
        app.click("fb-home-score-plus")
        app.click("fb-home-score-plus")
        compose.onNodeWithTag("fb-match-list").performScrollToNode(hasTestTag("fb-away-name"))
        compose.onNodeWithTag("fb-away-name").performTextReplacement(AWAY)
        compose.onNodeWithTag("fb-match-list").performScrollToNode(hasTestTag("fb-away-score-plus"))
        app.click("fb-away-score-plus")
        app.screenshot("football-match")
        app.click("fb-match-done")
        app.awaitSaved(projectId, "the match") { project ->
            val match = project.match
            match.home.name == HOME && match.home.score == 2 && match.away.name == AWAY && match.away.score == 1
        }
        app.awaitTag("fb-grid")
    }

    private fun addScoreBar() {
        tab("featured")
        reveal("fb-add-score.bar")
        settle()
        app.screenshot("football-featured-with-match")
        app.click("fb-add-score.bar")
        app.await("the studio to close") { !app.exists("football-studio") }
        app.awaitSaved(projectId, "the graphic") { graphics().size == 1 }
        app.await("the graphic on the timeline") { app.exists("clip-GRAPHIC-0") }
        assertEquals("score.bar", graphics().single().graphic?.template)
        // It plays once when added.
        Thread.sleep(6_000)
    }

    private fun openPanelTab(name: String) {
        app.click("graphic-tab-$name")
        compose.waitForIdle()
    }

    private fun editGraphic() {
        app.goToStart()
        app.click("clip-GRAPHIC-0")
        app.tool("edit-graphic")
        app.awaitTag("graphic-panel")
        app.screenshot("football-panel-content")

        compose.onNodeWithTag("graphic-text-${TextField.COMPETITION.name}").performScrollTo().performTextInput(TITLE)
        app.awaitSaved(projectId, "the words") {
            graphics().single().graphic?.texts?.get(TextField.COMPETITION) == TITLE
        }

        openPanelTab("LOOK")
        app.screenshot("football-panel-look")
        openPanelTab("LAYOUT")
        app.screenshot("football-panel-layout")
        openPanelTab("MOTION")
        compose.onNodeWithTag("graphic-enter-${EnterMotion.FADE.name}").performScrollTo().performClick()
        app.awaitSaved(projectId, "the entrance") { graphics().single().graphic?.enter == EnterMotion.FADE }
        app.screenshot("football-panel-motion")
        Thread.sleep(6_000)
        keepDesign()
        savePicture()
        app.click("graphic-close")
        app.await("the panel to close") { !app.exists("graphic-panel") }
        app.tool("deselect")
    }

    private fun awaitText(text: String) {
        app.await("'$text'") { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun keepDesign() {
        app.click("graphic-save")
        compose.onNode(hasSetTextAction()).performTextReplacement(SAVED)
        compose.onNodeWithText(compose.activity.getString(R.string.common_save)).performClick()
        awaitText(compose.activity.getString(R.string.fb_saved_mine))
    }

    /** The graphic alone, saved to the gallery with nothing behind it. */
    private fun savePicture() {
        app.click("graphic-png")
        awaitText(compose.activity.getString(R.string.fb_png_saved))
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val id = context.contentResolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
            arrayOf("montaj_graphic_%"),
            "${MediaStore.MediaColumns._ID} DESC",
        )?.use { if (it.moveToFirst()) it.getLong(0) else null }
        val uri = ContentUris.withAppendedId(collection, checkNotNull(id) { "No picture in the gallery" })
        val picture = checkNotNull(context.contentResolver.openInputStream(uri)).use { BitmapFactory.decodeStream(it) }
        app.save("football-saved-png", picture)
        assertEquals("The ground is not transparent", 0, picture.getPixel(2, 2) ushr 24)
        var solid = 0
        for (y in 0 until picture.height step 4) {
            for (x in 0 until picture.width step 4) if (picture.getPixel(x, y) ushr 24 > 200) solid++
        }
        assertTrue("Nothing drawn in the picture: $solid", solid > 200)
    }

    private fun highlights() {
        app.goToStart()
        app.tool("football")
        app.awaitTag("fb-grid")
        tab("mine")
        awaitText(SAVED)
        app.screenshot("football-mine")
        tab("featured")
        app.click("fb-open-highlights")
        app.awaitTag("fb-highlights")
        settle()
        app.screenshot("football-highlights")
        compose.onNodeWithTag("fb-highlights-add").performClick()
        app.await("the studio to close") { !app.exists("football-studio") }
        app.awaitSaved(projectId, "the summary") { graphics().size == 10 }
        app.screenshot("football-highlights-added")
        // The whole summary is one step to take back.
        app.click("editor-undo")
        app.awaitSaved(projectId, "the undo") { graphics().size == 1 }
    }

    private fun export() {
        app.click("editor-export")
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
        assertTrue("No TikTok button after the export", app.exists("export-share-tiktok"))
        assertTrue("No YouTube button after the export", app.exists("export-share-youtube"))
    }

    private fun verifyOutput() {
        val video = checkNotNull(ExportedVideo.newest(context)) { "Nothing in Movies/MontajPro" }
        val during = video.frame(2.0)
        app.save("football-frame-2000ms", during)
        // The score bar sits in the lower part of an upright video; the first clip is plain red.
        val drawn = during.drawnOver { it.isRed() }
        assertTrue("The graphic is not in the exported file: $drawn", drawn > 600)
        // After the graphic's time the second clip, plain green, is untouched.
        val after = video.frame(5.0)
        app.save("football-frame-5000ms", after)
        val left = after.drawnOver { it.isGreen() }
        assertTrue("The graphic outlived its time: $left", left < 100)
    }
}
