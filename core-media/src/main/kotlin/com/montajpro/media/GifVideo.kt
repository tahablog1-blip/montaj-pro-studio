package com.montajpro.media

import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import com.montajpro.core.gif.GifDecoder
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt

/**
 * Turns an animated GIF into a silent MP4, so the editor can cut, slow and export it like any
 * other clip. It runs on the phone's own video encoder.
 */
internal object GifVideo {
    private const val MIME = MediaFormat.MIMETYPE_VIDEO_AVC
    private const val LONGEST = 1080
    private const val SHORTEST = 128
    private const val MOST_FRAMES = 3000
    private const val WAIT_US = 10_000L

    fun convert(bytes: ByteArray, output: File) {
        val partial = File(output.parentFile, output.name + ".part")
        partial.delete()
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        try {
            var writer: Writer? = null
            var timeUs = 0L
            var last: IntArray? = null
            var count = 0
            GifDecoder.stream(bytes) { width, height, frame ->
                val w = writer ?: run {
                    val size = sizeFor(width, height)
                    val encoder = MediaCodec.createEncoderByType(MIME)
                    codec = encoder
                    val format = MediaFormat.createVideoFormat(MIME, size.first, size.second).apply {
                        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                        setInteger(MediaFormat.KEY_BIT_RATE, (size.first * size.second * 6).coerceAtLeast(400_000))
                        setInteger(MediaFormat.KEY_FRAME_RATE, 30)
                        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                    }
                    encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    encoder.start()
                    val mux = MediaMuxer(partial.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                    muxer = mux
                    Writer(encoder, mux, width, height, size.first, size.second).also { writer = it }
                }
                w.put(frame.argb, timeUs)
                last = frame.argb
                timeUs += frame.delayMs * 1000L
                count++
                count < MOST_FRAMES
            }
            val w = writer ?: throw IOException("The GIF has no pictures")
            // The last picture stays on screen for its own delay, so it is shown once more at the end.
            last?.let { w.put(it, timeUs - 1000) }
            w.finish()
            muxer?.stop()
        } catch (e: Exception) {
            partial.delete()
            throw e
        } finally {
            codec?.let {
                runCatching { it.stop() }
                it.release()
            }
            muxer?.let { runCatching { it.release() } }
        }
        if (!partial.renameTo(output)) throw IOException("Cannot keep ${output.name}")
    }

    /** Even sides the encoder accepts: big GIFs shrink, tiny ones grow so the picture is not lost. */
    internal fun sizeFor(width: Int, height: Int): Pair<Int, Int> {
        val longest = maxOf(width, height).toFloat()
        val shortest = minOf(width, height).toFloat()
        val scale = when {
            longest > LONGEST -> LONGEST / longest
            shortest < SHORTEST -> minOf(SHORTEST / shortest, LONGEST / longest)
            else -> 1f
        }
        fun even(value: Float) = ((value.roundToInt() + 1) / 2 * 2).coerceAtLeast(2)
        return even(width * scale) to even(height * scale)
    }

    private class Writer(
        private val codec: MediaCodec,
        private val muxer: MediaMuxer,
        private val sourceWidth: Int,
        private val sourceHeight: Int,
        private val width: Int,
        private val height: Int,
    ) {
        private val info = MediaCodec.BufferInfo()
        private var track = -1
        private var lastUs = -1L

        fun put(argb: IntArray, timeUs: Long) {
            // The muxer needs times that only go forward.
            val at = if (timeUs <= lastUs) lastUs + 1000 else timeUs
            lastUs = at
            while (true) {
                val index = codec.dequeueInputBuffer(WAIT_US)
                if (index >= 0) {
                    val image = codec.getInputImage(index) ?: throw IOException("The encoder gave no picture")
                    fill(image, argb)
                    codec.queueInputBuffer(index, 0, width * height * 3 / 2, at, 0)
                    break
                }
                drain(false)
            }
            drain(false)
        }

        fun finish() {
            while (true) {
                val index = codec.dequeueInputBuffer(WAIT_US)
                if (index >= 0) {
                    codec.queueInputBuffer(index, 0, 0, lastUs + 1000, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    break
                }
                drain(false)
            }
            drain(true)
        }

        private fun drain(toEnd: Boolean) {
            var idle = 0
            while (true) {
                val index = codec.dequeueOutputBuffer(info, WAIT_US)
                when {
                    index == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!toEnd) return
                        // An encoder that stays silent for ten seconds is not going to finish.
                        if (++idle > 1000) throw IOException("The encoder stopped")
                    }

                    index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        track = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                    }

                    index >= 0 -> {
                        idle = 0
                        val buffer = codec.getOutputBuffer(index)
                        val config = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                        if (buffer != null && info.size > 0 && !config && track >= 0) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            muxer.writeSampleData(track, buffer, info)
                        }
                        codec.releaseOutputBuffer(index, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }
        }

        /** Writes the picture as YUV, in whatever plane layout this encoder uses. */
        private fun fill(image: Image, argb: IntArray) {
            val planes = image.planes
            val y = planes[0]
            val yBuffer = y.buffer
            for (row in 0 until height) {
                val sy = row * sourceHeight / height
                var at = row * y.rowStride
                for (col in 0 until width) {
                    val c = argb[sy * sourceWidth + col * sourceWidth / width]
                    val r = c shr 16 and 0xFF
                    val g = c shr 8 and 0xFF
                    val b = c and 0xFF
                    yBuffer.put(at, (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).toByte())
                    at += y.pixelStride
                }
            }
            val u = planes[1]
            val v = planes[2]
            for (row in 0 until height / 2) {
                val sy = (row * 2) * sourceHeight / height
                for (col in 0 until width / 2) {
                    val c = argb[sy * sourceWidth + (col * 2) * sourceWidth / width]
                    val r = c shr 16 and 0xFF
                    val g = c shr 8 and 0xFF
                    val b = c and 0xFF
                    u.buffer.put(row * u.rowStride + col * u.pixelStride, (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).toByte())
                    v.buffer.put(row * v.rowStride + col * v.pixelStride, (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).toByte())
                }
            }
        }
    }
}

