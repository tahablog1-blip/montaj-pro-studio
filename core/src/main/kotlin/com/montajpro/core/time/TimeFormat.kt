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

    /**
     * Reads what a person types in "go to time": `90`, `1:30`, `1:02:03`, `1:30.5`.
     * Arabic-Indic digits and `٫` are accepted too. Returns null when it is not a time.
     */
    fun parse(text: String): Long? {
        val clean = buildString {
            for (c in text.trim()) append(
                when (c) {
                    in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
                    in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
                    '\u066B', ',' -> '.'
                    '\u061B', '\uFF1A' -> ':'
                    else -> c
                },
            )
        }
        if (clean.isEmpty()) return null
        val parts = clean.split(':')
        if (parts.size > 3 || parts.any { it.isEmpty() }) return null
        val last = parts.last()
        val seconds = last.toDoubleOrNull() ?: return null
        if (seconds < 0 || last.startsWith("+") || last.startsWith("-")) return null
        val whole = parts.dropLast(1).map { part -> part.toLongOrNull()?.takeIf { it >= 0 && part.all(Char::isDigit) } ?: return null }
        if (parts.size > 1 && seconds >= 60) return null
        if (parts.size == 3 && whole[1] >= 60) return null
        var total = 0L
        for (w in whole) total = total * 60 + w
        return total * 60 * US_PER_SECOND + Math.round(seconds * US_PER_SECOND)
    }

    private fun two(value: Long) = value.toString().padStart(2, '0')
}
