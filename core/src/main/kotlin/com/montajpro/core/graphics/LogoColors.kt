package com.montajpro.core.graphics

/** Chooses a team's two colours from the pixels of its crest. */
object LogoColors {

    private const val BUCKETS = 24

    /**
     * @param pixels 0xAARRGGBB; a small copy of the picture is enough.
     * @return the main colour and a second one that stands out against it, or null when the picture
     * is empty.
     */
    fun pick(pixels: IntArray): Pair<Long, Long>? {
        val counts = HashMap<Int, Bucket>()
        for (pixel in pixels) {
            if ((pixel ushr 24) < 200) continue
            val r = pixel shr 16 and 0xFF
            val g = pixel shr 8 and 0xFF
            val b = pixel and 0xFF
            val key = (r * (BUCKETS - 1) / 255) * BUCKETS * BUCKETS +
                (g * (BUCKETS - 1) / 255) * BUCKETS + b * (BUCKETS - 1) / 255
            counts.getOrPut(key) { Bucket() }.add(r, g, b)
        }
        if (counts.isEmpty()) return null
        val buckets = counts.values.toList()
        // A strong colour counts for more than the white or black around it.
        val main = buckets.maxBy { it.count * (0.15 + it.saturation()) }.color()
        val second = buckets
            .filter { distance(it.color(), main) > 0.28 }
            .maxByOrNull { it.count * (0.35 + it.saturation()) }
            ?.color()
            ?: if (lightness(main) > 0.55) 0xFF101018.toInt() else 0xFFFFFFFF.toInt()
        return (main.toLong() and 0xFFFFFFFF) to (second.toLong() and 0xFFFFFFFF)
    }

    private class Bucket {
        var count = 0
        private var red = 0L
        private var green = 0L
        private var blue = 0L

        fun add(r: Int, g: Int, b: Int) {
            count++
            red += r
            green += g
            blue += b
        }

        fun color(): Int = (0xFF shl 24) or
            ((red / count).toInt() shl 16) or ((green / count).toInt() shl 8) or (blue / count).toInt()

        fun saturation(): Double {
            val c = color()
            val r = c shr 16 and 0xFF
            val g = c shr 8 and 0xFF
            val b = c and 0xFF
            val high = maxOf(r, g, b)
            return if (high == 0) 0.0 else (high - minOf(r, g, b)) / 255.0
        }
    }

    private fun distance(a: Int, b: Int): Double {
        val r = (a shr 16 and 0xFF) - (b shr 16 and 0xFF)
        val g = (a shr 8 and 0xFF) - (b shr 8 and 0xFF)
        val bl = (a and 0xFF) - (b and 0xFF)
        return kotlin.math.sqrt((r * r + g * g + bl * bl).toDouble()) / 441.7
    }

    private fun lightness(c: Int): Double =
        (0.299 * (c shr 16 and 0xFF) + 0.587 * (c shr 8 and 0xFF) + 0.114 * (c and 0xFF)) / 255
}
