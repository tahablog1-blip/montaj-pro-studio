package com.montajpro.core.tactics

import kotlin.math.roundToInt

/** How fine the grid that moved elements snap to is: square cells of a part of the frame's width. */
enum class GridStep(val partOfWidth: Float) {
    OFF(0f),
    FINE(1f / 48),
    MEDIUM(1f / 24),
    COARSE(1f / 12),
}

enum class AlignEdge { LEFT, CENTRE_X, RIGHT, TOP, CENTRE_Y, BOTTOM }

/**
 * Arranging several elements together: snapping to a grid, lining up and spacing out. Elements
 * are placed by the middle of their points at the moment shown, as the eye judges them.
 */
object TacticArrange {

    /** The cell size across ([x]) and down ([y]), so that cells are square on a picture [width] by [height]. */
    fun cell(step: GridStep, width: Int, height: Int): Pair<Float, Float> {
        if (step == GridStep.OFF || width <= 0 || height <= 0) return 0f to 0f
        return step.partOfWidth to step.partOfWidth * width / height
    }

    fun snap(value: Float, cell: Float): Float = if (cell <= 0f) value else (value / cell).roundToInt() * cell

    /**
     * Turns a finger's movement into one that puts [anchor] (where the element's first point was
     * when the finger went down) on the grid.
     */
    fun snapped(anchor: Pair<Float, Float>, dx: Float, dy: Float, cell: Pair<Float, Float>): Pair<Float, Float> {
        val (cx, cy) = cell
        if (cx <= 0f || cy <= 0f) return dx to dy
        return (snap(anchor.first + dx, cx) - anchor.first) to (snap(anchor.second + dy, cy) - anchor.second)
    }

    /** The middle of an element's points at [localUs]. */
    fun centre(spec: TacticSpec, localUs: Long): Pair<Float, Float> {
        val points = TacticGeometry.pointsAt(spec, localUs)
        val xs = points.filterIndexed { i, _ -> i % 2 == 0 }
        val ys = points.filterIndexed { i, _ -> i % 2 == 1 }
        return (xs.min() + xs.max()) / 2 to (ys.min() + ys.max()) / 2
    }

    /** How far each of [centres] moves so that all share the chosen edge or middle of the group. */
    fun align(centres: List<Pair<Float, Float>>, edge: AlignEdge): List<Pair<Float, Float>> {
        if (centres.size < 2) return centres.map { 0f to 0f }
        val xs = centres.map { it.first }
        val ys = centres.map { it.second }
        return when (edge) {
            AlignEdge.LEFT -> xs.min().let { target -> centres.map { (target - it.first) to 0f } }
            AlignEdge.RIGHT -> xs.max().let { target -> centres.map { (target - it.first) to 0f } }
            AlignEdge.CENTRE_X -> ((xs.min() + xs.max()) / 2).let { target -> centres.map { (target - it.first) to 0f } }
            AlignEdge.TOP -> ys.min().let { target -> centres.map { 0f to (target - it.second) } }
            AlignEdge.BOTTOM -> ys.max().let { target -> centres.map { 0f to (target - it.second) } }
            AlignEdge.CENTRE_Y -> ((ys.min() + ys.max()) / 2).let { target -> centres.map { 0f to (target - it.second) } }
        }
    }

    /**
     * How far each of [centres] moves to stand evenly spaced between the two outermost, across
     * the frame when [across] is true or down it otherwise. The order of the elements is kept.
     */
    fun distribute(centres: List<Pair<Float, Float>>, across: Boolean): List<Pair<Float, Float>> {
        if (centres.size < 3) return centres.map { 0f to 0f }
        fun of(p: Pair<Float, Float>) = if (across) p.first else p.second
        val order = centres.indices.sortedBy { of(centres[it]) }
        val first = of(centres[order.first()])
        val last = of(centres[order.last()])
        val step = (last - first) / (centres.size - 1)
        val moves = MutableList(centres.size) { 0f to 0f }
        order.forEachIndexed { rank, index ->
            val by = first + step * rank - of(centres[index])
            moves[index] = if (across) by to 0f else 0f to by
        }
        return moves
    }
}
