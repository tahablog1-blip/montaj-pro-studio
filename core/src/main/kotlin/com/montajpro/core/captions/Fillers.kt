package com.montajpro.core.captions

/** One spoken word, in seconds from the start of the audio that was sent. */
data class SpokenWord(val startSec: Double, val endSec: Double, val text: String)

/** Finds hesitation sounds ("إمم", "آه", "umm") among spoken words, to cut them out. */
object Fillers {
    /** Sounds that carry no meaning in Arabic or English, written the way they are usually heard. */
    private val SOUNDS = setOf(
        "ام", "امم", "مم", "اه", "اهه", "اا", "ااه", "اوه", "هم", "همم", "ههم", "اء", "ايه ايه",
        "um", "umm", "uh", "uhh", "uhm", "er", "erm", "hmm", "hm", "ah", "eh", "mm",
    )

    /** Words that are often only filling, but can also mean something; cut only when asked. */
    private val WORDS = setOf("يعني", "يعنى", "طيب", "like", "so", "basically", "actually")

    private val MARKS = Regex("[\\u064B-\\u065F\\u0670\\u0640.,،؟?!…\"'«»:;\\-]")

    /** The word made plain: no vowel marks or punctuation, one form of alif, runs of a letter cut to two. */
    fun plain(word: String): String {
        val bare = word.lowercase().replace(MARKS, "")
            .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي')
            .trim()
        val out = StringBuilder()
        for (c in bare) {
            val n = out.length
            if (n >= 2 && out[n - 1] == c && out[n - 2] == c) continue
            out.append(c)
        }
        return out.toString()
    }

    fun isFiller(word: String, withWords: Boolean = false): Boolean {
        val p = plain(word)
        if (p.isEmpty()) return false
        return p in SOUNDS || (withWords && p in WORDS)
    }

    /**
     * The stretches to cut, in seconds, each widened by [padSec] at both ends but never into the
     * words beside it; stretches that touch are joined.
     */
    fun cuts(words: List<SpokenWord>, withWords: Boolean = false, padSec: Double = 0.05): List<Pair<Double, Double>> {
        val sorted = words.sortedBy { it.startSec }
        val out = ArrayList<Pair<Double, Double>>()
        sorted.forEachIndexed { i, w ->
            if (!isFiller(w.text, withWords)) return@forEachIndexed
            val before = sorted.getOrNull(i - 1)?.endSec ?: 0.0
            val after = sorted.getOrNull(i + 1)?.startSec ?: Double.MAX_VALUE
            val a = maxOf(w.startSec - padSec, minOf(before, w.startSec))
            val b = minOf(w.endSec + padSec, maxOf(after, w.endSec))
            val last = out.lastOrNull()
            if (last != null && a <= last.second + 0.02) out[out.size - 1] = last.first to maxOf(last.second, b) else out += a to b
        }
        return out
    }
}
