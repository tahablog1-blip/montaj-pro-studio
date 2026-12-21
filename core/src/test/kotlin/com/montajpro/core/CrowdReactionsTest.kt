package com.montajpro.core

import com.montajpro.core.audio.CrowdMoment
import com.montajpro.core.audio.CrowdPlacement
import com.montajpro.core.audio.CrowdReactions
import com.montajpro.core.audio.MarkedMoment
import com.montajpro.core.audio.SoundAnalysis
import com.montajpro.core.engine.EditResult
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.US_PER_SECOND
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val S = US_PER_SECOND

class CrowdReactionsTest {
    private val e = editor()
    private val perSecond = SoundAnalysis.PEAKS_PER_SECOND

    private fun levels(seconds: Int, loud: List<Pair<Int, Int>>): FloatArray =
        FloatArray(seconds * perSecond) { i ->
            val t = i / perSecond
            if (loud.any { (a, b) -> t in a until b }) 0.9f else 0.2f + (i % 3) * 0.01f
        }

    @Test fun `every moment has sounds and every sound is long enough`() {
        for (m in CrowdMoment.entries) assertTrue(m.name, CrowdReactions.of(m).isNotEmpty())
        assertEquals(53, CrowdReactions.catalog.size)
        assertEquals(53, CrowdReactions.catalog.map { it.id }.toSet().size)
        assertTrue(CrowdReactions.catalog.all { it.durationUs >= S })
    }

    @Test fun `a long loud stretch is a goal with a celebration after it`() {
        val found = CrowdReactions.detect(levels(40, listOf(15 to 20)), emptyList(), 40 * S)
        val goal = found.single { it.moment == CrowdMoment.GOAL }
        assertTrue(goal.atUs in 14 * S..16 * S)
        assertTrue(found.any { it.moment == CrowdMoment.CELEBRATION && it.atUs > goal.atUs })
    }

    @Test fun `a short loud burst is a near miss`() {
        val found = CrowdReactions.detect(levels(30, listOf(10 to 11)), emptyList(), 30 * S)
        assertEquals(CrowdMoment.NEAR_MISS, found.single().moment)
    }

    @Test fun `a steady film has no moments`() {
        assertTrue(CrowdReactions.detect(FloatArray(30 * perSecond) { 0.3f }, emptyList(), 30 * S).isEmpty())
    }

    @Test fun `busy picture without a loud answer is a build up`() {
        val motion = (0 until 60).map { i -> i * 500_000L to if (i in 20..26) 0.6f else 0.02f }
        val found = CrowdReactions.detect(FloatArray(30 * perSecond) { 0.3f }, motion, 30 * S)
        assertEquals(listOf(CrowdMoment.BUILDUP), found.map { it.moment })
        assertEquals(10 * S, found[0].atUs)
    }

    @Test fun `close moments keep the stronger one`() {
        val kept = CrowdReactions.tidy(
            listOf(MarkedMoment(10 * S, CrowdMoment.BUILDUP), MarkedMoment(12 * S, CrowdMoment.GOAL), MarkedMoment(30 * S, CrowdMoment.SAVE)),
            40 * S,
        )
        assertEquals(listOf(CrowdMoment.GOAL, CrowdMoment.SAVE), kept.map { it.moment })
        assertEquals(10 * S, kept[0].atUs)
    }

    @Test fun `the plan lays a quiet bed under the whole film and a sound at each moment`() {
        val plan = CrowdReactions.plan(listOf(MarkedMoment(10 * S, CrowdMoment.GOAL), MarkedMoment(20 * S, CrowdMoment.SAVE)), 70 * S)
        val bed = plan.filter { it.bed }
        assertEquals(0L, bed.first().atUs)
        assertEquals(70 * S, bed.maxOf { it.atUs + it.lengthUs })
        assertTrue(bed.all { it.volumePercent < 50 })
        val reactions = plan.filterNot { it.bed }
        assertEquals(2, reactions.size)
        assertEquals(CrowdMoment.GOAL, CrowdReactions.sound(reactions[0].soundId)!!.moment)
        assertTrue(reactions[0].atUs + reactions[0].lengthUs <= 20 * S + 800_000)
        assertEquals(CrowdMoment.SAVE, CrowdReactions.sound(reactions[1].soundId)!!.moment)
    }

    @Test fun `two goals get two different recordings and a new seed changes them`() {
        val moments = listOf(MarkedMoment(5 * S, CrowdMoment.GOAL), MarkedMoment(40 * S, CrowdMoment.GOAL))
        val a = CrowdReactions.plan(moments, 80 * S, withBed = false)
        assertEquals(2, a.size)
        assertFalse(a[0].soundId == a[1].soundId)
        val b = CrowdReactions.plan(moments, 80 * S, withBed = false, seed = 1)
        assertFalse(a[0].soundId == b[0].soundId)
    }

    @Test fun `the stands go on effect tracks and can be taken off again`() {
        val base = threeClips(e)
        val media = audio("crowd/goal1", 12)
        val out = e.addCrowd(base, listOf(media to CrowdPlacement("goal1", 2 * S, 5 * S, 90, 100_000, 4 * S))).ok()
        val clip = out.tracks.single { it.type == TrackType.SFX }.clips.single()
        assertEquals(2 * S, clip.startUs)
        assertEquals(5 * S, clip.durationUs)
        assertEquals(90, clip.volumePercent)
        assertEquals(2_500_000L, clip.fadeOutUs)
        val back = e.removeSfxWhere(out) { it.media?.name == "crowd/goal1" }.ok()
        assertTrue(back.tracks.none { it.type == TrackType.SFX })
        assertTrue(e.removeSfxWhere(back) { true } is EditResult.Rejected)
    }

    @Test fun `ducking can lower the stands under the commentary only`() {
        val base = threeClips(e)
        val crowd = e.addCrowd(base, listOf(audio("crowd/amb4", 30) to CrowdPlacement("amb4", 0, 15 * S, 35, 0, 0, bed = true))).ok()
        val voice = e.addAudio(crowd, audio("voice", 10), TrackType.VOICE, 0).ok()
        val voiceClip = voice.tracks.single { it.type == TrackType.VOICE }.clips.single()
        val out = e.duckMusic(voice, mapOf(voiceClip.id to listOf(S to 3 * S)), 60, setOf(TrackType.SFX)).ok()
        val bed = out.tracks.single { it.type == TrackType.SFX }.clips.single()
        assertEquals(listOf(S, 3 * S), bed.audio.ducks)
        assertEquals(60, bed.audio.duckPercent)
    }
}
