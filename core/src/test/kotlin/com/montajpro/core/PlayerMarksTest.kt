package com.montajpro.core

import com.montajpro.core.graphics.Fill
import com.montajpro.core.graphics.Group
import com.montajpro.core.graphics.Node
import com.montajpro.core.graphics.Shape
import com.montajpro.core.graphics.ShapeNode
import com.montajpro.core.tactics.PlayerMark
import com.montajpro.core.tactics.PlayerMarks
import com.montajpro.core.tactics.RingStyle
import com.montajpro.core.tactics.GeometryKey
import com.montajpro.core.tactics.TacticEngine
import com.montajpro.core.tactics.TacticLoop
import com.montajpro.core.tactics.TacticShot
import com.montajpro.core.tactics.TacticTool
import com.montajpro.core.tracking.ArrayPicture
import com.montajpro.core.tracking.Detection
import com.montajpro.core.tracking.FilmPoint
import com.montajpro.core.tracking.FrameShare
import com.montajpro.core.tracking.PlayerDetector
import com.montajpro.core.tracking.Region
import com.montajpro.core.tracking.TrackBox
import com.montajpro.core.tracking.Place
import com.montajpro.core.tracking.TrackBinding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun aRingOnAPlayerPassesBehindHisLegsAndLeavesHisBootsClear() {
        for (mark in PlayerMark.entries) {
            val free = PlayerMarks.apply(ring, mark)
            val held = free.copy(keys = listOf(GeometryKey(0L, free.points)))
            val nodes = flat(TacticEngine.scene(listOf(TacticShot(held, 2_000_000, 5_000_000)), 1920, 1080).nodes)
                .filterIsInstance<ShapeNode>()
            val outlines = nodes.filter { it.stroke != null && (it.shape is Shape.Oval || it.shape is Shape.Arc) }
            assertTrue("$mark draws no ring", outlines.isNotEmpty())
            for (node in outlines) {
                val arc = node.shape as? Shape.Arc
                assertTrue("$mark has a whole ring over his legs", arc != null)
                // The far side, straight up from the middle, is left out.
                val from = arc!!.start
                val to = arc.start + arc.sweep
                assertTrue("$mark crosses the far side", from > -90f && to < 270f)
            }
            if (mark != PlayerMark.SPOTLIGHT) assertFalse(nodes.any { it.fill != null && it.shape is Shape.Oval })
        }
        // A ring on its own, not on a player, stays whole.
        val whole = flat(TacticEngine.scene(listOf(TacticShot(ring, 2_000_000, 5_000_000)), 1920, 1080).nodes)
        assertTrue(whole.any { it is ShapeNode && it.shape is Shape.Oval && it.stroke != null })
    }

    @Test
    fun neighboursShareOneLookAtTheFrame() {
        val picture = ArrayPicture(640, 360, IntArray(640 * 360))
        val people = listOf(TrackBox(300f, 200f, 12f, 30f), TrackBox(330f, 205f, 12f, 30f), TrackBox(600f, 60f, 12f, 30f))
        var looks = 0
        val share = FrameShare(PlayerDetector { _, region ->
            looks++
            people.filter { it.cx in region.left..(region.left + region.width) && it.cy in region.top..(region.top + region.height) }
                .map { Detection(it, 0.9f) }
        })
        val first = share.detect(picture, Region(250f, 160f, 60f, 80f))
        val second = share.detect(picture, Region(275f, 165f, 80f, 80f))
        assertEquals(1, looks)
        assertEquals(listOf(people[0]), first.map { it.box })
        assertEquals(setOf(people[0], people[1]), second.map { it.box }.toSet())
        // Far away needs a look of its own, and a new frame forgets the old looks.
        share.detect(picture, Region(560f, 20f, 80f, 80f))
        assertEquals(2, looks)
        share.newFrame()
        share.detect(picture, Region(260f, 160f, 80f, 80f))
        assertEquals(3, looks)
    }
}
