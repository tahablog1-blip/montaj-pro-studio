package com.montajpro.core.tactics

/** How a tool is put on the picture. */
enum class Placement {
    /** One touch where it should stand. */
    TAP,

    /** Drawn with the finger from one end to the other; a touch alone gives its usual size. */
    DRAG,

    /** One touch for each of its points, then confirmed. */
    POINTS,
}

val TacticTool.placement: Placement
    get() = when (this) {
        TacticTool.PLAYER_RING, TacticTool.PULSE_RING, TacticTool.DIRECTION_RING, TacticTool.SPOTLIGHT,
        TacticTool.NAME_TAG, TacticTool.LABEL,
        -> Placement.TAP
        TacticTool.LINE_UNIT, TacticTool.LINE_PRESS, TacticTool.ZONE_FREE -> Placement.POINTS
        else -> Placement.DRAG
    }

/** The fewest points a [Placement.POINTS] tool can be finished with. */
val TacticTool.fewestPoints: Int get() = if (this == TacticTool.ZONE_FREE) 3 else kind.minPoints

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
