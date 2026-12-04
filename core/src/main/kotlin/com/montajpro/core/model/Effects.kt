package com.montajpro.core.model

/*
 * Looks and movement. Every enum entry is stored by name in saved projects: entries may be added,
 * never renamed.
 */

const val MIN_MOTION_US = 100_000L
const val MAX_MOTION_US = 3_000_000L
const val DEFAULT_MOTION_US = 500_000L
const val MIN_TRANSITION_US = 200_000L
const val MAX_TRANSITION_US = 2_000_000L
const val DEFAULT_TRANSITION_US = 600_000L
const val DEFAULT_EFFECT_INTENSITY = 60

enum class EffectCategory { FOCUS, LIGHT, DIGITAL, FILM, MOVEMENT }

/** A visual effect drawn by a GLSL shader. The order here is the order in which they are applied. */
enum class VisualEffect(val category: EffectCategory) {
    SHAKE(EffectCategory.MOVEMENT),
    ZOOM_PULSE(EffectCategory.MOVEMENT),
    DISTORTION(EffectCategory.MOVEMENT),
    PIXELATE(EffectCategory.DIGITAL),
    BLUR(EffectCategory.FOCUS),
    GAUSSIAN(EffectCategory.FOCUS),
    MOTION_BLUR(EffectCategory.FOCUS),
    SHARPEN(EffectCategory.FOCUS),
    NEON(EffectCategory.LIGHT),
    GLOW(EffectCategory.LIGHT),
    LIGHT_LEAK(EffectCategory.LIGHT),
    PARTICLES(EffectCategory.LIGHT),
    COLOR_SHIFT(EffectCategory.DIGITAL),
    RGB_SPLIT(EffectCategory.DIGITAL),
    CHROMATIC(EffectCategory.DIGITAL),
    GLITCH(EffectCategory.DIGITAL),
    RETRO(EffectCategory.FILM),
    VHS(EffectCategory.FILM),
    NOISE(EffectCategory.FILM),
    GRAIN(EffectCategory.FILM),
    VIGNETTE(EffectCategory.FILM),
}

/** One effect on a clip. [intensity] is 1..100. */
data class ClipEffect(val type: VisualEffect, val intensity: Int = DEFAULT_EFFECT_INTENSITY)

enum class ColorFilter { NONE, VIVID, WARM, COOL, CINEMA, MONO, NOIR, SEPIA, FADE, VINTAGE }

/** The adjustable colour values; each is -100..100 with 0 meaning untouched. */
enum class ColorAdjustment { EXPOSURE, BRIGHTNESS, CONTRAST, SATURATION, TEMPERATURE, TINT, HIGHLIGHTS, SHADOWS }

/** Non-destructive colour grading of a clip. */
data class ColorSpec(
    val filter: ColorFilter = ColorFilter.NONE,
    val filterPercent: Int = 100,
    val adjustments: Map<ColorAdjustment, Int> = emptyMap(),
) {
    fun value(adjustment: ColorAdjustment): Int = adjustments[adjustment] ?: 0

    fun with(adjustment: ColorAdjustment, value: Int): ColorSpec {
        val clamped = value.coerceIn(-100, 100)
        return copy(adjustments = if (clamped == 0) adjustments - adjustment else adjustments + (adjustment to clamped))
    }

    val isNeutral: Boolean
        get() = (filter == ColorFilter.NONE || filterPercent == 0) && adjustments.values.all { it == 0 }
}

/** How something arrives or leaves. [textOnly] ones need individual words or letters. */
enum class EdgeMotion(val textOnly: Boolean = false) {
    NONE,
    FADE,
    ZOOM_IN,
    ZOOM_OUT,
    SLIDE_LEFT,
    SLIDE_RIGHT,
    SLIDE_UP,
    SLIDE_DOWN,
    SPIN,
    POP,
    BOUNCE,
    WIPE(textOnly = true),
    WORDS(textOnly = true),
}

/** Movement that lasts as long as the clip or caption does. */
enum class LoopMotion {
    NONE,
    KEN_BURNS_IN,
    KEN_BURNS_OUT,
    PAN_LEFT,
    PAN_RIGHT,
    PULSE,
    SWING,
    SHAKE,
    FLOAT,
    BLINK,
    SPIN,
}

data class MotionSpec(
    val enter: EdgeMotion = EdgeMotion.NONE,
    val enterUs: Long = DEFAULT_MOTION_US,
    val exit: EdgeMotion = EdgeMotion.NONE,
    val exitUs: Long = DEFAULT_MOTION_US,
    val loop: LoopMotion = LoopMotion.NONE,
    /** Strength of the loop movement, 1..100. */
    val loopPercent: Int = 50,
) {
    val isStill: Boolean
        get() = enter == EdgeMotion.NONE && exit == EdgeMotion.NONE && loop == LoopMotion.NONE
}

/**
 * A change from the previous clip into this one. The first half plays on the end of the previous
 * clip and the second half on the start of this one; the two pictures are never mixed.
 */
enum class TransitionKind { NONE, FADE_BLACK, FLASH, ZOOM, SLIDE, SPIN, BLUR, GLITCH, WIPE, CIRCLE }

data class TransitionSpec(
    val kind: TransitionKind = TransitionKind.NONE,
    val durationUs: Long = DEFAULT_TRANSITION_US,
)
