package com.montajpro.core

import com.montajpro.core.tactics.AlignEdge
import com.montajpro.core.tactics.GridStep
import com.montajpro.core.tactics.TacticArrange
import com.montajpro.core.tactics.TacticEditing
import com.montajpro.core.tactics.TacticTool
import org.junit.Assert.assertEquals
import org.junit.Test

class TacticArrangeTest {

    @Test fun `grid cells are square on a wide picture`() {
        val (x, y) = TacticArrange.cell(GridStep.MEDIUM, 1920, 1080)
        assertEquals(x * 1920, y * 1080, 1e-3f)
        assertEquals(0f to 0f, TacticArrange.cell(GridStep.OFF, 1920, 1080))
    }

    @Test fun `a dragged element lands with its first point on the grid`() {
        val cell = 0.1f to 0.1f
        val (dx, dy) = TacticArrange.snapped(0.33f to 0.47f, 0.12f, -0.04f, cell)
        assertEquals(0.5f, 0.33f + dx, 1e-5f)
        assertEquals(0.4f, 0.47f + dy, 1e-5f)
        // With the grid off the finger's movement is kept.
        assertEquals(0.12f to -0.04f, TacticArrange.snapped(0.33f to 0.47f, 0.12f, -0.04f, 0f to 0f))
    }

    @Test fun `lining up to the left brings every middle to the leftmost`() {
        val centres = listOf(0.2f to 0.1f, 0.5f to 0.4f, 0.8f to 0.9f)
        val moves = TacticArrange.align(centres, AlignEdge.LEFT)
        centres.zip(moves).forEach { (c, m) -> assertEquals(0.2f, c.first + m.first, 1e-6f); assertEquals(0f, m.second) }
        val middle = TacticArrange.align(centres, AlignEdge.CENTRE_Y)
        centres.zip(middle).forEach { (c, m) -> assertEquals(0.5f, c.second + m.second, 1e-6f) }
    }

    @Test fun `spreading keeps the ends and the order and spaces the rest evenly`() {
        val centres = listOf(0.9f to 0f, 0.1f to 0f, 0.3f to 0f, 0.4f to 0f)
        val moves = TacticArrange.distribute(centres, across = true)
        val after = centres.zip(moves).map { (c, m) -> c.first + m.first }
        assertEquals(0.9f, after[0], 1e-6f)
        assertEquals(0.1f, after[1], 1e-6f)
        assertEquals(0.3666667f, after[2], 1e-5f)
        assertEquals(0.6333333f, after[3], 1e-5f)
        // Two elements have nothing between them to spread.
        assertEquals(listOf(0f to 0f, 0f to 0f), TacticArrange.distribute(centres.take(2), across = true))
    }

    @Test fun `the middle of an element follows it when it moves`() {
        val spec = TacticTool.ARROW_PASS.create(0.5f, 0.5f, 1920, 1080)
        val (cx, cy) = TacticArrange.centre(spec, 0)
        val moved = TacticEditing.moveBy(spec, 0.1f, 0.05f, 0)
        val (mx, my) = TacticArrange.centre(moved, 0)
        assertEquals(cx + 0.1f, mx, 1e-5f)
        assertEquals(cy + 0.05f, my, 1e-5f)
    }
}
