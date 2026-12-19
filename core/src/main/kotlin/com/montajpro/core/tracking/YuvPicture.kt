package com.montajpro.core.tracking

/**
 * A decoded frame as video decoders hand it over: a plane of brightness and two of colour at half
 * the size each way, stored the way the camera was held. It is read turned [rotationDegrees]
 * clockwise, which is the way it is shown. The planes may be refilled for the next frame.
 */
class YuvPicture(
    private val storedWidth: Int,
    private val storedHeight: Int,
    private val y: ByteArray,
    private val u: ByteArray,
    private val v: ByteArray,
    rotationDegrees: Int = 0,
    bt709: Boolean = true,
    fullRange: Boolean = false,
) : Picture {
    private val quarters = (((rotationDegrees % 360) + 360) % 360) / 90
    private val chromaWidth = (storedWidth + 1) / 2

    override val width: Int = if (quarters % 2 == 1) storedHeight else storedWidth
    override val height: Int = if (quarters % 2 == 1) storedWidth else storedHeight

    init {
        val chroma = chromaWidth * ((storedHeight + 1) / 2)
        require(y.size >= storedWidth * storedHeight && u.size >= chroma && v.size >= chroma)
    }

    // The usual television and computer conversions, in 256ths.
    private val lumaScale = if (fullRange) 256 else 298
    private val lumaBase = if (fullRange) 0 else 16
    private val redV = if (fullRange) { if (bt709) 403 else 359 } else { if (bt709) 459 else 409 }
    private val greenU = if (fullRange) { if (bt709) 48 else 88 } else { if (bt709) 55 else 100 }
    private val greenV = if (fullRange) { if (bt709) 120 else 183 } else { if (bt709) 136 else 208 }
    private val blueU = if (fullRange) { if (bt709) 475 else 454 } else { if (bt709) 541 else 516 }

    private fun storedX(x: Int, row: Int): Int = when (quarters) {
        1 -> row
        2 -> storedWidth - 1 - x
        3 -> storedWidth - 1 - row
        else -> x
    }

    private fun storedY(x: Int, row: Int): Int = when (quarters) {
        1 -> storedHeight - 1 - x
        2 -> storedHeight - 1 - row
        3 -> x
        else -> row
    }

    private fun clamp(value: Int): Int = if (value < 0) 0 else if (value > 255) 255 else value

    override fun rgb(x: Int, y: Int): Int {
        val sx = storedX(x, y)
        val sy = storedY(x, y)
        val light = ((this.y[sy * storedWidth + sx].toInt() and 0xFF) - lumaBase) * lumaScale + 128
        val at = (sy shr 1) * chromaWidth + (sx shr 1)
        val d = (u[at].toInt() and 0xFF) - 128
        val e = (v[at].toInt() and 0xFF) - 128
        val red = clamp((light + redV * e) shr 8)
        val green = clamp((light - greenU * d - greenV * e) shr 8)
        val blue = clamp((light + blueU * d) shr 8)
        return (red shl 16) or (green shl 8) or blue
    }

    override fun luma(x: Int, y: Int): Int {
        val value = this.y[storedY(x, y) * storedWidth + storedX(x, y)].toInt() and 0xFF
        return clamp(((value - lumaBase) * lumaScale + 128) shr 8)
    }
}
