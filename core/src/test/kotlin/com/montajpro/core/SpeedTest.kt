package com.montajpro.core

import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.RejectReason
import com.montajpro.core.model.ClipSpeed
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.US_PER_SECOND
import com.montajpro.core.motion.sourceTime
import com.montajpro.core.render.RenderPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val S = US_PER_SECOND

class SpeedTest {
    private val e = editor()
    private val base = threeClips(e)
    private val first get() = base.mainTrack.clips[0].id

    @Test fun `twice the speed halves the clip and moves the rest`() {
        val fast = e.setSpeed(base, first, 200, keepPitch = true).ok()
        val clip = fast.mainTrack.clips[0]
        assertEquals(2 * S, clip.durationUs)
        assertEquals(4 * S, clip.sourceSpanUs)
        assertEquals(13 * S, fast.durationUs)
        assertContiguous(fast)
    }

    @Test fun `half speed doubles the clip and the source moment follows`() {
        val slow = e.setSpeed(base, first, 50, keepPitch = false).ok()
        val clip = slow.mainTrack.clips[0]
        assertEquals(8 * S, clip.durationUs)
        assertEquals(2 * S, clip.sourceAt(4 * S))
        assertEquals(4 * S, clip.offsetOf(2 * S))
        assertEquals(S, clip.sourceTime(2 * S))
        assertFalse(clip.keepPitch)
    }

    @Test fun `splitting a fast clip cuts the source at the right moment`() {
        val fast = e.setSpeed(base, first, 200, keepPitch = true).ok()
        val split = e.split(fast, first, S).ok()
        val (left, right) = split.mainTrack.clips.take(2)
        assertEquals(2 * S, left.sourceOutUs)
        assertEquals(2 * S, right.sourceInUs)
        assertEquals(200, right.speedPercent)
        assertEquals(13 * S, split.durationUs)
        assertContiguous(split)
    }

    @Test fun `trimming a slow clip removes the matching source`() {
        val slow = e.setSpeed(base, first, 50, keepPitch = true).ok()
        val trimmed = e.trimEnd(slow, first, -2 * S).ok()
        val clip = trimmed.mainTrack.clips[0]
        assertEquals(3 * S, clip.sourceSpanUs)
        assertEquals(6 * S, clip.durationUs)
        val fromStart = e.trimStart(slow, first, 2 * S).ok().mainTrack.clips[0]
        assertEquals(S, fromStart.sourceInUs)
        assertEquals(6 * S, fromStart.durationUs)
    }

    @Test fun `speed reaches the render plan and survives saving`() {
        val fast = e.setSpeed(base, first, 300, keepPitch = false).ok()
        val segment = RenderPlanner.plan(fast)!!.video[0]
        assertEquals(300, segment.speedPercent)
        assertFalse(segment.keepPitch)
        assertEquals(fast.mainTrack.clips[0].durationUs, segment.durationUs)
        assertEquals(3 * S, segment.sourceAt(S))
        val back = ProjectCodec.decode(ProjectCodec.encode(fast))
        assertEquals(300, back.mainTrack.clips[0].speedPercent)
        assertFalse(back.mainTrack.clips[0].keepPitch)
        assertTrue(ProjectCodec.decode(ProjectCodec.encode(base)).mainTrack.clips[0].keepPitch)
    }

    @Test fun `speed is limited and applies only to videos of the video track`() {
        assertEquals(ClipSpeed.MAX_PERCENT, e.setSpeed(base, first, 5000, true).ok().mainTrack.clips[0].speedPercent)
        val withMusic = e.addAudio(base, audio("m", 10), TrackType.MUSIC, 0).ok()
        val music = withMusic.tracks.first { it.type.isAudio }.clips[0].id
        assertEquals(RejectReason.WRONG_KIND, (e.setSpeed(withMusic, music, 200, true) as EditResult.Rejected).reason)
        assertEquals(RejectReason.NO_CHANGE, (e.setSpeed(base, first, 100, true) as EditResult.Rejected).reason)
    }
}
