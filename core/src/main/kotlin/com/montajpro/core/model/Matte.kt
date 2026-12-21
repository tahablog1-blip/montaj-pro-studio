package com.montajpro.core.model

/** What part of a clip's picture is removed by its colour. */
enum class KeyMode { NONE, COLOR, PERSON }

/** The shape that keeps part of a clip and hides the rest. */
/** FREEHAND is a closed outline the user draws with a finger, kept as [Matte.points]. */
enum class MaskShape {
    NONE, RECTANGLE, ELLIPSE, LINE, FREEHAND,

    /** Shapes for a picture in picture; on the film they work like the others. */
    HEART, STAR,
}

/** What shows where a clip's picture was removed. */
enum class MatteFill {
    COLOR,
    BLUR,

    /** The removed part is filled from the picture around it, to hide a small logo or sign. */
    PATCH,
}

/**
 * Removing part of a main-track clip: a colour key (green or blue screen), the person cut out from
 * the background, and a shape mask. Positions and sizes are percent of the frame. On a picture in
 * picture they are percent of that picture, and what is removed shows the film under it.
 */
data class Matte(
    val key: KeyMode = KeyMode.NONE,
    val keyColorArgb: Long = GREEN,
    val tolerance: Int = 35,
    val softness: Int = 15,
    val spill: Int = 50,
    val mask: MaskShape = MaskShape.NONE,
    val maskX: Int = 50,
    val maskY: Int = 50,
    val maskWidth: Int = 60,
    val maskHeight: Int = 60,
    val maskAngle: Int = 0,
    val feather: Int = 10,
    val invert: Boolean = false,
    val fill: MatteFill = MatteFill.COLOR,
    val fillColorArgb: Long = 0xFF000000,
    /** The drawn outline for [MaskShape.FREEHAND]: x, y, x, y… in percent of the frame. */
    val points: List<Int> = emptyList(),
    /** A glowing line around the cut-out person, in tenths of a percent of the short side; 0 is off. */
    val outline: Int = 0,
    val outlineColorArgb: Long = 0xFFFFFFFF,
    /** On a picture in picture: the picture shows only inside the letters of these words; blank is off. */
    val text: String = "",
    val textFont: String = "cairo",
    /** On a picture in picture: rounded corners, as percent of its short side (50 makes a circle). */
    val cornerPercent: Int = 0,
    /** On a picture in picture: a coloured frame, in thousandths of its short side; 0 is none. */
    val borderPermille: Int = 0,
    val borderArgb: Long = 0xFFFFFFFF,
    /** On a picture in picture: a soft shadow under it, 0 is none. */
    val shadow: Int = 0,
) {
    val isActive: Boolean get() = key != KeyMode.NONE || mask != MaskShape.NONE
    val usesShader: Boolean get() = key == KeyMode.COLOR || mask != MaskShape.NONE

    fun clamped(): Matte = copy(
        tolerance = tolerance.coerceIn(0, 100),
        softness = softness.coerceIn(0, 100),
        spill = spill.coerceIn(0, 100),
        maskX = maskX.coerceIn(-50, 150),
        maskY = maskY.coerceIn(-50, 150),
        maskWidth = maskWidth.coerceIn(1, 200),
        maskHeight = maskHeight.coerceIn(1, 200),
        maskAngle = ((maskAngle % 360) + 360) % 360,
        feather = feather.coerceIn(0, 100),
        outline = outline.coerceIn(0, 30),
        text = text.take(MAX_MATTE_TEXT),
        cornerPercent = cornerPercent.coerceIn(0, 50),
        borderPermille = borderPermille.coerceIn(0, 80),
        shadow = shadow.coerceIn(0, 100),
        points = points.take(FreehandMask.POINTS * 2).let { if (it.size % 2 == 0) it else it.dropLast(1) }
            .map { it.coerceIn(-20, 120) },
    )

    /** The picture in picture has rounded corners, a frame or a shadow. */
    val framed: Boolean get() = cornerPercent > 0 || borderPermille > 0 || shadow > 0

    companion object {
        const val MAX_MATTE_TEXT = 40
        const val GREEN = 0xFF00B140
        const val BLUE = 0xFF0047BB
    }
}
