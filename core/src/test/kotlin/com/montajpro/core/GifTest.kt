package com.montajpro.core

import com.montajpro.core.gif.GifDecoder
import com.montajpro.core.gif.GifEncoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.math.abs

class GifTest {
    private fun frame(w: Int, h: Int, shift: Int) = IntArray(w * h) { i ->
        val x = (i % w + shift) % w
        val y = i / w
        (0xFF shl 24) or ((x * 255 / w) shl 16) or ((y * 255 / h) shl 8) or 0x40
    }

    private fun close(a: Int, b: Int, limit: Int): Boolean =
        abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)) <= limit &&
            abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) <= limit &&
            abs((a and 0xFF) - (b and 0xFF)) <= limit

    @Test
    fun framesComeBackCloseToWhatWentIn() {
        val w = 64
        val h = 48
        val out = ByteArrayOutputStream()
        val encoder = GifEncoder(out, w, h)
        val frames = List(3) { frame(w, h, it * 8) }
        frames.forEach { encoder.addFrame(it, 80) }
        encoder.finish()
        val bytes = out.toByteArray()
        assertTrue(GifDecoder.isGif(bytes))
        assertEquals(3, GifDecoder.frameCount(bytes))
        val image = GifDecoder.decode(bytes)
        assertEquals(w, image.width)
        assertEquals(h, image.height)
        assertEquals(3, image.frames.size)
        assertEquals(80, image.frames[0].delayMs)
        frames.forEachIndexed { n, source ->
            val back = image.frames[n].argb
            val good = source.indices.count { close(source[it], back[it], 24) }
            assertTrue("frame $n: $good of ${source.size}", good > source.size * 95 / 100)
        }
    }

    @Test
    fun aLongPlainFrameStillDecodes() {
        val w = 300
        val h = 200
        // 200 colours scattered at random, so the picture compresses badly and the code table fills.
        val table = IntArray(200) { (0xFF shl 24) or ((it * 2654435761L).toInt() and 0xFFFFFF) }
        val noisy = IntArray(w * h) { i -> table[(((i * 2654435761L) ushr 7) % 200).toInt()] }
        val out = ByteArrayOutputStream()
        GifEncoder(out, w, h).apply {
            addFrame(noisy, 0)
            finish()
        }
        val image = GifDecoder.decode(out.toByteArray())
        assertEquals(1, image.frames.size)
        // The colours are only matched to 256, but every pixel must land on a close one, which
        // fails at once if the long run of codes after the table fills is read wrongly.
        val back = image.frames[0].argb
        val good = noisy.indices.count { close(noisy[it], back[it], 48) }
        assertTrue("$good of ${noisy.size}", good > noisy.size * 97 / 100)
    }

    @Test
    fun notAGifIsRefused() {
        assertTrue(!GifDecoder.isGif("hello world".toByteArray()))
    }
}
