package com.montajpro.core.model

import kotlin.math.hypot
import kotlin.math.roundToInt

/** Turns a finger stroke into the fixed number of outline points the mask shader reads. */
object FreehandMask {
    /** The shader takes exactly this many points; a stroke is spread evenly along its length. */
    const val POINTS = 12

    /**
     * Spreads [stroke] (x, y pairs in percent) into [POINTS] points along its closed outline.
     * Returns empty when the stroke has fewer than three distinct points or encloses nothing.
     */
    fun outline(stroke: List<Pair<Float, Float>>): List<Int> {
        val pts = stroke.fold(mutableListOf<Pair<Float, Float>>()) { acc, p ->
            if (acc.isEmpty() || hypot(acc.last().first - p.first, acc.last().second - p.second) > 0.3f) acc += p
            acc
        }
        if (pts.size < 3) return emptyList()
        val closed = pts + pts.first()
        val lengths = closed.zipWithNext { a, b -> hypot(b.first - a.first, b.second - a.second) }
        val total = lengths.sum()
        if (total < 3f) return emptyList()
        val out = ArrayList<Int>(POINTS * 2)
        var seg = 0
        var walked = 0f
        for (i in 0 until POINTS) {
            val target = total * i / POINTS
            while (seg < lengths.lastIndex && walked + lengths[seg] < target) {
                walked += lengths[seg]
                seg++
            }
            val a = closed[seg]
            val b = closed[seg + 1]
            val t = if (lengths[seg] <= 0f) 0f else ((target - walked) / lengths[seg]).coerceIn(0f, 1f)
            out += (a.first + (b.first - a.first) * t).roundToInt()
            out += (a.second + (b.second - a.second) * t).roundToInt()
        }
        return if (area(out) < 4f) emptyList() else out
    }

    /** The outline's area in square percent; tiny or flat strokes enclose nothing useful. */
    fun area(points: List<Int>): Float {
        val n = points.size / 2
        var sum = 0f
        for (i in 0 until n) {
            val j = (i + 1) % n
            sum += points[2 * i].toFloat() * points[2 * j + 1] - points[2 * j].toFloat() * points[2 * i + 1]
        }
        return kotlin.math.abs(sum) / 2f
    }
}
