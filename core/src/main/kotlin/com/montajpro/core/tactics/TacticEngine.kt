package com.montajpro.core.tactics

import com.montajpro.core.graphics.Anchor
import com.montajpro.core.graphics.Box
import com.montajpro.core.graphics.Colors
import com.montajpro.core.graphics.Fill
import com.montajpro.core.graphics.Group
import com.montajpro.core.graphics.Node
import com.montajpro.core.graphics.Scene
import com.montajpro.core.graphics.Shadow
import com.montajpro.core.graphics.Shape
import com.montajpro.core.graphics.ShapeNode
import com.montajpro.core.graphics.Stroke
import com.montajpro.core.graphics.TextNode
import com.montajpro.core.graphics.easeBack
import com.montajpro.core.graphics.ramp
import com.montajpro.core.model.hasArabic
import com.montajpro.core.motion.Keyframes
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** One element to draw, at a moment counted from its own start. */
data class TacticShot(
    val spec: TacticSpec,
    val localUs: Long,
    val durationUs: Long,
    /** Shown as if fully arrived, so that what is being edited can be seen at any moment. */
    val settled: Boolean = false,
)

/** How far an element is through arriving and leaving at one moment. */
data class TacticState(
    val alpha: Float,
    val scale: Float = 1f,
    /** Part of lines and outlines drawn so far. */
    val drawn: Float = 1f,
    /** Insides come after the outline when an element draws itself. */
    val fill: Float = 1f,
    /** Seconds since it arrived, times its speed; drives movement that repeats. */
    val clock: Float = 0f,
)

/** Where the parts of a name card are, in design units. */
internal data class CardLayout(val badge: Box?, val name: Box?, val pointer: Float, val whole: Box)

/**
 * Turns tactical elements into plain shapes. The studio's preview and the export both draw what this
 * returns, so one cannot disagree with the other.
 */
object TacticEngine {
    private const val FONT = "cairo"
    private const val PULSE_SECONDS = 1.2f

    /** The frame in design units: its short side is 1000. */
    fun designSize(width: Int, height: Int): Pair<Float, Float> {
        val short = minOf(width, height).coerceAtLeast(1)
        return width * 1000f / short to height * 1000f / short
    }

    /** Null while the element is not on screen. */
    fun state(spec: TacticSpec, localUs: Long, durationUs: Long, settled: Boolean = false): TacticState? {
        if (durationUs <= 0 || localUs < 0 || localUs >= durationUs) return null
        val motion = spec.motion
        val speed = motion.speedPercent / 100f
        val since = localUs - motion.delayUs
        val clock = maxOf(0L, since) / 1_000_000f * speed
        if (settled) return TacticState(alpha = 1f, clock = clock)
        if (since < 0) return null
        val room = (durationUs - motion.delayUs).coerceAtLeast(1)

        var alpha = 1f
        var scale = 1f
        var drawn = 1f
        var fill = 1f
        val enterUs = minOf(motion.enterUs, room)
        if (motion.enter != TacticEnter.NONE && enterUs > 0 && since < enterUs) {
            val p = since / enterUs.toFloat()
            val eased = Keyframes.ease(motion.easing, p)
            when (motion.enter) {
                TacticEnter.FADE -> alpha = eased
                TacticEnter.SCALE -> {
                    scale = 0.3f + 0.7f * easeBack(p)
                    alpha = ramp(p, 0f, 0.4f)
                }
                TacticEnter.DRAW -> {
                    drawn = eased
                    fill = ramp(p, 0.6f, 1f)
                    alpha = ramp(p, 0f, 0.1f)
                }
                TacticEnter.NONE -> Unit
            }
        }
        val exitUs = minOf(motion.exitUs, room)
        val left = durationUs - localUs
        if (motion.exit != TacticExit.NONE && exitUs > 0 && left < exitUs) {
            val q = left / exitUs.toFloat()
            alpha *= q
            if (motion.exit == TacticExit.SCALE) scale *= 0.4f + 0.6f * q
        }
        return TacticState(alpha, scale, drawn, fill, clock)
    }

    /** Every element of one moment, the later ones on top, over one shared darkening for spotlights. */
    fun scene(shots: List<TacticShot>, width: Int, height: Int): Scene {
        val (w, h) = designSize(width, height)
        if (width <= 0 || height <= 0) return Scene(w, h, emptyList())
        val live = shots.mapNotNull { shot ->
            state(shot.spec, shot.localUs, shot.durationUs, shot.settled)?.let { shot to it }
        }
        val nodes = ArrayList<Node>()
        darkness(live, w, h, nodes)
        for ((shot, state) in live) nodes += element(shot, state, w, h)
        return Scene(w, h, nodes)
    }

    private fun darkness(live: List<Pair<TacticShot, TacticState>>, w: Float, h: Float, out: MutableList<Node>) {
        val lit = live.filter { it.first.spec.kind == TacticKind.SPOTLIGHT }
        if (lit.isEmpty()) return
        val amount = lit.maxOf { (shot, state) ->
            shot.spec.dimPercent / 100f * state.alpha * shot.spec.style.opacityPercent / 100f
        }.coerceIn(0f, 0.95f)
        if (amount <= 0.004f) return
        val holes = lit.map { (shot, state) ->
            val spec = shot.spec
            val feet = TacticGeometry.dots(TacticGeometry.pointsAt(spec, shot.localUs), w, h)[0]
            body(spec, feet).scaled(state.scale)
        }
        // Three layers with ever larger holes give the edge of the light some softness.
        val each = 1f - (1f - amount).pow(1f / 3f)
        val everywhere = Box(-20f, -20f, w + 40f, h + 40f)
        for (step in 0..2) {
            out += ShapeNode(
                Shape.Cutout(everywhere, holes.map { it.scaled(1f + step * 0.13f) }),
                fill = Fill.Solid(Colors.alpha(Colors.BLACK, each)),
            )
        }
    }

    /** The space a spotlight leaves lit around the player standing on [feet]. */
    internal fun body(spec: TacticSpec, feet: Dot): Box {
        val size = spec.sizePermille.toFloat()
        return Box.centred(feet.x, feet.y - size * 0.85f, size * 1.25f, size * 2.3f)
    }

    private fun element(shot: TacticShot, state: TacticState, w: Float, h: Float): List<Node> {
        val spec = shot.spec
        val points = TacticGeometry.pointsAt(spec, shot.localUs)
        if (!spec.kind.accepts(points)) return emptyList()
        val dots = TacticGeometry.dots(points, w, h)
        val brush = Brush(spec, state)
        if (brush.alpha <= 0.004f) return emptyList()
        when (spec.kind) {
            TacticKind.CIRCLE -> circle(brush, dots[0])
            TacticKind.ARROW -> arrow(brush, dots[0], dots[1])
            TacticKind.LINE -> line(brush, dots)
            TacticKind.ZONE -> zone(brush, dots)
            TacticKind.TAG -> tag(brush, dots[0])
            TacticKind.SPOTLIGHT -> spotlight(brush, dots[0])
            TacticKind.LABEL -> label(brush, dots[0])
        }
        if (state.scale == 1f) return brush.nodes
        val cx = dots.sumOf { it.x.toDouble() }.toFloat() / dots.size
        val cy = dots.sumOf { it.y.toDouble() }.toFloat() / dots.size
        return listOf(Group(brush.nodes, scaleX = state.scale, scaleY = state.scale, pivotX = cx, pivotY = cy))
    }

    /** What every drawing function needs: the settings, the moment and somewhere to put shapes. */
    private class Brush(val spec: TacticSpec, val state: TacticState) {
        val style = spec.style
        val nodes = ArrayList<Node>()
        val loop = spec.motion.loop
        val width = style.widthPermille.toFloat()

        /** 0 to 1 and over again while pulsing. */
        val beat = (state.clock / PULSE_SECONDS) % 1f
        val breathing = if (loop == TacticLoop.PULSE) 0.5f + 0.5f * cos(beat * 2 * PI.toFloat()) else 1f
        val alpha = state.alpha * style.opacityPercent / 100f

        fun colour(argb: Int = style.color, strength: Float = 1f): Int =
            Colors.alpha(argb or Colors.BLACK, alpha * strength)

        /** A halo of the element's colour, or without it a dark edge that lifts it off the grass. */
        fun shade(strength: Float = 1f): Shadow =
            if (style.glowPercent > 0) {
                Shadow(colour(style.color, style.glowPercent / 100f * strength), blur = 10f + width * 2.2f)
            } else {
                Shadow(colour(Colors.BLACK, 0.4f * strength), blur = 8f, dy = 3f)
            }

        /** Dashes march towards the end of the line while the element flows. */
        fun phase(speed: Float = 90f): Float = if (loop == TacticLoop.FLOW) -state.clock * speed else 0f

        fun stroke(argb: Int, thickness: Float = width): Stroke =
            if (style.dashed) {
                Stroke(argb, thickness, dash = thickness * 2.6f, gap = thickness * 2.4f, phase = phase(), round = true)
            } else {
                Stroke(argb, thickness, round = true)
            }

        fun add(node: Node) {
            nodes.add(node)
        }

        /** Small bright strokes running along a solid line, to show which way it goes. */
        fun runners(path: List<Dot>) {
            if (loop != TacticLoop.FLOW || style.dashed || path.size < 2) return
            val thickness = (width * 0.34f).coerceAtLeast(2f)
            add(
                ShapeNode(
                    Shape.Line(flat(path)),
                    stroke = Stroke(
                        colour(Colors.WHITE, 0.85f), thickness,
                        dash = width * 2f, gap = width * 5f, phase = phase(130f), round = true,
                    ),
                ),
            )
        }
    }

    private fun flat(dots: List<Dot>): List<Float> {
        val out = ArrayList<Float>(dots.size * 2)
        dots.forEach {
            out.add(it.x)
            out.add(it.y)
        }
        return out
    }

    private fun perimeter(w: Float, h: Float): Float {
        val a = w / 2
        val b = h / 2
        return PI.toFloat() * (3 * (a + b) - sqrt((3 * a + b) * (a + 3 * b)))
    }

    private fun circle(brush: Brush, centre: Dot) {
        val spec = brush.spec
        val w = spec.sizePermille.toFloat()
        val h = w * spec.flattenPercent / 100f
        val box = Box.centred(centre.x, centre.y, w, h)
        val inside = brush.style.fillPercent / 100f * brush.state.fill
        if (inside > 0f) {
            brush.add(ShapeNode(Shape.Oval(box), fill = Fill.Solid(brush.colour(strength = inside))))
        }
        val drawn = brush.state.drawn
        val outline = if (drawn < 1f) Shape.Arc(box, -90f, 360f * drawn) else Shape.Oval(box)
        val around = perimeter(w, h)
        val dashed = spec.ring == RingStyle.DASHED || brush.style.dashed
        val stroke = if (dashed) {
            // A whole number of dashes, so that the ring has no odd one where it closes.
            val piece = around / 14f
            Stroke(brush.colour(), brush.width, dash = piece * 0.6f, gap = piece * 0.4f, phase = brush.phase(), round = true)
        } else {
            Stroke(brush.colour(), brush.width, round = true)
        }
        brush.add(ShapeNode(outline, stroke = stroke, shadow = brush.shade()))
        if (spec.ring == RingStyle.DOUBLE) {
            brush.add(
                ShapeNode(
                    Shape.Oval(box.scaled(0.72f)),
                    stroke = Stroke(brush.colour(strength = 0.85f), brush.width * 0.55f),
                ),
            )
        }
        if (brush.loop == TacticLoop.FLOW && !dashed) {
            brush.add(
                ShapeNode(
                    Shape.Arc(box, (brush.state.clock * 200f) % 360f, 70f),
                    stroke = Stroke(brush.colour(Colors.WHITE, 0.9f), brush.width * 0.7f, round = true),
                ),
            )
        }
        if (brush.loop == TacticLoop.PULSE) {
            brush.add(
                ShapeNode(
                    Shape.Oval(box.scaled(1f + 0.6f * brush.beat)),
                    stroke = Stroke(brush.colour(strength = 1f - brush.beat), brush.width * (1f - 0.5f * brush.beat)),
                ),
            )
        }
        spec.directionDegrees?.let { degrees ->
            val angle = degrees * PI.toFloat() / 180f
            fun on(turn: Float, out: Float) = Dot(
                centre.x + cos(angle + turn) * (w / 2) * out,
                centre.y + sin(angle + turn) * (h / 2) * out,
            )
            brush.add(
                ShapeNode(
                    Shape.Poly(flat(listOf(on(0f, 1.62f), on(0.26f, 1.2f), on(-0.26f, 1.2f)))),
                    fill = Fill.Solid(brush.colour()),
                    shadow = brush.shade(),
                ),
            )
        }
    }

    private fun arrow(brush: Brush, from: Dot, to: Dot) {
        val spec = brush.spec
        val path = TacticGeometry.arc(from, to, spec.bendPercent)
        val total = TacticGeometry.length(path)
        if (total < 1f) return
        val visible = TacticGeometry.between(path, 0f, total * brush.state.drawn)
        if (visible.size < 2) return
        val shown = TacticGeometry.length(visible)
        val width = brush.width
        val headLength = minOf(maxOf(width * 3.4f, 24f) * spec.headPercent / 100f, total * 0.55f)
        fun cut(end: ArrowHead): Float = when (end) {
            ArrowHead.TRIANGLE -> headLength * 0.72f
            ArrowHead.DOT -> headLength * 0.3f
            ArrowHead.CHEVRON -> width * 0.6f
            ArrowHead.BAR, ArrowHead.NONE -> 0f
        }
        val first = cut(spec.tail)
        val last = shown - cut(spec.head)
        val shaft = TacticGeometry.between(visible, first, last)
        val offsets = if (spec.twin) listOf(-width * 0.85f, width * 0.85f) else listOf(0f)
        val thickness = if (spec.twin) width * 0.55f else width
        if (shaft.size >= 2) {
            for (offset in offsets) {
                val side = if (offset == 0f) shaft else shaft.mapIndexed { i, p -> p + normal(shaft, i) * offset }
                if (brush.style.dashed) {
                    brush.add(
                        ShapeNode(
                            Shape.Line(flat(side)),
                            stroke = brush.stroke(brush.colour(), thickness),
                            shadow = brush.shade(),
                        ),
                    )
                } else {
                    brush.add(ShapeNode(ribbon(side, thickness, spec.taper), fill = paint(brush, from, to), shadow = brush.shade()))
                }
            }
            brush.runners(shaft)
        }
        end(brush, spec.head, visible.last(), TacticGeometry.headingAtEnd(visible), headLength, brush.style.color)
        val tailColour = if (brush.style.gradient) brush.style.color2 else brush.style.color
        end(brush, spec.tail, visible.first(), TacticGeometry.headingAtEnd(visible.asReversed()), headLength, tailColour)
    }

    private fun paint(brush: Brush, from: Dot, to: Dot): Fill =
        if (brush.style.gradient) {
            Fill.Linear(
                from.x, from.y, to.x, to.y,
                listOf(brush.colour(brush.style.color2, 0.55f), brush.colour()),
            )
        } else {
            Fill.Solid(brush.colour(strength = brush.breathing * 0.4f + 0.6f))
        }

    private fun normal(path: List<Dot>, index: Int): Dot {
        val before = path[maxOf(0, index - 1)]
        val after = path[minOf(path.lastIndex, index + 1)]
        return (after - before).unit().right()
    }

    /** The outline of a thick line, so that it can carry a gradient and grow towards its tip. */
    private fun ribbon(path: List<Dot>, width: Float, taper: Boolean): Shape {
        val total = TacticGeometry.length(path).coerceAtLeast(1f)
        var walked = 0f
        val left = ArrayList<Dot>(path.size)
        val right = ArrayList<Dot>(path.size)
        path.forEachIndexed { i, p ->
            if (i > 0) walked += (p - path[i - 1]).length
            val half = width / 2 * if (taper) 0.18f + 1.12f * (walked / total) else 1f
            val side = normal(path, i) * half
            left.add(p + side)
            right.add(p - side)
        }
        right.reverse()
        return Shape.Poly(flat(left + right))
    }

    private fun end(brush: Brush, kind: ArrowHead, tip: Dot, heading: Dot, length: Float, argb: Int) {
        if (kind == ArrowHead.NONE) return
        val side = heading.right()
        val base = tip - heading * length
        val half = length * 0.56f + if (brush.spec.twin) brush.width * 0.7f else 0f
        val colour = brush.colour(argb)
        when (kind) {
            ArrowHead.TRIANGLE -> brush.add(
                ShapeNode(
                    Shape.Poly(flat(listOf(tip, base + side * half, base + heading * (length * 0.24f), base - side * half))),
                    fill = Fill.Solid(colour),
                    shadow = brush.shade(),
                ),
            )
            ArrowHead.CHEVRON -> {
                val back = tip - heading * (length * 0.72f)
                brush.add(
                    ShapeNode(
                        Shape.Line(flat(listOf(back + side * half, tip, back - side * half))),
                        stroke = Stroke(colour, brush.width * 1.1f, round = true),
                        shadow = brush.shade(),
                    ),
                )
            }
            ArrowHead.DOT -> brush.add(
                ShapeNode(
                    Shape.Oval(Box.centred(tip.x, tip.y, length * 0.8f)),
                    fill = Fill.Solid(colour),
                    shadow = brush.shade(),
                ),
            )
            ArrowHead.BAR -> brush.add(
                ShapeNode(
                    Shape.Line(flat(listOf(tip + side * (length * 0.8f), tip - side * (length * 0.8f)))),
                    stroke = Stroke(colour, brush.width * 1.25f, round = true),
                    shadow = brush.shade(),
                ),
            )
            ArrowHead.NONE -> Unit
        }
    }

    private fun line(brush: Brush, dots: List<Dot>) {
        val spec = brush.spec
        val curved = spec.smooth && dots.size >= 3
        val pieces = 16
        val path = if (curved) TacticGeometry.curveThrough(dots, pieces) else dots
        val total = TacticGeometry.length(path)
        val reach = total * brush.state.drawn
        val visible = TacticGeometry.between(path, 0f, reach)
        if (visible.size >= 2) {
            brush.add(ShapeNode(Shape.Line(flat(visible)), stroke = brush.stroke(brush.colour()), shadow = brush.shade()))
            brush.runners(visible)
        }
        if (!spec.dots) return
        val w = maxOf(brush.width * 6f, 36f)
        val h = w * spec.flattenPercent / 100f
        dots.forEachIndexed { i, dot ->
            val at = TacticGeometry.length(if (curved) path.take(i * pieces + 1) else path.take(i + 1))
            if (at > reach + 0.5f) return@forEachIndexed
            val box = Box.centred(dot.x, dot.y, w, h)
            brush.add(ShapeNode(Shape.Oval(box), fill = Fill.Solid(brush.colour(strength = 0.35f))))
            brush.add(
                ShapeNode(
                    Shape.Oval(box),
                    stroke = Stroke(brush.colour(), brush.width * 0.75f),
                    shadow = brush.shade(0.7f),
                ),
            )
            if (brush.loop == TacticLoop.PULSE) {
                brush.add(
                    ShapeNode(
                        Shape.Oval(box.scaled(1f + 0.7f * brush.beat)),
                        stroke = Stroke(brush.colour(strength = 1f - brush.beat), brush.width * 0.5f),
                    ),
                )
            }
        }
    }

    /** The corners of a zone, going round. */
    internal fun corners(spec: TacticSpec, dots: List<Dot>): List<Dot> {
        if (spec.zone == ZoneForm.POLYGON && dots.size >= 3) return dots
        val box = spread(dots)
        return if (spec.zone == ZoneForm.ELLIPSE) {
            List(64) { i ->
                val angle = (i / 64f) * 2 * PI.toFloat()
                Dot(box.cx + cos(angle) * box.w / 2, box.cy + sin(angle) * box.h / 2)
            }
        } else {
            listOf(Dot(box.x, box.y), Dot(box.right, box.y), Dot(box.right, box.bottom), Dot(box.x, box.bottom))
        }
    }

    internal fun spread(dots: List<Dot>): Box {
        val left = dots.minOf { it.x }
        val top = dots.minOf { it.y }
        return Box(left, top, dots.maxOf { it.x } - left, dots.maxOf { it.y } - top)
    }

    private fun zone(brush: Brush, dots: List<Dot>) {
        val spec = brush.spec
        val corners = corners(spec, dots)
        val box = spread(corners)
        val closed = when {
            spec.zone == ZoneForm.ELLIPSE -> Shape.Oval(box)
            spec.zone == ZoneForm.POLYGON && dots.size >= 3 -> Shape.Poly(flat(corners))
            else -> Shape.Rect(box, minOf(14f, minOf(box.w, box.h) / 4))
        }
        val strength = brush.style.fillPercent / 100f * brush.state.fill * (0.55f + 0.45f * brush.breathing)
        if (strength > 0f && spec.zone != ZoneForm.FRAME) {
            val fill = if (brush.style.gradient) {
                Fill.Linear(
                    box.cx, box.y, box.cx, box.bottom,
                    listOf(brush.colour(brush.style.color2, strength), brush.colour(strength = strength)),
                )
            } else {
                Fill.Solid(brush.colour(strength = strength))
            }
            brush.add(ShapeNode(closed, fill = fill))
        }
        if (spec.zone == ZoneForm.FRAME) {
            val arm = minOf(box.w, box.h) * 0.24f * brush.state.drawn
            val xs = listOf(box.x to 1f, box.right to -1f)
            val ys = listOf(box.y to 1f, box.bottom to -1f)
            for ((x, sx) in xs) {
                for ((y, sy) in ys) {
                    brush.add(
                        ShapeNode(
                            Shape.Line(listOf(x + arm * sx, y, x, y, x, y + arm * sy)),
                            stroke = Stroke(brush.colour(), brush.width, round = true),
                            shadow = brush.shade(),
                        ),
                    )
                }
            }
            return
        }
        val outline = corners + corners.first()
        if (brush.state.drawn < 1f) {
            val visible = TacticGeometry.between(outline, 0f, TacticGeometry.length(outline) * brush.state.drawn)
            if (visible.size >= 2) {
                brush.add(ShapeNode(Shape.Line(flat(visible)), stroke = brush.stroke(brush.colour()), shadow = brush.shade()))
            }
        } else {
            brush.add(ShapeNode(closed, stroke = brush.stroke(brush.colour()), shadow = brush.shade()))
            brush.runners(outline)
        }
    }

    /** Roughly how wide a line of Cairo is; the renderer shrinks anything that turns out wider. */
    private fun wide(text: String, size: Float): Float = text.length * size * 0.56f

    internal fun card(spec: TacticSpec, tip: Dot): CardLayout {
        val unit = spec.sizePermille / 110f
        val tall = 52f * unit
        val pointer = 20f * unit
        val number = spec.number.isNotBlank()
        val name = spec.text.isNotBlank()
        val badgeWidth = if (number) tall else 0f
        val nameWidth = if (name) (wide(spec.text, 30f * unit) + 30f * unit).coerceIn(70f * unit, 460f * unit) else 0f
        val total = badgeWidth + nameWidth
        val left = tip.x - total / 2
        val top = tip.y - pointer - tall
        // The number comes first in reading order: on the right of an Arabic name.
        val arabic = hasArabic(spec.text)
        val badge = if (number) Box(if (arabic) left + nameWidth else left, top, badgeWidth, tall) else null
        val chip = if (name) Box(if (arabic) left else left + badgeWidth, top, nameWidth, tall) else null
        val whole = if (total > 0f) {
            Box(left, top, total, tall + pointer)
        } else {
            Box(tip.x - 24f * unit, tip.y - 40f * unit, 48f * unit, 40f * unit)
        }
        return CardLayout(badge, chip, pointer, whole)
    }

    private fun tag(brush: Brush, tip: Dot) {
        val spec = brush.spec
        val unit = spec.sizePermille / 110f
        val card = card(spec, tip)
        val radius = 10f * unit
        val half = 14f * unit
        if (card.badge == null && card.name == null) {
            // Nothing written: a plain marker pointing down at the player.
            brush.add(
                ShapeNode(
                    Shape.Poly(listOf(tip.x, tip.y, tip.x - 24f * unit, tip.y - 40f * unit, tip.x + 24f * unit, tip.y - 40f * unit)),
                    fill = Fill.Solid(brush.colour()),
                    shadow = brush.shade(),
                ),
            )
            return
        }
        val shownLift = if (brush.loop == TacticLoop.PULSE) (1f - brush.breathing) * 8f * unit else 0f
        val lifted = ArrayList<Node>()
        lifted += ShapeNode(
            Shape.Poly(listOf(tip.x, tip.y, tip.x - half, tip.y - card.pointer - 1f, tip.x + half, tip.y - card.pointer - 1f)),
            fill = Fill.Solid(brush.colour()),
        )
        card.name?.let { chip ->
            lifted += ShapeNode(
                Shape.Rect(chip, radius),
                fill = Fill.Solid(brush.colour(Colors.INK, 0.86f)),
                stroke = Stroke(brush.colour(), maxOf(2f, brush.width * 0.4f)),
                shadow = brush.shade(0.6f),
            )
            lifted += TextNode(
                spec.text, chip.cx, chip.cy, 30f * unit, Fill.Solid(brush.colour(Colors.WHITE)),
                Anchor.CENTER, chip.w - 16f * unit, bold = true, font = FONT,
            )
        }
        card.badge?.let { badge ->
            lifted += ShapeNode(Shape.Rect(badge, radius), fill = Fill.Solid(brush.colour()), shadow = brush.shade(0.6f))
            lifted += TextNode(
                spec.number, badge.cx, badge.cy, 32f * unit,
                Fill.Solid(brush.colour(Colors.on(brush.style.color or Colors.BLACK))),
                Anchor.CENTER, badge.w - 8f * unit, bold = true, font = FONT,
            )
        }
        brush.add(if (shownLift == 0f) Group(lifted) else Group(lifted, dy = -shownLift))
    }

    internal fun labelBox(spec: TacticSpec, centre: Dot): Box {
        val unit = spec.sizePermille / 110f
        val size = 40f * unit
        val width = (wide(spec.text, size) + 40f * unit).coerceIn(80f * unit, 1600f)
        return Box.centred(centre.x, centre.y, width, size * 1.75f)
    }

    private fun label(brush: Brush, centre: Dot) {
        val spec = brush.spec
        val unit = spec.sizePermille / 110f
        val box = labelBox(spec, centre)
        brush.add(
            ShapeNode(
                Shape.Rect(box, 12f * unit),
                fill = Fill.Solid(brush.colour(Colors.INK, 0.82f)),
                stroke = Stroke(brush.colour(), maxOf(2f, brush.width * 0.55f)),
                shadow = brush.shade(0.6f),
            ),
        )
        brush.add(
            TextNode(
                spec.text, box.cx, box.cy, 40f * unit, Fill.Solid(brush.colour(Colors.WHITE)),
                Anchor.CENTER, box.w - 20f * unit, bold = true, font = FONT,
            ),
        )
    }

    private fun spotlight(brush: Brush, feet: Dot) {
        val spec = brush.spec
        val size = spec.sizePermille.toFloat()
        val beam = brush.style.glowPercent / 100f * 0.55f * brush.state.fill * (0.7f + 0.3f * brush.breathing)
        if (beam > 0f) {
            brush.add(
                ShapeNode(
                    Shape.Poly(
                        listOf(
                            feet.x - size * 0.16f, 0f, feet.x + size * 0.16f, 0f,
                            feet.x + size * 0.58f, feet.y, feet.x - size * 0.58f, feet.y,
                        ),
                    ),
                    fill = Fill.Linear(
                        feet.x, 0f, feet.x, feet.y,
                        listOf(brush.colour(strength = beam * 0.15f), brush.colour(strength = beam)),
                    ),
                ),
            )
        }
        val box = Box.centred(feet.x, feet.y, size * 1.16f, size * 1.16f * spec.flattenPercent / 100f)
        brush.add(ShapeNode(Shape.Oval(box), fill = Fill.Solid(brush.colour(strength = brush.style.fillPercent / 100f))))
        val drawn = brush.state.drawn
        brush.add(
            ShapeNode(
                if (drawn < 1f) Shape.Arc(box, -90f, 360f * drawn) else Shape.Oval(box),
                stroke = Stroke(brush.colour(), brush.width, round = true),
                shadow = brush.shade(),
            ),
        )
    }
}
