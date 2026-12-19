package com.montajpro.core.coach

import com.montajpro.core.codec.Json

/**
 * Plain text questions to the user's chosen service with their own key: translating, writing and
 * suggesting. Uses the same models, waits and fallbacks as the coach.
 */
object AiText {
    const val MAX_TOKENS = 8000

    fun claude(key: String, system: String, user: String): CoachCall {
        val body = linkedMapOf<String, Any?>(
            "model" to CoachClient.CLAUDE_MODEL,
            "max_tokens" to MAX_TOKENS,
            "fallbacks" to "default",
            "system" to system,
            "output_config" to mapOf("effort" to "low"),
            "messages" to listOf(mapOf("role" to "user", "content" to user)),
        )
        val headers = linkedMapOf(
            "x-api-key" to key,
            "anthropic-version" to CoachClient.CLAUDE_VERSION,
            "anthropic-beta" to CoachClient.CLAUDE_BETA,
            "content-type" to "application/json",
        )
        return CoachCall(CoachClient.CLAUDE_URL, headers, Json.write(body))
    }

    fun gemini(key: String, model: String, system: String, user: String, json: Boolean): CoachCall {
        val body = linkedMapOf<String, Any?>(
            "systemInstruction" to mapOf("parts" to listOf(mapOf("text" to system))),
            "contents" to listOf(mapOf("role" to "user", "parts" to listOf(mapOf("text" to user)))),
        )
        if (json) body["generationConfig"] = mapOf("responseMimeType" to "application/json")
        return CoachCall(CoachClient.geminiUrl(model), linkedMapOf("x-goog-api-key" to key, "content-type" to "application/json"), Json.write(body))
    }

    fun groq(key: String, model: String, system: String, user: String, json: Boolean): CoachCall {
        val body = linkedMapOf<String, Any?>(
            "model" to model,
            "max_completion_tokens" to MAX_TOKENS,
            "messages" to listOf(mapOf("role" to "system", "content" to system), mapOf("role" to "user", "content" to user)),
        )
        if (json) body["response_format"] = mapOf("type" to "json_object")
        return CoachCall(CoachClient.GROQ_URL, linkedMapOf("authorization" to "Bearer $key", "content-type" to "application/json"), Json.write(body))
    }

    /** The answer's text. Throws [CoachException] for every failure. */
    fun ask(
        provider: CoachProvider,
        key: String,
        system: String,
        user: String,
        http: HttpPost,
        json: Boolean = false,
        sleep: (Long) -> Unit = Thread::sleep,
    ): String = when (provider) {
        CoachProvider.CLAUDE -> CoachClient.readClaude(CoachClient.withRetries(sleep) { CoachClient.send(http, claude(key, system, user)) })
        CoachProvider.GEMINI -> {
            var last: CoachException? = null
            var result: String? = null
            for (model in CoachClient.GEMINI_MODELS) {
                val answer = CoachClient.withRetries(sleep) { CoachClient.send(http, gemini(key, model, system, user, json)) }
                val problem = CoachClient.failure(CoachProvider.GEMINI, answer)
                if (problem == null) {
                    result = CoachClient.readGemini(answer)
                    break
                }
                last = problem
                if (!(answer.code == 404 || answer.code >= 500 || answer.code == 429)) throw problem
            }
            result ?: throw (last ?: CoachException(CoachProblem.BUSY, "no model"))
        }
        CoachProvider.GROQ -> {
            var last: CoachException? = null
            var result: String? = null
            for (model in CoachClient.GROQ_MODELS) {
                var answer = CoachClient.send(http, groq(key, model, system, user, json))
                for (wait in CoachClient.RETRY_WAITS_MS) {
                    if (!CoachClient.groqRetries(answer)) break
                    sleep(wait)
                    answer = CoachClient.send(http, groq(key, model, system, user, json))
                }
                val problem = CoachClient.failure(CoachProvider.GROQ, answer)
                if (problem == null) {
                    result = CoachClient.readGroq(answer)
                    break
                }
                last = problem
                if (!CoachClient.groqRetries(answer) && answer.code != 404) throw problem
            }
            result ?: throw (last ?: CoachException(CoachProblem.BUSY, "no model"))
        }
    }

    /** The JSON in an answer, with any code fence or words around it taken off. */
    fun json(text: String): Any? {
        val t = text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        runCatching { return Json.parse(t) }
        val start = t.indexOfFirst { it == '[' || it == '{' }
        val end = t.indexOfLast { it == ']' || it == '}' }
        if (start < 0 || end <= start) throw CoachException(CoachProblem.UNREADABLE, "no json")
        return runCatching { Json.parse(t.substring(start, end + 1)) }.getOrElse { throw CoachException(CoachProblem.UNREADABLE, "bad json") }
    }
}
