package com.montajpro.core.effects

import com.montajpro.core.model.ColorAdjustment
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** What a frame looks like, on a 0..1 scale. */
data class FrameStats(
    val luma: Float,
    val spread: Float,
    val red: Float,
    val green: Float,
    val blue: Float,
    val saturation: Float,
) {
    /** Above 0 when the frame leans blue, below when it leans warm. */
    val coolness: Float get() = blue - red

    /** Above 0 when the frame leans green, below when it leans magenta. */
    val greenness: Float get() = green - (red + blue) / 2f
}

/**
 * Sets the colour sliders from what a frame looks like: one tap to correct a clip, or to make it
 * look like another clip. It only moves the ordinary sliders, so the user can still adjust them.
 */
object AutoColor {

    private const val TARGET_LUMA = 0.46f
    private const val TARGET_SPREAD = 0.21f
    private const val TARGET_SATURATION = 0.3f

    /** Reads every few pixels of an ARGB frame. */
    fun stats(argb: IntArray, step: Int = 7): FrameStats {
        require(argb.isNotEmpty())
        var count = 0
        var r = 0.0
        var g = 0.0
        var b = 0.0
        var l = 0.0
        var l2 = 0.0
        var sat = 0.0
        var i = 0
        while (i < argb.size) {
            val p = argb[i]
            val red = (p shr 16 and 0xFF) / 255.0
            val green = (p shr 8 and 0xFF) / 255.0
            val blue = (p and 0xFF) / 255.0
            val luma = 0.299 * red + 0.587 * green + 0.114 * blue
            r += red
            g += green
            b += blue
            l += luma
            l2 += luma * luma
            sat += max(red, max(green, blue)) - min(red, min(green, blue))
            count++
            i += step.coerceAtLeast(1)
        }
        val mean = l / count
        return FrameStats(
            luma = mean.toFloat(),
            spread = sqrt(max(0.0, l2 / count - mean * mean)).toFloat(),
            red = (r / count).toFloat(),
            green = (g / count).toFloat(),
            blue = (b / count).toFloat(),
            saturation = (sat / count).toFloat(),
        )
    }

    /** Brings the frame towards even exposure, normal contrast, neutral greys and lively colour. */
    fun correct(frame: FrameStats): Map<ColorAdjustment, Int> = adjust(
        frame,
        luma = TARGET_LUMA,
        spread = TARGET_SPREAD,
        // Only part of a cast is taken out, so a sunset stays warm.
        coolness = frame.coolness * 0.4f,
        greenness = frame.greenness * 0.4f,
        saturation = max(frame.saturation, TARGET_SATURATION),
    )

    /** Makes [frame] look like [reference]. */
    fun match(frame: FrameStats, reference: FrameStats): Map<ColorAdjustment, Int> = adjust(
        frame,
        luma = reference.luma,
        spread = reference.spread,
        coolness = reference.coolness,
        greenness = reference.greenness,
        saturation = reference.saturation,
    )

    private fun adjust(
        frame: FrameStats,
        luma: Float,
        spread: Float,
        coolness: Float,
        greenness: Float,
        saturation: Float,
    ): Map<ColorAdjustment, Int> {
        // The colour shader multiplies by 2^exposure, then stretches about grey by the contrast.
        val exposure = (ln(luma.coerceIn(0.05f, 0.95f) / frame.luma.coerceAtLeast(0.02f)) / ln(2f)).coerceIn(-0.7f, 0.7f)
        val lit = frame.spread * Math.pow(2.0, exposure.toDouble()).toFloat()
        val contrast = ((spread / lit.coerceAtLeast(0.02f) - 1f) / 0.6f).coerceIn(-0.4f, 0.5f)
        // Temperature moves red up and blue down by 0.14 each; tint moves green down by 0.11.
        val temperature = ((frame.coolness - coolness) / 0.28f).coerceIn(-0.5f, 0.5f)
        val tint = ((frame.greenness - greenness) / 0.11f).coerceIn(-0.4f, 0.4f)
        val sat = (saturation / frame.saturation.coerceAtLeast(0.02f) - 1f).coerceIn(-0.5f, 0.5f)
        return mapOf(
            ColorAdjustment.EXPOSURE to exposure,
            ColorAdjustment.CONTRAST to contrast,
            ColorAdjustment.TEMPERATURE to temperature,
            ColorAdjustment.TINT to tint,
            ColorAdjustment.SATURATION to sat,
        ).mapValues { (it.value * 100).roundToInt() }.filterValues { it != 0 }
    }
}
