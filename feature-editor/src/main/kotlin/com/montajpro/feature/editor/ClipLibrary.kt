package com.montajpro.feature.editor

import android.content.Context
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Clips the user keeps for every project, such as an intro, a logo or a favourite sound. Only the
 * address of each file is kept; the files stay where they are on the phone.
 */
class ClipLibrary(context: Context) {
    private val file = File(context.filesDir, "my-clips.json")
    private val lock = Mutex()

    suspend fun all(): List<MediaRef> = lock.withLock { read() }

    /** Adds [media] at the top; a file already kept moves to the top instead. */
    suspend fun add(media: MediaRef): List<MediaRef> = lock.withLock {
        val list = listOf(media) + read().filterNot { it.uri == media.uri }
        write(list.take(MAX_ITEMS))
        list.take(MAX_ITEMS)
    }

    suspend fun remove(uri: String): List<MediaRef> = lock.withLock {
        val list = read().filterNot { it.uri == uri }
        write(list)
        list
    }

    private suspend fun read(): List<MediaRef> = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext emptyList()
        try {
            val array = JSONArray(file.readText())
            (0 until array.length()).mapNotNull { i ->
                val o = array.optJSONObject(i) ?: return@mapNotNull null
                val kind = MediaKind.entries.firstOrNull { it.name == o.optString("kind") } ?: return@mapNotNull null
                MediaRef(
                    uri = o.optString("uri").ifEmpty { return@mapNotNull null },
                    name = o.optString("name"),
                    kind = kind,
                    durationUs = o.optLong("durationUs"),
                    width = o.optInt("width"),
                    height = o.optInt("height"),
                    hasAudio = o.optBoolean("hasAudio"),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private suspend fun write(list: List<MediaRef>) = withContext(Dispatchers.IO) {
        val array = JSONArray()
        for (m in list) {
            array.put(
                JSONObject()
                    .put("uri", m.uri)
                    .put("name", m.name)
                    .put("kind", m.kind.name)
                    .put("durationUs", m.durationUs)
                    .put("width", m.width)
                    .put("height", m.height)
                    .put("hasAudio", m.hasAudio),
            )
        }
        val temp = File(file.parentFile, file.name + ".part")
        temp.writeText(array.toString())
        temp.renameTo(file)
    }

    private companion object {
        const val MAX_ITEMS = 200
    }
}
