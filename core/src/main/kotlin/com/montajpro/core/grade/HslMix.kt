package com.montajpro.core.grade

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** The colour bands that can be changed on their own, by the hue at their centre. */
enum class HslBand(val hueDegrees: Float) {
    RED(0f), ORANGE(30f), YELLOW(60f), GREEN(120f), AQUA(180f), BLUE(240f), PURPLE(270f), MAGENTA(310f),
}

/** How one band changes: each from -100 to 100, where hue 100 turns it 30 degrees. */
data class HslShift(val hue: Int = 0, val saturation: Int = 0, val lightness: Int = 0) {
    val isNeutral: Boolean get() = hue == 0 && saturation == 0 && lightness == 0

    fun clamped() = HslShift(hue.coerceIn(-100, 100), saturation.coerceIn(-100, 100), lightness.coerceIn(-100, 100))
}

/** Changes the hue, saturation and lightness of single colours, such as greener grass or a bluer sky. */
data class HslMix(val shifts: Map<HslBand, HslShift> = emptyMap()) {
    val isNeutral: Boolean get() = shifts.values.all { it.isNeutral }

    fun shift(band: HslBand): HslShift = shifts[band] ?: HslShift()

    fun with(band: HslBand, shift: HslShift): HslMix {
        val c = shift.clamped()
        return HslMix(if (c.isNeutral) shifts - band else shifts + (band to c))
    }

    /** Changes [rgb] (0 to 1) in place. */
    fun apply(rgb: FloatArray) {
        if (isNeutral) return
        val r = rgb[0]; val g = rgb[1]; val b = rgb[2]
        val hi = max(r, max(g, b)); val lo = min(r, min(g, b))
        val chroma = hi - lo
        if (chroma < 1e-4f) return // greys have no colour to change
        var light = (hi + lo) / 2f
        var sat = chroma / (1f - abs(2f * light - 1f)).coerceAtLeast(1e-4f)
        var hue = when (hi) {
            r -> 60f * (((g - b) / chroma) % 6f)
            g -> 60f * ((b - r) / chroma + 2f)
            else -> 60f * ((r - g) / chroma + 4f)
        }
        if (hue < 0f) hue += 360f
        var dHue = 0f; var dSat = 0f; var dLight = 0f
        for ((band, shift) in shifts) {
            val w = weight(hue, band.hueDegrees)
            if (w <= 0f) continue
            dHue += w * shift.hue / 100f * MAX_TURN
            dSat += w * shift.saturation / 100f
            dLight += w * shift.lightness / 100f
        }
        hue = ((hue + dHue) % 360f + 360f) % 360f
        sat = if (dSat >= 0f) sat + (1f - sat) * dSat * 0.8f else sat * (1f + dSat)
        sat = sat.coerceIn(0f, 1f)
        // Lightness moves less where the colour is faint, so skin and greys keep their tone.
        val reach = sat.coerceAtLeast(0.2f) * 0.5f
        light = (light + dLight * reach).coerceIn(0f, 1f)
        val c = (1f - abs(2f * light - 1f)) * sat
        val x = c * (1f - abs((hue / 60f) % 2f - 1f))
        val m = light - c / 2f
        val (rr, gg, bb) = when ((hue / 60f).toInt()) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        rgb[0] = (rr + m).coerceIn(0f, 1f)
        rgb[1] = (gg + m).coerceIn(0f, 1f)
        rgb[2] = (bb + m).coerceIn(0f, 1f)
    }

    private fun weight(hue: Float, centre: Float): Float {
        var d = abs(hue - centre) % 360f
        if (d > 180f) d = 360f - d
        return (1f - d / BAND_WIDTH).coerceAtLeast(0f)
    }

    private companion object {
        const val MAX_TURN = 30f
        const val BAND_WIDTH = 45f
    }
}
