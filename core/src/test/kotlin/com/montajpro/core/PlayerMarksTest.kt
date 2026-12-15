package com.montajpro.core

import com.montajpro.core.graphics.Fill
import com.montajpro.core.graphics.Group
import com.montajpro.core.graphics.Node
import com.montajpro.core.graphics.ShapeNode
import com.montajpro.core.tactics.PlayerMark
import com.montajpro.core.tactics.PlayerMarks
import com.montajpro.core.tactics.RingStyle
import com.montajpro.core.tactics.TacticEngine
import com.montajpro.core.tactics.TacticLoop
import com.montajpro.core.tactics.TacticShot
import com.montajpro.core.tactics.TacticTool
import com.montajpro.core.tracking.FilmPoint
import com.montajpro.core.tracking.Place
import com.montajpro.core.tracking.TrackBinding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerMarksTest {
    private val ring = TacticTool.PLAYER_RING.create(0.5f, 0.5f, 1920, 1080)
        .let { it.copy(style = it.style.copy(color = 0xFF3A86FF.toInt())) }

    @Test
    fun eachMarkIsKnownAgainAndKeepsTheColour() {
        for (mark in PlayerMark.entries) {
            val marked = PlayerMarks.apply(ring, mark)
            assertEquals(mark, PlayerMarks.of(marked))
            assertEquals(ring.style.color, marked.style.color)
            assertEquals(ring.points, marked.points)
        }
        assertEquals(TacticLoop.PULSE, PlayerMarks.apply(ring, PlayerMark.PULSE).motion.loop)
        assertEquals(RingStyle.SPOTLIGHT, PlayerMarks.apply(ring, PlayerMark.SPOTLIGHT).ring)
    }

    @Test
    fun onlyRingsAreMarked() {
        val arrow = TacticTool.entries.first { it.kind != ring.kind }.create(0.2f, 0.2f, 1920, 1080)
        assertEquals(arrow, PlayerMarks.apply(arrow, PlayerMark.SPOTLIGHT))
        assertNull(PlayerMarks.of(arrow))
    }

    private fun flat(nodes: List<Node>): List<Node> = nodes.flatMap { if (it is Group) flat(it.children) else listOf(it) }

    @Test
    fun theSpotlightDrawsABeamAndAPool() {
        val spot = PlayerMarks.apply(ring, PlayerMark.SPOTLIGHT)
        val plain = PlayerMarks.apply(ring, PlayerMark.PLAIN)
        fun drawn(spec: com.montajpro.core.tactics.TacticSpec) =
            flat(TacticEngine.scene(listOf(TacticShot(spec, 2_000_000, 5_000_000)), 1920, 1080).nodes)
        val lit = drawn(spot)
        assertTrue(lit.any { it is ShapeNode && it.fill is Fill.Linear })
        assertTrue(lit.size >= drawn(plain).size + 5)
    }

    private fun points(count: Int) = (0 until count).map {
        FilmPoint(it * 100_000L, Place(0.5f, 0.4f), Place(0.5f, 0.5f))
    }

    @Test
    fun aGuessAtTheEndIsLeftOut() {
        val kept = TrackBinding.trusted(points(30), listOf(2_200_000L..2_900_000L), 100_000)
        assertEquals(2_100_000L, kept.last().filmUs)
        assertEquals(0L, kept.first().filmUs)
    }

    @Test
    fun aLongGuessInTheMiddleEndsTheRing() {
        val kept = TrackBinding.trusted(points(40), listOf(1_000_000L..2_000_000L), 100_000)
        assertEquals(900_000L, kept.last().filmUs)
    }

    @Test
    fun aShortGuessInTheMiddleIsKept() {
        val kept = TrackBinding.trusted(points(40), listOf(1_000_000L..1_300_000L), 100_000)
        assertEquals(40, kept.size)
    }

    @Test
    fun aGuessAtTheStartIsLeftOut() {
        val kept = TrackBinding.trusted(points(40), listOf(0L..500_000L), 100_000)
        assertEquals(600_000L, kept.first().filmUs)
    }
}
