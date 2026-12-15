package com.montajpro.core.tracking

import kotlin.math.max
import kotlin.math.min

/**
 * A decoded frame, the way up it is shown. Pixels are asked for one at a time, so that a frame can
 * stay in the decoder's own form until something looks at it.
 */
interface Picture {
    val width: Int
    val height: Int

    /** 0xRRGGBB of a pixel inside the picture. */
    fun rgb(x: Int, y: Int): Int

    /** Brightness, 0 to 255. Decoders know it without working out the colour. */
    fun luma(x: Int, y: Int): Int {
        val c = rgb(x, y)
        return ((c shr 16 and 0xFF) * 77 + (c shr 8 and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
    }
}

/** A picture held as one array of colours, row after row. */
class ArrayPicture(override val width: Int, override val height: Int, private val pixels: IntArray) : Picture {
    init {
        require(width > 0 && height > 0 && pixels.size == width * height)
    }

    override fun rgb(x: Int, y: Int): Int = pixels[y * width + x] and 0xFFFFFF

    companion object {
        /** A copy of [picture] kept for later, made smaller when it is wider than [widest]. */
        fun copyOf(picture: Picture, widest: Int = 960): ArrayPicture {
            val scale = min(1f, widest.toFloat() / picture.width)
            val w = max(1, (picture.width * scale).toInt())
            val h = max(1, (picture.height * scale).toInt())
            val step = picture.width.toFloat() / w
            val down = picture.height.toFloat() / h
            val pixels = IntArray(w * h)
            for (y in 0 until h) {
                val sy = min(picture.height - 1, (y * down + down / 2).toInt())
                for (x in 0 until w) pixels[y * w + x] = picture.rgb(min(picture.width - 1, (x * step + step / 2).toInt()), sy)
            }
            return ArrayPicture(w, h, pixels)
        }
    }
}

/** A part of a picture, in its pixels. */
data class Region(val left: Float, val top: Float, val width: Float, val height: Float) {
    companion object {
        fun whole(picture: Picture) = Region(0f, 0f, picture.width.toFloat(), picture.height.toFloat())

        /**
         * A square of [side] pixels around a point, moved and cut so that it stays inside a frame of
         * [frameWidth] by [frameHeight].
         */
        fun around(cx: Float, cy: Float, side: Float, frameWidth: Int, frameHeight: Int): Region {
            val w = min(max(side, 8f), frameWidth.toFloat())
            val h = min(max(side, 8f), frameHeight.toFloat())
            val left = (cx - w / 2).coerceIn(0f, frameWidth - w)
            val top = (cy - h / 2).coerceIn(0f, frameHeight - h)
            return Region(left, top, w, h)
        }
    }
}

/** A box around something in a picture, by its middle and size, in pixels. */
data class TrackBox(val cx: Float, val cy: Float, val width: Float, val height: Float) {
    val left: Float get() = cx - width / 2
    val right: Float get() = cx + width / 2
    val top: Float get() = cy - height / 2
    val bottom: Float get() = cy + height / 2
    val area: Float get() = max(0f, width) * max(0f, height)

    private fun shared(other: TrackBox): Float =
        max(0f, min(right, other.right) - max(left, other.left)) *
            max(0f, min(bottom, other.bottom) - max(top, other.top))

    /** How much two boxes cover each other, 0 to 1. */
    fun overlap(other: TrackBox): Float {
        val both = shared(other)
        return if (both <= 0f) 0f else both / (area + other.area - both)
    }

    /** How much of the smaller box lies inside the other one, 0 to 1. */
    fun inside(other: TrackBox): Float {
        val smaller = min(area, other.area)
        return if (smaller <= 0f) 0f else shared(other) / smaller
    }

    fun contains(x: Float, y: Float): Boolean = x >= left && x <= right && y >= top && y <= bottom

    fun movedBy(dx: Float, dy: Float): TrackBox = copy(cx = cx + dx, cy = cy + dy)

    companion object {
        fun edges(left: Float, top: Float, right: Float, bottom: Float): TrackBox =
            TrackBox((left + right) / 2, (top + bottom) / 2, right - left, bottom - top)
    }
}

/** A person the detector saw, with how sure it is and what the person's clothes look like. */
data class Detection(val box: TrackBox, val score: Float, val look: Appearance? = null)

/** Finds the people in a part of a picture. Boxes are in the pixels of the whole picture. */
fun interface PlayerDetector {
    fun detect(picture: Picture, region: Region): List<Detection>

    /** The balls in a part of a picture, for detectors that know balls; none otherwise. */
    fun balls(picture: Picture, region: Region): List<Detection> = emptyList()
}
