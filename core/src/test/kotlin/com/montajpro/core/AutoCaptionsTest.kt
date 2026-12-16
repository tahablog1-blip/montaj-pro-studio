package com.montajpro.core

import com.montajpro.core.captions.AutoCaptions
import com.montajpro.core.captions.SpeechPart
import com.montajpro.core.captions.SpeechSource
import com.montajpro.core.coach.CoachException
import com.montajpro.core.coach.CoachProblem
import com.montajpro.core.coach.CoachProvider
import com.montajpro.core.coach.HttpAnswer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AutoCaptionsTest {

    @Test fun wavHeaderIsMono16kPcm() {
        val wav = AutoCaptions.wav(ShortArray(16_000) { 100 })
        assertEquals("RIFF", String(wav, 0, 4))
        assertEquals("WAVE", String(wav, 8, 4))
        assertEquals(44 + 32_000, wav.size)
        val rate = (wav[24].toInt() and 0xFF) or ((wav[25].toInt() and 0xFF) shl 8) or ((wav[26].toInt() and 0xFF) shl 16)
        assertEquals(16_000, rate)
        assertEquals(1, wav[22].toInt())
    }

    @Test fun silenceIsDetected() {
        assertTrue(AutoCaptions.isSilent(ShortArray(8000)))
        assertTrue(!AutoCaptions.isSilent(ShortArray(8000) { if (it % 2 == 0) 9000 else -9000 }))
    }

    @Test fun groqSegmentsAreRead() {
        val body = """{"text":"x","segments":[
            {"start":0.0,"end":2.5,"text":" مرحبا بكم ","no_speech_prob":0.1},
            {"start":2.5,"end":3.0,"text":"...","no_speech_prob":0.95}]}"""
        val parts = AutoCaptions.readGroq(HttpAnswer(200, body))
        assertEquals(listOf(SpeechPart(0.0, 2.5, "مرحبا بكم")), parts)
    }

    @Test fun geminiJsonInFencesIsRead() {
        val inner = "```json\n[{\"start\":1,\"end\":2,\"text\":\"هدف\"}]\n```"
        val body = """{"candidates":[{"content":{"parts":[{"text":${com.montajpro.core.codec.Json.write(inner)}}]}}]}"""
        val parts = AutoCaptions.readGemini(HttpAnswer(200, body))
        assertEquals(1, parts.size)
        assertEquals("هدف", parts[0].text)
        assertEquals(1.0, parts[0].startSec, 0.0)
    }

    @Test fun longPartsAreSplitIntoShortLines() {
        val text = (1..20).joinToString(" ") { "كلمة$it" }
        val lines = AutoCaptions.lines(listOf(SpeechPart(0.0, 10.0, text)))
        assertTrue(lines.size > 1)
        assertTrue(lines.all { it.text.length <= 42 })
        assertEquals(text, lines.joinToString(" ") { it.text })
        assertEquals(10.0, lines.last().endSec, 0.01)
    }

    @Test fun cuesMapToTimelineAndNeverOverlap() {
        val source = SpeechSource("c1", "u", fromUs = 1_000_000, toUs = 5_000_000) { it - 1_000_000 + 10_000_000 }
        val cues = AutoCaptions.cues(
            listOf(SpeechPart(0.0, 0.2, "أ"), SpeechPart(0.3, 1.5, "ب"), SpeechPart(9.0, 10.0, "خارج")),
            source,
        )
        assertEquals(2, cues.size)
        assertEquals(10_000_000, cues[0].startUs)
        assertEquals(10_600_000, cues[0].endUs)
        assertEquals(10_600_000, cues[1].startUs)
    }

    @Test fun busyModelFallsBackToNext() {
        val urls = ArrayList<String>()
        val parts = AutoCaptions.transcribe(CoachProvider.GROQ, "k", AutoCaptions.wav(ShortArray(10)), true, { url, headers, body ->
            urls += String(body).substringAfter("name=\"model\"\r\n\r\n").substringBefore("\r\n")
            assertEquals("Bearer k", headers["Authorization"])
            if (urls.size == 1) HttpAnswer(404, "{}") else HttpAnswer(200, """{"segments":[{"start":0,"end":1,"text":"نعم"}]}""")
        }, sleep = {})
        assertEquals(listOf("whisper-large-v3-turbo", "whisper-large-v3"), urls)
        assertEquals("نعم", parts.single().text)
    }

    @Test fun rejectedKeyStopsAtOnce() {
        var calls = 0
        try {
            AutoCaptions.transcribe(CoachProvider.GEMINI, "k", AutoCaptions.wav(ShortArray(10)), true, { _, _, _ ->
                calls++; HttpAnswer(400, """{"error":{"message":"API key not valid","status":"INVALID_ARGUMENT"}}""")
            }, sleep = {})
            fail()
        } catch (e: CoachException) {
            assertEquals(CoachProblem.KEY_REJECTED, e.problem)
            assertEquals(1, calls)
        }
    }
}
