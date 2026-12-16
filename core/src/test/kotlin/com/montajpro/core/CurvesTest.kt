package com.montajpro.core

import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.grade.ColorCurves
import com.montajpro.core.grade.CurveChannel
import com.montajpro.core.grade.CurvePoint
import com.montajpro.core.grade.CurvePreset
import com.montajpro.core.grade.GradeCube
import com.montajpro.core.grade.LutRef
import com.montajpro.core.grade.LutTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CurvesTest {
    @Test fun identityLeavesValues() {
        val t = ColorCurves().table(CurveChannel.MASTER)
        for (i in 0..255) assertEquals(i, t[i])
        assertTrue(ColorCurves().isNeutral)
    }

    @Test fun curveIsMonotoneAndPassesPoints() {
        val c = ColorCurves.preset(CurvePreset.CONTRAST)
        val t = c.table(CurveChannel.MASTER)
        assertEquals(48, t[64]); assertEquals(210, t[192])
        for (i in 1..255) assertTrue("dip at $i", t[i] >= t[i - 1])
        assertFalse(c.isNeutral)
    }

    @Test fun invertPreset() {
        val t = ColorCurves.preset(CurvePreset.INVERT).table(CurveChannel.MASTER)
        assertEquals(255, t[0]); assertEquals(0, t[255])
    }

    @Test fun normaliseAddsEndsAndSorts() {
        val pts = ColorCurves.normalise(listOf(CurvePoint(200, 100), CurvePoint(50, 60)))
        assertEquals(0, pts.first().x); assertEquals(255, pts.last().x)
        assertEquals(listOf(0, 50, 200, 255), pts.map { it.x })
    }

    @Test fun cubeParsesAndSamples() {
        val text = buildString {
            appendLine("TITLE \"swap\"")
            appendLine("LUT_3D_SIZE 2")
            for (b in 0..1) for (g in 0..1) for (r in 0..1) appendLine("$b $g $r") // swaps red and blue
        }
        assertNotNull(LutTable.parseCube(text))
        val lut = LutTable.parseCube(text)!!
        val out = FloatArray(3)
        lut.sample(1f, 0f, 0f, out)
        assertEquals(0f, out[0], 1e-4f); assertEquals(1f, out[2], 1e-4f)
        lut.sample(0.5f, 0.5f, 0.25f, out)
        assertEquals(0.25f, out[0], 1e-4f); assertEquals(0.5f, out[2], 1e-4f)
        assertNull(LutTable.parseCube("LUT_3D_SIZE 2\n0 0 0\n"))
        assertNull(LutTable.parseCube("LUT_1D_SIZE 4\n"))
    }

    @Test fun gradeCubeBlendsLutAndCurves() {
        val text = "LUT_3D_SIZE 2\n" + (0..7).joinToString("\n") { "1 1 1" }
        val lut = LutTable.parseCube(text)!!
        val half = GradeCube.build(ColorCurves(), lut, 50, size = 3)
        val black = half[0][0][0]
        assertEquals(128, (black shr 16) and 0xFF)
        val none = GradeCube.build(ColorCurves(), null, 0, size = 3)
        assertEquals(0xFF000000.toInt(), none[0][0][0]); assertEquals(0xFFFFFFFF.toInt(), none[2][2][2])
        val red = none[2][0][0]
        assertEquals(0xFFFF0000.toInt(), red)
    }

    @Test fun codecKeepsCurvesAndLut() {
        val e = editor()
        val base = threeClips(e)
        val clip = base.mainTrack.clips.first()
        val color = clip.color.copy(
            curves = ColorCurves.preset(CurvePreset.CROSS),
            lut = LutRef("/data/luts/a.cube", "Teal", 70),
        )
        val p = e.setColor(base, clip.id, color).ok()
        val back = ProjectCodec.decode(ProjectCodec.encode(p))
        val c2 = back.mainTrack.clips.first().color
        assertEquals(color.curves.tables().red.toList(), c2.curves.tables().red.toList())
        assertEquals(color.lut, c2.lut)
        assertTrue(c2.hasGrade)
    }
}
