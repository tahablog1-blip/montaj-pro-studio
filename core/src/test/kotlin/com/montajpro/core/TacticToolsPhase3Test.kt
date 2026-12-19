package com.montajpro.core

import com.montajpro.core.codec.Json
import com.montajpro.core.codec.TacticCodec
import com.montajpro.core.graphics.Group
import com.montajpro.core.graphics.Node
import com.montajpro.core.graphics.TextNode
import com.montajpro.core.tactics.TacticEngine
import com.montajpro.core.tactics.TacticGroup
import com.montajpro.core.tactics.TacticShot
import com.montajpro.core.tactics.TacticSpec
import com.montajpro.core.tactics.TacticTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TacticToolsPhase3Test {
    private val w = 1920
    private val h = 1080

    private fun nodes(spec: TacticSpec): List<Node> =
        flat(TacticEngine.scene(listOf(TacticShot(spec, 3_000_000, 5_000_000)), w, h).nodes)

    private fun flat(list: List<Node>): List<Node> = list.flatMap { if (it is Group) flat(it.children) else listOf(it) }

    private fun words(spec: TacticSpec) = nodes(spec).filterIsInstance<TextNode>().map { it.text }

    @Test fun `the new groups each hold tools, and none of the older tools is gone`() {
        for (group in listOf(TacticGroup.PASSING, TacticGroup.DEFENCE, TacticGroup.ATTACK, TacticGroup.EXPLAIN)) {
            assertTrue(group.name, TacticTool.entries.count { it.group == group } >= 4)
        }
        assertEquals(87, TacticTool.entries.size)
    }

    @Test fun `a speed is the measured distance over the time set`() {
        assertEquals("36 km/h", TacticEngine.speedIn("~ km/h", 30f, 30))
        assertEquals("? km/h", TacticEngine.speedIn("~ km/h", 30f, 0))
        assertEquals("12 m", TacticEngine.speedIn("12 m", 30f, 30))
    }

    @Test fun `the speed tool shows a speed on the picture`() {
        val spec = TacticTool.MEASURE_SPEED.create(0.5f, 0.5f, w, h)
        val metres = spec.scaleMetres * 320f / TacticEngine.designSize(w, h).first
        val expected = Math.round(metres / 3f * 3.6f)
        assertTrue(words(spec).toString(), words(spec).any { it.contains("$expected km/h") })
    }

    @Test fun `a run of passes ends in an arrow head and a line without it does not`() {
        val chain = TacticTool.PASS_CHAIN.create(0.5f, 0.5f, w, h)
        val with = nodes(chain).size
        val without = nodes(chain.copy(lineHead = false)).size
        assertTrue("$with > $without", with > without)
    }

    @Test fun `an overload zone carries its words`() {
        assertTrue(words(TacticTool.ATT_OVERLOAD.create(0.5f, 0.5f, w, h)).any { it.contains("+1") })
        assertTrue(words(TacticTool.ZONE_CONTROL.create(0.5f, 0.5f, w, h)).isEmpty())
    }

    @Test fun `the arrow head and the time are kept when saved`() {
        val spec = TacticTool.PASS_ONE_TWO.create(0.5f, 0.5f, w, h).copy(spanTenths = 45)
        val back = TacticCodec.readSpec(Json.parse(Json.write(TacticCodec.spec(spec))))!!
        assertTrue(back.lineHead)
        assertEquals(45, back.spanTenths)
        assertEquals(spec, back)
    }
}
