package com.montajpro.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Copies the sound of a video, from [fromUs] until [toUs], into an .m4a file without re-encoding it.
 * Works when the sound is AAC, which is what phones record; anything else returns false.
 */
@Singleton
class AudioExtractor @Inject constructor(@ApplicationContext private val context: Context) {

    suspend fun extract(source: Uri, fromUs: Long, toUs: Long, output: File): Boolean = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(context, source, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == MIME_AAC
            } ?: return@withContext false
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val mux = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mux
            val outTrack = mux.addTrack(format)
            mux.start()
            extractor.seekTo(fromUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            val size = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(MIN_BUFFER)
            } else {
                MIN_BUFFER
            }
            val buffer = ByteBuffer.allocate(size)
            val info = MediaCodec.BufferInfo()
            var wrote = false
            while (true) {
                ensureActive()
                buffer.clear()
                val read = extractor.readSampleData(buffer, 0)
                if (read < 0) break
                val time = extractor.sampleTime
                if (time > toUs) break
                if (time >= fromUs - SLACK_US) {
                    info.set(0, read, (time - fromUs).coerceAtLeast(0), MediaCodec.BUFFER_FLAG_KEY_FRAME)
                    mux.writeSampleData(outTrack, buffer, info)
                    wrote = true
                }
                if (!extractor.advance()) break
            }
            mux.stop()
            wrote
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            false
        } finally {
            runCatching { muxer?.release() }
            extractor.release()
        }
    }.also { ok -> if (!ok) output.delete() }

    private companion object {
        const val MIME_AAC = "audio/mp4a-latm"
        const val MIN_BUFFER = 256 * 1024
        const val SLACK_US = 30_000L
    }
}
