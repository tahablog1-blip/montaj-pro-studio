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

        /** Below this share of pixels other than grass, the kit is taken to be grass coloured. */
        private const val KIT_SHARE = 0.2f

        /** How far, in levels of each colour together, a pixel may be from the ground to count as ground. */
        private const val GROUND_NEAR = 45

        /** The colours of the person in [box], or null if the box is too small to say. */
        fun of(picture: Picture, box: TrackBox): Appearance? {
            if (box.width < 4f || box.height < 10f) return null
            val bins = FloatArray(PART * 2)
            val ground = ground(picture, box)
            // The middle of the shirt, then the middle of shorts and legs: little grass in either.
            val shirt = tally(picture, box, 0.28f, 0.72f, 0.18f, 0.48f, bins, 0, ground)
            val below = tally(picture, box, 0.3f, 0.7f, 0.52f, 0.76f, bins, PART, ground)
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
            ground: Int?,
        ): Boolean {
            val left = max(0, floor(box.left + box.width * fromX).toInt())
            val right = min(picture.width, floor(box.left + box.width * toX).toInt() + 1)
            val top = max(0, floor(box.top + box.height * fromY).toInt())
            val bottom = min(picture.height, floor(box.top + box.height * toY).toInt() + 1)
            if (right <= left || bottom <= top) return false
            // No more than a few hundred pixels, however large the person.
            val stepX = max(1, (right - left) / 20)
            val stepY = max(1, (bottom - top) / 20)
            // Grass showing round a small, far player would make every kit look alike: it is left
            // out, unless the kit itself is mostly the colour of grass.
            val own = FloatArray(PART)
            val grass = FloatArray(PART)
            var count = 0
            var kept = 0
            var y = top
            while (y < bottom) {
                var x = left
                while (x < right) {
                    val rgb = picture.rgb(x, y)
                    if (if (ground != null) near(rgb, ground) else Pitch.isGrass(rgb)) {
                        add(rgb, grass, 0)
                    } else {
                        add(rgb, own, 0)
                        kept++
                    }
                    count++
                    x += stepX
                }
                y += stepY
            }
            if (count == 0) return false
            val useOwn = kept >= count * KIT_SHARE
            val total = if (useOwn) kept else count
            for (i in 0 until PART) bins[offset + i] = (own[i] + if (useOwn) 0f else grass[i]) / total
            return true
        }

        /**
         * The colour of the ground just beside the person, left and right of him at the height of
         * his body: the middle value of each channel, so that a neighbour there does not count. Null
         * when it is not grass, or nothing beside him can be seen.
         */
        private fun ground(picture: Picture, box: TrackBox): Int? {
            val reds = ArrayList<Int>()
            val greens = ArrayList<Int>()
            val blues = ArrayList<Int>()
            val gap = max(2f, box.width * 0.15f)
            val reach = max(3f, box.width * 0.5f)
            for (side in intArrayOf(-1, 1)) {
                for (k in 0 until 4) {
                    val x = (if (side < 0) box.left - gap - reach * k / 3f else box.right + gap + reach * k / 3f).toInt()
                    if (x < 0 || x >= picture.width) continue
                    for (j in 0 until 6) {
                        val y = (box.top + box.height * (0.2f + 0.1f * j)).toInt()
                        if (y < 0 || y >= picture.height) continue
                        val rgb = picture.rgb(x, y)
                        reds.add(rgb shr 16 and 0xFF)
                        greens.add(rgb shr 8 and 0xFF)
                        blues.add(rgb and 0xFF)
                    }
                }
            }
            if (reds.size < 8) return null
            reds.sort()
            greens.sort()
            blues.sort()
            val m = reds.size / 2
            val rgb = (reds[m] shl 16) or (greens[m] shl 8) or blues[m]
            return if (Pitch.isGrass(rgb)) rgb else null
        }

        /** Whether two colours are close enough to be the same ground under different light. */
        private fun near(a: Int, b: Int): Boolean {
            val dr = (a shr 16 and 0xFF) - (b shr 16 and 0xFF)
            val dg = (a shr 8 and 0xFF) - (b shr 8 and 0xFF)
            val db = (a and 0xFF) - (b and 0xFF)
            return dr * dr + dg * dg + db * db < GROUND_NEAR * GROUND_NEAR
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
