package com.montajpro.core

import com.montajpro.core.tactics.AutoPlan
import com.montajpro.core.tactics.AutoTactics
import com.montajpro.core.tactics.GeometryKey
import com.montajpro.core.tactics.LinkMember
import com.montajpro.core.tactics.TacticGeometry
import com.montajpro.core.tactics.TacticKind
import com.montajpro.core.tactics.TacticLinking
import com.montajpro.core.tactics.TacticSpec
import com.montajpro.core.tactics.TacticStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AutoTacticsTest {
    private val w = 1920
    private val h = 1080
    private val blue = 0xFF3A86FF.toInt()

    /** A ring that moves by [dx] over two seconds. */
    private fun ring(x: Float, y: Float, dx: Float = 0.05f, lengthUs: Long = 2_000_000, colour: Int = blue): LinkMember {
        val keys = listOf(GeometryKey(0, listOf(x, y)), GeometryKey(lengthUs, listOf(x + dx, y)))
        val spec = TacticSpec(TacticKind.CIRCLE, listOf(x, y), style = TacticStyle(color = colour), keys = keys)
        return LinkMember(0, lengthUs + 1, spec)
    }

    /** A 4-4-2 attacking to the left, so its own goal is on the right. */
    private val team = listOf(
        ring(0.80f, 0.30f), ring(0.82f, 0.45f), ring(0.81f, 0.60f), ring(0.79f, 0.75f),
        ring(0.60f, 0.25f), ring(0.62f, 0.42f), ring(0.61f, 0.58f), ring(0.60f, 0.78f),
        ring(0.40f, 0.45f), ring(0.42f, 0.60f),
    )

    private fun xs(points: List<Float>) = points.filterIndexed { i, _ -> i % 2 == 0 }

    @Test
    fun theBackLineJoinsTheFourDeepest() {
        val made = AutoTactics.plan(AutoPlan.BACK_LINE, team, null, null, ownGoalRight = true, w, h)
        assertEquals(1, made.size)
        val line = made.first().spec
        assertEquals(TacticKind.LINE, line.kind)
        assertEquals(8, line.points.size)
        assertTrue(xs(TacticGeometry.pointsAt(line, 0)).all { it > 0.75f })
        // It moves with them.
        assertTrue(xs(TacticGeometry.pointsAt(line, 1_999_999)).all { it > 0.82f })
    }

    @Test
    fun theOtherWayRoundTheBackLineIsOnTheLeft() {
        val made = AutoTactics.plan(AutoPlan.BACK_LINE, team, null, null, ownGoalRight = false, w, h)
        assertTrue(xs(made.single().spec.points).all { it < 0.65f })
    }

    @Test
    fun theUnitsAreThreeLinesFromBackToFront() {
        val made = AutoTactics.plan(AutoPlan.UNITS, team, null, null, ownGoalRight = true, w, h)
        assertEquals(3, made.size)
        assertTrue(made.all { it.spec.kind == TacticKind.LINE })
        val middles = made.map { xs(it.spec.points).average() }
        assertTrue(middles[0] > middles[1] && middles[1] > middles[2])
    }

    @Test
    fun theShapeGoesRoundTheOutsideOnly() {
        val zone = AutoTactics.plan(AutoPlan.SHAPE, team, null, null, ownGoalRight = true, w, h).single().spec
        assertEquals(TacticKind.ZONE, zone.kind)
        val corners = zone.points.size / 2
        assertTrue(corners in 3 until team.size)
        // The midfielder in the middle is not a corner.
        val inner = 0.62f to 0.42f
        val points = zone.points
        assertTrue((0 until corners).none { abs(points[it * 2] - inner.first) < 0.001f && abs(points[it * 2 + 1] - inner.second) < 0.001f })
    }

    @Test
    fun theManOnTheBallGetsPassesAndATail() {
        val ball = ring(0.405f, 0.47f, colour = 0xFFFFFFFF.toInt())
        val made = AutoTactics.plan(AutoPlan.BALL_OPTIONS, team, ball, null, ownGoalRight = true, w, h)
        val arrows = made.filter { it.spec.kind == TacticKind.ARROW }
        assertEquals(AutoTactics.PASSES, arrows.size)
        // Every pass starts at the forward nearest the ball.
        assertTrue(arrows.all { abs(it.spec.points[0] - 0.40f) < 0.06f && abs(it.spec.points[1] - 0.45f) < 0.08f })
        assertEquals(1, made.count { it.spec.kind == TacticKind.FREEHAND })
    }

    @Test
    fun aPressSendsTheNearestAtTheOpponent() {
        val rival = ring(0.50f, 0.50f, colour = 0xFFE5383B.toInt())
        val made = AutoTactics.plan(AutoPlan.PRESS, team, null, rival, ownGoalRight = true, w, h)
        assertEquals(AutoTactics.PRESSERS, made.count { it.spec.kind == TacticKind.ARROW })
        assertEquals(1, made.count { it.spec.kind == TacticKind.ZONE })
        assertTrue(made.all { it.spec.style.color == AutoTactics.PRESS_COLOUR })
    }

    @Test
    fun oneLostEarlyDoesNotSpoilTheLine() {
        val lost = ring(0.83f, 0.52f, lengthUs = 100_000)
        val made = AutoTactics.plan(AutoPlan.BACK_LINE, team + lost, null, null, ownGoalRight = true, w, h)
        val line = made.single()
        assertTrue(line.endUs - line.startUs > 1_000_000)
    }

    @Test
    fun someoneOnTheTouchlineIsLeftOut() {
        // The side as a wide shot shows it, with a man in front of the advertising boards.
        val side = team.map { val (x, y) = TacticLinking.anchor(it.spec, 0); ring(0.45f + (x - 0.6f) * 0.6f, 0.6f + (y - 0.5f) * 0.5f) }
        val stray = ring(0.03f, 0.12f)
        val made = AutoTactics.plan(AutoPlan.SHAPE, side + stray, null, null, ownGoalRight = true, w, h)
        val xs = xs(made.single().spec.points)
        assertTrue(xs.all { it > 0.2f })
    }

    @Test
    fun theFullAnalysisHasAllItsParts() {
        val ball = ring(0.405f, 0.47f)
        val made = AutoTactics.plan(AutoPlan.FULL, team, ball, null, ownGoalRight = true, w, h)
        assertEquals(1, made.count { it.spec.kind == TacticKind.ZONE })
        assertEquals(3, made.count { it.spec.kind == TacticKind.LINE })
        assertEquals(AutoTactics.PASSES, made.count { it.spec.kind == TacticKind.ARROW })
    }
}
