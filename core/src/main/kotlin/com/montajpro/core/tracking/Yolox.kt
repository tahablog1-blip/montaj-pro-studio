package com.montajpro.core.tracking

import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * What goes into a YOLOX detector and what comes out of it. Only people are read; the rest of the
 * eighty kinds the model knows are ignored.
 *
 * The model is the "nano" one published by Megvii under the Apache 2.0 licence.
 */
object Yolox {
    /** The model's picture is this many pixels on each side. */
    const val SIZE = 416

    private const val PAD = 114f
    private const val ROW = 85
    private const val PERSON = 5

    /** Where the class scores start in a row, and the ball's place among the eighty kinds. */
    private const val CLASSES = 5
    const val SPORTS_BALL = 32
    private val STRIDES = intArrayOf(8, 16, 32)

    /** How many boxes the model proposes for a picture of [size]. */
    fun rows(size: Int = SIZE): Int = STRIDES.sumOf { (size / it) * (size / it) }

    /** The model's pixels for each pixel of the region: the region keeps its shape. */
    fun scale(region: Region, size: Int = SIZE): Float = min(size / region.width, size / region.height)

    /**
     * Fills [into] with the region of a picture as the model wants it: blue, green and red planes of
     * [size] squared, 0 to 255, with the region at the top left and grey where it does not reach.
     */
    fun fill(picture: Picture, region: Region, into: FloatArray, size: Int = SIZE) {
        require(into.size == 3 * size * size)
        into.fill(PAD)
        val scale = scale(region, size)
        val across = min(size, (region.width * scale).roundToInt())
        val down = min(size, (region.height * scale).roundToInt())
        val plane = size * size
        val lastX = picture.width - 1
        val lastY = picture.height - 1
        val x0 = IntArray(across)
        val x1 = IntArray(across)
        val wx = FloatArray(across)
        for (i in 0 until across) {
            val source = region.left + (i + 0.5f) / scale - 0.5f
            val base = floor(source)
            x0[i] = base.toInt().coerceIn(0, lastX)
            x1[i] = (base.toInt() + 1).coerceIn(0, lastX)
            wx[i] = source - base
        }
        for (j in 0 until down) {
            val source = region.top + (j + 0.5f) / scale - 0.5f
            val base = floor(source)
            val y0 = base.toInt().coerceIn(0, lastY)
            val y1 = (base.toInt() + 1).coerceIn(0, lastY)
            val wy = source - base
            val row = j * size
            for (i in 0 until across) {
                val a = picture.rgb(x0[i], y0)
                val b = picture.rgb(x1[i], y0)
                val c = picture.rgb(x0[i], y1)
                val d = picture.rgb(x1[i], y1)
                val right = wx[i]
                for (channel in 0..2) {
                    // Blue first: that is the order the model was trained with.
                    val shift = channel * 8
                    val upper = (a shr shift and 0xFF) * (1 - right) + (b shr shift and 0xFF) * right
                    val lower = (c shr shift and 0xFF) * (1 - right) + (d shr shift and 0xFF) * right
                    into[channel * plane + row + i] = upper * (1 - wy) + lower * wy
                }
            }
        }
    }

    /**
     * Reads the people out of the model's answer, [output] being its rows one after the other, and
     * gives their boxes in the pixels of the picture the [region] was cut from.
     */
    fun people(output: FloatArray, region: Region, threshold: Float = PlayerTracker.FAINT, size: Int = SIZE): List<Detection> =
        distinct(things(output, region, PERSON - CLASSES, threshold, size))

    /**
     * The boxes of one of the eighty kinds ([kind] counted from 0, people being 0 and the ball
     * [SPORTS_BALL]), not merged, in the pixels of the picture the [region] was cut from.
     */
    fun things(output: FloatArray, region: Region, kind: Int, threshold: Float, size: Int = SIZE, smallest: Float = 4f): List<Detection> {
        require(output.size == rows(size) * ROW) { "Unexpected answer of ${output.size} values" }
        val scale = scale(region, size)
        val found = ArrayList<Detection>()
        var row = 0
        for (stride in STRIDES) {
            val cells = size / stride
            for (y in 0 until cells) {
                for (x in 0 until cells) {
                    val at = row * ROW
                    row++
                    val score = output[at + 4] * output[at + CLASSES + kind]
                    if (score.isNaN() || score <= threshold) continue
                    val cx = (output[at] + x) * stride / scale
                    val cy = (output[at + 1] + y) * stride / scale
                    val w = exp(output[at + 2]) * stride / scale
                    val h = exp(output[at + 3]) * stride / scale
                    if (!w.isFinite() || !h.isFinite()) continue
                    // Cut to the region: nothing outside it was seen.
                    val left = (cx - w / 2).coerceIn(0f, region.width)
                    val top = (cy - h / 2).coerceIn(0f, region.height)
                    val right = (cx + w / 2).coerceIn(0f, region.width)
                    val bottom = (cy + h / 2).coerceIn(0f, region.height)
                    if (right - left < 2f || bottom - top < smallest) continue
                    val box = TrackBox.edges(left, top, right, bottom).movedBy(region.left, region.top)
                    found.add(Detection(box, score))
                }
            }
        }
        return found
    }

    /** One box for each person: the surest of those that cover the same place. */
    fun distinct(found: List<Detection>, overlap: Float = 0.55f, inside: Float = 0.85f): List<Detection> {
        val kept = ArrayList<Detection>()
        for (next in found.sortedByDescending { it.score }) {
            if (kept.none { it.box.overlap(next.box) >= overlap || it.box.inside(next.box) >= inside }) {
                kept.add(next)
            }
        }
        return kept
    }
}
