package com.montajpro.core

import com.montajpro.core.export.FrameRateGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameRateGateTest {

    /** Timestamps of one second or more of video at [fps], rounded down like container clocks. */
    private fun frames(fps: Double, count: Int, startUs: Long = 0L): List<Long> =
        List(count) { startUs + (it * 1_000_000.0 / fps).toLong() }

    private fun FrameRateGate.kept(frames: List<Long>): List<Long> = frames.filter { accept(it) }

    @Test fun `sixty frames become thirty, evenly spaced`() {
        val input = frames(60.0, 180)
        assertEquals(input.filterIndexed { index, _ -> index % 2 == 0 }, FrameRateGate(30).kept(input))
    }

    @Test fun `a source at the limit loses nothing`() {
        val input = frames(30.0, 900)
        assertEquals(input, FrameRateGate(30).kept(input))
    }

    @Test fun `a source just under the limit loses nothing`() {
        val input = frames(30_000.0 / 1_001.0, 900)
        assertEquals(input, FrameRateGate(30).kept(input))
    }

    @Test fun `a slower source loses nothing`() {
        val input = frames(24.0, 240)
        assertEquals(input, FrameRateGate(30).kept(input))
    }

    @Test fun `an uneven ratio averages the requested rate`() {
        val kept = FrameRateGate(30).kept(frames(50.0, 500))
        assertTrue("Kept ${kept.size} frames of ten seconds", kept.size in 299..301)
    }

    @Test fun `a long recording does not drift above the limit`() {
        val kept = FrameRateGate(60).kept(frames(120.0, 120 * 600))
        assertTrue("Kept ${kept.size} frames of ten minutes", kept.size in 35_900..36_100)
    }

    @Test fun `a gap does not let a burst through afterwards`() {
        val gate = FrameRateGate(30)
        gate.kept(frames(60.0, 60))
        val afterGap = gate.kept(frames(60.0, 60, startUs = 5_000_000L))
        assertEquals(30, afterGap.size)
    }

    @Test fun `reset accepts a stream that starts again from zero`() {
        val gate = FrameRateGate(30)
        gate.kept(frames(30.0, 90))
        assertFalse(gate.accept(0L))
        gate.reset()
        assertTrue(gate.accept(0L))
    }
}
