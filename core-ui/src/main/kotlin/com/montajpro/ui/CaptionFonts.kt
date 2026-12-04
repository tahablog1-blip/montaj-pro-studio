package com.montajpro.ui

import androidx.annotation.FontRes

/** Fonts offered for captions. All are bundled under the SIL Open Font License. */
data class CaptionFont(
    val id: String,
    val label: String,
    @FontRes val regular: Int,
    @FontRes val bold: Int,
)

object CaptionFonts {
    val all = listOf(
        CaptionFont("cairo", "Cairo", R.font.cairo_regular, R.font.cairo_bold),
        CaptionFont("tajawal", "Tajawal", R.font.tajawal_regular, R.font.tajawal_bold),
        CaptionFont("amiri", "Amiri", R.font.amiri_regular, R.font.amiri_bold),
        CaptionFont("reemkufi", "Reem Kufi", R.font.reemkufi_regular, R.font.reemkufi_bold),
        // Lalezar ships a single weight.
        CaptionFont("lalezar", "Lalezar", R.font.lalezar_regular, R.font.lalezar_regular),
    )

    fun byId(id: String): CaptionFont = all.firstOrNull { it.id == id } ?: all.first()
}
