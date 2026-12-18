package com.montajpro.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.montajpro.core.audio.PeakAccumulator
import java.io.File
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Decodes real PCM from a media file and keeps [PEAKS_PER_SECOND] peaks, cached on disk. */
class WaveformExtractor(private val context: Context) {

    private val cacheDir = File(context.cacheDir, "waveforms")
    private val oneAtATime = Mutex()

    /** Peaks 0..100, or null when the file has no decodable audio. */
    suspend fun peaks(uri: String): ByteArray? = withContext(Dispatchers.IO) {
        oneAtATime.withLock {
            val cached = File(cacheDir, hash(uri) + ".peaks")
            if (cached.isFile) return@withLock cached.readBytes()
            val result = try {
                decode(Uri.parse(uri))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A waveform is a visual aid: an undecodable file simply has none.
                android.util.Log.w("Waveform", "Could not read audio from $uri", e)
                null
            }
            if (result != null) {
                cacheDir.mkdirs()
                cached.writeBytes(result)
            }
            result
        }
    }

    /** Same as [peaks], for a caller off the main thread that cannot suspend, such as a frame drawer. */
    fun peaksBlocking(uri: String): ByteArray? = kotlinx.coroutines.runBlocking { peaks(uri) }

    private suspend fun decode(uri: Uri): ByteArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var trackFormat: MediaFormat? = null
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                if (format.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    extractor.selectTrack(index)
                    trackFormat = format
                    break
                }
            }
            val inputFormat = trackFormat ?: return null
            val decoder = MediaCodec.createDecoderByType(inputFormat.getString(MediaFormat.KEY_MIME)!!)
            codec = decoder
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()

            var sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var isFloat = false
            var accumulator: PeakAccumulator? = null
            val info = MediaCodec.BufferInfo()
            var inputDone = false

            while (true) {
                currentCoroutineContext().ensureActive()
                if (!inputDone) {
                    val inputIndex = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val buffer = decoder.getInputBuffer(inputIndex)!!
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outputIndex = decoder.dequeueOutputBuffer(info, TIMEOUT_US)
                if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val output = decoder.outputFormat
                    sampleRate = output.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = output.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    isFloat = output.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        output.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                } else if (outputIndex >= 0) {
                    val peaks = accumulator
                        ?: PeakAccumulator((sampleRate * channels / PEAKS_PER_SECOND).coerceAtLeast(1))
                            .also { accumulator = it }
                    val buffer = decoder.getOutputBuffer(outputIndex)!!
                    buffer.position(info.offset)
                    buffer.limit(info.offset + info.size)
                    val ordered = buffer.order(ByteOrder.nativeOrder())
                    if (isFloat) {
                        val floats = ordered.asFloatBuffer()
                        while (floats.hasRemaining()) {
                            peaks.add((floats.get().coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort())
                        }
                    } else {
                        val shorts = ordered.asShortBuffer()
                        while (shorts.hasRemaining()) peaks.add(shorts.get())
                    }
                    decoder.releaseOutputBuffer(outputIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
            return accumulator?.finish()
        } finally {
            codec?.release()
            extractor.release()
        }
    }

    private fun hash(value: String): String =
        MessageDigest.getInstance("SHA-1").digest(value.toByteArray())
            .joinToString("") { "%02x".format(it) }

    companion object {
        const val PEAKS_PER_SECOND = 25
        private const val TIMEOUT_US = 10_000L
    }
}
