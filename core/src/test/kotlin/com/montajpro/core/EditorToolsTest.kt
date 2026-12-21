package com.montajpro.core

import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.History
import com.montajpro.core.engine.LookPart
import com.montajpro.core.engine.SMOOTH_CUT_US
import com.montajpro.core.model.ColorSpec
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.US_PER_SECOND
import com.montajpro.core.time.TimeFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val S = US_PER_SECOND

class EditorToolsTest {
    private val e = editor()
    private val base = threeClips(e)
    private val ids = base.mainTrack.clips.map { it.id }

    @Test fun `typed times are read in every common form`() {
        assertEquals(90 * S, TimeFormat.parse("90"))
        assertEquals(90 * S, TimeFormat.parse("1:30"))
        assertEquals(3723 * S, TimeFormat.parse("1:02:03"))
        assertEquals(90 * S + S / 2, TimeFormat.parse("1:30.5"))
        assertEquals(90 * S, TimeFormat.parse("\u0661:\u0663\u0660"))
        assertEquals(S / 2, TimeFormat.parse("0\u066B5"))
        assertNull(TimeFormat.parse(""))
        assertNull(TimeFormat.parse("1:75"))
        assertNull(TimeFormat.parse("abc"))
        assertNull(TimeFormat.parse("-3"))
        assertNull(TimeFormat.parse("1::2"))
    }

    @Test fun `history jumps to any step and keeps the rest`() {
        var h = History(0)
        for (i in 1..5) h = h.push(i)
        val back = h.jumpTo(1)
        assertEquals(1, back.present)
        assertEquals(listOf(0, 1, 2, 3, 4, 5), back.steps)
        assertEquals(1, back.presentIndex)
        assertEquals(4, back.jumpTo(4).present)
        assertEquals(back, back.jumpTo(99))
    }

    @Test fun `a copied look goes onto the chosen clips only`() {
        val graded = base.copy(tracks = base.tracks.map { t ->
            t.copy(clips = t.clips.map { if (it.id == ids[0]) it.copy(color = ColorSpec(filterPercent = 40)) else it })
        })
        val source = graded.mainTrack.clips[0]
        val pasted = e.pasteLook(graded, source, listOf(ids[2]), setOf(LookPart.COLOR)).ok()
        assertEquals(40, pasted.mainTrack.clips[2].color.filterPercent)
        assertEquals(ColorSpec(), pasted.mainTrack.clips[1].color)
    }

    @Test fun `colour marks survive saving`() {
        val marked = e.setLabel(base, listOf(ids[1]), 3).ok()
        assertEquals(3, marked.mainTrack.clips[1].label)
        val back = ProjectCodec.decode(ProjectCodec.encode(marked))
        assertEquals(3, back.mainTrack.clips[1].label)
        assertEquals(0, back.mainTrack.clips[0].label)
    }

    @Test fun `several clips are deleted at once`() {
        val left = e.deleteMany(base, listOf(ids[0], ids[2])).ok()
        assertEquals(listOf(ids[1]), left.mainTrack.clips.map { it.id })
        assertContiguous(left)
    }

    @Test fun `the sound of a clip gets its own clip`() {
        val split = e.detachAudio(base, ids[1]).ok()
        assertEquals(0, split.mainTrack.clips[1].volumePercent)
        val voice = split.tracks.first { it.type == TrackType.VOICE }.clips.single()
        assertEquals(split.mainTrack.clips[1].startUs, voice.startUs)
        assertEquals(split.mainTrack.clips[1].durationUs, voice.durationUs)
        assertTrue(e.detachAudio(split, ids[1]) is EditResult.Rejected)
    }

    @Test fun `cuts get a short fade so they do not click`() {
        val smooth = e.smoothAudioCuts(base).ok()
        assertTrue(smooth.mainTrack.clips.all { it.fadeInUs == SMOOTH_CUT_US && it.fadeOutUs == SMOOTH_CUT_US })
        assertTrue(e.smoothAudioCuts(smooth) is EditResult.Rejected)
    }
}
