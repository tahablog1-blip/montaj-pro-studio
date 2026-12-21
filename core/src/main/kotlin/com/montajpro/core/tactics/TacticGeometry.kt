package com.montajpro.core.tactics

import com.montajpro.core.motion.Keyframes
import kotlin.math.hypot

/** A point in design units (the short side of the frame is 1000). */
data class Dot(val x: Float, val y: Float) {
    operator fun plus(o: Dot) = Dot(x + o.x, y + o.y)
    operator fun minus(o: Dot) = Dot(x - o.x, y - o.y)
    operator fun times(f: Float) = Dot(x * f, y * f)
    val length: Float get() = hypot(x, y)

    /** Length one, or zero if there is no direction. */
    fun unit(): Dot = length.let { if (it < 1e-4f) Dot(0f, 0f) else Dot(x / it, y / it) }

    /** Turned a quarter turn: to the right of someone walking this way on screen. */
    fun right(): Dot = Dot(-y, x)
}

object TacticGeometry {
    /** The points at a moment of the element, following its keys if it has any. */
    fun pointsAt(spec: TacticSpec, localUs: Long): List<Float> {
        val keys = spec.keys
        if (keys.isEmpty()) return spec.points
        val next = keys.indexOfFirst { it.atUs > localUs }
        if (next == 0) return keys.first().points
        if (next < 0) return keys.last().points
        val from = keys[next - 1]
        val to = keys[next]
        val span = (to.atUs - from.atUs).toFloat()
        val along = Keyframes.ease(from.easing, (localUs - from.atUs) / span)
        if (!spec.smooth || keys.size < 3) {
            return from.points.mapIndexed { i, a -> a + (to.points[i] - a) * along }
        }
        // A curve through the keys whose speed agrees on both sides of each of them.
        val before = keys.getOrNull(next - 2) ?: from
        val after = keys.getOrNull(next + 1) ?: to
        val t = along
        val t2 = t * t
        val t3 = t2 * t
        return from.points.mapIndexed { i, a ->
            val b = to.points[i]
            val inSlope = (b - before.points[i]) / (to.atUs - before.atUs).toFloat() * span
            val outSlope = (after.points[i] - a) / (after.atUs - from.atUs).toFloat() * span
            (2 * t3 - 3 * t2 + 1) * a + (t3 - 2 * t2 + t) * inSlope + (-2 * t3 + 3 * t2) * b + (t3 - t2) * outSlope
        }
    }

    /** Parts of the frame turned into design units for a frame [width] by [height] design units. */
    fun dots(points: List<Float>, width: Float, height: Float): List<Dot> =
        List(points.size / 2) { Dot(points[it * 2] * width, points[it * 2 + 1] * height) }

    /** The path of an arrow: straight, or bowed by [bendPercent] of its length. */
    fun arc(from: Dot, to: Dot, bendPercent: Int, pieces: Int = 40): List<Dot> {
        if (bendPercent == 0) return listOf(from, to)
        val along = to - from
        val control = (from + to) * 0.5f + along.unit().right() * (along.length * bendPercent / 100f)
        return List(pieces + 1) { i ->
            val t = i / pieces.toFloat()
            from * ((1 - t) * (1 - t)) + control * (2 * (1 - t) * t) + to * (t * t)
        }
    }

    /** A curve through every one of [points]. */
    fun curveThrough(points: List<Dot>, pieces: Int = 16, closed: Boolean = false): List<Dot> {
        if (points.size < 3) return points
        val n = points.size
        fun at(i: Int) = if (closed) points[((i % n) + n) % n] else points[i.coerceIn(0, n - 1)]
        val segments = if (closed) n else n - 1
        val out = ArrayList<Dot>(segments * pieces + 1)
        for (s in 0 until segments) {
            val p0 = at(s - 1)
            val p1 = at(s)
            val p2 = at(s + 1)
            val p3 = at(s + 2)
            for (i in 0 until pieces) {
                val t = i / pieces.toFloat()
                val t2 = t * t
                val t3 = t2 * t
                out.add(
                    (p1 * 2f + (p2 - p0) * t + (p0 * 2f - p1 * 5f + p2 * 4f - p3) * t2 +
                        (p1 * 3f - p0 - p2 * 3f + p3) * t3) * 0.5f,
                )
            }
        }
        out.add(at(segments))
        return out
    }

    fun length(path: List<Dot>): Float {
        var sum = 0f
        for (i in 1 until path.size) sum += (path[i] - path[i - 1]).length
        return sum
    }

    /** The part of [path] between two distances along it, with points made at both cuts. */
    fun between(path: List<Dot>, from: Float, to: Float): List<Dot> {
        if (path.size < 2 || to <= from) return emptyList()
        val out = ArrayList<Dot>()
        var walked = 0f
        for (i in 1 until path.size) {
            val a = path[i - 1]
            val b = path[i]
            val piece = (b - a).length
            if (piece > 0f && walked + piece > from && walked < to) {
                val start = maxOf(0f, (from - walked) / piece)
                val end = minOf(1f, (to - walked) / piece)
                if (out.isEmpty()) out.add(a + (b - a) * start)
                out.add(a + (b - a) * end)
            }
            walked += piece
        }
        return out
    }

    /** The way [path] is heading at its end, looking back far enough to ignore tiny wiggles. */
    fun headingAtEnd(path: List<Dot>, look: Float = 6f): Dot {
        val end = path.lastOrNull() ?: return Dot(1f, 0f)
        for (i in path.size - 2 downTo 0) {
            if ((end - path[i]).length >= look) return (end - path[i]).unit()
        }
        return if (path.size > 1) (end - path.first()).unit() else Dot(1f, 0f)
    }

    fun distanceToSegment(p: Dot, a: Dot, b: Dot): Float {
        val ab = b - a
        val squared = ab.x * ab.x + ab.y * ab.y
        val t = if (squared <= 0f) 0f else (((p.x - a.x) * ab.x + (p.y - a.y) * ab.y) / squared).coerceIn(0f, 1f)
        return (p - (a + ab * t)).length
    }

    fun distanceToPath(p: Dot, path: List<Dot>): Float = when (path.size) {
        0 -> Float.MAX_VALUE
        1 -> (p - path[0]).length
        else -> (1 until path.size).minOf { distanceToSegment(p, path[it - 1], path[it]) }
    }

    /** Whether [p] is inside the closed shape through [corners]. */
    fun inside(p: Dot, corners: List<Dot>): Boolean {
        var odd = false
        var j = corners.size - 1
        for (i in corners.indices) {
            val a = corners[i]
            val b = corners[j]
            if ((a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) odd = !odd
            j = i
        }
        return odd
    }
}
