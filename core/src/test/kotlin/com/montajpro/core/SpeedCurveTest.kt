package com.montajpro.core

import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.RejectReason
import com.montajpro.core.model.ClipSpeed
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.SpeedCurve
import com.montajpro.core.model.US_PER_SECOND
import com.montajpro.core.render.RenderPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

private const val S = US_PER_SECOND

class SpeedCurveTest {
    private val e = editor()
    private val base = threeClips(e)
    private val first get() = base.mainTrack.clips[0].id

    @Test fun `every curve goes from source to timeline and back`() {
        for (curve in SpeedCurve.entries) {
            val span = 8 * S
            val length = ClipSpeed.onTimeline(span, 100, curve, span)
            var t = 0L
            while (t <= length) {
                val source = ClipSpeed.inSource(t, 100, curve, span)
                val back = ClipSpeed.onTimeline(source, 100, curve, span)
                assertTrue("$curve at $t", abs(back - t) <= 12)
                t += length / 37 + 1
            }
            assertTrue(abs(ClipSpeed.inSource(length, 100, curve, span) - span) <= 2)
        }
    }

    @Test fun `a ramp up starts slow and ends fast`() {
        val span = 8 * S
        // The first eighth plays at half speed: one second of source takes two on the timeline.
        assertEquals(2 * S, ClipSpeed.onTimeline(S, 100, SpeedCurve.RAMP_UP, span))
        val total = ClipSpeed.onTimeline(span, 100, SpeedCurve.RAMP_UP, span)
        val lastEighth = total - ClipSpeed.onTimeline(7 * S, 100, SpeedCurve.RAMP_UP, span)
        assertEquals(S / 2, lastEighth)
    }

    @Test fun `the curve changes the clip length and moves the clips after it`() {
        val hero = e.setSpeedCurve(base, first, SpeedCurve.HERO).ok()
        val clip = hero.mainTrack.clips[0]
        // Two eighths of four seconds at 0.3x take a third more than their source each.
        val expected = (3.0 * S + 1.0 * S / 0.3).toLong()
        assertTrue(abs(clip.durationUs - expected) <= 2)
        assertEquals(clip.endUs, hero.mainTrack.clips[1].startUs)
        assertContiguous(hero)
        assertEquals(RejectReason.NO_CHANGE, (e.setSpeedCurve(hero, first, SpeedCurve.HERO) as EditResult.Rejected).reason)
    }

    @Test fun `the curve is saved and reaches the render plan`() {
        val ramp = e.setSpeedCurve(base, first, SpeedCurve.BULLET).ok()
        val loaded = ProjectCodec.decode(ProjectCodec.encode(ramp))
        assertEquals(SpeedCurve.BULLET, loaded.mainTrack.clips[0].speedCurve)
        val segment = RenderPlanner.plan(loaded)!!.video.first()
        assertEquals(SpeedCurve.BULLET, segment.speedCurve)
        assertEquals(loaded.mainTrack.clips[0].durationUs, segment.durationUs)
    }

    @Test fun `a freeze frame cuts the clip and holds the picture between the halves`() {
        val still = MediaRef("file:///f.png", "f.png", MediaKind.IMAGE, 0, 1080, 1920)
        val frozen = e.freezeFrame(base, first, 2 * S, still, 2 * S)
        val project = frozen.ok()
        val clips = project.mainTrack.clips
        assertEquals(5, clips.size)
        assertEquals(2 * S, clips[0].durationUs)
        assertEquals(MediaKind.IMAGE, clips[1].media?.kind)
        assertEquals(2 * S, clips[1].durationUs)
        assertEquals(2 * S, clips[2].sourceInUs)
        assertEquals((frozen as EditResult.Success).selectedClipId, clips[1].id)
        assertContiguous(project)
        assertEquals(17 * S, project.durationUs)
    }

    @Test fun `a freeze frame at the very start goes before the clip`() {
        val still = MediaRef("file:///f.png", "f.png", MediaKind.IMAGE, 0, 1080, 1920)
        val clips = e.freezeFrame(base, first, 0, still, S).ok().mainTrack.clips
        assertEquals(4, clips.size)
        assertEquals(MediaKind.IMAGE, clips[0].media?.kind)
        assertEquals(4 * S, clips[1].durationUs)
    }

    @Test fun `two clips become one video in their place`() {
        val source = e.compoundSource(base, first)!!
        assertEquals(2, source.clipIds.size)
        assertEquals(source.project.mainTrack.clips.sumOf { it.durationUs }, source.project.durationUs)
        val length = base.mainTrack.clips[0].durationUs + base.mainTrack.clips[1].durationUs
        val made = MediaRef("file:///c.mp4", "c.mp4", MediaKind.VIDEO, length, 1080, 1920, hasAudio = true)
        val result = e.useCompound(base, source.clipIds, made)
        val clips = result.ok().mainTrack.clips
        assertEquals(base.mainTrack.clips.size - 1, clips.size)
        assertEquals(made, clips[0].media)
        assertEquals((result as EditResult.Success).selectedClipId, clips[0].id)
        assertEquals(base.durationUs, result.project.durationUs)
        assertContiguous(result.project)
        val last = base.mainTrack.clips.last().id
        assertEquals(null, e.compoundSource(base, last))
    }

    @Test fun `a reversed copy takes the place of the clip`() {
        val reversed = MediaRef("file:///r.mp4", "r.mp4", MediaKind.VIDEO, 3 * S, 1080, 1920, hasAudio = false)
        val project = e.useReversed(base, first, reversed).ok()
        val clip = project.mainTrack.clips[0]
        assertEquals("file:///r.mp4", clip.media?.uri)
        assertEquals(3 * S, clip.durationUs)
        assertContiguous(project)
    }
}
