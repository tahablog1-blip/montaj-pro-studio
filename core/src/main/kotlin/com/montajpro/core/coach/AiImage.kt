package com.montajpro.core.coach

import com.montajpro.core.codec.Json
import java.util.Base64

/** A picture drawn from a description by Gemini, with the user's own key. */
object AiImage {
    /** Tried in order; a model the key cannot reach answers 404 and the next one is tried. */
    val MODELS = listOf("gemini-3.1-flash-image", "gemini-3.1-flash-lite-image", "gemini-3-pro-image", "gemini-2.5-flash-image")

    enum class Shape(val words: String) {
        TALL("a tall 9:16 portrait picture"),
        WIDE("a wide 16:9 landscape picture"),
        SQUARE("a square 1:1 picture"),
    }

    fun call(key: String, model: String, description: String, shape: Shape): CoachCall {
        val text = "Draw ${shape.words}. No text, letters, logos or watermarks unless asked. $description"
        val body = linkedMapOf<String, Any?>(
            "contents" to listOf(mapOf("role" to "user", "parts" to listOf(mapOf("text" to text)))),
            "generationConfig" to mapOf("responseModalities" to listOf("TEXT", "IMAGE")),
        )
        return CoachCall(CoachClient.geminiUrl(model), linkedMapOf("x-goog-api-key" to key, "content-type" to "application/json"), Json.write(body))
    }

    /** The final picture's bytes, skipping the model's draft pictures. */
    fun read(answer: HttpAnswer): ByteArray {
        val root = CoachClient.parseOrThrow(answer.body)
        val candidates = root["candidates"] as? List<*>
        if (candidates.isNullOrEmpty()) throw CoachException(CoachProblem.REFUSED, "no candidates")
        val parts = ((candidates.first() as? Map<*, *>)?.get("content") as? Map<*, *>)?.get("parts") as? List<*>
        val picture = parts.orEmpty().filterIsInstance<Map<*, *>>()
            .filter { it["thought"] != true }
            .mapNotNull { (it["inlineData"] ?: it["inline_data"]) as? Map<*, *> }
            .lastOrNull { (it["data"] as? String)?.isNotEmpty() == true }
            ?: throw CoachException(CoachProblem.REFUSED, "no picture")
        return runCatching { Base64.getDecoder().decode(picture["data"] as String) }
            .getOrElse { throw CoachException(CoachProblem.UNREADABLE, "bad picture") }
    }

    fun draw(key: String, description: String, shape: Shape, http: HttpPost, sleep: (Long) -> Unit = Thread::sleep): ByteArray {
        var last: CoachException? = null
        for (model in MODELS) {
            val answer = CoachClient.withRetries(sleep) { CoachClient.send(http, call(key, model, description, shape)) }
            val problem = CoachClient.failure(CoachProvider.GEMINI, answer)
            if (problem == null) return read(answer)
            last = problem
            if (!(answer.code == 404 || answer.code >= 500 || answer.code == 429)) throw problem
        }
        throw last ?: CoachException(CoachProblem.BUSY, "no model")
    }
}
