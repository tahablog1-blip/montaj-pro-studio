package com.montajpro.core.audio

import kotlin.math.sqrt

/**
 * How far apart two recordings of the same moment are, found from their sound: a clap, a whistle
 * or speech shows in both at once. [lagUs] is how much later the other recording started than the
 * reference one: the reference at time t sounds like the other at time t - lag. [confidence] is
 * 0..1; below [AudioSync.TRUSTED] the match may be wrong.
 */
data class SyncResult(val lagUs: Long, val confidence: Float)

object AudioSync {
    const val TRUSTED = 0.35f
    private const val STEP_US = 1_000_000L / SoundAnalysis.PEAKS_PER_SECOND

    /**
     * [reference] and [other] are peaks, [SoundAnalysis.PEAKS_PER_SECOND] to a second. Only lags up
     * to [maxLagUs] either way are tried. Returns null when either has too little sound to compare.
     */
    fun find(reference: ByteArray, other: ByteArray, maxLagUs: Long = 120_000_000): SyncResult? {
        val a = onsets(reference)
        val b = onsets(other)
        if (a.size < MIN_FRAMES || b.size < MIN_FRAMES) return null
        if (a.all { it == 0f } || b.all { it == 0f }) return null
        val maxLag = (maxLagUs / STEP_US).toInt()
        // Lags where the two overlap only a little match by chance, so a good part must overlap.
        val overlap = maxOf(MIN_FRAMES, (minOf(a.size, b.size) * MIN_OVERLAP).toInt())
        var best = Float.NEGATIVE_INFINITY
        var bestLag = 0
        var second = Float.NEGATIVE_INFINITY
        val scores = FloatArray(2 * maxLag + 1)
        for (lag in -maxLag..maxLag) {
            val score = correlation(a, b, lag, overlap)
            scores[lag + maxLag] = score
            if (score > best) {
                best = score
                bestLag = lag
            }
        }
        // The best match away from the winner, to tell a clear match from a repeating sound.
        for (lag in -maxLag..maxLag) {
            if (kotlin.math.abs(lag - bestLag) > 3) second = maxOf(second, scores[lag + maxLag])
        }
        if (best == Float.NEGATIVE_INFINITY || best <= 0f) return null
        // A finer place between two steps, from the curve of the three best scores.
        val left = scores.getOrNull(bestLag + maxLag - 1) ?: best
        val right = scores.getOrNull(bestLag + maxLag + 1) ?: best
        val bend = left - 2 * best + right
        val shift = if (bend < 0f) ((left - right) / (2 * bend)).coerceIn(-0.5f, 0.5f) else 0f
        val lagUs = ((bestLag + shift) * STEP_US).toLong()
        val margin = if (second <= 0f) 1f else ((best - second) / best).coerceIn(0f, 1f)
        val confidence = (best.coerceIn(0f, 1f) * 0.6f + margin * 0.4f).coerceIn(0f, 1f)
        return SyncResult(lagUs, confidence)
    }

    /** Rises in loudness, which line up better than loudness itself between two microphones. */
    internal fun onsets(peaks: ByteArray): FloatArray {
        val out = FloatArray(peaks.size)
        for (i in 1 until peaks.size) {
            val rise = peaks[i].toInt() - peaks[i - 1].toInt()
            out[i] = if (rise > 0) rise.toFloat() else 0f
        }
        return out
    }

    /** Normalised correlation of [a] at i with [b] at i - lag, over the part where both exist. */
    private fun correlation(a: FloatArray, b: FloatArray, lag: Int, overlap: Int): Float {
        val from = maxOf(0, lag)
        val until = minOf(a.size, b.size + lag)
        if (until - from < overlap) return Float.NEGATIVE_INFINITY
        var ab = 0.0
        var aa = 0.0
        var bb = 0.0
        for (i in from until until) {
            val x = a[i].toDouble()
            val y = b[i - lag].toDouble()
            ab += x * y
            aa += x * x
            bb += y * y
        }
        if (aa == 0.0 || bb == 0.0) return 0f
        return (ab / sqrt(aa * bb)).toFloat()
    }

    private const val MIN_FRAMES = 50
    private const val MIN_OVERLAP = 0.3f
}
