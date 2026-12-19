package com.montajpro.core.tracking

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** A very small grey copy of a frame, enough to see which way the camera turned. */
class Thumb(val width: Int, val height: Int, val luma: IntArray) {
    /** The same picture at half the size, for a first rough look. */
    fun half(): Thumb {
        val w = width / 2
        val h = height / 2
        val out = IntArray(w * h)
        for (j in 0 until h) {
            for (i in 0 until w) {
                val at = j * 2 * width + i * 2
                out[j * w + i] = (luma[at] + luma[at + 1] + luma[at + width] + luma[at + width + 1]) / 4
            }
        }
        return Thumb(w, h, out)
    }

    companion object {
        fun of(picture: Picture, width: Int = 192): Thumb {
            val w = min(width, picture.width)
            val h = max(1, (picture.height.toLong() * w / picture.width).toInt())
            val luma = IntArray(w * h)
            val stepX = picture.width.toFloat() / w
            val stepY = picture.height.toFloat() / h
            for (j in 0 until h) {
                for (i in 0 until w) {
                    // Four samples spread over the cell, so that thin pitch lines do not flicker.
                    var sum = 0
                    for (s in 0..3) {
                        val x = ((i + 0.25f + 0.5f * (s and 1)) * stepX).toInt().coerceAtMost(picture.width - 1)
                        val y = ((j + 0.25f + 0.5f * (s shr 1)) * stepY).toInt().coerceAtMost(picture.height - 1)
                        sum += picture.luma(x, y)
                    }
                    luma[j * w + i] = sum / 4
                }
            }
            return Thumb(w, h, luma)
        }
    }
}

/**
 * How the whole picture moved from one frame to the next. [dx] and [dy] are parts of the frame:
 * something standing still on the pitch moves by this much on screen. [difference] is what remains
 * unexplained, in levels of grey.
 */
data class CameraShift(
    val dx: Float,
    val dy: Float,
    val difference: Float,
    /** The difference over the whole picture, players and stands included. */
    val whole: Float = difference,
) {
    companion object {
        val NONE = CameraShift(0f, 0f, 0f)
    }
}

object CameraMotion {
    private const val BLOCK = 8

    /** A frame that differs this much even after lining it up with the last one is another shot. */
    private const val CUT_DIFFERENCE = 26f

    /** Over the whole picture: a cut between two wide shots of grass differs mostly in the stands. */
    const val CUT_WHOLE = 18f

    /** How much frames of a steady wide shot differ over their whole picture. */
    const val USUAL_WHOLE = 6f

    /** Finds the shift that best lays [before] over [after]. [reach] is the furthest looked, as a part of the width. */
    fun between(before: Thumb, after: Thumb, reach: Float = 0.14f): CameraShift {
        if (before.width != after.width || before.height != after.height) return CameraShift(0f, 0f, 255f)
        // Everywhere at half the size first, then only around the best place at the full size.
        val small = before.half()
        val far = max(1, (small.width * reach).toInt())
        val rough = search(small, after.half(), 0, 0, far, far / 2)
        val fine = search(before, after, rough.first * 2, rough.second * 2, 2, 2)
        val bestX = fine.first
        val bestY = fine.second
        val still = cost(before, after, 0, 0)
        val raw = cost(before, after, bestX, bestY)
        if (still - raw < 0.25f) return CameraShift(0f, 0f, still, cost(before, after, 0, 0, 1f))
        val fineX = bestX + between(cost(before, after, bestX - 1, bestY), raw, cost(before, after, bestX + 1, bestY))
        val fineY = bestY + between(cost(before, after, bestX, bestY - 1), raw, cost(before, after, bestX, bestY + 1))
        return CameraShift(fineX / before.width, fineY / before.height, raw, cost(before, after, bestX, bestY, 1f))
    }

    /** The best shift within [acrossReach] and [downReach] of a first guess. */
    private fun search(before: Thumb, after: Thumb, fromX: Int, fromY: Int, acrossReach: Int, downReach: Int): Pair<Int, Int> {
        var bestX = fromX
        var bestY = fromY
        var best = Float.MAX_VALUE
        for (y in fromY - downReach..fromY + downReach) {
            for (x in fromX - acrossReach..fromX + acrossReach) {
                // A little against large shifts, so that a plain stretch of grass counts as still.
                val c = cost(before, after, x, y) * (1f + 0.001f * (abs(x) + abs(y)))
                if (c < best) {
                    best = c
                    bestX = x
                    bestY = y
                }
            }
        }
        return bestX to bestY
    }

    /** Where between its neighbours the lowest point of a parabola through three values lies. */
    private fun between(before: Float, at: Float, after: Float): Float {
        val bend = before - 2 * at + after
        return if (bend <= 0f) 0f else (0.5f * (before - after) / bend).coerceIn(-0.5f, 0.5f)
    }

    /**
     * The difference left when [after] is compared with [before] moved by [dx], [dy]. It is taken
     * from the quieter two thirds of small blocks, so that running players do not decide it.
     */
    private fun cost(before: Thumb, after: Thumb, dx: Int, dy: Int, share: Float = 2f / 3f): Float {
        val w = before.width
        val h = before.height
        val left = max(0, dx)
        val right = min(w, w + dx)
        val top = max(0, dy)
        val bottom = min(h, h + dy)
        if (right - left < w / 2 || bottom - top < h / 2) return 255f
        val blocks = FloatArray(((right - left) / BLOCK) * ((bottom - top) / BLOCK))
        if (blocks.isEmpty()) return 255f
        var n = 0
        var y = top
        while (y + BLOCK <= bottom) {
            var x = left
            while (x + BLOCK <= right) {
                var sum = 0
                for (j in 0 until BLOCK) {
                    val here = (y + j) * w + x
                    val there = (y + j - dy) * w + x - dx
                    for (i in 0 until BLOCK) sum += abs(after.luma[here + i] - before.luma[there + i])
                }
                blocks[n++] = sum / (BLOCK * BLOCK).toFloat()
                x += BLOCK
            }
            y += BLOCK
        }
        blocks.sort()
        val keep = max(1, (blocks.size * share).toInt())
        var total = 0f
        for (i in 0 until keep) total += blocks[i]
        return total / keep
    }

    /**
     * Whether the two frames are of different shots. [usual] is how much frames of this shot have
     * lately differed over their whole picture: a cut stands far out from it.
     */
    fun isCut(before: Thumb, after: Thumb, shift: CameraShift, usual: Float = USUAL_WHOLE): Boolean =
        shift.difference > CUT_DIFFERENCE || (shift.difference > 12f && shares(before, after) < 0.6f) ||
            shift.whole > max(CUT_WHOLE, usual * 3.5f)

    /** How much of their brightness two frames have in common, 0 to 1. */
    private fun shares(a: Thumb, b: Thumb): Float {
        val first = IntArray(16)
        val second = IntArray(16)
        a.luma.forEach { first[(it shr 4).coerceIn(0, 15)]++ }
        b.luma.forEach { second[(it shr 4).coerceIn(0, 15)]++ }
        var shared = 0
        for (i in 0..15) shared += min(first[i], second[i])
        return shared / a.luma.size.toFloat()
    }
}
