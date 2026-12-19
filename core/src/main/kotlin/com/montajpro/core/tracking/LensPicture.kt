package com.montajpro.core.tracking

import kotlin.math.ceil
import kotlin.math.max

/**
 * A small copy of the frame a player is being chosen on, for the lens above the finger, taken
 * from the video itself so that it does not depend on what the screen lets be copied.
 *
 * [pixels] are 0xAARRGGBB, row after row. [origin], [across] and [down] are where the picture's
 * top left corner, the right end of its top edge and the bottom end of its left edge fall on the
 * film, as parts of the film's frame. The way the picture is placed on the film only turns,
 * mirrors, grows and shifts it, so these three places say where every point of it falls.
 */
class LensPicture(
    val width: Int,
    val height: Int,
    val pixels: IntArray,
    val origin: Place,
    val across: Place,
    val down: Place,
) {
    /** Where a part of the picture ([x] and [y] from 0 to 1) falls on the film. */
    fun onFilm(x: Float, y: Float) = Place(
        origin.x + x * (across.x - origin.x) + y * (down.x - origin.x),
        origin.y + x * (across.y - origin.y) + y * (down.y - origin.y),
    )

    companion object {
        /** Large enough for a lens three times larger than the picture on a phone. */
        const val LONGEST = 960

        fun of(picture: Picture, target: FollowTarget): LensPicture {
            val step = max(1, ceil(max(picture.width, picture.height) / LONGEST.toFloat()).toInt())
            val width = max(1, picture.width / step)
            val height = max(1, picture.height / step)
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val sy = (y * step + step / 2).coerceAtMost(picture.height - 1)
                for (x in 0 until width) {
                    val sx = (x * step + step / 2).coerceAtMost(picture.width - 1)
                    pixels[y * width + x] = OPAQUE or (picture.rgb(sx, sy) and 0xFFFFFF)
                }
            }
            val map = target.place(picture.width, picture.height)
            val pose = target.pose(target.filmUs(target.fromUs))
            return LensPicture(
                width, height, pixels,
                origin = map.toFilm(Place(0f, 0f), pose),
                across = map.toFilm(Place(1f, 0f), pose),
                down = map.toFilm(Place(0f, 1f), pose),
            )
        }

        private const val OPAQUE = 0xFF shl 24
    }
}
