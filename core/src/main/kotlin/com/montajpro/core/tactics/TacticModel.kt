package com.montajpro.core.tactics

import com.montajpro.core.graphics.Colors
import com.montajpro.core.model.Easing

/**
 * What a tactical element is. Its points mean different things for each kind; positions are x, y
 * pairs as parts of the frame, so 0,0 is the top left corner and 1,1 the bottom right.
 */
enum class TacticKind(val minPoints: Int, val maxPoints: Int) {
    /** One point: the middle of the ring, usually under a player's feet. */
    CIRCLE(1, 1),

    /** Two points: tail and tip. */
    ARROW(2, 2),

    /** Two or more points joined in order. */
    LINE(2, 12),

    /** Two opposite corners, or three and more for a free shape. */
    ZONE(2, 12),

    /** One point: where the pointer of the name card touches. */
    TAG(1, 1),

    /** One point: the feet of the lit player. */
    SPOTLIGHT(1, 1),

    /** One point: the middle of the words. */
    LABEL(1, 1),

    /** One point: the middle of a small sign such as a cross, a question mark or a numbered step. */
    MARKER(1, 1),

    /** Two points: where the player stands and how far and which way he looks. */
    CONE(2, 2),

    /** Two points: the ends of a measured distance. */
    MEASURE(2, 2),

    /** Three points: one end, the corner whose angle is shown, the other end. */
    ANGLE(3, 3),

    /** Two opposite corners of an area split into lanes or boxes. */
    GRID(2, 2),

    /** A path drawn by hand, kept as up to 64 points. */
    FREEHAND(2, 64),

    /** Two points: what is pointed at, and the middle of the words that explain it. */
    CALLOUT(2, 2),
}

/** The sign a marker shows. */
enum class MarkerGlyph { CROSS, CHECK, QUESTION, EXCLAIM, STAR, BALL, STEP, WARNING }

/** The way an arrow's body runs between its ends. */
enum class ArrowPath { STRAIGHT, WAVE, ZIGZAG }

/** How words are set: in a dark box, bare, on a coloured band, in a speech bubble, or as outlined letters. */
enum class LabelLook { BOX, PLAIN, BANNER, BUBBLE, OUTLINE }

enum class ArrowHead { TRIANGLE, CHEVRON, DOT, BAR, NONE }

enum class ZoneForm { RECT, ELLIPSE, FRAME, POLYGON }

enum class RingStyle { SOLID, DASHED, DOUBLE, SPOTLIGHT }

enum class TacticEnter { NONE, FADE, SCALE, DRAW, SLIDE, POP, TYPE }

enum class TacticExit { NONE, FADE, SCALE, SLIDE, DRAW }

/** Movement that goes on for as long as the element stays. */
enum class TacticLoop { NONE, PULSE, FLOW, BLINK, SPIN, BOUNCE, GLOW }

data class TacticStyle(
    val color: Int = Colors.YELLOW,
    /** The colour a gradient starts from, ending in [color]; unused while [gradient] is off. */
    val color2: Int = Colors.WHITE,
    val gradient: Boolean = false,
    /** Line thickness in thousandths of the frame's short side. */
    val widthPermille: Int = 8,
    val opacityPercent: Int = 100,
    /** How solid the inside of a ring or zone is. */
    val fillPercent: Int = 25,
    val glowPercent: Int = 35,
    val dashed: Boolean = false,
)

data class TacticMotion(
    val enter: TacticEnter = TacticEnter.FADE,
    val enterUs: Long = 400_000,
    val exit: TacticExit = TacticExit.FADE,
    val exitUs: Long = 300_000,
    /** Waited at the start of the element before it begins to arrive. */
    val delayUs: Long = 0,
    val loop: TacticLoop = TacticLoop.NONE,
    val speedPercent: Int = 100,
    val easing: Easing = Easing.EASE_OUT,
)

/**
 * Where the points are at one moment, measured from the start of the element. [easing] describes
 * the way to the next key.
 */
data class GeometryKey(val atUs: Long, val points: List<Float>, val easing: Easing = Easing.LINEAR)

data class TacticSpec(
    val kind: TacticKind,
    val points: List<Float>,
    val style: TacticStyle = TacticStyle(),
    val motion: TacticMotion = TacticMotion(),
    /** Width of a ring, spotlight, card or label, in thousandths of the frame's short side. */
    val sizePermille: Int = 110,
    /** Height of a ring as a part of its width: 100 is round, less lies down on the pitch. */
    val flattenPercent: Int = 38,
    val ring: RingStyle = RingStyle.SOLID,
    /** How far an arrow bows to its left (negative) or right, in percent of its length. */
    val bendPercent: Int = 0,
    val tail: ArrowHead = ArrowHead.NONE,
    val head: ArrowHead = ArrowHead.TRIANGLE,
    val headPercent: Int = 100,
    /** Two thin lines side by side instead of one. */
    val twin: Boolean = false,
    /** Thin at the tail and wide at the tip. */
    val taper: Boolean = false,
    /** A line or run of keys drawn as one curve rather than straight pieces. */
    val smooth: Boolean = false,
    /** Marks on the points of a line. */
    val dots: Boolean = true,
    val zone: ZoneForm = ZoneForm.RECT,
    val text: String = "",
    val number: String = "",
    /** Which way a player faces or goes, clockwise from the right; null shows nothing. */
    val directionDegrees: Int? = null,
    /** How much a spotlight darkens everything else. */
    val dimPercent: Int = 55,
    /** When not empty the element follows these instead of [points]. Sorted by time. */
    val keys: List<GeometryKey> = emptyList(),
    val glyph: MarkerGlyph = MarkerGlyph.CROSS,
    val path: ArrowPath = ArrowPath.STRAIGHT,
    val look: LabelLook = LabelLook.BOX,
    /** How wide a cone opens, in degrees. */
    val spreadDegrees: Int = 40,
    /** How many metres the width of the frame covers, for measured distances. */
    val scaleMetres: Int = 60,
    val columns: Int = 5,
    val rows: Int = 1,
    /** Turned clockwise around its middle, in degrees. */
    val rotationDegrees: Int = 0,
    /** The size of its words, in percent of their usual size. */
    val textPercent: Int = 100,
    /** A dark edge around every line, so that it stands out on a bright picture. */
    val outline: Boolean = false,
    /** A line that ends in [head], like a run of passes. */
    val lineHead: Boolean = false,
    /** How long the measured run takes, in tenths of a second; above 0 a measure can show a speed. */
    val spanTenths: Int = 0,
    /** For an element that moves by keys: the way it came, drawn behind it. */
    val trail: Boolean = false,
    /** For an element that moves by keys: where its run starts and ends. */
    val ends: Boolean = false,
) {
    val pointCount: Int get() = points.size / 2
}

object TacticRanges {
    val WIDTH = 2..60
    val SIZE = 30..600
    val FLATTEN = 15..100
    val BEND = -90..90
    val HEAD = 40..300
    val SPEED = 25..400
    val PERCENT = 0..100
    val SPREAD = 10..170
    val SCALE_METRES = 5..150
    val SPAN_TENTHS = 0..600
    val COLUMNS = 1..8
    val ROWS = 1..6
    val ROTATION = -180..180
    val TEXT_SIZE = 50..300
    const val MAX_TEXT = 60
    const val MAX_NUMBER = 3
    const val MAX_KEYS = 600
    const val MAX_ANIMATION_US = 10_000_000L

    /** Points may leave the frame a little, so that a zone or arrow can run off its edge. */
    const val MIN_COORDINATE = -0.5f
    const val MAX_COORDINATE = 1.5f

    fun coordinate(value: Float): Float =
        if (value.isFinite()) value.coerceIn(MIN_COORDINATE, MAX_COORDINATE) else 0.5f
}

/** Whether a list of coordinates suits an element of this kind. */
fun TacticKind.accepts(points: List<Float>): Boolean =
    points.size % 2 == 0 && points.size / 2 in minPoints..maxPoints

/** The same element with every setting inside its range. */
fun TacticSpec.sanitised(): TacticSpec {
    val ranges = TacticRanges
    fun held(list: List<Float>) = list.map(ranges::coordinate)
    return copy(
        points = held(points),
        style = style.copy(
            widthPermille = style.widthPermille.coerceIn(ranges.WIDTH),
            opacityPercent = style.opacityPercent.coerceIn(ranges.PERCENT),
            fillPercent = style.fillPercent.coerceIn(ranges.PERCENT),
            glowPercent = style.glowPercent.coerceIn(ranges.PERCENT),
        ),
        motion = motion.copy(
            enterUs = motion.enterUs.coerceIn(0, ranges.MAX_ANIMATION_US),
            exitUs = motion.exitUs.coerceIn(0, ranges.MAX_ANIMATION_US),
            delayUs = motion.delayUs.coerceIn(0, ranges.MAX_ANIMATION_US),
            speedPercent = motion.speedPercent.coerceIn(ranges.SPEED),
        ),
        sizePermille = sizePermille.coerceIn(ranges.SIZE),
        flattenPercent = flattenPercent.coerceIn(ranges.FLATTEN),
        bendPercent = bendPercent.coerceIn(ranges.BEND),
        headPercent = headPercent.coerceIn(ranges.HEAD),
        text = text.take(ranges.MAX_TEXT),
        number = number.take(ranges.MAX_NUMBER),
        directionDegrees = directionDegrees?.let { ((it % 360) + 360) % 360 },
        dimPercent = dimPercent.coerceIn(ranges.PERCENT),
        spreadDegrees = spreadDegrees.coerceIn(ranges.SPREAD),
        scaleMetres = scaleMetres.coerceIn(ranges.SCALE_METRES),
        spanTenths = spanTenths.coerceIn(ranges.SPAN_TENTHS),
        columns = columns.coerceIn(ranges.COLUMNS),
        rows = rows.coerceIn(ranges.ROWS),
        rotationDegrees = rotationDegrees.coerceIn(ranges.ROTATION),
        textPercent = textPercent.coerceIn(ranges.TEXT_SIZE),
        // A key for a different number of points would make the element jump apart.
        keys = keys.filter { it.points.size == points.size && it.atUs >= -ranges.MAX_ANIMATION_US }
            .map { it.copy(points = held(it.points)) }
            .sortedBy { it.atUs }
            .distinctBy { it.atUs }
            .take(ranges.MAX_KEYS),
    )
}
