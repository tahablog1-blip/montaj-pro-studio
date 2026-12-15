package com.montajpro.core.tactics

import com.montajpro.core.graphics.Colors
import kotlin.math.atan2
import kotlin.math.hypot

/** One element taking part in a moving shape, with where it lies on the film. */
data class LinkMember(val startUs: Long, val endUs: Long, val spec: TacticSpec)

/** What a few followed players can be joined into, moving with them. */
enum class LinkShape(val kind: TacticKind, val fewest: Int, val most: Int) {
    /** A line through them, from left to right: a back line or a press. */
    LINE(TacticKind.LINE, 2, 12),

    /** The area they hold between them. */
    ZONE(TacticKind.ZONE, 3, 12),

    /** An arrow from the first to the second: a pass that is on, or who presses whom. */
    ARROW(TacticKind.ARROW, 2, 2),

    /** The distance between two of them, counted again on every frame. */
    MEASURE(TacticKind.MEASURE, 2, 2),
}

/** How a single followed player's run is drawn. */
enum class RunMark {
    /** The whole way he has run so far, growing behind him. */
    TRAIL,

    /** Only the last moment of his run, like the tail of a comet. */
    TAIL,

    /** An arrow from where he started that stretches to wherever he is. */
    ARROW,
}

/** A new element worked out from others, and the stretch of the film it covers. */
data class LinkedElement(val startUs: Long, val endUs: Long, val spec: TacticSpec)

/**
 * Moving tactics: shapes that join followed players and marks that show their runs. Everything is
 * written into ordinary keys, so preview, export and later changes need nothing new.
 */
object TacticLinking {
    /** Shorter than this together, there is nothing to watch move. */
    const val SHORTEST_US = 300_000L

    /** How far apart moments are looked at when a shape changes all the time. */
    private const val STEP_US = 80_000L

    /** How long a comet tail is, behind the player. */
    const val TAIL_US = 1_600_000L

    /** How many points a growing path keeps. */
    private const val PATH_POINTS = 48

    /** The place on the element that a shape holds on to: the feet under a ring, or its middle. */
    fun anchor(spec: TacticSpec, localUs: Long): Pair<Float, Float> {
        val points = TacticGeometry.pointsAt(spec, localUs)
        return when (spec.kind) {
            TacticKind.CIRCLE, TacticKind.SPOTLIGHT, TacticKind.TAG, TacticKind.MARKER, TacticKind.LABEL,
            TacticKind.CONE -> points[0] to points[1]
            else -> {
                val count = points.size / 2
                var x = 0f
                var y = 0f
                for (i in 0 until count) {
                    x += points[i * 2]
                    y += points[i * 2 + 1]
                }
                x / count to y / count
            }
        }
    }

    private fun LinkMember.at(filmUs: Long) = anchor(spec, (filmUs - startUs).coerceIn(0, (endUs - startUs - 1).coerceAtLeast(0)))

    /** Whether an element moves by itself, so that joining it to others shows something moving. */
    fun moves(spec: TacticSpec): Boolean = spec.keys.size >= 2

    /**
     * The moments worth a key between [from] and [to]: those of the members' own keys, the ends,
     * and a steady beat in between so that nothing cuts a corner. At most [most] of them.
     */
    private fun moments(members: List<LinkMember>, from: Long, to: Long, most: Int): List<Long> {
        val set = sortedSetOf(from, to - 1)
        for (member in members) {
            for (key in member.spec.keys) {
                val film = member.startUs + key.atUs
                if (film in from until to) set.add(film)
            }
        }
        var beat = from
        while (beat < to) {
            set.add(beat)
            beat += STEP_US
        }
        val all = set.toList()
        if (all.size <= most) return all
        // Spread what can be kept evenly, always keeping both ends.
        return List(most) { i -> all[(i.toLong() * (all.size - 1) / (most - 1)).toInt()] }.distinct()
    }

    /** The order the corners go in: left to right for a line, around the middle for an area. */
    private fun order(shape: LinkShape, places: List<Pair<Float, Float>>, width: Int, height: Int): List<Int> {
        val indices = places.indices.toList()
        return when (shape) {
            LinkShape.LINE -> {
                // Along the way the players are spread most: across the frame, or up and down it.
                val (w, h) = TacticEngine.designSize(width, height)
                val spreadX = (places.maxOf { it.first } - places.minOf { it.first }) * w
                val spreadY = (places.maxOf { it.second } - places.minOf { it.second }) * h
                if (spreadX >= spreadY) indices.sortedBy { places[it].first } else indices.sortedBy { places[it].second }
            }
            LinkShape.ZONE -> {
                val cx = places.sumOf { it.first.toDouble() } / places.size
                val cy = places.sumOf { it.second.toDouble() } / places.size
                indices.sortedBy { atan2(places[it].second - cy, places[it].first - cx) }
            }
            LinkShape.ARROW, LinkShape.MEASURE -> indices
        }
    }

    /**
     * A [shape] joining [members], for as long as they are all on screen together, in a picture of
     * [width] by [height]. Null when they never are, or there are too few or too many of them.
     */
    fun join(shape: LinkShape, members: List<LinkMember>, width: Int, height: Int, style: TacticSpec? = null): LinkedElement? {
        if (members.size !in shape.fewest..shape.most) return null
        val from = members.maxOf { it.startUs }
        val to = members.minOf { it.endUs }
        if (to - from < SHORTEST_US) return null
        val start = members.map { it.at(from) }
        val order = order(shape, start, width, height)
        val ordered = order.map { members[it] }
        val (w, h) = TacticEngine.designSize(width, height)

        fun pointsAt(filmUs: Long): List<Float> {
            val places = ordered.map { it.at(filmUs) }
            if (shape != LinkShape.ARROW) return places.flatMap { listOf(it.first, it.second) }
            // An arrow stops short of the rings at both ends, so that it points at the players.
            val (ax, ay) = places[0]
            val (bx, by) = places[1]
            val dx = (bx - ax) * w
            val dy = (by - ay) * h
            val length = hypot(dx, dy)
            if (length < 1f) return listOf(ax, ay, bx, by)
            val tailGap = minOf(ordered[0].spec.sizePermille * 0.5f, length * 0.25f)
            val headGap = minOf(ordered[1].spec.sizePermille * 0.5f, length * 0.25f)
            val ux = dx / length
            val uy = dy / length
            return listOf(
                ax + ux * tailGap / w, ay + uy * tailGap / h,
                bx - ux * headGap / w, by - uy * headGap / h,
            )
        }

        val keys = moments(members, from, to, TacticRanges.MAX_KEYS).map { GeometryKey(it - from, pointsAt(it)) }
        val base = style ?: defaultLook(shape, members.first().spec.style.color)
        val spec = base.copy(kind = shape.kind, points = keys.first().points, keys = keys).sanitised()
        if (!spec.kind.accepts(spec.points)) return null
        return LinkedElement(from, to, spec)
    }

    /** How a new moving shape looks before it is changed: in the colour of the players it joins. */
    fun defaultLook(shape: LinkShape, colour: Int): TacticSpec {
        val settle = TacticMotion(enter = TacticEnter.DRAW, enterUs = 500_000)
        return when (shape) {
            LinkShape.LINE -> TacticSpec(
                TacticKind.LINE, listOf(0f, 0f, 1f, 1f),
                style = TacticStyle(color = colour, widthPermille = 6, glowPercent = 40),
                motion = settle,
            )
            LinkShape.ZONE -> TacticSpec(
                TacticKind.ZONE, listOf(0f, 0f, 1f, 0f, 1f, 1f),
                style = TacticStyle(color = colour, widthPermille = 5, fillPercent = 22, glowPercent = 20),
                motion = TacticMotion(enter = TacticEnter.FADE, enterUs = 500_000),
                zone = ZoneForm.POLYGON,
            )
            LinkShape.ARROW -> TacticSpec(
                TacticKind.ARROW, listOf(0f, 0f, 1f, 1f),
                style = TacticStyle(color = Colors.WHITE, widthPermille = 9, glowPercent = 45, dashed = true),
                motion = settle.copy(loop = TacticLoop.FLOW),
            )
            LinkShape.MEASURE -> TacticSpec(
                TacticKind.MEASURE, listOf(0f, 0f, 1f, 1f),
                style = TacticStyle(color = Colors.WHITE, widthPermille = 5, glowPercent = 30),
                motion = settle,
                text = "#",
            )
        }
    }

    /**
     * A [mark] of the run of the followed element [member]. A trail and a tail are paths that never
     * get ahead of him; an arrow stretches from where he started.
     */
    fun run(mark: RunMark, member: LinkMember, width: Int, height: Int, style: TacticSpec? = null): LinkedElement? {
        if (!moves(member.spec)) return null
        val from = member.startUs + member.spec.keys.first().atUs.coerceAtLeast(0)
        val to = minOf(member.endUs, member.startUs + member.spec.keys.last().atUs + 1)
        if (to - from < SHORTEST_US) return null
        val (w, h) = TacticEngine.designSize(width, height)
        val colour = member.spec.style.color
        return when (mark) {
            RunMark.ARROW -> {
                val (sx, sy) = member.at(from)
                val gap = member.spec.sizePermille * 0.5f
                val keys = moments(listOf(member), from, to, TacticRanges.MAX_KEYS).map { at ->
                    val (px, py) = member.at(at)
                    val dx = (px - sx) * w
                    val dy = (py - sy) * h
                    val length = hypot(dx, dy)
                    // The tip waits at the start until he has gone further than his ring is wide.
                    val reach = (length - gap).coerceAtLeast(0f)
                    val ux = if (length > 1f) dx / length else 0f
                    val uy = if (length > 1f) dy / length else 0f
                    val tip = Pair(sx + ux * maxOf(reach, 1f) / w, sy + uy * maxOf(reach, 1f) / h)
                    GeometryKey(at - from, listOf(sx, sy, tip.first, tip.second))
                }
                val base = style ?: TacticSpec(
                    TacticKind.ARROW, listOf(0f, 0f, 1f, 1f),
                    style = TacticStyle(color = colour, widthPermille = 9, glowPercent = 45, dashed = true),
                    motion = TacticMotion(enter = TacticEnter.FADE, enterUs = 250_000, loop = TacticLoop.FLOW),
                )
                LinkedElement(from, to, base.copy(points = keys.first().points, keys = keys).sanitised())
            }
            RunMark.TRAIL, RunMark.TAIL -> {
                val span = to - from
                val tail = if (mark == RunMark.TAIL) minOf(TAIL_US, span) else span
                val count = PATH_POINTS
                // Each point of the path is the player at a moment of its own, never later than now.
                fun pathAt(now: Long): List<Float> {
                    val earliest = if (mark == RunMark.TAIL) maxOf(from, now - tail) else from
                    return List(count) { i ->
                        val at = earliest + (now - earliest) * i / (count - 1)
                        member.at(at)
                    }.flatMap { listOf(it.first, it.second) }
                }
                val keys = moments(listOf(member), from, to, TacticRanges.MAX_KEYS).map { GeometryKey(it - from, pathAt(it)) }
                val base = style ?: TacticSpec(
                    TacticKind.FREEHAND, listOf(0f, 0f, 1f, 1f),
                    style = TacticStyle(
                        color = colour,
                        color2 = colour,
                        widthPermille = if (mark == RunMark.TAIL) 12 else 7,
                        opacityPercent = if (mark == RunMark.TAIL) 80 else 90,
                        glowPercent = 45,
                        dashed = mark == RunMark.TRAIL,
                    ),
                    motion = TacticMotion(enter = TacticEnter.NONE, exit = TacticExit.FADE),
                    head = ArrowHead.NONE,
                    dots = false,
                )
                LinkedElement(from, to, base.copy(points = keys.first().points, keys = keys).sanitised())
            }
        }
    }
}
