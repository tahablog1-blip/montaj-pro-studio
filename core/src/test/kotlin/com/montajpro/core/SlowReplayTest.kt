package com.montajpro.core

import com.montajpro.core.engine.EditResult
import com.montajpro.core.model.Project
import com.montajpro.core.tactics.TacticTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SlowReplayTest {
    private val e = editor()
    private val s = 1_000_000L

    @Test fun `a replay plays the moment again slowly and the drawings after it move along`() {
        var p = e.appendToMain(Project("p", "match"), listOf(video("m", 20, 1920, 1080))).ok()
        val ring = TacticTool.PLAYER_RING.create(0.5f, 0.5f, 1920, 1080)
        p = e.addTactic(p, ring, 10 * s, 2 * s).ok()
        val before = p.durationUs
        val result = e.slowReplay(p, 5 * s, 2 * s, s, 50)
        assertTrue(result.toString(), result is EditResult.Success)
        val after = (result as EditResult.Success).project
        val replay = after.mainTrack.clips.first { it.id == result.selectedClipId }
        assertEquals(6 * s, replay.durationUs)
        assertEquals(6 * s, replay.startUs)
        assertEquals(3 * s, replay.sourceOutUs - replay.sourceInUs)
        assertEquals(before + 6 * s, after.durationUs)
        val moved = after.tracks.first { it.id != after.mainTrack.id }.clips.single()
        assertEquals(16 * s, moved.startUs)
    }

    @Test fun `no replay without a video there, or at full speed`() {
        val p = e.appendToMain(Project("p", "match"), listOf(video("m", 20))).ok()
        assertTrue(e.slowReplay(p, 30 * s, s, s, 50) is EditResult.Rejected)
        assertTrue(e.slowReplay(p, 5 * s, s, s, 100) is EditResult.Rejected)
    }
}
