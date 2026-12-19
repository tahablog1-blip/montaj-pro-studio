package com.montajpro.core

import com.montajpro.core.captions.SpokenWord
import com.montajpro.core.captions.TranscriptCut
import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.Snapping
import com.montajpro.core.model.StoryShot
import com.montajpro.core.model.US_PER_SECOND
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val S = US_PER_SECOND

class HelperToolsTest {
    private val e = editor()
    private val base = threeClips(e)

    @Test fun `a marker is added and the same tap near it takes it away`() {
        val one = e.toggleMarker(base, 2 * S, S / 10).ok()
        assertEquals(listOf(2 * S), one.markers)
        val none = e.toggleMarker(one, 2 * S + S / 20, S / 10).ok()
        assertTrue(none.markers.isEmpty())
    }

    @Test fun `clips snap to markers`() {
        val marked = e.setMarkers(base, listOf(7 * S + 300_000, 2 * S)).ok()
        assertEquals(listOf(2 * S, 7 * S + 300_000), marked.markers)
        val targets = Snapping.targets(marked, null, null)
        assertEquals(7 * S + 300_000, Snapping.snap(7 * S + 250_000, targets, 100_000))
    }

    @Test fun `markers notes and storyboard survive saving`() {
        val p = e.setNotes(e.setMarkers(base, listOf(S, 3 * S)).ok(), "ملاحظة", listOf(StoryShot("لقطة البداية", done = true), StoryShot("الهدف"))).ok()
        val back = ProjectCodec.decode(ProjectCodec.encode(p))
        assertEquals(p.markers, back.markers)
        assertEquals("ملاحظة", back.notes)
        assertEquals(p.storyboard, back.storyboard)
    }

    @Test fun `old projects without markers still open`() {
        val back = ProjectCodec.decode(ProjectCodec.encode(base))
        assertTrue(back.markers.isEmpty() && back.notes.isEmpty() && back.storyboard.isEmpty())
    }

    @Test fun `three point edit cuts the clip under the playhead and puts the range between`() {
        val src = video("src", 20)
        val out = e.insertRange(base, src, 5 * S, 8 * S, 2 * S).ok()
        assertContiguous(out)
        val clips = out.mainTrack.clips
        assertEquals(listOf("a", "src", "a", "b", "c"), clips.map { it.media!!.name })
        assertEquals(3 * S, clips[1].durationUs)
        assertEquals(5 * S, clips[1].sourceInUs)
        assertEquals(2 * S, clips[1].startUs)
        assertEquals(18 * S, out.durationUs)
    }

    @Test fun `three point edit at a cut needs no split`() {
        val out = e.insertRange(base, video("src", 20), 0, 2 * S, 4 * S).ok()
        assertEquals(listOf("a", "src", "b", "c"), out.mainTrack.clips.map { it.media!!.name })
    }

    @Test fun `three point edit refuses a range that is too short`() {
        assertTrue(e.insertRange(base, video("src", 20), S, S + 10, 0) is EditResult.Rejected)
    }

    @Test fun `struck words become joined cuts that stay out of kept words`() {
        val words = listOf(
            SpokenWord(0.0, 0.4, "أهلا"),
            SpokenWord(0.5, 0.9, "يعني"),
            SpokenWord(1.0, 1.3, "يعني"),
            SpokenWord(1.6, 2.0, "بكم"),
        )
        val cuts = TranscriptCut.cuts(words, setOf(1, 2))
        assertEquals(1, cuts.size)
        val (a, b) = cuts[0]
        assertTrue(a >= 400_000 && a < 500_000)
        assertTrue(b > 1_300_000 && b <= 1_600_000)
        assertTrue(TranscriptCut.cuts(words, emptySet()).isEmpty())
    }
}
