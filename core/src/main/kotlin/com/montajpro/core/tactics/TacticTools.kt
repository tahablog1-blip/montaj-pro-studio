package com.montajpro.core.tactics

import com.montajpro.core.graphics.Colors

enum class TacticGroup { PLAYERS, ARROWS, LINES, ZONES, TEXT }

/**
 * What the toolbar offers. Each is only a starting point: every setting of what it makes can be
 * changed afterwards, including colour and shape.
 */
enum class TacticTool(val group: TacticGroup, val kind: TacticKind) {
    PLAYER_RING(TacticGroup.PLAYERS, TacticKind.CIRCLE),
    PULSE_RING(TacticGroup.PLAYERS, TacticKind.CIRCLE),
    DIRECTION_RING(TacticGroup.PLAYERS, TacticKind.CIRCLE),
    SPOTLIGHT(TacticGroup.PLAYERS, TacticKind.SPOTLIGHT),
    PLAYER_FRAME(TacticGroup.PLAYERS, TacticKind.ZONE),
    NAME_TAG(TacticGroup.PLAYERS, TacticKind.TAG),
    ARROW_PASS(TacticGroup.ARROWS, TacticKind.ARROW),
    ARROW_CURVE(TacticGroup.ARROWS, TacticKind.ARROW),
    ARROW_RUN(TacticGroup.ARROWS, TacticKind.ARROW),
    ARROW_PRESS(TacticGroup.ARROWS, TacticKind.ARROW),
    ARROW_ATTACK(TacticGroup.ARROWS, TacticKind.ARROW),
    ARROW_BOTH(TacticGroup.ARROWS, TacticKind.ARROW),
    ARROW_TWIN(TacticGroup.ARROWS, TacticKind.ARROW),
    LINE_LINK(TacticGroup.LINES, TacticKind.LINE),
    LINE_UNIT(TacticGroup.LINES, TacticKind.LINE),
    LINE_OFFSIDE(TacticGroup.LINES, TacticKind.LINE),
    LINE_PRESS(TacticGroup.LINES, TacticKind.LINE),
    ZONE_RECT(TacticGroup.ZONES, TacticKind.ZONE),
    ZONE_OVAL(TacticGroup.ZONES, TacticKind.ZONE),
    ZONE_FREE(TacticGroup.ZONES, TacticKind.ZONE),
    LABEL(TacticGroup.TEXT, TacticKind.LABEL),
    ;

    /**
     * A new element of this tool around the point [x], [y] (parts of the frame) of a picture
     * [width] by [height] pixels.
     */
    fun create(x: Float, y: Float, width: Int, height: Int): TacticSpec {
        val (w, h) = TacticEngine.designSize(width, height)
        /** Points given as distances in design units from the tapped place. */
        fun around(vararg offsets: Float): List<Float> = List(offsets.size) { i ->
            TacticRanges.coordinate(if (i % 2 == 0) x + offsets[i] / w else y + offsets[i] / h)
        }
        val draw = TacticMotion(enter = TacticEnter.DRAW, enterUs = 700_000)
        return when (this) {
            PLAYER_RING -> TacticSpec(
                kind, around(0f, 0f),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 8),
                motion = draw,
            )
            PULSE_RING -> TacticSpec(
                kind, around(0f, 0f),
                style = TacticStyle(color = Colors.RED, widthPermille = 8, glowPercent = 60),
                motion = TacticMotion(enter = TacticEnter.SCALE, loop = TacticLoop.PULSE),
            )
            DIRECTION_RING -> TacticSpec(
                kind, around(0f, 0f),
                style = TacticStyle(color = CYAN, widthPermille = 8),
                motion = draw.copy(loop = TacticLoop.FLOW),
                ring = RingStyle.DASHED,
                directionDegrees = 0,
            )
            SPOTLIGHT -> TacticSpec(
                kind, around(0f, 0f),
                style = TacticStyle(color = Colors.WHITE, widthPermille = 6, fillPercent = 15, glowPercent = 60),
                motion = TacticMotion(enterUs = 600_000),
            )
            PLAYER_FRAME -> TacticSpec(
                kind, around(-55f, -170f, 55f, 20f),
                style = TacticStyle(color = Colors.WHITE, widthPermille = 6),
                motion = TacticMotion(enter = TacticEnter.SCALE),
                zone = ZoneForm.FRAME,
            )
            NAME_TAG -> TacticSpec(
                kind, around(0f, 0f),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 6, glowPercent = 0),
                motion = TacticMotion(enter = TacticEnter.SCALE),
                number = "10",
            )
            ARROW_PASS -> TacticSpec(
                kind, around(-150f, 40f, 150f, -40f),
                style = TacticStyle(color = Colors.WHITE, widthPermille = 10),
                motion = draw,
            )
            ARROW_CURVE -> TacticSpec(
                kind, around(-170f, 60f, 170f, -60f),
                style = TacticStyle(color = BLUE, widthPermille = 14, glowPercent = 45),
                motion = draw,
                bendPercent = -30,
            )
            ARROW_RUN -> TacticSpec(
                kind, around(-150f, 40f, 150f, -40f),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 9, dashed = true),
                motion = draw.copy(loop = TacticLoop.FLOW),
            )
            ARROW_PRESS -> TacticSpec(
                kind, around(-120f, 0f, 120f, 0f),
                style = TacticStyle(color = Colors.RED, widthPermille = 14, glowPercent = 45),
                motion = draw.copy(loop = TacticLoop.FLOW),
                head = ArrowHead.BAR,
            )
            ARROW_ATTACK -> TacticSpec(
                kind, around(-200f, 70f, 200f, -70f),
                style = TacticStyle(
                    color = Colors.RED, color2 = Colors.YELLOW, gradient = true, widthPermille = 26, glowPercent = 40,
                ),
                motion = draw.copy(enterUs = 900_000),
                bendPercent = -22,
                taper = true,
            )
            ARROW_BOTH -> TacticSpec(
                kind, around(-140f, 0f, 140f, 0f),
                style = TacticStyle(color = Colors.WHITE, widthPermille = 8),
                motion = draw,
                tail = ArrowHead.TRIANGLE,
            )
            ARROW_TWIN -> TacticSpec(
                kind, around(-150f, 40f, 150f, -40f),
                style = TacticStyle(color = Colors.GREEN, widthPermille = 12),
                motion = draw,
                twin = true,
            )
            LINE_LINK -> TacticSpec(
                kind, around(-130f, 20f, 130f, -20f),
                style = TacticStyle(color = Colors.WHITE, widthPermille = 6, glowPercent = 60),
                motion = draw,
            )
            LINE_UNIT -> TacticSpec(
                kind, around(-60f, -220f, -20f, -75f, 10f, 75f, 50f, 220f),
                style = TacticStyle(color = CYAN, widthPermille = 6, glowPercent = 55),
                motion = draw.copy(enterUs = 900_000),
            )
            LINE_OFFSIDE -> TacticSpec(
                kind, around(-60f, -420f, 60f, 420f),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 5, glowPercent = 45),
                motion = draw,
                dots = false,
            )
            LINE_PRESS -> TacticSpec(
                kind, around(-50f, -200f, 60f, 0f, -50f, 200f),
                style = TacticStyle(color = Colors.RED, widthPermille = 8, dashed = true),
                motion = draw.copy(loop = TacticLoop.FLOW),
                smooth = true,
                dots = false,
            )
            ZONE_RECT -> TacticSpec(
                kind, around(-160f, -100f, 160f, 100f),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 5, fillPercent = 28, glowPercent = 0),
                motion = draw,
            )
            ZONE_OVAL -> TacticSpec(
                kind, around(-180f, -80f, 180f, 80f),
                style = TacticStyle(color = CYAN, widthPermille = 5, fillPercent = 28, dashed = true, glowPercent = 0),
                motion = draw,
                zone = ZoneForm.ELLIPSE,
            )
            ZONE_FREE -> TacticSpec(
                kind, around(-130f, -100f, 140f, -70f, 180f, 110f, -170f, 90f),
                style = TacticStyle(color = Colors.RED, widthPermille = 5, fillPercent = 28, glowPercent = 0),
                motion = draw,
                zone = ZoneForm.POLYGON,
            )
            LABEL -> TacticSpec(
                kind, around(0f, 0f),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 6, glowPercent = 0),
                motion = TacticMotion(enter = TacticEnter.SCALE),
            )
        }
    }

    companion object {
        const val BLUE = 0xFF2F6BFF.toInt()
        const val CYAN = 0xFF27D3F5.toInt()
    }
}
