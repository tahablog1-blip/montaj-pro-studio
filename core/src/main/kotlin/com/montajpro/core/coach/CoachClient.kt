package com.montajpro.core.coach

import com.montajpro.core.codec.Json
import java.util.Base64

/** Whose AI writes the reading. The user brings a key of their own for it. */
enum class CoachProvider { GEMINI, CLAUDE }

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

class CoachException(val problem: CoachProblem, message: String) : Exception(message)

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

    /** Tried in order: a model that is not there (404) moves on to the next. */
    val GEMINI_MODELS = listOf("gemini-3.8-flash", "gemini-flash-latest")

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

    fun gemini(key: String, model: String, scene: CoachScene, pictures: List<ByteArray>): CoachCall {
        val parts = ArrayList<Any?>()
        pictures.forEachIndexed { i, jpeg ->
            parts += mapOf("text" to "صورة ${i + 1}")
            parts += mapOf("inlineData" to mapOf("mimeType" to "image/jpeg", "data" to Base64.getEncoder().encodeToString(jpeg)))
        }
        parts += mapOf("text" to CoachPrompt.user(scene))
        val body = linkedMapOf<String, Any?>(
            "systemInstruction" to mapOf("parts" to listOf(mapOf("text" to CoachPrompt.system))),
            "contents" to listOf(mapOf("role" to "user", "parts" to parts)),
            "generationConfig" to mapOf(
                "responseMimeType" to "application/json",
                "responseSchema" to CoachPrompt.geminiSchema(),
            ),
        )
        val headers = linkedMapOf("x-goog-api-key" to key, "content-type" to "application/json")
        return CoachCall(geminiUrl(model), headers, Json.write(body))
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
        val message = runCatching {
            val root = Json.parse(answer.body) as? Map<*, *>
            val error = root?.get("error") as? Map<*, *>
            listOfNotNull(error?.get("message") as? String, error?.get("status") as? String, error?.get("type") as? String).joinToString(" ")
        }.getOrDefault("")
        val lower = message.lowercase()
        val problem = when {
            answer.code == 401 || answer.code == 403 -> CoachProblem.KEY_REJECTED
            lower.contains("api key") || lower.contains("api_key") -> CoachProblem.KEY_REJECTED
            lower.contains("credit balance") || lower.contains("billing") -> CoachProblem.NO_CREDIT
            answer.code == 429 && provider == CoachProvider.GEMINI && (lower.contains("quota") || lower.contains("resource_exhausted")) -> CoachProblem.NO_CREDIT
            answer.code == 429 -> CoachProblem.TOO_MANY
            answer.code == 529 || answer.code >= 500 -> CoachProblem.BUSY
            else -> CoachProblem.UNREADABLE
        }
        return CoachException(problem, "HTTP ${answer.code}: ${message.take(200)}")
    }

    /**
     * Asks [provider] for a reading of [scene] and its [pictures] (JPEG), through [http]. Throws
     * [CoachException] for every failure, so the caller has one thing to catch.
     */
    fun ask(provider: CoachProvider, key: String, scene: CoachScene, pictures: List<ByteArray>, http: HttpPost): CoachReading {
        val text = when (provider) {
            CoachProvider.CLAUDE -> readClaude(send(http, claude(key, scene, pictures)))
            CoachProvider.GEMINI -> {
                var answer: HttpAnswer? = null
                for (model in GEMINI_MODELS) {
                    answer = send(http, gemini(key, model, scene, pictures))
                    if (answer.code != 404) break
                }
                readGemini(answer!!)
            }
        }
        val reading = try {
            CoachReading.parse(text, scene.lengthSeconds)
        } catch (e: Exception) {
            throw CoachException(CoachProblem.UNREADABLE, "bad reading: ${e.message}")
        }
        if (reading.isEmpty) throw CoachException(CoachProblem.UNREADABLE, "empty reading")
        return reading
    }

    private fun send(http: HttpPost, call: CoachCall): HttpAnswer = try {
        http.post(call.url, call.headers, call.body)
    } catch (e: CoachException) {
        throw e
    } catch (e: Exception) {
        throw CoachException(CoachProblem.NETWORK, e.javaClass.simpleName)
    }

    private fun parseOrThrow(body: String): Map<*, *> =
        runCatching { Json.parse(body) as? Map<*, *> }.getOrNull() ?: throw CoachException(CoachProblem.UNREADABLE, "not JSON")
}
