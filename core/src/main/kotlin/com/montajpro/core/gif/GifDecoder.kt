package com.montajpro.core.gif

import java.io.IOException

/** One picture of an animated GIF, as the viewer sees it, and how long it stays. */
class GifFrame(val argb: IntArray, val delayMs: Int)

/** The size of a GIF and its frames, each already composed over the ones before it. */
class GifImage(val width: Int, val height: Int, val frames: List<GifFrame>) {
    val durationMs: Long get() = frames.sumOf { it.delayMs.toLong() }
}

/**
 * Reads GIF files, animated or not. Frames are composed the way browsers show them, with each
 * frame's disposal honoured, so a frame that changes only a corner still comes out whole.
 */
object GifDecoder {
    /** A frame with no delay, or one too short to see, is shown for this long, as browsers do. */
    const val DEFAULT_DELAY_MS = 100
    private const val SHORTEST_MS = 20

    fun isGif(head: ByteArray): Boolean =
        head.size >= 6 && String(head, 0, 6, Charsets.US_ASCII).let { it == "GIF87a" || it == "GIF89a" }

    /** Counts the frames without decoding them. */
    fun frameCount(bytes: ByteArray): Int = Reader(bytes).run { count() }

    /**
     * Decodes at most [maxFrames] frames and stops once their pixels would pass [maxPixels], so a
     * huge file cannot fill the memory.
     */
    fun decode(bytes: ByteArray, maxFrames: Int = 1000, maxPixels: Long = 30_000_000L): GifImage {
        val frames = mutableListOf<GifFrame>()
        var pixels = 0L
        var size = 0 to 0
        Reader(bytes).stream { width, height, frame ->
            size = width to height
            frames += frame
            pixels += width.toLong() * height
            frames.size < maxFrames && pixels <= maxPixels
        }
        if (frames.isEmpty()) throw IOException("The GIF has no pictures")
        return GifImage(size.first, size.second, frames)
    }

    /**
     * Hands [onFrame] each frame in turn, until it answers false. Only one frame is held at a time,
     * so a long GIF does not fill the memory. A frame's pixels are its own to keep.
     */
    fun stream(bytes: ByteArray, onFrame: (width: Int, height: Int, frame: GifFrame) -> Boolean) {
        Reader(bytes).stream(onFrame)
    }

    private class Reader(private val data: ByteArray) {
        private var pos = 0

        private fun u8(): Int {
            if (pos >= data.size) throw IOException("The GIF ends too soon")
            return data[pos++].toInt() and 0xFF
        }

        private fun u16(): Int = u8() or (u8() shl 8)

        private fun skipBlocks() {
            while (true) {
                val size = u8()
                if (size == 0) return
                pos += size
            }
        }

        private fun subBlocks(): ByteArray {
            val start = pos
            var total = 0
            while (true) {
                val size = u8()
                if (size == 0) break
                total += size
                pos += size
            }
            val out = ByteArray(total)
            var p = start
            var o = 0
            while (true) {
                val size = data[p].toInt() and 0xFF
                p++
                if (size == 0) break
                System.arraycopy(data, p, out, o, size)
                p += size
                o += size
            }
            return out
        }

        private fun colorTable(size: Int): IntArray = IntArray(size) {
            (0xFF shl 24) or (u8() shl 16) or (u8() shl 8) or u8()
        }

        private class Screen(val width: Int, val height: Int, val global: IntArray?, val background: Int)

        private fun screen(): Screen {
            if (!isGif(data)) throw IOException("Not a GIF")
            pos = 6
            val width = u16()
            val height = u16()
            val packed = u8()
            val background = u8()
            u8()
            val global = if (packed and 0x80 != 0) colorTable(2 shl (packed and 7)) else null
            if (width <= 0 || height <= 0) throw IOException("The GIF has no size")
            return Screen(width, height, global, background)
        }

        fun count(): Int {
            screen()
            var frames = 0
            while (pos < data.size) {
                when (u8()) {
                    0x21 -> {
                        u8()
                        skipBlocks()
                    }

                    0x2C -> {
                        pos += 8
                        val packed = u8()
                        if (packed and 0x80 != 0) pos += 3 * (2 shl (packed and 7))
                        u8()
                        skipBlocks()
                        frames++
                    }

                    else -> return frames
                }
            }
            return frames
        }

        fun stream(onFrame: (Int, Int, GifFrame) -> Boolean) {
            val screen = screen()
            val w = screen.width
            val h = screen.height
            val canvas = IntArray(w * h)
            var any = false
            var delay = 0
            var transparent = -1
            var disposal = 0
            loop@ while (pos < data.size) {
                when (u8()) {
                    0x21 -> {
                        val label = u8()
                        if (label == 0xF9) {
                            val size = u8()
                            val start = pos
                            val packed = u8()
                            delay = u16() * 10
                            val index = u8()
                            transparent = if (packed and 1 != 0) index else -1
                            disposal = packed shr 2 and 7
                            pos = start + size
                            skipBlocks()
                        } else {
                            skipBlocks()
                        }
                    }

                    0x2C -> {
                        val left = u16()
                        val top = u16()
                        val fw = u16()
                        val fh = u16()
                        val packed = u8()
                        val local = if (packed and 0x80 != 0) colorTable(2 shl (packed and 7)) else null
                        val interlaced = packed and 0x40 != 0
                        val table = local ?: screen.global ?: IntArray(256) { 0xFF000000.toInt() or (it * 0x010101) }
                        val minCode = u8()
                        val indices = LzwDecode.decode(subBlocks(), minCode, fw * fh)
                        val before = if (disposal == 3) canvas.copyOf() else null
                        draw(canvas, w, h, indices, table, left, top, fw, fh, interlaced, transparent)
                        val shown = if (delay < SHORTEST_MS) DEFAULT_DELAY_MS else delay
                        any = true
                        val more = onFrame(w, h, GifFrame(canvas.copyOf(), shown))
                        when (disposal) {
                            2 -> for (y in top until minOf(h, top + fh)) {
                                for (x in left until minOf(w, left + fw)) canvas[y * w + x] = 0
                            }

                            3 -> before?.copyInto(canvas)
                        }
                        delay = 0
                        transparent = -1
                        disposal = 0
                        if (!more) break@loop
                    }

                    0x3B -> break@loop
                    else -> break@loop
                }
            }
            if (!any) throw IOException("The GIF has no pictures")
        }

        private fun draw(
            canvas: IntArray,
            w: Int,
            h: Int,
            indices: ByteArray,
            table: IntArray,
            left: Int,
            top: Int,
            fw: Int,
            fh: Int,
            interlaced: Boolean,
            transparent: Int,
        ) {
            val rows = if (interlaced) interlacedRows(fh) else IntArray(fh) { it }
            for (row in 0 until fh) {
                val y = top + rows[row]
                if (y !in 0 until h) continue
                for (col in 0 until fw) {
                    val x = left + col
                    if (x !in 0 until w) continue
                    val i = row * fw + col
                    if (i >= indices.size) return
                    val index = indices[i].toInt() and 0xFF
                    if (index == transparent || index >= table.size) continue
                    canvas[y * w + x] = table[index]
                }
            }
        }

        private fun interlacedRows(height: Int): IntArray {
            val rows = IntArray(height)
            var n = 0
            for ((start, step) in listOf(0 to 8, 4 to 8, 2 to 4, 1 to 2)) {
                var y = start
                while (y < height) {
                    rows[n++] = y
                    y += step
                }
            }
            return rows
        }
    }
}

internal object LzwDecode {
    fun decode(data: ByteArray, minCodeSize: Int, count: Int): ByteArray {
        val out = ByteArray(count)
        if (minCodeSize !in 1..11) return out
        val clear = 1 shl minCodeSize
        val end = clear + 1
        val prefix = IntArray(4096)
        val suffix = ByteArray(4096)
        val stack = ByteArray(4097)
        var codeSize = minCodeSize + 1
        var next = end + 1
        var old = -1
        var first = 0
        var bits = 0
        var held = 0
        var p = 0
        var o = 0
        for (i in 0 until clear) suffix[i] = i.toByte()
        while (o < count) {
            while (held < codeSize) {
                if (p >= data.size) return out
                bits = bits or ((data[p++].toInt() and 0xFF) shl held)
                held += 8
            }
            val code = bits and ((1 shl codeSize) - 1)
            bits = bits ushr codeSize
            held -= codeSize
            if (code == clear) {
                codeSize = minCodeSize + 1
                next = end + 1
                old = -1
                continue
            }
            if (code == end) break
            if (old == -1) {
                if (code >= clear) return out
                out[o++] = code.toByte()
                old = code
                first = code
                continue
            }
            var c = code
            var top = 0
            if (c >= next) {
                stack[top++] = first.toByte()
                c = old
            }
            while (c >= clear) {
                if (top >= stack.size - 1 || c >= 4096) return out
                stack[top++] = suffix[c]
                c = prefix[c]
            }
            first = c and 0xFF
            stack[top++] = first.toByte()
            if (next < 4096) {
                prefix[next] = old
                suffix[next] = first.toByte()
                next++
                if (next == (1 shl codeSize) && codeSize < 12) codeSize++
            }
            old = code
            while (top > 0 && o < count) out[o++] = stack[--top]
        }
        return out
    }
}
