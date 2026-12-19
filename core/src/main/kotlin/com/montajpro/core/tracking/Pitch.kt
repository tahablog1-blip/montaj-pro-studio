package com.montajpro.core.tracking

import kotlin.math.max
import kotlin.math.min

/** The grass of a football pitch, to tell players on it from people around it. */
object Pitch {
    /** Whether a colour is grass: green well above red and blue, not too dark. */
    fun isGrass(rgb: Int): Boolean {
        val r = rgb shr 16 and 0xFF
        val g = rgb shr 8 and 0xFF
        val b = rgb and 0xFF
        return g > 45 && g > r + 12 && g > b + 12
    }

    /** How much of the ground at someone's feet, beside and below them, is grass. */
    fun grassAtFeet(picture: Picture, box: TrackBox): Float {
        val reach = max(box.width, box.height * 0.3f)
        val top = (box.bottom - box.height * 0.12f).toInt()
        val bottom = (box.bottom + box.height * 0.12f).toInt()
        val left = (box.left - reach).toInt()
        val right = (box.right + reach).toInt()
        var grass = 0
        var all = 0
        val stepX = max(1, (right - left) / 24)
        val stepY = max(1, (bottom - top) / 6)
        var y = max(0, top)
        while (y <= min(picture.height - 1, bottom)) {
            var x = max(0, left)
            while (x <= min(picture.width - 1, right)) {
                // The player's own legs are not ground.
                val onPlayer = x > box.left + box.width * 0.15f && x < box.right - box.width * 0.15f && y < box.bottom
                if (!onPlayer) {
                    all++
                    if (isGrass(picture.rgb(x, y))) grass++
                }
                x += stepX
            }
            y += stepY
        }
        return if (all == 0) 0f else grass.toFloat() / all
    }

    /** How much of the middle of [box] is grass. */
    fun grassIn(picture: Picture, box: TrackBox): Float {
        var grass = 0
        var all = 0
        val left = max(0, (box.left + box.width * 0.2f).toInt())
        val right = min(picture.width - 1, (box.right - box.width * 0.2f).toInt())
        val top = max(0, (box.top + box.height * 0.1f).toInt())
        val bottom = min(picture.height - 1, (box.bottom - box.height * 0.1f).toInt())
        val stepX = max(1, (right - left) / 10)
        val stepY = max(1, (bottom - top) / 16)
        var y = top
        while (y <= bottom) {
            var x = left
            while (x <= right) {
                all++
                if (isGrass(picture.rgb(x, y))) grass++
                x += stepX
            }
            y += stepY
        }
        return if (all == 0) 1f else grass.toFloat() / all
    }

    /** How much of the whole frame is grass: a wide shot of a match is mostly grass. */
    fun grassShare(picture: Picture): Float {
        var grass = 0
        var all = 0
        val stepX = max(1, picture.width / 48)
        val stepY = max(1, picture.height / 27)
        var y = stepY / 2
        while (y < picture.height) {
            var x = stepX / 2
            while (x < picture.width) {
                all++
                if (isGrass(picture.rgb(x, y))) grass++
                x += stepX
            }
            y += stepY
        }
        return if (all == 0) 0f else grass.toFloat() / all
    }
}
