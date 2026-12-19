package com.montajpro.core.tactics

/** How a tool is put on the picture. */
enum class Placement {
    /** One touch where it should stand. */
    TAP,

    /** Drawn with the finger from one end to the other; a touch alone gives its usual size. */
    DRAG,

    /** One touch for each of its points, then confirmed. */
    POINTS,

    /** Drawn freely with the finger; the path it leaves is kept. */
    STROKE,
}

val TacticTool.placement: Placement
    get() = when (this) {
        TacticTool.PLAYER_RING, TacticTool.PULSE_RING, TacticTool.DIRECTION_RING, TacticTool.SPOTLIGHT,
        TacticTool.NAME_TAG, TacticTool.LABEL, TacticTool.RING_DOUBLE, TacticTool.RING_SPIN, TacticTool.RING_DISC,
        TacticTool.TITLE_BANNER, TacticTool.TEXT_PLAIN, TacticTool.TEXT_BUBBLE, TacticTool.TEXT_OUTLINE,
        TacticTool.EXPLAIN_NOTE, TacticTool.EXPLAIN_STAR_PLAYER,
        -> Placement.TAP
        TacticTool.LINE_UNIT, TacticTool.LINE_PRESS, TacticTool.ZONE_FREE, TacticTool.LINE_DEFENCE,
        TacticTool.LINE_CHAIN, TacticTool.ZONE_TRIANGLE, TacticTool.MEASURE_ANGLE,
        TacticTool.PASS_CHAIN, TacticTool.PASS_ONE_TWO, TacticTool.DEF_TRAP,
        -> Placement.POINTS
        TacticTool.PEN, TacticTool.PEN_ARROW, TacticTool.PEN_MARKER -> Placement.STROKE
        else -> if (kind == TacticKind.MARKER) Placement.TAP else Placement.DRAG
    }

/** The fewest points a [Placement.POINTS] tool can be finished with. */
val TacticTool.fewestPoints: Int
    get() = if (this == TacticTool.ZONE_FREE || this == TacticTool.ZONE_TRIANGLE) 3 else kind.minPoints

/** A stroke shorter than this, in design units, is taken for a touch. */
private const val SHORTEST_DRAG = 40f

/** The element drawn from (x0, y0) to (x1, y1), or null when the stroke is too short to mean one. */
fun TacticTool.between(x0: Float, y0: Float, x1: Float, y1: Float, width: Int, height: Int): TacticSpec? {
    if (placement != Placement.DRAG) return null
    val (w, h) = TacticEngine.designSize(width, height)
    if ((Dot(x1 * w, y1 * h) - Dot(x0 * w, y0 * h)).length < SHORTEST_DRAG) return null
    val points = listOf(x0, y0, x1, y1).map(TacticRanges::coordinate)
    return create((x0 + x1) / 2, (y0 + y1) / 2, width, height).copy(points = points)
}

/** The element through the touched [points] (x, y pairs), or null while there are too few or too many. */
fun TacticTool.through(points: List<Float>, width: Int, height: Int): TacticSpec? {
    if (placement != Placement.POINTS || points.size % 2 != 0) return null
    if (points.size / 2 !in fewestPoints..kind.maxPoints) return null
    return create(points[0], points[1], width, height).copy(points = points.map(TacticRanges::coordinate))
}

/** The most points kept from a hand-drawn stroke. */
const val MOST_STROKE_POINTS = 64

/**
 * The element drawn by a finger along [path] (x, y pairs, parts of the frame), thinned to points
 * at least a few design units apart, or null when the stroke is too short to mean one.
 */
fun TacticTool.drawn(path: List<Float>, width: Int, height: Int): TacticSpec? {
    if (placement != Placement.STROKE || path.size < 4 || path.size % 2 != 0) return null
    val (w, h) = TacticEngine.designSize(width, height)
    val dots = path.chunked(2).map { Dot(it[0] * w, it[1] * h) }
    if (TacticGeometry.length(dots) < SHORTEST_DRAG) return null
    val gap = maxOf(12f, TacticGeometry.length(dots) / (MOST_STROKE_POINTS - 1))
    val kept = ArrayList<Dot>()
    for (dot in dots) {
        if (kept.isEmpty() || (dot - kept.last()).length >= gap) kept += dot
    }
    if ((dots.last() - kept.last()).length > 1f) {
        if (kept.size >= MOST_STROKE_POINTS) kept[kept.size - 1] = dots.last() else kept += dots.last()
    }
    if (kept.size < 2) return null
    val points = kept.take(MOST_STROKE_POINTS).flatMap { listOf(it.x / w, it.y / h) }.map(TacticRanges::coordinate)
    return create(points[0], points[1], width, height).copy(points = points)
}
