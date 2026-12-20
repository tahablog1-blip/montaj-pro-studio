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
 * A kept clip: a whole file, or a named part of a video ([inUs] to [outUs]). [stars] 0..5 and
 * [tags] help find it again.
 */
data class LibraryItem(
    val media: MediaRef,
    val name: String = media.name,
    val inUs: Long = 0,
    val outUs: Long = 0,
    val stars: Int = 0,
    val tags: List<String> = emptyList(),
) {
    val isPart: Boolean get() = outUs > inUs
    val lengthUs: Long get() = if (isPart) outUs - inUs else media.durationUs

    /** Two items are the same when they keep the same stretch of the same file. */
    val key: String get() = "${media.uri}#$inUs-$outUs"

    companion object {
        const val MAX_TAGS = 8
        const val MAX_TAG = 24
        const val MAX_NAME = 40

        /** Tags typed with commas or the Arabic comma between them. */
        fun parseTags(text: String): List<String> =
            text.split(',', '،').map { it.trim().take(MAX_TAG) }.filter { it.isNotEmpty() }.distinct().take(MAX_TAGS)
    }
}

/**
 * Clips the user keeps for every project, such as an intro, a logo or a favourite sound. Only the
 * address of each file is kept; the files stay where they are on the phone.
 */
class ClipLibrary(context: Context) {
    private val file = File(context.filesDir, "my-clips.json")
    private val lock = Mutex()

    suspend fun all(): List<LibraryItem> = lock.withLock { read() }

    /** Adds [item] at the top; the same stretch already kept moves to the top instead. */
    suspend fun add(item: LibraryItem): List<LibraryItem> = lock.withLock {
        val list = (listOf(item) + read().filterNot { it.key == item.key }).take(MAX_ITEMS)
        write(list)
        list
    }

    /** Replaces the kept item with the same stretch, where it is. */
    suspend fun update(item: LibraryItem): List<LibraryItem> = lock.withLock {
        val list = read().map { if (it.key == item.key) item else it }
        write(list)
        list
    }

    suspend fun remove(key: String): List<LibraryItem> = lock.withLock {
        val list = read().filterNot { it.key == key }
        write(list)
        list
    }

    private suspend fun read(): List<LibraryItem> = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext emptyList()
        try {
            val array = JSONArray(file.readText())
            (0 until array.length()).mapNotNull { i ->
                val o = array.optJSONObject(i) ?: return@mapNotNull null
                val kind = MediaKind.entries.firstOrNull { it.name == o.optString("kind") } ?: return@mapNotNull null
                val media = MediaRef(
                    uri = o.optString("uri").ifEmpty { return@mapNotNull null },
                    name = o.optString("name"),
                    kind = kind,
                    durationUs = o.optLong("durationUs"),
                    width = o.optInt("width"),
                    height = o.optInt("height"),
                    hasAudio = o.optBoolean("hasAudio"),
                )
                val tags = o.optJSONArray("tags")?.let { t -> (0 until t.length()).map { t.optString(it) } }.orEmpty()
                LibraryItem(
                    media = media,
                    name = o.optString("title").ifEmpty { media.name }.take(LibraryItem.MAX_NAME),
                    inUs = o.optLong("in").coerceAtLeast(0),
                    outUs = o.optLong("out").coerceIn(0, maxOf(media.durationUs, 0)),
                    stars = o.optInt("stars").coerceIn(0, 5),
                    tags = tags.filter { it.isNotBlank() }.take(LibraryItem.MAX_TAGS),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private suspend fun write(list: List<LibraryItem>) = withContext(Dispatchers.IO) {
        val array = JSONArray()
        for (item in list) {
            val m = item.media
            array.put(
                JSONObject()
                    .put("uri", m.uri)
                    .put("name", m.name)
                    .put("kind", m.kind.name)
                    .put("durationUs", m.durationUs)
                    .put("width", m.width)
                    .put("height", m.height)
                    .put("hasAudio", m.hasAudio)
                    .put("title", item.name)
                    .put("in", item.inUs)
                    .put("out", item.outUs)
                    .put("stars", item.stars)
                    .put("tags", JSONArray(item.tags)),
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
