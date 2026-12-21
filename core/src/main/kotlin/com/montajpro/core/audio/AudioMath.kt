package com.montajpro.core.audio

/** Volume automation shared by preview and export. */
object Envelope {
    /** Linear gain at [positionUs] inside a clip lasting [durationUs]. */
    fun gainAt(
        positionUs: Long,
        durationUs: Long,
        volumePercent: Int,
        fadeInUs: Long,
        fadeOutUs: Long,
        points: List<com.montajpro.core.model.VolumePoint> = emptyList(),
    ): Float {
        var gain = volumePercent / 100f * pointLevel(points, positionUs)
        if (fadeInUs > 0 && positionUs < fadeInUs) {
            gain *= positionUs.coerceAtLeast(0).toFloat() / fadeInUs
        }
        val remaining = durationUs - positionUs
        if (fadeOutUs > 0 && remaining < fadeOutUs) {
            gain *= remaining.coerceAtLeast(0).toFloat() / fadeOutUs
        }
        return gain
    }

    /** The level the points give at [positionUs], as a factor: 1 with no points, held flat past the ends. */
    fun pointLevel(points: List<com.montajpro.core.model.VolumePoint>, positionUs: Long): Float {
        if (points.isEmpty()) return 1f
        val first = points.first()
        if (positionUs <= first.atUs) return first.percent / 100f
        for (i in 1 until points.size) {
            val b = points[i]
            if (positionUs <= b.atUs) {
                val a = points[i - 1]
                val span = (b.atUs - a.atUs).coerceAtLeast(1)
                val t = (positionUs - a.atUs).toFloat() / span
                return (a.percent + (b.percent - a.percent) * t) / 100f
            }
        }
        return points.last().percent / 100f
    }
}

/** Reduces a PCM stream to one absolute peak (0..100) per bucket for waveform drawing. */
class PeakAccumulator(private val samplesPerBucket: Int) {
    private var peaks = ByteArray(256)
    private var size = 0
    private var count = 0
    private var max = 0

    init {
        require(samplesPerBucket > 0)
    }

    fun add(sample: Short) {
        val magnitude = kotlin.math.abs(sample.toInt())
        if (magnitude > max) max = magnitude
        if (++count == samplesPerBucket) flush()
    }

    fun finish(): ByteArray {
        if (count > 0) flush()
        return peaks.copyOf(size)
    }

    private fun flush() {
        if (size == peaks.size) peaks = peaks.copyOf(size * 2)
        peaks[size++] = (max * 100 / 32768).toByte()
        count = 0
        max = 0
    }
}
