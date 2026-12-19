package com.montajpro.core.tracking

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * What a player looked like, pixel by pixel, the last time the detector saw him clearly: a small grid
 * of colours over his box. When the detector misses him for a few frames (he turns, is half hidden,
 * runs past someone), the grid is looked for around where he was heading, so that the ring stays on
 * him instead of drifting along a guess.
 */
class PlayerPatch private constructor(private val values: FloatArray, private val aspect: Float) {

    /** Where the grid fits best around [guess], and how well (−1 to 1), or null if nowhere near it. */
    fun find(picture: Picture, guess: TrackBox): Match? {
        val height = guess.height
        if (height < MIN_HEIGHT) return null
        val width = height * aspect
        val coarse = height / ROWS
        var best: Match? = null
        // A coarse look over the reach, then a fine one around the best place.
        for (pass in 0..1) {
            val step = if (pass == 0) coarse else coarse / 3f
            val reachX = if (pass == 0) height * REACH_ACROSS else coarse
            val reachY = if (pass == 0) height * REACH_DOWN else coarse
            val centreX = best?.box?.cx ?: guess.cx
            val centreY = best?.box?.cy ?: guess.cy
            val countX = (reachX / step).roundToInt()
            val countY = (reachY / step).roundToInt()
            for (iy in -countY..countY) {
                for (ix in -countX..countX) {
                    val box = TrackBox(centreX + ix * step, centreY + iy * step, width, height)
                    val score = score(picture, box) ?: continue
                    if (best == null || score > best.score) best = Match(box, score)
                }
            }
        }
        return best
    }

    private fun score(picture: Picture, box: TrackBox): Float? {
        val sample = sample(picture, box) ?: return null
        return correlation(values, sample)
    }

    data class Match(val box: TrackBox, val score: Float)

    companion object {
        private const val COLUMNS = 8
        private const val ROWS = 16

        /** Too small a player has too few pixels to be told from the grass around him. */
        private const val MIN_HEIGHT = 14f

        /** How far from the guess he is looked for, in his own height. */
        private const val REACH_ACROSS = 0.6f
        private const val REACH_DOWN = 0.3f

        /** The grid as it shows in [box], or null when the box is not inside the picture. */
        fun of(picture: Picture, box: TrackBox): PlayerPatch? {
            if (box.height < MIN_HEIGHT) return null
            val values = sample(picture, box) ?: return null
            // A patch of one colour (grass, a board) would fit anywhere.
            if (spread(values) < 12f) return null
            return PlayerPatch(values, box.width / box.height)
        }

        private fun sample(picture: Picture, box: TrackBox): FloatArray? {
            if (box.left < 0f || box.top < 0f || box.right >= picture.width || box.bottom >= picture.height) return null
            val out = FloatArray(COLUMNS * ROWS * 3)
            var k = 0
            for (row in 0 until ROWS) {
                val y = min(picture.height - 1, max(0, (box.top + (row + 0.5f) * box.height / ROWS).toInt()))
                for (column in 0 until COLUMNS) {
                    val x = min(picture.width - 1, max(0, (box.left + (column + 0.5f) * box.width / COLUMNS).toInt()))
                    val rgb = picture.rgb(x, y)
                    out[k++] = ((rgb shr 16) and 255).toFloat()
                    out[k++] = ((rgb shr 8) and 255).toFloat()
                    out[k++] = (rgb and 255).toFloat()
                }
            }
            return out
        }

        /** How much the colours vary over the grid, channel by channel. */
        private fun spread(values: FloatArray): Float {
            var total = 0f
            for (channel in 0 until 3) {
                var sum = 0f
                var count = 0
                for (i in channel until values.size step 3) {
                    sum += values[i]
                    count++
                }
                val mean = sum / count
                var squares = 0f
                for (i in channel until values.size step 3) squares += (values[i] - mean) * (values[i] - mean)
                total += sqrt(squares / count)
            }
            return total / 3
        }

        /** Normalised cross-correlation: 1 when the two grids differ only in brightness and contrast. */
        fun correlation(a: FloatArray, b: FloatArray): Float {
            val ma = a.average().toFloat()
            val mb = b.average().toFloat()
            var ab = 0f
            var aa = 0f
            var bb = 0f
            for (i in a.indices) {
                val da = a[i] - ma
                val db = b[i] - mb
                ab += da * db
                aa += da * da
                bb += db * db
            }
            if (aa <= 0f || bb <= 0f) return 0f
            return ab / sqrt(aa * bb)
        }
    }
}
