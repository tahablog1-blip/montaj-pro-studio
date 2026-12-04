package com.montajpro.core.graphics

import kotlin.math.roundToInt

object Colors {
    const val WHITE = 0xFFFFFFFF.toInt()
    const val BLACK = 0xFF000000.toInt()
    const val CLEAR = 0x00000000
    const val GOLD = 0xFFF2C14E.toInt()
    const val RED = 0xFFE5383B.toInt()
    const val YELLOW = 0xFFFFD60A.toInt()
    const val GREEN = 0xFF2DC653.toInt()
    const val INK = 0xFF0E1117.toInt()
    const val SLATE = 0xFF1B2030.toInt()

    fun alpha(color: Int, factor: Float): Int {
        val a = ((color ushr 24) * factor.coerceIn(0f, 1f)).roundToInt()
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    fun mix(a: Int, b: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        fun channel(shift: Int): Int {
            val x = (a ushr shift) and 0xFF
            val y = (b ushr shift) and 0xFF
            return (x + (y - x) * f).roundToInt() shl shift
        }
        return channel(24) or channel(16) or channel(8) or channel(0)
    }

    fun darken(color: Int, t: Float): Int = mix(color, color and 0xFF000000.toInt(), t)

    fun lighten(color: Int, t: Float): Int = mix(color, color or 0x00FFFFFF, t)

    /** Perceived brightness, 0 to 1. */
    fun brightness(color: Int): Float =
        (((color ushr 16) and 0xFF) * 0.299f + ((color ushr 8) and 0xFF) * 0.587f + (color and 0xFF) * 0.114f) / 255f

    /** Black or white, whichever reads on [background]. */
    fun on(background: Int): Int = if (brightness(background) > 0.62f) INK else WHITE

    /** [color] made light enough to read as text or a glow on a dark ground. */
    fun bright(color: Int): Int = if (brightness(color) >= 0.45f) color else lighten(color, 0.55f)
}
