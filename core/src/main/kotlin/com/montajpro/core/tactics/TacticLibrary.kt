package com.montajpro.core.tactics

import com.montajpro.core.codec.Json
import com.montajpro.core.codec.TacticCodec

/** One element of a saved tactic, with when it starts after the tactic's start and how long it lasts. */
data class SavedPiece(val spec: TacticSpec, val offsetUs: Long, val lengthUs: Long)

/** A tactic the user kept in their own library, to put into any project or board again. */
data class SavedTactic(
    val id: String,
    val name: String,
    val savedAtMs: Long,
    val pieces: List<SavedPiece>,
) {
    val lengthUs: Long get() = pieces.maxOfOrNull { it.offsetUs + it.lengthUs } ?: 0L
}

object TacticLibrary {
    const val MAX_NAME = 40
    private const val VERSION = 1

    /**
     * A tactic made of elements given as (start, length, spec) on the timeline: times are kept
     * relative to the earliest of them, so that it can start anywhere.
     */
    fun of(id: String, name: String, savedAtMs: Long, elements: List<Triple<Long, Long, TacticSpec>>): SavedTactic? {
        if (elements.isEmpty()) return null
        val first = elements.minOf { it.first }
        val pieces = elements.sortedBy { it.first }.map { (start, length, spec) ->
            val shift = start - first
            // Keys are kept in the element's own time, so they move with it unchanged.
            SavedPiece(spec, shift, length.coerceAtLeast(1))
        }
        return SavedTactic(id, name.trim().take(MAX_NAME).ifBlank { id }, savedAtMs, pieces)
    }

    fun write(tactic: SavedTactic): String = Json.write(
        mapOf(
            "version" to VERSION,
            "id" to tactic.id,
            "name" to tactic.name,
            "savedAt" to tactic.savedAtMs,
            "pieces" to tactic.pieces.map {
                mapOf("spec" to TacticCodec.spec(it.spec), "offset" to it.offsetUs, "length" to it.lengthUs)
            },
        ),
    )

    /** The tactic in [text], or null when it cannot be read; a damaged piece is left out. */
    fun read(text: String): SavedTactic? {
        val map = runCatching { Json.parse(text) as? Map<*, *> }.getOrNull() ?: return null
        val id = map["id"] as? String ?: return null
        val pieces = (map["pieces"] as? List<*>).orEmpty().mapNotNull { item ->
            val piece = item as? Map<*, *> ?: return@mapNotNull null
            val spec = runCatching { TacticCodec.readSpec(piece["spec"]) }.getOrNull() ?: return@mapNotNull null
            val offset = (piece["offset"] as? Long)?.coerceAtLeast(0) ?: return@mapNotNull null
            val length = (piece["length"] as? Long)?.coerceAtLeast(1) ?: return@mapNotNull null
            SavedPiece(spec, offset, length)
        }
        if (pieces.isEmpty()) return null
        val name = (map["name"] as? String).orEmpty().take(MAX_NAME).ifBlank { id }
        return SavedTactic(id, name, map["savedAt"] as? Long ?: 0L, pieces)
    }
}
