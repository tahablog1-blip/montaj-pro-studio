package com.montajpro.ui

import androidx.annotation.StringRes
import com.montajpro.core.model.ColorAdjustment
import com.montajpro.core.model.ColorFilter
import com.montajpro.core.model.EdgeMotion
import com.montajpro.core.model.EffectCategory
import com.montajpro.core.model.FilterCategory
import com.montajpro.core.model.LoopMotion
import com.montajpro.core.model.TransitionCategory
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
        VisualEffect.RADIAL_BLUR -> R.string.fx_radial_blur
        VisualEffect.SPIN_BLUR -> R.string.fx_spin_blur
        VisualEffect.TILT_SHIFT -> R.string.fx_tilt_shift
        VisualEffect.BOKEH_BLUR -> R.string.fx_bokeh_blur
        VisualEffect.EDGE_BLUR -> R.string.fx_edge_blur
        VisualEffect.CLARITY -> R.string.fx_clarity
        VisualEffect.SUN_RAYS -> R.string.fx_sun_rays
        VisualEffect.LENS_FLARE -> R.string.fx_lens_flare
        VisualEffect.STROBE -> R.string.fx_strobe
        VisualEffect.SPOTLIGHT -> R.string.fx_spotlight
        VisualEffect.RAINBOW -> R.string.fx_rainbow
        VisualEffect.BOKEH_LIGHTS -> R.string.fx_bokeh_lights
        VisualEffect.SPARKLE -> R.string.fx_sparkle
        VisualEffect.AURORA -> R.string.fx_aurora
        VisualEffect.LIGHT_RING -> R.string.fx_light_ring
        VisualEffect.ANAMORPHIC -> R.string.fx_anamorphic
        VisualEffect.STARBURST -> R.string.fx_starburst
        VisualEffect.PRISM -> R.string.fx_prism
        VisualEffect.DISCO -> R.string.fx_disco
        VisualEffect.LASER -> R.string.fx_laser
        VisualEffect.NEON_FRAME -> R.string.fx_neon_frame
        VisualEffect.WINDOW_SHADOW -> R.string.fx_window_shadow
        VisualEffect.INVERT -> R.string.fx_invert
        VisualEffect.POSTERIZE -> R.string.fx_posterize
        VisualEffect.THRESHOLD -> R.string.fx_threshold
        VisualEffect.THERMAL -> R.string.fx_thermal
        VisualEffect.NIGHT_VISION -> R.string.fx_night_vision
        VisualEffect.DIGITAL_RAIN -> R.string.fx_digital_rain
        VisualEffect.SCANLINES -> R.string.fx_scanlines
        VisualEffect.CRT -> R.string.fx_crt
        VisualEffect.LED_SCREEN -> R.string.fx_led_screen
        VisualEffect.HEX_PIXEL -> R.string.fx_hex_pixel
        VisualEffect.RING_PIXEL -> R.string.fx_ring_pixel
        VisualEffect.BLOCK_SHIFT -> R.string.fx_block_shift
        VisualEffect.COLOR_SPLASH -> R.string.fx_color_splash
        VisualEffect.PSYCHEDELIC -> R.string.fx_psychedelic
        VisualEffect.X_RAY -> R.string.fx_x_ray
        VisualEffect.SOLARIZE -> R.string.fx_solarize
        VisualEffect.HOLOGRAM -> R.string.fx_hologram
        VisualEffect.HANDHELD -> R.string.fx_handheld
        VisualEffect.DITHER -> R.string.fx_dither
        VisualEffect.VIEWFINDER -> R.string.fx_viewfinder
        VisualEffect.SYNTH_GRID -> R.string.fx_synth_grid
        VisualEffect.LETTERBOX -> R.string.fx_letterbox
        VisualEffect.DUST -> R.string.fx_dust
        VisualEffect.FILM_BURN -> R.string.fx_film_burn
        VisualEffect.BLEACH -> R.string.fx_bleach
        VisualEffect.DUOTONE -> R.string.fx_duotone
        VisualEffect.FRAME_JUMP -> R.string.fx_frame_jump
        VisualEffect.INSTANT_PHOTO -> R.string.fx_instant_photo
        VisualEffect.FILM_STRIP -> R.string.fx_film_strip
        VisualEffect.SKETCH -> R.string.fx_sketch
        VisualEffect.CARTOON -> R.string.fx_cartoon
        VisualEffect.HALFTONE -> R.string.fx_halftone
        VisualEffect.CROSSHATCH -> R.string.fx_crosshatch
        VisualEffect.EMBOSS -> R.string.fx_emboss
        VisualEffect.OIL_PAINT -> R.string.fx_oil_paint
        VisualEffect.TRIANGLES -> R.string.fx_triangles
        VisualEffect.STAINED_GLASS -> R.string.fx_stained_glass
        VisualEffect.POP_ART -> R.string.fx_pop_art
        VisualEffect.WATERCOLOR -> R.string.fx_watercolor
        VisualEffect.BLUEPRINT -> R.string.fx_blueprint
        VisualEffect.CHALKBOARD -> R.string.fx_chalkboard
        VisualEffect.SPEED_LINES -> R.string.fx_speed_lines
        VisualEffect.MIRROR -> R.string.fx_mirror
        VisualEffect.KALEIDOSCOPE -> R.string.fx_kaleidoscope
        VisualEffect.FISHEYE -> R.string.fx_fisheye
        VisualEffect.SWIRL -> R.string.fx_swirl
        VisualEffect.RIPPLE -> R.string.fx_ripple
        VisualEffect.HEAT_HAZE -> R.string.fx_heat_haze
        VisualEffect.TILE -> R.string.fx_tile
        VisualEffect.PANELS -> R.string.fx_panels
        VisualEffect.QUAD_MIRROR -> R.string.fx_quad_mirror
        VisualEffect.SPHERE -> R.string.fx_sphere
        VisualEffect.TUNNEL -> R.string.fx_tunnel
        VisualEffect.GLASS_TILES -> R.string.fx_glass_tiles
        VisualEffect.SHATTER -> R.string.fx_shatter
        VisualEffect.TILT_3D -> R.string.fx_tilt_3d
        VisualEffect.DOUBLE_VISION -> R.string.fx_double_vision
        VisualEffect.ECHO_ZOOM -> R.string.fx_echo_zoom
        VisualEffect.ROLL -> R.string.fx_roll
        VisualEffect.SQUASH -> R.string.fx_squash
        VisualEffect.RAIN -> R.string.fx_rain
        VisualEffect.SNOW -> R.string.fx_snow
        VisualEffect.FOG -> R.string.fx_fog
        VisualEffect.LIGHTNING -> R.string.fx_lightning
        VisualEffect.FIRE -> R.string.fx_fire
        VisualEffect.BUBBLES -> R.string.fx_bubbles
        VisualEffect.CONFETTI -> R.string.fx_confetti
        VisualEffect.HEARTS -> R.string.fx_hearts
        VisualEffect.FIREFLIES -> R.string.fx_fireflies
        VisualEffect.LEAVES -> R.string.fx_leaves
        VisualEffect.SMOKE -> R.string.fx_smoke
        VisualEffect.UNDERWATER -> R.string.fx_underwater
        VisualEffect.RAIN_ON_LENS -> R.string.fx_rain_on_lens
        VisualEffect.FROST -> R.string.fx_frost
        VisualEffect.GALAXY -> R.string.fx_galaxy
        VisualEffect.SANDSTORM -> R.string.fx_sandstorm
        VisualEffect.FIREWORKS -> R.string.fx_fireworks
    }

@get:StringRes
val EffectCategory.labelRes: Int
    get() = when (this) {
        EffectCategory.FOCUS -> R.string.fx_cat_focus
        EffectCategory.LIGHT -> R.string.fx_cat_light
        EffectCategory.DIGITAL -> R.string.fx_cat_digital
        EffectCategory.FILM -> R.string.fx_cat_film
        EffectCategory.MOVEMENT -> R.string.fx_cat_movement
        EffectCategory.ART -> R.string.fx_cat_art
        EffectCategory.WEATHER -> R.string.fx_cat_weather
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
        ColorFilter.CLEAN -> R.string.filter_clean
        ColorFilter.BRIGHT -> R.string.filter_bright
        ColorFilter.AIRY -> R.string.filter_airy
        ColorFilter.PUNCHY -> R.string.filter_punchy
        ColorFilter.SOFT -> R.string.filter_soft
        ColorFilter.CRISP -> R.string.filter_crisp
        ColorFilter.DEEP -> R.string.filter_deep
        ColorFilter.LIFT -> R.string.filter_lift
        ColorFilter.CALM -> R.string.filter_calm
        ColorFilter.RICH -> R.string.filter_rich
        ColorFilter.PORTRAIT -> R.string.filter_portrait
        ColorFilter.PEACH -> R.string.filter_peach
        ColorFilter.ROSY -> R.string.filter_rosy
        ColorFilter.GOLDEN_SKIN -> R.string.filter_golden_skin
        ColorFilter.PORCELAIN -> R.string.filter_porcelain
        ColorFilter.HONEY -> R.string.filter_honey
        ColorFilter.BLUSH -> R.string.filter_blush
        ColorFilter.STUDIO -> R.string.filter_studio
        ColorFilter.MORNING -> R.string.filter_morning
        ColorFilter.BRONZE -> R.string.filter_bronze
        ColorFilter.BLOCKBUSTER -> R.string.filter_blockbuster
        ColorFilter.TEAL_ORANGE -> R.string.filter_teal_orange
        ColorFilter.DRAMA -> R.string.filter_drama
        ColorFilter.THRILLER -> R.string.filter_thriller
        ColorFilter.HORROR -> R.string.filter_horror
        ColorFilter.SCI_FI -> R.string.filter_sci_fi
        ColorFilter.WESTERN -> R.string.filter_western
        ColorFilter.EPIC -> R.string.filter_epic
        ColorFilter.INDIE -> R.string.filter_indie
        ColorFilter.NOSTALGIA -> R.string.filter_nostalgia
        ColorFilter.ROMANCE -> R.string.filter_romance
        ColorFilter.DOCUMENTARY -> R.string.filter_documentary
        ColorFilter.MIDNIGHT_BLUE -> R.string.filter_midnight_blue
        ColorFilter.DIGITAL_GREEN -> R.string.filter_digital_green
        ColorFilter.SEVENTIES -> R.string.filter_seventies
        ColorFilter.EIGHTIES -> R.string.filter_eighties
        ColorFilter.NINETIES -> R.string.filter_nineties
        ColorFilter.OLD_PHOTO -> R.string.filter_old_photo
        ColorFilter.FADED_PRINT -> R.string.filter_faded_print
        ColorFilter.CROSS_PROCESS -> R.string.filter_cross_process
        ColorFilter.INSTANT -> R.string.filter_instant
        ColorFilter.SLIDE_FILM -> R.string.filter_slide_film
        ColorFilter.EXPIRED -> R.string.filter_expired
        ColorFilter.RETRO_RED -> R.string.filter_retro_red
        ColorFilter.SUN_BLEACHED -> R.string.filter_sun_bleached
        ColorFilter.ARCHIVE -> R.string.filter_archive
        ColorFilter.POSTCARD -> R.string.filter_postcard
        ColorFilter.COFFEE -> R.string.filter_coffee
        ColorFilter.SILVER -> R.string.filter_silver
        ColorFilter.SOFT_MONO -> R.string.filter_soft_mono
        ColorFilter.HARD_MONO -> R.string.filter_hard_mono
        ColorFilter.RED_LENS -> R.string.filter_red_lens
        ColorFilter.GREEN_LENS -> R.string.filter_green_lens
        ColorFilter.BLUE_LENS -> R.string.filter_blue_lens
        ColorFilter.SELENIUM -> R.string.filter_selenium
        ColorFilter.CYANOTYPE -> R.string.filter_cyanotype
        ColorFilter.PLATINUM -> R.string.filter_platinum
        ColorFilter.CHARCOAL -> R.string.filter_charcoal
        ColorFilter.HIGH_KEY -> R.string.filter_high_key
        ColorFilter.GOLD_TONE -> R.string.filter_gold_tone
        ColorFilter.SUNSET -> R.string.filter_sunset
        ColorFilter.GOLDEN_HOUR -> R.string.filter_golden_hour
        ColorFilter.AMBER -> R.string.filter_amber
        ColorFilter.DESERT -> R.string.filter_desert
        ColorFilter.AUTUMN -> R.string.filter_autumn
        ColorFilter.CANDLE -> R.string.filter_candle
        ColorFilter.TERRACOTTA -> R.string.filter_terracotta
        ColorFilter.SUMMER -> R.string.filter_summer
        ColorFilter.COPPER -> R.string.filter_copper
        ColorFilter.ARCTIC -> R.string.filter_arctic
        ColorFilter.WINTER -> R.string.filter_winter
        ColorFilter.OCEAN -> R.string.filter_ocean
        ColorFilter.STEEL -> R.string.filter_steel
        ColorFilter.FROSTY -> R.string.filter_frosty
        ColorFilter.MINT -> R.string.filter_mint
        ColorFilter.LAVENDER -> R.string.filter_lavender
        ColorFilter.BLUE_HOUR -> R.string.filter_blue_hour
        ColorFilter.GLACIER -> R.string.filter_glacier
        ColorFilter.FOREST -> R.string.filter_forest
        ColorFilter.SKY -> R.string.filter_sky
        ColorFilter.SEA_BREEZE -> R.string.filter_sea_breeze
        ColorFilter.SPRING -> R.string.filter_spring
        ColorFilter.MOUNTAIN -> R.string.filter_mountain
        ColorFilter.OLD_TOWN -> R.string.filter_old_town
        ColorFilter.URBAN -> R.string.filter_urban
        ColorFilter.GARDEN -> R.string.filter_garden
        ColorFilter.BEACH -> R.string.filter_beach
        ColorFilter.RAINY -> R.string.filter_rainy
        ColorFilter.SNOWY -> R.string.filter_snowy
        ColorFilter.TASTY -> R.string.filter_tasty
        ColorFilter.FRESH -> R.string.filter_fresh
        ColorFilter.SPICY -> R.string.filter_spicy
        ColorFilter.BAKERY -> R.string.filter_bakery
        ColorFilter.SWEET -> R.string.filter_sweet
        ColorFilter.DARK_TABLE -> R.string.filter_dark_table
        ColorFilter.CAFE -> R.string.filter_cafe
        ColorFilter.CITY_NIGHT -> R.string.filter_city_night
        ColorFilter.NEON_NIGHT -> R.string.filter_neon_night
        ColorFilter.MOONLIGHT -> R.string.filter_moonlight
        ColorFilter.LOW_LIGHT -> R.string.filter_low_light
        ColorFilter.STREET_LAMPS -> R.string.filter_street_lamps
        ColorFilter.PARTY -> R.string.filter_party
        ColorFilter.DUSK -> R.string.filter_dusk
        ColorFilter.CANDY -> R.string.filter_candy
        ColorFilter.INFRARED -> R.string.filter_infrared
        ColorFilter.ALIEN -> R.string.filter_alien
        ColorFilter.DREAM -> R.string.filter_dream
        ColorFilter.ACID -> R.string.filter_acid
        ColorFilter.PINK_BLUE -> R.string.filter_pink_blue
        ColorFilter.VIOLET -> R.string.filter_violet
        ColorFilter.HEAT -> R.string.filter_heat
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
        TransitionKind.MIX_DISSOLVE -> R.string.transition_mix_dissolve
        TransitionKind.MIX_PUSH_LEFT -> R.string.transition_mix_push_left
        TransitionKind.MIX_PUSH_UP -> R.string.transition_mix_push_up
        TransitionKind.MIX_COVER -> R.string.transition_mix_cover
        TransitionKind.MIX_WIPE -> R.string.transition_mix_wipe
        TransitionKind.MIX_CIRCLE -> R.string.transition_mix_circle
        TransitionKind.MIX_ZOOM -> R.string.transition_mix_zoom
        TransitionKind.MIX_DOORS -> R.string.transition_mix_doors
        TransitionKind.MIX_BLINDS -> R.string.transition_mix_blinds
        TransitionKind.MIX_BLOCKS -> R.string.transition_mix_blocks
        TransitionKind.FADE_BLACK -> R.string.transition_fade_black
        TransitionKind.FLASH -> R.string.transition_flash
        TransitionKind.ZOOM -> R.string.transition_zoom
        TransitionKind.SLIDE -> R.string.transition_slide
        TransitionKind.SPIN -> R.string.transition_spin
        TransitionKind.BLUR -> R.string.transition_blur
        TransitionKind.GLITCH -> R.string.transition_glitch
        TransitionKind.WIPE -> R.string.transition_wipe
        TransitionKind.CIRCLE -> R.string.transition_circle
        TransitionKind.FADE_GREY -> R.string.transition_fade_grey
        TransitionKind.NEGATIVE -> R.string.transition_negative
        TransitionKind.FILM_BURN -> R.string.transition_film_burn
        TransitionKind.NOISE_DISSOLVE -> R.string.transition_noise_dissolve
        TransitionKind.LUMA_FADE -> R.string.transition_luma_fade
        TransitionKind.LIGHT_SWEEP -> R.string.transition_light_sweep
        TransitionKind.WIPE_DOWN -> R.string.transition_wipe_down
        TransitionKind.WIPE_DIAGONAL -> R.string.transition_wipe_diagonal
        TransitionKind.BARN_DOORS -> R.string.transition_barn_doors
        TransitionKind.SHUTTER -> R.string.transition_shutter
        TransitionKind.BLINDS -> R.string.transition_blinds
        TransitionKind.BLINDS_VERTICAL -> R.string.transition_blinds_vertical
        TransitionKind.CHECKERBOARD -> R.string.transition_checkerboard
        TransitionKind.BLOCKS -> R.string.transition_blocks
        TransitionKind.STRIPES -> R.string.transition_stripes
        TransitionKind.DIAMOND -> R.string.transition_diamond
        TransitionKind.SQUARE -> R.string.transition_square
        TransitionKind.STAR -> R.string.transition_star
        TransitionKind.HEART -> R.string.transition_heart
        TransitionKind.CLOCK -> R.string.transition_clock
        TransitionKind.DOTS -> R.string.transition_dots
        TransitionKind.HEXAGONS -> R.string.transition_hexagons
        TransitionKind.SPIRAL -> R.string.transition_spiral
        TransitionKind.RINGS -> R.string.transition_rings
        TransitionKind.ZIGZAG -> R.string.transition_zigzag
        TransitionKind.INK -> R.string.transition_ink
        TransitionKind.CURTAIN -> R.string.transition_curtain
        TransitionKind.SLIDE_UP -> R.string.transition_slide_up
        TransitionKind.SLIDE_DOWN -> R.string.transition_slide_down
        TransitionKind.ZOOM_OUT -> R.string.transition_zoom_out
        TransitionKind.SWIRL -> R.string.transition_swirl
        TransitionKind.FLIP -> R.string.transition_flip
        TransitionKind.FLIP_VERTICAL -> R.string.transition_flip_vertical
        TransitionKind.DOOR -> R.string.transition_door
        TransitionKind.SHAKE -> R.string.transition_shake
        TransitionKind.WHIP_PAN -> R.string.transition_whip_pan
        TransitionKind.STRETCH -> R.string.transition_stretch
        TransitionKind.TV_OFF -> R.string.transition_tv_off
        TransitionKind.DROP -> R.string.transition_drop
        TransitionKind.SPLIT_SLIDE -> R.string.transition_split_slide
        TransitionKind.SLICES -> R.string.transition_slices
        TransitionKind.PIXELATE -> R.string.transition_pixelate
        TransitionKind.RIPPLE -> R.string.transition_ripple
        TransitionKind.WAVE -> R.string.transition_wave
        TransitionKind.RGB_SPLIT -> R.string.transition_rgb_split
        TransitionKind.SCANLINES -> R.string.transition_scanlines
        TransitionKind.STATIC -> R.string.transition_static
        TransitionKind.KALEIDOSCOPE -> R.string.transition_kaleidoscope
        TransitionKind.FISHEYE -> R.string.transition_fisheye
        TransitionKind.MELT -> R.string.transition_melt
        TransitionKind.FILM_ROLL -> R.string.transition_film_roll
        TransitionKind.CRYSTAL -> R.string.transition_crystal
        TransitionKind.FROSTED -> R.string.transition_frosted
    }

@get:StringRes
val TransitionCategory.labelRes: Int
    get() = when (this) {
        TransitionCategory.MIX -> R.string.transition_cat_mix
        TransitionCategory.FADE -> R.string.transition_cat_fade
        TransitionCategory.SHAPE -> R.string.transition_cat_shape
        TransitionCategory.MOVE -> R.string.transition_cat_move
        TransitionCategory.STYLE -> R.string.transition_cat_style
    }

val FilterCategory.labelRes: Int
    get() = when (this) {
        FilterCategory.NATURAL -> R.string.filter_cat_natural
        FilterCategory.PEOPLE -> R.string.filter_cat_people
        FilterCategory.CINEMA -> R.string.filter_cat_cinema
        FilterCategory.VINTAGE -> R.string.filter_cat_vintage
        FilterCategory.MONO -> R.string.filter_cat_mono
        FilterCategory.WARM -> R.string.filter_cat_warm
        FilterCategory.COOL -> R.string.filter_cat_cool
        FilterCategory.NATURE -> R.string.filter_cat_nature
        FilterCategory.FOOD -> R.string.filter_cat_food
        FilterCategory.NIGHT -> R.string.filter_cat_night
        FilterCategory.CREATIVE -> R.string.filter_cat_creative
    }
