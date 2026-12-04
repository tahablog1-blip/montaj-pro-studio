package com.montajpro.core.effects

import com.montajpro.core.model.ColorAdjustment
import com.montajpro.core.model.ColorFilter
import com.montajpro.core.model.ColorSpec

/** The numbers the colour shader works with. The defaults leave a picture untouched. */
data class ColorUniforms(
    val exposure: Float = 0f,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val sepia: Float = 0f,
    val fade: Float = 0f,
    val teal: Float = 0f,
) {
    companion object {
        val NEUTRAL = ColorUniforms()
    }
}

object ColorGrade {

    /** A filter, at its chosen strength, with the clip's own adjustments added on top. */
    fun uniforms(spec: ColorSpec): ColorUniforms {
        if (spec.isNeutral) return ColorUniforms.NEUTRAL
        val strength = spec.filterPercent.coerceIn(0, 100) / 100f
        val f = preset(spec.filter)
        fun adjust(which: ColorAdjustment) = spec.value(which).coerceIn(-100, 100) / 100f
        // Contrast and saturation are multipliers, so a filter and an adjustment multiply.
        val contrast = (1f + (f.contrast - 1f) * strength) * (1f + adjust(ColorAdjustment.CONTRAST) * 0.6f)
        val saturation = (1f + (f.saturation - 1f) * strength) * (1f + adjust(ColorAdjustment.SATURATION))
        return ColorUniforms(
            exposure = f.exposure * strength + adjust(ColorAdjustment.EXPOSURE),
            brightness = f.brightness * strength + adjust(ColorAdjustment.BRIGHTNESS) * 0.3f,
            contrast = contrast,
            saturation = saturation,
            temperature = f.temperature * strength + adjust(ColorAdjustment.TEMPERATURE),
            tint = f.tint * strength + adjust(ColorAdjustment.TINT),
            highlights = f.highlights * strength + adjust(ColorAdjustment.HIGHLIGHTS),
            shadows = f.shadows * strength + adjust(ColorAdjustment.SHADOWS),
            sepia = f.sepia * strength,
            fade = f.fade * strength,
            teal = f.teal * strength,
        )
    }

    private fun preset(filter: ColorFilter): ColorUniforms = when (filter) {
        ColorFilter.NONE -> ColorUniforms.NEUTRAL
        ColorFilter.VIVID -> ColorUniforms(saturation = 1.45f, contrast = 1.12f)
        ColorFilter.WARM -> ColorUniforms(temperature = 0.65f, saturation = 1.1f, brightness = 0.02f)
        ColorFilter.COOL -> ColorUniforms(temperature = -0.65f, saturation = 1.05f)
        ColorFilter.CINEMA -> ColorUniforms(teal = 1f, contrast = 1.15f, saturation = 0.95f)
        ColorFilter.MONO -> ColorUniforms(saturation = 0f, contrast = 1.05f)
        ColorFilter.NOIR -> ColorUniforms(saturation = 0f, contrast = 1.5f, brightness = -0.04f, shadows = -0.3f)
        ColorFilter.SEPIA -> ColorUniforms(sepia = 1f, contrast = 1.03f)
        ColorFilter.FADE -> ColorUniforms(fade = 1f, saturation = 0.8f, contrast = 0.95f)
        ColorFilter.VINTAGE -> ColorUniforms(sepia = 0.45f, fade = 0.5f, temperature = 0.2f, saturation = 0.85f)
    }
}
