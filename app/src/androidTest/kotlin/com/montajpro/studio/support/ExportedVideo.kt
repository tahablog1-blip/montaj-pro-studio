package com.montajpro.studio.support

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt

/** Reads the finished file back with the platform decoders, independently of the app's code. */
class ExportedVideo(private val context: Context, val uri: Uri) {

    data class Info(
        val videoMime: String?,
        val audioMime: String?,
        val width: Int,
        val height: Int,
        val durationMs: Long,
    )

    fun info(): Info {
        val extractor = MediaExtractor()
        val mimes = try {
            extractor.setDataSource(context, uri, null)
            (0 until extractor.trackCount).mapNotNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME) }
        } finally {
            extractor.release()
        }
        return retrieve { retriever ->
            fun number(key: Int) = retriever.extractMetadata(key)?.toLong() ?: 0L
            val width = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt()
            val height = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt()
            val sideways = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0L
            Info(
                videoMime = mimes.firstOrNull { it.startsWith("video/") },
                audioMime = mimes.firstOrNull { it.startsWith("audio/") },
                width = if (sideways) height else width,
                height = if (sideways) width else height,
                durationMs = number(MediaMetadataRetriever.METADATA_KEY_DURATION),
            )
        }
    }

    fun frame(seconds: Double): Bitmap = retrieve {
        checkNotNull(it.getFrameAtTime((seconds * 1_000_000).toLong(), MediaMetadataRetriever.OPTION_CLOSEST)) {
            "No frame at ${seconds}s"
        }
    }

    private fun <T> retrieve(block: (MediaMetadataRetriever) -> T): T {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            block(retriever)
        } finally {
            retriever.release()
        }
    }

    /** Decoded sound, mixed down to one channel, from -1 to 1. */
    class Sound(private val samples: FloatArray, private val rate: Int) {
        val seconds: Double get() = samples.size.toDouble() / rate

        /** How loud each stretch of [windowMs] milliseconds is, from the start to the end. */
        fun loudness(windowMs: Int): FloatArray {
            // Not always a whole number of samples (22,050 Hz), and rounding it would stretch the times.
            val window = rate * windowMs / 1000.0
            return FloatArray((samples.size / window).toInt()) { index ->
                val from = (index * window).toInt()
                val to = ((index + 1) * window).toInt()
                var sum = 0.0
                for (at in from until to) sum += samples[at] * samples[at]
                sqrt(sum / (to - from)).toFloat()
            }
        }

        /** Amplitude of one frequency between two moments (Goertzel). */
        fun level(frequency: Int, from: Double, to: Double): Double {
            val start = (from * rate).toInt().coerceIn(0, samples.size)
            val end = (to * rate).toInt().coerceIn(start, samples.size)
            val count = end - start
            if (count == 0) return 0.0
            val coefficient = 2 * cos(2 * PI * frequency / rate)
            var one = 0.0
            var two = 0.0
            for (index in start until end) {
                val next = samples[index] + coefficient * one - two
                two = one
                one = next
            }
            val power = one * one + two * two - coefficient * one * two
            return 2 * sqrt(power.coerceAtLeast(0.0)) / count
        }
    }

    fun sound(): Sound {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            val index = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/")
            }
            extractor.selectTrack(index)
            val format = extractor.getTrackFormat(index)
            val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            decoder = codec
            codec.configure(format, null, null, 0)
            codec.start()

            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val pcm = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            val deadline = System.currentTimeMillis() + 60_000
            while (true) {
                check(System.currentTimeMillis() < deadline) { "Audio decoding did not finish" }
                if (!inputDone) {
                    val input = codec.dequeueInputBuffer(10_000)
                    if (input >= 0) {
                        val size = extractor.readSampleData(codec.getInputBuffer(input)!!, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(input, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val output = codec.dequeueOutputBuffer(info, 10_000)
                if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    rate = codec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (output >= 0) {
                    val buffer = codec.getOutputBuffer(output)!!
                    buffer.position(info.offset)
                    buffer.limit(info.offset + info.size)
                    val bytes = ByteArray(info.size)
                    buffer.get(bytes)
                    pcm.write(bytes)
                    codec.releaseOutputBuffer(output, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }

            val shorts = java.nio.ByteBuffer.wrap(pcm.toByteArray()).order(ByteOrder.nativeOrder()).asShortBuffer()
            val mono = FloatArray(shorts.remaining() / channels)
            for (frame in mono.indices) {
                var sum = 0
                for (channel in 0 until channels) sum += shorts.get(frame * channels + channel)
                mono[frame] = sum / (channels * 32768f)
            }
            return Sound(mono, rate)
        } finally {
            decoder?.release()
            extractor.release()
        }
    }

    companion object {
        /** The most recent file the app put in Movies/MontajPro. */
        fun newest(context: Context): ExportedVideo? {
            val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            return context.contentResolver.query(
                collection,
                arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
                arrayOf("Movies/MontajPro%"),
                "${MediaStore.MediaColumns._ID} DESC",
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                ExportedVideo(context, ContentUris.withAppendedId(collection, cursor.getLong(0)))
            }
        }
    }
}

fun Int.isRed() = Color.red(this) > 150 && Color.green(this) < 90 && Color.blue(this) < 90

fun Int.isGreen() = Color.green(this) > 130 && Color.red(this) < 90 && Color.blue(this) < 90

fun Int.isBlue() = Color.blue(this) > 150 && Color.red(this) < 90 && Color.green(this) < 90

/** Near-white pixels in the middle band, where a centred caption sits. */
fun Bitmap.captionPixels(): Int {
    var count = 0
    for (y in height * 44 / 100 until height * 56 / 100 step 2) {
        for (x in width / 10 until width * 9 / 10 step 2) {
            val pixel = getPixel(x, y)
            if (Color.red(pixel) > 200 && Color.green(pixel) > 200 && Color.blue(pixel) > 200) count++
        }
    }
    return count
}
