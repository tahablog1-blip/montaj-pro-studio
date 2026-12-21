package com.montajpro.core.captions

import com.montajpro.core.coach.CoachClient
import com.montajpro.core.coach.CoachException
import com.montajpro.core.coach.CoachProblem
import com.montajpro.core.coach.CoachProvider
import com.montajpro.core.coach.HttpAnswer
import com.montajpro.core.codec.Json
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType
import com.montajpro.core.subtitle.SubtitleCue
import java.util.Base64
import kotlin.math.roundToLong

/** A stretch of speech, in seconds from the start of the audio that was sent. */
data class SpeechPart(val startSec: Double, val endSec: Double, val text: String)

/** One piece of audio to read, and where its seconds land on the timeline. */
data class SpeechSource(val clipId: String, val uri: String, val fromUs: Long, val toUs: Long, val toTimeline: (Long) -> Long)

/** Turning speech into captions: the requests, the answers and the caption lines. */
object AutoCaptions {
    const val SAMPLE_RATE = 16_000

    /** At most this much audio is read in one go: both services take files of this size. */
    const val MAX_SECONDS = 600

    const val GROQ_URL = "https://api.groq.com/openai/v1/audio/transcriptions"
    val GROQ_MODELS = listOf("whisper-large-v3-turbo", "whisper-large-v3")
    val GEMINI_MODELS get() = CoachClient.GEMINI_MODELS

    val supported = listOf(CoachProvider.GROQ, CoachProvider.GEMINI)

    /** 16-bit mono PCM as a WAV file. */
    fun wav(samples: ShortArray, sampleRate: Int = SAMPLE_RATE): ByteArray {
        val dataSize = samples.size * 2
        val out = ByteArray(44 + dataSize)
        fun int(at: Int, v: Int) { for (i in 0..3) out[at + i] = (v shr (8 * i)).toByte() }
        fun short(at: Int, v: Int) { out[at] = v.toByte(); out[at + 1] = (v shr 8).toByte() }
        "RIFF".forEachIndexed { i, c -> out[i] = c.code.toByte() }
        int(4, 36 + dataSize)
        "WAVEfmt ".forEachIndexed { i, c -> out[8 + i] = c.code.toByte() }
        int(16, 16); short(20, 1); short(22, 1); int(24, sampleRate); int(28, sampleRate * 2); short(32, 2); short(34, 16)
        "data".forEachIndexed { i, c -> out[36 + i] = c.code.toByte() }
        int(40, dataSize)
        for (i in samples.indices) short(44 + i * 2, samples[i].toInt())
        return out
    }

    /** True when the audio is near silence all the way through, so nothing is sent. */
    fun isSilent(samples: ShortArray): Boolean {
        if (samples.isEmpty()) return true
        var loud = 0
        for (s in samples) if (kotlin.math.abs(s.toInt()) > 900) loud++
        return loud < samples.size / 400
    }

    /** Multipart form for Groq's speech-to-text. */
    fun groqForm(model: String, wav: ByteArray, language: String?, boundary: String, words: Boolean = false): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        fun field(name: String, value: String) {
            out.write("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n".toByteArray())
        }
        field("model", model)
        field("response_format", "verbose_json")
        field("temperature", "0")
        language?.let { field("language", it) }
        if (words) {
            field("timestamp_granularities[]", "word")
            field("timestamp_granularities[]", "segment")
            // Whisper writes hesitations only when the prompt shows them.
            field("prompt", "إمم، آه، يعني... umm, uh, so.")
        }
        out.write(
            "--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"speech.wav\"\r\nContent-Type: audio/wav\r\n\r\n"
                .toByteArray(),
        )
        out.write(wav)
        out.write("\r\n--$boundary--\r\n".toByteArray())
        return out.toByteArray()
    }

    fun readGroq(answer: HttpAnswer): List<SpeechPart> {
        val root = Json.parse(answer.body) as? Map<*, *> ?: throw CoachException(CoachProblem.UNREADABLE, "not json")
        val segments = root["segments"] as? List<*>
        if (segments == null) {
            val text = (root["text"] as? String)?.trim().orEmpty()
            return if (text.isEmpty()) emptyList() else listOf(SpeechPart(0.0, 0.0, text))
        }
        return segments.mapNotNull { seg ->
            val m = seg as? Map<*, *> ?: return@mapNotNull null
            val text = (m["text"] as? String)?.trim().orEmpty()
            val start = (m["start"] as? Number)?.toDouble() ?: return@mapNotNull null
            val end = (m["end"] as? Number)?.toDouble() ?: return@mapNotNull null
            // Whisper writes this for silence or noise it could not read.
            val noSpeech = (m["no_speech_prob"] as? Number)?.toDouble() ?: 0.0
            if (text.isEmpty() || noSpeech > 0.8) null else SpeechPart(start, maxOf(end, start + 0.3), text)
        }
    }

    fun geminiBody(wav: ByteArray, arabic: Boolean): String {
        val prompt = buildString {
            append("Transcribe the speech in this audio exactly as spoken, in its own language")
            if (arabic) append(" (most likely Arabic; keep the speaker's dialect, write numbers as digits)")
            append(". Return JSON only: an array of objects {\"start\": seconds, \"end\": seconds, \"text\": string}, ")
            append("one per short phrase of at most 8 words, in time order, with times measured from the start of the audio. ")
            append("Leave out music, noise and silence. If nobody speaks, return [].")
        }
        val body = mapOf(
            "contents" to listOf(
                mapOf(
                    "parts" to listOf(
                        mapOf("inline_data" to mapOf("mime_type" to "audio/wav", "data" to Base64.getEncoder().encodeToString(wav))),
                        mapOf("text" to prompt),
                    ),
                ),
            ),
            "generationConfig" to mapOf("temperature" to 0, "responseMimeType" to "application/json"),
        )
        return Json.write(body)
    }

    fun readGemini(answer: HttpAnswer): List<SpeechPart> {
        val root = Json.parse(answer.body) as? Map<*, *> ?: throw CoachException(CoachProblem.UNREADABLE, "not json")
        val text = ((root["candidates"] as? List<*>)?.firstOrNull() as? Map<*, *>)
            ?.let { it["content"] as? Map<*, *> }
            ?.let { it["parts"] as? List<*> }
            ?.mapNotNull { (it as? Map<*, *>)?.get("text") as? String }
            ?.joinToString("")
            ?: throw CoachException(CoachProblem.UNREADABLE, "no text")
        val json = text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val list = runCatching { Json.parse(json) }.getOrNull() as? List<*>
            ?: throw CoachException(CoachProblem.UNREADABLE, "not a list")
        return list.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val start = (m["start"] as? Number)?.toDouble() ?: return@mapNotNull null
            val end = (m["end"] as? Number)?.toDouble() ?: (start + 2)
            val t = (m["text"] as? String)?.trim().orEmpty()
            if (t.isEmpty()) null else SpeechPart(start, maxOf(end, start + 0.3), t)
        }.sortedBy { it.startSec }
    }

    /**
     * Splits speech into short caption lines: at most [maxChars] letters and [maxSeconds] each,
     * breaking between words, with time shared out by length.
     */
    fun lines(parts: List<SpeechPart>, maxChars: Int = 42, maxSeconds: Double = 4.0): List<SpeechPart> {
        val out = ArrayList<SpeechPart>()
        for (part in parts) {
            val words = part.text.split(Regex("\\s+")).filter { it.isNotBlank() }
            if (words.isEmpty()) continue
            val span = (part.endSec - part.startSec).coerceAtLeast(0.3)
            val chunks = ArrayList<List<String>>()
            var current = ArrayList<String>()
            var length = 0
            val perChar = span / part.text.length.coerceAtLeast(1)
            for (w in words) {
                val next = if (current.isEmpty()) w.length else length + 1 + w.length
                if (current.isNotEmpty() && (next > maxChars || next * perChar > maxSeconds)) {
                    chunks += current; current = ArrayList(); length = 0
                }
                current += w
                length = if (length == 0) w.length else length + 1 + w.length
            }
            if (current.isNotEmpty()) chunks += current
            val total = chunks.sumOf { c -> c.sumOf { it.length } + c.size }.toDouble()
            var t = part.startSec
            for (c in chunks) {
                val text = c.joinToString(" ")
                val d = span * (text.length + 1) / total
                out += SpeechPart(t, t + d, text)
                t += d
            }
        }
        return out
    }

    /**
     * The sounds worth reading: videos of the video track that have sound and aren't muted, then
     * voice recordings. Together no longer than [maxSeconds]; whatever is past that is left out.
     */
    fun sources(project: Project, maxSeconds: Int = MAX_SECONDS): List<SpeechSource> {
        val out = ArrayList<SpeechSource>()
        var left = maxSeconds * 1_000_000L
        val tracks = project.tracks.filter {
            !it.muted && (it.type == TrackType.VIDEO || it.type == TrackType.VOICE)
        }.sortedBy { if (it.type == TrackType.VIDEO) 0 else 1 }
        for (track in tracks) for (clip in track.clips) {
            val media = clip.media ?: continue
            if (!media.hasAudio && media.kind != MediaKind.AUDIO) continue
            if (clip.volumePercent <= 0 || left <= 0) continue
            val span = minOf(clip.sourceSpanUs, left)
            if (span < 300_000) continue
            left -= span
            out += SpeechSource(clip.id, media.uri, clip.sourceInUs, clip.sourceInUs + span) {
                clip.startUs + clip.offsetOf(it)
            }
        }
        return out
    }

    /** Places caption lines on the timeline, never overlapping and never shorter than [minUs]. */
    fun cues(lines: List<SpeechPart>, source: SpeechSource, minUs: Long = 600_000): List<SubtitleCue> {
        val cues = ArrayList<SubtitleCue>()
        for (line in lines) {
            val s = source.fromUs + (line.startSec * 1e6).roundToLong()
            val e = source.fromUs + (line.endSec * 1e6).roundToLong()
            if (s >= source.toUs) continue
            var start = source.toTimeline(s.coerceAtLeast(source.fromUs))
            val end = source.toTimeline(e.coerceAtMost(source.toUs))
            cues.lastOrNull()?.let { prev -> if (start < prev.endUs) start = prev.endUs }
            val finalEnd = maxOf(end, start + minUs)
            cues += SubtitleCue(start, finalEnd, line.text)
        }
        return cues
    }

    /** Posts raw bytes; Groq takes the audio as a file upload. */
    fun interface BytePost {
        fun post(url: String, headers: Map<String, String>, body: ByteArray): HttpAnswer
    }

    /**
     * Reads the speech in [wav] with the user's chosen service, trying its models in turn when one
     * is busy or out of quota. Throws [CoachException] for every failure.
     */
    fun transcribe(
        provider: CoachProvider,
        key: String,
        wav: ByteArray,
        arabic: Boolean,
        http: BytePost,
        sleep: (Long) -> Unit = Thread::sleep,
    ): List<SpeechPart> = attempt(provider, key, http, sleep, { model, boundary ->
        groqForm(model, wav, if (arabic) "ar" else null, boundary)
    }, { geminiBody(wav, arabic) }) { answer ->
        if (provider == CoachProvider.GROQ) readGroq(answer) else readGemini(answer)
    }

    /** Like [transcribe], one entry per word with its own times, hesitations included. */
    fun transcribeWords(
        provider: CoachProvider,
        key: String,
        wav: ByteArray,
        arabic: Boolean,
        http: BytePost,
        sleep: (Long) -> Unit = Thread::sleep,
    ): List<SpokenWord> = attempt(provider, key, http, sleep, { model, boundary ->
        groqForm(model, wav, if (arabic) "ar" else null, boundary, words = true)
    }, { geminiWordsBody(wav, arabic) }) { answer ->
        if (provider == CoachProvider.GROQ) readGroqWords(answer) else readGeminiWords(answer)
    }

    private fun <T> attempt(
        provider: CoachProvider,
        key: String,
        http: BytePost,
        sleep: (Long) -> Unit,
        groqBody: (model: String, boundary: String) -> ByteArray,
        geminiBody: () -> String,
        read: (HttpAnswer) -> T,
    ): T {
        var last: CoachException? = null
        val models = if (provider == CoachProvider.GROQ) GROQ_MODELS else GEMINI_MODELS
        for (model in models) {
            for (attempt in 0..CoachClient.RETRY_WAITS_MS.size) {
                val answer = try {
                    if (provider == CoachProvider.GROQ) {
                        val boundary = "----montaj" + System.nanoTime()
                        http.post(
                            GROQ_URL,
                            mapOf("Authorization" to "Bearer $key", "Content-Type" to "multipart/form-data; boundary=$boundary"),
                            groqBody(model, boundary),
                        )
                    } else {
                        http.post(
                            CoachClient.geminiUrl(model),
                            mapOf("x-goog-api-key" to key, "Content-Type" to "application/json"),
                            geminiBody().toByteArray(Charsets.UTF_8),
                        )
                    }
                } catch (e: java.io.IOException) {
                    throw CoachException(CoachProblem.NETWORK, e.message ?: "network")
                }
                val failure = CoachClient.failure(provider, answer) ?: return read(answer)
                last = failure
                val busy = failure.problem == CoachProblem.BUSY || failure.problem == CoachProblem.TOO_MANY ||
                    answer.code == 404 || answer.code == 498
                if (!busy && failure.problem != CoachProblem.NO_CREDIT) throw failure
                if (failure.problem == CoachProblem.NO_CREDIT || answer.code == 404) break
                if (attempt < CoachClient.RETRY_WAITS_MS.size) sleep(CoachClient.RETRY_WAITS_MS[attempt])
            }
        }
        throw last ?: CoachException(CoachProblem.BUSY, "no model")
    }

    fun readGroqWords(answer: HttpAnswer): List<SpokenWord> {
        val root = Json.parse(answer.body) as? Map<*, *> ?: throw CoachException(CoachProblem.UNREADABLE, "not json")
        val words = root["words"] as? List<*> ?: return emptyList()
        return words.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val text = (m["word"] as? String)?.trim().orEmpty()
            val start = (m["start"] as? Number)?.toDouble() ?: return@mapNotNull null
            val end = (m["end"] as? Number)?.toDouble() ?: return@mapNotNull null
            if (text.isEmpty()) null else SpokenWord(start, maxOf(end, start + 0.05), text)
        }
    }

    fun geminiWordsBody(wav: ByteArray, arabic: Boolean): String {
        val prompt = buildString {
            append("Transcribe this audio word by word, exactly as spoken")
            if (arabic) append(" (most likely Arabic; keep the dialect)")
            append(". Write hesitation sounds too, as heard, for example إمم, آه, umm, uh. ")
            append("Return JSON only: an array of objects {\"start\": seconds, \"end\": seconds, \"word\": string}, ")
            append("one per word, in time order, with times measured from the start of the audio. If nobody speaks, return [].")
        }
        val body = mapOf(
            "contents" to listOf(
                mapOf(
                    "parts" to listOf(
                        mapOf("inline_data" to mapOf("mime_type" to "audio/wav", "data" to Base64.getEncoder().encodeToString(wav))),
                        mapOf("text" to prompt),
                    ),
                ),
            ),
            "generationConfig" to mapOf("temperature" to 0, "responseMimeType" to "application/json"),
        )
        return Json.write(body)
    }

    fun readGeminiWords(answer: HttpAnswer): List<SpokenWord> {
        val root = Json.parse(answer.body) as? Map<*, *> ?: throw CoachException(CoachProblem.UNREADABLE, "not json")
        val text = ((root["candidates"] as? List<*>)?.firstOrNull() as? Map<*, *>)
            ?.let { it["content"] as? Map<*, *> }
            ?.let { it["parts"] as? List<*> }
            ?.mapNotNull { (it as? Map<*, *>)?.get("text") as? String }
            ?.joinToString("")
            ?: throw CoachException(CoachProblem.UNREADABLE, "no text")
        val json = text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val list = runCatching { Json.parse(json) }.getOrNull() as? List<*>
            ?: throw CoachException(CoachProblem.UNREADABLE, "not a list")
        return list.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val start = (m["start"] as? Number)?.toDouble() ?: return@mapNotNull null
            val end = (m["end"] as? Number)?.toDouble() ?: (start + 0.3)
            val w = (m["word"] as? String)?.trim().orEmpty()
            if (w.isEmpty()) null else SpokenWord(start, maxOf(end, start + 0.05), w)
        }.sortedBy { it.startSec }
    }
}
