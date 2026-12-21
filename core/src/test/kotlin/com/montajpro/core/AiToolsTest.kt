package com.montajpro.core

import com.montajpro.core.captions.AutoCaptions
import com.montajpro.core.captions.Fillers
import com.montajpro.core.captions.Karaoke
import com.montajpro.core.captions.SpokenWord
import com.montajpro.core.coach.AiImage
import com.montajpro.core.coach.AiLanguage
import com.montajpro.core.coach.AiTasks
import com.montajpro.core.coach.AiText
import com.montajpro.core.coach.Chapter
import com.montajpro.core.coach.CoachException
import com.montajpro.core.coach.CoachProblem
import com.montajpro.core.coach.CoachProvider
import com.montajpro.core.coach.HttpAnswer
import com.montajpro.core.coach.HttpPost
import com.montajpro.core.model.TextStyleSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AiToolsTest {

    @Test fun fillersAreFoundInArabicAndEnglish() {
        assertTrue(Fillers.isFiller("إمممم"))
        assertTrue(Fillers.isFiller("آآه،"))
        assertTrue(Fillers.isFiller("Umm..."))
        assertFalse(Fillers.isFiller("أمل"))
        assertFalse(Fillers.isFiller("يعني"))
        assertTrue(Fillers.isFiller("يعني", withWords = true))
    }

    @Test fun fillerCutsStayBetweenTheWordsAround() {
        val words = listOf(
            SpokenWord(0.0, 0.5, "مرحبا"),
            SpokenWord(0.52, 0.9, "إمم"),
            SpokenWord(0.92, 1.2, "آه"),
            SpokenWord(1.25, 1.8, "بكم"),
        )
        val cuts = Fillers.cuts(words)
        assertEquals(1, cuts.size)
        assertTrue(cuts[0].first >= 0.5 && cuts[0].first <= 0.52)
        assertTrue(cuts[0].second >= 1.2 && cuts[0].second <= 1.25)
    }

    @Test fun karaokeWordFollowsTime() {
        assertEquals(0, Karaoke.wordAt("أهلا بكم جميعا", 0f))
        assertEquals(2, Karaoke.wordAt("أهلا بكم جميعا", 0.99f))
        assertEquals(1, Karaoke.wordAt("aa bb cc", 0.5f))
        assertEquals(-1, Karaoke.wordAt("   ", 0.5f))
        assertEquals(5..7, Karaoke.range("aaaa bbb c", 1))
    }

    @Test fun karaokeColourIsSaved() {
        val style = Karaoke.apply(TextStyleSpec(), Karaoke.LOOKS.first())
        assertEquals(0xFFFFD600, style.karaokeArgb)
        assertEquals(Karaoke.LOOKS.size, Karaoke.LOOKS.map { it.id }.toSet().size)
    }

    @Test fun translationKeepsEveryLine() {
        val out = AiTasks.readTranslation("```json\n{\"lines\": [\"Hello\", \"\"]}\n```", listOf("مرحبا", "بكم"))
        assertEquals(listOf("Hello", "بكم"), out)
        try {
            AiTasks.readTranslation("no json here", listOf("a"))
            fail()
        } catch (e: CoachException) {
            assertEquals(CoachProblem.UNREADABLE, e.problem)
        }
    }

    @Test fun chaptersFollowYouTubeRules() {
        val raw = listOf(Chapter(5, "a"), Chapter(8, "too close"), Chapter(40, "b"), Chapter(90, "c"), Chapter(118, "end"))
        val out = AiTasks.chapters(raw, 120)
        assertEquals(listOf(0, 40, 90), out.map { it.startSec })
        assertTrue(AiTasks.chapters(listOf(Chapter(0, "a"), Chapter(30, "b")), 100).isEmpty())
        assertEquals("1:05", AiTasks.clock(65))
        assertEquals("1:00:01", AiTasks.clock(3601))
    }

    @Test fun youtubeAnswerIsRead() {
        val text = """{"title":"T","description":"D","hashtags":["كرة قدم","#goal"],"chapters":[{"start":0,"title":"x"},{"start":30,"title":"y"},{"start":70,"title":"z"}]}"""
        val info = AiTasks.readYouTube(text, 100)
        assertEquals(listOf("#كرة_قدم", "#goal"), info.hashtags)
        assertTrue(info.text().contains("0:00 x"))
        assertTrue(info.text().contains("1:10 z"))
    }

    @Test fun shortClipsDoNotOverlap() {
        val text = """{"clips":[{"start":10,"end":40,"title":"a"},{"start":30,"end":60,"title":"b"},{"start":70,"end":72,"title":"short"},{"start":80,"end":500,"title":"c"}]}"""
        val clips = AiTasks.readShorts(text, 200.0)
        assertEquals(listOf("a", "c"), clips.map { it.title })
        assertEquals(170.0, clips[1].endSec, 0.01)
    }

    @Test fun geminiMovesToTheNextModelWhenOneIsGone() {
        val urls = ArrayList<String>()
        val http = HttpPost { url, _, _ ->
            urls += url
            if (urls.size == 1) HttpAnswer(404, "{}")
            else HttpAnswer(200, """{"candidates":[{"content":{"parts":[{"text":"نص"}]}}]}""")
        }
        assertEquals("نص", AiText.ask(CoachProvider.GEMINI, "k", "s", "u", http, sleep = {}))
        assertEquals(2, urls.size)
    }

    @Test fun groqRejectedKeyStops() {
        val http = HttpPost { _, _, _ -> HttpAnswer(401, """{"error":{"message":"Invalid API Key"}}""") }
        try {
            AiText.ask(CoachProvider.GROQ, "k", "s", "u", http, sleep = {})
            fail()
        } catch (e: CoachException) {
            assertEquals(CoachProblem.KEY_REJECTED, e.problem)
        }
    }

    @Test fun claudeCallUsesTheCurrentModel() {
        val call = AiText.claude("k", "sys", "hi")
        assertTrue(call.body.contains("claude-opus-5-5"))
        assertTrue(call.body.contains("\"fallbacks\":\"default\""))
        assertEquals("k", call.headers["x-api-key"])
    }

    @Test fun wordTimesAreAskedAndRead() {
        val form = String(AutoCaptions.groqForm("m", ByteArray(4), "ar", "B", words = true))
        assertTrue(form.contains("timestamp_granularities[]"))
        val words = AutoCaptions.readGroqWords(HttpAnswer(200, """{"words":[{"word":" إمم","start":0.1,"end":0.4},{"word":"نعم","start":0.5,"end":0.9}]}"""))
        assertEquals(2, words.size)
        assertEquals("إمم", words[0].text)
    }

    @Test fun scriptForVoiceAsksForNoCommas() {
        assertTrue(AiTasks.scriptSystem(AiLanguage.ARABIC, forVoice = true).contains("no commas"))
        assertTrue(AiTasks.scriptUser("فكرة", 30).contains("69 words"))
    }

    @Test fun pictureSkipsDraftsAndFallsBackPastMissingModels() {
        val png = byteArrayOf(1, 2, 3, 4)
        val data = java.util.Base64.getEncoder().encodeToString(png)
        val draft = java.util.Base64.getEncoder().encodeToString(byteArrayOf(9))
        val asked = ArrayList<String>()
        val http = HttpPost { url, _, body ->
            asked += url
            assertTrue(body.contains("IMAGE"))
            if (asked.size == 1) HttpAnswer(404, "{}") else HttpAnswer(
                200,
                """{"candidates":[{"content":{"parts":[{"text":"ok"},{"thought":true,"inlineData":{"mimeType":"image/png","data":"$draft"}},{"inline_data":{"mime_type":"image/png","data":"$data"}}]}}]}""",
            )
        }
        val bytes = AiImage.draw("k", "a ball", AiImage.Shape.TALL, http) { }
        assertEquals(png.toList(), bytes.toList())
        assertTrue(asked[1].contains(AiImage.MODELS[1]))
    }

    @Test fun pictureWithoutImageIsRefused() {
        val http = HttpPost { _, _, _ -> HttpAnswer(200, """{"candidates":[{"content":{"parts":[{"text":"no"}]}}]}""") }
        try {
            AiImage.draw("k", "x", AiImage.Shape.SQUARE, http) { }
            fail()
        } catch (e: CoachException) {
            assertEquals(CoachProblem.REFUSED, e.problem)
        }
    }
}
