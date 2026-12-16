package com.montajpro.core

import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.effects.ShaderUniforms
import com.montajpro.core.model.KeyMode
import com.montajpro.core.model.MaskShape
import com.montajpro.core.model.Matte
import com.montajpro.core.model.MatteFill
import com.montajpro.core.render.RenderPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MatteTest {

    @Test fun codecKeepsTheMatte() {
        val e = editor()
        val base = threeClips(e)
        val clip = base.mainTrack.clips[1]
        val matte = Matte(
            key = KeyMode.COLOR, keyColorArgb = Matte.BLUE, tolerance = 60, mask = MaskShape.ELLIPSE,
            maskX = 30, maskY = 70, maskAngle = 45, invert = true, fill = MatteFill.BLUR,
        )
        val p = e.setMatte(base, clip.id, matte).ok()
        val back = ProjectCodec.decode(ProjectCodec.encode(p))
        assertEquals(matte, back.mainTrack.clips[1].matte)
        assertEquals(Matte(), back.mainTrack.clips[0].matte)
    }

    @Test fun valuesAreKeptInRange() {
        val m = Matte(tolerance = 400, maskWidth = 0, maskAngle = -90, feather = -5).clamped()
        assertEquals(100, m.tolerance)
        assertEquals(1, m.maskWidth)
        assertEquals(270, m.maskAngle)
        assertEquals(0, m.feather)
    }

    @Test fun onlyColourKeyAndMasksNeedTheShader() {
        assertFalse(Matte().isActive)
        assertTrue(Matte(key = KeyMode.PERSON).isActive)
        assertFalse(Matte(key = KeyMode.PERSON).usesShader)
        assertTrue(Matte(key = KeyMode.COLOR).usesShader)
        assertTrue(Matte(mask = MaskShape.LINE).usesShader)
    }

    @Test fun uniformsPutTheMaskWhereTheUserSees() {
        val u = ShaderUniforms.matte(Matte(key = KeyMode.COLOR, mask = MaskShape.RECTANGLE, maskX = 25, maskY = 25), 1920, 1080)
        assertEquals(1f, u.getValue("uKeyOn")[0], 0f)
        assertEquals(0f, u.getValue("uKey")[0], 0.01f)
        assertEquals(0.69f, u.getValue("uKey")[1], 0.01f)
        // Textures count upwards, the user counts down from the top.
        assertEquals(0.25f, u.getValue("uCenter")[0], 1e-4f)
        assertEquals(0.75f, u.getValue("uCenter")[1], 1e-4f)
        // 60 % wide of a 1920 frame, in heights of 1080.
        assertEquals(0.3f * 1920f / 1080f, u.getValue("uHalf")[0], 1e-4f)
        assertEquals(1f, u.getValue("uMaskKind")[0], 0f)
    }

    @Test fun thePlanCarriesTheMatte() {
        val e = editor()
        val base = threeClips(e)
        val clip = base.mainTrack.clips[0]
        val p = e.setMatte(base, clip.id, Matte(mask = MaskShape.ELLIPSE)).ok()
        val plan = RenderPlanner.plan(p)!!
        assertEquals(MaskShape.ELLIPSE, plan.video.first().matte.mask)
    }

    @Test fun onlyTheVideoTrackTakesAMatte() {
        val e = editor()
        val base = threeClips(e)
        val withText = e.addText(base, "x", 0).ok()
        val text = withText.tracks.flatMap { it.clips }.first { it.isText }
        assertTrue(e.setMatte(withText, text.id, Matte(mask = MaskShape.ELLIPSE)) is com.montajpro.core.engine.EditResult.Rejected)
    }
}

class PersonMaskTest {
    private val n = com.montajpro.core.effects.PersonMask.SIZE

    @Test fun inputTurnsThePictureTheModelsWay() {
        // 2 × 2 picture, bottom row red, top row white.
        val px = byteArrayOf(
            -1, 0, 0, -1, -1, 0, 0, -1,
            -1, -1, -1, -1, -1, -1, -1, -1,
        )
        val out = FloatArray(3 * n * n)
        com.montajpro.core.effects.PersonMask.input(px, 2, 2, out)
        val green = n * n
        // Top-left of the model is the white top row; bottom-left is red.
        assertEquals((1f - 0.456f) / 0.224f, out[green + 0], 1e-4f)
        assertEquals((0f - 0.456f) / 0.224f, out[green + (n - 1) * n], 1e-4f)
    }

    @Test fun maskIsStretchedAndFlipped() {
        val answer = FloatArray(n * n) { if (it < n) 0.9f else 0.1f } // top row is the person
        val out = ByteArray(n * n)
        com.montajpro.core.effects.PersonMask.texture(answer, out)
        assertEquals(255, out[(n - 1) * n].toInt() and 0xFF)
        assertEquals(0, out[0].toInt() and 0xFF)
    }

    @Test fun flatAnswerKeepsNothing() {
        val out = ByteArray(n * n) { 7 }
        com.montajpro.core.effects.PersonMask.texture(FloatArray(n * n) { 0.5f }, out)
        assertTrue(out.all { it.toInt() == 0 })
    }
}
