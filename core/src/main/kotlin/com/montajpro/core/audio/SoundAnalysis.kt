package com.montajpro.core.audio

/**
 * Reads the stored waveform peaks (0..100, [perSecond] to a second) to find speech, silence and
 * level. Everything here works in microseconds of the source file.
 */
object SoundAnalysis {
    const val PEAKS_PER_SECOND = 25

    /** Stretches louder than [threshold] that last at least [minLengthUs], with gaps under [joinUs] joined. */
    fun loudRanges(
        peaks: ByteArray,
        threshold: Int,
        minLengthUs: Long = 300_000,
        joinUs: Long = 400_000,
        perSecond: Int = PEAKS_PER_SECOND,
    ): List<Pair<Long, Long>> {
        val step = 1_000_000L / perSecond
        val raw = mutableListOf<Pair<Long, Long>>()
        var start = -1
        for (i in 0..peaks.size) {
            val loud = i < peaks.size && peaks[i] >= threshold
            if (loud && start < 0) start = i
            if (!loud && start >= 0) {
                raw += start * step to i * step
                start = -1
            }
        }
        val joined = mutableListOf<Pair<Long, Long>>()
        for (r in raw) {
            val last = joined.lastOrNull()
            if (last != null && r.first - last.second < joinUs) joined[joined.size - 1] = last.first to r.second
            else joined += r
        }
        return joined.filter { it.second - it.first >= minLengthUs }
    }

    /** A level that sits above the steady background of [peaks]: speech or music stands above it. */
    fun speechThreshold(peaks: ByteArray): Int {
        if (peaks.isEmpty()) return 100
        val sorted = peaks.map { it.toInt().coerceAtLeast(0) }.sorted()
        val floor = sorted[sorted.size / 5]
        val high = sorted[(sorted.size * 9) / 10]
        return (floor + (high - floor) * 0.3).toInt().coerceIn(4, 60)
    }

    /** Where someone talks in [peaks], for the music to step back. */
    fun speech(peaks: ByteArray): List<Pair<Long, Long>> = loudRanges(peaks, speechThreshold(peaks))

    /**
     * Quiet stretches of at least [minSilenceUs] inside [inUs]..[outUs], each shrunk by [padUs] at both
     * ends so the cut does not clip the first and last sounds.
     */
    fun silences(
        peaks: ByteArray,
        inUs: Long,
        outUs: Long,
        minSilenceUs: Long = 700_000,
        padUs: Long = 120_000,
        threshold: Int = -1,
        perSecond: Int = PEAKS_PER_SECOND,
    ): List<Pair<Long, Long>> {
        val level = if (threshold >= 0) threshold else (speechThreshold(peaks) * 2 / 3).coerceAtLeast(3)
        val step = 1_000_000L / perSecond
        val first = (inUs / step).toInt().coerceIn(0, peaks.size)
        val last = ((outUs + step - 1) / step).toInt().coerceIn(first, peaks.size)
        val out = mutableListOf<Pair<Long, Long>>()
        var start = -1
        for (i in first..last) {
            val quiet = i < last && peaks[i] < level
            if (quiet && start < 0) start = i
            if (!quiet && start >= 0) {
                val s = maxOf(start * step, inUs)
                val e = minOf(i * step, outUs)
                if (e - s >= minSilenceUs) {
                    val a = if (s == inUs) s else s + padUs
                    val b = if (e == outUs) e else e - padUs
                    if (b > a) out += a to b
                }
                start = -1
            }
        }
        return out
    }

    /** The parts of [inUs]..[outUs] left after taking out [cuts]. */
    fun keep(inUs: Long, outUs: Long, cuts: List<Pair<Long, Long>>, minPartUs: Long = 100_000): List<Pair<Long, Long>> {
        val parts = mutableListOf<Pair<Long, Long>>()
        var cursor = inUs
        for ((a, b) in cuts.sortedBy { it.first }) {
            val s = a.coerceIn(inUs, outUs)
            val e = b.coerceIn(inUs, outUs)
            if (s > cursor) parts += cursor to s
            cursor = maxOf(cursor, e)
        }
        if (cursor < outUs) parts += cursor to outUs
        return parts.filter { it.second - it.first >= minPartUs }
    }

    /**
     * The volume, in percent, that brings the loud parts of [inUs]..[outUs] to [targetPeak]. Uses the
     * 95th percentile so one bang does not decide it. Null when the stretch is silent.
     */
    fun levelVolume(
        peaks: ByteArray,
        inUs: Long,
        outUs: Long,
        targetPeak: Int = 70,
        perSecond: Int = PEAKS_PER_SECOND,
    ): Int? {
        val step = 1_000_000L / perSecond
        val from = (inUs / step).toInt().coerceIn(0, peaks.size)
        val to = (outUs / step).toInt().coerceIn(from, peaks.size)
        val slice = (from until to).map { peaks[it].toInt().coerceAtLeast(0) }.sorted()
        if (slice.isEmpty()) return null
        val loud = slice[(slice.size * 95 / 100).coerceAtMost(slice.size - 1)]
        if (loud < 2) return null
        return (targetPeak * 100 / loud).coerceIn(10, 200)
    }

    /** Levels 0..1 for a sound picture: [bars] values at [timeUs], from [peaks]. */
    fun barsAt(peaks: ByteArray, timeUs: Long, bars: Int, perSecond: Int = PEAKS_PER_SECOND): FloatArray {
        val step = 1_000_000L / perSecond
        val centre = (timeUs / step).toInt()
        return FloatArray(bars) { i ->
            val offset = i - bars / 2
            val index = (centre + offset).coerceIn(0, (peaks.size - 1).coerceAtLeast(0))
            if (peaks.isEmpty()) 0f else (peaks[index].toInt().coerceAtLeast(0) / 100f).coerceIn(0f, 1f)
        }
    }
}
