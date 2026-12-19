package com.montajpro.core

import com.montajpro.core.tracking.ArrayPicture
import com.montajpro.core.tracking.PlayerPatch
import com.montajpro.core.tracking.TrackBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerPatchTest {
    private val grass = 0x2E7D32

    /** A player 40 px tall: white shirt, blue shorts, dark socks, standing with his middle at [cx], [cy]. */
    private fun field(cx: Int, cy: Int): ArrayPicture {
        val w = 320
        val h = 180
        val px = IntArray(w * h) { grass }
        for (y in cy - 20 until cy + 20) for (x in cx - 6 until cx + 6) {
            val part = y - (cy - 20)
            px[y * w + x] = when {
                part < 6 -> 0xC68642
                part < 20 -> 0xFFFFFF
                part < 30 -> 0x1565C0
                else -> 0x202020
            }
        }
        return ArrayPicture(w, h, px)
    }

    @Test
    fun findsHimWhereHeRan() {
        val patch = PlayerPatch.of(field(100, 90), TrackBox(100f, 90f, 14f, 42f))!!
        val match = patch.find(field(112, 94), TrackBox(104f, 90f, 14f, 42f))!!
        assertTrue("score ${match.score}", match.score > 0.9f)
        assertEquals(112f, match.box.cx, 2f)
        assertEquals(94f, match.box.cy, 2f)
    }

    @Test
    fun grassAloneIsNoPatch() {
        val empty = ArrayPicture(100, 100, IntArray(100 * 100) { grass })
        assertNull(PlayerPatch.of(empty, TrackBox(50f, 50f, 14f, 42f)))
    }

    @Test
    fun aPlayerIsNotFoundInEmptyGrass() {
        val patch = PlayerPatch.of(field(100, 90), TrackBox(100f, 90f, 14f, 42f))!!
        val empty = ArrayPicture(320, 180, IntArray(320 * 180) { grass })
        val match = patch.find(empty, TrackBox(100f, 90f, 14f, 42f))
        assertTrue(match == null || match.score < 0.6f)
    }
}
