package com.montajpro.core.graphics

/**
 * What a graphic looks like at one instant, as plain shapes, text and pictures. Coordinates are in
 * design units: the short side of the frame is 1000 of them. A renderer only has to draw these, so
 * preview, export and the studio's thumbnails cannot disagree.
 */
data class Box(val x: Float, val y: Float, val w: Float, val h: Float) {
    val cx: Float get() = x + w / 2
    val cy: Float get() = y + h / 2
    val right: Float get() = x + w
    val bottom: Float get() = y + h

    fun inset(dx: Float, dy: Float = dx) = Box(x + dx, y + dy, w - dx * 2, h - dy * 2)

    fun scaled(factor: Float) = Box(cx - w * factor / 2, cy - h * factor / 2, w * factor, h * factor)

    companion object {
        fun centred(cx: Float, cy: Float, w: Float, h: Float = w) = Box(cx - w / 2, cy - h / 2, w, h)
    }
}

sealed interface Shape {
    data class Rect(val box: Box, val radius: Float = 0f) : Shape
    data class Oval(val box: Box) : Shape

    /** x, y pairs; always closed. */
    data class Poly(val points: List<Float>) : Shape

    /** Part of an oval's outline, in degrees clockwise from the right. Only stroked. */
    data class Arc(val box: Box, val start: Float, val sweep: Float) : Shape

    /** x, y pairs joined in order and left open. Only stroked. */
    data class Line(val points: List<Float>) : Shape

    /** [outer] with the ovals of [holes] cut out of it. */
    data class Cutout(val outer: Box, val holes: List<Box>) : Shape
}

/** Colours are 0xAARRGGBB. */
sealed interface Fill {
    data class Solid(val argb: Int) : Fill
    data class Linear(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val colors: List<Int>) : Fill
    data class Radial(val cx: Float, val cy: Float, val radius: Float, val colors: List<Int>) : Fill
}

data class Stroke(
    val argb: Int,
    val width: Float,
    /** Length of each dash and of the gap after it; a dash of zero draws a solid line. */
    val dash: Float = 0f,
    val gap: Float = 0f,
    /** How far along the pattern the line begins; moving it makes the dashes march. */
    val phase: Float = 0f,
    /** Round ends and corners rather than square ones. */
    val round: Boolean = false,
)

/** A shadow when offset, a glow when not. */
data class Shadow(val argb: Int, val blur: Float, val dx: Float = 0f, val dy: Float = 0f)

enum class Anchor { LEFT, CENTER, RIGHT }

sealed interface Node

data class ShapeNode(
    val shape: Shape,
    val fill: Fill? = null,
    val stroke: Stroke? = null,
    val shadow: Shadow? = null,
) : Node

/** One line of text, centred vertically on [y]. Shrunk to fit [maxWidth]. */
data class TextNode(
    val text: String,
    val x: Float,
    val y: Float,
    val size: Float,
    val fill: Fill,
    val anchor: Anchor,
    val maxWidth: Float,
    val bold: Boolean,
    val font: String,
    val stroke: Stroke? = null,
    val shadow: Shadow? = null,
) : Node

/** A picture from a file of the user's: a crest or a player's photograph. */
data class ImageNode(
    val path: String,
    val box: Box,
    val circle: Boolean = false,
    val radius: Float = 0f,
    /** Fill the box, cutting off what does not fit, rather than fitting inside it. */
    val cover: Boolean = false,
    /** A round team badge: a flag fills the disc, a crest with a clear ground sits whole inside it. */
    val badge: Boolean = false,
) : Node

/** A band of light crossing what is inside a group, only where something is drawn. */
data class Sweep(val x: Float, val width: Float, val slant: Float, val argb: Int)

data class Group(
    val children: List<Node>,
    val dx: Float = 0f,
    val dy: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotate: Float = 0f,
    val skewX: Float = 0f,
    val pivotX: Float = 0f,
    val pivotY: Float = 0f,
    val alpha: Float = 1f,
    val clip: Shape? = null,
    val sweep: Sweep? = null,
) : Node

data class Scene(val width: Float, val height: Float, val nodes: List<Node>) {
    val isEmpty: Boolean get() = nodes.isEmpty()
}
