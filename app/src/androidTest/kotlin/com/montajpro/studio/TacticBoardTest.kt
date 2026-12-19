package com.montajpro.studio

import android.util.Log
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import com.montajpro.core.model.TrackType
import com.montajpro.studio.support.DeviceSetup
import com.montajpro.studio.support.EditorRobot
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
            app.click("home-board")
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
