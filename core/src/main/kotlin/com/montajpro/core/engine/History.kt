package com.montajpro.core.engine

/**
 * Immutable undo/redo stack. Consecutive pushes that share a [coalesceKey] (a slider drag,
 * a trim gesture) collapse into one undo step until [seal] is called.
 */
data class History<T>(
    val present: T,
    val past: List<T> = emptyList(),
    val future: List<T> = emptyList(),
    private val openKey: String? = null,
    private val limit: Int = 100,
) {
    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()

    fun push(next: T, coalesceKey: String? = null): History<T> {
        if (next == present) return this
        if (coalesceKey != null && coalesceKey == openKey) {
            return copy(present = next, future = emptyList())
        }
        return copy(
            present = next,
            past = (past + present).takeLast(limit),
            future = emptyList(),
            openKey = coalesceKey,
        )
    }

    fun seal(): History<T> = if (openKey == null) this else copy(openKey = null)

    fun undo(): History<T> {
        if (!canUndo) return this
        return copy(present = past.last(), past = past.dropLast(1), future = listOf(present) + future, openKey = null)
    }

    fun redo(): History<T> {
        if (!canRedo) return this
        return copy(present = future.first(), past = past + present, future = future.drop(1), openKey = null)
    }
}
