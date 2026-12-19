package com.montajpro.core.graphics

/**
 * A QR code for a short text or link, drawn by the QR design. Byte mode, medium error correction,
 * versions 1 to 10 (up to 213 bytes of UTF-8). It follows the QR standard (ISO/IEC 18004) and
 * picks the mask with the lowest penalty, so any phone camera reads it.
 */
object QrCode {

    const val MAX_BYTES = 213

    // Medium error correction, versions 1 to 10.
    private val ECC_PER_BLOCK = intArrayOf(10, 16, 26, 18, 24, 16, 18, 22, 22, 26)
    private val BLOCKS = intArrayOf(1, 1, 1, 2, 2, 4, 4, 4, 5, 5)
    private const val FORMAT_MEDIUM = 0

    /** The modules, row by row (true is dark), or null when [text] is empty or too long. */
    fun encode(text: String, forcedMask: Int = -1, forcedVersion: Int = 0): Array<BooleanArray>? {
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.isEmpty()) return null
        val version = if (forcedVersion > 0) forcedVersion else (1..10).firstOrNull { fits(bytes.size, it) } ?: return null
        if (version !in 1..10 || !fits(bytes.size, version)) return null
        val grid = Grid(version)
        grid.drawFunctionPatterns()
        val codewords = withEcc(dataCodewords(bytes, version), version)
        grid.drawCodewords(codewords)
        val mask = if (forcedMask in 0..7) forcedMask else (0..7).minBy { m ->
            grid.applyMask(m)
            grid.drawFormat(m)
            val score = grid.penalty()
            grid.applyMask(m)
            score
        }
        grid.applyMask(mask)
        grid.drawFormat(mask)
        return grid.modules
    }

    private fun fits(size: Int, version: Int): Boolean {
        val countBits = if (version < 10) 8 else 16
        return 4 + countBits + size * 8 <= dataCapacity(version) * 8
    }

    private fun rawCodewords(version: Int): Int {
        var result = (16 * version + 128) * version + 64
        if (version >= 2) {
            val align = version / 7 + 2
            result -= (25 * align - 10) * align - 55
            if (version >= 7) result -= 36
        }
        return result / 8
    }

    private fun dataCapacity(version: Int): Int = rawCodewords(version) - ECC_PER_BLOCK[version - 1] * BLOCKS[version - 1]

    private fun dataCodewords(bytes: ByteArray, version: Int): IntArray {
        val bits = ArrayList<Boolean>()
        fun put(value: Int, length: Int) {
            for (i in length - 1 downTo 0) bits.add((value ushr i) and 1 == 1)
        }
        put(0b0100, 4)
        put(bytes.size, if (version < 10) 8 else 16)
        for (b in bytes) put(b.toInt() and 0xFF, 8)
        val capacity = dataCapacity(version) * 8
        put(0, minOf(4, capacity - bits.size))
        put(0, (8 - bits.size % 8) % 8)
        var pad = 0xEC
        while (bits.size < capacity) {
            put(pad, 8)
            pad = pad xor 0xEC xor 0x11
        }
        return IntArray(bits.size / 8) { i -> (0 until 8).fold(0) { acc, j -> (acc shl 1) or if (bits[i * 8 + j]) 1 else 0 } }
    }

    private fun withEcc(data: IntArray, version: Int): IntArray {
        val blocks = BLOCKS[version - 1]
        val eccLength = ECC_PER_BLOCK[version - 1]
        val raw = rawCodewords(version)
        val shortBlocks = blocks - raw % blocks
        val shortLength = raw / blocks
        val divisor = divisor(eccLength)
        val all = ArrayList<IntArray>()
        var k = 0
        for (i in 0 until blocks) {
            val length = shortLength - eccLength + if (i < shortBlocks) 0 else 1
            val part = data.copyOfRange(k, k + length)
            k += length
            val ecc = remainder(part, divisor)
            val padded = if (i < shortBlocks) part + intArrayOf(0) else part
            all.add(padded + ecc)
        }
        val result = ArrayList<Int>()
        for (i in all[0].indices) {
            for (j in all.indices) {
                if (i != shortLength - eccLength || j >= shortBlocks) result.add(all[j][i])
            }
        }
        return result.toIntArray()
    }

    private fun multiply(x: Int, y: Int): Int {
        var z = 0
        for (i in 7 downTo 0) {
            z = (z shl 1) xor ((z ushr 7) * 0x11D)
            z = z xor (((y ushr i) and 1) * x)
        }
        return z and 0xFF
    }

    private fun divisor(degree: Int): IntArray {
        val result = IntArray(degree)
        result[degree - 1] = 1
        var root = 1
        for (i in 0 until degree) {
            for (j in 0 until degree) {
                result[j] = multiply(result[j], root)
                if (j + 1 < degree) result[j] = result[j] xor result[j + 1]
            }
            root = multiply(root, 0x02)
        }
        return result
    }

    private fun remainder(data: IntArray, divisor: IntArray): IntArray {
        val result = IntArray(divisor.size)
        for (b in data) {
            val factor = b xor result[0]
            System.arraycopy(result, 1, result, 0, result.size - 1)
            result[result.size - 1] = 0
            for (i in result.indices) result[i] = result[i] xor multiply(divisor[i], factor)
        }
        return result
    }

    private class Grid(val version: Int) {
        val size = version * 4 + 17
        val modules = Array(size) { BooleanArray(size) }
        private val function = Array(size) { BooleanArray(size) }

        private fun set(x: Int, y: Int, dark: Boolean) {
            modules[y][x] = dark
            function[y][x] = true
        }

        fun drawFunctionPatterns() {
            for (i in 0 until size) {
                set(6, i, i % 2 == 0)
                set(i, 6, i % 2 == 0)
            }
            finder(3, 3)
            finder(size - 4, 3)
            finder(3, size - 4)
            val positions = alignmentPositions()
            val last = positions.size - 1
            for (i in positions.indices) {
                for (j in positions.indices) {
                    if ((i == 0 && j == 0) || (i == 0 && j == last) || (i == last && j == 0)) continue
                    for (dy in -2..2) for (dx in -2..2) {
                        set(positions[i] + dx, positions[j] + dy, maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != 1)
                    }
                }
            }
            drawFormat(0)
            if (version >= 7) {
                var rem = version
                repeat(12) { rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25) }
                val bits = (version shl 12) or rem
                for (i in 0 until 18) {
                    val dark = (bits ushr i) and 1 == 1
                    val a = size - 11 + i % 3
                    val b = i / 3
                    set(a, b, dark)
                    set(b, a, dark)
                }
            }
        }

        private fun finder(x: Int, y: Int) {
            for (dy in -4..4) for (dx in -4..4) {
                val distance = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                val xx = x + dx
                val yy = y + dy
                if (xx in 0 until size && yy in 0 until size) set(xx, yy, distance != 2 && distance != 4)
            }
        }

        private fun alignmentPositions(): IntArray {
            if (version == 1) return IntArray(0)
            val count = version / 7 + 2
            val step = (version * 4 + count * 2 + 1) / (count * 2 - 2) * 2
            val result = IntArray(count)
            result[0] = 6
            var pos = size - 7
            for (i in count - 1 downTo 1) {
                result[i] = pos
                pos -= step
            }
            return result
        }

        fun drawFormat(mask: Int) {
            val data = (FORMAT_MEDIUM shl 3) or mask
            var rem = data
            repeat(10) { rem = (rem shl 1) xor ((rem ushr 9) * 0x537) }
            val bits = ((data shl 10) or rem) xor 0x5412
            fun bit(i: Int) = (bits ushr i) and 1 == 1
            for (i in 0..5) set(8, i, bit(i))
            set(8, 7, bit(6))
            set(8, 8, bit(7))
            set(7, 8, bit(8))
            for (i in 9 until 15) set(14 - i, 8, bit(i))
            for (i in 0 until 8) set(size - 1 - i, 8, bit(i))
            for (i in 8 until 15) set(8, size - 15 + i, bit(i))
            set(8, size - 8, true)
        }

        fun drawCodewords(data: IntArray) {
            var i = 0
            var right = size - 1
            while (right >= 1) {
                if (right == 6) right = 5
                for (vert in 0 until size) {
                    for (j in 0..1) {
                        val x = right - j
                        val upward = (right + 1) and 2 == 0
                        val y = if (upward) size - 1 - vert else vert
                        if (!function[y][x] && i < data.size * 8) {
                            modules[y][x] = (data[i ushr 3] ushr (7 - (i and 7))) and 1 == 1
                            i++
                        }
                    }
                }
                right -= 2
            }
        }

        fun applyMask(mask: Int) {
            for (y in 0 until size) for (x in 0 until size) {
                if (function[y][x]) continue
                val invert = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> (x / 3 + y / 2) % 2 == 0
                    5 -> x * y % 2 + x * y % 3 == 0
                    6 -> (x * y % 2 + x * y % 3) % 2 == 0
                    else -> ((x + y) % 2 + x * y % 3) % 2 == 0
                }
                if (invert) modules[y][x] = !modules[y][x]
            }
        }

        /** The standard's four penalty rules; the mask with the lowest score is kept. */
        fun penalty(): Int {
            var score = 0
            for (pass in 0..1) {
                for (a in 0 until size) {
                    var run = 1
                    for (b in 1 until size) {
                        val here = if (pass == 0) modules[a][b] else modules[b][a]
                        val before = if (pass == 0) modules[a][b - 1] else modules[b - 1][a]
                        if (here == before) {
                            run++
                            if (run == 5) score += 3 else if (run > 5) score++
                        } else {
                            run = 1
                        }
                    }
                }
            }
            for (y in 0 until size - 1) for (x in 0 until size - 1) {
                val c = modules[y][x]
                if (c == modules[y][x + 1] && c == modules[y + 1][x] && c == modules[y + 1][x + 1]) score += 3
            }
            val pattern = booleanArrayOf(true, false, true, true, true, false, true)
            for (pass in 0..1) {
                for (a in 0 until size) {
                    for (b in 0..size - 7) {
                        var match = true
                        for (k in 0 until 7) {
                            val m = if (pass == 0) modules[a][b + k] else modules[b + k][a]
                            if (m != pattern[k]) {
                                match = false
                                break
                            }
                        }
                        if (!match) continue
                        // Beyond the edge is the light quiet zone.
                        fun light(from: Int, to: Int): Boolean {
                            for (k in from until to) {
                                if (k !in 0 until size) continue
                                if (if (pass == 0) modules[a][k] else modules[k][a]) return false
                            }
                            return true
                        }
                        if (light(b - 4, b)) score += 40
                        if (light(b + 7, b + 11)) score += 40
                    }
                }
            }
            val dark = modules.sumOf { row -> row.count { it } }
            val total = size * size
            val k = (kotlin.math.abs(dark * 20 - total * 10) + total - 1) / total - 1
            score += k * 10
            return score
        }
    }
}
