package com.montajpro.core.captions

import com.montajpro.core.model.TextStyleSpec

/** A ready caption look that colours the word being spoken. */
data class KaraokeLook(
    val id: String,
    val highlightArgb: Long,
    val textArgb: Long = 0xFFFFFFFF,
    val backgroundArgb: Long = 0x00000000,
    val strokeArgb: Long = 0xFF000000,
    val strokePermille: Int = 80,
    val sizePermille: Int = 62,
)

/** Word-by-word captions: which word is spoken now, and the ready looks. */
object Karaoke {
    private val WORD = Regex("\\S+")

    val LOOKS = listOf(
        KaraokeLook("yellow", 0xFFFFD600),
        KaraokeLook("green", 0xFF39FF14),
        KaraokeLook("red", 0xFFFF3B3B),
        KaraokeLook("blue", 0xFF29B6F6, strokePermille = 60),
        KaraokeLook("box", 0xFFFFD600, backgroundArgb = 0xB3000000, strokePermille = 0),
        KaraokeLook("pink", 0xFFFF4FD8, textArgb = 0xFFFFFFFF, strokePermille = 100, sizePermille = 70),
    )

    /**
     * The index of the word spoken at [fraction] of the caption's time, sharing the time out by
     * each word's length; -1 when the text has no words.
     */
    fun wordAt(text: String, fraction: Float): Int {
        val words = WORD.findAll(text).map { it.value.length + 1 }.toList()
        if (words.isEmpty()) return -1
        val total = words.sum().toFloat()
        val at = fraction.coerceIn(0f, 0.9999f) * total
        var sum = 0f
        words.forEachIndexed { i, n ->
            sum += n
            if (at < sum) return i
        }
        return words.size - 1
    }

    /** The character range of word [index] in [text], or null. */
    fun range(text: String, index: Int): IntRange? = WORD.findAll(text).elementAtOrNull(index)?.range

    fun apply(style: TextStyleSpec, look: KaraokeLook): TextStyleSpec = style.copy(
        karaokeArgb = look.highlightArgb,
        colorArgb = look.textArgb,
        backgroundArgb = look.backgroundArgb,
        strokeColorArgb = look.strokeArgb,
        strokePermille = look.strokePermille,
        sizePermille = look.sizePermille,
        bold = true,
        gradientArgb = 0x00000000,
    )

    fun off(style: TextStyleSpec): TextStyleSpec = style.copy(karaokeArgb = 0x00000000)
}
