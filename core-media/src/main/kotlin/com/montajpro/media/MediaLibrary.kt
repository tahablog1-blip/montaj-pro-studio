package com.montajpro.media

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.montajpro.core.model.MediaKind
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

data class LibraryItem(
    val uri: String,
    val name: String,
    val kind: MediaKind,
    val durationUs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val albumId: String?,
    val albumName: String?,
)

enum class LibrarySort { NEWEST, OLDEST, NAME, LONGEST, LARGEST }

/** Lists the device media that the granted permissions allow. */
@Singleton
class MediaLibrary @Inject constructor(@ApplicationContext private val context: Context) {

    suspend fun items(kind: MediaKind): List<LibraryItem> = withContext(Dispatchers.IO) {
        val collection: Uri = when (kind) {
            MediaKind.VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            MediaKind.IMAGE -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            MediaKind.AUDIO -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        // Audio has no folder columns before Android 10, images never have a duration.
        val hasAlbums = kind != MediaKind.AUDIO || Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val columns = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.DATE_ADDED)
            if (kind != MediaKind.IMAGE) add("duration")
            if (kind != MediaKind.AUDIO) {
                add("width")
                add("height")
            }
            if (hasAlbums) {
                add("bucket_id")
                add("bucket_display_name")
            }
        }.toTypedArray()

        val result = mutableListOf<LibraryItem>()
        context.contentResolver.query(
            collection,
            columns,
            null,
            null,
            "${MediaStore.MediaColumns.DATE_ADDED} DESC",
        )?.use { cursor ->
            val id = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val name = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val size = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val date = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
            val duration = cursor.getColumnIndex("duration")
            val width = cursor.getColumnIndex("width")
            val height = cursor.getColumnIndex("height")
            val bucket = cursor.getColumnIndex("bucket_id")
            val bucketName = cursor.getColumnIndex("bucket_display_name")
            while (cursor.moveToNext()) {
                currentCoroutineContext().ensureActive()
                result += LibraryItem(
                    uri = ContentUris.withAppendedId(collection, cursor.getLong(id)).toString(),
                    name = cursor.getString(name) ?: "",
                    kind = kind,
                    durationUs = if (duration >= 0) cursor.getLong(duration) * 1000 else 0,
                    width = if (width >= 0) cursor.getInt(width) else 0,
                    height = if (height >= 0) cursor.getInt(height) else 0,
                    sizeBytes = cursor.getLong(size),
                    dateAddedSec = cursor.getLong(date),
                    albumId = if (bucket >= 0) cursor.getString(bucket) else null,
                    albumName = if (bucketName >= 0) cursor.getString(bucketName) else null,
                )
            }
        }
        result
    }
}
