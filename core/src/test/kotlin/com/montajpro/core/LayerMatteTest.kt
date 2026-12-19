package com.montajpro.core

import com.montajpro.core.engine.EditResult
import com.montajpro.core.model.KeyMode
import com.montajpro.core.model.MaskShape
import com.montajpro.core.model.Matte
import com.montajpro.core.render.LayerMatte
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LayerMatteTest {

    private fun inside(poly: FloatArray, x: Float, y: Float): Boolean {
        var odd = false
        var j = poly.size / 2 - 1
        for (i in 0 until poly.size / 2) {
            val xi = poly[i * 2]; val yi = poly[i * 2 + 1]
            val xj = poly[j * 2]; val yj = poly[j * 2 + 1]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) odd = !odd
            j = i
        }
        return odd
    }

    @Test
    fun noShapeHasNoOutline() {
        assertNull(LayerMatte.outline(Matte(), 100f, 100f))
    }

    @Test
    fun heartAndStarStayInTheirBoxAndKeepTheMiddle() {
        for (shape in listOf(MaskShape.HEART, MaskShape.STAR, MaskShape.ELLIPSE, MaskShape.RECTANGLE)) {
            val m = Matte(mask = shape, maskX = 50, maskY = 50, maskWidth = 100, maskHeight = 100)
            val poly = LayerMatte.outline(m, 200f, 100f)
            assertNotNull(poly)
            poly!!
            for (i in 0 until poly.size / 2) {
                assertTrue("$shape x", poly[i * 2] in -0.5f..200.5f)
                assertTrue("$shape y", poly[i * 2 + 1] in -2f..102f)
            }
            assertTrue("$shape keeps the middle", inside(poly, 100f, 55f))
            assertFalse("$shape drops the corner", inside(poly, 1f, 1f) && shape != MaskShape.RECTANGLE)
        }
    }

    @Test
    fun heartPointsDownAndStarPointsUp() {
        val heart = LayerMatte.outline(Matte(mask = MaskShape.HEART, maskWidth = 100, maskHeight = 100), 100f, 100f)!!
        // The bottom middle is the point of the heart; a little above it is inside, the dip at the top is not.
        assertTrue(inside(heart, 50f, 90f))
        assertFalse(inside(heart, 50f, 8f))
        val star = LayerMatte.outline(Matte(mask = MaskShape.STAR, maskWidth = 100, maskHeight = 100), 100f, 100f)!!
        val top = (0 until star.size / 2).minByOrNull { star[it * 2 + 1] }!!
        assertEquals(50f, star[top * 2], 0.5f)
        assertEquals(0f, star[top * 2 + 1], 0.5f)
    }

    @Test
    fun aTurnMovesTheShapeAroundItsCentre() {
        val m = Matte(mask = MaskShape.RECTANGLE, maskWidth = 40, maskHeight = 10, maskAngle = 90)
        val poly = LayerMatte.outline(m, 100f, 100f)!!
        assertTrue(inside(poly, 50f, 30f))
        assertFalse(inside(poly, 30f, 50f))
    }

    @Test
    fun greenGoesAndOtherColoursStay() {
        val pixels = intArrayOf(0xFF00B140.toInt(), 0xFFE03030.toInt(), 0xFFFFFFFF.toInt(), 0x00000000)
        assertTrue(LayerMatte.key(pixels, Matte(key = KeyMode.COLOR)))
        assertEquals(0, pixels[0] ushr 24)
        assertEquals(0xFFE03030.toInt(), pixels[1])
        assertEquals(0xFFFFFFFF.toInt(), pixels[2])
        assertFalse(LayerMatte.key(pixels, Matte()))
    }

    @Test
    fun overlayTakesKeyAndShapeButNoPerson() {
        val e = editor()
        val main = e.appendToMain(
            com.montajpro.core.model.Project("p", "t"), listOf(video("main", 20, 1920, 1080)),
        ).ok()
        val p = e.addOverlay(main, video("face", 10, 1920, 1080), 0).ok()
        val id = p.tracks.single { it.type == com.montajpro.core.model.TrackType.OVERLAY }.clips.single().id
        val ok = e.setMatte(p, id, Matte(key = KeyMode.COLOR, mask = MaskShape.HEART))
        assertTrue(ok is EditResult.Success)
        val plan = com.montajpro.core.render.RenderPlanner.plan((ok as EditResult.Success).project)!!
        assertEquals(MaskShape.HEART, plan.overlays.single().matte.mask)
        assertTrue(e.setMatte(p, id, Matte(key = KeyMode.PERSON)) is EditResult.Rejected)
    }
}
