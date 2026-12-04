package com.montajpro.core.export

/**
 * Decides which frames survive when a source runs faster than the export frame rate.
 * Frames are only ever dropped, never duplicated.
 *
 * Not thread safe: one gate belongs to one video stream.
 */
class FrameRateGate(maxFrameRate: Int) {
    private val intervalUs: Long
    private val toleranceUs: Long
    private var nextDueUs: Long? = null

    init {
        require(maxFrameRate > 0) { "Frame rate must be positive, was $maxFrameRate" }
        intervalUs = 1_000_000L / maxFrameRate
        // Real timestamps jitter; a frame slightly early still counts as on time.
        toleranceUs = intervalUs / 4
    }

    fun accept(presentationTimeUs: Long): Boolean {
        val due = nextDueUs
        if (due != null && presentationTimeUs + toleranceUs < due) return false
        var next = (due ?: presentationTimeUs) + intervalUs
        // A source slower than the limit, or one with a gap, restarts the count here.
        if (next <= presentationTimeUs) next = presentationTimeUs + intervalUs
        nextDueUs = next
        return true
    }

    /** Forgets the past, for a new stream or after a seek. */
    fun reset() {
        nextDueUs = null
    }
}
