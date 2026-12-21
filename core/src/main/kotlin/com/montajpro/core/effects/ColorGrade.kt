package com.montajpro.core.effects

import com.montajpro.core.model.ColorAdjustment
import com.montajpro.core.model.ColorFilter
import com.montajpro.core.model.ColorSpec

/** An amount for each of red, green and blue. */
data class Rgb(val red: Float = 0f, val green: Float = 0f, val blue: Float = 0f) {
    operator fun times(factor: Float) = Rgb(red * factor, green * factor, blue * factor)

    companion object {
        val NONE = Rgb()

        /** How much each channel counts towards how bright a colour looks. */
        val LUMA = Rgb(0.299f, 0.587f, 0.114f)
    }
}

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
    /** Above 1 darkens the middle tones, below 1 lifts them. */
    val gamma: Float = 1f,
    /** Degrees round the colour wheel. */
    val hue: Float = 0f,
    /** How far towards black and white, mixing the channels by [monoWeights]. */
    val mono: Float = 0f,
    val monoWeights: Rgb = Rgb.LUMA,
    /** Colour added to the dark parts and to the light parts. */
    val shadowTint: Rgb = Rgb.NONE,
    val highlightTint: Rgb = Rgb.NONE,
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
            gamma = 1f + (f.gamma - 1f) * strength,
            hue = f.hue * strength,
            mono = f.mono * strength,
            monoWeights = f.monoWeights,
            shadowTint = f.shadowTint * strength,
            highlightTint = f.highlightTint * strength,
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
        ColorFilter.CLEAN -> ColorUniforms(contrast = 1.08f, saturation = 1.14f, highlights = -0.25f, shadows = 0.3f)
        ColorFilter.BRIGHT -> ColorUniforms(exposure = 0.3f, contrast = 1.03f)
        ColorFilter.AIRY -> ColorUniforms(exposure = 0.2f, contrast = 0.85f, shadows = 0.55f, saturation = 0.9f)
        ColorFilter.PUNCHY -> ColorUniforms(contrast = 1.35f, saturation = 1.22f)
        ColorFilter.SOFT -> ColorUniforms(contrast = 0.78f, saturation = 0.95f, highlights = -0.35f, shadows = 0.2f)
        ColorFilter.CRISP -> ColorUniforms(
            contrast = 1.24f, highlights = 0.3f, shadows = -0.35f, temperature = -0.12f,
        )
        ColorFilter.DEEP -> ColorUniforms(gamma = 1.28f, saturation = 1.15f, contrast = 1.08f)
        ColorFilter.LIFT -> ColorUniforms(gamma = 0.76f)
        ColorFilter.CALM -> ColorUniforms(saturation = 0.68f, contrast = 0.95f)
        ColorFilter.RICH -> ColorUniforms(
            saturation = 1.4f, shadows = -0.3f, highlights = -0.25f, temperature = 0.14f,
        )
        ColorFilter.PORTRAIT -> ColorUniforms(
            temperature = 0.22f, saturation = 1.05f, shadows = 0.35f, highlights = -0.25f,
        )
        ColorFilter.PEACH -> ColorUniforms(
            highlightTint = Rgb(0.08f, 0.01f, -0.03f), brightness = 0.03f, contrast = 0.93f,
        )
        ColorFilter.ROSY -> ColorUniforms(tint = 0.4f, brightness = 0.03f, saturation = 1.06f)
        ColorFilter.GOLDEN_SKIN -> ColorUniforms(
            temperature = 0.3f, highlightTint = Rgb(0.06f, 0.04f, -0.07f), contrast = 1.08f,
        )
        ColorFilter.PORCELAIN -> ColorUniforms(
            exposure = 0.25f, saturation = 0.76f, tint = 0.12f, contrast = 0.88f, shadows = 0.35f,
        )
        ColorFilter.HONEY -> ColorUniforms(temperature = 0.42f, tint = -0.18f, gamma = 0.9f, saturation = 1.12f)
        ColorFilter.BLUSH -> ColorUniforms(
            highlightTint = Rgb(0.12f, -0.055f, 0.03f),
            shadowTint = Rgb(0.1f, -0.025f, 0.045f),
            fade = 0.28f,
        )
        ColorFilter.STUDIO -> ColorUniforms(
            contrast = 1.2f, saturation = 0.9f, highlights = 0.35f, brightness = 0.02f,
        )
        ColorFilter.MORNING -> ColorUniforms(exposure = 0.18f, temperature = 0.18f, fade = 0.3f)
        ColorFilter.BRONZE -> ColorUniforms(sepia = 0.28f, contrast = 1.2f, saturation = 1.18f, brightness = -0.03f)
        ColorFilter.BLOCKBUSTER -> ColorUniforms(teal = 1f, contrast = 1.38f, saturation = 1.18f, shadows = -0.2f)
        ColorFilter.TEAL_ORANGE -> ColorUniforms(
            shadowTint = Rgb(-0.11f, 0.04f, 0.11f),
            highlightTint = Rgb(0.11f, 0.02f, -0.09f),
            saturation = 1.05f,
        )
        ColorFilter.DRAMA -> ColorUniforms(contrast = 1.3f, saturation = 0.72f, shadows = -0.38f)
        ColorFilter.THRILLER -> ColorUniforms(
            shadowTint = Rgb(-0.045f, 0.055f, 0.02f),
            saturation = 0.68f,
            contrast = 1.2f,
            brightness = -0.04f,
        )
        ColorFilter.HORROR -> ColorUniforms(
            saturation = 0.42f, contrast = 1.35f, exposure = -0.4f, shadowTint = Rgb(-0.02f, 0.04f, 0.055f),
        )
        ColorFilter.SCI_FI -> ColorUniforms(
            shadowTint = Rgb(-0.035f, 0f, 0.125f),
            highlightTint = Rgb(-0.07f, 0.05f, 0.08f),
            contrast = 1.12f,
        )
        ColorFilter.WESTERN -> ColorUniforms(
            sepia = 0.32f, temperature = 0.55f, contrast = 1.22f, saturation = 0.9f, highlights = 0.2f,
        )
        ColorFilter.EPIC -> ColorUniforms(
            gamma = 1.18f,
            contrast = 1.2f,
            highlightTint = Rgb(0.09f, 0.055f, -0.035f),
            shadowTint = Rgb(-0.02f, -0.01f, 0.055f),
        )
        ColorFilter.INDIE -> ColorUniforms(
            fade = 0.6f, shadowTint = Rgb(0f, 0.045f, 0.035f), highlightTint = Rgb(0.055f, 0.03f, -0.035f),
        )
        ColorFilter.NOSTALGIA -> ColorUniforms(
            highlightTint = Rgb(0.075f, 0.04f, -0.065f),
            shadowTint = Rgb(0.045f, -0.012f, 0.035f),
            fade = 0.35f,
            saturation = 0.88f,
        )
        ColorFilter.ROMANCE -> ColorUniforms(
            temperature = 0.25f,
            tint = 0.28f,
            contrast = 0.88f,
            exposure = 0.18f,
            highlightTint = Rgb(0.05f, 0f, 0.035f),
        )
        ColorFilter.DOCUMENTARY -> ColorUniforms(saturation = 0.82f, contrast = 1.18f, temperature = -0.14f)
        ColorFilter.MIDNIGHT_BLUE -> ColorUniforms(
            shadowTint = Rgb(-0.055f, -0.02f, 0.15f), exposure = -0.28f, contrast = 1.1f,
        )
        ColorFilter.DIGITAL_GREEN -> ColorUniforms(
            shadowTint = Rgb(-0.03f, 0.095f, -0.03f), tint = -0.38f, contrast = 1.2f, saturation = 0.78f,
        )
        ColorFilter.SEVENTIES -> ColorUniforms(
            temperature = 0.3f,
            fade = 0.45f,
            hue = -9f,
            saturation = 1.1f,
            highlightTint = Rgb(0.065f, 0.03f, -0.085f),
        )
        ColorFilter.EIGHTIES -> ColorUniforms(
            tint = 0.32f, saturation = 1.32f, contrast = 1.08f, shadowTint = Rgb(0.045f, -0.02f, 0.085f),
        )
        ColorFilter.NINETIES -> ColorUniforms(
            saturation = 0.88f, contrast = 0.9f, fade = 0.32f, tint = -0.24f, temperature = 0.1f,
        )
        ColorFilter.OLD_PHOTO -> ColorUniforms(sepia = 0.85f, fade = 0.85f, contrast = 0.84f)
        ColorFilter.FADED_PRINT -> ColorUniforms(fade = 0.92f, saturation = 0.62f, tint = 0.16f, temperature = 0.22f)
        ColorFilter.CROSS_PROCESS -> ColorUniforms(
            shadowTint = Rgb(-0.065f, 0.02f, 0.105f),
            highlightTint = Rgb(0.065f, 0.075f, -0.11f),
            contrast = 1.32f,
            saturation = 1.2f,
        )
        ColorFilter.INSTANT -> ColorUniforms(
            fade = 0.5f,
            exposure = 0.18f,
            shadowTint = Rgb(0f, 0.03f, 0.075f),
            highlightTint = Rgb(0.075f, 0.02f, -0.035f),
        )
        ColorFilter.SLIDE_FILM -> ColorUniforms(
            contrast = 1.3f, saturation = 1.38f, gamma = 1.1f, temperature = -0.12f,
        )
        ColorFilter.EXPIRED -> ColorUniforms(
            tint = -0.48f, fade = 0.6f, highlightTint = Rgb(0.085f, 0.02f, -0.065f), saturation = 0.72f,
        )
        ColorFilter.RETRO_RED -> ColorUniforms(
            shadowTint = Rgb(0.13f, -0.012f, -0.022f), fade = 0.35f, saturation = 0.9f,
        )
        ColorFilter.SUN_BLEACHED -> ColorUniforms(
            exposure = 0.38f, saturation = 0.56f, fade = 0.42f, temperature = 0.32f, contrast = 0.88f,
        )
        ColorFilter.ARCHIVE -> ColorUniforms(
            sepia = 0.55f, saturation = 0.38f, contrast = 1.22f, brightness = -0.035f,
        )
        ColorFilter.POSTCARD -> ColorUniforms(saturation = 1.45f, fade = 0.42f, hue = 7f, temperature = 0.16f)
        ColorFilter.COFFEE -> ColorUniforms(sepia = 0.62f, temperature = 0.26f, gamma = 1.22f, contrast = 1.1f)
        ColorFilter.SILVER -> ColorUniforms(mono = 1f, contrast = 1.1f, highlights = 0.4f, brightness = 0.045f)
        ColorFilter.SOFT_MONO -> ColorUniforms(mono = 1f, contrast = 0.78f, fade = 0.4f)
        ColorFilter.HARD_MONO -> ColorUniforms(mono = 1f, contrast = 1.8f)
        ColorFilter.RED_LENS -> ColorUniforms(mono = 1f, monoWeights = Rgb(1f, 0.1f, -0.1f), contrast = 1.15f)
        ColorFilter.GREEN_LENS -> ColorUniforms(mono = 1f, monoWeights = Rgb(-0.15f, 1.25f, -0.1f))
        ColorFilter.BLUE_LENS -> ColorUniforms(mono = 1f, monoWeights = Rgb(0f, 0.15f, 0.85f), contrast = 1.1f)
        ColorFilter.SELENIUM -> ColorUniforms(mono = 1f, shadowTint = Rgb(0.045f, -0.012f, 0.08f), contrast = 1.12f)
        ColorFilter.CYANOTYPE -> ColorUniforms(
            mono = 1f, shadowTint = Rgb(-0.11f, 0f, 0.17f), highlightTint = Rgb(-0.08f, 0.02f, 0.08f),
        )
        ColorFilter.PLATINUM -> ColorUniforms(
            mono = 1f, highlightTint = Rgb(0.055f, 0.038f, -0.012f), gamma = 0.86f, contrast = 0.95f,
        )
        ColorFilter.CHARCOAL -> ColorUniforms(mono = 1f, exposure = -0.5f, contrast = 1.28f)
        ColorFilter.HIGH_KEY -> ColorUniforms(mono = 1f, exposure = 0.6f, contrast = 0.88f, shadows = 0.4f)
        ColorFilter.GOLD_TONE -> ColorUniforms(
            mono = 1f,
            shadowTint = Rgb(0.055f, 0.022f, -0.045f),
            highlightTint = Rgb(0.125f, 0.085f, -0.065f),
        )
        ColorFilter.SUNSET -> ColorUniforms(temperature = 0.55f, tint = 0.28f, saturation = 1.28f, exposure = -0.12f)
        ColorFilter.GOLDEN_HOUR -> ColorUniforms(
            temperature = 0.78f, exposure = 0.22f, highlights = -0.25f, saturation = 1.05f, tint = -0.12f,
        )
        ColorFilter.AMBER -> ColorUniforms(
            highlightTint = Rgb(0.125f, 0.05f, -0.125f), shadowTint = Rgb(0.065f, 0.022f, -0.045f),
        )
        ColorFilter.DESERT -> ColorUniforms(
            temperature = 0.52f, saturation = 0.76f, brightness = 0.055f, contrast = 1.12f, tint = -0.05f,
        )
        ColorFilter.AUTUMN -> ColorUniforms(hue = -20f, saturation = 1.16f, temperature = 0.36f, contrast = 1.08f)
        ColorFilter.CANDLE -> ColorUniforms(temperature = 1f, exposure = -0.22f, contrast = 1.1f, gamma = 1.12f)
        ColorFilter.TERRACOTTA -> ColorUniforms(
            sepia = 0.22f, tint = 0.38f, temperature = 0.36f, saturation = 1.1f, brightness = -0.025f,
        )
        ColorFilter.SUMMER -> ColorUniforms(temperature = 0.3f, saturation = 1.38f, exposure = 0.2f, contrast = 1.05f)
        ColorFilter.COPPER -> ColorUniforms(
            shadowTint = Rgb(0.075f, -0.012f, -0.055f),
            highlightTint = Rgb(0.095f, 0.01f, -0.055f),
            saturation = 0.82f,
            contrast = 1.16f,
        )
        ColorFilter.ARCTIC -> ColorUniforms(temperature = -0.88f, exposure = 0.26f, saturation = 0.72f)
        ColorFilter.WINTER -> ColorUniforms(
            temperature = -0.4f, saturation = 0.62f, contrast = 1.12f, brightness = 0.035f,
        )
        ColorFilter.OCEAN -> ColorUniforms(
            shadowTint = Rgb(-0.075f, 0.04f, 0.095f),
            highlightTint = Rgb(-0.075f, 0.032f, 0.065f),
            saturation = 1.1f,
        )
        ColorFilter.STEEL -> ColorUniforms(saturation = 0.48f, temperature = -0.46f, contrast = 1.28f, gamma = 1.1f)
        ColorFilter.FROSTY -> ColorUniforms(highlightTint = Rgb(-0.085f, 0f, 0.11f), fade = 0.38f, exposure = 0.16f)
        ColorFilter.MINT -> ColorUniforms(tint = -0.44f, temperature = -0.22f, exposure = 0.16f, contrast = 0.9f)
        ColorFilter.LAVENDER -> ColorUniforms(tint = 0.44f, temperature = -0.38f, fade = 0.32f)
        ColorFilter.BLUE_HOUR -> ColorUniforms(
            shadowTint = Rgb(-0.04f, -0.012f, 0.14f),
            highlightTint = Rgb(0.045f, -0.012f, 0.032f),
            exposure = -0.16f,
            saturation = 1.06f,
        )
        ColorFilter.GLACIER -> ColorUniforms(hue = 12f, temperature = -0.58f, brightness = 0.065f, contrast = 1.05f)
        ColorFilter.FOREST -> ColorUniforms(
            tint = -0.32f, saturation = 1.2f, gamma = 1.2f, shadowTint = Rgb(-0.022f, 0.042f, -0.012f),
        )
        ColorFilter.SKY -> ColorUniforms(temperature = -0.22f, saturation = 1.34f, highlights = -0.4f)
        ColorFilter.SEA_BREEZE -> ColorUniforms(
            temperature = -0.32f, saturation = 1.22f, exposure = 0.16f, shadows = 0.3f,
        )
        ColorFilter.SPRING -> ColorUniforms(saturation = 1.36f, exposure = 0.16f, hue = 10f, shadows = 0.22f)
        ColorFilter.MOUNTAIN -> ColorUniforms(
            contrast = 1.28f, saturation = 1.1f, highlights = -0.35f, shadows = 0.35f, temperature = -0.17f,
        )
        ColorFilter.OLD_TOWN -> ColorUniforms(sepia = 0.24f, saturation = 0.9f, contrast = 1.16f, temperature = 0.16f)
        ColorFilter.URBAN -> ColorUniforms(
            saturation = 0.62f, contrast = 1.22f, shadowTint = Rgb(0f, 0.012f, 0.045f), highlights = 0.18f,
        )
        ColorFilter.GARDEN -> ColorUniforms(saturation = 1.5f, tint = -0.22f, highlights = -0.22f, hue = -5f)
        ColorFilter.BEACH -> ColorUniforms(
            exposure = 0.32f,
            temperature = 0.22f,
            shadowTint = Rgb(-0.045f, 0.032f, 0.055f),
            saturation = 1.16f,
        )
        ColorFilter.RAINY -> ColorUniforms(saturation = 0.52f, exposure = -0.17f, temperature = -0.27f, fade = 0.28f)
        ColorFilter.SNOWY -> ColorUniforms(
            exposure = 0.44f, saturation = 0.8f, temperature = -0.22f, highlights = -0.3f, contrast = 1.12f,
        )
        ColorFilter.TASTY -> ColorUniforms(saturation = 1.32f, temperature = 0.32f, contrast = 1.12f, shadows = 0.18f)
        ColorFilter.FRESH -> ColorUniforms(saturation = 1.36f, exposure = 0.17f, temperature = -0.12f, tint = -0.14f)
        ColorFilter.SPICY -> ColorUniforms(
            hue = -5f, shadowTint = Rgb(0.075f, -0.022f, -0.032f), saturation = 1.44f, contrast = 1.13f,
        )
        ColorFilter.BAKERY -> ColorUniforms(
            temperature = 0.38f,
            gamma = 0.84f,
            saturation = 1.1f,
            highlightTint = Rgb(0.042f, 0.032f, -0.022f),
        )
        ColorFilter.SWEET -> ColorUniforms(
            tint = 0.22f, saturation = 1.22f, exposure = 0.22f, highlightTint = Rgb(0.042f, 0f, 0.042f),
        )
        ColorFilter.DARK_TABLE -> ColorUniforms(
            exposure = -0.33f, contrast = 1.28f, saturation = 1.22f, temperature = 0.2f,
        )
        ColorFilter.CAFE -> ColorUniforms(sepia = 0.2f, fade = 0.32f, temperature = 0.32f, contrast = 1.08f)
        ColorFilter.CITY_NIGHT -> ColorUniforms(
            shadowTint = Rgb(-0.022f, -0.012f, 0.105f),
            highlightTint = Rgb(0.075f, 0.012f, -0.032f),
            contrast = 1.26f,
            saturation = 1.26f,
        )
        ColorFilter.NEON_NIGHT -> ColorUniforms(
            shadowTint = Rgb(0.032f, -0.052f, 0.125f),
            highlightTint = Rgb(0.105f, -0.052f, 0.085f),
            saturation = 1.46f,
            contrast = 1.2f,
        )
        ColorFilter.MOONLIGHT -> ColorUniforms(
            saturation = 0.32f, temperature = -0.72f, exposure = -0.42f, contrast = 1.1f,
        )
        ColorFilter.LOW_LIGHT -> ColorUniforms(exposure = 0.42f, gamma = 0.8f, saturation = 1.05f)
        ColorFilter.STREET_LAMPS -> ColorUniforms(
            temperature = 0.72f, tint = -0.22f, exposure = -0.22f, contrast = 1.22f, shadows = -0.22f,
        )
        ColorFilter.PARTY -> ColorUniforms(tint = 0.58f, saturation = 1.42f, contrast = 1.16f, temperature = -0.16f)
        ColorFilter.DUSK -> ColorUniforms(
            shadowTint = Rgb(0.042f, -0.012f, 0.095f),
            highlightTint = Rgb(0.075f, 0.022f, -0.042f),
            exposure = -0.27f,
            fade = 0.22f,
        )
        ColorFilter.CANDY -> ColorUniforms(hue = 26f, saturation = 1.42f, exposure = 0.16f, fade = 0.22f)
        ColorFilter.INFRARED -> ColorUniforms(hue = 105f, saturation = 1.42f, contrast = 1.15f)
        ColorFilter.ALIEN -> ColorUniforms(hue = 172f, saturation = 1.2f)
        ColorFilter.DREAM -> ColorUniforms(
            fade = 0.68f,
            exposure = 0.36f,
            tint = 0.32f,
            contrast = 0.84f,
            highlightTint = Rgb(0.032f, 0f, 0.085f),
        )
        ColorFilter.ACID -> ColorUniforms(hue = -58f, saturation = 1.72f, contrast = 1.2f)
        ColorFilter.PINK_BLUE -> ColorUniforms(
            shadowTint = Rgb(-0.055f, -0.022f, 0.165f), highlightTint = Rgb(0.165f, -0.042f, 0.075f),
        )
        ColorFilter.VIOLET -> ColorUniforms(
            shadowTint = Rgb(0.075f, -0.062f, 0.145f), saturation = 1.1f, fade = 0.26f,
        )
        ColorFilter.HEAT -> ColorUniforms(hue = -24f, saturation = 1.58f, temperature = 0.56f, contrast = 1.22f)
    }
}
