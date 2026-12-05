package com.montajpro.core.tracking

import com.montajpro.core.motion.Pose
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** A place as parts of a picture: 0,0 is its top left corner and 1,1 its bottom right. */
data class Place(val x: Float, val y: Float)

/**
 * Between places in a source video and places on the film's frame, the way the composition puts
 * the clip there: mirrored, turned, fitted or filled, then moved by the clip's own movement.
 * [sourceWidth] and [sourceHeight] are those of the picture as it is shown, upright.
 */
class FrameMapping(
    sourceWidth: Int,
    sourceHeight: Int,
    private val filmWidth: Int,
    private val filmHeight: Int,
    private val mirrored: Boolean = false,
    rotationDegrees: Int = 0,
    fill: Boolean = false,
) {
    private val quarters = (((rotationDegrees % 360) + 360) % 360) / 90

    /** How much of the film's width and height the clip's picture covers; over 1 when cropped. */
    private val across: Float
    private val down: Float

    init {
        val turned = quarters % 2 == 1
        val width = (if (turned) sourceHeight else sourceWidth).coerceAtLeast(1).toFloat()
        val height = (if (turned) sourceWidth else sourceHeight).coerceAtLeast(1).toFloat()
        val wide = filmWidth / width
        val high = filmHeight / height
        val scale = if (fill) max(wide, high) else min(wide, high)
        across = width * scale / filmWidth
        down = height * scale / filmHeight
    }

    fun toFilm(place: Place, pose: Pose = Pose()): Place {
        val u = if (mirrored) 1f - place.x else place.x
        val v = place.y
        val turned = when (quarters) {
            1 -> Place(1f - v, u)
            2 -> Place(1f - u, 1f - v)
            3 -> Place(v, 1f - u)
            else -> Place(u, v)
        }
        val x = 0.5f + (turned.x - 0.5f) * across
        val y = 0.5f + (turned.y - 0.5f) * down
        // The movement turns and grows the picture about its middle, in pixels, then shifts it.
        val px = (x - 0.5f) * filmWidth * pose.scale
        val py = (y - 0.5f) * filmHeight * pose.scale
        val angle = Math.toRadians(pose.rotationDegrees.toDouble())
        val c = cos(angle).toFloat()
        val s = sin(angle).toFloat()
        return Place(
            0.5f + (c * px - s * py) / filmWidth + pose.dx,
            0.5f + (s * px + c * py) / filmHeight + pose.dy,
        )
    }

    fun toSource(place: Place, pose: Pose = Pose()): Place {
        val qx = (place.x - pose.dx - 0.5f) * filmWidth
        val qy = (place.y - pose.dy - 0.5f) * filmHeight
        val angle = Math.toRadians(pose.rotationDegrees.toDouble())
        val c = cos(angle).toFloat()
        val s = sin(angle).toFloat()
        val scale = pose.scale.coerceAtLeast(0.001f)
        val x = 0.5f + (c * qx + s * qy) / scale / filmWidth
        val y = 0.5f + (-s * qx + c * qy) / scale / filmHeight
        val tx = 0.5f + (x - 0.5f) / across
        val ty = 0.5f + (y - 0.5f) / down
        val upright = when (quarters) {
            1 -> Place(ty, 1f - tx)
            2 -> Place(1f - tx, 1f - ty)
            3 -> Place(1f - ty, tx)
            else -> Place(tx, ty)
        }
        return Place(if (mirrored) 1f - upright.x else upright.x, upright.y)
    }
}
