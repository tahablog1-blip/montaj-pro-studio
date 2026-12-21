package com.montajpro.core.tracking

import kotlin.math.abs

/**
 * Takes the jitter out of a followed path. A detector's boxes shake by a few pixels from frame to
 * frame, and a ring drawn on them would shake with them.
 */
object TrackSmoothing {
    /** How far either side of a moment is averaged: place, then size. */
    private const val PLACE_US = 280_000L
    private const val SIZE_US = 600_000L

    fun smooth(samples: List<TrackSample>): List<TrackSample> {
        if (samples.size < 3) return samples
        // The camera's movement is real and quick; only the player's own path is smoothed.
        val x = FloatArray(samples.size) { samples[it].cx - samples[it].cameraX }
        val feet = FloatArray(samples.size) { samples[it].feetY - samples[it].cameraY }
        bridge(samples, x)
        bridge(samples, feet)
        val width = FloatArray(samples.size) { samples[it].width }
        val height = FloatArray(samples.size) { samples[it].height }
        val sx = average(samples, x, PLACE_US)
        val sf = average(samples, feet, PLACE_US)
        val sw = average(samples, width, SIZE_US)
        val sh = average(samples, height, SIZE_US)
        return samples.mapIndexed { i, s ->
            s.copy(
                cx = sx[i] + s.cameraX,
                cy = sf[i] + s.cameraY - sh[i] / 2,
                width = sw[i],
                height = sh[i],
            )
        }
    }

    /** While the player was hidden, a straight way between the sightings on both sides. */
    private fun bridge(samples: List<TrackSample>, values: FloatArray) {
        var before = 0
        for (i in 1 until samples.size) {
            if (samples[i].sight != Sight.SEEN) continue
            if (i - before > 1) {
                val from = samples[before].timeUs
                val span = (samples[i].timeUs - from).toFloat()
                for (j in before + 1 until i) {
                    val along = (samples[j].timeUs - from) / span
                    values[j] = values[before] + (values[i] - values[before]) * along
                }
            }
            before = i
        }
    }

    /**
     * A weighted average over a window that reaches as far back as forward, so that steady movement
     * is not delayed. Near the ends the window narrows on both sides alike.
     */
    private fun average(samples: List<TrackSample>, values: FloatArray, reach: Long): FloatArray {
        val first = samples.first().timeUs
        val last = samples.last().timeUs
        return FloatArray(values.size) { i ->
            val at = samples[i].timeUs
            val window = minOf(reach, at - first, last - at)
            if (window <= 0) return@FloatArray values[i]
            var sum = 0f
            var weights = 0f
            var j = i
            while (j >= 0 && at - samples[j].timeUs <= window) j--
            j++
            while (j < values.size && samples[j].timeUs - at <= window) {
                val weight = 1f - abs(samples[j].timeUs - at) / (window + 1f)
                sum += values[j] * weight
                weights += weight
                j++
            }
            if (weights > 0f) sum / weights else values[i]
        }
    }
}
