package com.montajpro.core.scopes

/**
 * What a frame's light and colour look like as numbers: how many pixels have each brightness
 * (the histogram, for luma and for red, green and blue), and how bright each column of the
 * picture is from left to right (the waveform). Each list is scaled so its biggest value is 1.
 */
data class ScopeData(
    val luma: FloatArray,
    val red: FloatArray,
    val green: FloatArray,
    val blue: FloatArray,
    /** [WAVE_COLUMNS] columns of [LEVELS] levels each, the darkest level first. */
    val wave: FloatArray,
    /** Share of pixels that are pure black or pure white, which lose detail. */
    val clippedDark: Float,
    val clippedLight: Float,
) {
    override fun equals(other: Any?): Boolean = other is ScopeData && luma.contentEquals(other.luma) &&
        red.contentEquals(other.red) && green.contentEquals(other.green) && blue.contentEquals(other.blue) &&
        wave.contentEquals(other.wave) && clippedDark == other.clippedDark && clippedLight == other.clippedLight

    override fun hashCode(): Int = luma.contentHashCode() * 31 + wave.contentHashCode()

    companion object {
        const val LEVELS = 64
        const val WAVE_COLUMNS = 64
    }
}

object Scopes {
    /** [pixels] are ARGB, [width] by [height], row after row. */
    fun read(pixels: IntArray, width: Int, height: Int): ScopeData {
        val levels = ScopeData.LEVELS
        val columns = ScopeData.WAVE_COLUMNS
        val luma = FloatArray(levels)
        val red = FloatArray(levels)
        val green = FloatArray(levels)
        val blue = FloatArray(levels)
        val wave = FloatArray(columns * levels)
        var dark = 0
        var light = 0
        val count = minOf(pixels.size, width * height)
        for (i in 0 until count) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val y = ((299 * r + 587 * g + 114 * b) / 1000).coerceIn(0, 255)
            val level = y * levels / 256
            luma[level]++
            red[r * levels / 256]++
            green[g * levels / 256]++
            blue[b * levels / 256]++
            val column = (i % width) * columns / width
            wave[column * levels + level]++
            if (y <= 2) dark++
            if (y >= 253) light++
        }
        return ScopeData(
            luma.scaled(), red.scaled(), green.scaled(), blue.scaled(), wave.scaledByColumn(columns, levels),
            if (count == 0) 0f else dark.toFloat() / count,
            if (count == 0) 0f else light.toFloat() / count,
        )
    }

    private fun FloatArray.scaled(): FloatArray {
        val top = max() .coerceAtLeast(1f)
        return FloatArray(size) { this[it] / top }
    }

    /** Each column on its own scale, with a square root so a few pixels still show. */
    private fun FloatArray.scaledByColumn(columns: Int, levels: Int): FloatArray {
        val out = FloatArray(size)
        for (col in 0 until columns) {
            var top = 1f
            for (l in 0 until levels) top = maxOf(top, this[col * levels + l])
            for (l in 0 until levels) out[col * levels + l] = kotlin.math.sqrt(this[col * levels + l] / top)
        }
        return out
    }
}
