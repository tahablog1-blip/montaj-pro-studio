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
    ): Float {
        var gain = volumePercent / 100f
        if (fadeInUs > 0 && positionUs < fadeInUs) {
            gain *= positionUs.coerceAtLeast(0).toFloat() / fadeInUs
        }
        val remaining = durationUs - positionUs
        if (fadeOutUs > 0 && remaining < fadeOutUs) {
            gain *= remaining.coerceAtLeast(0).toFloat() / fadeOutUs
        }
        return gain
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
