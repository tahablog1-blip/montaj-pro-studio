package com.montajpro.core

import com.montajpro.core.checks.CheckKind
import com.montajpro.core.checks.FilmChecks
import com.montajpro.core.checks.LoudnessTarget
import com.montajpro.core.model.US_PER_SECOND
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val S = US_PER_SECOND

class FilmChecksTest {
    private val e = editor()
    private val base = threeClips(e)

    @Test fun `a film with a long first shot and no words is flagged`() {
        val kinds = FilmChecks.hook(base).map { it.kind }
        assertTrue(CheckKind.HOOK_NO_TEXT in kinds)
        assertTrue(CheckKind.HOOK_SLOW_START in kinds)
    }

    @Test fun `a title in the first seconds answers both hook checks`() {
        val titled = e.addText(base, "هدف!", 500_000).ok()
        val kinds = FilmChecks.hook(titled).map { it.kind }
        assertTrue(CheckKind.HOOK_NO_TEXT !in kinds)
        assertTrue(CheckKind.HOOK_SLOW_START !in kinds)
    }

    @Test fun `a quiet start is flagged only when levels are known`() {
        assertTrue(FilmChecks.hook(base).none { it.kind == CheckKind.HOOK_QUIET })
        val levels = FloatArray(400) { if (it < 75) 0f else 0.5f }
        assertTrue(FilmChecks.hook(base, levels).any { it.kind == CheckKind.HOOK_QUIET })
    }

    @Test fun `long shots are the stretches of six seconds or more with no change`() {
        val shots = FilmChecks.longShots(base)
        assertEquals(listOf(4 * S to 10 * S), shots.map { it.startUs to it.endUs })
        val covered = e.addText(base, "x", 6 * S).ok()
        assertTrue(FilmChecks.longShots(covered).isEmpty())
    }

    @Test fun `the mix adds the clips and gives a loudness`() {
        val wave = ByteArray(25 * 20) { 50 }
        val levels = FilmChecks.mixLevels(base, base.mainTrack.clips.associate { it.media!!.uri to wave })
        assertEquals(15 * 25, levels.size)
        assertEquals(0.5f, levels[10], 0.001f)
        val est = assertNotNullAnd(FilmChecks.loudness(levels))
        assertEquals(-6, est.peakDb)
        assertEquals(-11, est.lufs)
        assertEquals(-3, est.changeFor(LoudnessTarget.YOUTUBE))
        assertNull(FilmChecks.loudness(FloatArray(10)))
    }

    private fun <T> assertNotNullAnd(value: T?): T { assertNotNull(value); return value!! }
}
