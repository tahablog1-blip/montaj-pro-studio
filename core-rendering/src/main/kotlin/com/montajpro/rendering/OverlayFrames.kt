package com.montajpro.rendering

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * The pictures of the videos and photos shown over the main video. A video's pictures are read
 * once into the app's files, so that the preview and the export can draw them quickly; until then
 * they are read straight from the video, which is slower.
 */
class OverlayFrames(private val context: Context) {

    private val root get() = File(context.filesDir, "overlay-frames")

    /** Reads the pictures of [media] from [inUs] to [outUs] into the app's files; [onProgress] goes to 100. */
    suspend fun prepare(media: MediaRef, inUs: Long, outUs: Long, onProgress: (Int) -> Unit = {}) = withContext(Dispatchers.IO) {
        if (media.kind != MediaKind.VIDEO) return@withContext
        val folder = folderFor(media)
        if (File(folder, DONE).exists()) return@withContext onProgress(100)
        folder.mkdirs()
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, Uri.parse(media.uri))
            val first = (inUs / FRAME_US).toInt()
            val last = ((minOf(outUs, media.durationUs) - 1) / FRAME_US).toInt()
            for (index in first..last) {
                ensureActive()
                val file = File(folder, "$index.jpg")
                if (file.length() > 0) continue
                val picture = read(retriever, index * FRAME_US, media) ?: continue
                // Written aside first, so the preview never reads half a picture.
                val part = File(folder, "$index.part")
                part.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
                picture.recycle()
                part.renameTo(file)
                onProgress(((index - first + 1) * 100 / (last - first + 1)).coerceAtMost(99))
            }
            File(folder, DONE).writeText("$first-$last")
            onProgress(100)
        } catch (e: RuntimeException) {
            throw IOException("Cannot read the video", e)
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** Opens a reader for one overlay; close it when the drawing is done. */
    fun reader(media: MediaRef): Reader = Reader(media)

    inner class Reader(private val media: MediaRef) {
        private var shownIndex = -1
        private var shown: Bitmap? = null
        private var still: Bitmap? = null
        private var retriever: MediaMetadataRetriever? = null
        private val folder = folderFor(media)

        /** The picture at [sourceUs] in the video, or the photo; null when it cannot be read. */
        fun at(sourceUs: Long): Bitmap? {
            if (media.kind == MediaKind.IMAGE) return still ?: decodeStill()?.also { still = it }
            val index = (sourceUs.coerceAtLeast(0) / FRAME_US).toInt()
            if (index == shownIndex && shown != null) return shown
            val file = File(folder, "$index.jpg")
            val picture = if (file.length() > 0) {
                BitmapFactory.decodeFile(file.absolutePath)
            } else {
                val source = retriever ?: runCatching {
                    MediaMetadataRetriever().apply { setDataSource(context, Uri.parse(media.uri)) }
                }.getOrNull()?.also { retriever = it }
                source?.let { runCatching { read(it, index * FRAME_US, media) }.getOrNull() }
            } ?: return shown
            shown?.recycle()
            shown = picture
            shownIndex = index
            return picture
        }

        fun close() {
            shown?.recycle()
            still?.recycle()
            shown = null
            still = null
            runCatching { retriever?.release() }
            retriever = null
        }

        private fun decodeStill(): Bitmap? = runCatching {
            val uri = Uri.parse(media.uri)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= STILL_SIDE) sample *= 2
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        }.getOrNull()
    }

    private fun read(retriever: MediaMetadataRetriever, timeUs: Long, media: MediaRef): Bitmap? {
        val (width, height) = sizeFor(media.width, media.height)
        val picture = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && width > 0) {
            retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST, width, height)
        } else {
            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
        } ?: return null
        val longest = maxOf(picture.width, picture.height)
        if (longest <= LONGEST) return picture
        val scale = LONGEST / longest.toFloat()
        val smaller = Bitmap.createScaledBitmap(picture, (picture.width * scale).roundToInt(), (picture.height * scale).roundToInt(), true)
        if (smaller !== picture) picture.recycle()
        return smaller
    }

    private fun sizeFor(width: Int, height: Int): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 0 to 0
        val scale = minOf(1f, LONGEST / maxOf(width, height).toFloat())
        return (width * scale).roundToInt().coerceAtLeast(2) to (height * scale).roundToInt().coerceAtLeast(2)
    }

    private fun folderFor(media: MediaRef) = File(root, media.uri.hashCode().toUInt().toString() + "-" + media.durationUs)

    companion object {
        const val FRAME_RATE = 25
        private const val FRAME_US = 1_000_000L / FRAME_RATE
        private const val LONGEST = 720
        private const val STILL_SIDE = 1440
        private const val QUALITY = 88
        private const val DONE = "done"
    }
}
