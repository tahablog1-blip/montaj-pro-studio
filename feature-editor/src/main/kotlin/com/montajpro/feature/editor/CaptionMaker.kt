package com.montajpro.feature.editor

import android.content.Context
import android.net.Uri
import com.montajpro.ai.CoachKeys
import com.montajpro.audio.PcmDecoder
import com.montajpro.core.captions.AutoCaptions
import com.montajpro.core.captions.SpeechSource
import com.montajpro.core.coach.CoachException
import com.montajpro.core.coach.CoachProblem
import com.montajpro.core.coach.CoachProvider
import com.montajpro.core.coach.HttpAnswer
import com.montajpro.core.model.Project
import com.montajpro.core.subtitle.SubtitleCue
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/** Turns the speech in a project into captions with the service the user chose and their own key. */
class CaptionMaker(private val context: Context, private val keys: CoachKeys) {

    /** [progress] gets how many of the pieces are done, and how many there are. */
    suspend fun make(
        project: Project,
        provider: CoachProvider,
        arabic: Boolean,
        progress: (done: Int, total: Int) -> Unit,
    ): List<SubtitleCue> {
        val key = keys.get(provider) ?: throw CoachException(CoachProblem.KEY_REJECTED, "no key")
        val pieces = AutoCaptions.sources(project).flatMap(::split)
        if (pieces.isEmpty()) throw CoachException(CoachProblem.NO_VIDEO, "no sound")
        val decoder = PcmDecoder(context)
        val cues = ArrayList<SubtitleCue>()
        pieces.forEachIndexed { index, piece ->
            progress(index, pieces.size)
            val samples = withContext(Dispatchers.IO) {
                decoder.mono(Uri.parse(piece.uri), piece.fromUs, piece.toUs, AutoCaptions.SAMPLE_RATE)
            }
            if (samples != null && samples.isNotEmpty() && !AutoCaptions.isSilent(samples)) {
                val wav = AutoCaptions.wav(samples)
                val parts = runInterruptible(Dispatchers.IO) {
                    AutoCaptions.transcribe(provider, key, wav, arabic, UrlBytePost)
                }
                cues += AutoCaptions.cues(AutoCaptions.lines(parts), piece)
            }
        }
        progress(pieces.size, pieces.size)
        return cues.sortedBy { it.startUs }
    }

    /** Pieces of two minutes at most, small enough for either service to take in one request. */
    private fun split(source: SpeechSource): List<SpeechSource> {
        val out = ArrayList<SpeechSource>()
        var from = source.fromUs
        while (from < source.toUs) {
            val to = minOf(source.toUs, from + PIECE_US)
            if (to - from >= 300_000) out += source.copy(fromUs = from, toUs = to)
            from = to
        }
        return out
    }

    internal object UrlBytePost : AutoCaptions.BytePost {
        override fun post(url: String, headers: Map<String, String>, body: ByteArray): HttpAnswer {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 20_000
                connection.readTimeout = 240_000
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(body.size)
                headers.forEach { (k, v) -> connection.setRequestProperty(k, v) }
                connection.outputStream.use { it.write(body) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                return HttpAnswer(code, stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: "")
            } finally {
                connection.disconnect()
            }
        }
    }

    private companion object {
        const val PIECE_US = 120_000_000L
    }
}
