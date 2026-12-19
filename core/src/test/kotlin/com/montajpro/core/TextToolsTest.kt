package com.montajpro.core

import com.montajpro.core.audio.SoundSynth
import com.montajpro.core.engine.EditResult
import com.montajpro.core.model.EdgeMotion
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.model.TrackType
import com.montajpro.core.motion.TypedLetters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextToolsTest {
    private val e = editor()
    private val base = threeClips(e)

    @Test fun `typed letters show a growing part and never split a pair`() {
        assertEquals(0, TypedLetters.count("مرحبا", 0f))
        assertEquals(3, TypedLetters.count("مرحبا", 0.5f))
        assertEquals(5, TypedLetters.count("مرحبا", 1f))
        val face = "a\uD83D\uDE00b"
        assertEquals(3, TypedLetters.count(face, 0.4f))
    }

    @Test fun `strokes skip spaces and the typing sound has one strike each`() {
        val strokes = TypedLetters.strokesUs("ab c", 400_000)
        assertEquals(listOf(0L, 100_000L, 300_000L), strokes)
        val pcm = SoundSynth.typing(strokes, 500_000)
        assertEquals(SoundSynth.SAMPLE_RATE / 2, pcm.size)
        // Silence between strikes, sound at them.
        val at = { us: Long -> (us * SoundSynth.SAMPLE_RATE / 1_000_000L).toInt() }
        assertTrue(pcm.slice(at(100_000)..at(100_000) + 200).any { kotlin.math.abs(it.toInt()) > 3000 })
        assertTrue(pcm.slice(at(200_000)..at(250_000)).all { kotlin.math.abs(it.toInt()) < 50 })
    }

    @Test fun `typewriter sets the entrance and puts the keys under the text`() {
        val withText = e.addText(base, "هدف رائع", 1_000_000).ok()
        val text = withText.tracks.flatMap { it.clips }.first { it.isText }
        val typed = e.typewriter(withText, text.id, audio("keys", 1)).ok()
        val clip = typed.findClip(text.id)!!.second
        assertEquals(EdgeMotion.TYPEWRITER, clip.motion.enter)
        assertEquals(TypedLetters.durationUs("هدف رائع"), clip.motion.enterUs)
        val keys = typed.tracks.filter { it.type == TrackType.SFX }.flatMap { it.clips }.single()
        assertEquals(1_000_000L, keys.startUs)
        assertTrue(keys.durationUs <= clip.motion.enterUs + 100_000L)
    }

    @Test fun `font and colour go to every text but size and place stay`() {
        var p = e.addText(base, "أ", 0, TextStyleSpec(font = "cairo", colorArgb = 0xFFFFFFFF, sizePermille = 50, posYPermille = 200)).ok()
        p = e.addText(p, "ب", 3_000_000, TextStyleSpec(font = "amiri", colorArgb = 0xFFFF0000, sizePermille = 90, posYPermille = 800)).ok()
        val texts = p.tracks.flatMap { it.clips }.filter { it.isText }
        val source = texts.first { it.text == "ب" }
        val done = e.applyFontAndColorToAll(p, source.id) as EditResult.Success
        val other = done.project.findClip(texts.first { it.text == "أ" }.id)!!.second.textStyle!!
        assertEquals("amiri", other.font)
        assertEquals(0xFFFF0000, other.colorArgb)
        assertEquals(50, other.sizePermille)
        assertEquals(200, other.posYPermille)
    }
}
