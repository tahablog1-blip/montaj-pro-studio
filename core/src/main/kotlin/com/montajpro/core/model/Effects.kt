package com.montajpro.core.model

import com.montajpro.core.grade.ColorCurves
import com.montajpro.core.grade.LutRef
import com.montajpro.core.model.EffectOption.ANGLE
import com.montajpro.core.model.EffectOption.COLOR
import com.montajpro.core.model.EffectOption.SCALE
import com.montajpro.core.model.EffectOption.SPEED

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

enum class EffectCategory { FOCUS, LIGHT, DIGITAL, FILM, MOVEMENT, ART, WEATHER, COLOR }

/** Settings an effect may have beyond strength and opacity, which every effect has. */
enum class EffectOption { SPEED, SCALE, COLOR, ANGLE }

/**
 * A visual effect drawn by a GLSL shader. The order here is the order in which effects are first
 * stacked; the user may rearrange them. [options] lists only what the shader really reads.
 */
enum class VisualEffect(
    val category: EffectCategory,
    val options: Set<EffectOption> = emptySet(),
    /** Degrees clockwise from the right, as on screen. */
    val defaultAngle: Int = 0,
) {
    SHAKE(EffectCategory.MOVEMENT, setOf(SPEED)),
    ZOOM_PULSE(EffectCategory.MOVEMENT, setOf(SPEED)),
    DISTORTION(EffectCategory.MOVEMENT, setOf(SPEED, SCALE)),
    PIXELATE(EffectCategory.DIGITAL),
    BLUR(EffectCategory.FOCUS),
    GAUSSIAN(EffectCategory.FOCUS),
    MOTION_BLUR(EffectCategory.FOCUS, setOf(ANGLE)),
    SHARPEN(EffectCategory.FOCUS, setOf(SCALE)),
    NEON(EffectCategory.LIGHT, setOf(SPEED, SCALE, COLOR)),
    GLOW(EffectCategory.LIGHT, setOf(SCALE, COLOR)),
    LIGHT_LEAK(EffectCategory.LIGHT, setOf(SPEED, SCALE, COLOR)),
    PARTICLES(EffectCategory.LIGHT, setOf(SPEED, SCALE, COLOR, ANGLE), defaultAngle = 270),
    COLOR_SHIFT(EffectCategory.DIGITAL, setOf(SPEED)),
    RGB_SPLIT(EffectCategory.DIGITAL, setOf(ANGLE), defaultAngle = 345),
    CHROMATIC(EffectCategory.DIGITAL),
    GLITCH(EffectCategory.DIGITAL, setOf(SPEED, SCALE)),
    RETRO(EffectCategory.FILM, setOf(SPEED, COLOR)),
    VHS(EffectCategory.FILM, setOf(SPEED, SCALE)),
    NOISE(EffectCategory.FILM, setOf(SPEED, SCALE)),
    GRAIN(EffectCategory.FILM, setOf(SPEED, SCALE)),
    VIGNETTE(EffectCategory.FILM, setOf(SCALE, COLOR)),

    RADIAL_BLUR(EffectCategory.FOCUS),
    SPIN_BLUR(EffectCategory.FOCUS),
    TILT_SHIFT(EffectCategory.FOCUS, setOf(SCALE)),
    BOKEH_BLUR(EffectCategory.FOCUS, setOf(SCALE)),
    EDGE_BLUR(EffectCategory.FOCUS, setOf(SCALE)),
    CLARITY(EffectCategory.FOCUS, setOf(SCALE)),
    SUN_RAYS(EffectCategory.LIGHT, setOf(SPEED, COLOR, ANGLE), defaultAngle = 305),
    LENS_FLARE(EffectCategory.LIGHT, setOf(SPEED, SCALE, COLOR)),
    STROBE(EffectCategory.LIGHT, setOf(SPEED, COLOR)),
    SPOTLIGHT(EffectCategory.LIGHT, setOf(SPEED, SCALE, COLOR)),
    RAINBOW(EffectCategory.LIGHT, setOf(SPEED, SCALE, ANGLE), defaultAngle = 330),
    BOKEH_LIGHTS(EffectCategory.LIGHT, setOf(SPEED, SCALE, COLOR)),
    SPARKLE(EffectCategory.LIGHT, setOf(SPEED, SCALE, COLOR)),
    AURORA(EffectCategory.LIGHT, setOf(SPEED, SCALE, COLOR)),
    LIGHT_RING(EffectCategory.LIGHT, setOf(SPEED, SCALE, COLOR)),
    ANAMORPHIC(EffectCategory.LIGHT, setOf(SCALE, COLOR)),
    STARBURST(EffectCategory.LIGHT, setOf(SCALE)),
    PRISM(EffectCategory.LIGHT, setOf(ANGLE)),
    DISCO(EffectCategory.LIGHT, setOf(SPEED, SCALE)),
    LASER(EffectCategory.LIGHT, setOf(SPEED, COLOR)),
    NEON_FRAME(EffectCategory.LIGHT, setOf(SPEED, SCALE, COLOR)),
    WINDOW_SHADOW(EffectCategory.LIGHT, setOf(SCALE, ANGLE), defaultAngle = 45),
    INVERT(EffectCategory.DIGITAL),
    POSTERIZE(EffectCategory.DIGITAL),
    THRESHOLD(EffectCategory.DIGITAL, setOf(COLOR)),
    THERMAL(EffectCategory.DIGITAL),
    NIGHT_VISION(EffectCategory.DIGITAL, setOf(SPEED)),
    DIGITAL_RAIN(EffectCategory.DIGITAL, setOf(SPEED, SCALE, COLOR)),
    SCANLINES(EffectCategory.DIGITAL, setOf(SPEED, SCALE)),
    CRT(EffectCategory.DIGITAL, setOf(SCALE)),
    LED_SCREEN(EffectCategory.DIGITAL, setOf(SCALE)),
    HEX_PIXEL(EffectCategory.DIGITAL),
    RING_PIXEL(EffectCategory.DIGITAL),
    BLOCK_SHIFT(EffectCategory.DIGITAL, setOf(SPEED, SCALE)),
    COLOR_SPLASH(EffectCategory.DIGITAL, setOf(COLOR)),
    PSYCHEDELIC(EffectCategory.DIGITAL, setOf(SPEED)),
    X_RAY(EffectCategory.DIGITAL),
    SOLARIZE(EffectCategory.DIGITAL),
    HOLOGRAM(EffectCategory.DIGITAL, setOf(SPEED, COLOR)),
    HANDHELD(EffectCategory.DIGITAL),
    DITHER(EffectCategory.DIGITAL, setOf(SCALE, COLOR)),
    VIEWFINDER(EffectCategory.DIGITAL, setOf(SPEED, SCALE, COLOR)),
    SYNTH_GRID(EffectCategory.DIGITAL, setOf(SPEED, COLOR)),
    LETTERBOX(EffectCategory.FILM, setOf(COLOR)),
    DUST(EffectCategory.FILM, setOf(SPEED, SCALE)),
    FILM_BURN(EffectCategory.FILM, setOf(SPEED, SCALE)),
    BLEACH(EffectCategory.FILM),
    DUOTONE(EffectCategory.FILM, setOf(COLOR)),
    FRAME_JUMP(EffectCategory.FILM, setOf(SPEED)),
    INSTANT_PHOTO(EffectCategory.FILM, setOf(SCALE)),
    FILM_STRIP(EffectCategory.FILM, setOf(SPEED, SCALE)),
    SKETCH(EffectCategory.ART, setOf(SCALE)),
    CARTOON(EffectCategory.ART, setOf(SCALE)),
    HALFTONE(EffectCategory.ART, setOf(SCALE, COLOR, ANGLE), defaultAngle = 45),
    CROSSHATCH(EffectCategory.ART, setOf(SCALE)),
    EMBOSS(EffectCategory.ART, setOf(ANGLE), defaultAngle = 225),
    OIL_PAINT(EffectCategory.ART, setOf(SCALE)),
    TRIANGLES(EffectCategory.ART),
    STAINED_GLASS(EffectCategory.ART, setOf(SCALE)),
    POP_ART(EffectCategory.ART),
    WATERCOLOR(EffectCategory.ART, setOf(SCALE)),
    BLUEPRINT(EffectCategory.ART),
    CHALKBOARD(EffectCategory.ART),
    SPEED_LINES(EffectCategory.ART, setOf(SPEED, COLOR)),
    MIRROR(EffectCategory.MOVEMENT, setOf(ANGLE)),
    KALEIDOSCOPE(EffectCategory.MOVEMENT, setOf(SPEED, SCALE)),
    FISHEYE(EffectCategory.MOVEMENT),
    SWIRL(EffectCategory.MOVEMENT, setOf(SCALE)),
    RIPPLE(EffectCategory.MOVEMENT, setOf(SPEED, SCALE)),
    HEAT_HAZE(EffectCategory.MOVEMENT, setOf(SPEED, SCALE)),
    TILE(EffectCategory.MOVEMENT),
    PANELS(EffectCategory.MOVEMENT),
    QUAD_MIRROR(EffectCategory.MOVEMENT),
    SPHERE(EffectCategory.MOVEMENT, setOf(SPEED)),
    TUNNEL(EffectCategory.MOVEMENT, setOf(SPEED, SCALE)),
    GLASS_TILES(EffectCategory.MOVEMENT, setOf(SCALE)),
    SHATTER(EffectCategory.MOVEMENT, setOf(SCALE)),
    TILT_3D(EffectCategory.MOVEMENT, setOf(SPEED)),
    DOUBLE_VISION(EffectCategory.MOVEMENT, setOf(SPEED, ANGLE)),
    ECHO_ZOOM(EffectCategory.MOVEMENT, setOf(SPEED)),
    ROLL(EffectCategory.MOVEMENT, setOf(SPEED)),
    SQUASH(EffectCategory.MOVEMENT, setOf(SPEED)),
    RAIN(EffectCategory.WEATHER, setOf(SPEED, SCALE, ANGLE), defaultAngle = 100),
    SNOW(EffectCategory.WEATHER, setOf(SPEED, SCALE)),
    FOG(EffectCategory.WEATHER, setOf(SPEED, SCALE, COLOR)),
    LIGHTNING(EffectCategory.WEATHER, setOf(SPEED, COLOR)),
    FIRE(EffectCategory.WEATHER, setOf(SPEED, SCALE)),
    BUBBLES(EffectCategory.WEATHER, setOf(SPEED, SCALE)),
    CONFETTI(EffectCategory.WEATHER, setOf(SPEED, SCALE)),
    HEARTS(EffectCategory.WEATHER, setOf(SPEED, SCALE, COLOR)),
    FIREFLIES(EffectCategory.WEATHER, setOf(SPEED, SCALE, COLOR)),
    LEAVES(EffectCategory.WEATHER, setOf(SPEED, SCALE, COLOR)),
    SMOKE(EffectCategory.WEATHER, setOf(SPEED, SCALE, COLOR)),
    UNDERWATER(EffectCategory.WEATHER, setOf(SPEED, SCALE)),
    RAIN_ON_LENS(EffectCategory.WEATHER, setOf(SPEED, SCALE)),
    FROST(EffectCategory.WEATHER, setOf(SCALE)),
    GALAXY(EffectCategory.WEATHER, setOf(SPEED)),
    SANDSTORM(EffectCategory.WEATHER, setOf(SPEED, SCALE)),
    FIREWORKS(EffectCategory.WEATHER, setOf(SPEED, COLOR)),

    TEAL_ORANGE(EffectCategory.COLOR),
    SEPIA_TONE(EffectCategory.COLOR),
    CROSS_PROCESS(EffectCategory.COLOR),
    FADED_FILM(EffectCategory.COLOR),
    KODAK_WARM(EffectCategory.COLOR),
    FUJI_GREEN(EffectCategory.COLOR),
    CYBERPUNK(EffectCategory.COLOR),
    MATRIX_GREEN(EffectCategory.COLOR),
    GOLDEN_HOUR(EffectCategory.COLOR),
    MOONLIGHT(EffectCategory.COLOR),
    NOIR(EffectCategory.COLOR),
    INFRARED(EffectCategory.COLOR),
    SPLIT_TONE(EffectCategory.COLOR, setOf(COLOR)),
    HUE_CYCLE(EffectCategory.COLOR, setOf(SPEED)),
    PASTEL(EffectCategory.COLOR),
    HIGH_KEY(EffectCategory.COLOR),
    LOW_KEY(EffectCategory.COLOR),
    VIBRANCE(EffectCategory.COLOR),
    GRADIENT_MAP(EffectCategory.COLOR, setOf(COLOR)),
    SUNSET_GRADIENT(EffectCategory.COLOR),
    COLOR_WASH(EffectCategory.COLOR, setOf(COLOR)),
    TECHNICOLOR(EffectCategory.COLOR),
    CHROME(EffectCategory.COLOR),
    AUTUMN(EffectCategory.COLOR),
    WINTER(EffectCategory.COLOR),
    SPRING(EffectCategory.COLOR),
    NEON_NIGHTS(EffectCategory.COLOR),
    LOMO(EffectCategory.COLOR),
    AQUA(EffectCategory.COLOR),
    RED_ALERT(EffectCategory.COLOR, setOf(SPEED)),
    LIGHT_SWEEP(EffectCategory.LIGHT, setOf(SPEED, SCALE, COLOR, ANGLE), defaultAngle = 300),
    PULSE_GLOW(EffectCategory.LIGHT, setOf(SPEED, COLOR)),
    FLASH(EffectCategory.LIGHT, setOf(SPEED, COLOR)),
    HALO(EffectCategory.LIGHT, setOf(SCALE, COLOR)),
    DREAMY(EffectCategory.LIGHT, setOf(SCALE)),
    STAGE_LIGHTS(EffectCategory.LIGHT, setOf(SPEED, COLOR)),
    CAUSTICS(EffectCategory.LIGHT, setOf(SPEED, SCALE)),
    TWINKLE(EffectCategory.LIGHT, setOf(SPEED, SCALE, COLOR)),
    ORBS(EffectCategory.LIGHT, setOf(SPEED, SCALE, COLOR)),
    EDGE_GLOW(EffectCategory.LIGHT, setOf(SCALE, COLOR)),
    COLOR_LIGHT(EffectCategory.LIGHT, setOf(SPEED, SCALE)),
    SHIMMER(EffectCategory.LIGHT, setOf(SPEED, SCALE)),
    DATAMOSH(EffectCategory.DIGITAL, setOf(SPEED, SCALE)),
    PIXEL_SORT(EffectCategory.DIGITAL, setOf(SCALE)),
    BIT_CRUSH(EffectCategory.DIGITAL, setOf(SCALE)),
    GAMEBOY(EffectCategory.DIGITAL, setOf(SCALE)),
    EIGHT_BIT(EffectCategory.DIGITAL, setOf(SCALE)),
    SIGNAL_LOSS(EffectCategory.DIGITAL, setOf(SPEED)),
    INTERLACE(EffectCategory.DIGITAL, setOf(SPEED, SCALE)),
    TV_STATIC(EffectCategory.DIGITAL, setOf(SPEED, SCALE)),
    RGB_WAVE(EffectCategory.DIGITAL, setOf(SPEED, SCALE)),
    NEGATIVE_FLASH(EffectCategory.DIGITAL, setOf(SPEED)),
    SPECTRUM(EffectCategory.DIGITAL, setOf(SPEED)),
    BINARY(EffectCategory.DIGITAL, setOf(SCALE, COLOR)),
    SUPER8(EffectCategory.FILM, setOf(SPEED, SCALE)),
    SILENT_FILM(EffectCategory.FILM, setOf(SPEED)),
    FILM_FLICKER(EffectCategory.FILM, setOf(SPEED)),
    OLD_TV(EffectCategory.FILM, setOf(SPEED)),
    FILM_GATE(EffectCategory.FILM, setOf(SPEED)),
    HALATION(EffectCategory.FILM, setOf(SCALE)),
    OVEREXPOSED(EffectCategory.FILM),
    DAGUERREOTYPE(EffectCategory.FILM, setOf(SPEED)),
    COLOR_PENCIL(EffectCategory.ART, setOf(SCALE)),
    INK(EffectCategory.ART, setOf(SCALE)),
    COMIC(EffectCategory.ART, setOf(SCALE)),
    NEON_EDGES(EffectCategory.ART, setOf(SCALE, COLOR)),
    MOSAIC_TILES(EffectCategory.ART, setOf(SCALE)),
    CROSS_STITCH(EffectCategory.ART, setOf(SCALE)),
    CHARCOAL(EffectCategory.ART, setOf(SCALE)),
    PAPER(EffectCategory.ART, setOf(SCALE)),
    PAINT_DABS(EffectCategory.ART, setOf(SCALE)),
    CELLS(EffectCategory.ART, setOf(SCALE)),
    LINO_CUT(EffectCategory.ART, setOf(SCALE, COLOR)),
    WAVE(EffectCategory.MOVEMENT, setOf(SPEED, SCALE)),
    PINCH(EffectCategory.MOVEMENT, setOf(SCALE)),
    BULGE(EffectCategory.MOVEMENT, setOf(SCALE)),
    SLOW_ZOOM(EffectCategory.MOVEMENT, setOf(SPEED)),
    DRIFT(EffectCategory.MOVEMENT, setOf(SPEED, ANGLE)),
    VORTEX(EffectCategory.MOVEMENT, setOf(SPEED, SCALE)),
    TRIPLE(EffectCategory.MOVEMENT),
    POLAR(EffectCategory.MOVEMENT, setOf(SPEED)),
    STARFIELD(EffectCategory.WEATHER, setOf(SPEED, SCALE)),
    PETALS(EffectCategory.WEATHER, setOf(SPEED, SCALE, COLOR)),
    EMBERS(EffectCategory.WEATHER, setOf(SPEED, SCALE)),
    CLOUD_SHADOWS(EffectCategory.WEATHER, setOf(SPEED, SCALE)),
    SKIN_SMOOTH(EffectCategory.FOCUS, setOf(SCALE)),
    ENHANCE(EffectCategory.FOCUS),
    DENOISE(EffectCategory.FOCUS, setOf(SCALE)),
    SKY_SWAP(EffectCategory.WEATHER, setOf(COLOR)),
    BEAT_ZOOM(EffectCategory.MOVEMENT, setOf(SPEED)),
    BEAT_FLASH(EffectCategory.LIGHT, setOf(SPEED, COLOR)),
    LENS_FIX(EffectCategory.MOVEMENT, setOf(SCALE)),
    PHONE_FRAME(EffectCategory.FILM, setOf(SCALE, COLOR)),
    TV_FRAME(EffectCategory.FILM, setOf(SCALE, COLOR)),

    /** Finds black bars in the film itself and enlarges the picture until they are gone. */
    BARS_REMOVE(EffectCategory.MOVEMENT),

    /** Brings each frame's brightness nearer one level, so light that pulses shows less. */
    DEFLICKER(EffectCategory.LIGHT),
}

/**
 * How a value travels from one keyframe to the next. [CURVE] follows the keyframe's own
 * [Keyframe.curve]; the others are ready-made shapes.
 */
enum class Easing {
    LINEAR, EASE_IN, EASE_OUT, EASE_IN_OUT, HOLD,
    SINE_IN_OUT, EXPO_IN_OUT, BACK_IN, BACK_OUT, ELASTIC_OUT, BOUNCE_OUT, CURVE;

    /** The shape can go past the two keyframes on its way. */
    val overshoots: Boolean get() = this == BACK_IN || this == BACK_OUT || this == ELASTIC_OUT || this == CURVE
}

/**
 * A cubic Bezier curve from (0, 0) to (1, 1), as in CSS `cubic-bezier()`: (x1, y1) and (x2, y2)
 * are its two handles. Time runs along x, so the handles stay within 0..1 across; the value runs
 * along y and may go a little past either end.
 */
data class Curve(val x1: Float, val y1: Float, val x2: Float, val y2: Float) {
    init {
        require(x1 in 0f..1f && x2 in 0f..1f) { "A handle cannot go back in time" }
    }

    /** How far the value has gone when [x] of the time has passed. */
    fun at(x: Float): Float {
        if (x <= 0f) return 0f
        if (x >= 1f) return 1f
        // x(t) only grows, so halving the interval always finds t.
        var low = 0f
        var high = 1f
        var t = x
        repeat(24) {
            val now = bezier(t, x1, x2)
            if (kotlin.math.abs(now - x) < 1e-5f) return bezier(t, y1, y2)
            if (now < x) low = t else high = t
            t = (low + high) / 2f
        }
        return bezier(t, y1, y2)
    }

    companion object {
        val LINEAR = Curve(0f, 0f, 1f, 1f)
        val SMOOTH = Curve(0.42f, 0f, 0.58f, 1f)
        const val LOWEST = -0.5f
        const val HIGHEST = 1.5f

        /** A curve whose handles are kept where they make sense. */
        fun of(x1: Float, y1: Float, x2: Float, y2: Float) = Curve(
            x1.coerceIn(0f, 1f), y1.coerceIn(LOWEST, HIGHEST), x2.coerceIn(0f, 1f), y2.coerceIn(LOWEST, HIGHEST),
        )

        private fun bezier(t: Float, a: Float, b: Float): Float {
            val u = 1f - t
            return 3f * u * u * t * a + 3f * u * t * t * b + t * t * t
        }
    }
}

/**
 * A value fixed at one moment. [timeUs] is measured in the clip's source, so that trimming and
 * splitting leave it on the same picture. [easing] describes the way to the next keyframe.
 */
data class Keyframe(
    val timeUs: Long,
    val value: Int,
    val easing: Easing = Easing.LINEAR,
    val curve: Curve? = null,
)

/** What of an effect can change over time. Speed cannot: it would make the animation jump. */
enum class EffectValue(val range: IntRange) {
    STRENGTH(1..100),
    OPACITY(0..100),
    SCALE(25..400),
    ANGLE(0..359),
}

/** Where a clip of the video track is drawn, on top of any ready-made movement. */
enum class TransformValue(val range: IntRange, val rest: Int) {
    /** Percent of the frame width, positive to the right. */
    X(-100..100, 0),

    /** Percent of the frame height, positive downwards. */
    Y(-100..100, 0),
    SCALE(10..500, 100),

    /** Degrees clockwise. */
    ROTATION(-360..360, 0),
    OPACITY(0..100, 100),
}

val EFFECT_SPEED_RANGE = 0..400

/** A stack of effects and their settings kept by name. Keyframes and times stay with their clip. */
data class EffectPreset(val id: String, val name: String, val effects: List<ClipEffect>)

/** What of this effect can be carried to another clip. */
fun ClipEffect.portable(): ClipEffect = copy(fromUs = 0, toUs = Long.MAX_VALUE, keys = emptyMap())

/** One effect on a clip. */
data class ClipEffect(
    val type: VisualEffect,
    /** 1..100. */
    val intensity: Int = DEFAULT_EFFECT_INTENSITY,
    val speedPercent: Int = 100,
    val scalePercent: Int = 100,
    val opacityPercent: Int = 100,
    /** Fully transparent means the effect's own colours. */
    val colorArgb: Long = 0,
    val angleDegrees: Int = type.defaultAngle,
    /** The part of the clip's source during which the effect shows. */
    val fromUs: Long = 0,
    val toUs: Long = Long.MAX_VALUE,
    /** A value with keyframes follows them and ignores the fixed setting above. */
    val keys: Map<EffectValue, List<Keyframe>> = emptyMap(),
) {
    /** The fixed setting, used while the value has no keyframes. */
    fun fixed(value: EffectValue): Int = when (value) {
        EffectValue.STRENGTH -> intensity
        EffectValue.OPACITY -> opacityPercent
        EffectValue.SCALE -> scalePercent
        EffectValue.ANGLE -> angleDegrees
    }

    fun withFixed(value: EffectValue, to: Int): ClipEffect {
        val held = to.coerceIn(value.range)
        return when (value) {
            EffectValue.STRENGTH -> copy(intensity = held)
            EffectValue.OPACITY -> copy(opacityPercent = held)
            EffectValue.SCALE -> copy(scalePercent = held)
            EffectValue.ANGLE -> copy(angleDegrees = held)
        }
    }

    /** Whether this effect has the value at all. */
    fun has(value: EffectValue): Boolean = when (value) {
        EffectValue.STRENGTH, EffectValue.OPACITY -> true
        EffectValue.SCALE -> EffectOption.SCALE in type.options
        EffectValue.ANGLE -> EffectOption.ANGLE in type.options
    }

    /** The same effect with every setting back as first added. */
    fun reset(): ClipEffect = ClipEffect(type)
}

enum class FilterCategory { NATURAL, PEOPLE, CINEMA, VINTAGE, MONO, WARM, COOL, NATURE, FOOD, NIGHT, CREATIVE }

/** A ready-made grade. Each is a set of values for the one colour shader. */
enum class ColorFilter(val category: FilterCategory?) {
    NONE(null),
    VIVID(FilterCategory.NATURAL),
    WARM(FilterCategory.WARM),
    COOL(FilterCategory.COOL),
    CINEMA(FilterCategory.CINEMA),
    MONO(FilterCategory.MONO),
    NOIR(FilterCategory.MONO),
    SEPIA(FilterCategory.VINTAGE),
    FADE(FilterCategory.VINTAGE),
    VINTAGE(FilterCategory.VINTAGE),
    CLEAN(FilterCategory.NATURAL),
    BRIGHT(FilterCategory.NATURAL),
    AIRY(FilterCategory.NATURAL),
    PUNCHY(FilterCategory.NATURAL),
    SOFT(FilterCategory.NATURAL),
    CRISP(FilterCategory.NATURAL),
    DEEP(FilterCategory.NATURAL),
    LIFT(FilterCategory.NATURAL),
    CALM(FilterCategory.NATURAL),
    RICH(FilterCategory.NATURAL),
    PORTRAIT(FilterCategory.PEOPLE),
    PEACH(FilterCategory.PEOPLE),
    ROSY(FilterCategory.PEOPLE),
    GOLDEN_SKIN(FilterCategory.PEOPLE),
    PORCELAIN(FilterCategory.PEOPLE),
    HONEY(FilterCategory.PEOPLE),
    BLUSH(FilterCategory.PEOPLE),
    STUDIO(FilterCategory.PEOPLE),
    MORNING(FilterCategory.PEOPLE),
    BRONZE(FilterCategory.PEOPLE),
    BLOCKBUSTER(FilterCategory.CINEMA),
    TEAL_ORANGE(FilterCategory.CINEMA),
    DRAMA(FilterCategory.CINEMA),
    THRILLER(FilterCategory.CINEMA),
    HORROR(FilterCategory.CINEMA),
    SCI_FI(FilterCategory.CINEMA),
    WESTERN(FilterCategory.CINEMA),
    EPIC(FilterCategory.CINEMA),
    INDIE(FilterCategory.CINEMA),
    NOSTALGIA(FilterCategory.CINEMA),
    ROMANCE(FilterCategory.CINEMA),
    DOCUMENTARY(FilterCategory.CINEMA),
    MIDNIGHT_BLUE(FilterCategory.CINEMA),
    DIGITAL_GREEN(FilterCategory.CINEMA),
    SEVENTIES(FilterCategory.VINTAGE),
    EIGHTIES(FilterCategory.VINTAGE),
    NINETIES(FilterCategory.VINTAGE),
    OLD_PHOTO(FilterCategory.VINTAGE),
    FADED_PRINT(FilterCategory.VINTAGE),
    CROSS_PROCESS(FilterCategory.VINTAGE),
    INSTANT(FilterCategory.VINTAGE),
    SLIDE_FILM(FilterCategory.VINTAGE),
    EXPIRED(FilterCategory.VINTAGE),
    RETRO_RED(FilterCategory.VINTAGE),
    SUN_BLEACHED(FilterCategory.VINTAGE),
    ARCHIVE(FilterCategory.VINTAGE),
    POSTCARD(FilterCategory.VINTAGE),
    COFFEE(FilterCategory.VINTAGE),
    SILVER(FilterCategory.MONO),
    SOFT_MONO(FilterCategory.MONO),
    HARD_MONO(FilterCategory.MONO),
    RED_LENS(FilterCategory.MONO),
    GREEN_LENS(FilterCategory.MONO),
    BLUE_LENS(FilterCategory.MONO),
    SELENIUM(FilterCategory.MONO),
    CYANOTYPE(FilterCategory.MONO),
    PLATINUM(FilterCategory.MONO),
    CHARCOAL(FilterCategory.MONO),
    HIGH_KEY(FilterCategory.MONO),
    GOLD_TONE(FilterCategory.MONO),
    SUNSET(FilterCategory.WARM),
    GOLDEN_HOUR(FilterCategory.WARM),
    AMBER(FilterCategory.WARM),
    DESERT(FilterCategory.WARM),
    AUTUMN(FilterCategory.WARM),
    CANDLE(FilterCategory.WARM),
    TERRACOTTA(FilterCategory.WARM),
    SUMMER(FilterCategory.WARM),
    COPPER(FilterCategory.WARM),
    ARCTIC(FilterCategory.COOL),
    WINTER(FilterCategory.COOL),
    OCEAN(FilterCategory.COOL),
    STEEL(FilterCategory.COOL),
    FROSTY(FilterCategory.COOL),
    MINT(FilterCategory.COOL),
    LAVENDER(FilterCategory.COOL),
    BLUE_HOUR(FilterCategory.COOL),
    GLACIER(FilterCategory.COOL),
    FOREST(FilterCategory.NATURE),
    SKY(FilterCategory.NATURE),
    SEA_BREEZE(FilterCategory.NATURE),
    SPRING(FilterCategory.NATURE),
    MOUNTAIN(FilterCategory.NATURE),
    OLD_TOWN(FilterCategory.NATURE),
    URBAN(FilterCategory.NATURE),
    GARDEN(FilterCategory.NATURE),
    BEACH(FilterCategory.NATURE),
    RAINY(FilterCategory.NATURE),
    SNOWY(FilterCategory.NATURE),
    TASTY(FilterCategory.FOOD),
    FRESH(FilterCategory.FOOD),
    SPICY(FilterCategory.FOOD),
    BAKERY(FilterCategory.FOOD),
    SWEET(FilterCategory.FOOD),
    DARK_TABLE(FilterCategory.FOOD),
    CAFE(FilterCategory.FOOD),
    CITY_NIGHT(FilterCategory.NIGHT),
    NEON_NIGHT(FilterCategory.NIGHT),
    MOONLIGHT(FilterCategory.NIGHT),
    LOW_LIGHT(FilterCategory.NIGHT),
    STREET_LAMPS(FilterCategory.NIGHT),
    PARTY(FilterCategory.NIGHT),
    DUSK(FilterCategory.NIGHT),
    CANDY(FilterCategory.CREATIVE),
    INFRARED(FilterCategory.CREATIVE),
    ALIEN(FilterCategory.CREATIVE),
    DREAM(FilterCategory.CREATIVE),
    ACID(FilterCategory.CREATIVE),
    PINK_BLUE(FilterCategory.CREATIVE),
    VIOLET(FilterCategory.CREATIVE),
    HEAT(FilterCategory.CREATIVE),
}

/** The adjustable colour values; each is -100..100 with 0 meaning untouched. */
enum class ColorAdjustment { EXPOSURE, BRIGHTNESS, CONTRAST, SATURATION, TEMPERATURE, TINT, HIGHLIGHTS, SHADOWS }

/** Non-destructive colour grading of a clip. */
data class ColorSpec(
    val filter: ColorFilter = ColorFilter.NONE,
    val filterPercent: Int = 100,
    val adjustments: Map<ColorAdjustment, Int> = emptyMap(),
    val curves: ColorCurves = ColorCurves(),
    val lut: LutRef? = null,
    val hsl: com.montajpro.core.grade.HslMix = com.montajpro.core.grade.HslMix(),
) {
    fun value(adjustment: ColorAdjustment): Int = adjustments[adjustment] ?: 0

    fun with(adjustment: ColorAdjustment, value: Int): ColorSpec {
        val clamped = value.coerceIn(-100, 100)
        return copy(adjustments = if (clamped == 0) adjustments - adjustment else adjustments + (adjustment to clamped))
    }

    val isNeutral: Boolean
        get() = (filter == ColorFilter.NONE || filterPercent == 0) && adjustments.values.all { it == 0 }

    /** True when curves or a LUT change the picture; these render as a colour table. */
    val hasGrade: Boolean
        get() = !curves.isNeutral || (lut != null && lut.strengthPercent > 0) || !hsl.isNeutral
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

    /** Letter by letter, as if typed. */
    TYPEWRITER(textOnly = true),

    /** Word by word, each fading in. */
    WORDS_FADE(textOnly = true),

    /** Word by word, each rising into place as it fades in. */
    WORDS_RISE(textOnly = true),

    /** Letter by letter, each fading in. */
    LETTERS_FADE(textOnly = true),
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
 * A change from the previous clip into this one. A [TransitionCategory.MIX] change plays on the
 * start of this clip, over the last picture of the previous one held still, so both are on screen.
 * Every other change plays half on the end of the previous clip and half on the start of this one,
 * and never shows the two together.
 */
enum class TransitionCategory { MIX, FADE, SHAPE, MOVE, STYLE }

/** Stored by name in saved projects: entries may be added, never renamed. */
enum class TransitionKind(val category: TransitionCategory?) {
    NONE(null),

    // Both pictures on screen at once.
    MIX_DISSOLVE(TransitionCategory.MIX),
    MIX_PUSH_LEFT(TransitionCategory.MIX),
    MIX_PUSH_UP(TransitionCategory.MIX),
    MIX_COVER(TransitionCategory.MIX),
    MIX_WIPE(TransitionCategory.MIX),
    MIX_CIRCLE(TransitionCategory.MIX),
    MIX_ZOOM(TransitionCategory.MIX),
    MIX_DOORS(TransitionCategory.MIX),
    MIX_BLINDS(TransitionCategory.MIX),
    MIX_BLOCKS(TransitionCategory.MIX),

    FADE_BLACK(TransitionCategory.FADE),
    FLASH(TransitionCategory.FADE),
    ZOOM(TransitionCategory.MOVE),
    SLIDE(TransitionCategory.MOVE),
    SPIN(TransitionCategory.MOVE),
    BLUR(TransitionCategory.STYLE),
    GLITCH(TransitionCategory.STYLE),
    WIPE(TransitionCategory.SHAPE),
    CIRCLE(TransitionCategory.SHAPE),

    FADE_GREY(TransitionCategory.FADE),
    NEGATIVE(TransitionCategory.FADE),
    FILM_BURN(TransitionCategory.FADE),
    NOISE_DISSOLVE(TransitionCategory.FADE),
    LUMA_FADE(TransitionCategory.FADE),
    LIGHT_SWEEP(TransitionCategory.FADE),

    WIPE_DOWN(TransitionCategory.SHAPE),
    WIPE_DIAGONAL(TransitionCategory.SHAPE),
    BARN_DOORS(TransitionCategory.SHAPE),
    SHUTTER(TransitionCategory.SHAPE),
    BLINDS(TransitionCategory.SHAPE),
    BLINDS_VERTICAL(TransitionCategory.SHAPE),
    CHECKERBOARD(TransitionCategory.SHAPE),
    BLOCKS(TransitionCategory.SHAPE),
    STRIPES(TransitionCategory.SHAPE),
    DIAMOND(TransitionCategory.SHAPE),
    SQUARE(TransitionCategory.SHAPE),
    STAR(TransitionCategory.SHAPE),
    HEART(TransitionCategory.SHAPE),
    CLOCK(TransitionCategory.SHAPE),
    DOTS(TransitionCategory.SHAPE),
    HEXAGONS(TransitionCategory.SHAPE),
    SPIRAL(TransitionCategory.SHAPE),
    RINGS(TransitionCategory.SHAPE),
    ZIGZAG(TransitionCategory.SHAPE),
    INK(TransitionCategory.SHAPE),
    CURTAIN(TransitionCategory.SHAPE),

    SLIDE_UP(TransitionCategory.MOVE),
    SLIDE_DOWN(TransitionCategory.MOVE),
    ZOOM_OUT(TransitionCategory.MOVE),
    SWIRL(TransitionCategory.MOVE),
    FLIP(TransitionCategory.MOVE),
    FLIP_VERTICAL(TransitionCategory.MOVE),
    DOOR(TransitionCategory.MOVE),
    SHAKE(TransitionCategory.MOVE),
    WHIP_PAN(TransitionCategory.MOVE),
    STRETCH(TransitionCategory.MOVE),
    TV_OFF(TransitionCategory.MOVE),
    DROP(TransitionCategory.MOVE),
    SPLIT_SLIDE(TransitionCategory.MOVE),
    SLICES(TransitionCategory.MOVE),

    PIXELATE(TransitionCategory.STYLE),
    RIPPLE(TransitionCategory.STYLE),
    WAVE(TransitionCategory.STYLE),
    RGB_SPLIT(TransitionCategory.STYLE),
    SCANLINES(TransitionCategory.STYLE),
    STATIC(TransitionCategory.STYLE),
    KALEIDOSCOPE(TransitionCategory.STYLE),
    FISHEYE(TransitionCategory.STYLE),
    MELT(TransitionCategory.STYLE),
    FILM_ROLL(TransitionCategory.STYLE),
    CRYSTAL(TransitionCategory.STYLE),
    FROSTED(TransitionCategory.STYLE),
    ;

    /** Whether the previous clip's picture is on screen together with this clip's. */
    val mixes: Boolean get() = category == TransitionCategory.MIX
}

data class TransitionSpec(
    val kind: TransitionKind = TransitionKind.NONE,
    val durationUs: Long = DEFAULT_TRANSITION_US,
)
