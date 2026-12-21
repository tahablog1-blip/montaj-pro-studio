package com.montajpro.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.montajpro.core.model.MediaRef
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Makes a silent copy of part of a video that plays backwards, or forwards then backwards
 * (a boomerang). The pictures are read on the phone and written again with its own encoder.
 */
class ReverseVideo @Inject constructor(@ApplicationContext private val context: Context) {

    /** Writes the copy into the app's files and returns it; [onProgress] goes from 0 to 100. */
    suspend fun make(
        media: MediaRef,
        inUs: Long,
        outUs: Long,
        boomerang: Boolean,
        onProgress: (Int) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        val endUs = minOf(outUs, inUs + MOST_US)
        if (endUs - inUs < FRAME_US * 2) throw IOException("The part is too short")
        val folder = File(context.filesDir, "reversed").apply { mkdirs() }
        val name = "${if (boomerang) "boomerang" else "reverse"}-${(media.uri + inUs + endUs).hashCode().toUInt()}.mp4"
        val output = File(folder, name)
        if (output.length() > 0) return@withContext output.also { onProgress(100) }

        val work = File(context.cacheDir, "reverse-${System.nanoTime()}").apply { mkdirs() }
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, Uri.parse(media.uri))
            val times = generateSequence(inUs) { it + FRAME_US }.takeWhile { it < endUs }.toList()
            var size: Pair<Int, Int>? = null
            times.forEachIndexed { index, timeUs ->
                ensureActive()
                val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: if (index == 0) throw IOException("No picture at the start") else return@forEachIndexed
                val target = size ?: sizeFor(frame.width, frame.height).also { size = it }
                val scaled = Bitmap.createScaledBitmap(frame, target.first, target.second, true)
                File(work, "$index.jpg").outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
                if (scaled !== frame) scaled.recycle()
                frame.recycle()
                onProgress(index * READ_SHARE / times.size)
            }
            val read = times.indices.map { File(work, "$it.jpg") }.filter { it.exists() }
            val order = if (boomerang) read + read.reversed().drop(1) else read.reversed()
            val (width, height) = size ?: throw IOException("No pictures")
            val partial = File(folder, "$name.part").apply { delete() }
            val writer = FrameVideoWriter.open(partial, width, height, width to height, FRAME_RATE)
            try {
                val pixels = IntArray(width * height)
                order.forEachIndexed { index, file ->
                    ensureActive()
                    val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return@forEachIndexed
                    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
                    bitmap.recycle()
                    writer.put(pixels, index * FRAME_US)
                    onProgress(READ_SHARE + index * (100 - READ_SHARE) / order.size)
                }
                writer.finish()
            } catch (e: Exception) {
                partial.delete()
                throw e
            } finally {
                writer.release()
            }
            if (!partial.renameTo(output)) throw IOException("Cannot keep ${output.name}")
            onProgress(100)
            output
        } finally {
            runCatching { retriever.release() }
            work.deleteRecursively()
        }
    }

    private fun sizeFor(width: Int, height: Int): Pair<Int, Int> {
        val scale = minOf(1f, LONGEST / maxOf(width, height).toFloat())
        fun even(value: Float) = ((value.roundToInt() + 1) / 2 * 2).coerceAtLeast(2)
        return even(width * scale) to even(height * scale)
    }

    companion object {
        /** The longest part that is turned around, so the work stays short on a phone. */
        const val MOST_US = 15_000_000L
        private const val FRAME_RATE = 25
        private const val FRAME_US = 1_000_000L / FRAME_RATE
        private const val LONGEST = 1080
        private const val QUALITY = 90
        private const val READ_SHARE = 70
    }
}
