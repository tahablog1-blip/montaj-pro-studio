package com.montajpro.core.audio

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt

/** The beat of a piece of music: its tempo and where each beat falls. */
data class BeatGrid(val bpm: Double, val beatsUs: List<Long>)

/**
 * Finds the beat in mono samples: an onset curve from rises in loudness, the tempo from how
 * that curve repeats, and the beats placed where the curve agrees with the tempo.
 */
object BeatDetector {
    const val SAMPLE_RATE = 11_025
    private const val HOP = 256
    private const val MIN_BPM = 70.0
    private const val MAX_BPM = 180.0

    fun grid(samples: ShortArray, rate: Int = SAMPLE_RATE): BeatGrid? {
        val onset = onsets(samples)
        if (onset.size < 64) return null
        val hopUs = HOP * 1_000_000.0 / rate
        val framesPerSecond = rate.toDouble() / HOP
        val minLag = (framesPerSecond * 60 / MAX_BPM).roundToInt().coerceAtLeast(2)
        val maxLag = (framesPerSecond * 60 / MIN_BPM).roundToInt().coerceAtMost(onset.size / 2)
        if (maxLag <= minLag) return null

        var bestLag = 0
        var bestScore = 0.0
        for (lag in minLag..maxLag) {
            var sum = 0.0
            for (i in lag until onset.size) sum += onset[i] * onset[i - lag]
            sum /= (onset.size - lag)
            // A gentle preference for tempos near 120, where most music sits.
            val bpm = framesPerSecond * 60 / lag
            val weight = 1.0 - 0.25 * abs(ln(bpm / 120.0))
            val score = sum * weight
            if (score > bestScore) {
                bestScore = score
                bestLag = lag
            }
        }
        if (bestLag == 0 || bestScore <= 0) return null
        val period = refinePeriod(onset, bestLag)

        // The phase that lands the most beats on onsets.
        var bestPhase = 0
        var phaseScore = -1.0
        for (phase in 0 until bestLag) {
            var sum = 0.0
            var at = phase.toDouble()
            while (at < onset.size) {
                sum += onset[at.roundToInt().coerceAtMost(onset.size - 1)]
                at += period
            }
            if (sum > phaseScore) {
                phaseScore = sum
                bestPhase = phase
            }
        }
        val beats = ArrayList<Long>()
        var at = bestPhase.toDouble()
        val window = (period * 0.1).roundToInt().coerceAtLeast(1)
        while (at < onset.size) {
            val centre = at.roundToInt()
            var peak = centre.coerceIn(0, onset.size - 1)
            for (i in (centre - window).coerceAtLeast(0)..(centre + window).coerceAtMost(onset.size - 1)) {
                if (onset[i] > onset[peak]) peak = i
            }
            beats += (peak * hopUs).toLong()
            at += period
        }
        return BeatGrid(framesPerSecond * 60 / period, beats)
    }

    /** Rises in loudness, one value per hop, normalised to 0..1. */
    fun onsets(samples: ShortArray): DoubleArray {
        val frames = samples.size / HOP
        if (frames < 2) return DoubleArray(0)
        val energy = DoubleArray(frames)
        for (f in 0 until frames) {
            var sum = 0.0
            val base = f * HOP
            for (i in 0 until HOP) {
                val v = samples[base + i].toDouble()
                sum += v * v
            }
            energy[f] = ln(1.0 + sum / HOP)
        }
        val out = DoubleArray(frames)
        var peak = 0.0
        for (f in 1 until frames) {
            out[f] = max(0.0, energy[f] - energy[f - 1])
            peak = max(peak, out[f])
        }
        if (peak > 0) for (f in out.indices) out[f] /= peak
        return out
    }

    /** A fractional period around [lag], so long pieces don't drift off the beat. */
    private fun refinePeriod(onset: DoubleArray, lag: Int): Double {
        var best = lag.toDouble()
        var bestScore = -1.0
        var p = lag - 0.5
        while (p <= lag + 0.5) {
            var sum = 0.0
            var count = 0
            var i = 0
            while ((i + p * 4).roundToInt() < onset.size) {
                val j = (i + p * 4).roundToInt()
                sum += onset[i] * onset[j]
                count++
                i++
            }
            val score = if (count == 0) 0.0 else sum / count
            if (score > bestScore) {
                bestScore = score
                best = p
            }
            p += 0.05
        }
        return best
    }
}
