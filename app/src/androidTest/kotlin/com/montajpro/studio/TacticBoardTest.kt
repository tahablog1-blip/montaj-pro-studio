package com.montajpro.studio

import android.util.Log
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import com.montajpro.core.model.TrackType
import com.montajpro.studio.support.DeviceSetup
import com.montajpro.studio.support.EditorRobot
import com.montajpro.ui.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A tactics board made from the home screen opens in the studio with both teams on the pitch. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class TacticBoardTest {

    @get:Rule(order = 0)
    val device = DeviceSetup()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app by lazy { EditorRobot(compose) }

    @Test
    fun aBoardOpensInTheStudio() {
        step("80-board-open") {
            app.awaitTag("home-board")
            app.press("home-board")
            app.awaitTag("board-create")
        }
        step("81-board-choose") {
            app.choose("board-home-formation-F4231")
            app.choose("board-away-formation-F352")
            app.choose("board-home-press-HIGH")
            app.choose("board-shape-PORTRAIT")
            app.choose("board-press-line")
        }
        val before = app.projectIds()
        step("82-board-create") {
            app.choose("board-create")
            app.await("the studio", 60_000) { app.exists("tactics-play") }
        }
        step("83-board-check") {
            val id = (app.projectIds() - before).single()
            val board = app.load(id)
            val tactics = board.tracks.filter { it.type == TrackType.TACTIC }
            // 22 players, the ball and the pressing line.
            assertEquals(24, tactics.size)
            assertTrue(board.mainTrack.clips.single().media?.uri.orEmpty().contains("boards/"))
        }
        val id = (app.projectIds() - before).single()
        fun tactics() = app.load(id).tracks.filter { it.type == TrackType.TACTIC }
        step("84-board-grid") {
            app.click("tactics-guides-toggle")
            app.choose("tactics-grid-MEDIUM")
            app.awaitTag("tactics-grid")
        }
        step("85-board-group-lock") {
            app.click("tactics-list")
            app.awaitTag("tactics-multi")
            app.click("tactics-multi")
            app.awaitTag("tactics-group")
            app.choose("tactics-group-all")
            app.choose("tactics-group-lock")
            app.await("every element locked", 30_000) { tactics().all { it.locked } }
        }
        step("86-board-group-unlock") {
            app.choose("tactics-group-unlock")
            app.await("every element unlocked", 30_000) { tactics().none { it.locked } }
            app.click("tactics-group-close")
            app.await("the group panel to close") { !app.exists("tactics-group") }
        }
        step("87-board-new-tools") {
            app.choose("tactics-group-PASSING")
            app.awaitTag("tactics-tool-PASS_CHAIN")
            app.choose("tactics-group-DEFENCE")
            app.awaitTag("tactics-tool-DEF_TRAP")
            app.choose("tactics-group-ATTACK")
            app.awaitTag("tactics-tool-ATT_OVERLOAD")
            app.choose("tactics-group-EXPLAIN")
            app.awaitTag("tactics-tool-EXPLAIN_NOTE")
        }
        step("88-board-library") {
            app.click("tactics-list")
            app.click("tactics-library-save")
            app.clickText(R.string.common_save)
            app.awaitTag("tactics-list")
            app.click("tactics-list")
            app.await("the list to close") { !app.exists("tactics-elements") }
            app.choose("tactics-group-LIBRARY")
            app.await("a saved tactic") { app.existsStartingWith("tactics-library-add-") }
            val before = tactics().size
            app.clickFirstStartingWith("tactics-library-add-")
            app.await("the saved tactic added again", 30_000) { tactics().size == before * 2 }
        }
        step("89-board-png") {
            app.click("tactics-guides-toggle")
            app.choose("tactics-png-drawings")
            app.await("the picture saved", 30_000) { app.existsText(R.string.tactics_png_saved) }
        }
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
