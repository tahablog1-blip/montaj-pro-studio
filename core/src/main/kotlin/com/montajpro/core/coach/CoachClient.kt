package com.montajpro.core.coach

import com.montajpro.core.codec.Json
import java.util.Base64

/** Whose AI writes the reading. The user brings a key of their own for it. */
enum class CoachProvider {
    GEMINI,
    CLAUDE,
    /** Reads text only: it gets the positions found on the phone, without the pictures. */
    GROQ,
}

/** Why a reading could not be had, in terms the user can act on. */
enum class CoachProblem {
    /** The service turned the key down. */
    KEY_REJECTED,
    /** The account has no money or free use left. */
    NO_CREDIT,
    /** Too many requests in a short time. */
    TOO_MANY,
    /** The service is busy or down for now. */
    BUSY,
    /** The service declined to answer this request. */
    REFUSED,
    /** No connection, or it broke off. */
    NETWORK,
    /** An answer came but could not be read. */
    UNREADABLE,
    /** Nothing could be read from the video. */
    NO_VIDEO,
}

/** [detail] is what the service itself said, when it said something, to show the user as it came. */
class CoachException(val problem: CoachProblem, message: String, val detail: String = "") : Exception(message)

data class HttpAnswer(val code: Int, val body: String)

/** Sends one POST. Throws an IOException when there is no connection. */
fun interface HttpPost {
    fun post(url: String, headers: Map<String, String>, body: String): HttpAnswer
}

/** One request, ready to send. */
data class CoachCall(val url: String, val headers: Map<String, String>, val body: String)

/** Builds the requests for each service and reads their answers. No calls are made here. */
object CoachClient {
    const val CLAUDE_URL = "https://api.anthropic.com/v1/messages"
    const val CLAUDE_MODEL = "claude-opus-5-5"
    const val CLAUDE_VERSION = "2026-10-21"
    const val CLAUDE_BETA = "server-side-fallback-2026-07-01"
    const val CLAUDE_MAX_TOKENS = 16000

    /**
     * Tried in order. A model that is gone, overloaded, failing or out of its own free quota moves
     * on to the next; each has its own free quota and its own load.
     */
    val GEMINI_MODELS = listOf("gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite", "gemini-flash-latest")

    /** Waits before trying the same model again after a busy or failing answer, in milliseconds. */
    val RETRY_WAITS_MS = listOf(3_000L, 8_000L)

    const val GROQ_URL = "https://api.groq.com/openai/v1/chat/completions"

    /** Tried in order, like [GEMINI_MODELS]; the smaller model is the fallback when the first is busy. */
    val GROQ_MODELS = listOf("openai/gpt-oss-120b", "openai/gpt-oss-20b")
    const val GROQ_MAX_TOKENS = 16000

    fun geminiUrl(model: String) = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"

    fun claude(key: String, scene: CoachScene, pictures: List<ByteArray>): CoachCall {
        val content = ArrayList<Any?>()
        pictures.forEachIndexed { i, jpeg ->
            content += mapOf("type" to "text", "text" to "صورة ${i + 1}")
            content += mapOf(
                "type" to "image",
                "source" to mapOf("type" to "base64", "media_type" to "image/jpeg", "data" to Base64.getEncoder().encodeToString(jpeg)),
            )
        }
        content += mapOf("type" to "text", "text" to CoachPrompt.user(scene))
        val body = linkedMapOf<String, Any?>(
            "model" to CLAUDE_MODEL,
            "max_tokens" to CLAUDE_MAX_TOKENS,
            "fallbacks" to "default",
            "system" to CoachPrompt.system,
            "output_config" to mapOf(
                "effort" to "medium",
                "format" to mapOf("type" to "json_schema", "schema" to CoachPrompt.claudeSchema()),
            ),
            "messages" to listOf(mapOf("role" to "user", "content" to content)),
        )
        val headers = linkedMapOf(
            "x-api-key" to key,
            "anthropic-version" to CLAUDE_VERSION,
            "anthropic-beta" to CLAUDE_BETA,
            "content-type" to "application/json",
        )
        return CoachCall(CLAUDE_URL, headers, Json.write(body))
    }

    fun gemini(key: String, model: String, scene: CoachScene, pictures: List<ByteArray>, schema: Boolean = true): CoachCall {
        val parts = ArrayList<Any?>()
        pictures.forEachIndexed { i, jpeg ->
            parts += mapOf("text" to "صورة ${i + 1}")
            parts += mapOf("inlineData" to mapOf("mimeType" to "image/jpeg", "data" to Base64.getEncoder().encodeToString(jpeg)))
        }
        parts += mapOf("text" to CoachPrompt.user(scene))
        val body = linkedMapOf<String, Any?>(
            "systemInstruction" to mapOf("parts" to listOf(mapOf("text" to CoachPrompt.system))),
            "contents" to listOf(mapOf("role" to "user", "parts" to parts)),
            // Without the schema the shape is still asked for in the prompt; kept for a model that fails on it.
            "generationConfig" to if (schema) {
                mapOf("responseMimeType" to "application/json", "responseSchema" to CoachPrompt.geminiSchema())
            } else {
                mapOf("responseMimeType" to "application/json")
            },
        )
        val headers = linkedMapOf("x-goog-api-key" to key, "content-type" to "application/json")
        return CoachCall(geminiUrl(model), headers, Json.write(body))
    }

    /** Groq's OpenAI-style chat request. Pictures are not sent: these models read text only. */
    fun groq(key: String, model: String, scene: CoachScene): CoachCall {
        val body = linkedMapOf<String, Any?>(
            "model" to model,
            "max_completion_tokens" to GROQ_MAX_TOKENS,
            "messages" to listOf(
                mapOf("role" to "system", "content" to CoachPrompt.systemTextOnly),
                mapOf("role" to "user", "content" to CoachPrompt.user(scene)),
            ),
            // Strict mode decodes to the schema, which already lists every field and closes every object.
            "response_format" to mapOf(
                "type" to "json_schema",
                "json_schema" to mapOf("name" to "reading", "strict" to true, "schema" to CoachPrompt.claudeSchema()),
            ),
        )
        val headers = linkedMapOf("authorization" to "Bearer $key", "content-type" to "application/json")
        return CoachCall(GROQ_URL, headers, Json.write(body))
    }

    /** The text of Groq's answer, or a [CoachException]. */
    fun readGroq(answer: HttpAnswer): String {
        failure(CoachProvider.GROQ, answer)?.let { throw it }
        val root = parseOrThrow(answer.body)
        val choice = (root["choices"] as? List<*>)?.firstOrNull() as? Map<*, *>
            ?: throw CoachException(CoachProblem.UNREADABLE, "no choice")
        when (choice["finish_reason"]) {
            "content_filter" -> throw CoachException(CoachProblem.REFUSED, "blocked")
            "length" -> throw CoachException(CoachProblem.UNREADABLE, "cut off")
        }
        val text = ((choice["message"] as? Map<*, *>)?.get("content") as? String).orEmpty()
        if (text.isBlank()) throw CoachException(CoachProblem.UNREADABLE, "no text")
        return text
    }

    /** The text of Claude's answer, or a [CoachException]. */
    fun readClaude(answer: HttpAnswer): String {
        failure(CoachProvider.CLAUDE, answer)?.let { throw it }
        val root = parseOrThrow(answer.body)
        when (root["stop_reason"]) {
            "refusal" -> throw CoachException(CoachProblem.REFUSED, "refused")
            "max_tokens" -> throw CoachException(CoachProblem.UNREADABLE, "cut off")
        }
        val text = (root["content"] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }
            .filter { it["type"] == "text" }.joinToString("") { it["text"] as? String ?: "" }
        if (text.isBlank()) throw CoachException(CoachProblem.UNREADABLE, "no text")
        return text
    }

    /** The text of Gemini's answer, or a [CoachException]. */
    fun readGemini(answer: HttpAnswer): String {
        failure(CoachProvider.GEMINI, answer)?.let { throw it }
        val root = parseOrThrow(answer.body)
        if ((root["promptFeedback"] as? Map<*, *>)?.get("blockReason") != null) throw CoachException(CoachProblem.REFUSED, "blocked")
        val candidate = (root["candidates"] as? List<*>)?.firstOrNull() as? Map<*, *>
            ?: throw CoachException(CoachProblem.UNREADABLE, "no candidate")
        when (candidate["finishReason"]) {
            "SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST", "RECITATION" -> throw CoachException(CoachProblem.REFUSED, "blocked")
            "MAX_TOKENS" -> throw CoachException(CoachProblem.UNREADABLE, "cut off")
        }
        val parts = ((candidate["content"] as? Map<*, *>)?.get("parts") as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }
        val text = parts.filter { it["thought"] != true }.joinToString("") { it["text"] as? String ?: "" }
        if (text.isBlank()) throw CoachException(CoachProblem.UNREADABLE, "no text")
        return text
    }

    /** What went wrong, from the status and the error the service sent, or null when it went well. */
    fun failure(provider: CoachProvider, answer: HttpAnswer): CoachException? {
        if (answer.code in 200..299) return null
        val error = runCatching { ((Json.parse(answer.body) as? Map<*, *>)?.get("error") as? Map<*, *>) }.getOrNull()
        val said = (error?.get("message") as? String).orEmpty().trim()
        val kind = listOfNotNull(error?.get("status") as? String, error?.get("type") as? String).joinToString(" ")
        val lower = "$said $kind".lowercase()
        val problem = when {
            answer.code == 401 || answer.code == 403 -> CoachProblem.KEY_REJECTED
            lower.contains("api key") || lower.contains("api_key") -> CoachProblem.KEY_REJECTED
            lower.contains("credit balance") || lower.contains("billing") -> CoachProblem.NO_CREDIT
            // Google's free tier says "quota" both for a minute's limit and for a day's.
            answer.code == 429 && provider != CoachProvider.CLAUDE && (lower.contains("perday") || lower.contains("per day")) -> CoachProblem.NO_CREDIT
            answer.code == 429 -> CoachProblem.TOO_MANY
            answer.code == 529 || answer.code >= 500 -> CoachProblem.BUSY
            else -> CoachProblem.UNREADABLE
        }
        val detail = "${answer.code}${if (kind.isNotBlank()) " $kind" else ""}${if (said.isNotBlank()) ": $said" else ""}"
        return CoachException(problem, "HTTP ${answer.code}: ${said.take(200)}", detail.take(300))
    }

    /**
     * Asks [provider] for a reading of [scene] and its [pictures] (JPEG), through [http]. Throws
     * [CoachException] for every failure, so the caller has one thing to catch.
     */
    fun ask(
        provider: CoachProvider,
        key: String,
        scene: CoachScene,
        pictures: List<ByteArray>,
        http: HttpPost,
        sleep: (Long) -> Unit = Thread::sleep,
    ): CoachReading {
        val text = when (provider) {
            CoachProvider.CLAUDE -> readClaude(withRetries(sleep) { send(http, claude(key, scene, pictures)) })
            CoachProvider.GEMINI -> askGemini(key, scene, pictures, http, sleep)
            CoachProvider.GROQ -> askGroq(key, scene, http, sleep)
        }
        val reading = try {
            CoachReading.parse(text, scene.lengthSeconds)
        } catch (e: Exception) {
            throw CoachException(CoachProblem.UNREADABLE, "bad reading: ${e.message}")
        }
        if (reading.isEmpty) throw CoachException(CoachProblem.UNREADABLE, "empty reading")
        return reading
    }

    /** A busy or failing answer (5xx) is asked again after a wait, up to [RETRY_WAITS_MS]. */
    internal fun withRetries(sleep: (Long) -> Unit, call: () -> HttpAnswer): HttpAnswer {
        var answer = call()
        for (wait in RETRY_WAITS_MS) {
            if (answer.code < 500) break
            sleep(wait)
            answer = call()
        }
        return answer
    }

    /**
     * Each model in turn. A busy or failing model is asked again after a wait, once more without the
     * answer schema, and then the next model is tried; so is one that is gone or out of its quota. A
     * rejected key or anything else the next model would answer the same way stops at once. When
     * every model fails, the last failure is the one reported.
     */
    private fun askGemini(key: String, scene: CoachScene, pictures: List<ByteArray>, http: HttpPost, sleep: (Long) -> Unit): String {
        var last: CoachException? = null
        for (model in GEMINI_MODELS) {
            var answer = withRetries(sleep) { send(http, gemini(key, model, scene, pictures)) }
            if (answer.code >= 500) answer = send(http, gemini(key, model, scene, pictures, schema = false))
            val problem = failure(CoachProvider.GEMINI, answer)
            if (problem == null) {
                try {
                    return readGemini(answer)
                } catch (e: CoachException) {
                    if (e.problem != CoachProblem.UNREADABLE) throw e
                    last = e
                    continue
                }
            }
            last = problem
            val next = answer.code == 404 || answer.code >= 500 || answer.code == 429
            if (!next) throw problem
        }
        throw last ?: CoachException(CoachProblem.BUSY, "no model")
    }

    /**
     * Each Groq model in turn. A busy answer (5xx, or 498 when Groq has no room) or a minute's rate
     * limit is asked again after a wait, then the next model is tried; a day's limit, a rejected key
     * or anything else stops at once.
     */
    private fun askGroq(key: String, scene: CoachScene, http: HttpPost, sleep: (Long) -> Unit): String {
        var last: CoachException? = null
        for (model in GROQ_MODELS) {
            var answer = send(http, groq(key, model, scene))
            for (wait in RETRY_WAITS_MS) {
                if (!groqRetries(answer)) break
                sleep(wait)
                answer = send(http, groq(key, model, scene))
            }
            val problem = failure(CoachProvider.GROQ, answer) ?: return readGroq(answer)
            last = problem
            if (!groqRetries(answer) && answer.code != 404) throw problem
        }
        throw last ?: CoachException(CoachProblem.BUSY, "no model")
    }

    internal fun groqRetries(answer: HttpAnswer): Boolean =
        answer.code >= 498 || (answer.code == 429 && failure(CoachProvider.GROQ, answer)?.problem == CoachProblem.TOO_MANY)

    internal fun send(http: HttpPost, call: CoachCall): HttpAnswer = try {
        http.post(call.url, call.headers, call.body)
    } catch (e: CoachException) {
        throw e
    } catch (e: Exception) {
        throw CoachException(CoachProblem.NETWORK, e.javaClass.simpleName)
    }

    internal fun parseOrThrow(body: String): Map<*, *> =
        runCatching { Json.parse(body) as? Map<*, *> }.getOrNull() ?: throw CoachException(CoachProblem.UNREADABLE, "not JSON")
}
