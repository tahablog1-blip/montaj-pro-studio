package com.montajpro.core

import com.montajpro.core.engine.EditResult
import com.montajpro.core.graphics.StatKind
import com.montajpro.core.graphics.Word
import com.montajpro.core.graphics.word
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.US_PER_SECOND
import com.montajpro.core.tactics.TacticKind
import com.montajpro.core.tactics.TacticTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TacticHelpersTest {
    private val e = editor()
    private val base = threeClips(e)

    @Test fun `an offside line lies over the held picture for as long as it stays`() {
        val still = MediaRef("file:///f.png", "f.png", MediaKind.IMAGE, 0, 1080, 1920)
        val line = TacticTool.LINE_OFFSIDE.create(0.5f, 0.5f, 1080, 1920)
        val result = e.offsideOnFreeze(base, base.mainTrack.clips[0].id, 2 * US_PER_SECOND, still, 3 * US_PER_SECOND, line)
        val project = (result as EditResult.Success).project
        val held = project.mainTrack.clips.first { it.media?.kind == MediaKind.IMAGE }
        val tactic = project.tracks.filter { it.type == TrackType.TACTIC }.flatMap { it.clips }.single()
        assertEquals(result.selectedClipId, tactic.id)
        assertEquals(held.startUs, tactic.startUs)
        assertEquals(held.durationUs, tactic.durationUs)
        assertEquals(TacticKind.LINE, tactic.tactic!!.kind)
    }

    @Test fun `a picture that cannot be held leaves the film as it was`() {
        val video = MediaRef("file:///v.mp4", "v.mp4", MediaKind.VIDEO, 1_000_000, 1080, 1920)
        val line = TacticTool.LINE_OFFSIDE.create(0.5f, 0.5f, 1080, 1920)
        val result = e.offsideOnFreeze(base, base.mainTrack.clips[0].id, US_PER_SECOND, video, 3 * US_PER_SECOND, line)
        assertTrue(result is EditResult.Rejected)
    }

    @Test fun `passes can be counted on the stats panel`() {
        assertTrue(StatKind.PASSES in StatKind.entries)
        assertEquals(Word.PASSES, StatKind.PASSES.word)
        assertEquals(false, StatKind.PASSES.percent)
    }
}
