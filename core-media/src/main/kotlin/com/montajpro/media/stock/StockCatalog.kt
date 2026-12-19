package com.montajpro.media.stock

import android.util.Log
import com.montajpro.core.codec.JsonFormatException
import com.montajpro.core.library.NasaLibrary
import com.montajpro.core.library.Openverse
import com.montajpro.core.library.StockItem
import com.montajpro.core.library.StockPage
import com.montajpro.core.library.StockProvider
import com.montajpro.core.library.StockType
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Searches the free services and lists the files of a work. */
@Singleton
class StockCatalog @Inject constructor(private val http: StockHttp) {

    suspend fun search(
        provider: StockProvider,
        type: StockType,
        query: String,
        page: Int,
        commercialOnly: Boolean,
    ): StockPage = withContext(Dispatchers.IO) {
        val url = when (provider) {
            StockProvider.OPENVERSE -> Openverse.searchUrl(query, type, page, commercialOnly)
            StockProvider.NASA -> NasaLibrary.searchUrl(query, type, page)
        }
        val text = http.bytes(url, MAX_ANSWER).toString(Charsets.UTF_8)
        val result = reading(provider) {
            when (provider) {
                StockProvider.OPENVERSE -> Openverse.parse(text, type)
                StockProvider.NASA -> NasaLibrary.parse(text, type, page)
            }
        }
        // Counts only: the searched words stay out of the log.
        Log.i("StockCatalog", "${provider.name} ${type.name} page $page: ${result.items.size} usable results")
        result
    }

    /** The address to watch or listen to before downloading; null when none can be played. */
    suspend fun previewUrl(item: StockItem): String? =
        item.fileUrl ?: NasaLibrary.previewFile(manifest(item), item.type)

    /** The address of the file to download. */
    suspend fun downloadUrl(item: StockItem): String =
        item.fileUrl ?: NasaLibrary.downloadFile(manifest(item), item.type)
            ?: throw StockException(StockFailure.UNSUPPORTED, "No playable file for ${item.key}")

    /** How large the download would be; null when the server does not say. */
    suspend fun fileSize(item: StockItem): Long? = if (item.sizeBytes > 0) {
        item.sizeBytes
    } else {
        withContext(Dispatchers.IO) { http.size(downloadUrl(item)) }
    }

    private suspend fun manifest(item: StockItem): List<String> = withContext(Dispatchers.IO) {
        val url = item.manifestUrl
            ?: throw StockException(StockFailure.SERVICE, "${item.key} lists no files")
        val text = http.bytes(url, MAX_ANSWER).toString(Charsets.UTF_8)
        reading(item.provider) { NasaLibrary.parseManifest(text) }
    }

    private fun <T> reading(provider: StockProvider, block: () -> T): T = try {
        block()
    } catch (e: JsonFormatException) {
        throw StockException(StockFailure.SERVICE, "${provider.title} sent an unreadable answer", e)
    }

    private companion object {
        const val MAX_ANSWER = 6 * 1024 * 1024
    }
}
