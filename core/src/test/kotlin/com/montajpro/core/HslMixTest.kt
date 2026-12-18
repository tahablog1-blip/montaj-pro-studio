package com.montajpro.core

import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.grade.GradeCube
import com.montajpro.core.grade.ColorCurves
import com.montajpro.core.grade.HslBand
import com.montajpro.core.grade.HslMix
import com.montajpro.core.grade.HslShift
import com.montajpro.core.model.ColorSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HslMixTest {
    @Test
    fun `lowering green saturation greys the grass but leaves red alone`() {
        val mix = HslMix().with(HslBand.GREEN, HslShift(saturation = -100))
        val grass = floatArrayOf(0.2f, 0.7f, 0.2f)
        mix.apply(grass)
        assertEquals(grass[0], grass[1], 0.02f)
        val red = floatArrayOf(0.8f, 0.1f, 0.1f)
        mix.apply(red)
        assertEquals(0.8f, red[0], 0.01f)
        assertEquals(0.1f, red[1], 0.01f)
    }

    @Test
    fun `a hue turn moves blue toward purple and greys stay grey`() {
        val mix = HslMix().with(HslBand.BLUE, HslShift(hue = 100))
        val sky = floatArrayOf(0.1f, 0.1f, 0.9f)
        mix.apply(sky)
        assertTrue(sky[0] > 0.3f)
        val grey = floatArrayOf(0.5f, 0.5f, 0.5f)
        mix.apply(grey)
        assertEquals(0.5f, grey[0], 0.0001f)
    }

    @Test
    fun `the mix counts as a grade and survives saving`() {
        val color = ColorSpec(hsl = HslMix().with(HslBand.ORANGE, HslShift(10, -20, 30)))
        assertTrue(color.hasGrade)
        assertFalse(ColorSpec().hasGrade)
        val cube = GradeCube.build(ColorCurves(), null, 0, size = 3, hsl = color.hsl)
        assertEquals(3, cube.size)
        val project = editor().appendToMain(com.montajpro.core.model.Project("p", "t"), listOf(video("a", 5))).ok()
        val id = project.mainTrack.clips.single().id
        val graded = editor().setColor(project, id, color).ok()
        val back = ProjectCodec.decode(ProjectCodec.encode(graded))
        assertEquals(color.hsl, back.findClip(id)!!.second.color.hsl)
    }
}
