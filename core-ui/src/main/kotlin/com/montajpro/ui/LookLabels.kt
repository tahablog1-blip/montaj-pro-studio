package com.montajpro.ui

import androidx.annotation.StringRes
import com.montajpro.core.model.ColorAdjustment
import com.montajpro.core.model.ColorFilter
import com.montajpro.core.model.EdgeMotion
import com.montajpro.core.model.EffectCategory
import com.montajpro.core.model.LoopMotion
import com.montajpro.core.model.TransitionKind
import com.montajpro.core.model.VisualEffect

/** The names shown for effects, filters and movements. */

@get:StringRes
val VisualEffect.labelRes: Int
    get() = when (this) {
        VisualEffect.SHAKE -> R.string.fx_shake
        VisualEffect.ZOOM_PULSE -> R.string.fx_zoom_pulse
        VisualEffect.DISTORTION -> R.string.fx_distortion
        VisualEffect.PIXELATE -> R.string.fx_pixelate
        VisualEffect.BLUR -> R.string.fx_blur
        VisualEffect.GAUSSIAN -> R.string.fx_gaussian
        VisualEffect.MOTION_BLUR -> R.string.fx_motion_blur
        VisualEffect.SHARPEN -> R.string.fx_sharpen
        VisualEffect.NEON -> R.string.fx_neon
        VisualEffect.GLOW -> R.string.fx_glow
        VisualEffect.LIGHT_LEAK -> R.string.fx_light_leak
        VisualEffect.PARTICLES -> R.string.fx_particles
        VisualEffect.COLOR_SHIFT -> R.string.fx_color_shift
        VisualEffect.RGB_SPLIT -> R.string.fx_rgb_split
        VisualEffect.CHROMATIC -> R.string.fx_chromatic
        VisualEffect.GLITCH -> R.string.fx_glitch
        VisualEffect.RETRO -> R.string.fx_retro
        VisualEffect.VHS -> R.string.fx_vhs
        VisualEffect.NOISE -> R.string.fx_noise
        VisualEffect.GRAIN -> R.string.fx_grain
        VisualEffect.VIGNETTE -> R.string.fx_vignette
    }

@get:StringRes
val EffectCategory.labelRes: Int
    get() = when (this) {
        EffectCategory.FOCUS -> R.string.fx_cat_focus
        EffectCategory.LIGHT -> R.string.fx_cat_light
        EffectCategory.DIGITAL -> R.string.fx_cat_digital
        EffectCategory.FILM -> R.string.fx_cat_film
        EffectCategory.MOVEMENT -> R.string.fx_cat_movement
    }

@get:StringRes
val ColorFilter.labelRes: Int
    get() = when (this) {
        ColorFilter.NONE -> R.string.look_none
        ColorFilter.VIVID -> R.string.filter_vivid
        ColorFilter.WARM -> R.string.filter_warm
        ColorFilter.COOL -> R.string.filter_cool
        ColorFilter.CINEMA -> R.string.filter_cinema
        ColorFilter.MONO -> R.string.filter_mono
        ColorFilter.NOIR -> R.string.filter_noir
        ColorFilter.SEPIA -> R.string.filter_sepia
        ColorFilter.FADE -> R.string.filter_fade
        ColorFilter.VINTAGE -> R.string.filter_vintage
    }

@get:StringRes
val ColorAdjustment.labelRes: Int
    get() = when (this) {
        ColorAdjustment.EXPOSURE -> R.string.adjust_exposure
        ColorAdjustment.BRIGHTNESS -> R.string.adjust_brightness
        ColorAdjustment.CONTRAST -> R.string.adjust_contrast
        ColorAdjustment.SATURATION -> R.string.adjust_saturation
        ColorAdjustment.TEMPERATURE -> R.string.adjust_temperature
        ColorAdjustment.TINT -> R.string.adjust_tint
        ColorAdjustment.HIGHLIGHTS -> R.string.adjust_highlights
        ColorAdjustment.SHADOWS -> R.string.adjust_shadows
    }

@get:StringRes
val EdgeMotion.labelRes: Int
    get() = when (this) {
        EdgeMotion.NONE -> R.string.look_none
        EdgeMotion.FADE -> R.string.motion_fade
        EdgeMotion.ZOOM_IN -> R.string.motion_zoom_in
        EdgeMotion.ZOOM_OUT -> R.string.motion_zoom_out
        EdgeMotion.SLIDE_LEFT -> R.string.motion_slide_left
        EdgeMotion.SLIDE_RIGHT -> R.string.motion_slide_right
        EdgeMotion.SLIDE_UP -> R.string.motion_slide_up
        EdgeMotion.SLIDE_DOWN -> R.string.motion_slide_down
        EdgeMotion.SPIN -> R.string.motion_spin
        EdgeMotion.POP -> R.string.motion_pop
        EdgeMotion.BOUNCE -> R.string.motion_bounce
        EdgeMotion.WIPE -> R.string.motion_wipe
        EdgeMotion.WORDS -> R.string.motion_words
    }

@get:StringRes
val LoopMotion.labelRes: Int
    get() = when (this) {
        LoopMotion.NONE -> R.string.look_none
        LoopMotion.KEN_BURNS_IN -> R.string.loop_ken_burns_in
        LoopMotion.KEN_BURNS_OUT -> R.string.loop_ken_burns_out
        LoopMotion.PAN_LEFT -> R.string.loop_pan_left
        LoopMotion.PAN_RIGHT -> R.string.loop_pan_right
        LoopMotion.PULSE -> R.string.loop_pulse
        LoopMotion.SWING -> R.string.loop_swing
        LoopMotion.SHAKE -> R.string.loop_shake
        LoopMotion.FLOAT -> R.string.loop_float
        LoopMotion.BLINK -> R.string.loop_blink
        LoopMotion.SPIN -> R.string.loop_spin
    }

@get:StringRes
val TransitionKind.labelRes: Int
    get() = when (this) {
        TransitionKind.NONE -> R.string.look_none
        TransitionKind.FADE_BLACK -> R.string.transition_fade_black
        TransitionKind.FLASH -> R.string.transition_flash
        TransitionKind.ZOOM -> R.string.transition_zoom
        TransitionKind.SLIDE -> R.string.transition_slide
        TransitionKind.SPIN -> R.string.transition_spin
        TransitionKind.BLUR -> R.string.transition_blur
        TransitionKind.GLITCH -> R.string.transition_glitch
        TransitionKind.WIPE -> R.string.transition_wipe
        TransitionKind.CIRCLE -> R.string.transition_circle
    }
