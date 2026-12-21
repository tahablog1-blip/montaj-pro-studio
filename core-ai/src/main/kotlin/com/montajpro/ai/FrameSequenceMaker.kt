package com.montajpro.ai

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.montajpro.core.model.US_PER_SECOND
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** How many pictures came out, and their size. */
data class FrameSequenceResult(val width: Int, val height: Int, val frames: Int, val durationMs: Long)

/**
 * Turns a finished video into numbered JPEG pictures, packed in one ZIP file, for editors and
 * animators that work picture by picture.
 */
@Singleton
class FrameSequenceMaker @Inject constructor(@ApplicationContext private val context: Context) {

    suspend fun make(video: File, zip: File, framesPerSecond: Int, onProgress: (Int) -> Unit = {}): FrameSequenceResult =
        withContext(Dispatchers.IO) {
            val lengthUs = durationUs(video)
            if (lengthUs <= 0) throw IOException("The video has no length")
            val rate = framesPerSecond.coerceIn(1, 60)
            // Kept to a size a phone can pack and share.
            val endUs = minOf(lengthUs, MOST_FRAMES * US_PER_SECOND / rate)
            val stepUs = US_PER_SECOND / rate
            var width = 0
            var height = 0
            var count = 0
            var lastUs = 0L
            ZipOutputStream(zip.outputStream().buffered()).use { out ->
                VideoFrames(context, Uri.fromFile(video)).read(0, endUs, stepUs) { timeUs, picture ->
                    width = picture.width
                    height = picture.height
                    val pixels = IntArray(width * height)
                    for (y in 0 until height) for (x in 0 until width) pixels[y * width + x] = picture.rgb(x, y) or (0xFF shl 24)
                    val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
                    count++
                    out.putNextEntry(ZipEntry("frame_${count.toString().padStart(5, '0')}.jpg"))
                    bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                    out.closeEntry()
                    bitmap.recycle()
                    lastUs = timeUs
                    onProgress((timeUs * 100 / endUs).toInt().coerceIn(0, 99))
                    true
                }
            }
            if (count == 0) throw IOException("No pictures could be read from the video")
            onProgress(100)
            FrameSequenceResult(width, height, count, (lastUs + stepUs) / 1000)
        }

    private fun durationUs(video: File): Long {
        val retriever = android.media.MediaMetadataRetriever()
        return try {
            retriever.setDataSource(video.absolutePath)
            (retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) * 1000
        } finally {
            retriever.release()
        }
    }

    companion object {
        /** The most pictures one export makes. */
        const val MOST_FRAMES = 900L
        private const val JPEG_QUALITY = 90
    }
}
