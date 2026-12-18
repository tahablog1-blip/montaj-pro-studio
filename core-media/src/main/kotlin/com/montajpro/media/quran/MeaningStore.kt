package com.montajpro.media.quran

import android.content.Context
import android.util.Log
import com.montajpro.core.quran.MeaningBook
import com.montajpro.media.stock.StockException
import com.montajpro.media.stock.StockFailure
import com.montajpro.media.stock.StockHttp
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/**
 * The meanings of the ayat, one file for each surah and book, fetched once when the user asks for
 * them under a video and kept on the device after that.
 */
@Singleton
class MeaningStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val http: StockHttp,
) {
    private fun file(book: MeaningBook, surah: Int) = File(File(File(context.filesDir, FOLDER), book.id), "$surah.json")

    fun has(book: MeaningBook, surah: Int): Boolean = file(book, surah).length() > 0

    /** The meaning of every ayah of [surah] by its number in the surah. Throws [StockException]. */
    suspend fun surah(book: MeaningBook, surah: Int): Map<Int, String> = withContext(Dispatchers.IO) {
        val file = file(book, surah)
        if (file.length() > 0) {
            runCatching { parse(file.readText()) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return@withContext it }
            file.delete()
        }
        val body = http.bytes("$SERVICE/surah/$surah/${book.id}", MAX_BYTES).decodeToString()
        val meanings = try {
            parse(body)
        } catch (e: JSONException) {
            throw StockException(StockFailure.SERVICE, "Unreadable meanings of $surah in ${book.id}", e)
        }
        if (meanings.isEmpty()) throw StockException(StockFailure.SERVICE, "No meanings of $surah in ${book.id}")
        try {
            val folder = file.parentFile!!
            if (!folder.mkdirs() && !folder.isDirectory) throw IOException("Cannot create ${folder.path}")
            val part = File(folder, "${file.name}.part")
            part.writeText(body)
            if (!part.renameTo(file)) throw IOException("Cannot name ${part.path}")
        } catch (e: IOException) {
            // The meanings are still used this once; they are fetched again next time.
            Log.w(TAG, "Could not keep the meanings of $surah", e)
        }
        meanings
    }

    private fun parse(json: String): Map<Int, String> {
        val ayahs = JSONObject(json).getJSONObject("data").getJSONArray("ayahs")
        return (0 until ayahs.length()).associate {
            val ayah = ayahs.getJSONObject(it)
            ayah.getInt("numberInSurah") to ayah.getString("text")
        }
    }

    private companion object {
        const val TAG = "MeaningStore"
        const val FOLDER = "quran-meanings"
        const val SERVICE = "https://api.alquran.cloud/v1"

        /** The longest surah's longest explanation is well under this. */
        const val MAX_BYTES = 8 * 1024 * 1024
    }
}
