package com.montajpro.core.time

import com.montajpro.core.model.US_PER_SECOND

/** Western digits on purpose: timecodes stay left-to-right inside Arabic text. */
object TimeFormat {
    /** `m:ss` or `h:mm:ss`. */
    fun short(us: Long): String {
        val total = us.coerceAtLeast(0) / US_PER_SECOND
        val h = total / 3600
        val m = total / 60 % 60
        val s = total % 60
        return if (h > 0) "$h:${two(m)}:${two(s)}" else "$m:${two(s)}"
    }

    /** `mm:ss.t` with tenths, for the playhead. */
    fun precise(us: Long): String {
        val safe = us.coerceAtLeast(0)
        val total = safe / US_PER_SECOND
        val tenths = safe % US_PER_SECOND / 100_000
        return "${two(total / 60)}:${two(total % 60)}.$tenths"
    }

    /** Start of the next or previous frame, computed in whole frames to avoid drift. */
    fun stepFrame(positionUs: Long, frameRate: Int, forward: Boolean): Long {
        require(frameRate > 0)
        val frame = (positionUs * frameRate + US_PER_SECOND / 2) / US_PER_SECOND
        val target = (frame + if (forward) 1 else -1).coerceAtLeast(0)
        return target * US_PER_SECOND / frameRate
    }

    private fun two(value: Long) = value.toString().padStart(2, '0')
}
