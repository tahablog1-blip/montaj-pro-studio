package com.montajpro.core.model

/** True when the text holds Arabic letters, whose joined shapes letter spacing would break. */
fun hasArabic(text: String): Boolean =
    text.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.ARABIC }
