package com.montajpro.ai

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.montajpro.core.export.GifLimits
import com.montajpro.core.gif.GifEncoder
import com.montajpro.core.model.US_PER_SECOND
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The size of a finished GIF. */
data class GifResult(val width: Int, val height: Int, val durationMs: Long, val frames: Int)

/** Turns a finished video into a looping GIF, on the phone, without sound. */
@Singleton
class GifMaker @Inject constructor(@ApplicationContext private val context: Context) {

    suspend fun make(video: File, gif: File, onProgress: (Int) -> Unit = {}): GifResult = withContext(Dispatchers.IO) {
        val lengthUs = durationUs(video)
        if (lengthUs <= 0) throw IOException("The video has no length")
        val endUs = minOf(lengthUs, GifLimits.MOST_SECONDS * US_PER_SECOND)
        val stepUs = US_PER_SECOND / GifLimits.FRAMES_PER_SECOND
        var encoder: GifEncoder? = null
        var held: IntArray? = null
        var heldUs = 0L
        var width = 0
        var height = 0
        var frames = 0
        var lastUs = 0L
        gif.outputStream().buffered().use { out ->
            VideoFrames(context, Uri.fromFile(video)).read(0, endUs, stepUs) { timeUs, picture ->
                if (encoder == null) {
                    val scale = minOf(1f, GifLimits.LONGEST_SIDE.toFloat() / maxOf(picture.width, picture.height))
                    width = (picture.width * scale).roundToInt().coerceAtLeast(2)
                    height = (picture.height * scale).roundToInt().coerceAtLeast(2)
                    encoder = GifEncoder(out, width, height)
                }
                val pixels = IntArray(width * height)
                for (y in 0 until height) {
                    val sy = (y * picture.height / height).coerceAtMost(picture.height - 1)
                    for (x in 0 until width) {
                        val sx = (x * picture.width / width).coerceAtMost(picture.width - 1)
                        pixels[y * width + x] = picture.rgb(sx, sy) or (0xFF shl 24)
                    }
                }
                // Each frame stays until the next one, so the GIF keeps the video's own timing.
                held?.let { encoder!!.addFrame(it, ((timeUs - heldUs) / 1000).toInt()) }
                held = pixels
                heldUs = timeUs
                lastUs = timeUs
                frames++
                onProgress((timeUs * 100 / endUs).toInt().coerceIn(0, 99))
                true
            }
            val writer = encoder ?: throw IOException("No pictures could be read from the video")
            held?.let { writer.addFrame(it, (stepUs / 1000).toInt()) }
            writer.finish()
        }
        onProgress(100)
        GifResult(width, height, (lastUs + stepUs) / 1000, frames)
    }

    private fun durationUs(video: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(video.absolutePath)
            (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) * 1000
        } finally {
            retriever.release()
        }
    }
}
