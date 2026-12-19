package com.montajpro.core

import com.montajpro.core.tracking.Appearance
import com.montajpro.core.tracking.ArrayPicture
import com.montajpro.core.tracking.Detection
import com.montajpro.core.tracking.Kits
import com.montajpro.core.tracking.TrackBox
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KitsTest {
    private val grass = 0x2E7D32
    private val w = 400
    private val h = 120

    /** Small far players, 24 px tall, with grass showing round each: shirt and shorts colours given. */
    private fun pitch(players: List<Triple<Int, Int, Int>>): ArrayPicture {
        val px = IntArray(w * h) { grass }
        for ((cx, shirt, shorts) in players) {
            for (y in 48 until 72) for (x in cx - 3 until cx + 3) {
                val part = y - 48
                px[y * w + x] = when {
                    part < 4 -> 0xC68642
                    part < 13 -> shirt
                    part < 18 -> shorts
                    else -> 0x202020
                }
            }
        }
        return ArrayPicture(w, h, px)
    }

    private val white = 0xF2F2F2
    private val red = 0xC62828
    private val black = 0x111111
    /** A referee in light green, close to the colour of grass, and black shorts. */
    private val ref = 0x9CCC65

    @Test
    fun aFarPlayerIsNeverTakenForSomeoneInTheOtherKit() {
        val xs = listOf(40, 80, 120, 160, 200, 240, 280, 320, 360)
        val kits = listOf(white, white, white, white, red, red, red, red, ref)
        val picture = pitch(xs.mapIndexed { i, x -> Triple(x, kits[i], if (kits[i] == white) white else black) })
        val everyone = xs.map { x ->
            val box = TrackBox(x.toFloat(), 60f, 10f, 26f)
            Detection(box, 0.8f, Appearance.of(picture, box))
        }
        val chosen = everyone[0]
        val known = Kits.of(everyone, chosen)
        assertNotNull(known)
        known!!
        assertTrue(known.fits(everyone[1].look))
        assertFalse(known.fits(everyone[5].look))
        assertFalse(known.fits(everyone[8].look))
    }
}
