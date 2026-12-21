package com.montajpro.core.library

/** Reading values from a parsed answer, where any field may be missing or of another type. */
internal fun Any?.obj(): Map<*, *> = this as? Map<*, *> ?: emptyMap<String, Any>()

internal fun Any?.list(): List<*> = this as? List<*> ?: emptyList<Any>()

internal fun Map<*, *>.text(name: String): String = (this[name] as? String)?.trim().orEmpty()

internal fun Map<*, *>.number(name: String): Long = (this[name] as? Number)?.toLong() ?: 0L
