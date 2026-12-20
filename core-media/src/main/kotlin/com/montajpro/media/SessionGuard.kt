package com.montajpro.media

import android.content.Context

/**
 * Remembers which project is open in the editor. The mark is taken away when the editor closes
 * normally, so a mark found at the next start means the app was closed suddenly while editing,
 * and the project can be offered again. The project itself is saved as it changes.
 */
object SessionGuard {
    private const val PREFS = "session_guard"
    private const val KEY_OPEN = "open"
    private const val KEY_NAME = "name"

    fun opened(context: Context, projectId: String, name: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_OPEN, projectId).putString(KEY_NAME, name).apply()
    }

    fun closed(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_OPEN).remove(KEY_NAME).apply()
    }

    /** The project open when the app last stopped without closing the editor, with its name. */
    fun interrupted(context: Context): Pair<String, String>? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = prefs.getString(KEY_OPEN, null) ?: return null
        return id to prefs.getString(KEY_NAME, "").orEmpty()
    }
}
