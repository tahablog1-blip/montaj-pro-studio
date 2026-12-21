package com.montajpro.core

import com.montajpro.core.camera.AutoCamera
import com.montajpro.core.camera.CameraLook
import com.montajpro.core.model.TransformValue
import com.montajpro.core.tracking.CameraShift
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AutoCameraTest {
    private fun looks(n: Int, stepUs: Long = 125_000, shift: (Int) -> CameraShift = { CameraShift.NONE }, x: (Int) -> Float? = { null }) =
        (0 until n).map { CameraLook(it * stepUs, shift(it), x(it)) }

    @Test fun aSteadyClipNeedsNoHelp() {
        assertNull(AutoCamera.steady(looks(40)))
    }

    @Test fun aShakeIsCancelledAndThePictureZoomsToHideItsEdges() {
        // The camera jerks two percent right and back, again and again.
        val shaky = looks(48, shift = { i -> CameraShift(if (i % 2 == 1) 0.02f else -0.02f, 0f, 0f) })
        val steady = AutoCamera.steady(shaky)
        assertNotNull(steady)
        steady!!
        assertTrue(steady.scale in 104..122)
        val x = steady.keys.getValue(TransformValue.X)
        assertTrue(x.any { it.value != 0 })
        // Each correction points against the jerk that came before it.
        val reach = (steady.scale - 100) / 2
        assertTrue(x.all { abs(it.value) <= reach })
    }

    @Test fun aWidePictureInATallFrameIsBlownUpToFillIt() {
        val cover = AutoCamera.cover(16f / 9f, 9f / 16f)!!
        assertEquals(317, cover.scale)
        assertNull(AutoCamera.cover(9f / 16f, 9f / 16f))
    }

    @Test fun theFrameFollowsThePersonAndNeverShowsAnEdge() {
        val cover = AutoCamera.cover(16f / 9f, 9f / 16f)!!
        // Someone walks from the left edge to the right edge, missed once on the way.
        val walk = looks(41, stepUs = 500_000, x = { i -> if (i == 20) null else i / 40f })
        val keys = AutoCamera.follow(walk, cover)
        assertTrue(keys.first().value > 50)
        assertTrue(keys.last().value < -50)
        val reach = ((cover.factor - 1f) / 2f * 100).toInt() + 1
        assertTrue(keys.all { abs(it.value) <= reach })
        // Keyframes stay in time order.
        assertEquals(keys.map { it.timeUs }.sorted(), keys.map { it.timeUs })
    }

    @Test fun nobodySeenKeepsThePictureInTheMiddle() {
        val cover = AutoCamera.cover(16f / 9f, 9f / 16f)!!
        val keys = AutoCamera.follow(looks(10), cover)
        assertTrue(keys.all { it.value == 0 })
        assertTrue(keys.size <= 2)
    }

    @Test fun theMainPersonIsTheBiggestUnlessSomeoneIsAlreadyFollowed() {
        assertEquals(0.8f, AutoCamera.subject(listOf(0.2f to 0.02f, 0.8f to 0.05f), null)!!, 0.001f)
        assertEquals(0.2f, AutoCamera.subject(listOf(0.2f to 0.03f, 0.8f to 0.035f), 0.22f)!!, 0.001f)
        assertNull(AutoCamera.subject(emptyList(), 0.5f))
    }

    @Test fun theCameraMovesInWhileSomeoneTalks() {
        val keys = AutoCamera.talkZoom(listOf(1_000_000L to 4_000_000L, 6_000_000L to 9_000_000L), 0, 10_000_000)
        assertEquals(100, keys.first().value)
        assertTrue(keys.any { it.value == 118 })
        assertTrue(keys.any { it.value == 126 })
        assertEquals(keys.map { it.timeUs }.sorted(), keys.map { it.timeUs })
        assertTrue(AutoCamera.talkZoom(listOf(0L to 500_000L), 0, 10_000_000).isEmpty())
    }

    @Test fun aMatchKeepsItsLoudestMoments() {
        // Two minutes of quiet with two loud chances, at 30 and 90 seconds.
        val peaks = ByteArray(120 * 25) { i ->
            val s = i / 25
            (if (s in 28..32 || s in 88..92) 80 else 10).toByte()
        }
        val cuts = AutoCamera.highlights(peaks, 0, 120_000_000L)
        assertTrue(cuts.isNotEmpty())
        // Neither chance is cut out.
        fun kept(s: Long) = cuts.none { s * 1_000_000L >= it.first && s * 1_000_000L < it.second }
        assertTrue(kept(30))
        assertTrue(kept(90))
        val keptSeconds = 120 - cuts.sumOf { it.second - it.first } / 1_000_000L
        assertTrue(keptSeconds in 15..40)
        assertTrue(AutoCamera.highlights(ByteArray(20 * 25), 0, 20_000_000L).isEmpty())
    }
}
