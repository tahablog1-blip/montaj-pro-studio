package com.montajpro.ui

import java.util.Locale

/** File sizes use Western digits and Latin units so they read the same in both languages. */
fun formatBytes(bytes: Long): String {
    val units = listOf("B", "KB", "MB", "GB")
    var value = bytes.coerceAtLeast(0).toDouble()
    var unit = 0
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    val digits = if (unit == 0 || value >= 100) 0 else 1
    return String.format(Locale.US, "%.${digits}f %s", value, units[unit])
}

/** Isolates a left-to-right run (timecode, size, file name) inside Arabic text. */
fun ltr(value: String): String = "\u2066$value\u2069"
