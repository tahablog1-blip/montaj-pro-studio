package com.montajpro.core.quran

import com.montajpro.core.templates.Said

/**
 * The fonts ayat may be set in: those the app carries that have a shape for every letter and mark of
 * the Uthmani text and are naskh hands. [scale] evens out how large they look at one size.
 */
data class QuranFont(val id: String, val scale: Double)

object QuranFonts {
    val all: List<QuranFont> = listOf(
        QuranFont("amiriquran", 1.0),
        QuranFont("amiri", 1.0),
        QuranFont("scheherazadenew", 1.1),
        QuranFont("notonaskharabic", 0.95),
        QuranFont("lateef", 1.4),
        QuranFont("harmattan", 1.2),
    )
    val ids: Set<String> = all.map { it.id }.toSet()
    const val DEFAULT = "amiriquran"

    fun byId(id: String): QuranFont = all.firstOrNull { it.id == id } ?: all.first()
}

/** How a Quran video is coloured. Backgrounds are drawn by the app; none shows a living being. */
data class QuranLook(
    val id: String,
    val name: Said,
    /** The ayat. */
    val textArgb: Long,
    /** The name of the surah. */
    val accentArgb: Long,
    /** The name of the reciter. */
    val mutedArgb: Long,
    /** The user's own pictures or videos stand behind the ayat, darkened. */
    val ownMedia: Boolean = false,
    /** A shadow keeps light text readable over a busy background; ink on paper needs none. */
    val shadow: Boolean = true,
)

val QURAN_LOOKS: List<QuranLook> = listOf(
    QuranLook("night", Said("ليل هادئ", "Quiet night"), 0xFFFFF8E7, 0xFFE8C36A, 0xFFB8C2DA),
    QuranLook("mushaf", Said("ورق المصحف", "Mushaf paper"), 0xFF1D2419, 0xFF1F5C43, 0xFF6B5B3E, shadow = false),
    QuranLook("emerald", Said("أخضر زمردي", "Emerald"), 0xFFFDF9EC, 0xFFE9CB7B, 0xFFBFDCCB),
    QuranLook("dawn", Said("وقت الفجر", "Dawn"), 0xFFFFFFFF, 0xFFFFE3B0, 0xFFF3E6E0),
    QuranLook("black", Said("أسود بسيط", "Plain black"), 0xFFFFFFFF, 0xFFD9C48A, 0xFF9A9A9A),
    QuranLook("mine", Said("صورتي أو فيديو", "My picture or video"), 0xFFFFFFFF, 0xFFFFE08A, 0xFFE6E6E6, ownMedia = true),
)

fun quranLook(id: String): QuranLook = QURAN_LOOKS.firstOrNull { it.id == id } ?: QURAN_LOOKS.first()
