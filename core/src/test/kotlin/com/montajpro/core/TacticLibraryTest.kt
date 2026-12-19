package com.montajpro.core

import com.montajpro.core.tactics.TacticLibrary
import com.montajpro.core.tactics.TacticTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TacticLibraryTest {
    private val pass = TacticTool.PASS_THROUGH.create(0.4f, 0.5f, 1920, 1080)
    private val press = TacticTool.ZONE_PRESS.create(0.6f, 0.4f, 1920, 1080)
        .copy(text = "ضغط")

    @Test fun `times are kept from the first element on`() {
        val saved = TacticLibrary.of("a", "  هجمة مرتدة  ", 5L, listOf(Triple(4_000_000L, 2_000_000L, press), Triple(3_000_000L, 1_500_000L, pass)))!!
        assertEquals("هجمة مرتدة", saved.name)
        assertEquals(listOf(0L, 1_000_000L), saved.pieces.map { it.offsetUs })
        assertEquals(3_000_000L, saved.lengthUs)
        assertNull(TacticLibrary.of("b", "x", 0L, emptyList()))
    }

    @Test fun `a saved tactic reads back the same`() {
        val saved = TacticLibrary.of("a", "خطة", 7L, listOf(Triple(0L, 2_000_000L, pass), Triple(500_000L, 1_000_000L, press)))!!
        assertEquals(saved, TacticLibrary.read(TacticLibrary.write(saved)))
    }

    @Test fun `a damaged file is not read`() {
        assertNull(TacticLibrary.read("not json"))
        assertNull(TacticLibrary.read("""{"id":"a","pieces":[{"spec":{"kind":"NOPE"},"offset":0,"length":1}]}"""))
    }
}
