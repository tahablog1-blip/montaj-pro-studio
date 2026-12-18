package com.montajpro.core

import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.History
import com.montajpro.core.engine.RejectReason
import com.montajpro.core.engine.Snapping
import com.montajpro.core.engine.TimelineEditor
import com.montajpro.core.model.MIN_CLIP_US
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.US_PER_SECOND
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

private const val S = US_PER_SECOND

internal fun editor(): TimelineEditor {
    var next = 0
    return TimelineEditor { "id${next++}" }
}

internal fun video(name: String, seconds: Long, w: Int = 1080, h: Int = 1920) =
    MediaRef("content://v/$name", name, MediaKind.VIDEO, seconds * S, w, h, hasAudio = true)

internal fun audio(name: String, seconds: Long) =
    MediaRef("content://a/$name", name, MediaKind.AUDIO, seconds * S, hasAudio = true)

internal fun image(name: String) = MediaRef("content://i/$name", name, MediaKind.IMAGE, 0, 800, 600)

internal fun EditResult.ok(): Project = (this as EditResult.Success).project

internal fun threeClips(e: TimelineEditor): Project =
    e.appendToMain(Project("p", "test"), listOf(video("a", 4), video("b", 6), video("c", 5))).ok()

internal fun assertContiguous(project: Project) {
    var cursor = 0L
    for (clip in project.mainTrack.clips) {
        assertEquals("main track must stay contiguous", cursor, clip.startUs)
        assertTrue(clip.durationUs >= MIN_CLIP_US)
        cursor = clip.endUs
    }
}

class TimelineEditorTest {
    private val e = editor()
    private val base = threeClips(e)
    private fun names(p: Project) = p.mainTrack.clips.map { it.media!!.name }

    @Test fun `importing three videos lays them end to end`() {
        assertEquals(listOf("a", "b", "c"), names(base))
        assertEquals(15 * S, base.durationUs)
        assertContiguous(base)
    }

    @Test fun `reordering keeps the track contiguous`() {
        val moved = e.moveMainClip(base, base.mainTrack.clips[2].id, 0).ok()
        assertEquals(listOf("c", "a", "b"), names(moved))
        assertEquals(15 * S, moved.durationUs)
        assertContiguous(moved)
    }

    @Test fun `trimming either end ripples the following clips`() {
        val first = base.mainTrack.clips[0].id
        val fromStart = e.trimStart(base, first, S).ok()
        assertEquals(S, fromStart.mainTrack.clips[0].sourceInUs)
        assertEquals(0L, fromStart.mainTrack.clips[0].startUs)
        assertEquals(14 * S, fromStart.durationUs)
        assertContiguous(fromStart)

        val fromEnd = e.trimEnd(base, first, -S).ok()
        assertEquals(3 * S, fromEnd.mainTrack.clips[0].sourceOutUs)
        assertContiguous(fromEnd)
    }

    @Test fun `trim never exceeds the source or goes below the minimum`() {
        val first = base.mainTrack.clips[0].id
        assertEquals(RejectReason.NO_CHANGE, (e.trimEnd(base, first, 10 * S) as EditResult.Rejected).reason)
        val tiny = e.trimEnd(base, first, -100 * S).ok()
        assertEquals(MIN_CLIP_US, tiny.mainTrack.clips[0].durationUs)
        val revealed = e.trimStart(e.trimStart(base, first, 2 * S).ok(), first, -50 * S).ok()
        assertEquals(0L, revealed.mainTrack.clips[0].sourceInUs)
    }

    @Test fun `splitAll cuts one clip at every scene change`() {
        val second = base.mainTrack.clips[1]
        val split = e.splitAll(base, second.id, listOf(7 * S, 5 * S, 7 * S)).ok()
        assertEquals(5, split.mainTrack.clips.size)
        assertEquals(second.id, split.mainTrack.clips[1].id)
        assertEquals(base.durationUs, split.durationUs)
        assertContiguous(split)
    }

    @Test fun `split produces two halves that cover the same source`() {
        val second = base.mainTrack.clips[1]
        val split = e.split(base, second.id, 6 * S).ok()
        val clips = split.mainTrack.clips
        assertEquals(4, clips.size)
        assertEquals(2 * S, clips[1].sourceOutUs)
        assertEquals(2 * S, clips[2].sourceInUs)
        assertEquals(6 * S, clips[2].sourceOutUs)
        assertNotEquals(clips[1].id, clips[2].id)
        assertEquals(base.durationUs, split.durationUs)
        assertContiguous(split)
    }

    @Test fun `split too close to an edge is refused`() {
        val id = base.mainTrack.clips[0].id
        assertEquals(RejectReason.TOO_SHORT, (e.split(base, id, MIN_CLIP_US - 1) as EditResult.Rejected).reason)
        assertEquals(RejectReason.TOO_SHORT, (e.split(base, id, 9 * S) as EditResult.Rejected).reason)
    }

    @Test fun `delete closes the gap on the main track`() {
        val after = e.delete(base, base.mainTrack.clips[1].id).ok()
        assertEquals(listOf("a", "c"), names(after))
        assertEquals(9 * S, after.durationUs)
        assertContiguous(after)
    }

    @Test fun `duplicate and replace`() {
        val first = base.mainTrack.clips[0]
        val doubled = e.duplicate(base, first.id).ok()
        assertEquals(listOf("a", "a", "b", "c"), names(doubled))
        assertContiguous(doubled)

        val replaced = e.replace(base, first.id, video("z", 2)).ok()
        assertEquals("z", replaced.mainTrack.clips[0].media!!.name)
        assertEquals(2 * S, replaced.mainTrack.clips[0].durationUs)
        assertContiguous(replaced)
        assertEquals(RejectReason.WRONG_KIND, (e.replace(base, first.id, audio("m", 3)) as EditResult.Rejected).reason)
    }

    @Test fun `images can be stretched`() {
        val p = e.appendToMain(Project("p", "t"), listOf(image("pic"))).ok()
        val longer = e.trimEnd(p, p.mainTrack.clips[0].id, 2 * S).ok()
        assertEquals(5 * S, longer.durationUs)
    }

    @Test fun `arabic text goes to a text track and overlapping text gets a new one`() {
        val one = e.addText(base, "مرحباً بكم في مونتاج برو 2026", S).ok()
        val two = e.addText(one, "Mixed نص مختلط", 2 * S).ok()
        val textTracks = two.tracks.filter { it.type == TrackType.TEXT }
        assertEquals(2, textTracks.size)
        val three = e.addText(two, "ثالث", 8 * S).ok()
        assertEquals(2, three.tracks.count { it.type == TrackType.TEXT })
        assertEquals(RejectReason.NO_CHANGE, (e.addText(base, "   ", 0) as EditResult.Rejected).reason)
    }

    @Test fun `free clips never overlap when moved or trimmed`() {
        var p = e.addAudio(base, audio("m", 4), TrackType.MUSIC, 0).ok()
        p = e.addAudio(p, audio("n", 4), TrackType.MUSIC, 8 * S).ok()
        val track = p.tracks.single { it.type == TrackType.MUSIC }
        val second = track.clips[1].id

        val moved = e.moveClip(p, second, S).ok()
        assertEquals(4 * S, moved.findClip(second)!!.second.startUs)

        val extended = e.trimStart(moved, second, -5 * S)
        assertTrue("no room to grow leftwards", extended is EditResult.Rejected)
    }

    @Test fun `moving into a gap that is too small picks the nearest fit`() {
        var p = e.addAudio(base, audio("a1", 2), TrackType.SFX, 0).ok()
        p = e.addAudio(p, audio("a2", 2), TrackType.SFX, 3 * S).ok()
        p = e.addAudio(p, audio("a3", 2), TrackType.SFX, 10 * S).ok()
        val id = p.tracks.single { it.type == TrackType.SFX }.clips[2].id
        val moved = e.moveClip(p, id, 2 * S).ok()
        assertEquals(5 * S, moved.findClip(id)!!.second.startUs)
    }

    @Test fun `ripple delete shifts later free clips only when enabled`() {
        var p = e.addText(base, "one", 0).ok()
        p = e.addText(p, "two", 5 * S).ok()
        val track = p.tracks.single { it.type == TrackType.TEXT }
        val plain = e.delete(p, track.clips[0].id).ok()
        assertEquals(5 * S, plain.findClip(track.clips[1].id)!!.second.startUs)
        val ripple = e.delete(p, track.clips[0].id, rippleEnabled = true).ok()
        assertEquals(2 * S, ripple.findClip(track.clips[1].id)!!.second.startUs)
    }

    @Test fun `empty extra tracks disappear`() {
        val p = e.addText(base, "x", 0).ok()
        val id = p.tracks.last().clips[0].id
        assertEquals(1, e.delete(p, id).ok().tracks.size)
    }

    @Test fun `locked track refuses edits`() {
        val locked = e.setTrackLocked(base, "main", true).ok()
        val id = locked.mainTrack.clips[0].id
        for (result in listOf(
            e.delete(locked, id), e.split(locked, id, 2 * S), e.trimEnd(locked, id, -S),
            e.moveMainClip(locked, id, 2), e.setVolume(locked, id, 10),
            e.appendToMain(locked, listOf(video("d", 2))),
        )) {
            assertEquals(RejectReason.TRACK_LOCKED, (result as EditResult.Rejected).reason)
        }
    }

    @Test fun `volume and fades are clamped`() {
        val id = base.mainTrack.clips[0].id
        assertEquals(200, e.setVolume(base, id, 999).ok().findClip(id)!!.second.volumePercent)
        val faded = e.setFades(base, id, 3 * S, 3 * S).ok().findClip(id)!!.second
        assertEquals(3 * S, faded.fadeInUs)
        assertEquals(S, faded.fadeOutUs)
    }

    @Test fun `undo and redo restore exact states`() {
        var history = History(base)
        val split = e.split(history.present, base.mainTrack.clips[0].id, 2 * S).ok()
        history = history.push(split)
        val deleted = e.delete(history.present, split.mainTrack.clips[0].id).ok()
        history = history.push(deleted)
        history = history.undo()
        assertEquals(split, history.present)
        history = history.undo()
        assertEquals(base, history.present)
        assertFalse(history.canUndo)
        history = history.redo().redo()
        assertEquals(deleted, history.present)
        assertFalse(history.canRedo)
    }

    @Test fun `a drag collapses into a single undo step`() {
        val id = base.mainTrack.clips[0].id
        var history = History(base)
        for (volume in 90 downTo 50) {
            history = history.push(e.setVolume(history.present, id, volume).ok(), "volume:$id")
        }
        history = history.seal()
        assertEquals(1, history.past.size)
        assertEquals(base, history.undo().present)
    }

    @Test fun `a new edit clears redo`() {
        val history = History(1).push(2).undo().push(3)
        assertFalse(history.canRedo)
        assertEquals(3, history.present)
    }

    @Test fun `snapping pulls to the nearest edge inside the threshold`() {
        val targets = Snapping.targets(base, null, 7_500_000)
        assertEquals(4 * S, Snapping.snap(4_080_000, targets, 100_000))
        assertEquals(4_200_000L, Snapping.snap(4_200_000, targets, 100_000))
        assertEquals(7_500_000L, Snapping.snap(7_450_000, targets, 100_000))
        // Block end (3.95 s) is near the 4 s edge.
        assertEquals(2 * S, Snapping.snapBlock(1_950_000, 2 * S, targets, 100_000))
    }

    @Test fun `random edit sequences keep every invariant`() {
        repeat(300) { seed ->
            val random = Random(seed)
            val ed = editor()
            var p = threeClips(ed)
            repeat(60) {
                val clips = p.tracks.flatMap { t -> t.clips }
                val id = if (clips.isEmpty()) "none" else clips[random.nextInt(clips.size)].id
                val amount = random.nextLong(-5 * S, 5 * S)
                val result = when (random.nextInt(10)) {
                    0 -> ed.split(p, id, random.nextLong(0, 20 * S))
                    1 -> ed.trimStart(p, id, amount)
                    2 -> ed.trimEnd(p, id, amount)
                    3 -> ed.delete(p, id, random.nextBoolean())
                    4 -> ed.duplicate(p, id)
                    5 -> ed.moveMainClip(p, id, random.nextInt(0, 6))
                    6 -> ed.moveClip(p, id, random.nextLong(0, 30 * S))
                    7 -> ed.addText(p, "t", random.nextLong(0, 20 * S))
                    8 -> ed.addAudio(p, audio("m", 3), TrackType.MUSIC, random.nextLong(0, 20 * S))
                    else -> ed.appendToMain(p, listOf(video("r", 2)))
                }
                if (result is EditResult.Success) p = result.project
                assertContiguous(p)
                for (track in p.tracks) {
                    val sorted = track.clips.sortedBy { it.startUs }
                    assertEquals("seed $seed keeps order", sorted, track.clips)
                    sorted.zipWithNext().forEach { (a, b) -> assertTrue("seed $seed overlap", a.endUs <= b.startUs) }
                    for (clip in track.clips) {
                        assertTrue("seed $seed", clip.startUs >= 0 && clip.sourceInUs >= 0)
                        assertTrue("seed $seed", clip.durationUs >= MIN_CLIP_US)
                        if (!clip.isStill) assertTrue("seed $seed", clip.sourceOutUs <= clip.media!!.durationUs)
                    }
                }
                val ids = p.tracks.flatMap { t -> t.clips }.map { c -> c.id }
                assertEquals("seed $seed unique ids", ids.size, ids.toSet().size)
            }
        }
    }
}
