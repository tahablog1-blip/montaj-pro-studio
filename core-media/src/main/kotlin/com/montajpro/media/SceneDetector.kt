package com.montajpro.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.montajpro.core.analysis.SceneCuts
import com.montajpro.core.model.MediaRef
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Looks through a stretch of a video for the moments at which the shot changes. */
class SceneDetector @Inject constructor(@ApplicationContext private val context: Context) {

    /**
     * Reads frames of [media] between [fromUs] and [toUs] of the source. [sourceAt] turns a moment of
     * the clip into a moment of the source, so speed changes are followed. Returns moments of the clip.
     */
    suspend fun cuts(
        media: MediaRef,
        durationUs: Long,
        sourceAt: (Long) -> Long,
        onProgress: (Int) -> Unit = {},
    ): List<Long> {
        val (times, histograms) = sample(media, durationUs, sourceAt, onProgress)
        return if (times.size == histograms.size) SceneCuts.find(times, histograms) else emptyList()
    }

    /**
     * How much the picture of [media] changes from one read frame to the next, 0..1, at moments of
     * the clip. Fast play moves the colours around; a still shot hardly changes them.
     */
    suspend fun motion(
        media: MediaRef,
        durationUs: Long,
        sourceAt: (Long) -> Long,
        onProgress: (Int) -> Unit = {},
    ): List<Pair<Long, Float>> {
        val (times, histograms) = sample(media, durationUs, sourceAt, onProgress)
        return (1 until histograms.size).map { times[it] to SceneCuts.difference(histograms[it - 1], histograms[it]) }
    }

    private suspend fun sample(
        media: MediaRef,
        durationUs: Long,
        sourceAt: (Long) -> Long,
        onProgress: (Int) -> Unit,
    ): Pair<List<Long>, List<FloatArray>> = withContext(Dispatchers.IO) {
        val step = stepFor(durationUs)
        val retriever = MediaMetadataRetriever()
        val times = mutableListOf<Long>()
        val histograms = mutableListOf<FloatArray>()
        try {
            retriever.setDataSource(context, Uri.parse(media.uri))
            var at = 0L
            while (at <= durationUs) {
                ensureActive()
                frame(retriever, sourceAt(at))?.let { bitmap ->
                    val pixels = IntArray(bitmap.width * bitmap.height)
                    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                    bitmap.recycle()
                    times += at
                    histograms += SceneCuts.histogram(pixels)
                }
                onProgress((at * 100 / durationUs.coerceAtLeast(1)).toInt().coerceIn(0, 99))
                at += step
            }
        } catch (e: RuntimeException) {
            times.clear()
            histograms.clear()
        } finally {
            runCatching { retriever.release() }
        }
        times to histograms
    }

    private fun frame(retriever: MediaMetadataRetriever, sourceUs: Long): Bitmap? {
        val option = MediaMetadataRetriever.OPTION_CLOSEST
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(sourceUs, option, SIZE, SIZE)
        } else {
            retriever.getFrameAtTime(sourceUs, option)?.let { full ->
                Bitmap.createScaledBitmap(full, SIZE, SIZE * full.height / full.width.coerceAtLeast(1), false)
                    .also { if (it !== full) full.recycle() }
            }
        }
    }

    companion object {
        private const val SIZE = 48

        /** A quarter of a second, wider on long clips so no clip takes more than about 600 frames. */
        fun stepFor(durationUs: Long): Long = maxOf(250_000L, durationUs / 600)
    }
}
