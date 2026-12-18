package com.montajpro.core

import com.montajpro.core.model.MaskShape
import com.montajpro.core.model.Matte
import com.montajpro.core.model.MatteFill
import com.montajpro.core.model.PinPoint
import com.montajpro.core.render.MaskPaths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class MaskPathsTest {
    private val face = Matte(mask = MaskShape.ELLIPSE, maskX = 40, maskY = 30, invert = true, fill = MatteFill.BLUR)

    @Test fun noPathLeavesTheShapeWhereItIs() {
        assertSame(face, MaskPaths.moved(face, emptyList(), 2_000_000))
    }

    @Test fun theShapeMovesWithThePathInPercent() {
        val path = listOf(PinPoint(0, 0, 0), PinPoint(1_000_000, 100, -50))
        val half = MaskPaths.moved(face, path, 500_000)
        assertEquals(45, half.maskX)
        assertEquals(28, half.maskY)
        val end = MaskPaths.moved(face, path, 3_000_000)
        assertEquals(50, end.maskX)
        assertEquals(25, end.maskY)
    }

    @Test fun freehandPointsMoveToo() {
        val drawn = Matte(mask = MaskShape.FREEHAND, points = listOf(10, 10, 20, 10, 15, 20))
        val moved = MaskPaths.moved(drawn, listOf(PinPoint(0, 200, 100)), 0)
        assertEquals(listOf(30, 20, 40, 20, 35, 30), moved.points)
    }
}
