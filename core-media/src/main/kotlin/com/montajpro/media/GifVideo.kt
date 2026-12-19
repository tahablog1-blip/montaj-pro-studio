package com.montajpro.media

import com.montajpro.core.gif.GifDecoder
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt

/**
 * Turns an animated GIF into a silent MP4, so the editor can cut, slow and export it like any
 * other clip. It runs on the phone's own video encoder.
 */
internal object GifVideo {
    private const val LONGEST = 1080
    private const val SHORTEST = 128
    private const val MOST_FRAMES = 3000

    fun convert(bytes: ByteArray, output: File) {
        val partial = File(output.parentFile, output.name + ".part")
        partial.delete()
        var writer: FrameVideoWriter? = null
        try {
            var timeUs = 0L
            var last: IntArray? = null
            var count = 0
            GifDecoder.stream(bytes) { width, height, frame ->
                val w = writer ?: FrameVideoWriter.open(partial, width, height, sizeFor(width, height)).also { writer = it }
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
        } catch (e: Exception) {
            partial.delete()
            throw e
        } finally {
            writer?.release()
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
}
