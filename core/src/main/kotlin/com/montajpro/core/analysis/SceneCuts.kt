package com.montajpro.core.analysis

import kotlin.math.abs

/**
 * Finds where a shot changes, from small colour histograms of frames taken at even steps. A cut is
 * a step whose change stands well above the ordinary movement around it.
 */
object SceneCuts {

    /** Bins per channel; 4 makes 64 colours, enough to tell shots apart and blind to small moves. */
    const val BINS = 4

    /** A normalised colour histogram of an ARGB frame. */
    fun histogram(argb: IntArray): FloatArray {
        val bins = FloatArray(BINS * BINS * BINS)
        if (argb.isEmpty()) return bins
        for (p in argb) {
            val r = (p shr 16 and 0xFF) * BINS / 256
            val g = (p shr 8 and 0xFF) * BINS / 256
            val b = (p and 0xFF) * BINS / 256
            bins[(r * BINS + g) * BINS + b] += 1f
        }
        for (i in bins.indices) bins[i] /= argb.size.toFloat()
        return bins
    }

    /** 0 for the same colours, 1 for none in common. */
    fun difference(a: FloatArray, b: FloatArray): Float {
        var sum = 0f
        for (i in a.indices) sum += abs(a[i] - b[i])
        return sum / 2f
    }

    /**
     * The times at which a new shot starts. [times] are the moments of the frames and [histograms]
     * their colours. Cuts closer than [minGapUs] to the start, the end or each other are dropped.
     */
    fun find(
        times: List<Long>,
        histograms: List<FloatArray>,
        minGapUs: Long = 1_000_000,
        threshold: Float = 0.35f,
    ): List<Long> {
        require(times.size == histograms.size)
        if (times.size < 3) return emptyList()
        val changes = (1 until histograms.size).map { difference(histograms[it - 1], histograms[it]) }
        val cuts = mutableListOf<Long>()
        val start = times.first()
        val end = times.last()
        for (i in changes.indices) {
            val change = changes[i]
            // The ordinary change nearby, leaving out this step, so a fast pan does not count.
            val near = (maxOf(0, i - 4)..minOf(changes.lastIndex, i + 4)).filter { it != i }.map { changes[it] }
            val usual = near.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2] }
            if (change < threshold || change < usual * 2.5f + 0.1f) continue
            val at = times[i + 1]
            if (at - start < minGapUs || end - at < minGapUs) continue
            if (cuts.isNotEmpty() && at - cuts.last() < minGapUs) continue
            cuts += at
        }
        return cuts
    }
}
