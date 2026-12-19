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
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt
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
    /** How far below its place it still is while sliding in or out, in design units. */
    val lift: Float = 0f,
    /** Part of its words written so far. */
    val typed: Float = 1f,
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
    private const val SLIDE_DISTANCE = 70f
    private const val BOUNCE_HEIGHT = 18f
    private const val SPIN_DEGREES_PER_SECOND = 90f

    /** Half the width his legs take, as a part of half a ring's width. */
    private const val LEGS = 0.42f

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
        var lift = 0f
        var typed = 1f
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
                TacticEnter.SLIDE -> {
                    alpha = ramp(p, 0f, 0.5f)
                    lift = (1f - eased) * SLIDE_DISTANCE
                }
                TacticEnter.POP -> {
                    scale = if (p < 0.6f) 1.22f * ramp(p, 0f, 0.6f) else 1.22f - 0.22f * ramp(p, 0.6f, 1f)
                    alpha = ramp(p, 0f, 0.2f)
                }
                TacticEnter.TYPE -> {
                    typed = eased
                    drawn = eased
                    alpha = ramp(p, 0f, 0.15f)
                }
                TacticEnter.NONE -> Unit
            }
        }
        val exitUs = minOf(motion.exitUs, room)
        val left = durationUs - localUs
        if (motion.exit != TacticExit.NONE && exitUs > 0 && left < exitUs) {
            val q = left / exitUs.toFloat()
            when (motion.exit) {
                TacticExit.FADE -> alpha *= q
                TacticExit.SCALE -> {
                    alpha *= q
                    scale *= 0.4f + 0.6f * q
                }
                TacticExit.SLIDE -> {
                    alpha *= q
                    lift += (1f - q) * SLIDE_DISTANCE
                }
                TacticExit.DRAW -> {
                    drawn = minOf(drawn, q)
                    fill = minOf(fill, q)
                    typed = minOf(typed, q)
                }
                TacticExit.NONE -> Unit
            }
        }
        return TacticState(alpha, scale, drawn, fill, clock, lift, typed)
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

    /** The middle of an element's points. */
    private fun middleOf(dots: List<Dot>): Dot =
        Dot(dots.sumOf { it.x.toDouble() }.toFloat() / dots.size, dots.sumOf { it.y.toDouble() }.toFloat() / dots.size)

    /**
     * The way a keyed element has come so far, as a dashed line from its first key to where it is
     * now, and a ring where its run starts and a dot where it ends.
     */
    private fun runPath(brush: Brush, localUs: Long, now: List<Dot>, w: Float, h: Float): List<Node> {
        val spec = brush.spec
        val out = ArrayList<Node>()
        val places = spec.keys.map { middleOf(TacticGeometry.dots(it.points, w, h)) }
        val size = maxOf(brush.width * 2.2f, 14f)
        if (spec.trail) {
            val passed = spec.keys.indices.filter { spec.keys[it].atUs <= localUs }.map { places[it] } + middleOf(now)
            if (passed.size >= 2) {
                out += ShapeNode(
                    Shape.Line(flat(passed)),
                    stroke = Stroke(brush.colour(strength = 0.7f), maxOf(brush.width * 0.6f, 4f), dash = size, gap = size * 0.8f, round = true),
                )
            }
        }
        if (spec.ends) {
            val start = places.first()
            val end = places.last()
            out += ShapeNode(Shape.Oval(Box.centred(start.x, start.y, size * 2f, size * 2f)), stroke = Stroke(brush.colour(), maxOf(brush.width * 0.5f, 3f)))
            out += ShapeNode(Shape.Oval(Box.centred(end.x, end.y, size * 1.6f, size * 1.6f)), fill = Fill.Solid(brush.colour()))
        }
        return out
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
            TacticKind.MARKER -> marker(brush, dots[0])
            TacticKind.CONE -> cone(brush, dots[0], dots[1])
            TacticKind.MEASURE -> measure(brush, dots[0], dots[1], w)
            TacticKind.ANGLE -> angle(brush, dots[0], dots[1], dots[2])
            TacticKind.GRID -> grid(brush, dots[0], dots[1])
            TacticKind.FREEHAND -> freehand(brush, dots)
            TacticKind.CALLOUT -> callout(brush, dots[0], dots[1])
        }
        if ((spec.trail || spec.ends) && spec.keys.size >= 2) {
            brush.nodes.addAll(0, runPath(brush, shot.localUs, dots, w, h))
        }
        val nodes: List<Node> = if (spec.outline) outlined(brush.nodes) else brush.nodes
        val loop = spec.motion.loop
        val blink = if (loop == TacticLoop.BLINK) 0.15f + 0.85f * brush.breathing else 1f
        val bounce = if (loop == TacticLoop.BOUNCE) -abs(sin(state.clock * PI.toFloat() / PULSE_SECONDS)) * BOUNCE_HEIGHT else 0f
        // A ring spins by its own marks, since a turned ring lying on the grass would stand up.
        val spin = if (loop == TacticLoop.SPIN && spec.kind != TacticKind.CIRCLE) {
            (state.clock * SPIN_DEGREES_PER_SECOND) % 360f
        } else {
            0f
        }
        val turn = spec.rotationDegrees + spin
        val dy = state.lift + bounce
        if (state.scale == 1f && turn == 0f && dy == 0f && blink == 1f) return nodes
        val (cx, cy) = middle(spec, dots)
        return listOf(
            Group(
                nodes, dy = dy, scaleX = state.scale, scaleY = state.scale, rotate = turn,
                pivotX = cx, pivotY = cy, alpha = blink,
            ),
        )
    }

    /** What an element turns and grows around. */
    private fun middle(spec: TacticSpec, dots: List<Dot>): Pair<Float, Float> = when (spec.kind) {
        // A cone turns around the player, a callout around its words.
        TacticKind.CONE -> dots[0].x to dots[0].y
        TacticKind.CALLOUT -> dots[1].x to dots[1].y
        TacticKind.ANGLE -> dots[1].x to dots[1].y
        else -> dots.sumOf { it.x.toDouble() }.toFloat() / dots.size to dots.sumOf { it.y.toDouble() }.toFloat() / dots.size
    }

    /** A dark, wider copy under every line, so that a bright picture cannot swallow it. */
    private fun outlined(nodes: List<Node>): List<Node> = nodes.flatMap { node ->
        val stroke = (node as? ShapeNode)?.stroke
        if (stroke == null || node.fill != null) {
            listOf(node)
        } else {
            val edge = Stroke(
                Colors.alpha(Colors.BLACK, 0.6f * ((stroke.argb ushr 24) / 255f)),
                stroke.width + 5f, stroke.dash, stroke.gap, stroke.phase, stroke.round,
            )
            listOf(ShapeNode(node.shape, stroke = edge), node.copy(shadow = null))
        }
    }

    /** What every drawing function needs: the settings, the moment and somewhere to put shapes. */
    private class Brush(val spec: TacticSpec, val state: TacticState) {
        val style = spec.style
        val nodes = ArrayList<Node>()
        val loop = spec.motion.loop
        val width = style.widthPermille.toFloat()

        /** 0 to 1 and over again while pulsing. */
        val beat = (state.clock / PULSE_SECONDS) % 1f
        /** 1 to 0 and back once a beat, whatever the loop. */
        val wave = 0.5f + 0.5f * cos(beat * 2 * PI.toFloat())
        val breathing = when (loop) {
            TacticLoop.PULSE -> wave
            TacticLoop.BLINK -> if (wave > 0.35f) 1f else wave / 0.35f
            else -> 1f
        }
        val alpha = state.alpha * style.opacityPercent / 100f

        fun colour(argb: Int = style.color, strength: Float = 1f): Int =
            Colors.alpha(argb or Colors.BLACK, alpha * strength)

        /** A halo of the element's colour, or without it a dark edge that lifts it off the grass. */
        fun shade(strength: Float = 1f): Shadow =
            if (loop == TacticLoop.GLOW) {
                val glow = maxOf(style.glowPercent, 40) / 100f * (0.25f + 0.95f * wave)
                Shadow(colour(style.color, (glow * strength).coerceAtMost(1f)), blur = 14f + width * 3.2f * (0.6f + wave))
            } else if (style.glowPercent > 0) {
                Shadow(colour(style.color, style.glowPercent / 100f * strength), blur = 10f + width * 2.2f)
            } else {
                Shadow(colour(Colors.BLACK, 0.4f * strength), blur = 8f, dy = 3f)
            }

        /** Dashes march towards the end of the line while the element flows. */
        fun phase(speed: Float = 90f): Float =
            if (loop == TacticLoop.FLOW || loop == TacticLoop.SPIN) -state.clock * speed else 0f

        /** Words as far as they have been written, in the size the element asks for. */
        fun words(text: String): String =
            if (state.typed >= 1f) text else text.take(ceil(text.length * state.typed).toInt())

        val textScale = spec.textPercent / 100f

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
        if (spec.ring == RingStyle.SPOTLIGHT) spotlight(brush, centre, box, light = if (spec.keys.isNotEmpty()) 0.6f else 1f)
        // A ring that follows a player lies on the grass around his feet: its far side passes
        // behind his legs, so it is left out there, and nothing is laid over his boots.
        val underFeet = spec.keys.isNotEmpty()
        fun around(of: Box, scale: Float, part: Float = 1f): Shape {
            val gap = if (underFeet) legGap(scale) else 0f
            return if (gap == 0f && part >= 1f) Shape.Oval(of) else Shape.Arc(of, -90f + gap, (360f - 2 * gap) * part)
        }
        val inside = if (underFeet) 0f else brush.style.fillPercent / 100f * brush.state.fill
        if (inside > 0f) {
            brush.add(ShapeNode(Shape.Oval(box), fill = Fill.Solid(brush.colour(strength = inside))))
        }
        val drawn = brush.state.drawn
        val outline = around(box, 1f, drawn)
        val around = perimeter(w, h)
        val dashed = spec.ring == RingStyle.DASHED || brush.style.dashed || brush.loop == TacticLoop.SPIN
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
                    around(box.scaled(0.72f), 0.72f),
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
                    around(box.scaled(1f + 0.6f * brush.beat), 1f + 0.6f * brush.beat),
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

    /**
     * Degrees left out on each side of the far point of a ring [scale] times the usual size, where
     * the player's legs stand in front of it.
     */
    private fun legGap(scale: Float): Float =
        (asin((LEGS / scale).coerceAtMost(1f)) * 180f / PI.toFloat())

    /**
     * A light on the player: a beam from above that widens down to his feet, and a bright pool
     * on the grass that fades at its edge, breathing while the element stays.
     */
    private fun spotlight(brush: Brush, centre: Dot, box: Box, light: Float = 1f) {
        val shown = brush.state.fill * light
        if (shown <= 0f) return
        val breath = 0.8f + 0.2f * brush.wave
        val w = box.w
        val top = centre.y - w * 2.1f
        val beam = listOf(
            Dot(centre.x - w * 0.16f, top), Dot(centre.x + w * 0.16f, top),
            Dot(centre.x + w * 0.5f, centre.y), Dot(centre.x - w * 0.5f, centre.y),
        )
        brush.add(
            ShapeNode(
                Shape.Poly(flat(beam)),
                fill = Fill.Linear(
                    centre.x, top, centre.x, centre.y,
                    listOf(brush.colour(strength = 0f), brush.colour(strength = 0.42f * shown * breath)),
                ),
            ),
        )
        // The pool: ovals one inside another, brighter towards the middle.
        for (step in 0 until 4) {
            val part = 1.25f - step * 0.22f
            brush.add(
                ShapeNode(
                    Shape.Oval(box.scaled(part)),
                    fill = Fill.Solid(brush.colour(strength = (0.16f + 0.06f * step) * shown * breath)),
                ),
            )
        }
    }

    private fun arrow(brush: Brush, from: Dot, to: Dot) {
        val spec = brush.spec
        val path = wavy(TacticGeometry.arc(from, to, spec.bendPercent, pieces = 120), spec.path, brush.width)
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
        val look = if (spec.path == ArrowPath.STRAIGHT) 6f else headLength * 1.6f
        end(brush, spec.head, visible.last(), TacticGeometry.headingAtEnd(visible, look), headLength, brush.style.color)
        val tailColour = if (brush.style.gradient) brush.style.color2 else brush.style.color
        end(brush, spec.tail, visible.first(), TacticGeometry.headingAtEnd(visible.asReversed(), look), headLength, tailColour)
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
            if (spec.lineHead) {
                val tip = visible.last()
                val heading = (tip - visible[visible.size - 2]).unit()
                val headLength = minOf(maxOf(brush.width * 3.4f, 24f) * spec.headPercent / 100f, total * 0.3f)
                val kind = if (spec.head == ArrowHead.NONE) ArrowHead.TRIANGLE else spec.head
                end(brush, kind, tip, heading, headLength, brush.style.color)
            }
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
            if (spec.text.isNotBlank()) zoneWords(brush, box)
        }
    }

    /** A zone's own words, such as +1 for an overload, on a dark tab in its middle. */
    private fun zoneWords(brush: Brush, box: Box) {
        val text = brush.spec.text
        val unit = brush.spec.sizePermille / 110f
        val size = 32f * unit * brush.textScale
        val tab = Box.centred(box.cx, box.cy, wide(text, size) + 26f * unit, size * 1.5f)
        brush.add(ShapeNode(Shape.Rect(tab, 8f * unit), fill = Fill.Solid(brush.colour(Colors.INK, 0.75f))))
        brush.add(
            TextNode(
                brush.words(text), tab.cx, tab.cy, size, Fill.Solid(brush.colour()), Anchor.CENTER,
                tab.w, bold = true, font = FONT,
            ),
        )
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
                brush.words(spec.text), chip.cx, chip.cy, 30f * unit * brush.textScale, Fill.Solid(brush.colour(Colors.WHITE)),
                Anchor.CENTER, chip.w - 16f * unit, bold = true, font = FONT,
            )
        }
        card.badge?.let { badge ->
            lifted += ShapeNode(Shape.Rect(badge, radius), fill = Fill.Solid(brush.colour()), shadow = brush.shade(0.6f))
            lifted += TextNode(
                brush.words(spec.number), badge.cx, badge.cy, 32f * unit * brush.textScale,
                Fill.Solid(brush.colour(Colors.on(brush.style.color or Colors.BLACK))),
                Anchor.CENTER, badge.w - 8f * unit, bold = true, font = FONT,
            )
        }
        brush.add(if (shownLift == 0f) Group(lifted) else Group(lifted, dy = -shownLift))
    }

    internal fun labelBox(spec: TacticSpec, centre: Dot): Box {
        val unit = spec.sizePermille / 110f
        val size = 40f * unit * spec.textPercent / 100f
        val width = (wide(spec.text, size) + 40f * unit).coerceIn(80f * unit, 1600f)
        return Box.centred(centre.x, centre.y, width, size * 1.75f)
    }

    private fun label(brush: Brush, centre: Dot) {
        val spec = brush.spec
        val box = labelBox(spec, centre)
        words(brush, box, spec.text, spec.look)
    }

    /** Words in [box], set in one of the looks a label can have. */
    private fun words(brush: Brush, box: Box, text: String, look: LabelLook) {
        val spec = brush.spec
        val unit = spec.sizePermille / 110f
        val size = 40f * unit * brush.textScale
        val edge = maxOf(2f, brush.width * 0.55f)
        val shown = brush.words(text)
        when (look) {
            LabelLook.BOX -> brush.add(
                ShapeNode(
                    Shape.Rect(box, 12f * unit),
                    fill = Fill.Solid(brush.colour(Colors.INK, 0.82f)),
                    stroke = Stroke(brush.colour(), edge),
                    shadow = brush.shade(0.6f),
                ),
            )
            LabelLook.BANNER -> {
                brush.add(
                    ShapeNode(
                        Shape.Rect(box, 4f * unit),
                        fill = Fill.Linear(
                            box.x, box.cy, box.right, box.cy,
                            listOf(brush.colour(), brush.colour(brush.style.color2, 0.9f)),
                        ),
                        shadow = brush.shade(0.6f),
                    ),
                )
                brush.add(
                    ShapeNode(
                        Shape.Rect(Box(box.x, box.bottom - 6f * unit, box.w * brush.state.drawn, 6f * unit)),
                        fill = Fill.Solid(brush.colour(Colors.WHITE, 0.9f)),
                    ),
                )
            }
            LabelLook.BUBBLE -> {
                val tail = 26f * unit
                brush.add(
                    ShapeNode(
                        Shape.Rect(box, box.h / 2),
                        fill = Fill.Solid(brush.colour(Colors.WHITE, 0.95f)),
                        stroke = Stroke(brush.colour(), edge),
                        shadow = brush.shade(0.6f),
                    ),
                )
                brush.add(
                    ShapeNode(
                        Shape.Poly(
                            listOf(
                                box.x + box.w * 0.22f, box.bottom - 2f, box.x + box.w * 0.22f + tail, box.bottom - 2f,
                                box.x + box.w * 0.16f, box.bottom + tail,
                            ),
                        ),
                        fill = Fill.Solid(brush.colour(Colors.WHITE, 0.95f)),
                    ),
                )
            }
            LabelLook.PLAIN, LabelLook.OUTLINE -> Unit
        }
        val ink = when (look) {
            LabelLook.BUBBLE -> brush.colour(Colors.INK)
            LabelLook.BANNER -> brush.colour(Colors.on(brush.style.color or Colors.BLACK))
            LabelLook.PLAIN -> brush.colour()
            else -> brush.colour(Colors.WHITE)
        }
        val outline = when (look) {
            LabelLook.OUTLINE -> Stroke(brush.colour(), maxOf(3f, size * 0.09f), round = true)
            LabelLook.PLAIN -> Stroke(brush.colour(Colors.BLACK, 0.7f), maxOf(2f, size * 0.06f), round = true)
            else -> null
        }
        brush.add(
            TextNode(
                shown, box.cx, box.cy, size, Fill.Solid(ink), Anchor.CENTER, box.w - 20f * unit,
                bold = true, font = FONT, stroke = outline,
                shadow = if (look == LabelLook.PLAIN || look == LabelLook.OUTLINE) brush.shade(0.8f) else null,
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

    // region the kinds added for the analysis studio

    /**
     * The same way with a wave or a zigzag laid over it, as for a dribble. The ends stay on the
     * straight way so that the head points where the arrow goes.
     */
    internal fun wavy(path: List<Dot>, form: ArrowPath, width: Float): List<Dot> {
        if (form == ArrowPath.STRAIGHT || path.size < 2) return path
        val total = TacticGeometry.length(path)
        if (total < 1f) return path
        if (path.size < 60) {
            // A straight way comes as its two ends; the wave needs places in between.
            val pieces = 120
            val even = (0..pieces).map { i ->
                if (i == 0) path.first() else TacticGeometry.between(path, 0f, total * i / pieces).lastOrNull() ?: path.last()
            }
            return wavy(even, form, width)
        }
        val amplitude = maxOf(16f, width * 2.4f)
        val waves = maxOf(2f, total / maxOf(60f, width * 7f))
        var walked = 0f
        return path.mapIndexed { i, p ->
            if (i > 0) walked += (p - path[i - 1]).length
            val along = walked / total
            // Calm at the very start and before the head.
            val calm = ramp(along, 0f, 0.06f) * (1f - ramp(along, 0.8f, 0.9f))
            val phase = along * waves
            val swing = when (form) {
                ArrowPath.WAVE -> sin(phase * 2 * PI.toFloat())
                ArrowPath.ZIGZAG -> {
                    val f = phase - kotlin.math.floor(phase)
                    if (f < 0.5f) 4f * f - 1f else 3f - 4f * f
                }
                ArrowPath.STRAIGHT -> 0f
            }
            p + normal(path, i) * (swing * amplitude * calm)
        }
    }

    internal fun markerBox(spec: TacticSpec, centre: Dot): Box {
        val size = spec.sizePermille * 0.6f
        return Box.centred(centre.x, centre.y, size, size)
    }

    private fun marker(brush: Brush, centre: Dot) {
        val spec = brush.spec
        val box = markerBox(spec, centre)
        val r = box.w / 2
        val line = maxOf(brush.width * 1.4f, r * 0.2f)
        val drawn = brush.state.drawn
        fun disc(fill: Int, edge: Int = brush.colour()) {
            brush.add(ShapeNode(Shape.Oval(box), fill = Fill.Solid(fill), shadow = brush.shade()))
            brush.add(
                ShapeNode(
                    if (drawn < 1f) Shape.Arc(box, -90f, 360f * drawn) else Shape.Oval(box),
                    stroke = Stroke(edge, maxOf(2f, brush.width * 0.5f)),
                ),
            )
        }
        fun sign(text: String, ink: Int) = brush.add(
            TextNode(
                text, centre.x, centre.y, r * 1.25f * brush.textScale, Fill.Solid(ink), Anchor.CENTER, box.w * 1.4f,
                bold = true, font = FONT,
            ),
        )
        when (spec.glyph) {
            MarkerGlyph.CROSS -> {
                val a = r * 0.8f
                val first = TacticGeometry.between(listOf(Dot(centre.x - a, centre.y - a), Dot(centre.x + a, centre.y + a)), 0f, a * 2.83f * minOf(1f, drawn * 2f))
                val second = TacticGeometry.between(listOf(Dot(centre.x + a, centre.y - a), Dot(centre.x - a, centre.y + a)), 0f, a * 2.83f * ramp(drawn, 0.5f, 1f))
                for (stroke in listOf(first, second)) {
                    if (stroke.size >= 2) {
                        brush.add(ShapeNode(Shape.Line(flat(stroke)), stroke = Stroke(brush.colour(), line, round = true), shadow = brush.shade()))
                    }
                }
            }
            MarkerGlyph.CHECK -> {
                val path = listOf(
                    Dot(centre.x - r * 0.75f, centre.y + r * 0.02f),
                    Dot(centre.x - r * 0.2f, centre.y + r * 0.6f),
                    Dot(centre.x + r * 0.85f, centre.y - r * 0.65f),
                )
                val shown = TacticGeometry.between(path, 0f, TacticGeometry.length(path) * drawn)
                if (shown.size >= 2) {
                    brush.add(ShapeNode(Shape.Line(flat(shown)), stroke = Stroke(brush.colour(), line, round = true), shadow = brush.shade()))
                }
            }
            MarkerGlyph.QUESTION -> {
                disc(brush.colour())
                sign("?", brush.colour(Colors.on(brush.style.color or Colors.BLACK)))
            }
            MarkerGlyph.EXCLAIM -> {
                disc(brush.colour())
                sign("!", brush.colour(Colors.on(brush.style.color or Colors.BLACK)))
            }
            MarkerGlyph.STEP -> {
                // A player on a board: a disc in the team's colour with a light edge, the number on it
                // and, when given, the name under it.
                disc(brush.colour(), brush.colour(Colors.WHITE, 0.9f))
                sign(spec.number.ifBlank { "1" }, brush.colour(Colors.on(brush.style.color or Colors.BLACK)))
                if (spec.text.isNotBlank()) {
                    brush.add(
                        TextNode(
                            brush.words(spec.text), centre.x, centre.y + r * 1.75f, r * 0.78f * brush.textScale,
                            Fill.Solid(brush.colour(Colors.WHITE)), Anchor.CENTER, box.w * 4f, bold = true, font = FONT,
                            stroke = Stroke(brush.colour(Colors.INK, 0.85f), maxOf(2f, r * 0.12f)),
                        ),
                    )
                }
            }
            MarkerGlyph.STAR -> {
                val corners = List(10) { i ->
                    val angle = -PI.toFloat() / 2 + i * PI.toFloat() / 5
                    val reach = if (i % 2 == 0) r else r * 0.42f
                    Dot(centre.x + cos(angle) * reach, centre.y + sin(angle) * reach)
                }
                brush.add(ShapeNode(Shape.Poly(flat(corners)), fill = Fill.Solid(brush.colour()), shadow = brush.shade()))
            }
            MarkerGlyph.BALL -> {
                disc(brush.colour(Colors.WHITE), brush.colour(Colors.BLACK, 0.8f))
                val patch = List(5) { i ->
                    val angle = -PI.toFloat() / 2 + i * 2 * PI.toFloat() / 5
                    Dot(centre.x + cos(angle) * r * 0.36f, centre.y + sin(angle) * r * 0.36f)
                }
                brush.add(ShapeNode(Shape.Poly(flat(patch)), fill = Fill.Solid(brush.colour(Colors.BLACK, 0.85f))))
                for (corner in patch) {
                    val out = centre + (corner - centre) * 2.6f
                    brush.add(
                        ShapeNode(
                            Shape.Line(flat(listOf(corner, centre + (out - centre) * 0.95f))),
                            stroke = Stroke(brush.colour(Colors.BLACK, 0.7f), maxOf(1.5f, r * 0.06f)),
                        ),
                    )
                }
            }
            MarkerGlyph.WARNING -> {
                val top = Dot(centre.x, centre.y - r)
                val corners = listOf(top, Dot(centre.x + r * 0.95f, centre.y + r * 0.72f), Dot(centre.x - r * 0.95f, centre.y + r * 0.72f))
                brush.add(ShapeNode(Shape.Poly(flat(corners)), fill = Fill.Solid(brush.colour()), shadow = brush.shade()))
                brush.add(
                    TextNode(
                        "!", centre.x, centre.y + r * 0.18f, r * 1.1f * brush.textScale,
                        Fill.Solid(brush.colour(Colors.on(brush.style.color or Colors.BLACK))), Anchor.CENTER, box.w,
                        bold = true, font = FONT,
                    ),
                )
            }
        }
    }

    /** The corners of a cone: the player, then round its far edge. */
    internal fun coneCorners(spec: TacticSpec, apex: Dot, tip: Dot, reachPart: Float = 1f): List<Dot> {
        val along = tip - apex
        val reach = along.length * reachPart
        val heading = atan2(along.y, along.x)
        val half = spec.spreadDegrees * PI.toFloat() / 360f
        val edge = List(17) { i ->
            val angle = heading - half + 2 * half * i / 16f
            Dot(apex.x + cos(angle) * reach, apex.y + sin(angle) * reach)
        }
        return listOf(apex) + edge
    }

    private fun cone(brush: Brush, apex: Dot, tip: Dot) {
        if ((tip - apex).length < 1f) return
        val corners = coneCorners(brush.spec, apex, tip, brush.state.drawn.coerceAtLeast(0.02f))
        val strength = brush.style.fillPercent / 100f * brush.state.fill * (0.55f + 0.45f * brush.breathing)
        if (strength > 0f) {
            brush.add(
                ShapeNode(
                    Shape.Poly(flat(corners)),
                    fill = Fill.Linear(
                        apex.x, apex.y, tip.x, tip.y,
                        listOf(brush.colour(strength = minOf(1f, strength * 2.2f)), brush.colour(strength = strength * 0.25f)),
                    ),
                ),
            )
        }
        val edges = listOf(corners[1], apex, corners.last())
        brush.add(ShapeNode(Shape.Line(flat(edges)), stroke = brush.stroke(brush.colour()), shadow = brush.shade()))
        brush.add(
            ShapeNode(
                Shape.Line(flat(corners.drop(1))),
                stroke = Stroke(brush.colour(strength = 0.5f), brush.width * 0.5f, round = true),
            ),
        )
        brush.add(ShapeNode(Shape.Oval(Box.centred(apex.x, apex.y, brush.width * 2.4f)), fill = Fill.Solid(brush.colour())))
    }

    /**
     * The distance between [a] and [b] in metres, when the width of the frame ([frameWidth]
     * design units) covers [TacticSpec.scaleMetres]. Only a guide: a picture is not a map.
     */
    fun metres(spec: TacticSpec, a: Dot, b: Dot, frameWidth: Float): Float =
        (b - a).length / frameWidth.coerceAtLeast(1f) * spec.scaleMetres

    /**
     * The speed of a run of [metres] over [spanTenths] tenths of a second, in km/h, put where ~
     * stands in [text]. Only a guide, like the distance it comes from.
     */
    internal fun speedIn(text: String, metres: Float, spanTenths: Int): String {
        if (!text.contains('~')) return text
        val shown = if (spanTenths <= 0) "?" else (metres / (spanTenths / 10f) * 3.6f).roundToInt().toString()
        return text.replace("~", shown)
    }

    /** The words a measure shows: its own, with # standing for the number, or the number alone. */
    internal fun measured(template: String, value: String): String =
        if (template.contains('#')) template.replace("#", value) else template.ifBlank { value }

    private fun measure(brush: Brush, a: Dot, b: Dot, frameWidth: Float) {
        val along = b - a
        if (along.length < 1f) return
        val shown = TacticGeometry.between(listOf(a, b), 0f, along.length * brush.state.drawn)
        if (shown.size < 2) return
        val side = along.unit().right()
        val tick = maxOf(18f, brush.width * 3f)
        brush.add(ShapeNode(Shape.Line(flat(shown)), stroke = brush.stroke(brush.colour()), shadow = brush.shade()))
        for (end in listOf(a, shown.last())) {
            brush.add(
                ShapeNode(
                    Shape.Line(flat(listOf(end + side * tick, end - side * tick))),
                    stroke = Stroke(brush.colour(), brush.width, round = true),
                    shadow = brush.shade(),
                ),
            )
        }
        if (brush.state.drawn < 1f) return
        val value = metres(brush.spec, a, b, frameWidth)
        val number = if (value < 10f) "%.1f".format(java.util.Locale.ROOT, value) else value.roundToInt().toString()
        val text = speedIn(measured(brush.spec.text, number), value, brush.spec.spanTenths)
        val middle = (a + b) * 0.5f
        val unit = brush.spec.sizePermille / 110f
        val size = 30f * unit * brush.textScale
        val box = Box.centred(middle.x, middle.y - tick - size * 0.6f, wide(text, size) + 24f * unit, size * 1.5f)
        brush.add(ShapeNode(Shape.Rect(box, 8f * unit), fill = Fill.Solid(brush.colour(Colors.INK, 0.8f))))
        brush.add(
            TextNode(
                brush.words(text), box.cx, box.cy, size, Fill.Solid(brush.colour(Colors.WHITE)), Anchor.CENTER,
                box.w, bold = true, font = FONT,
            ),
        )
    }

    /** The angle at [corner] between the ways to [a] and [b], from 0 to 180 degrees. */
    fun degrees(a: Dot, corner: Dot, b: Dot): Float {
        val first = atan2(a.y - corner.y, a.x - corner.x)
        val second = atan2(b.y - corner.y, b.x - corner.x)
        var between = abs(first - second) * 180f / PI.toFloat()
        if (between > 180f) between = 360f - between
        return between
    }

    private fun angle(brush: Brush, a: Dot, corner: Dot, b: Dot) {
        val arms = listOf(a, corner, b)
        val total = TacticGeometry.length(arms)
        val shown = TacticGeometry.between(arms, 0f, total * brush.state.drawn)
        if (shown.size >= 2) {
            brush.add(ShapeNode(Shape.Line(flat(shown)), stroke = brush.stroke(brush.colour()), shadow = brush.shade()))
        }
        if (brush.state.drawn < 1f) return
        val radius = minOf((a - corner).length, (b - corner).length, 140f) * 0.45f
        val first = atan2(a.y - corner.y, a.x - corner.x) * 180f / PI.toFloat()
        val second = atan2(b.y - corner.y, b.x - corner.x) * 180f / PI.toFloat()
        var sweep = second - first
        while (sweep > 180f) sweep -= 360f
        while (sweep < -180f) sweep += 360f
        val box = Box.centred(corner.x, corner.y, radius * 2, radius * 2)
        brush.add(
            ShapeNode(
                Shape.Arc(box, first, sweep),
                stroke = Stroke(brush.colour(strength = 0.9f), brush.width * 0.7f, round = true),
            ),
        )
        val middleAngle = (first + sweep / 2) * PI.toFloat() / 180f
        val value = degrees(a, corner, b).roundToInt().toString()
        val text = measured(brush.spec.text, value)
        val unit = brush.spec.sizePermille / 110f
        val size = 28f * unit * brush.textScale
        val at = Dot(corner.x + cos(middleAngle) * (radius + size * 1.3f), corner.y + sin(middleAngle) * (radius + size * 1.3f))
        val label = Box.centred(at.x, at.y, wide(text, size) + 20f * unit, size * 1.45f)
        brush.add(ShapeNode(Shape.Rect(label, 8f * unit), fill = Fill.Solid(brush.colour(Colors.INK, 0.8f))))
        brush.add(
            TextNode(
                brush.words(text), label.cx, label.cy, size, Fill.Solid(brush.colour(Colors.WHITE)), Anchor.CENTER,
                label.w, bold = true, font = FONT,
            ),
        )
    }

    private fun grid(brush: Brush, a: Dot, b: Dot) {
        val spec = brush.spec
        val box = spread(listOf(a, b))
        if (box.w < 1f || box.h < 1f) return
        val columns = spec.columns
        val rows = spec.rows
        val strength = brush.style.fillPercent / 100f * brush.state.fill * (0.55f + 0.45f * brush.breathing)
        if (strength > 0f) {
            for (c in 0 until columns) {
                for (r in 0 until rows) {
                    // Every other box is tinted, like the stripes mown into a pitch.
                    if ((c + r) % 2 != 0) continue
                    val cell = Box(box.x + box.w * c / columns, box.y + box.h * r / rows, box.w / columns, box.h / rows)
                    brush.add(ShapeNode(Shape.Rect(cell), fill = Fill.Solid(brush.colour(strength = strength))))
                }
            }
        }
        val drawn = brush.state.drawn
        for (c in 1 until columns) {
            val x = box.x + box.w * c / columns
            brush.add(
                ShapeNode(
                    Shape.Line(listOf(x, box.y, x, box.y + box.h * drawn)),
                    stroke = brush.stroke(brush.colour(strength = 0.9f), brush.width * 0.8f),
                    shadow = brush.shade(0.6f),
                ),
            )
        }
        for (r in 1 until rows) {
            val y = box.y + box.h * r / rows
            brush.add(
                ShapeNode(
                    Shape.Line(listOf(box.x, y, box.x + box.w * drawn, y)),
                    stroke = brush.stroke(brush.colour(strength = 0.9f), brush.width * 0.8f),
                    shadow = brush.shade(0.6f),
                ),
            )
        }
        val outline = listOf(Dot(box.x, box.y), Dot(box.right, box.y), Dot(box.right, box.bottom), Dot(box.x, box.bottom), Dot(box.x, box.y))
        val shown = TacticGeometry.between(outline, 0f, TacticGeometry.length(outline) * drawn)
        if (shown.size >= 2) {
            brush.add(ShapeNode(Shape.Line(flat(shown)), stroke = brush.stroke(brush.colour()), shadow = brush.shade()))
        }
    }

    /** A hand-drawn path, smoothed, with an optional head. */
    internal fun handPath(dots: List<Dot>): List<Dot> = if (dots.size >= 3) TacticGeometry.curveThrough(dots, 6) else dots

    private fun freehand(brush: Brush, dots: List<Dot>) {
        val spec = brush.spec
        val path = handPath(dots)
        val total = TacticGeometry.length(path)
        if (total < 1f) return
        val visible = TacticGeometry.between(path, 0f, total * brush.state.drawn)
        if (visible.size < 2) return
        val headLength = minOf(maxOf(brush.width * 3.4f, 24f) * spec.headPercent / 100f, total * 0.4f)
        val cut = if (spec.head == ArrowHead.TRIANGLE) headLength * 0.72f else 0f
        val body = TacticGeometry.between(visible, 0f, TacticGeometry.length(visible) - cut)
        if (body.size >= 2) {
            brush.add(ShapeNode(Shape.Line(flat(body)), stroke = brush.stroke(brush.colour()), shadow = brush.shade()))
            brush.runners(body)
        }
        end(brush, spec.head, visible.last(), TacticGeometry.headingAtEnd(visible, headLength), headLength, brush.style.color)
        if (spec.tail != ArrowHead.NONE) {
            end(brush, spec.tail, visible.first(), TacticGeometry.headingAtEnd(visible.asReversed(), headLength), headLength, brush.style.color)
        }
    }

    internal fun calloutBox(spec: TacticSpec, centre: Dot): Box = labelBox(spec, centre)

    private fun callout(brush: Brush, target: Dot, centre: Dot) {
        val spec = brush.spec
        val box = calloutBox(spec, centre)
        // The leader stops at the edge of the box.
        val towards = target - centre
        val scaleX = if (abs(towards.x) > 1e-3f) (box.w / 2) / abs(towards.x) else Float.MAX_VALUE
        val scaleY = if (abs(towards.y) > 1e-3f) (box.h / 2) / abs(towards.y) else Float.MAX_VALUE
        val leave = centre + towards * minOf(1f, minOf(scaleX, scaleY))
        val leader = TacticGeometry.between(listOf(leave, target), 0f, (target - leave).length * brush.state.drawn)
        if (leader.size >= 2) {
            brush.add(ShapeNode(Shape.Line(flat(leader)), stroke = brush.stroke(brush.colour(), brush.width * 0.7f), shadow = brush.shade()))
        }
        val dot = maxOf(14f, brush.width * 2.2f)
        brush.add(ShapeNode(Shape.Oval(Box.centred(target.x, target.y, dot)), fill = Fill.Solid(brush.colour()), shadow = brush.shade()))
        words(brush, box, spec.text, spec.look)
    }

    // endregion
}
