package com.montajpro.core.subtitle

import com.montajpro.core.model.US_PER_MS

data class SubtitleCue(val startUs: Long, val endUs: Long, val text: String)

/** SubRip reading and writing. Tolerates BOM, CRLF, dot or comma milliseconds. */
object Srt {
    private val timing = Regex(
        """(\d{1,3}):(\d{1,2}):(\d{1,2})[,.](\d{1,3})\s*-->\s*(\d{1,3}):(\d{1,2}):(\d{1,2})[,.](\d{1,3})""",
    )
    private val tags = Regex("<[^>]{1,40}>")

    fun parse(content: String): List<SubtitleCue> {
        val lines = content.removePrefix("﻿").replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val cues = mutableListOf<SubtitleCue>()
        var i = 0
        while (i < lines.size) {
            val match = timing.find(lines[i])
            i++
            if (match == null) continue
            val values = match.groupValues
            val start = toUs(values[1], values[2], values[3], values[4])
            val end = toUs(values[5], values[6], values[7], values[8])
            val text = mutableListOf<String>()
            while (i < lines.size && lines[i].isNotBlank() && timing.find(lines[i]) == null) {
                text += lines[i].replace(tags, "").trim()
                i++
            }
            val joined = text.filter { it.isNotEmpty() }.joinToString("\n")
            if (end > start && joined.isNotEmpty()) cues += SubtitleCue(start, end, joined)
        }
        return cues.sortedBy { it.startUs }
    }

    fun write(cues: List<SubtitleCue>): String = buildString {
        cues.sortedBy { it.startUs }.forEachIndexed { index, cue ->
            append(index + 1).append('\n')
            append(stamp(cue.startUs)).append(" --> ").append(stamp(cue.endUs)).append('\n')
            // A blank line ends a cue, so the text must not contain one.
            append(cue.text.split('\n').filter { it.isNotBlank() }.joinToString("\n")).append("\n\n")
        }
    }

    private fun toUs(h: String, m: String, s: String, fraction: String): Long {
        val millis = fraction.padEnd(3, '0').toLong()
        return ((h.toLong() * 3600 + m.toLong() * 60 + s.toLong()) * 1000 + millis) * US_PER_MS
    }

    private fun stamp(us: Long): String {
        val totalMs = us / US_PER_MS
        val ms = totalMs % 1000
        val s = totalMs / 1000 % 60
        val m = totalMs / 60_000 % 60
        val h = totalMs / 3_600_000
        return "${pad(h, 2)}:${pad(m, 2)}:${pad(s, 2)},${pad(ms, 3)}"
    }

    private fun pad(value: Long, width: Int) = value.toString().padStart(width, '0')
}
