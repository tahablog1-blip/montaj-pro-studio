package com.montajpro.media.stock

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.montajpro.core.library.StockCredit
import com.montajpro.core.library.StockFiles
import com.montajpro.core.library.StockItem
import com.montajpro.core.library.StockType
import com.montajpro.core.model.MediaRef
import com.montajpro.media.GalleryExporter
import com.montajpro.media.MediaProbe
import com.montajpro.media.ProbeResult
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Saves a file of the library into the phone's own gallery or music, under MontajPro, so that it
 * shows in the ordinary tabs and survives the app. Its terms are written down with it.
 */
@Singleton
class StockDownloader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val http: StockHttp,
    private val catalog: StockCatalog,
    private val probe: MediaProbe,
    private val credits: CreditStore,
) {
    /**
     * The downloaded file, ready for the timeline. [onProgress] gets 0..1, or null while the size
     * is unknown. A file that fails or is cancelled is removed again.
     */
    suspend fun download(item: StockItem, onProgress: (Float?) -> Unit): MediaRef = withContext(Dispatchers.IO) {
        onProgress(null)
        val url = catalog.downloadUrl(item)
        val connection = http.open(url)
        var saved: Uri? = null
        var finished = false
        try {
            val total = connection.contentLengthLong
            if (total > MAX_BYTES) throw StockException(StockFailure.TOO_LARGE, "$total bytes")
            val (extension, mime) = StockFiles.format(connection.contentType, url, item.type)
                ?: throw StockException(StockFailure.UNSUPPORTED, "Unexpected ${connection.contentType}")
            val name = StockFiles.name(item.title, extension, item.id)
            val uri = storing { create(item.type, name, mime) }
            saved = uri
            val output = storing {
                context.contentResolver.openOutputStream(uri) ?: throw IOException("Cannot write $name")
            }
            var written = 0L
            output.use { out ->
                http.read(connection.inputStream, url) { buffer, count ->
                    written += count
                    if (written > MAX_BYTES) throw StockException(StockFailure.TOO_LARGE, "$written bytes")
                    storing { out.write(buffer, 0, count) }
                    if (total > 0) onProgress((written.toFloat() / total).coerceIn(0f, 1f))
                }
            }
            if (total > 0 && written < total) throw StockException(StockFailure.OFFLINE, "Download stopped early")
            storing { publish(uri) }
            // The address the gallery tabs use, so that a file picked there later is still known.
            val address = ContentUris.withAppendedId(shared(item.type), ContentUris.parseId(uri))
            val media = (probe.probe(address) as? ProbeResult.Ok)?.media
                ?: throw StockException(StockFailure.UNSUPPORTED, "This device cannot play $name")
            credits.add(StockCredit.of(item, media.uri, System.currentTimeMillis()))
            finished = true
            media
        } finally {
            connection.disconnect()
            if (!finished) saved?.let(::remove)
        }
    }

    /** The same work downloaded earlier and still on the phone. */
    suspend fun existing(item: StockItem): MediaRef? {
        val found = credits.all().lastOrNull { it.key == item.key } ?: return null
        if (!probe.isAvailable(found.uri)) return null
        return (probe.probe(Uri.parse(found.uri)) as? ProbeResult.Ok)?.media
    }

    private fun create(type: StockType, name: String, mime: String): Uri {
        val directory = when (type) {
            StockType.VIDEO -> Environment.DIRECTORY_MOVIES
            StockType.PHOTO -> Environment.DIRECTORY_PICTURES
            else -> Environment.DIRECTORY_MUSIC
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
        }
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, "$directory/${GalleryExporter.ALBUM}")
            values.put(MediaStore.MediaColumns.IS_PENDING, 1)
            val volume = MediaStore.VOLUME_EXTERNAL_PRIMARY
            when (type) {
                StockType.VIDEO -> MediaStore.Video.Media.getContentUri(volume)
                StockType.PHOTO -> MediaStore.Images.Media.getContentUri(volume)
                else -> MediaStore.Audio.Media.getContentUri(volume)
            }
        } else {
            @Suppress("DEPRECATION")
            val folder = File(Environment.getExternalStoragePublicDirectory(directory), GalleryExporter.ALBUM)
            if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Cannot create ${folder.path}")
            @Suppress("DEPRECATION")
            values.put(MediaStore.MediaColumns.DATA, File(folder, name).absolutePath)
            shared(type)
        }
        return context.contentResolver.insert(collection, values) ?: throw IOException("The phone refused $name")
    }

    /** The collections [com.montajpro.media.MediaLibrary] lists. */
    private fun shared(type: StockType): Uri = when (type) {
        StockType.VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        StockType.PHOTO -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        else -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    }

    private fun publish(uri: Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            context.contentResolver.update(uri, values, null, null)
        }
    }

    private fun remove(uri: Uri) {
        try {
            context.contentResolver.delete(uri, null, null)
        } catch (e: Exception) {
            Log.w(TAG, "Could not remove the unfinished $uri", e)
        }
    }

    /** Turns every way a phone refuses a file into one failure. */
    private inline fun <T> storing(block: () -> T): T = try {
        block()
    } catch (e: IOException) {
        throw StockException(StockFailure.STORAGE, "Cannot store the file", e)
    } catch (e: SecurityException) {
        throw StockException(StockFailure.STORAGE, "No permission to store the file", e)
    } catch (e: IllegalArgumentException) {
        throw StockException(StockFailure.STORAGE, "The phone refused the file", e)
    } catch (e: IllegalStateException) {
        throw StockException(StockFailure.STORAGE, "The phone refused the file", e)
    }

    private companion object {
        const val TAG = "StockDownloader"
        const val MAX_BYTES = 400L * 1024 * 1024
    }
}
