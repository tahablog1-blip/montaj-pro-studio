package com.montajpro.core

import com.montajpro.core.analysis.SceneCuts
import org.junit.Assert.assertEquals
import org.junit.Test

class SceneCutsTest {

    private fun shot(color: Int, wobble: Int = 0) =
        SceneCuts.histogram(IntArray(400) { if (it < wobble) 0xFFFFFF else color })

    @Test
    fun findsTheTwoCuts() {
        val times = (0 until 40).map { it * 250_000L }
        val hist = times.indices.map { i ->
            when {
                i < 12 -> shot(0x203040, i % 3 * 10)
                i < 28 -> shot(0xC08040, i % 3 * 10)
                else -> shot(0x30A030, i % 3 * 10)
            }
        }
        assertEquals(listOf(3_000_000L, 7_000_000L), SceneCuts.find(times, hist))
    }

    @Test
    fun steadyShotHasNoCut() {
        val times = (0 until 20).map { it * 250_000L }
        val hist = times.indices.map { shot(0x506070, it % 4 * 20) }
        assertEquals(emptyList<Long>(), SceneCuts.find(times, hist))
    }

    @Test
    fun cutsTooCloseTogetherAreMerged() {
        val times = (0 until 20).map { it * 250_000L }
        val hist = times.indices.map { i -> if (i < 8) shot(0x101010) else if (i < 10) shot(0xF0F0F0) else shot(0x0000F0) }
        assertEquals(listOf(2_000_000L), SceneCuts.find(times, hist))
    }
}
