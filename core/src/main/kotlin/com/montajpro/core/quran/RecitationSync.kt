package com.montajpro.core.quran

import com.montajpro.core.audio.SoundAnalysis
import com.montajpro.core.model.MediaRef

/**
 * The user's own recording of the ayat, one file for all of them. [startsUs] says where each line
 * (the basmala first when it is shown, then each ayah) begins in it; the first is always 0.
 */
data class OwnRecitation(val audio: MediaRef, val startsUs: List<Long>)

/**
 * Finds where each ayah begins in one recording of several. The reciter pauses between ayat, so each
 * boundary is put in the pause nearest to where the length of the words says it should be; where no
 * pause is near, that estimate is used. The result is a starting point to check in the editor.
 */
object RecitationSync {
    /** Pauses shorter than this are breaths inside an ayah more often than the end of one. */
    private const val PAUSE_US = 250_000L
    private const val SHORTEST_LINE_US = 400_000L

    /**
     * @param weights how long each line is in letters, as [VersePages.weight] counts them.
     * @param peaks the recording's loudness, [SoundAnalysis.PEAKS_PER_SECOND] to a second; null when
     *   it could not be read, which leaves only the estimate.
     */
    fun starts(weights: List<Int>, lengthUs: Long, peaks: ByteArray?): List<Long> {
        require(weights.isNotEmpty()) { "Nothing to place" }
        if (weights.size == 1) return listOf(0L)
        val total = weights.sumOf { maxOf(it, 1) }.toDouble()
        val sound = peaks?.let { soundRange(it, lengthUs) } ?: (0L to lengthUs)
        val span = (sound.second - sound.first).coerceAtLeast(1)
        var acc = 0.0
        val expected = weights.dropLast(1).map {
            acc += maxOf(it, 1)
            sound.first + (span * acc / total).toLong()
        }
        val pauses = peaks?.let {
            SoundAnalysis.silences(it, sound.first, sound.second, minSilenceUs = PAUSE_US, padUs = 0)
                .map { (a, b) -> (a + b) / 2 }
        }.orEmpty()
        val window = span / weights.size
        val result = mutableListOf(0L)
        val used = mutableSetOf<Long>()
        for ((index, guess) in expected.withIndex()) {
            val earliest = result.last() + SHORTEST_LINE_US
            val latest = lengthUs - SHORTEST_LINE_US * (expected.size - index)
            val pick = pauses
                .filter { it !in used && it in earliest..latest && kotlin.math.abs(it - guess) <= window }
                .minByOrNull { kotlin.math.abs(it - guess) }
            val start = (pick ?: guess).coerceIn(earliest, maxOf(earliest, latest))
            pick?.let { used += it }
            result += start
        }
        return result
    }

    /** From the first sound to the last, so silence before and after does not stretch the estimate. */
    private fun soundRange(peaks: ByteArray, lengthUs: Long): Pair<Long, Long> {
        val loud = SoundAnalysis.loudRanges(peaks, SoundAnalysis.speechThreshold(peaks), minLengthUs = 0, joinUs = 0)
        if (loud.isEmpty()) return 0L to lengthUs
        return loud.first().first.coerceIn(0, lengthUs) to loud.last().second.coerceIn(0, lengthUs)
    }
}
