package com.montajpro.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Decodes part of a file's sound into mono 16-bit samples at a chosen rate. */
class PcmDecoder(private val context: Context) {

    /** Returns null when the file has no sound or cannot be read. */
    suspend fun mono(uri: Uri, fromUs: Long, toUs: Long, rate: Int): ShortArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var format: MediaFormat? = null
            for (index in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(index)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    extractor.selectTrack(index)
                    format = f
                    break
                }
            }
            val input = format ?: return null
            extractor.seekTo(fromUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val decoder = MediaCodec.createDecoderByType(input.getString(MediaFormat.KEY_MIME)!!)
            codec = decoder
            decoder.configure(input, null, null, 0)
            decoder.start()
            var sourceRate = input.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = input.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var isFloat = false
            val want = ((toUs - fromUs) * rate / 1_000_000L).toInt().coerceAtLeast(0)
            val out = ShortArray(want)
            var written = 0
            // Position in the output, in output samples, of the next source frame.
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            loop@ while (written < want) {
                currentCoroutineContext().ensureActive()
                if (!inputDone) {
                    val i = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (i >= 0) {
                        val buffer = decoder.getInputBuffer(i)!!
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0 || extractor.sampleTime > toUs + 200_000) {
                            decoder.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(i, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val o = decoder.dequeueOutputBuffer(info, TIMEOUT_US)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = decoder.outputFormat
                    sourceRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    isFloat = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                } else if (o >= 0) {
                    val buffer = decoder.getOutputBuffer(o)!!
                    buffer.position(info.offset)
                    buffer.limit(info.offset + info.size)
                    val ordered = buffer.order(ByteOrder.nativeOrder())
                    val frames = if (isFloat) info.size / 4 / channels else info.size / 2 / channels
                    val floats = if (isFloat) ordered.asFloatBuffer() else null
                    val shorts = if (isFloat) null else ordered.asShortBuffer()
                    for (frame in 0 until frames) {
                        var sum = 0f
                        for (c in 0 until channels) {
                            sum += if (floats != null) floats.get() * 32767f else shorts!!.get().toFloat()
                        }
                        val us = info.presentationTimeUs + frame * 1_000_000L / sourceRate
                        if (us < fromUs) continue
                        val at = ((us - fromUs) * rate / 1_000_000L).toInt()
                        if (at >= want) break
                        // Nearest-sample resampling; enough for speech and beats.
                        val v = (sum / channels).toInt().coerceIn(-32768, 32767).toShort()
                        while (written <= at && written < want) out[written++] = v
                    }
                    decoder.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break@loop
                }
            }
            return if (written == want) out else out.copyOf(written)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            return null
        } finally {
            codec?.release()
            extractor.release()
        }
    }

    private companion object {
        const val TIMEOUT_US = 10_000L
    }
}
