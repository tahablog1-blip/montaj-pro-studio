package com.montajpro.core.motion

import com.montajpro.core.model.MAX_MOTION_US
import com.montajpro.core.model.MIN_MOTION_US
import kotlin.math.ceil

/** Text typed letter by letter: how much shows, how long it takes, and when each key is struck. */
object TypedLetters {
    /** About fourteen letters a second, like a quick typist. */
    const val PER_LETTER_US = 70_000L

    /** How many characters of [text] show when [fraction] of it is typed; never half a surrogate pair. */
    fun count(text: String, fraction: Float): Int {
        if (fraction <= 0f) return 0
        if (fraction >= 1f) return text.length
        var n = ceil(text.length * fraction).toInt().coerceIn(0, text.length)
        if (n in 1 until text.length && Character.isHighSurrogate(text[n - 1])) n++
        return n
    }

    /** How long typing [text] takes, within the limits of an entrance. */
    fun durationUs(text: String): Long =
        (text.length * PER_LETTER_US).coerceIn(MIN_MOTION_US, MAX_MOTION_US)

    /** When each letter that is not a space appears, from the start of the text. */
    fun strokesUs(text: String, typingUs: Long): List<Long> {
        if (text.isEmpty()) return emptyList()
        return text.indices
            .filter { !text[it].isWhitespace() && !Character.isLowSurrogate(text[it]) }
            .map { typingUs * it / text.length }
    }
}
