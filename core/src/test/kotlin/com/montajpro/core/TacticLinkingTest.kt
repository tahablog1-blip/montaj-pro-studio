package com.montajpro.core

import com.montajpro.core.tactics.GeometryKey
import com.montajpro.core.tactics.LinkMember
import com.montajpro.core.tactics.LinkShape
import com.montajpro.core.tactics.RunMark
import com.montajpro.core.tactics.TacticGeometry
import com.montajpro.core.tactics.TacticKind
import com.montajpro.core.tactics.TacticLinking
import com.montajpro.core.tactics.TacticRanges
import com.montajpro.core.tactics.TacticSpec
import com.montajpro.core.tactics.TacticTemplate
import com.montajpro.core.tactics.accepts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TacticLinkingTest {
    private val w = 1920
    private val h = 1080

    /** A ring that runs straight from one place to another over [lengthUs]. */
    private fun runner(startUs: Long, lengthUs: Long, from: Pair<Float, Float>, to: Pair<Float, Float>): LinkMember {
        val keys = listOf(
            GeometryKey(0, listOf(from.first, from.second)),
            GeometryKey(lengthUs, listOf(to.first, to.second)),
        )
        val spec = TacticSpec(TacticKind.CIRCLE, listOf(from.first, from.second), keys = keys)
        return LinkMember(startUs, startUs + lengthUs + 1, spec)
    }

    private fun near(a: Float, b: Float) = abs(a - b) < 0.002f

    @Test
    fun aLineFollowsEveryPlayerItJoins() {
        val a = runner(0, 2_000_000, 0.2f to 0.5f, 0.3f to 0.6f)
        val b = runner(0, 2_000_000, 0.6f to 0.5f, 0.7f to 0.4f)
        val c = runner(0, 2_000_000, 0.4f to 0.5f, 0.5f to 0.5f)
        val linked = TacticLinking.join(LinkShape.LINE, listOf(a, b, c), w, h)!!
        val spec = linked.spec
        assertEquals(TacticKind.LINE, spec.kind)
        assertEquals(6, spec.points.size)
        // Left to right: a, c, b.
        val start = TacticGeometry.pointsAt(spec, 0)
        assertTrue(near(start[0], 0.2f) && near(start[2], 0.4f) && near(start[4], 0.6f))
        val middle = TacticGeometry.pointsAt(spec, 1_000_000)
        assertTrue(near(middle[0], 0.25f) && near(middle[1], 0.55f))
        assertTrue(near(middle[4], 0.65f) && near(middle[5], 0.45f))
        val end = TacticGeometry.pointsAt(spec, 1_999_999)
        assertTrue(near(end[0], 0.3f) && near(end[5], 0.4f))
    }

    @Test
    fun aShapeLastsOnlyWhileAllAreOnScreen() {
        val a = runner(0, 3_000_000, 0.2f to 0.5f, 0.3f to 0.5f)
        val b = runner(1_000_000, 4_000_000, 0.6f to 0.5f, 0.7f to 0.5f)
        val linked = TacticLinking.join(LinkShape.MEASURE, listOf(a, b), w, h)!!
        assertEquals(1_000_000, linked.startUs)
        assertEquals(3_000_001, linked.endUs)
        val c = runner(5_000_000, 1_000_000, 0.2f to 0.5f, 0.3f to 0.5f)
        assertNull(TacticLinking.join(LinkShape.MEASURE, listOf(a, c), w, h))
    }

    @Test
    fun anAreaGoesAroundItsCorners() {
        val members = listOf(
            runner(0, 1_000_000, 0.2f to 0.2f, 0.25f to 0.2f),
            runner(0, 1_000_000, 0.4f to 0.4f, 0.45f to 0.4f),
            runner(0, 1_000_000, 0.4f to 0.2f, 0.45f to 0.2f),
            runner(0, 1_000_000, 0.2f to 0.4f, 0.25f to 0.4f),
        )
        val spec = TacticLinking.join(LinkShape.ZONE, members, w, h)!!.spec
        assertEquals(TacticKind.ZONE, spec.kind)
        val p = spec.points.chunked(2)
        // Neighbouring corners never sit across the area from each other.
        for (i in p.indices) {
            val q = p[(i + 1) % p.size]
            assertTrue(abs(p[i][0] - q[0]) < 0.01f || abs(p[i][1] - q[1]) < 0.01f)
        }
        assertNull(TacticLinking.join(LinkShape.ZONE, members.take(2), w, h))
    }

    @Test
    fun anArrowStopsShortOfBothPlayers() {
        val a = runner(0, 1_000_000, 0.2f to 0.5f, 0.2f to 0.5f)
        val b = runner(0, 1_000_000, 0.6f to 0.5f, 0.6f to 0.5f)
        val spec = TacticLinking.join(LinkShape.ARROW, listOf(a, b), w, h)!!.spec
        val p = spec.points
        assertTrue(p[0] > 0.2f && p[2] < 0.6f && p[0] < p[2])
    }

    @Test
    fun aTrailNeverGetsAheadOfThePlayer() {
        val a = runner(500_000, 2_000_000, 0.1f to 0.5f, 0.9f to 0.5f)
        val linked = TacticLinking.run(RunMark.TRAIL, a, w, h)!!
        assertEquals(TacticKind.FREEHAND, linked.spec.kind)
        assertTrue(linked.spec.kind.accepts(linked.spec.points))
        val halfway = TacticGeometry.pointsAt(linked.spec, 1_000_000)
        val xs = halfway.filterIndexed { i, _ -> i % 2 == 0 }
        assertTrue(near(xs.first(), 0.1f))
        assertTrue(near(xs.last(), 0.5f))
        assertTrue(xs.all { it <= 0.501f })
        assertTrue(linked.spec.keys.size <= TacticRanges.MAX_KEYS)
    }

    @Test
    fun aTailKeepsOnlyTheLastMoment() {
        val a = runner(0, 4_000_000, 0.1f to 0.5f, 0.9f to 0.5f)
        val spec = TacticLinking.run(RunMark.TAIL, a, w, h)!!.spec
        val late = TacticGeometry.pointsAt(spec, 3_500_000)
        val xs = late.filterIndexed { i, _ -> i % 2 == 0 }
        // Started 1.6 s before: 0.1 + 0.8 * 1.9 / 4.
        assertTrue(near(xs.first(), 0.1f + 0.8f * 1.9f / 4f))
        assertTrue(near(xs.last(), 0.1f + 0.8f * 3.5f / 4f))
    }

    @Test
    fun aRunArrowStretchesFromWhereHeStarted() {
        val a = runner(0, 2_000_000, 0.1f to 0.5f, 0.9f to 0.5f)
        val spec = TacticLinking.run(RunMark.ARROW, a, w, h)!!.spec
        val early = TacticGeometry.pointsAt(spec, 0)
        val late = TacticGeometry.pointsAt(spec, 1_999_999)
        assertTrue(near(early[0], 0.1f) && near(late[0], 0.1f))
        assertTrue(late[2] > 0.8f && late[2] < 0.9f)
    }

    @Test
    fun somethingThatStandsStillHasNoRun() {
        val still = LinkMember(0, 1_000_000, TacticSpec(TacticKind.CIRCLE, listOf(0.5f, 0.5f)))
        assertNull(TacticLinking.run(RunMark.TRAIL, still, w, h))
    }

    @Test
    fun movingPlaysMove() {
        for (template in TacticTemplate.entries) {
            val specs = template.create(0.5f, 0.5f, w, h)
            assertTrue(template.name, specs.isNotEmpty())
            specs.forEach { assertTrue(template.name, it.kind.accepts(it.points)) }
        }
        for (template in TacticTemplate.entries.filter { it.moving }) {
            val specs = template.create(0.5f, 0.5f, w, h)
            assertTrue(template.name, specs.count { it.keys.size >= 2 } >= 2)
        }
    }
}
