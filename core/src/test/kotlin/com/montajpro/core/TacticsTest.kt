package com.montajpro.core

import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.codec.ProjectFormatException
import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.RejectReason
import com.montajpro.core.graphics.Group
import com.montajpro.core.graphics.Node
import com.montajpro.core.graphics.Shape
import com.montajpro.core.graphics.ShapeNode
import com.montajpro.core.graphics.TextNode
import com.montajpro.core.model.Easing
import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.US_PER_SECOND
import com.montajpro.core.render.RenderPlanner
import com.montajpro.core.render.TacticCue
import com.montajpro.core.tactics.GeometryKey
import com.montajpro.core.tactics.HandleRole
import com.montajpro.core.tactics.TacticEditing
import com.montajpro.core.tactics.TacticEngine
import com.montajpro.core.tactics.TacticEnter
import com.montajpro.core.tactics.TacticExit
import com.montajpro.core.tactics.TacticGeometry
import com.montajpro.core.tactics.TacticKind
import com.montajpro.core.tactics.TacticLoop
import com.montajpro.core.tactics.TacticMotion
import com.montajpro.core.tactics.TacticShot
import com.montajpro.core.tactics.TacticSpec
import com.montajpro.core.tactics.TacticStyle
import com.montajpro.core.tactics.TacticTool
import com.montajpro.core.tactics.ZoneForm
import com.montajpro.core.tactics.accepts
import com.montajpro.core.tactics.between
import com.montajpro.core.tactics.placement
import com.montajpro.core.tactics.through
import com.montajpro.core.tactics.Placement
import com.montajpro.core.tactics.sanitised
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

private const val S = US_PER_SECOND
private const val W = 1920
private const val H = 1080

class TacticsTest {
    private val e = editor()

    private fun project(): Project = e.appendToMain(Project("p", "match"), listOf(video("m", 20, W, H))).ok()

    private fun spec(tool: TacticTool) = tool.create(0.5f, 0.5f, W, H)

    private fun draw(spec: TacticSpec, atUs: Long, durationUs: Long = 5 * S) =
        TacticEngine.scene(listOf(TacticShot(spec, atUs, durationUs)), W, H).nodes

    private fun flatten(nodes: List<Node>): List<Node> =
        nodes.flatMap { if (it is Group) flatten(it.children) else listOf(it) }

    private fun finite(nodes: List<Node>) {
        for (node in flatten(nodes)) {
            val values: List<Float> = when (node) {
                is ShapeNode -> when (val shape = node.shape) {
                    is Shape.Rect -> listOf(shape.box.x, shape.box.y, shape.box.w, shape.box.h)
                    is Shape.Oval -> listOf(shape.box.x, shape.box.y, shape.box.w, shape.box.h)
                    is Shape.Arc -> listOf(shape.box.x, shape.box.w, shape.start, shape.sweep)
                    is Shape.Poly -> shape.points
                    is Shape.Line -> shape.points
                    is Shape.Cutout -> shape.holes.flatMap { listOf(it.x, it.y, it.w, it.h) }
                }
                is TextNode -> listOf(node.x, node.y, node.size, node.maxWidth)
                else -> emptyList()
            }
            assertTrue("a shape with a value that is not a number: $node", values.all { it.isFinite() })
        }
    }

    @Test
    fun `every tool draws something while on screen and nothing outside its time`() {
        for (tool in TacticTool.entries) {
            val made = spec(tool)
            assertTrue(tool.name, made.kind.accepts(made.points))
            assertEquals(tool.name, made, made.sanitised())
            val middle = draw(made, 2 * S)
            assertTrue(tool.name, middle.isNotEmpty())
            finite(middle)
            assertTrue(tool.name, draw(made, -1).isEmpty())
            assertTrue(tool.name, draw(made, 5 * S).isEmpty())
            for (at in listOf(0L, 1L, 150_000L, 4_999_999L)) finite(draw(made, at))
        }
    }

    @Test
    fun `degenerate shapes do not break the drawing`() {
        for (tool in TacticTool.entries) {
            val made = spec(tool)
            // Every point in the same place, in the largest and smallest sizes.
            val collapsed = made.copy(points = List(made.points.size) { 0.5f }, sizePermille = 30, smooth = true)
            finite(draw(collapsed, 2 * S))
            finite(draw(collapsed.copy(sizePermille = 600), 100_000L))
        }
        assertTrue(TacticEngine.scene(emptyList(), 0, 0).isEmpty)
    }

    @Test
    fun `a drawing arrow grows from its tail`() {
        val arrow = spec(TacticTool.ARROW_PASS).copy(
            points = listOf(0.1f, 0.5f, 0.9f, 0.5f),
            motion = TacticMotion(enter = TacticEnter.DRAW, enterUs = S, easing = Easing.LINEAR),
        )
        fun furthest(at: Long): Float = flatten(draw(arrow, at)).filterIsInstance<ShapeNode>()
            .mapNotNull { it.shape as? Shape.Poly }
            .flatMap { shape -> shape.points.filterIndexed { i, _ -> i % 2 == 0 } }
            .max()
        val (width, _) = TacticEngine.designSize(W, H)
        assertEquals(width * (0.1f + 0.8f * 0.25f), furthest(S / 4), 12f)
        assertEquals(width * (0.1f + 0.8f * 0.75f), furthest(3 * S / 4), 12f)
        assertEquals(width * 0.9f, furthest(2 * S), 1f)
    }

    @Test
    fun `arriving leaving and waiting follow the times asked for`() {
        val made = spec(TacticTool.PLAYER_RING).copy(
            motion = TacticMotion(
                enter = TacticEnter.FADE, enterUs = S, exit = TacticExit.FADE, exitUs = S,
                delayUs = S, easing = Easing.LINEAR,
            ),
        )
        assertNull("still waiting", TacticEngine.state(made, S / 2, 6 * S))
        assertEquals(0.5f, TacticEngine.state(made, S + S / 2, 6 * S)!!.alpha, 0.001f)
        assertEquals(1f, TacticEngine.state(made, 3 * S, 6 * S)!!.alpha, 0.001f)
        assertEquals(0.25f, TacticEngine.state(made, 6 * S - S / 4, 6 * S)!!.alpha, 0.001f)
        // What is being edited is shown whole whatever the moment.
        assertEquals(1f, TacticEngine.state(made, 0, 6 * S, settled = true)!!.alpha, 0.001f)
    }

    @Test
    fun `keys move an element over time and the last one removed leaves it there`() {
        var made = spec(TacticTool.PLAYER_RING).copy(points = listOf(0.2f, 0.4f))
        made = TacticEditing.addKey(made, 0)
        made = TacticEditing.place(made, listOf(0.6f, 0.8f), 2 * S)
        assertEquals(2, made.keys.size)
        val half = TacticGeometry.pointsAt(made, S)
        assertEquals(0.4f, half[0], 0.0001f)
        assertEquals(0.6f, half[1], 0.0001f)
        assertEquals(listOf(0.6f, 0.8f), TacticGeometry.pointsAt(made, 9 * S))
        // Touching a key again changes it rather than adding a neighbour.
        made = TacticEditing.place(made, listOf(0.7f, 0.8f), 2 * S + 10_000)
        assertEquals(2, made.keys.size)
        made = TacticEditing.moveKey(made, 2 * S, 4 * S)
        assertEquals(0.45f, TacticGeometry.pointsAt(made, 2 * S)[0], 0.0001f)
        made = TacticEditing.removeKey(made, 0)
        made = TacticEditing.removeKey(made, 4 * S)
        assertTrue(made.keys.isEmpty())
        assertEquals(listOf(0.7f, 0.8f), made.points)
    }

    @Test
    fun `smoothed keys pass through every key`() {
        val keys = listOf(
            GeometryKey(0, listOf(0.1f, 0.5f)),
            GeometryKey(S, listOf(0.3f, 0.2f)),
            GeometryKey(3 * S, listOf(0.6f, 0.9f)),
            GeometryKey(4 * S, listOf(0.9f, 0.4f)),
        )
        val made = spec(TacticTool.PLAYER_RING).copy(keys = keys, smooth = true)
        for (key in keys) {
            val at = TacticGeometry.pointsAt(made, key.atUs)
            assertEquals(key.points[0], at[0], 0.0001f)
            assertEquals(key.points[1], at[1], 0.0001f)
        }
        // No sudden jump anywhere along the way.
        var before = TacticGeometry.pointsAt(made, 0)
        for (step in 1..400) {
            val now = TacticGeometry.pointsAt(made, step * 10_000L)
            assertTrue(abs(now[0] - before[0]) < 0.02f && abs(now[1] - before[1]) < 0.02f)
            before = now
        }
    }

    @Test
    fun `dragging a whole element stops at the limit without squashing it`() {
        val made = spec(TacticTool.ZONE_RECT)
        val far = TacticEditing.moveBy(made, 10f, 0f, 0)
        assertEquals(made.points[2] - made.points[0], far.points[2] - far.points[0], 0.0001f)
        assertEquals(1.5f, maxOf(far.points[0], far.points[2]), 0.0001f)
    }

    @Test
    fun `touches find the element under them`() {
        fun hit(tool: TacticTool, x: Float, y: Float) = TacticEditing.hit(spec(tool), S, x, y, W, H)
        assertTrue(hit(TacticTool.PLAYER_RING, 0.5f, 0.5f))
        assertFalse(hit(TacticTool.PLAYER_RING, 0.7f, 0.5f))
        assertTrue(hit(TacticTool.ARROW_PASS, 0.5f, 0.5f))
        assertFalse(hit(TacticTool.ARROW_PASS, 0.5f, 0.2f))
        assertTrue(hit(TacticTool.ZONE_RECT, 0.52f, 0.52f))
        assertTrue(hit(TacticTool.LABEL, 0.5f, 0.5f))
        assertTrue("the card stands above its point", hit(TacticTool.NAME_TAG, 0.5f, 0.45f))
    }

    @Test
    fun `handles change what they stand for`() {
        val arrow = spec(TacticTool.ARROW_PASS).copy(points = listOf(0.2f, 0.5f, 0.8f, 0.5f))
        val bend = TacticEditing.handles(arrow, 0, W, H).first { it.role == HandleRole.BEND }
        val bent = TacticEditing.drag(arrow, bend, 0.5f, 0.3f, 0, W, H)
        // The handle follows the finger: it ends up where it was dragged to.
        val moved = TacticEditing.handles(bent, 0, W, H).first { it.role == HandleRole.BEND }
        assertEquals(0.5f, moved.x, 0.02f)
        assertEquals(0.3f, moved.y, 0.02f)

        val ring = spec(TacticTool.DIRECTION_RING)
        val size = TacticEditing.handles(ring, 0, W, H).first { it.role == HandleRole.SIZE }
        val (width, _) = TacticEngine.designSize(W, H)
        // The handle stands outside the ring, and taking hold of it without moving changes nothing.
        assertTrue(size.x > 0.5f + ring.sizePermille / 2f / width)
        assertEquals(ring.sizePermille, TacticEditing.drag(ring, size, size.x, size.y, 0, W, H).sizePermille)
        val gap = size.x - 0.5f - ring.sizePermille / 2f / width
        val grown = TacticEditing.drag(ring, size, 0.5f + 100f / width + gap, 0.5f, 0, W, H)
        assertEquals(200, grown.sizePermille)
        // The middle of the ring is nearer to its own handle than to the sizing one: it moves the ring.
        val middle = TacticEditing.handles(ring, 0, W, H).first { it.role == HandleRole.POINT }
        assertEquals(0.5f, middle.x, 0.001f)
        val direction = TacticEditing.handles(ring, 0, W, H).first { it.role == HandleRole.DIRECTION }
        assertEquals(90, TacticEditing.drag(ring, direction, 0.5f, 0.9f, 0, W, H).directionDegrees)

        val tip = TacticEditing.handles(arrow, 0, W, H).first { it.role == HandleRole.POINT && it.index == 1 }
        assertEquals(listOf(0.2f, 0.5f, 0.6f, 0.2f), TacticEditing.drag(arrow, tip, 0.6f, 0.2f, 0, W, H).points)
    }

    @Test
    fun `corners are added and removed in the points and in every key`() {
        var line = spec(TacticTool.LINE_LINK)
        line = TacticEditing.addKey(line, 0)
        line = TacticEditing.place(line, listOf(0.1f, 0.1f, 0.2f, 0.2f), S)
        line = TacticEditing.addPoint(line, 0, W, H)
        assertEquals(3, line.pointCount)
        assertTrue(line.keys.all { it.points.size == 6 })
        assertEquals(0.15f, line.keys[1].points[2], 0.0001f)
        line = TacticEditing.removePoint(line, 1)
        assertEquals(2, line.pointCount)
        assertFalse(TacticEditing.canRemovePoint(line))
        assertFalse(TacticEditing.canAddPoint(spec(TacticTool.ARROW_PASS)))
        assertTrue(TacticEditing.canAddPoint(spec(TacticTool.ZONE_FREE)))
        assertFalse(TacticEditing.canAddPoint(spec(TacticTool.ZONE_RECT)))
    }

    @Test
    fun `each element gets a layer of its own and layers reorder`() {
        var project = project()
        project = e.addTactic(project, spec(TacticTool.PLAYER_RING), S, 5 * S).ok()
        project = e.addTactic(project, spec(TacticTool.ARROW_PASS), S, 5 * S).ok()
        project = e.addTactic(project, spec(TacticTool.ZONE_RECT), 8 * S, 2 * S).ok()
        fun layers() = project.tracks.filter { it.type == TrackType.TACTIC }
        assertEquals(3, layers().size)
        assertEquals(
            listOf(TacticKind.CIRCLE, TacticKind.ARROW, TacticKind.ZONE),
            layers().map { it.clips.single().tactic!!.kind },
        )
        val ring = layers()[0]
        project = e.moveTacticLayer(project, ring.id, 5).ok()
        assertEquals(ring.id, layers().last().id)
        assertEquals(RejectReason.NO_CHANGE, (e.moveTacticLayer(project, ring.id, 1) as EditResult.Rejected).reason)

        val copied = e.duplicate(project, ring.clips.single().id).ok()
        val after = copied.tracks.filter { it.type == TrackType.TACTIC }
        assertEquals(4, after.size)
        assertEquals(S, after.last().clips.single().startUs)
        assertTrue(after.last().clips.single().tactic!!.points[0] > ring.clips.single().tactic!!.points[0])

        project = e.delete(project, ring.clips.single().id).ok()
        assertEquals(2, layers().size)
        assertEquals(20 * S, project.durationUs)
    }

    @Test
    fun `a locked layer is left alone`() {
        var project = e.addTactic(project(), spec(TacticTool.PLAYER_RING), 0, 5 * S).ok()
        val track = project.tracks.last()
        project = e.setTrackLocked(project, track.id, true).ok()
        val clip = track.clips.single()
        for (result in listOf(
            e.updateTactic(project, clip.id, clip.tactic!!.copy(sizePermille = 200)),
            e.delete(project, clip.id),
            e.moveClip(project, clip.id, 3 * S),
        )) {
            assertEquals(RejectReason.TRACK_LOCKED, (result as EditResult.Rejected).reason)
        }
    }

    @Test
    fun `trimming and splitting keep keys on the same moments of the film`() {
        var made = TacticEditing.addKey(spec(TacticTool.PLAYER_RING).copy(points = listOf(0.1f, 0.5f)), 0)
        made = TacticEditing.place(made, listOf(0.9f, 0.5f), 8 * S)
        var project = e.addTactic(project(), made, 2 * S, 8 * S).ok()
        val id = project.tracks.last().clips.single().id
        fun at(p: Project, filmUs: Long): Float {
            val clip = p.tracks.filter { it.type == TrackType.TACTIC }.flatMap { it.clips }
                .first { filmUs >= it.startUs && filmUs < it.endUs }
            return TacticGeometry.pointsAt(clip.tactic!!, filmUs - clip.startUs)[0]
        }
        assertEquals(0.5f, at(project, 6 * S), 0.001f)

        val trimmed = e.trimStart(project, id, 2 * S).ok()
        assertEquals(0.5f, at(trimmed, 6 * S), 0.001f)

        project = e.split(project, id, 5 * S).ok()
        val parts = project.tracks.last().clips
        assertEquals(2, parts.size)
        for (second in listOf(3L, 4L, 6L, 9L)) assertEquals(0.1f + 0.8f * (second - 2) / 8, at(project, second * S), 0.001f)
        // No second arrival or departure in the middle of the element.
        assertEquals(TacticExit.NONE, parts[0].tactic!!.motion.exit)
        assertEquals(TacticEnter.NONE, parts[1].tactic!!.motion.enter)
    }

    @Test
    fun `a saved project keeps every setting of an element`() {
        val changed = TacticSpec(
            kind = TacticKind.ARROW,
            points = listOf(0.125f, 0.25f, 0.75f, 0.5f),
            style = TacticStyle(
                color = 0xFF123456.toInt(), color2 = 0xFFABCDEF.toInt(), gradient = true, widthPermille = 21,
                opacityPercent = 66, fillPercent = 44, glowPercent = 12, dashed = true,
            ),
            motion = TacticMotion(
                enter = TacticEnter.SCALE, enterUs = 123_000, exit = TacticExit.SCALE, exitUs = 456_000,
                delayUs = 78_000, loop = TacticLoop.FLOW, speedPercent = 150, easing = Easing.EASE_IN_OUT,
            ),
            sizePermille = 222, flattenPercent = 55, bendPercent = -33,
            tail = com.montajpro.core.tactics.ArrowHead.DOT, head = com.montajpro.core.tactics.ArrowHead.BAR,
            headPercent = 140, twin = true, taper = true, smooth = true, dots = false,
            ring = com.montajpro.core.tactics.RingStyle.DOUBLE,
            zone = com.montajpro.core.tactics.ZoneForm.ELLIPSE,
            text = "ضغط \"عالٍ\"", number = "10", directionDegrees = 270, dimPercent = 71,
            keys = listOf(
                GeometryKey(0, listOf(0.1f, 0.2f, 0.3f, 0.4f), Easing.EASE_OUT),
                GeometryKey(S, listOf(0.5f, 0.6f, 0.7f, 0.8f)),
            ),
        )
        var project = e.addTactic(project(), changed, S, 4 * S).ok()
        project = e.addTactic(project, spec(TacticTool.LABEL), S, 4 * S).ok()
        project = e.setTrackMuted(project, project.tracks.last().id, true).ok()
        assertEquals(project, ProjectCodec.decode(ProjectCodec.encode(project)))
        for (tool in TacticTool.entries) {
            val made = e.addTactic(project(), spec(tool), 0, S).ok()
            assertEquals(tool.name, made, ProjectCodec.decode(ProjectCodec.encode(made)))
        }
    }

    @Test
    fun `a damaged element is refused`() {
        val project = e.addTactic(project(), spec(TacticTool.ARROW_PASS), 0, S).ok()
        val good = ProjectCodec.encode(project)
        assertThrows(ProjectFormatException::class.java) {
            ProjectCodec.decode(good.replace("\"kind\":\"ARROW\"", "\"kind\":\"SPIRAL\""))
        }
        assertThrows(ProjectFormatException::class.java) {
            ProjectCodec.decode(good.replace("\"kind\":\"ARROW\"", "\"kind\":\"CIRCLE\""))
        }
        assertThrows(ProjectFormatException::class.java) {
            ProjectCodec.decode(good.replace("\"tactic\":{", "\"gone\":{"))
        }
    }

    @Test
    fun `the render plan carries shown layers from the bottom up`() {
        var project = e.addTactic(project(), spec(TacticTool.ZONE_RECT), 0, 5 * S).ok()
        project = e.addTactic(project, spec(TacticTool.ARROW_PASS), 18 * S, 5 * S).ok()
        project = e.addTactic(project, spec(TacticTool.LABEL), 25 * S, S).ok()
        project = e.addTactic(project, spec(TacticTool.PLAYER_RING), 0, S).ok()
        project = e.setTrackMuted(project, project.tracks.last().id, true).ok()
        val cues = RenderPlanner.plan(project)!!.tactics
        assertEquals(listOf(TacticKind.ZONE, TacticKind.ARROW), cues.map { it.spec.kind })
        assertEquals("cut to the end of the film", 20 * S, cues[1].endUs)
    }

    @Test
    fun `two spotlights share one darkening`() {
        val one = spec(TacticTool.SPOTLIGHT)
        val two = TacticTool.SPOTLIGHT.create(0.2f, 0.7f, W, H)
        val nodes = TacticEngine.scene(listOf(TacticShot(one, S, 5 * S), TacticShot(two, S, 5 * S)), W, H).nodes
        val cutouts = flatten(nodes).filterIsInstance<ShapeNode>().mapNotNull { it.shape as? Shape.Cutout }
        assertEquals(3, cutouts.size)
        assertTrue(cutouts.all { it.holes.size == 2 })
        assertNotNull(cutouts.first())
    }

    @Test
    fun `a stroke draws an arrow from where it began to where it ended`() {
        val drawn = TacticTool.ARROW_PASS.between(0.2f, 0.6f, 0.7f, 0.3f, W, H)!!
        assertEquals(listOf(0.2f, 0.6f, 0.7f, 0.3f), drawn.points)
        assertEquals(TacticTool.ARROW_PASS.create(0.5f, 0.5f, W, H).style, drawn.style)
        assertNull("a touch is not a stroke", TacticTool.ARROW_PASS.between(0.2f, 0.6f, 0.205f, 0.6f, W, H))
        assertNull("a ring is placed, not drawn", TacticTool.PLAYER_RING.between(0.2f, 0.6f, 0.7f, 0.3f, W, H))
        TacticTool.entries.filter { it.placement == Placement.DRAG }.forEach { tool ->
            val spec = tool.between(0.1f, 0.2f, 0.8f, 0.9f, W, H)!!
            assertTrue(tool.name, spec.kind.accepts(spec.points))
        }
    }

    @Test
    fun `touched points make a line or a free zone once there are enough`() {
        val two = listOf(0.2f, 0.2f, 0.3f, 0.5f)
        assertEquals(two, TacticTool.LINE_UNIT.through(two, W, H)!!.points)
        assertNull("a zone needs three corners", TacticTool.ZONE_FREE.through(two, W, H))
        assertEquals(3, TacticTool.ZONE_FREE.through(two + listOf(0.6f, 0.4f), W, H)!!.pointCount)
        assertNull(TacticTool.LINE_UNIT.through(listOf(0.2f, 0.2f), W, H))
        assertNull("no more than twelve", TacticTool.LINE_UNIT.through(List(26) { 0.5f }, W, H))
        assertNull(TacticTool.ARROW_PASS.through(two, W, H))
    }

    @Test
    fun `a zone changes form without moving`() {
        var oval = spec(TacticTool.ZONE_OVAL)
        oval = TacticEditing.addKey(oval, 0)
        val free = TacticEditing.reform(oval, ZoneForm.POLYGON)
        assertEquals(4, free.pointCount)
        assertEquals(4, free.keys.single().points.size / 2)
        assertTrue(free.kind.accepts(free.points))
        val back = TacticEditing.reform(free, ZoneForm.ELLIPSE)
        assertEquals(oval.points, back.points)
        assertEquals(oval.keys.single().points, back.keys.single().points)
        assertEquals(ZoneForm.RECT, TacticEditing.reform(oval, ZoneForm.RECT).zone)
        assertEquals(2, TacticEditing.reform(oval, ZoneForm.RECT).pointCount)
    }

    @Test
    fun `a touch picks the topmost element on screen`() {
        val zone = TacticCue("zone", spec(TacticTool.ZONE_RECT), 0, 5 * S)
        val ring = TacticCue("ring", spec(TacticTool.PLAYER_RING), 0, 2 * S)
        val cues = listOf(zone, ring)
        assertEquals("ring", TacticEditing.pick(cues, S, 0.5f, 0.5f, W, H))
        assertEquals("zone", TacticEditing.pick(cues, 3 * S, 0.5f, 0.5f, W, H))
        assertNull(TacticEditing.pick(cues, S, 0.02f, 0.02f, W, H))
        assertNull(TacticEditing.pick(cues, 6 * S, 0.5f, 0.5f, W, H))
    }
}
