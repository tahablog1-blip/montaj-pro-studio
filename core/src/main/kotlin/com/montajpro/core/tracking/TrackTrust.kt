package com.montajpro.core.tracking

import kotlin.math.roundToInt

/** How far a run of following can be trusted. */
enum class TrustLevel { GOOD, FAIR, POOR }

object TrackTrust {
    private const val GOOD = 75
    private const val FAIR = 50

    /**
     * From 0 to 100: how sure the follower was over the whole run. A frame where the player was
     * seen counts by the detector's confidence, half of it when the frame was worth a second look,
     * and a frame where he was not seen counts nothing. Null for no frames.
     */
    fun percent(samples: List<TrackSample>): Int? {
        if (samples.isEmpty()) return null
        val total = samples.sumOf { sample ->
            val sure = sample.confidence.coerceIn(0f, 1f).toDouble()
            when {
                sample.sight != Sight.SEEN -> 0.0
                sample.doubtful -> sure * 0.5
                else -> sure
            }
        }
        return (total / samples.size * 100).roundToInt().coerceIn(0, 100)
    }

    fun level(percent: Int): TrustLevel = when {
        percent >= GOOD -> TrustLevel.GOOD
        percent >= FAIR -> TrustLevel.FAIR
        else -> TrustLevel.POOR
    }
}
