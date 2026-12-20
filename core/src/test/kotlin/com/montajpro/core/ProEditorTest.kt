package com.montajpro.core

import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.PlaceMode
import com.montajpro.core.engine.ProEditor
import com.montajpro.core.engine.SoundCut
import com.montajpro.core.model.MAIN_TRACK_ID
import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProEditorTest {
    private val e = editor()
    private var next = 0
    private val pro = ProEditor(e) { "p${next++}" }
    private val s = 1_000_000L

    @Test fun `splitting at the playhead cuts every track`() {
        var p = threeClips(e)
        p = e.addAudio(p, audio("m", 20), TrackType.MUSIC, 0).ok()
        p = e.addText(p, "hi", 1 * s).ok()
        val r = pro.splitAllAt(p, 2 * s)
        assertTrue(r.toString(), r is EditResult.Success)
        val after = r.ok()
        assertEquals(4, after.mainTrack.clips.size)
        assertEquals(2, after.tracks.first { it.type == TrackType.MUSIC }.clips.size)
        assertEquals(2, after.tracks.first { it.type == TrackType.TEXT }.clips.size)
        assertContiguous(after)
    }

    @Test fun `slipping moves the source and keeps the place`() {
        var p = e.appendToMain(Project("p", "t"), listOf(video("a", 10))).ok()
        val id = p.mainTrack.clips[0].id
        p = e.trimStart(p, id, 2 * s).ok()
        p = e.trimEnd(p, id, -3 * s).ok()
        val before = p.mainTrack.clips[0]
        val slipped = pro.slip(p, id, 1 * s).ok().mainTrack.clips[0]
        assertEquals(before.durationUs, slipped.durationUs)
        assertEquals(before.startUs, slipped.startUs)
        assertEquals(3 * s, slipped.sourceInUs)
        // It stops at the end of the source.
        val far = pro.slip(p, id, 100 * s).ok().mainTrack.clips[0]
        assertEquals(10 * s, far.sourceOutUs)
        assertEquals(before.sourceSpanUs, far.sourceSpanUs)
    }

    @Test fun `an L cut carries the sound under the next picture`() {
        var p = threeClips(e)
        val a = p.mainTrack.clips[0]
        // Leave source after the first clip so its sound can run on.
        p = e.trimEnd(p, a.id, -1 * s).ok()
        val r = pro.soundCut(p, a.id, SoundCut.L, 1 * s)
        assertTrue(r.toString(), r is EditResult.Success)
        val after = r.ok()
        val voice = after.tracks.first { it.type == TrackType.VOICE }.clips.single()
        val first = after.mainTrack.clips[0]
        assertEquals(0, first.volumePercent)
        assertEquals(first.endUs + 1 * s, voice.endUs)
        assertTrue(after.mainTrack.clips[1].fadeInUs >= 1 * s)
    }

    @Test fun `a J cut starts the next sound early`() {
        var p = threeClips(e)
        val b = p.mainTrack.clips[1]
        p = e.trimStart(p, b.id, 1 * s).ok()
        val a = p.mainTrack.clips[0]
        val r = pro.soundCut(p, a.id, SoundCut.J, 1 * s)
        assertTrue(r.toString(), r is EditResult.Success)
        val after = r.ok()
        val voice = after.tracks.first { it.type == TrackType.VOICE }.clips.single()
        assertEquals(after.mainTrack.clips[1].startUs - 1 * s, voice.startUs)
    }

    @Test fun `insert pushes everything and overwrite covers`() {
        var p = threeClips(e) // 4 + 6 + 5
        p = e.addText(p, "late", 8 * s).ok()
        val inserted = pro.place(p, listOf(video("n", 2)), 2 * s, PlaceMode.INSERT).ok()
        assertEquals(17 * s, inserted.durationUs)
        assertEquals(2 * s, inserted.mainTrack.clips[1].startUs)
        assertEquals("n", inserted.mainTrack.clips[1].media?.name)
        assertEquals(10 * s, inserted.tracks.first { it.type == TrackType.TEXT }.clips.single().startUs)
        assertContiguous(inserted)

        val over = pro.place(p, listOf(video("n", 2)), 2 * s, PlaceMode.OVERWRITE).ok()
        assertEquals(15 * s, over.durationUs)
        assertEquals("n", over.mainTrack.clips[1].media?.name)
        assertEquals(4 * s, over.mainTrack.clips[2].startUs)
        assertEquals("b", over.mainTrack.clips[2].media?.name)
        assertEquals(0L, over.mainTrack.clips[2].sourceInUs)
        assertEquals(8 * s, over.tracks.first { it.type == TrackType.TEXT }.clips.single().startUs)
        assertContiguous(over)
    }

    @Test fun `deleting a stretch takes it out of every track`() {
        var p = threeClips(e) // 15 s
        p = e.addAudio(p, audio("m", 20), TrackType.MUSIC, 0).ok()
        p = e.addText(p, "end", 12 * s).ok()
        p = pro.addTimeNote(p, 13 * s, "here").ok()
        val r = pro.deleteRange(p, 3 * s, 6 * s)
        assertTrue(r.toString(), r is EditResult.Success)
        val after = r.ok()
        assertEquals(12 * s, after.durationUs)
        assertContiguous(after)
        val music = after.tracks.first { it.type == TrackType.MUSIC }.clips
        assertEquals(2, music.size)
        assertEquals(3 * s, music[1].startUs)
        assertEquals(9 * s, after.tracks.first { it.type == TrackType.TEXT }.clips.single().startUs)
        assertEquals(10 * s, after.timeNotes.single().atUs)
    }

    @Test fun `speed by length and fit to fill keep the right length`() {
        var p = threeClips(e)
        val b = p.mainTrack.clips[1] // 6 s
        p = pro.setLength(p, b.id, 3 * s).ok()
        assertEquals(200, p.mainTrack.clips[1].speedPercent)
        assertEquals(3 * s, p.mainTrack.clips[1].durationUs)

        val q = threeClips(e)
        val target = q.mainTrack.clips[1]
        val filled = pro.fitToFill(q, target.id, video("long", 12)).ok()
        val clip = filled.mainTrack.clips[1]
        assertEquals("long", clip.media?.name)
        assertEquals(200, clip.speedPercent)
        assertEquals(6 * s, clip.durationUs)
        assertEquals(q.durationUs, filled.durationUs)
    }

    @Test fun `a track can be copied whole`() {
        var p = threeClips(e)
        p = e.addAudio(p, audio("m", 5), TrackType.MUSIC, s).ok()
        val music = p.tracks.first { it.type == TrackType.MUSIC }
        val copy = pro.duplicateTrack(p, music.id).ok()
        assertEquals(2, copy.tracks.count { it.type == TrackType.MUSIC })
        val main = pro.duplicateTrack(p, MAIN_TRACK_ID).ok()
        val overlay = main.tracks.first { it.type == TrackType.OVERLAY }
        assertEquals(3, overlay.clips.size)
        assertEquals(p.durationUs, main.durationUs)
    }

    @Test fun `notes on the timeline are kept with the project`() {
        var p = threeClips(e)
        p = pro.addTimeNote(p, 5 * s, "cut faster").ok()
        p = pro.addTimeNote(p, 1 * s, "intro").ok()
        assertEquals(listOf(1 * s, 5 * s), p.timeNotes.map { it.atUs })
        val back = ProjectCodec.decode(ProjectCodec.encode(p))
        assertEquals(p.timeNotes, back.timeNotes)
        p = pro.updateTimeNote(p, 0, "opening").ok()
        assertEquals("opening", p.timeNotes[0].text)
        p = pro.removeTimeNote(p, 0).ok()
        assertEquals(1, p.timeNotes.size)
    }
}
