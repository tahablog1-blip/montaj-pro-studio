package com.montajpro.ai

import android.content.Context
import android.graphics.ImageFormat
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.montajpro.core.tracking.FrameSource
import com.montajpro.core.tracking.Picture
import com.montajpro.core.tracking.YuvPicture
import java.io.IOException
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive

/** The picture on screen when a moment is asked for may be stamped a little before it. */
private const val EARLY_US = 20_000L
private const val WAIT_US = 10_000L

/** A decoder that gives nothing for this long is not going to. */
private const val STUCK_NS = 10_000_000_000L

/** Decodes a stretch of a video, frame by frame, with the phone's own video decoder. */
internal class VideoFrames(private val context: Context, private val uri: Uri) : FrameSource {

    override suspend fun read(fromUs: Long, toUs: Long, stepUs: Long, onFrame: (Long, Picture) -> Boolean) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: throw IOException("No video in $uri")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val mime = checkNotNull(format.getString(MediaFormat.KEY_MIME))
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            val decoder = MediaCodec.createDecoderByType(mime)
            codec = decoder
            // Without a surface the frames come out as stored; they are turned when read.
            decoder.configure(format, null, null, 0)
            decoder.start()
            extractor.seekTo((fromUs - EARLY_US).coerceAtLeast(0), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            drain(extractor, decoder, rotation(), fromUs, toUs, stepUs, onFrame)
        } finally {
            codec?.let {
                runCatching { it.stop() }
                it.release()
            }
            extractor.release()
        }
    }

    private suspend fun drain(
        extractor: MediaExtractor,
        codec: MediaCodec,
        rotation: Int,
        fromUs: Long,
        toUs: Long,
        stepUs: Long,
        onFrame: (Long, Picture) -> Boolean,
    ) {
        val info = MediaCodec.BufferInfo()
        val planes = Planes()
        var inputDone = false
        var nextUs = fromUs - EARLY_US
        var heardAt = System.nanoTime()
        while (true) {
            coroutineContext.ensureActive()
            if (!inputDone) {
                val index = codec.dequeueInputBuffer(WAIT_US)
                if (index >= 0) {
                    val buffer = checkNotNull(codec.getInputBuffer(index))
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val index = codec.dequeueOutputBuffer(info, WAIT_US)
            if (index < 0) {
                if (System.nanoTime() - heardAt > STUCK_NS) throw IOException("The decoder stopped answering")
                continue
            }
            heardAt = System.nanoTime()
            val timeUs = info.presentationTimeUs
            val last = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
            var picture: Picture? = null
            var past = false
            if (info.size > 0) {
                if (timeUs > toUs) {
                    past = true
                } else if (timeUs >= nextUs) {
                    val image = codec.getOutputImage(index) ?: throw IOException("The decoder gives no readable frames")
                    picture = image.use { planes.read(it, codec.getOutputFormat(index), rotation) }
                    nextUs = timeUs + stepUs
                }
            }
            // Given back before the frame is looked at, which takes a while.
            codec.releaseOutputBuffer(index, false)
            if (picture != null && !onFrame(timeUs, picture)) return
            if (past || last) return
        }
    }

    private fun rotation(): Int {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        } finally {
            retriever.release()
        }
    }
}

/** Copies a decoder's image into arrays of its own, used again for each frame. */
private class Planes {
    private var y = ByteArray(0)
    private var u = ByteArray(0)
    private var v = ByteArray(0)
    private var row = ByteArray(0)

    fun read(image: Image, format: MediaFormat, rotation: Int): Picture {
        if (image.format != ImageFormat.YUV_420_888) throw IOException("Unsupported frame format ${image.format}")
        val crop = image.cropRect
        val width = crop.width()
        val height = crop.height()
        val chromaWidth = (width + 1) / 2
        val chromaHeight = (height + 1) / 2
        if (y.size != width * height) {
            y = ByteArray(width * height)
            u = ByteArray(chromaWidth * chromaHeight)
            v = ByteArray(chromaWidth * chromaHeight)
        }
        copy(image.planes[0], crop.left, crop.top, width, height, y)
        copy(image.planes[1], crop.left / 2, crop.top / 2, chromaWidth, chromaHeight, u)
        copy(image.planes[2], crop.left / 2, crop.top / 2, chromaWidth, chromaHeight, v)

        fun value(key: String): Int? = if (format.containsKey(key)) format.getInteger(key) else null
        val standard = value(MediaFormat.KEY_COLOR_STANDARD)
        // Footage that does not say follows the custom: high definition is BT.709, smaller is BT.601.
        val bt709 = if (standard == null) height >= 720 else standard == MediaFormat.COLOR_STANDARD_BT709
        val full = value(MediaFormat.KEY_COLOR_RANGE) == MediaFormat.COLOR_RANGE_FULL
        return YuvPicture(width, height, y, u, v, rotation, bt709, full)
    }

    private fun copy(plane: Image.Plane, left: Int, top: Int, width: Int, height: Int, into: ByteArray) {
        val buffer: ByteBuffer = plane.buffer.duplicate()
        val start = buffer.position()
        val across = plane.pixelStride
        val length = (width - 1) * across + 1
        if (across != 1 && row.size < length) row = ByteArray(length)
        for (line in 0 until height) {
            buffer.position(start + (top + line) * plane.rowStride + left * across)
            if (across == 1) {
                buffer.get(into, line * width, width)
            } else {
                buffer.get(row, 0, length)
                for (i in 0 until width) into[line * width + i] = row[i * across]
            }
        }
    }
}
