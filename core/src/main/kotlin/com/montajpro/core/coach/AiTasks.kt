package com.montajpro.core.coach

import kotlin.math.roundToInt

/** A language the AI tools translate into and speak. [tag] is the BCP 47 tag the phone's voices use. */
enum class AiLanguage(val code: String, val english: String, val tag: String) {
    ARABIC("ar", "Arabic", "ar"),
    ENGLISH("en", "English", "en-US"),
    FRENCH("fr", "French", "fr-FR"),
    SPANISH("es", "Spanish", "es-ES"),
    TURKISH("tr", "Turkish", "tr-TR"),
    URDU("ur", "Urdu", "ur-PK"),
    GERMAN("de", "German", "de-DE"),
    INDONESIAN("id", "Indonesian", "id-ID"),
}

/** A caption line with its place on the timeline, in seconds. */
data class TimedLine(val startSec: Double, val endSec: Double, val text: String)

data class Chapter(val startSec: Int, val title: String)

data class YouTubeInfo(val title: String, val description: String, val hashtags: List<String>, val chapters: List<Chapter>) {
    /** The description as it is pasted into YouTube: the text, the chapters, then the hashtags. */
    fun text(): String = buildString {
        append(description.trim())
        if (chapters.isNotEmpty()) {
            append("\n\n")
            chapters.forEach { append(AiTasks.clock(it.startSec)).append(' ').append(it.title).append('\n') }
        }
        if (hashtags.isNotEmpty()) {
            append("\n").append(hashtags.joinToString(" "))
        }
    }.trim()
}

/** A part of a long video worth posting on its own. */
data class ShortClip(val startSec: Double, val endSec: Double, val title: String)

/** The questions behind each AI tool, and how their answers are read and checked. */
object AiTasks {
    const val TRANSLATE_BATCH = 60

    // ---- Translation ----

    fun translateSystem(to: AiLanguage) =
        "You translate video captions into ${to.english}. Keep each line short and natural for on-screen reading, " +
            "keep names, numbers and emoji, and never merge or split lines. " +
            "Answer with JSON only: {\"lines\": [one translated string per input line, in the same order]}."

    fun translateUser(lines: List<String>): String = Json(lines)

    /** The translated lines, one for each of [count]; a line the answer left out keeps [fallback]'s text. */
    fun readTranslation(text: String, fallback: List<String>): List<String> {
        val root = AiText.json(text)
        val list = when (root) {
            is Map<*, *> -> root["lines"] as? List<*>
            is List<*> -> root
            else -> null
        } ?: throw CoachException(CoachProblem.UNREADABLE, "no lines")
        if (list.isEmpty()) throw CoachException(CoachProblem.UNREADABLE, "empty")
        return fallback.indices.map { i -> (list.getOrNull(i) as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: fallback[i] }
    }

    // ---- Script writer ----

    fun scriptSystem(language: AiLanguage, forVoice: Boolean) = buildString {
        append("You write scripts for short social videos in ${language.english}")
        if (language == AiLanguage.ARABIC) append(", in simple Modern Standard Arabic")
        append(". Start with a strong hook in the first sentence, keep sentences short, and end with a clear call to action. ")
        if (forVoice) {
            append("The text will be read by a voice, so write one continuous block of spoken words only: ")
            append("no headings, no labels, no scene notes, no emoji, no lists, and use only full stops and question marks, no commas.")
        } else {
            append("Write only the words to be said, without headings or scene notes.")
        }
    }

    /** About 2.3 spoken words a second. */
    fun scriptUser(idea: String, seconds: Int): String =
        "Idea: ${idea.trim()}\nLength: about $seconds seconds, about ${(seconds * 2.3).roundToInt()} words."

    fun readScript(text: String): String = text.trim().removePrefix("```").removeSuffix("```").trim()
        .also { if (it.isBlank()) throw CoachException(CoachProblem.UNREADABLE, "empty") }

    // ---- YouTube ----

    fun timed(lines: List<TimedLine>, maxChars: Int = 24_000): String {
        val out = StringBuilder()
        for (l in lines) {
            val row = "[${l.startSec.roundToInt()}s] ${l.text.trim()}\n"
            if (out.length + row.length > maxChars) break
            out.append(row)
        }
        return out.toString()
    }

    fun youtubeSystem(language: AiLanguage) =
        "You prepare YouTube uploads. From the captions of a video, with each line's start time in seconds, write in ${language.english}: " +
            "a title of at most 70 characters, a description of 2 to 4 short paragraphs, 5 to 10 hashtags, and chapters where the topic changes. " +
            "Answer with JSON only: {\"title\": string, \"description\": string, \"hashtags\": [string], " +
            "\"chapters\": [{\"start\": seconds, \"title\": string}]}."

    fun readYouTube(text: String, lengthSec: Int): YouTubeInfo {
        val root = AiText.json(text) as? Map<*, *> ?: throw CoachException(CoachProblem.UNREADABLE, "not an object")
        val title = (root["title"] as? String)?.trim().orEmpty().take(100)
        val description = (root["description"] as? String)?.trim().orEmpty()
        if (title.isEmpty() && description.isEmpty()) throw CoachException(CoachProblem.UNREADABLE, "empty")
        val tags = (root["hashtags"] as? List<*>).orEmpty().mapNotNull { (it as? String)?.trim() }
            .filter { it.isNotEmpty() }
            .map { if (it.startsWith("#")) it.replace(" ", "_") else "#" + it.replace(" ", "_") }
            .distinct().take(15)
        val raw = (root["chapters"] as? List<*>).orEmpty().mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val start = (m["start"] as? Number)?.toDouble() ?: return@mapNotNull null
            val t = (m["title"] as? String)?.trim().orEmpty()
            if (t.isEmpty()) null else Chapter(start.roundToInt(), t)
        }
        return YouTubeInfo(title, description, tags, chapters(raw, lengthSec))
    }

    /**
     * Chapters as YouTube takes them: the first at 0:00, each at least ten seconds after the one
     * before and inside the video, and at least three of them; otherwise none.
     */
    fun chapters(raw: List<Chapter>, lengthSec: Int): List<Chapter> {
        val sorted = raw.filter { it.startSec in 0 until maxOf(1, lengthSec) }.sortedBy { it.startSec }
        if (sorted.isEmpty()) return emptyList()
        val out = ArrayList<Chapter>()
        out += Chapter(0, sorted.first().title)
        for (c in sorted.drop(1)) if (c.startSec - out.last().startSec >= 10) out += c
        if (lengthSec - out.last().startSec < 10 && out.size > 1) out.removeAt(out.size - 1)
        return if (out.size >= 3) out else emptyList()
    }

    fun clock(seconds: Int): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    // ---- Short clips ----

    fun shortsSystem(language: AiLanguage) =
        "You pick the best parts of a long talking video to post as short vertical clips. From its captions, with each line's start time " +
            "in seconds, choose up to 5 parts of 15 to 60 seconds each that stand alone: a strong first sentence, one complete idea, a clear end. " +
            "Give each a short catchy title in ${language.english}. " +
            "Answer with JSON only: {\"clips\": [{\"start\": seconds, \"end\": seconds, \"title\": string}]}, best first."

    fun readShorts(text: String, lengthSec: Double): List<ShortClip> {
        val root = AiText.json(text)
        val list = when (root) {
            is Map<*, *> -> root["clips"] as? List<*>
            is List<*> -> root
            else -> null
        } ?: throw CoachException(CoachProblem.UNREADABLE, "no clips")
        val clips = list.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val start = ((m["start"] as? Number)?.toDouble() ?: return@mapNotNull null).coerceAtLeast(0.0)
            val end = ((m["end"] as? Number)?.toDouble() ?: return@mapNotNull null).coerceAtMost(lengthSec)
            val title = (m["title"] as? String)?.trim().orEmpty()
            if (end - start < 5.0) null else ShortClip(start, minOf(end, start + 90.0), title)
        }
        val chosen = ArrayList<ShortClip>()
        for (c in clips) if (chosen.none { c.startSec < it.endSec && it.startSec < c.endSec }) chosen += c
        if (chosen.isEmpty()) throw CoachException(CoachProblem.UNREADABLE, "no clips")
        return chosen.take(5)
    }

    private fun Json(lines: List<String>): String = com.montajpro.core.codec.Json.write(mapOf("lines" to lines))
}
