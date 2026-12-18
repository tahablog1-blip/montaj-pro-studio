package com.montajpro.feature.editor

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.montajpro.core.coach.AiLanguage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/** The phone has no voice for the language asked for. */
class NoVoiceException : Exception("no voice")

/**
 * Speaks text into sound files with the phone's own text-to-speech voices. Free, and nothing
 * leaves the phone.
 */
class SpeechMaker(private val context: Context) {
    private var engine: TextToSpeech? = null
    private val waiting = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    private suspend fun open(): TextToSpeech {
        engine?.let { return it }
        var made: TextToSpeech? = null
        val ok = suspendCancellableCoroutine { cont ->
            made = TextToSpeech(context.applicationContext) { status ->
                if (cont.isActive) cont.resume(status == TextToSpeech.SUCCESS)
            }
        }
        val tts = made ?: throw NoVoiceException()
        if (!ok) {
            tts.shutdown()
            throw NoVoiceException()
        }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) = Unit
            override fun onDone(id: String) {
                waiting.remove(id)?.complete(true)
            }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String) {
                waiting.remove(id)?.complete(false)
            }
            override fun onError(id: String, code: Int) {
                waiting.remove(id)?.complete(false)
            }
        })
        engine = tts
        return tts
    }

    /** Pieces short enough for the engine, cut at the end of a sentence where possible. */
    fun pieces(text: String, limit: Int = PIECE): List<String> {
        val out = ArrayList<String>()
        var rest = text.trim()
        while (rest.length > limit) {
            val window = rest.substring(0, limit)
            val cut = maxOf(window.lastIndexOf('.'), window.lastIndexOf('؟'), window.lastIndexOf('?'), window.lastIndexOf('!'))
                .takeIf { it > limit / 3 } ?: window.lastIndexOf(' ').takeIf { it > 0 } ?: limit - 1
            out += rest.substring(0, cut + 1).trim()
            rest = rest.substring(cut + 1).trim()
        }
        if (rest.isNotEmpty()) out += rest
        return out
    }

    /** Writes [text] into [file] as WAV. Throws [NoVoiceException] when the language has no voice. */
    suspend fun speak(text: String, language: AiLanguage, file: File) {
        val tts = open()
        withContext(Dispatchers.Main) {
            val result = tts.setLanguage(Locale.forLanguageTag(language.code))
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) throw NoVoiceException()
        }
        file.parentFile?.mkdirs()
        val id = UUID.randomUUID().toString()
        val done = CompletableDeferred<Boolean>()
        waiting[id] = done
        val queued = tts.synthesizeToFile(text, Bundle(), file, id)
        if (queued != TextToSpeech.SUCCESS) {
            waiting.remove(id)
            throw NoVoiceException()
        }
        if (!done.await() || !file.exists() || file.length() < 100) throw NoVoiceException()
    }

    fun close() {
        engine?.shutdown()
        engine = null
    }

    companion object {
        const val PIECE = 3500
    }
}
