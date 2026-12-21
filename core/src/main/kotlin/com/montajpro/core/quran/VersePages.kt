package com.montajpro.core.quran

/**
 * Splits an ayah too long for the screen into pages, without changing it: the pages joined by single
 * spaces are the ayah again. A page ends at a pause mark of the mushaf where there is a suitable
 * one, and otherwise between two words.
 */
object VersePages {
    /** The pause marks a reader may stop at. U+06D9, "do not stop", is left out on purpose. */
    private const val STOPS = "ۖۗۘۚۛ"

    /** A page that ends at a pause mark holds at least this share of what it could have held. */
    private const val SHORTEST_PAGE_PERCENT = 45

    /** The words of [text], with marks that stand alone kept with the word before them. */
    fun words(text: String): List<String> {
        val words = mutableListOf<String>()
        for (token in text.split(' ')) {
            val onlyMarks = token.isNotEmpty() && token.none { Character.isLetter(it) }
            if (onlyMarks && words.isNotEmpty()) words[words.lastIndex] = words.last() + " " + token else words.add(token)
        }
        return words
    }

    /** @param fits whether a piece of text can be shown at once. A single word is always taken. */
    fun split(text: String, fits: (String) -> Boolean): List<String> {
        val words = words(text)
        val pages = mutableListOf<String>()
        var from = 0
        while (from < words.size) {
            var until = from + 1
            while (until < words.size && fits(words.subList(from, until + 1).joinToString(" "))) until++
            if (until < words.size) until = stopBefore(words, from, until) ?: until
            pages.add(words.subList(from, until).joinToString(" "))
            from = until
        }
        return pages
    }

    /** The end of the last word in [from] until [until] that carries a stop, if it is far enough on. */
    private fun stopBefore(words: List<String>, from: Int, until: Int): Int? {
        val least = from + ((until - from) * SHORTEST_PAGE_PERCENT + 99) / 100
        return (until downTo maxOf(least, from + 1)).firstOrNull { end -> words[end - 1].any { it in STOPS } }
    }

    /** How long a page takes to recite, as a weight: its letters, marks not counted. */
    fun weight(text: String): Int = text.count { Character.isLetter(it) }.coerceAtLeast(1)

    /** Shares [totalUs] among the pages by their weight; the shares add up to it exactly. */
    fun timings(pages: List<String>, totalUs: Long): List<Long> {
        val weights = pages.map(::weight)
        val sum = weights.sum()
        var used = 0L
        var seen = 0
        return weights.map { weight ->
            seen += weight
            val end = totalUs * seen / sum
            (end - used).also { used = end }
        }
    }
}
