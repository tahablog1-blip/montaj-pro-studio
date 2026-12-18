package com.montajpro.core.captions

/**
 * Editing by text: the words the person struck out of a transcript become the stretches of the
 * source to cut, each word with a little room around it, joined where they touch.
 */
object TranscriptCut {

    /** The stretches to cut, in microseconds of the source, for the struck word [struck] indices. */
    fun cuts(words: List<SpokenWord>, struck: Set<Int>, padSec: Double = 0.04): List<Pair<Long, Long>> {
        val out = ArrayList<Pair<Double, Double>>()
        words.forEachIndexed { i, w ->
            if (i !in struck) return@forEachIndexed
            val before = words.getOrNull(i - 1)?.endSec ?: 0.0
            val after = words.getOrNull(i + 1)?.startSec ?: Double.MAX_VALUE
            // The room around a word never reaches into a word that stays.
            val a = if (i - 1 in struck) before else maxOf(w.startSec - padSec, minOf(before, w.startSec))
            val b = if (i + 1 in struck) after else minOf(w.endSec + padSec, maxOf(after, w.endSec))
            val last = out.lastOrNull()
            if (last != null && a <= last.second + 0.02) out[out.size - 1] = last.first to maxOf(last.second, b) else out += a to b
        }
        return out.map { (a, b) -> (a.coerceAtLeast(0.0) * 1_000_000).toLong() to (b * 1_000_000).toLong() }
            .filter { (a, b) -> b > a }
    }
}
