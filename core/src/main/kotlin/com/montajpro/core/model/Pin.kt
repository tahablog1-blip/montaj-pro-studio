package com.montajpro.core.model

/**
 * Where a text or graphic has moved to follow something in the video, [localUs] after the clip
 * begins. [dx] and [dy] are thousandths of the frame width and height, from where it was placed.
 */
data class PinPoint(val localUs: Long, val dx: Int, val dy: Int)

object Pins {
    /** The longest path kept: about ten points a second for three minutes. */
    const val MOST = 1800

    /** The move at [localUs], in thousandths of the frame; nothing before or after the path's ends. */
    fun at(points: List<PinPoint>, localUs: Long): Pair<Float, Float> {
        if (points.isEmpty()) return 0f to 0f
        if (localUs <= points.first().localUs) return points.first().let { it.dx.toFloat() to it.dy.toFloat() }
        if (localUs >= points.last().localUs) return points.last().let { it.dx.toFloat() to it.dy.toFloat() }
        var low = 0
        var high = points.size - 1
        while (high - low > 1) {
            val mid = (low + high) / 2
            if (points[mid].localUs <= localUs) low = mid else high = mid
        }
        val a = points[low]
        val b = points[high]
        val t = (localUs - a.localUs).toFloat() / (b.localUs - a.localUs).coerceAtLeast(1)
        return (a.dx + (b.dx - a.dx) * t) to (a.dy + (b.dy - a.dy) * t)
    }

    /** Sorted, one point per moment, no more than [MOST], and kept inside the frame. */
    fun clean(points: List<PinPoint>): List<PinPoint> =
        points.filter { it.localUs >= 0 }
            .sortedBy { it.localUs }
            .distinctBy { it.localUs }
            .take(MOST)
            .map { it.copy(dx = it.dx.coerceIn(-1000, 1000), dy = it.dy.coerceIn(-1000, 1000)) }
}
