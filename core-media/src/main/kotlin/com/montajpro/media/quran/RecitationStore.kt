package com.montajpro.media.quran

import android.content.Context
import android.media.MediaExtractor
import android.net.Uri
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.quran.Reciter
import com.montajpro.media.stock.StockException
import com.montajpro.media.stock.StockFailure
import com.montajpro.media.stock.StockHttp
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * The recitation files kept on the device: a folder for each reciter, a file for each ayah, named by
 * the ayah's place among all 6236. A file only gets its name once it has arrived whole, so whatever
 * is here can be played, and an interrupted download carries on where it stopped.
 */
@Singleton
class RecitationStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val http: StockHttp,
) {
    private val root: File get() = File(context.filesDir, FOLDER)

    private fun folder(reciter: Reciter) = File(root, reciter.id)

    private fun file(reciter: Reciter, number: Int) = File(folder(reciter), "$number$SUFFIX")

    fun has(reciter: Reciter, number: Int): Boolean = file(reciter, number).length() > 0

    /** The places among all ayat that are on the device, from one listing of the folder. */
    fun downloaded(reciter: Reciter): Set<Int> = folder(reciter).listFiles().orEmpty()
        .filter { it.name.endsWith(SUFFIX) && it.length() > 0 }
        .mapNotNull { it.name.removeSuffix(SUFFIX).toIntOrNull() }
        .toSet()

    /** The room the reciter's files take. */
    fun size(reciter: Reciter): Long = folder(reciter).listFiles().orEmpty().sumOf { it.length() }

    fun freeBytes(): Long = context.filesDir.usableSpace

    fun delete(reciter: Reciter, numbers: Iterable<Int>) {
        numbers.forEach { file(reciter, it).delete() }
    }

    fun deleteAll(reciter: Reciter) {
        folder(reciter).deleteRecursively()
    }

    /** Fetches one ayah, unless it is here already. Throws [StockException] when it cannot. */
    suspend fun fetch(reciter: Reciter, number: Int) = withContext(Dispatchers.IO) {
        if (has(reciter, number)) return@withContext
        val folder = folder(reciter)
        if (!folder.mkdirs() && !folder.isDirectory) {
            throw StockException(StockFailure.STORAGE, "Cannot create ${folder.path}")
        }
        val url = reciter.url(number)
        // A name of its own: two downloads may be after the same ayah at once.
        val part = File(folder, "$number.${UUID.randomUUID()}.part")
        val connection = http.open(url)
        try {
            val expected = connection.contentLengthLong
            var received = 0L
            try {
                val input = connection.inputStream
                FileOutputStream(part).use { out ->
                    http.read(input, url) { buffer, count ->
                        received += count
                        if (received > MAX_BYTES) throw StockException(StockFailure.TOO_LARGE, "Ayah file too large")
                        out.write(buffer, 0, count)
                    }
                }
            } catch (e: StockException) {
                throw e
            } catch (e: IOException) {
                throw StockException(StockFailure.STORAGE, "Cannot store $number", e)
            }
            if (expected > 0 && received != expected) throw StockException(StockFailure.OFFLINE, "Download cut short")
            // The server's content type cannot be relied on, so the file itself is looked at.
            if (!isMp3(part)) throw StockException(StockFailure.UNSUPPORTED, "Not an MP3: $url")
            if (!part.renameTo(file(reciter, number)) && !has(reciter, number)) {
                throw StockException(StockFailure.STORAGE, "Cannot name ${part.path}")
            }
        } finally {
            connection.disconnect()
            part.delete()
        }
    }

    /**
     * What the timeline needs to know about a downloaded ayah. Its length is counted frame by frame,
     * because the length an MP3 states about itself can be a guess, and over many ayat the words on
     * screen would drift away from the voice.
     */
    suspend fun media(reciter: Reciter, number: Int, name: String): MediaRef = withContext(Dispatchers.IO) {
        val file = file(reciter, number)
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            if (extractor.trackCount == 0) throw StockException(StockFailure.UNSUPPORTED, "No sound in ${file.name}")
            extractor.selectTrack(0)
            var first = -1L
            var last = 0L
            var frames = 0
            while (true) {
                val time = extractor.sampleTime
                if (time < 0) break
                if (first < 0) first = time
                last = time
                frames++
                if (frames % CHECK_EVERY == 0) ensureActive()
                if (!extractor.advance()) break
            }
            if (frames < 2) throw StockException(StockFailure.UNSUPPORTED, "No sound in ${file.name}")
            val length = last - first + (last - first) / (frames - 1)
            MediaRef(
                uri = Uri.fromFile(file).toString(),
                name = name,
                kind = MediaKind.AUDIO,
                durationUs = length,
                hasAudio = true,
            )
        } catch (e: IOException) {
            // A file that cannot be read is fetched again next time.
            file.delete()
            throw StockException(StockFailure.UNSUPPORTED, "Cannot read ${file.name}", e)
        } finally {
            extractor.release()
        }
    }

    private fun isMp3(file: File): Boolean {
        val head = ByteArray(3)
        val read = file.inputStream().use { it.read(head) }
        if (read < head.size) return false
        val tagged = head.decodeToString() == "ID3"
        val frame = head[0] == 0xFF.toByte() && (head[1].toInt() and 0xE0) == 0xE0
        return tagged || frame
    }

    private companion object {
        const val FOLDER = "recitations"
        const val SUFFIX = ".mp3"

        /** The longest ayah at the highest bitrate is well under this. */
        const val MAX_BYTES = 40L * 1024 * 1024
        const val CHECK_EVERY = 1000
    }
}
