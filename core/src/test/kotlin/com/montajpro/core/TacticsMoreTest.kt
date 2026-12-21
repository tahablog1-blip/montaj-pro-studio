package com.montajpro.core

import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.model.Project
import com.montajpro.core.model.US_PER_SECOND
import com.montajpro.core.tactics.ArrowPath
import com.montajpro.core.tactics.Dot
import com.montajpro.core.tactics.LabelLook
import com.montajpro.core.tactics.MarkerGlyph
import com.montajpro.core.tactics.Placement
import com.montajpro.core.tactics.TacticEditing
import com.montajpro.core.tactics.TacticEngine
import com.montajpro.core.tactics.TacticEnter
import com.montajpro.core.tactics.TacticExit
import com.montajpro.core.tactics.TacticGeometry
import com.montajpro.core.tactics.TacticKind
import com.montajpro.core.tactics.TacticLoop
import com.montajpro.core.tactics.TacticMotion
import com.montajpro.core.tactics.TacticShot
import com.montajpro.core.tactics.TacticTool
import com.montajpro.core.tactics.drawn
import com.montajpro.core.tactics.placement
import com.montajpro.core.tactics.sanitised
import com.montajpro.core.tactics.accepts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val W = 1920
private const val H = 1080
private const val S = US_PER_SECOND

class TacticsMoreTest {
    private val e = editor()

    @Test
    fun `the new settings survive saving`() {
        val project = e.appendToMain(Project("p", "match"), listOf(video("m", 20, W, H))).ok()
        val spec = TacticTool.MARK_STEP.create(0.4f, 0.4f, W, H).copy(
            glyph = MarkerGlyph.WARNING, path = ArrowPath.ZIGZAG, look = LabelLook.BUBBLE, spreadDegrees = 77,
            scaleMetres = 90, columns = 4, rows = 3, rotationDegrees = -35, textPercent = 160, outline = true,
            motion = TacticMotion(enter = TacticEnter.TYPE, exit = TacticExit.DRAW, loop = TacticLoop.BOUNCE),
        )
        val made = e.addTactic(project, spec, 0L, 4 * S).ok()
        assertEquals(made, ProjectCodec.decode(ProjectCodec.encode(made)))
    }

    @Test
    fun `settings out of range are held`() {
        val held = TacticTool.GRID_BOXES.create(0.5f, 0.5f, W, H)
            .copy(columns = 40, rows = 0, spreadDegrees = 400, rotationDegrees = 999, textPercent = 5).sanitised()
        assertEquals(8, held.columns)
        assertEquals(1, held.rows)
        assertEquals(170, held.spreadDegrees)
        assertEquals(180, held.rotationDegrees)
        assertEquals(50, held.textPercent)
    }

    @Test
    fun `a measure gives metres for the width of the frame`() {
        val spec = TacticTool.MEASURE_DISTANCE.create(0.5f, 0.5f, W, H).copy(scaleMetres = 100)
        val (w, _) = TacticEngine.designSize(W, H)
        val metres = TacticEngine.metres(spec, Dot(0f, 0f), Dot(w / 4, 0f), w)
        assertEquals(25f, metres, 0.01f)
    }

    @Test
    fun `an angle is measured between its arms`() {
        assertEquals(90f, TacticEngine.degrees(Dot(10f, 0f), Dot(0f, 0f), Dot(0f, 10f)), 0.01f)
        assertEquals(180f, TacticEngine.degrees(Dot(-10f, 0f), Dot(0f, 0f), Dot(10f, 0f)), 0.01f)
        assertEquals(45f, TacticEngine.degrees(Dot(10f, 10f), Dot(0f, 0f), Dot(10f, 0f)), 0.01f)
    }

    @Test
    fun `a wave keeps its ends and moves off the straight way`() {
        val straight = listOf(Dot(0f, 0f), Dot(400f, 0f))
        val wave = TacticEngine.wavy(straight, ArrowPath.WAVE, 8f)
        assertTrue(wave.size > 50)
        assertEquals(0f, wave.first().y, 0.01f)
        assertEquals(400f, wave.last().x, 0.5f)
        assertTrue(wave.maxOf { kotlin.math.abs(it.y) } > 10f)
        assertEquals(straight, TacticEngine.wavy(straight, ArrowPath.STRAIGHT, 8f))
    }

    @Test
    fun `a finger stroke becomes a hand-drawn path`() {
        assertEquals(Placement.STROKE, TacticTool.PEN.placement)
        val path = (0..300).flatMap { i -> listOf(0.2f + i / 600f, 0.5f + 0.1f * kotlin.math.sin(i / 20f)) }
        val made = TacticTool.PEN.drawn(path, W, H)
        assertNotNull(made)
        made!!
        assertEquals(TacticKind.FREEHAND, made.kind)
        assertTrue(made.pointCount in 2..64)
        assertEquals(path[0], made.points[0], 0.001f)
        assertEquals(path[path.size - 2], made.points[made.points.size - 2], 0.001f)
        assertNull(TacticTool.PEN.drawn(listOf(0.5f, 0.5f, 0.501f, 0.5f), W, H))
        assertNull(TacticTool.ARROW_PASS.drawn(path, W, H))
    }

    @Test
    fun `mirroring twice gives the element back and reversing swaps its ends`() {
        val arrow = TacticTool.ARROW_CURVE.create(0.4f, 0.5f, W, H)
        val once = TacticEditing.mirror(arrow, across = true)
        assertEquals(-arrow.bendPercent, once.bendPercent)
        val twice = TacticEditing.mirror(once, across = true)
        for (i in arrow.points.indices) assertEquals(arrow.points[i], twice.points[i], 0.0001f)
        val back = TacticEditing.reverse(arrow)
        assertEquals(arrow.points[0], back.points[2], 0.0001f)
        assertEquals(arrow.points[3], back.points[1], 0.0001f)
    }

    @Test
    fun `scaling and centring keep an element whole`() {
        val zone = TacticTool.ZONE_RECT.create(0.3f, 0.3f, W, H)
        val big = TacticEditing.scale(zone, 2f, W, H)
        val wide = (zone.points[2] - zone.points[0])
        assertEquals(wide * 2, big.points[2] - big.points[0], 0.0001f)
        val centred = TacticEditing.centre(zone, across = true)
        assertEquals(0.5f, (centred.points[0] + centred.points[2]) / 2, 0.0001f)
    }

    @Test
    fun `the new elements can be picked and show their handles`() {
        val kinds = listOf(
            TacticTool.MARK_CROSS, TacticTool.VISION_CONE, TacticTool.MEASURE_DISTANCE, TacticTool.MEASURE_ANGLE,
            TacticTool.GRID_LANES, TacticTool.PEN, TacticTool.CALLOUT,
        )
        for (tool in kinds) {
            val spec = tool.create(0.5f, 0.5f, W, H)
            val handles = TacticEditing.handles(spec, 0L, W, H)
            assertTrue(tool.name, handles.size >= spec.pointCount)
            val first = handles.first()
            assertTrue(tool.name, TacticEditing.hit(spec, 0L, first.x, first.y, W, H))
            assertTrue(tool.name, !TacticEditing.hit(spec, 0L, 0.02f, 0.02f, W, H))
        }
    }

    @Test
    fun `every new move draws something`() {
        val base = TacticTool.LABEL.create(0.5f, 0.5f, W, H).copy(text = "مساحة")
        for (enter in TacticEnter.entries) for (loop in TacticLoop.entries) {
            val spec = base.copy(motion = TacticMotion(enter = enter, loop = loop))
            for (at in listOf(0L, 200_000L, 2 * S)) {
                TacticEngine.scene(listOf(TacticShot(spec, at, 5 * S)), W, H)
            }
            assertTrue("$enter $loop", TacticEngine.scene(listOf(TacticShot(spec, 2 * S, 5 * S)), W, H).nodes.isNotEmpty())
        }
        for (exit in TacticExit.entries) {
            val spec = base.copy(motion = TacticMotion(exit = exit))
            TacticEngine.scene(listOf(TacticShot(spec, 4_900_000L, 5 * S)), W, H)
        }
        assertTrue(TacticGeometry.length(listOf(Dot(0f, 0f), Dot(3f, 4f))) == 5f)
    }
}

class TacticTemplatesTest {
    @Test
    fun `every template makes drawable elements`() {
        for (template in com.montajpro.core.tactics.TacticTemplate.entries) {
            val made = template.create(0.5f, 0.5f, W, H)
            assertTrue(template.name, made.size >= 3)
            for (spec in made) {
                assertTrue(template.name, spec.kind.accepts(spec.points))
                assertEquals(template.name, spec, spec.sanitised())
                val nodes = TacticEngine.scene(listOf(TacticShot(spec, 3 * S, 5 * S)), W, H).nodes
                assertTrue("${template.name} ${spec.kind}", nodes.isNotEmpty())
            }
        }
    }
}
