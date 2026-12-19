package com.montajpro.core

import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType
import com.montajpro.core.tactics.BoardSetup
import com.montajpro.core.tactics.BoardShape
import com.montajpro.core.tactics.Formation
import com.montajpro.core.tactics.MarkerGlyph
import com.montajpro.core.tactics.PitchLayout
import com.montajpro.core.tactics.PressLevel
import com.montajpro.core.tactics.TacticBoard
import com.montajpro.core.tactics.TacticBoardBuilder
import com.montajpro.core.tactics.TacticKind
import com.montajpro.core.tactics.TacticTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TacticBoardTest {

    @Test fun `every formation puts ten players in the field and a keeper in goal`() {
        for (formation in Formation.entries) {
            assertEquals(formation.label, 10, formation.outfield)
            val players = TacticBoard.players(formation, PressLevel.MID)
            assertEquals(11, players.size)
            assertEquals(1, players.count { it.keeper })
            val keeper = players.single { it.keeper }
            assertTrue("the keeper stands behind everyone", players.filterNot { it.keeper }.all { it.along > keeper.along })
            // The digits of the name count the players of each line.
            assertEquals(formation.label, formation.lines.joinToString("-") { it.size.toString() })
        }
    }

    @Test fun `no two players of a team stand on the same spot`() {
        for (formation in Formation.entries) {
            val spots = TacticBoard.players(formation, PressLevel.MID).map { it.along to it.across }
            assertEquals(formation.label, spots.size, spots.toSet().size)
        }
    }

    @Test fun `a higher press moves the back and front lines up the pitch`() {
        fun front(level: PressLevel) = TacticBoard.players(Formation.F433, level).maxOf { it.along }
        fun back(level: PressLevel) = TacticBoard.players(Formation.F433, level).filterNot { it.keeper }.minOf { it.along }
        assertTrue(front(PressLevel.LOW) < front(PressLevel.MID) && front(PressLevel.MID) < front(PressLevel.HIGH))
        assertTrue(back(PressLevel.LOW) < back(PressLevel.MID) && back(PressLevel.MID) < back(PressLevel.HIGH))
    }

    @Test fun `the opponent faces the other way from the other half`() {
        val home = TacticBoard.players(Formation.F442, PressLevel.LOW)
        val away = home.map(TacticBoard::mirrored)
        home.zip(away).forEach { (h, a) ->
            assertEquals(1f, h.along + a.along, 1e-6f)
            assertEquals(1f, h.across + a.across, 1e-6f)
        }
        assertTrue(away.single { it.keeper }.along > 0.9f)
    }

    @Test fun `every player stands on the drawn pitch whatever its shape`() {
        for (shape in BoardShape.entries) {
            val area = PitchLayout.area(shape)
            assertTrue(area.left >= 0f && area.right <= 1f && area.top >= 0f && area.bottom <= 1f)
            val specs = TacticBoard.specs(BoardSetup(shape = shape, homePress = PressLevel.HIGH, awayPress = PressLevel.HIGH))
            for (spec in specs.filter { it.kind == TacticKind.MARKER }) {
                val (x, y) = spec.points
                assertTrue("$shape x=$x", x >= area.left && x <= area.right)
                assertTrue("$shape y=$y", y >= area.top && y <= area.bottom)
            }
        }
    }

    @Test fun `the pitch keeps its real proportions on the screen`() {
        for (shape in BoardShape.entries) {
            val area = PitchLayout.area(shape)
            val longPx = if (area.vertical) area.height * shape.height else area.width * shape.width
            val shortPx = if (area.vertical) area.width * shape.width else area.height * shape.height
            assertEquals(shape.name, PitchLayout.LENGTH_M / PitchLayout.WIDTH_M, longPx / shortPx, 0.01f)
        }
    }

    @Test fun `on a tall board the home team attacks upwards`() {
        val (_, homeGoal) = PitchLayout.toFrame(BoardShape.PORTRAIT, 0f, 0.5f)
        val (_, awayGoal) = PitchLayout.toFrame(BoardShape.PORTRAIT, 1f, 0.5f)
        assertTrue(homeGoal > awayGoal)
    }

    @Test fun `a board of two named teams holds 22 numbered players, the ball and two titles`() {
        val setup = BoardSetup(homeName = "الأهلي", awayName = "الزمالك", pressLine = true)
        val specs = TacticBoard.specs(setup)
        val players = specs.filter { it.kind == TacticKind.MARKER && it.glyph == MarkerGlyph.STEP }
        assertEquals(22, players.size)
        assertTrue(players.all { it.number.isNotBlank() })
        assertEquals(2, players.count { it.number == "1" })
        assertEquals(11, players.count { it.style.color == setup.homeColor || it.style.color == BoardSetup.KEEPER_HOME })
        assertEquals(1, specs.count { it.glyph == MarkerGlyph.BALL && it.kind == TacticKind.MARKER })
        assertEquals(1, specs.count { it.kind == TacticKind.LINE })
        assertEquals(listOf("الأهلي", "الزمالك"), specs.filter { it.kind == TacticKind.LABEL }.map { it.text })
    }

    @Test fun `one team alone leaves the other side of the pitch empty`() {
        val specs = TacticBoard.specs(BoardSetup(bothTeams = false, ball = false, awayName = "B"))
        assertEquals(11, specs.size)
    }

    @Test fun `a new board is the pitch for its whole length with every player on a layer of his own`() {
        val e = editor()
        val pitch = MediaRef("file:///boards/pitch.png", "pitch.png", MediaKind.IMAGE, 0, 1920, 1080)
        val setup = BoardSetup(durationUs = 20_000_000)
        val board = TacticBoardBuilder(e).build(Project("b", "board", aspect = AspectRatio.R16_9), pitch, setup)
        assertEquals(1, board.mainTrack.clips.size)
        assertEquals(20_000_000L, board.mainTrack.clips.single().durationUs)
        val tactics = board.tracks.filter { it.type == TrackType.TACTIC }
        assertEquals(TacticBoard.specs(setup).size, tactics.size)
        assertTrue(tactics.all { it.clips.single().startUs == 0L && it.clips.single().durationUs == 20_000_000L })
    }

    @Test fun `the numbered player tool makes a numbered disc`() {
        val spec = TacticTool.PLAYER_TOKEN.create(0.5f, 0.5f, 1920, 1080)
        assertEquals(TacticKind.MARKER, spec.kind)
        assertEquals(MarkerGlyph.STEP, spec.glyph)
        assertEquals("10", spec.number)
    }
}
