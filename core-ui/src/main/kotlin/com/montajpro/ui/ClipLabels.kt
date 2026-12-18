package com.montajpro.ui

import androidx.compose.ui.graphics.Color

/** The colours of the marks a person can put on clips, label 1 first; label 0 is no mark. */
val ClipLabelColors: List<Color> = listOf(
    Color(0xFFE5484D),
    Color(0xFFF5A524),
    Color(0xFFF2D94E),
    Color(0xFF46A758),
    Color(0xFF3E9BF2),
    Color(0xFFA76BF2),
)

/** The colour of clip mark [label], or null when there is none. */
fun clipLabelColor(label: Int): Color? = ClipLabelColors.getOrNull(label - 1)
