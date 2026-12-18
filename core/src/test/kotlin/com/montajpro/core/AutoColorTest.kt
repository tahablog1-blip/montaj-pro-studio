package com.montajpro.core

import com.montajpro.core.effects.AutoColor
import com.montajpro.core.model.ColorAdjustment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoColorTest {

    private fun frame(vararg colors: Int) = IntArray(700) { colors[it % colors.size] or (0xFF shl 24) }

    @Test
    fun darkFrameIsBrightened() {
        val stats = AutoColor.stats(frame(0x202020, 0x303030, 0x101010))
        val fix = AutoColor.correct(stats)
        assertTrue(fix.getValue(ColorAdjustment.EXPOSURE) > 30)
    }

    @Test
    fun blueCastIsWarmed() {
        val stats = AutoColor.stats(frame(0x506090, 0x405080, 0x6070A0))
        val fix = AutoColor.correct(stats)
        assertTrue(fix.getValue(ColorAdjustment.TEMPERATURE) > 0)
    }

    @Test
    fun matchingAFrameToItselfChangesNothing() {
        val stats = AutoColor.stats(frame(0x806040, 0x204060, 0xC0A080))
        assertEquals(emptyMap<ColorAdjustment, Int>(), AutoColor.match(stats, stats))
    }

    @Test
    fun matchingToABrighterWarmerFrame() {
        val dark = AutoColor.stats(frame(0x304050, 0x203040))
        val warm = AutoColor.stats(frame(0xC09060, 0xA07040))
        val fix = AutoColor.match(dark, warm)
        assertTrue(fix.getValue(ColorAdjustment.EXPOSURE) > 0)
        assertTrue(fix.getValue(ColorAdjustment.TEMPERATURE) > 0)
    }
}
