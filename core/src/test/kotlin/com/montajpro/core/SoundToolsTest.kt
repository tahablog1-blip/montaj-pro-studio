package com.montajpro.core

import com.montajpro.core.audio.MadeSound
import com.montajpro.core.audio.SoundSynth
import com.montajpro.core.engine.EditResult
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.US_PER_SECOND
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

private const val S = US_PER_SECOND

class SoundToolsTest {
    private val e = editor()
    private val base = threeClips(e)

    @Test fun `every made sound is the right length, not silent and not clipped`() {
        for (sound in MadeSound.entries) {
            val pcm = SoundSynth.make(sound)
            assertEquals(sound.name, (sound.seconds * SoundSynth.SAMPLE_RATE).toInt(), pcm.size)
            val peak = pcm.maxOf { abs(it.toInt()) }
            assertTrue(sound.name, peak in 20_000..32_767)
        }
    }

    @Test fun `made sounds are the same every time`() {
        assertTrue(SoundSynth.make(MadeSound.CROWD).contentEquals(SoundSynth.make(MadeSound.CROWD)))
    }

    @Test fun `the wav header describes the samples`() {
        val wav = SoundSynth.wav(ShortArray(100))
        assertEquals(244, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))
    }

    @Test fun `bleep silences the word and plays a beep over it`() {
        val beep = audio("beep", 3)
        val out = e.bleep(base, base.mainTrack.clips[1].id, listOf(S to 2 * S), beep).ok()
        assertContiguous(out)
        assertEquals(base.durationUs, out.durationUs)
        val pieces = out.mainTrack.clips.filter { it.media!!.name == "b" }
        assertEquals(listOf(100, 0, 100), pieces.map { it.volumePercent })
        assertEquals(5 * S, pieces[1].startUs)
        val beeps = out.tracks.filter { it.type == TrackType.SFX }.flatMap { it.clips }
        assertEquals(1, beeps.size)
        assertEquals(5 * S, beeps[0].startUs)
        assertEquals(S, beeps[0].durationUs)
    }

    @Test fun `bleep joins close words and leaves no sliver at the clip edge`() {
        val id = base.mainTrack.clips[1].id
        val out = e.bleep(base, id, listOf(50_000L to S, S + 40_000 to 2 * S), null).ok()
        val pieces = out.mainTrack.clips.filter { it.media!!.name == "b" }
        assertEquals(listOf(0, 100), pieces.map { it.volumePercent })
        assertEquals(2 * S, pieces[0].durationUs)
        assertTrue(out.tracks.none { it.type == TrackType.SFX && it.clips.isNotEmpty() })
    }

    @Test fun `bleep refuses a stretch too short to hear`() {
        assertTrue(e.bleep(base, base.mainTrack.clips[0].id, listOf(S to S + 10_000), null) is EditResult.Rejected)
    }
}
