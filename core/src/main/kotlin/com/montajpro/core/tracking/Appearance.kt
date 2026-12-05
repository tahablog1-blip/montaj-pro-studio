package com.montajpro.core.tracking

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The colours a person wears: one tally for the shirt and one for what is below it. It tells two
 * teams apart; it cannot tell apart two players of the same team.
 */
class Appearance private constructor(private val bins: FloatArray) {

    /** 0 for nothing in common, 1 for the same colours in the same shares. */
    fun similarity(other: Appearance): Float {
        var sum = 0f
        for (i in bins.indices) sum += sqrt(bins[i] * other.bins[i])
        // Each of the two halves adds up to at most one.
        return (sum / 2).coerceIn(0f, 1f)
    }

    /** These colours, moved [weight] of the way towards [other]. */
    fun towards(other: Appearance, weight: Float): Appearance =
        Appearance(FloatArray(bins.size) { bins[it] * (1 - weight) + other.bins[it] * weight })

    companion object {
        private const val HUES = 12
        private const val SHADES = 4

        /** Hues in two strengths, then greys from black to white. */
        private const val PART = HUES * 2 + SHADES

        /** The colours of the person in [box], or null if the box is too small to say. */
        fun of(picture: Picture, box: TrackBox): Appearance? {
            if (box.width < 4f || box.height < 10f) return null
            val bins = FloatArray(PART * 2)
            // The middle of the shirt, then the middle of shorts and legs: little grass in either.
            val shirt = tally(picture, box, 0.28f, 0.72f, 0.18f, 0.48f, bins, 0)
            val below = tally(picture, box, 0.3f, 0.7f, 0.52f, 0.76f, bins, PART)
            return if (shirt && below) Appearance(bins) else null
        }

        private fun tally(
            picture: Picture,
            box: TrackBox,
            fromX: Float,
            toX: Float,
            fromY: Float,
            toY: Float,
            bins: FloatArray,
            offset: Int,
        ): Boolean {
            val left = max(0, floor(box.left + box.width * fromX).toInt())
            val right = min(picture.width, floor(box.left + box.width * toX).toInt() + 1)
            val top = max(0, floor(box.top + box.height * fromY).toInt())
            val bottom = min(picture.height, floor(box.top + box.height * toY).toInt() + 1)
            if (right <= left || bottom <= top) return false
            // No more than a few hundred pixels, however large the person.
            val stepX = max(1, (right - left) / 20)
            val stepY = max(1, (bottom - top) / 20)
            var count = 0
            var y = top
            while (y < bottom) {
                var x = left
                while (x < right) {
                    add(picture.rgb(x, y), bins, offset)
                    count++
                    x += stepX
                }
                y += stepY
            }
            if (count == 0) return false
            for (i in offset until offset + PART) bins[i] /= count
            return true
        }

        /** Puts one colour in its bin, shared between neighbouring hues so that a small shift is small. */
        private fun add(rgb: Int, bins: FloatArray, offset: Int) {
            val r = (rgb shr 16 and 0xFF) / 255f
            val g = (rgb shr 8 and 0xFF) / 255f
            val b = (rgb and 0xFF) / 255f
            val high = maxOf(r, g, b)
            val range = high - minOf(r, g, b)
            val saturation = if (high <= 0f) 0f else range / high
            if (saturation < 0.25f || high < 0.18f) {
                val shade = (high * SHADES).toInt().coerceIn(0, SHADES - 1)
                bins[offset + HUES * 2 + shade] += 1f
                return
            }
            var hue = when (high) {
                r -> ((g - b) / range + 6f) % 6f
                g -> (b - r) / range + 2f
                else -> (r - g) / range + 4f
            } / 6f * HUES - 0.5f
            if (hue < 0) hue += HUES
            val first = hue.toInt() % HUES
            val share = hue - hue.toInt()
            val strength = if (saturation < 0.6f) 0 else HUES
            bins[offset + strength + first] += 1f - share
            bins[offset + strength + (first + 1) % HUES] += share
        }
    }
}
