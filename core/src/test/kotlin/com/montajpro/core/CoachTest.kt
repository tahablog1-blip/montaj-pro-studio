package com.montajpro.core

import com.montajpro.core.codec.Json
import com.montajpro.core.coach.CoachClient
import com.montajpro.core.coach.CoachDraw
import com.montajpro.core.coach.CoachException
import com.montajpro.core.coach.CoachFrame
import com.montajpro.core.coach.CoachPlayer
import com.montajpro.core.coach.CoachProblem
import com.montajpro.core.coach.CoachProvider
import com.montajpro.core.coach.CoachReading
import com.montajpro.core.coach.CoachScan
import com.montajpro.core.coach.CoachScene
import com.montajpro.core.coach.HttpAnswer
import com.montajpro.core.coach.HttpPost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class CoachTest {
    private val red = 0xD02020
    private val white = 0xF0F0F0

    private val scene = CoachScene(
        20.0,
        listOf(
            CoachFrame(0.0, listOf(CoachPlayer(0.1f, 0.5f, 0), CoachPlayer(0.6f, 0.4f, 1)), CoachPlayer(0.3f, 0.5f, -1), intArrayOf(red, white)),
            CoachFrame(10.0, listOf(CoachPlayer(0.2f, 0.5f, 0)), null, intArrayOf(red, -1)),
        ),
    )
    private val pictures = listOf(byteArrayOf(1, 2, 3), byteArrayOf(4, 5))

    private val reading = """
        {"summary":"هجمة منظمة.","attacks":[{"from":2,"to":40,"team":"A","title":"بناء من الخلف","explanation":"تمريرات قصيرة."}],
         "moments":[{"at":12.5,"team":"B","title":"ضغط","explanation":"ضغط عالٍ.","draw":"pressing"},{"at":3,"team":"both","title":"","explanation":"x","draw":"odd"}],
         "defence":[{"at":5,"team":"B","title":"خط عالٍ","explanation":"مساحة خلف الدفاع."}],
         "advice":["تقارب الخطوط", ""]}
    """.trimIndent()

    @Test
    fun aReadingIsReadLenientlyAndKeptInsideThePart() {
        val r = CoachReading.parse(reading, 20.0)
        assertEquals("هجمة منظمة.", r.summary)
        assertEquals(20.0, r.attacks[0].to, 0.0)
        assertEquals(0, r.attacks[0].team)
        assertEquals(listOf(3.0, 12.5), r.moments.map { it.at })
        assertEquals(CoachDraw.NONE, r.moments[0].draw)
        assertEquals(-1, r.moments[0].team)
        assertEquals(CoachDraw.PRESSING, r.moments[1].draw)
        assertEquals(1, r.defence[0].team)
        assertEquals(listOf("تقارب الخطوط"), r.advice)
    }

    @Test
    fun aFencedReadingIsStillRead() {
        val r = CoachReading.parse("```json\n$reading\n```", 20.0)
        assertEquals("هجمة منظمة.", r.summary)
    }

    @Test
    fun claudeIsAskedWithPicturesASchemaAndFallbacks() {
        val call = CoachClient.claude("k", scene, pictures)
        assertEquals(CoachClient.CLAUDE_URL, call.url)
        assertEquals("k", call.headers["x-api-key"])
        assertEquals(CoachClient.CLAUDE_BETA, call.headers["anthropic-beta"])
        val body = Json.parse(call.body) as Map<*, *>
        assertEquals("claude-opus-5-5", body["model"])
        assertEquals("default", body["fallbacks"])
        assertFalse(body.containsKey("thinking"))
        val output = body["output_config"] as Map<*, *>
        assertEquals("json_schema", (output["format"] as Map<*, *>)["type"])
        val content = ((body["messages"] as List<*>)[0] as Map<*, *>)["content"] as List<*>
        val images = content.filter { (it as Map<*, *>)["type"] == "image" }
        assertEquals(2, images.size)
        assertEquals("AQID", ((images[0] as Map<*, *>)["source"] as Map<*, *>)["data"])
        val text = (content.last() as Map<*, *>)["text"] as String
        assertTrue(text.contains("A(0.10,0.50)"))
        assertTrue(text.contains("الكرة(0.30,0.50)"))
        assertTrue(text.contains("#D02020"))
    }

    @Test
    fun geminiIsAskedWithInlinePicturesAndASchema() {
        val call = CoachClient.gemini("g", "gemini-3.8-flash", scene, pictures)
        assertTrue(call.url.endsWith("models/gemini-3.8-flash:generateContent"))
        assertEquals("g", call.headers["x-goog-api-key"])
        val body = Json.parse(call.body) as Map<*, *>
        val config = body["generationConfig"] as Map<*, *>
        assertEquals("application/json", config["responseMimeType"])
        assertEquals("OBJECT", (config["responseSchema"] as Map<*, *>)["type"])
        val parts = ((body["contents"] as List<*>)[0] as Map<*, *>)["parts"] as List<*>
        assertEquals(2, parts.count { (it as Map<*, *>).containsKey("inlineData") })
    }

    @Test
    fun claudeAnswersAreReadAndThinkingIsSkipped() {
        val answer = Json.write(mapOf(
            "stop_reason" to "end_turn",
            "content" to listOf(mapOf("type" to "thinking", "thinking" to ""), mapOf("type" to "text", "text" to reading)),
        ))
        val http = HttpPost { _, _, _ -> HttpAnswer(200, answer) }
        val r = CoachClient.ask(CoachProvider.CLAUDE, "k", scene, pictures, http)
        assertEquals(1, r.attacks.size)
    }

    @Test
    fun aRefusalIsReportedAsOne() {
        val http = HttpPost { _, _, _ -> HttpAnswer(200, """{"stop_reason":"refusal","content":[]}""") }
        assertProblem(CoachProblem.REFUSED) { CoachClient.ask(CoachProvider.CLAUDE, "k", scene, pictures, http) }
    }

    @Test
    fun geminiMovesToTheNextModelWhenOneIsGone() {
        val asked = ArrayList<String>()
        val answer = Json.write(mapOf("candidates" to listOf(mapOf("finishReason" to "STOP", "content" to mapOf("parts" to listOf(mapOf("text" to reading)))))))
        val http = HttpPost { url, _, _ ->
            asked += url
            if (asked.size == 1) HttpAnswer(404, """{"error":{"message":"not found"}}""") else HttpAnswer(200, answer)
        }
        val r = CoachClient.ask(CoachProvider.GEMINI, "g", scene, pictures, http, sleep = {})
        assertEquals(2, asked.size)
        assertTrue(asked[1].contains(CoachClient.GEMINI_MODELS[1]))
        assertEquals("هجمة منظمة.", r.summary)
    }

    @Test
    fun aBusyGeminiIsAskedAgainThenWithoutTheSchemaThenAnotherModel() {
        val asked = ArrayList<Pair<String, Boolean>>()
        val waits = ArrayList<Long>()
        val answer = Json.write(mapOf("candidates" to listOf(mapOf("finishReason" to "STOP", "content" to mapOf("parts" to listOf(mapOf("text" to reading)))))))
        val busy = """{"error":{"code":503,"message":"The model is overloaded. Please try again later.","status":"UNAVAILABLE"}}"""
        val http = HttpPost { url, _, body ->
            asked += url to body.contains("responseSchema")
            if (url.contains(CoachClient.GEMINI_MODELS[0])) HttpAnswer(503, busy) else HttpAnswer(200, answer)
        }
        val r = CoachClient.ask(CoachProvider.GEMINI, "g", scene, pictures, http, sleep = { waits += it })
        assertEquals("هجمة منظمة.", r.summary)
        assertEquals(CoachClient.RETRY_WAITS_MS, waits)
        // Three tries with the schema, one without, then the next model.
        assertEquals(listOf(true, true, true, false, true), asked.map { it.second })
        assertTrue(asked.last().first.contains(CoachClient.GEMINI_MODELS[1]))
    }

    @Test
    fun whenEveryModelIsBusyTheServicesOwnWordsAreKept() {
        val busy = """{"error":{"code":503,"message":"The model is overloaded. Please try again later.","status":"UNAVAILABLE"}}"""
        val http = HttpPost { _, _, _ -> HttpAnswer(503, busy) }
        val e = try {
            CoachClient.ask(CoachProvider.GEMINI, "g", scene, pictures, http, sleep = {}); null
        } catch (e: CoachException) { e }
        assertEquals(CoachProblem.BUSY, e!!.problem)
        assertEquals("503 UNAVAILABLE: The model is overloaded. Please try again later.", e.detail)
    }

    @Test
    fun aRejectedKeyStopsAtOnce() {
        var calls = 0
        val http = HttpPost { _, _, _ ->
            calls++
            HttpAnswer(400, """{"error":{"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT"}}""")
        }
        assertProblem(CoachProblem.KEY_REJECTED) { CoachClient.ask(CoachProvider.GEMINI, "g", scene, pictures, http, sleep = {}) }
        assertEquals(1, calls)
    }

    @Test
    fun errorsBecomeProblemsTheUserCanActOn() {
        assertEquals(CoachProblem.KEY_REJECTED, CoachClient.failure(CoachProvider.CLAUDE, HttpAnswer(401, "{}"))!!.problem)
        assertEquals(CoachProblem.KEY_REJECTED, CoachClient.failure(CoachProvider.GEMINI,
            HttpAnswer(400, """{"error":{"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT"}}"""))!!.problem)
        assertEquals(CoachProblem.NO_CREDIT, CoachClient.failure(CoachProvider.CLAUDE,
            HttpAnswer(400, """{"type":"error","error":{"type":"invalid_request_error","message":"Your credit balance is too low"}}"""))!!.problem)
        assertEquals(CoachProblem.NO_CREDIT, CoachClient.failure(CoachProvider.GEMINI,
            HttpAnswer(429, """{"error":{"message":"You exceeded your current quota. Quota exceeded for metric: generate_content_free_tier_requests, limit: 20, id: GenerateRequestsPerDayPerProjectPerModel-FreeTier","status":"RESOURCE_EXHAUSTED"}}"""))!!.problem)
        assertEquals(CoachProblem.TOO_MANY, CoachClient.failure(CoachProvider.GEMINI,
            HttpAnswer(429, """{"error":{"message":"You exceeded your current quota. id: GenerateRequestsPerMinutePerProjectPerModel-FreeTier","status":"RESOURCE_EXHAUSTED"}}"""))!!.problem)
        assertEquals(CoachProblem.TOO_MANY, CoachClient.failure(CoachProvider.CLAUDE, HttpAnswer(429, "{}"))!!.problem)
        assertEquals(CoachProblem.BUSY, CoachClient.failure(CoachProvider.CLAUDE, HttpAnswer(529, "{}"))!!.problem)
        assertEquals(null, CoachClient.failure(CoachProvider.CLAUDE, HttpAnswer(200, "{}")))
        val broken = HttpPost { _, _, _ -> throw IOException("offline") }
        assertProblem(CoachProblem.NETWORK) { CoachClient.ask(CoachProvider.GEMINI, "g", scene, pictures, broken, sleep = {}) }
        val junk = HttpPost { _, _, _ -> HttpAnswer(200, """{"content":[{"type":"text","text":"not json"}]}""") }
        assertProblem(CoachProblem.UNREADABLE) { CoachClient.ask(CoachProvider.CLAUDE, "k", scene, pictures, junk) }
    }

    @Test
    fun teamsKeepTheirNamesFromPictureToPicture() {
        val frames = listOf(
            CoachFrame(0.0, listOf(CoachPlayer(0f, 0f, 0), CoachPlayer(1f, 0f, 1)), null, intArrayOf(red, white)),
            CoachFrame(1.0, listOf(CoachPlayer(0f, 0f, 0), CoachPlayer(1f, 0f, 1), CoachPlayer(.5f, 0f, -1)), null, intArrayOf(0xF5F5F0, 0xC81818)),
            CoachFrame(2.0, listOf(CoachPlayer(0f, 0f, 0)), null, intArrayOf(0xEEEEEE, -1)),
        )
        val aligned = CoachScan.align(frames)
        assertEquals(listOf(1, 0, -1), aligned[1].players.map { it.team })
        assertEquals(0xC81818, aligned[1].kits[0])
        assertEquals(listOf(1), aligned[2].players.map { it.team })
        assertEquals(listOf(0, 1), aligned[0].players.map { it.team })
    }

    private fun assertProblem(problem: CoachProblem, block: () -> Unit) {
        try {
            block()
            fail("expected $problem")
        } catch (e: CoachException) {
            assertEquals(problem, e.problem)
        }
    }

    @Test
    fun groqGetsTheTextOnlyPromptAndAStrictSchemaWithoutPictures() {
        val call = CoachClient.groq("gsk-test", CoachClient.GROQ_MODELS[0], scene)
        assertEquals("https://api.groq.com/openai/v1/chat/completions", call.url)
        assertEquals("Bearer gsk-test", call.headers["authorization"])
        val body = Json.parse(call.body) as Map<*, *>
        assertEquals("openai/gpt-oss-120b", body["model"])
        val format = (body["response_format"] as Map<*, *>)["json_schema"] as Map<*, *>
        assertEquals(true, format["strict"])
        assertTrue(!call.body.contains("image"))
        val system = ((body["messages"] as List<*>)[0] as Map<*, *>)["content"] as String
        assertTrue(system.contains("لن تصلك صور"))
        assertTrue(system.contains("المواقع وحدها"))
        assertTrue(!system.contains("ما تراه في الصور"))
        assertTrue(!system.contains("إذا كانت الصور"))
    }

    @Test
    fun groqReadsTheChatAnswer() {
        val answer = Json.write(mapOf("choices" to listOf(mapOf("finish_reason" to "stop", "message" to mapOf("role" to "assistant", "content" to reading)))))
        val r = CoachClient.ask(CoachProvider.GROQ, "g", scene, pictures, HttpPost { _, _, _ -> HttpAnswer(200, answer) }, sleep = {})
        assertEquals("هجمة منظمة.", r.summary)
        val cut = Json.write(mapOf("choices" to listOf(mapOf("finish_reason" to "length", "message" to mapOf("content" to "{")))))
        assertProblem(CoachProblem.UNREADABLE) { CoachClient.readGroq(HttpAnswer(200, cut)) }
    }

    @Test
    fun aBusyOrLimitedGroqWaitsThenTriesTheSmallerModel() {
        val urls = ArrayList<String>()
        val waits = ArrayList<Long>()
        val answer = Json.write(mapOf("choices" to listOf(mapOf("finish_reason" to "stop", "message" to mapOf("content" to reading)))))
        val limited = """{"error":{"message":"Rate limit reached for model `openai/gpt-oss-120b` on tokens per minute (TPM): Limit 8000","type":"tokens","code":"rate_limit_exceeded"}}"""
        val http = HttpPost { _, _, body ->
            urls += body
            if (body.contains("gpt-oss-120b")) HttpAnswer(429, limited) else HttpAnswer(200, answer)
        }
        val r = CoachClient.ask(CoachProvider.GROQ, "g", scene, pictures, http, sleep = { waits += it })
        assertEquals("هجمة منظمة.", r.summary)
        assertEquals(CoachClient.RETRY_WAITS_MS, waits)
        assertEquals(4, urls.size)
        assertTrue(urls.last().contains("gpt-oss-20b"))
    }

    @Test
    fun aDaysLimitOrABadKeyAtGroqStopsAtOnce() {
        var calls = 0
        val daily = """{"error":{"message":"Rate limit reached for model `openai/gpt-oss-120b` on tokens per day (TPD): Limit 200000","type":"tokens","code":"rate_limit_exceeded"}}"""
        assertProblem(CoachProblem.NO_CREDIT) {
            CoachClient.ask(CoachProvider.GROQ, "g", scene, pictures, HttpPost { _, _, _ -> calls++; HttpAnswer(429, daily) }, sleep = {})
        }
        assertEquals(1, calls)
        val bad = """{"error":{"message":"Invalid API Key","type":"invalid_request_error","code":"invalid_api_key"}}"""
        assertProblem(CoachProblem.KEY_REJECTED) {
            CoachClient.ask(CoachProvider.GROQ, "g", scene, pictures, HttpPost { _, _, _ -> HttpAnswer(401, bad) }, sleep = {})
        }
    }
}
