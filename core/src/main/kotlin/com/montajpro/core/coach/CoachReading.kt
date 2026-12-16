package com.montajpro.core.coach

import com.montajpro.core.codec.Json

/** Which ready-made drawing fits a moment of the reading. */
enum class CoachDraw(val wire: String) {
    BACK_LINE("back_line"),
    SHAPE("shape"),
    UNITS("units"),
    PRESSING("pressing"),
    PASSING("passing"),
    NONE("none");

    companion object {
        fun of(wire: String?): CoachDraw = entries.firstOrNull { it.wire == wire } ?: NONE
    }
}

/** An attack, from [from] to [to] seconds after the start of the part read. Team 0, 1, or -1 for both or unknown. */
data class CoachAttack(val from: Double, val to: Double, val team: Int, val title: String, val explanation: String)

data class CoachMoment(val at: Double, val team: Int, val title: String, val explanation: String, val draw: CoachDraw)

data class CoachDefence(val at: Double, val team: Int, val title: String, val explanation: String)

/** What the AI wrote about the part read. */
data class CoachReading(
    val summary: String,
    val attacks: List<CoachAttack>,
    val moments: List<CoachMoment>,
    val defence: List<CoachDefence>,
    val advice: List<String>,
) {
    val isEmpty: Boolean get() = summary.isBlank() && attacks.isEmpty() && moments.isEmpty() && defence.isEmpty() && advice.isEmpty()

    companion object {
        private const val MOST = 12
        private const val LONGEST_TEXT = 1200

        /**
         * Reads the JSON the AI answered with. Lenient: missing parts are empty, times are kept
         * inside [lengthSeconds], and text is cut to a sane length. Throws when it is not JSON.
         */
        fun parse(text: String, lengthSeconds: Double): CoachReading {
            val root = Json.parse(stripFence(text)) as? Map<*, *> ?: throw IllegalArgumentException("not an object")
            fun time(v: Any?) = ((v as? Number)?.toDouble() ?: 0.0).let { if (it.isNaN()) 0.0 else it.coerceIn(0.0, lengthSeconds) }
            fun words(v: Any?) = (v as? String)?.trim()?.take(LONGEST_TEXT) ?: ""
            fun team(v: Any?) = when ((v as? String)?.trim()?.uppercase()) { "A" -> 0; "B" -> 1; else -> -1 }
            fun items(key: String) = (root[key] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }.take(MOST)
            val attacks = items("attacks").map {
                val from = time(it["from"])
                CoachAttack(from, maxOf(from, time(it["to"])), team(it["team"]), words(it["title"]), words(it["explanation"]))
            }.filter { it.title.isNotEmpty() || it.explanation.isNotEmpty() }.sortedBy { it.from }
            val moments = items("moments").map {
                CoachMoment(time(it["at"]), team(it["team"]), words(it["title"]), words(it["explanation"]), CoachDraw.of(it["draw"] as? String))
            }.filter { it.title.isNotEmpty() || it.explanation.isNotEmpty() }.sortedBy { it.at }
            val defence = items("defence").map {
                CoachDefence(time(it["at"]), team(it["team"]), words(it["title"]), words(it["explanation"]))
            }.filter { it.title.isNotEmpty() || it.explanation.isNotEmpty() }.sortedBy { it.at }
            val advice = (root["advice"] as? List<*>).orEmpty().mapNotNull { (it as? String)?.trim()?.take(LONGEST_TEXT) }
                .filter { it.isNotEmpty() }.take(MOST)
            return CoachReading(words(root["summary"]), attacks, moments, defence, advice)
        }

        /** Some answers wrap the JSON in a ```json fence even when asked not to. */
        private fun stripFence(text: String): String {
            val t = text.trim()
            if (!t.startsWith("```")) return t
            return t.substringAfter('\n').substringBeforeLast("```").trim()
        }
    }
}
