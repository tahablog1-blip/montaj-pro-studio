package com.montajpro.core

import com.montajpro.core.audio.BeatDetector
import com.montajpro.core.engine.BeatCut
import com.montajpro.core.model.US_PER_SECOND
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

private const val S = US_PER_SECOND

class BeatTest {

    /** Short bursts of tone every [periodS] seconds over quiet noise. */
    private fun clicks(bpm: Double, seconds: Int, rate: Int = BeatDetector.SAMPLE_RATE): ShortArray {
        val out = ShortArray(rate * seconds)
        val period = rate * 60.0 / bpm
        var seed = 7
        for (i in out.indices) {
            seed = seed * 1103515245 + 12345
            out[i] = ((seed shr 16) % 200).toShort()
        }
        var at = 0.0
        while (at < out.size) {
            val start = at.toInt()
            for (j in 0 until rate / 40) {
                val k = start + j
                if (k >= out.size) break
                val fade = 1.0 - j.toDouble() / (rate / 40)
                out[k] = (12_000 * fade * sin(j * 0.35)).toInt().toShort()
            }
            at += period
        }
        return out
    }

    @Test fun findsTempoOf120() {
        val grid = BeatDetector.grid(clicks(120.0, 20))
        assertNotNull(grid)
        assertTrue("bpm ${grid!!.bpm}", abs(grid.bpm - 120.0) < 3)
        // Beats are about half a second apart.
        val gaps = grid.beatsUs.zipWithNext { a, b -> b - a }
        assertTrue(gaps.average() in 470_000.0..530_000.0)
    }

    @Test fun findsTempoOf95() {
        val grid = BeatDetector.grid(clicks(95.0, 25))!!
        assertTrue("bpm ${grid.bpm}", abs(grid.bpm - 95.0) < 3 || abs(grid.bpm - 190.0) < 5)
    }

    @Test fun beatsLandOnTheClicks() {
        val grid = BeatDetector.grid(clicks(120.0, 20))!!
        // Every click starts on a multiple of half a second.
        val off = grid.beatsUs.map { (it % 500_000).let { r -> minOf(r, 500_000 - r) } }
        assertTrue("offsets $off", off.count { it < 60_000 } >= off.size * 0.8)
    }

    @Test fun tooShortGivesNothing() {
        assertNull(BeatDetector.grid(ShortArray(2000)))
    }

    @Test fun cutsLandOnBeats() {
        val e = editor()
        val p = threeClips(e) // 4 s, 6 s, 5 s
        val beats = (1..40).map { it * 500_000L } // 120 bpm
        val out = BeatCut(e).apply(p, beats, every = 4)
        val clips = out.project.mainTrack.clips
        assertEquals(3, out.changed)
        assertEquals(2 * S, clips[0].durationUs)
        assertEquals(2 * S, clips[1].durationUs)
        assertEquals(2 * S, clips[2].durationUs)
        assertContiguous(out.project)
    }

    @Test fun shortMediaStopsOnTheLastBeatItReaches() {
        val e = editor()
        val p = threeClips(e)
        val beats = (1..40).map { it * 1_500_000L }
        // Every 4 beats is 6 s; the first clip only has 4 s, so it ends on the beat at 3 s.
        val out = BeatCut(e).apply(p, beats, every = 4)
        val first = out.project.mainTrack.clips[0]
        assertEquals(3 * S, first.durationUs)
        assertContiguous(out.project)
        for (c in out.project.mainTrack.clips) assertTrue(beats.contains(c.endUs) || c.endUs == out.project.durationUs)
    }

    @Test fun noBeatsChangesNothing() {
        val e = editor()
        val p = threeClips(e)
        assertEquals(0, BeatCut(e).apply(p, emptyList(), 2).changed)
    }
}
