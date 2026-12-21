package com.montajpro.core.tracking

import kotlin.math.hypot
import kotlin.math.max

/**
 * Rough figures for a followed player: how far he ran and how fast. With no measured pitch, his
 * own height in the picture is the ruler, taken as [PLAYER_METRES] tall, so zooming in or out does
 * not change the answer. They are estimates, good to a tenth or so, and are shown as such.
 */
data class TrackStats(
    val metres: Float,
    val seconds: Float,
    /** Kilometres an hour. */
    val topSpeed: Float,
    val averageSpeed: Float,
    /** Runs faster than [SPRINT_KMH] for at least a second. */
    val sprints: Int,
) {
    companion object {
        const val PLAYER_METRES = 1.8f
        const val SPRINT_KMH = 24f

        /** Faster than any player: a jump in the track, not a run. */
        private const val IMPOSSIBLE_KMH = 38f

        /**
         * Figures from [samples] (in source time, any order) of a frame [aspect] times as wide as
         * tall. Only frames he was seen in count.
         */
        fun of(samples: List<TrackSample>, aspect: Float): TrackStats? {
            val seen = samples.filter { it.sight == Sight.SEEN && it.height > 0f }.sortedBy { it.timeUs }
            if (seen.size < 3) return null
            // The ground under his feet, with the camera's own movement taken out.
            val xs = FloatArray(seen.size) { (seen[it].cx - seen[it].cameraX) * aspect }
            val ys = FloatArray(seen.size) { seen[it].feetY - seen[it].cameraY }
            // A little smoothing, so that a jittery box does not add metres.
            val sx = smooth(xs)
            val sy = smooth(ys)
            var metres = 0f
            var top = 0f
            var sprints = 0
            var fastFor = 0f
            var counted = false
            for (i in 1 until seen.size) {
                val dt = (seen[i].timeUs - seen[i - 1].timeUs) / 1_000_000f
                if (dt <= 0f || dt > 1f) continue
                val tall = (seen[i].height + seen[i - 1].height) / 2
                val step = hypot(sx[i] - sx[i - 1], sy[i] - sy[i - 1]) / tall * PLAYER_METRES
                val kmh = step / dt * 3.6f
                if (kmh > IMPOSSIBLE_KMH) continue
                metres += step
                top = max(top, kmh)
                if (kmh >= SPRINT_KMH) {
                    fastFor += dt
                    if (fastFor >= 1f && !counted) {
                        sprints++
                        counted = true
                    }
                } else {
                    fastFor = 0f
                    counted = false
                }
            }
            val seconds = (seen.last().timeUs - seen.first().timeUs) / 1_000_000f
            val average = if (seconds > 0f) metres / seconds * 3.6f else 0f
            return TrackStats(metres, seconds, top, average, sprints)
        }

        private fun smooth(values: FloatArray): FloatArray = FloatArray(values.size) { i ->
            var sum = 0f
            var n = 0
            for (j in i - 2..i + 2) {
                if (j in values.indices) {
                    sum += values[j]
                    n++
                }
            }
            sum / n
        }
    }
}
