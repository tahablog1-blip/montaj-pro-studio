package com.montajpro.core.gif

import java.io.OutputStream

/**
 * Writes an animated GIF that plays in a loop. Each frame gets its own palette of up to 256
 * colours, chosen from the frame by median cut, so footage keeps more of its colour than one
 * palette for the whole film would allow.
 */
class GifEncoder(private val out: OutputStream, private val width: Int, private val height: Int) {
    private var started = false
    private var finished = false

    init {
        require(width in 1..0xFFFF && height in 1..0xFFFF) { "A GIF is at most 65535 pixels a side" }
    }

    /** [argb] holds the frame row after row; [delayMs] is how long it stays (GIF counts in 1/100 s). */
    fun addFrame(argb: IntArray, delayMs: Int) {
        check(!finished) { "The GIF is already finished" }
        require(argb.size == width * height)
        if (!started) header()
        val palette = Palette.of(argb)
        val indices = palette.map(argb)

        // Graphic control: no transparency, each frame replaces the last.
        out.write(byteArrayOf(0x21, 0xF9.toByte(), 4, 0x04))
        short(((delayMs + 5) / 10).coerceIn(2, 0xFFFF))
        out.write(byteArrayOf(0, 0))

        // Image descriptor with a local colour table of 256 entries.
        out.write(0x2C)
        short(0)
        short(0)
        short(width)
        short(height)
        out.write(0x80 or 7)
        val table = ByteArray(256 * 3)
        palette.colors.forEachIndexed { i, c ->
            table[i * 3] = (c shr 16).toByte()
            table[i * 3 + 1] = (c shr 8).toByte()
            table[i * 3 + 2] = c.toByte()
        }
        out.write(table)
        Lzw.write(out, indices, MIN_CODE_SIZE)
    }

    /** Writes the trailer. The stream is left open. */
    fun finish() {
        if (finished) return
        if (!started) header()
        out.write(0x3B)
        out.flush()
        finished = true
    }

    private fun header() {
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        short(width)
        short(height)
        // No global colour table; every frame brings its own.
        out.write(byteArrayOf(0, 0, 0))
        // Loop for ever.
        out.write(byteArrayOf(0x21, 0xFF.toByte(), 11))
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(3, 1, 0, 0, 0))
        started = true
    }

    private fun short(value: Int) {
        out.write(value and 0xFF)
        out.write(value shr 8 and 0xFF)
    }

    private companion object {
        const val MIN_CODE_SIZE = 8
    }
}

/** Up to 256 colours for one frame, and a quick way to find the nearest of them. */
internal class Palette private constructor(val colors: IntArray) {
    private val cache = IntArray(1 shl 15) { -1 }

    fun map(argb: IntArray): ByteArray = ByteArray(argb.size) { i -> nearest(argb[i]).toByte() }

    fun nearest(color: Int): Int {
        val key = (color shr 9 and 0x7C00) or (color shr 6 and 0x3E0) or (color shr 3 and 0x1F)
        val known = cache[key]
        if (known >= 0) return known
        val r = color shr 16 and 0xFF
        val g = color shr 8 and 0xFF
        val b = color and 0xFF
        var best = 0
        var bestDistance = Int.MAX_VALUE
        for (i in colors.indices) {
            val c = colors[i]
            val dr = (c shr 16 and 0xFF) - r
            val dg = (c shr 8 and 0xFF) - g
            val db = (c and 0xFF) - b
            val d = 2 * dr * dr + 4 * dg * dg + 3 * db * db
            if (d < bestDistance) {
                bestDistance = d
                best = i
            }
        }
        cache[key] = best
        return best
    }

    companion object {
        private const val MOST = 256
        private const val SAMPLES = 20_000

        fun of(argb: IntArray): Palette {
            val step = maxOf(1, argb.size / SAMPLES)
            val sample = IntArray((argb.size + step - 1) / step) { argb[it * step] and 0xFFFFFF }
            val boxes = mutableListOf(Box(sample, 0, sample.size))
            while (boxes.size < MOST) {
                val widest = boxes.filter { it.size > 1 }.maxByOrNull { it.spread() } ?: break
                if (widest.spread() == 0) break
                boxes.remove(widest)
                boxes += widest.split()
            }
            val colors = IntArray(MOST)
            boxes.forEachIndexed { i, box -> colors[i] = box.average() }
            // Unused entries repeat the first colour, which keeps the table a fixed size.
            for (i in boxes.size until MOST) colors[i] = colors[0]
            return Palette(colors)
        }
    }

    private class Box(val pixels: IntArray, val from: Int, val to: Int) {
        val size get() = to - from

        private fun channel(c: Int, which: Int) = c shr (16 - 8 * which) and 0xFF

        private fun range(which: Int): Int {
            var low = 255
            var high = 0
            for (i in from until to) {
                val v = channel(pixels[i], which)
                if (v < low) low = v
                if (v > high) high = v
            }
            return high - low
        }

        fun spread(): Int = maxOf(range(0), range(1), range(2))

        fun split(): List<Box> {
            val which = (0..2).maxBy { range(it) }
            val part = pixels.copyOfRange(from, to).sortedBy { channel(it, which) }
            part.forEachIndexed { i, c -> pixels[from + i] = c }
            val middle = from + size / 2
            return listOf(Box(pixels, from, middle), Box(pixels, middle, to))
        }

        fun average(): Int {
            var r = 0L
            var g = 0L
            var b = 0L
            for (i in from until to) {
                val c = pixels[i]
                r += c shr 16 and 0xFF
                g += c shr 8 and 0xFF
                b += c and 0xFF
            }
            val n = maxOf(1, size)
            return ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
        }
    }
}

/** GIF's variant of LZW, written in sub-blocks of up to 255 bytes. */
internal object Lzw {
    private const val MAX_CODES = 4096

    fun write(out: OutputStream, indices: ByteArray, minCodeSize: Int) {
        out.write(minCodeSize)
        val blocks = Blocks(out)
        val clear = 1 shl minCodeSize
        val end = clear + 1
        var codeSize = minCodeSize + 1
        var next = end + 1
        val table = HashMap<Int, Int>(MAX_CODES * 2)
        blocks.bits(clear, codeSize)
        if (indices.isEmpty()) {
            blocks.bits(end, codeSize)
            blocks.close()
            return
        }
        var prefix = indices[0].toInt() and 0xFF
        for (i in 1 until indices.size) {
            val k = indices[i].toInt() and 0xFF
            val key = (prefix shl 8) or k
            val found = table[key]
            if (found != null) {
                prefix = found
                continue
            }
            blocks.bits(prefix, codeSize)
            if (next < MAX_CODES) {
                table[key] = next++
                // The reader widens its codes once the table holds 2^size entries, so the writer does too.
                if (next > (1 shl codeSize) && codeSize < 12) codeSize++
            } else {
                blocks.bits(clear, codeSize)
                table.clear()
                codeSize = minCodeSize + 1
                next = end + 1
            }
            prefix = k
        }
        blocks.bits(prefix, codeSize)
        blocks.bits(end, codeSize)
        blocks.close()
    }

    private class Blocks(private val out: OutputStream) {
        private val block = ByteArray(255)
        private var count = 0
        private var buffer = 0
        private var held = 0

        fun bits(code: Int, size: Int) {
            buffer = buffer or (code shl held)
            held += size
            while (held >= 8) {
                byte(buffer and 0xFF)
                buffer = buffer ushr 8
                held -= 8
            }
        }

        private fun byte(value: Int) {
            block[count++] = value.toByte()
            if (count == block.size) flush()
        }

        private fun flush() {
            if (count == 0) return
            out.write(count)
            out.write(block, 0, count)
            count = 0
        }

        fun close() {
            if (held > 0) byte(buffer and 0xFF)
            buffer = 0
            held = 0
            flush()
            out.write(0)
        }
    }
}
