package com.montajpro.core.graphics

/** Which choices of a [GraphicSpec] a design reads, so that its editor offers only those. */
enum class Uses { TEAM, EVENT, PLAYER, SECOND_PLAYER, STATUS, STAT, PERIOD, COUNTER, FORMATION, AWARD }

class GraphicTemplate(
    /** Stored in projects, so it never changes. */
    val id: String,
    val category: GraphicCategory,
    val style: GraphicStyle,
    val enter: EnterMotion,
    val exit: ExitMotion,
    val hold: HoldMotion = HoldMotion.NONE,
    val from: FromSide = FromSide.BOTTOM,
    val backdrop: Backdrop = Backdrop.NONE,
    val durationMs: Int = 4000,
    /** The point scaling and zooming keep in place, as fractions of the frame. */
    val anchorX: Float = 0.5f,
    val anchorY: Float = 0.5f,
    val uses: Set<Uses> = emptySet(),
    val texts: List<TextField> = emptyList(),
    val pictures: List<PictureSlot> = emptyList(),
    /** Parts that can be hidden, moved and resized one by one. */
    val parts: List<String>,
    val draw: Painter.() -> Unit,
)

/** The picture area in design units. */
class Stage(val width: Float, val height: Float) {
    val cx = width / 2
    val cy = height / 2
    val portrait = height > width * 1.1f
    val landscape = width > height * 1.1f

    /** Vertical video is covered by the app's own buttons near the top and bottom. */
    val tall = height > width * 1.5f
    val top = height * if (tall) 0.1f else 0.055f
    val bottom = height * if (tall) 0.8f else 0.93f

    /** The width a bar or card should take. */
    val barWidth: Float = minOf(width - 70f, if (landscape) 1320f else 940f)
}
