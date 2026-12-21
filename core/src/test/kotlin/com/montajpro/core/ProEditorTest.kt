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

class MixerAndLevelsTest {
    private val e = editor()
    private val pro = ProEditor(e) { "m${System.nanoTime()}" }
    private val s = 1_000_000L

    @Test fun `level points shape the gain and follow a cut`() {
        val points = listOf(com.montajpro.core.model.VolumePoint(0, 100), com.montajpro.core.model.VolumePoint(2 * s, 0))
        assertEquals(0.5f, com.montajpro.core.audio.Envelope.pointLevel(points, 1 * s), 0.01f)
        assertEquals(0f, com.montajpro.core.audio.Envelope.pointLevel(points, 5 * s), 0.01f)
        var p = e.appendToMain(Project("p", "t"), listOf(video("a", 10))).ok()
        val id = p.mainTrack.clips[0].id
        p = pro.setVolumePoints(p, id, points).ok()
        p = e.split(p, id, 1 * s).ok()
        val right = p.mainTrack.clips[1]
        assertEquals(50, right.volumePoints.first().percent)
        assertEquals(0L, right.volumePoints.first().atUs)
        assertEquals(1 * s, right.volumePoints.last().atUs)
        val back = ProjectCodec.decode(ProjectCodec.encode(p))
        assertEquals(p.mainTrack.clips[1].volumePoints, back.mainTrack.clips[1].volumePoints)
    }

    @Test fun `the mixer scales tracks and solo silences the rest`() {
        var p = threeClips(e)
        p = e.addAudio(p, audio("m", 10), TrackType.MUSIC, 0).ok()
        val music = p.tracks.first { it.type == TrackType.MUSIC }
        p = pro.setTrackVolume(p, music.id, 50).ok()
        var plan = com.montajpro.core.render.RenderPlanner.plan(p)!!
        assertEquals(50, plan.audioLanes.single().segments.single().volumePercent)
        p = pro.setTrackSolo(p, music.id, true).ok()
        plan = com.montajpro.core.render.RenderPlanner.plan(p)!!
        assertTrue(plan.video.all { it.volumePercent == 0 })
        assertEquals(1, plan.audioLanes.size)
        val back = ProjectCodec.decode(ProjectCodec.encode(p))
        assertTrue(back.tracks.first { it.id == music.id }.solo)
        assertEquals(50, back.tracks.first { it.id == music.id }.volumePercent)
    }

    @Test fun `the echo cut turns down a dying tail and keeps the attack`() {
        val rate = 16_000
        // A loud burst followed by a slowly decaying tail, like a word in a bare room.
        val samples = FloatArray(rate) { i ->
            val t = i.toFloat() / rate
            val tone = kotlin.math.sin(2 * Math.PI * 300 * t).toFloat()
            if (t < 0.1f) tone * 0.8f else tone * 0.8f * kotlin.math.exp(-(t - 0.1f) * 6f)
        }
        val dry = com.montajpro.core.audio.AudioFxDsp(com.montajpro.core.model.AudioFx(), rate, 1).energyAfter(samples.copyOf())
        val cut = com.montajpro.core.audio.AudioFxDsp(com.montajpro.core.model.AudioFx(dereverb = 80), rate, 1).energyAfter(samples.copyOf())
        assertTrue("tail energy $cut of $dry", cut < dry * 0.8f)
        assertTrue("not silenced: $cut of $dry", cut > dry * 0.1f)
    }
}

class ErrorChecksTest {
    private val e = editor()
    private val s = 1_000_000L

    @Test fun `the checker finds gaps, slivers, repeats and black`() {
        var p = e.appendToMain(Project("p", "t"), listOf(video("a", 10), video("a", 10), video("b", 5))).ok()
        // A sliver: the last clip cut to a tenth and a half of a second.
        val last = p.mainTrack.clips[2]
        p = e.trimEnd(p, last.id, -(5 * s - 150_000)).ok()
        p = e.addAudio(p, audio("m1", 3), TrackType.MUSIC, 0).ok()
        p = e.addAudio(p, audio("m2", 3), TrackType.MUSIC, 3 * s + 200_000).ok()
        val dark = listOf(0L to 0.5f, 1 * s to 0.01f, 2 * s to 0.02f, 3 * s to 0.6f)
        val items = com.montajpro.core.checks.FilmChecks.errors(p, dark)
        val kinds = items.map { it.kind }.toSet()
        assertTrue(items.toString(), com.montajpro.core.checks.CheckKind.FLASH_FRAME in kinds)
        assertTrue(items.toString(), com.montajpro.core.checks.CheckKind.REPEATED_SHOT in kinds)
        assertTrue(items.toString(), com.montajpro.core.checks.CheckKind.SMALL_GAP in kinds)
        val black = items.single { it.kind == com.montajpro.core.checks.CheckKind.BLACK_FRAMES }
        assertEquals(1 * s, black.startUs)
        assertEquals(2 * s, black.endUs)
    }
}

class ExcerptTest {
    private val e = editor()
    private val pro = ProEditor(e) { "x${System.nanoTime()}" }
    private val s = 1_000_000L

    @Test fun `an excerpt keeps only the stretch on every track`() {
        var p = threeClips(e) // 15 s
        p = e.addText(p, "mid", 5 * s).ok()
        val cut = pro.excerpt(p, 4 * s, 9 * s)!!
        assertEquals(5 * s, cut.durationUs)
        assertEquals(1 * s, cut.tracks.first { it.type == TrackType.TEXT }.clips.single().startUs)
        assertContiguous(cut)
    }
}

class ScopesTest {
    @Test fun `black and white halves fill both ends`() {
        val w = 8
        val h = 2
        val px = IntArray(w * h) { if (it % w < w / 2) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        val s = com.montajpro.core.scopes.Scopes.read(px, w, h)
        assertEquals(1f, s.luma[0], 0.001f)
        assertEquals(1f, s.luma.last(), 0.001f)
        assertEquals(0.5f, s.clippedDark, 0.001f)
        assertEquals(0.5f, s.clippedLight, 0.001f)
        val levels = com.montajpro.core.scopes.ScopeData.LEVELS
        assertEquals(1f, s.wave[0], 0.001f)
        val right = (w - 1) * com.montajpro.core.scopes.ScopeData.WAVE_COLUMNS / w
        assertEquals(1f, s.wave[right * levels + levels - 1], 0.001f)
    }
}

class JumpCutTest {
    private val e = editor()
    private val pro = ProEditor(e) { "j" }

    @Test fun `every other piece of one video comes closer`() {
        var p = e.appendToMain(Project("p", "t"), listOf(video("a", 9))).ok()
        p = pro.splitAllAt(p, 3_000_000).ok()
        p = pro.splitAllAt(p, 6_000_000).ok()
        val done = pro.smoothJumpCuts(p).ok().mainTrack.clips
        val scale = com.montajpro.core.model.TransformValue.SCALE
        assertEquals(3, done.size)
        assertEquals(null, done[0].transform[scale])
        assertEquals(com.montajpro.core.engine.JUMP_ZOOM_PERCENT, done[1].transform[scale])
        assertEquals(null, done[2].transform[scale])
        // Done twice, nothing more changes.
        assertTrue(pro.smoothJumpCuts(pro.smoothJumpCuts(p).ok()) is EditResult.Rejected)
    }

    @Test fun `different videos are not jump cuts`() {
        assertTrue(pro.smoothJumpCuts(threeClips(e)) is EditResult.Rejected)
    }
}

class TextStylesCodecTest {
    @Test fun `kept text looks come back`() {
        val styles = listOf(
            com.montajpro.core.model.SavedTextStyle("عنوان", com.montajpro.core.model.TextStyleSpec(sizePermille = 120, colorArgb = 0xFFFFD60A)),
        )
        assertEquals(styles, ProjectCodec.decodeTextStyles(ProjectCodec.encodeTextStyles(styles)))
        assertEquals(emptyList<Any>(), ProjectCodec.decodeTextStyles("not json"))
    }
}

class AudioSyncTest {
    private fun sound(seed: Int, seconds: Int): ByteArray {
        val r = java.util.Random(seed.toLong())
        val per = com.montajpro.core.audio.SoundAnalysis.PEAKS_PER_SECOND
        return ByteArray(seconds * per) { (if (r.nextInt(5) == 0) 30 + r.nextInt(70) else r.nextInt(10)).toByte() }
    }

    @Test fun `a second recording that started later is found`() {
        val reference = sound(7, 60)
        val late = 4 * com.montajpro.core.audio.SoundAnalysis.PEAKS_PER_SECOND
        // The other phone started four seconds later: its first sample is the reference at 4 s.
        val other = reference.copyOfRange(late, reference.size)
        val r = com.montajpro.core.audio.AudioSync.find(reference, other)!!
        assertEquals(4_000_000.0, r.lagUs.toDouble(), 40_000.0)
        assertTrue(r.confidence > com.montajpro.core.audio.AudioSync.TRUSTED)
    }

    @Test fun `unrelated sounds are not trusted`() {
        val r = com.montajpro.core.audio.AudioSync.find(sound(1, 60), sound(2, 60))
        assertTrue(r == null || r.confidence < com.montajpro.core.audio.AudioSync.TRUSTED)
    }
}

class MulticamTest {
    private val e = editor()
    private val cams = com.montajpro.core.engine.MulticamEditor(e)
    private val s = 1_000_000L

    private fun angles() = listOf(
        com.montajpro.core.model.MulticamAngle(video("front", 60), 0),
        // The second phone started 5 seconds after the first.
        com.montajpro.core.model.MulticamAngle(video("side", 60), 5 * s),
    )

    @Test fun `the stretch both cameras filmed goes on the main track with its sound apart`() {
        val r = cams.start(Project("p", "t"), angles()).ok()
        val clip = r.mainTrack.clips.single()
        assertEquals(5 * s, clip.sourceInUs)
        assertEquals(60 * s, clip.sourceOutUs)
        assertEquals(0, clip.volumePercent)
        assertTrue(r.tracks.any { it.type == TrackType.VOICE && it.clips.isNotEmpty() })
        assertEquals(2, ProjectCodec.decode(ProjectCodec.encode(r)).multicam?.angles?.size)
    }

    @Test fun `switching keeps the same moment from the other camera`() {
        var p = cams.start(Project("p", "t"), angles()).ok()
        p = cams.switchTo(p, 10 * s, 1).ok()
        val (a, b) = p.mainTrack.clips
        assertEquals("content://v/front", a.media?.uri)
        assertEquals("content://v/side", b.media?.uri)
        // 10 s into the edit is 15 s of the front camera, which the side camera filmed at 10 s.
        assertEquals(10 * s, b.sourceInUs)
        assertEquals(55 * s, p.durationUs)
        assertTrue(cams.switchTo(p, 20 * s, 1) is EditResult.Rejected)
    }

    @Test fun `an outside microphone lands in step`() {
        var p = e.appendToMain(Project("p", "t"), listOf(video("cam", 30))).ok()
        val id = p.mainTrack.clips.single().id
        // The recorder started 2 seconds before the camera.
        p = cams.placeInStep(p, id, audio("mic", 40), -2 * s, muteCamera = true).ok()
        val sound = p.tracks.first { it.type == TrackType.VOICE }.clips.single()
        assertEquals(0L, sound.startUs)
        assertEquals(2 * s, sound.sourceInUs)
        assertEquals(30 * s, sound.durationUs)
        assertEquals(0, p.mainTrack.clips.single().volumePercent)
    }
}

class AspectPlacesTest {
    private val e = editor()

    @Test fun `a text moved for one shape goes back there`() {
        var p = threeClips(e).copy(aspect = com.montajpro.core.model.AspectRatio.entries.first())
        p = e.addText(p, "hi", 0).ok()
        val id = p.tracks.first { it.type == TrackType.TEXT }.clips.single().id
        val tall = p.aspect
        val wide = com.montajpro.core.model.AspectRatio.entries.first { it != tall }
        fun style(q: Project) = q.findClip(id)!!.second.textStyle!!
        p = e.updateText(p, id, "hi", style(p).copy(posYPermille = 850)).ok()
        p = e.setAspect(p, wide).ok()
        p = e.updateText(p, id, "hi", style(p).copy(posYPermille = 300)).ok()
        p = e.setAspect(p, tall).ok()
        assertEquals(850, style(p).posYPermille)
        p = e.setAspect(p, wide).ok()
        assertEquals(300, style(p).posYPermille)
        assertEquals(p, ProjectCodec.decode(ProjectCodec.encode(p)).copy(createdAtMs = p.createdAtMs, updatedAtMs = p.updatedAtMs))
    }
}

class ProjectCompareTest {
    private val e = editor()

    @Test fun `a version tells what changed since`() {
        val then = threeClips(e)
        var now = e.addText(then, "hi", 0).ok()
        now = e.delete(now, now.mainTrack.clips.last().id).ok()
        val d = com.montajpro.core.engine.ProjectCompare.differences(then, now)
        assertTrue(d.any { it is com.montajpro.core.engine.Difference.Length })
        assertTrue(d.contains(com.montajpro.core.engine.Difference.Clips(TrackType.VIDEO, 3, 2)))
        assertTrue(d.contains(com.montajpro.core.engine.Difference.Texts(1, 0, 0)))
        assertTrue(com.montajpro.core.engine.ProjectCompare.differences(then, then).isEmpty())
    }
}

class DeleteAcrossCutTest {
    private val e = editor()
    private val pro = ProEditor(e) { "d${System.nanoTime()}" }

    @Test fun `a stretch across a cut comes out of the film`() {
        var p = e.appendToMain(Project("p", "t"), listOf(video("a", 3), video("b", 3))).ok()
        p = pro.splitAllAt(p, 500_000).ok()
        val before = p.durationUs
        val after = pro.deleteRange(p, 200_000, 700_000).ok()
        assertEquals(before - 500_000, after.durationUs)
    }
}
