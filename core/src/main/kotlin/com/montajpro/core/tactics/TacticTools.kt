package com.montajpro.core.tactics

import com.montajpro.core.graphics.Colors

enum class TacticGroup { PLAYERS, ARROWS, PASSING, DEFENCE, ATTACK, LINES, ZONES, TEXT, EXPLAIN, MARKS, MEASURE, DRAW }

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
    RING_DOUBLE(TacticGroup.PLAYERS, TacticKind.CIRCLE),
    RING_SPIN(TacticGroup.PLAYERS, TacticKind.CIRCLE),
    RING_DISC(TacticGroup.PLAYERS, TacticKind.CIRCLE),
    VISION_CONE(TacticGroup.PLAYERS, TacticKind.CONE),
    PRESS_CONE(TacticGroup.PLAYERS, TacticKind.CONE),
    ARROW_DRIBBLE(TacticGroup.ARROWS, TacticKind.ARROW),
    ARROW_ZIGZAG(TacticGroup.ARROWS, TacticKind.ARROW),
    ARROW_SHOT(TacticGroup.ARROWS, TacticKind.ARROW),
    ARROW_CROSS(TacticGroup.ARROWS, TacticKind.ARROW),
    LINE_DEFENCE(TacticGroup.LINES, TacticKind.LINE),
    LINE_CHAIN(TacticGroup.LINES, TacticKind.LINE),
    ZONE_TRIANGLE(TacticGroup.ZONES, TacticKind.ZONE),
    ZONE_DANGER(TacticGroup.ZONES, TacticKind.ZONE),
    ZONE_SPACE(TacticGroup.ZONES, TacticKind.ZONE),
    GRID_LANES(TacticGroup.ZONES, TacticKind.GRID),
    GRID_THIRDS(TacticGroup.ZONES, TacticKind.GRID),
    GRID_BOXES(TacticGroup.ZONES, TacticKind.GRID),
    TITLE_BANNER(TacticGroup.TEXT, TacticKind.LABEL),
    TEXT_PLAIN(TacticGroup.TEXT, TacticKind.LABEL),
    TEXT_BUBBLE(TacticGroup.TEXT, TacticKind.LABEL),
    TEXT_OUTLINE(TacticGroup.TEXT, TacticKind.LABEL),
    CALLOUT(TacticGroup.TEXT, TacticKind.CALLOUT),
    MARK_CROSS(TacticGroup.MARKS, TacticKind.MARKER),
    MARK_CHECK(TacticGroup.MARKS, TacticKind.MARKER),
    MARK_QUESTION(TacticGroup.MARKS, TacticKind.MARKER),
    MARK_EXCLAIM(TacticGroup.MARKS, TacticKind.MARKER),
    MARK_STAR(TacticGroup.MARKS, TacticKind.MARKER),
    MARK_BALL(TacticGroup.MARKS, TacticKind.MARKER),
    MARK_STEP(TacticGroup.MARKS, TacticKind.MARKER),
    MARK_WARNING(TacticGroup.MARKS, TacticKind.MARKER),
    MEASURE_DISTANCE(TacticGroup.MEASURE, TacticKind.MEASURE),
    MEASURE_GAP(TacticGroup.MEASURE, TacticKind.MEASURE),
    MEASURE_ANGLE(TacticGroup.MEASURE, TacticKind.ANGLE),
    PEN(TacticGroup.DRAW, TacticKind.FREEHAND),
    PEN_ARROW(TacticGroup.DRAW, TacticKind.FREEHAND),
    PEN_MARKER(TacticGroup.DRAW, TacticKind.FREEHAND),

    /** A player of a board: a disc in the team's colour with his number, and his name under it. */
    PLAYER_TOKEN(TacticGroup.PLAYERS, TacticKind.MARKER),

    PASS_SHORT(TacticGroup.PASSING, TacticKind.ARROW),
    PASS_LONG(TacticGroup.PASSING, TacticKind.ARROW),
    PASS_THROUGH(TacticGroup.PASSING, TacticKind.ARROW),
    PASS_LOW_CROSS(TacticGroup.PASSING, TacticKind.ARROW),
    PASS_ASSIST(TacticGroup.PASSING, TacticKind.ARROW),
    PASS_CHAIN(TacticGroup.PASSING, TacticKind.LINE),
    PASS_ONE_TWO(TacticGroup.PASSING, TacticKind.LINE),

    DEF_TRAP(TacticGroup.DEFENCE, TacticKind.LINE),
    DEF_COVER(TacticGroup.DEFENCE, TacticKind.ARROW),
    DEF_COMPACT(TacticGroup.DEFENCE, TacticKind.ZONE),
    DEF_MARK(TacticGroup.DEFENCE, TacticKind.LINE),
    DEF_BLOCK(TacticGroup.DEFENCE, TacticKind.ARROW),
    DEF_STEP_UP(TacticGroup.DEFENCE, TacticKind.ARROW),

    ATT_PENETRATE(TacticGroup.ATTACK, TacticKind.ARROW),
    ATT_OVERLAP(TacticGroup.ATTACK, TacticKind.ARROW),
    ATT_DECOY(TacticGroup.ATTACK, TacticKind.ARROW),
    ATT_OVERLOAD(TacticGroup.ATTACK, TacticKind.ZONE),
    ATT_SWAP(TacticGroup.ATTACK, TacticKind.ARROW),
    ATT_OPEN_SPACE(TacticGroup.ATTACK, TacticKind.ZONE),

    ZONE_PRESS(TacticGroup.ZONES, TacticKind.ZONE),
    ZONE_CONTROL(TacticGroup.ZONES, TacticKind.ZONE),
    ZONE_RECEIVE(TacticGroup.ZONES, TacticKind.ZONE),
    ZONE_POSITION(TacticGroup.ZONES, TacticKind.ZONE),

    MEASURE_SPEED(TacticGroup.MEASURE, TacticKind.MEASURE),
    MEASURE_REFERENCE(TacticGroup.MEASURE, TacticKind.LINE),

    EXPLAIN_STEP(TacticGroup.EXPLAIN, TacticKind.MARKER),
    EXPLAIN_NOTE(TacticGroup.EXPLAIN, TacticKind.LABEL),
    EXPLAIN_FOCUS(TacticGroup.EXPLAIN, TacticKind.ZONE),
    EXPLAIN_STAR_PLAYER(TacticGroup.EXPLAIN, TacticKind.CIRCLE),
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
        fun mark(glyph: MarkerGlyph, color: Int) = TacticSpec(
            TacticKind.MARKER, around(0f, 0f),
            style = TacticStyle(color = color, widthPermille = 8, glowPercent = 40),
            motion = TacticMotion(enter = TacticEnter.POP, enterUs = 450_000),
            glyph = glyph,
        )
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
            RING_DOUBLE -> TacticSpec(
                kind, around(0f, 0f),
                style = TacticStyle(color = Colors.WHITE, widthPermille = 6),
                motion = draw,
                ring = RingStyle.DOUBLE,
            )
            RING_SPIN -> TacticSpec(
                kind, around(0f, 0f),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 7, glowPercent = 50),
                motion = TacticMotion(enter = TacticEnter.SCALE, loop = TacticLoop.SPIN),
            )
            RING_DISC -> TacticSpec(
                kind, around(0f, 0f),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 5, fillPercent = 55, glowPercent = 30),
                motion = TacticMotion(enter = TacticEnter.POP),
            )
            VISION_CONE -> TacticSpec(
                kind, around(0f, 0f, 260f, -40f),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 5, fillPercent = 35, glowPercent = 0),
                motion = draw,
                spreadDegrees = 40,
            )
            PRESS_CONE -> TacticSpec(
                kind, around(0f, 0f, 160f, 0f),
                style = TacticStyle(color = Colors.RED, widthPermille = 6, fillPercent = 40, glowPercent = 30),
                motion = draw.copy(loop = TacticLoop.PULSE),
                spreadDegrees = 70,
            )
            ARROW_DRIBBLE -> TacticSpec(
                kind, around(-160f, 40f, 160f, -40f),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 8),
                motion = draw,
                path = ArrowPath.WAVE,
            )
            ARROW_ZIGZAG -> TacticSpec(
                kind, around(-160f, 40f, 160f, -40f),
                style = TacticStyle(color = CYAN, widthPermille = 8),
                motion = draw,
                path = ArrowPath.ZIGZAG,
            )
            ARROW_SHOT -> TacticSpec(
                kind, around(-180f, 50f, 180f, -50f),
                style = TacticStyle(
                    color = Colors.WHITE, color2 = Colors.RED, gradient = true, widthPermille = 18, glowPercent = 60,
                ),
                motion = TacticMotion(enter = TacticEnter.DRAW, enterUs = 350_000),
                taper = true,
            )
            ARROW_CROSS -> TacticSpec(
                kind, around(-180f, 80f, 180f, -20f),
                style = TacticStyle(color = Colors.WHITE, widthPermille = 9, dashed = true),
                motion = draw,
                bendPercent = -45,
            )
            LINE_DEFENCE -> TacticSpec(
                kind, around(-30f, -300f, -10f, -100f, 10f, 100f, 30f, 300f),
                style = TacticStyle(color = Colors.RED, widthPermille = 6, glowPercent = 55),
                motion = draw.copy(enterUs = 900_000),
            )
            LINE_CHAIN -> TacticSpec(
                kind, around(-200f, 40f, -70f, -30f, 70f, 30f, 200f, -40f),
                style = TacticStyle(color = Colors.GREEN, widthPermille = 6, dashed = true),
                motion = draw.copy(loop = TacticLoop.FLOW),
            )
            ZONE_TRIANGLE -> TacticSpec(
                kind, around(0f, -140f, 140f, 100f, -140f, 100f),
                style = TacticStyle(color = Colors.GREEN, widthPermille = 6, fillPercent = 25, glowPercent = 0),
                motion = draw,
                zone = ZoneForm.POLYGON,
            )
            ZONE_DANGER -> TacticSpec(
                kind, around(-150f, -90f, 150f, 90f),
                style = TacticStyle(color = Colors.RED, widthPermille = 5, fillPercent = 35, glowPercent = 0),
                motion = TacticMotion(enter = TacticEnter.FADE, loop = TacticLoop.PULSE),
                zone = ZoneForm.ELLIPSE,
            )
            ZONE_SPACE -> TacticSpec(
                kind, around(-180f, -110f, 180f, 110f),
                style = TacticStyle(color = Colors.GREEN, widthPermille = 5, fillPercent = 22, dashed = true, glowPercent = 0),
                motion = draw.copy(loop = TacticLoop.FLOW),
            )
            GRID_LANES -> TacticSpec(
                kind, around(-420f, -260f, 420f, 260f),
                style = TacticStyle(color = Colors.WHITE, widthPermille = 4, fillPercent = 12, glowPercent = 0),
                motion = draw.copy(enterUs = 900_000),
                columns = 5,
                rows = 1,
            )
            GRID_THIRDS -> TacticSpec(
                kind, around(-420f, -260f, 420f, 260f),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 4, fillPercent = 12, glowPercent = 0),
                motion = draw.copy(enterUs = 900_000),
                columns = 3,
                rows = 1,
            )
            GRID_BOXES -> TacticSpec(
                kind, around(-360f, -240f, 360f, 240f),
                style = TacticStyle(color = CYAN, widthPermille = 4, fillPercent = 14, glowPercent = 0),
                motion = draw.copy(enterUs = 900_000),
                columns = 5,
                rows = 3,
            )
            TITLE_BANNER -> TacticSpec(
                kind, around(0f, 0f),
                style = TacticStyle(color = Colors.RED, color2 = BLUE, gradient = true, widthPermille = 6, glowPercent = 0),
                motion = TacticMotion(enter = TacticEnter.SLIDE, enterUs = 500_000),
                look = LabelLook.BANNER,
                sizePermille = 140,
            )
            TEXT_PLAIN -> TacticSpec(
                kind, around(0f, 0f),
                style = TacticStyle(color = Colors.WHITE, widthPermille = 6, glowPercent = 40),
                motion = TacticMotion(enter = TacticEnter.TYPE, enterUs = 900_000),
                look = LabelLook.PLAIN,
            )
            TEXT_BUBBLE -> TacticSpec(
                kind, around(0f, 0f),
                style = TacticStyle(color = Colors.WHITE, widthPermille = 6, glowPercent = 0),
                motion = TacticMotion(enter = TacticEnter.POP),
                look = LabelLook.BUBBLE,
            )
            TEXT_OUTLINE -> TacticSpec(
                kind, around(0f, 0f),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 6, glowPercent = 0),
                motion = TacticMotion(enter = TacticEnter.SCALE),
                look = LabelLook.OUTLINE,
                textPercent = 140,
            )
            CALLOUT -> TacticSpec(
                kind, around(-140f, 80f, 120f, -120f),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 6, glowPercent = 20),
                motion = draw,
            )
            MARK_CROSS -> mark(MarkerGlyph.CROSS, Colors.RED)
            MARK_CHECK -> mark(MarkerGlyph.CHECK, Colors.GREEN)
            MARK_QUESTION -> mark(MarkerGlyph.QUESTION, Colors.YELLOW)
            MARK_EXCLAIM -> mark(MarkerGlyph.EXCLAIM, Colors.RED)
            MARK_STAR -> mark(MarkerGlyph.STAR, Colors.YELLOW)
            MARK_BALL -> mark(MarkerGlyph.BALL, Colors.WHITE)
            MARK_STEP -> mark(MarkerGlyph.STEP, BLUE).copy(number = "1")
            MARK_WARNING -> mark(MarkerGlyph.WARNING, Colors.YELLOW)
            MEASURE_DISTANCE -> TacticSpec(
                kind, around(-160f, 0f, 160f, 0f),
                style = TacticStyle(color = Colors.WHITE, widthPermille = 5, glowPercent = 30),
                motion = draw,
                text = "#",
            )
            MEASURE_GAP -> TacticSpec(
                kind, around(0f, -120f, 0f, 120f),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 5, dashed = true, glowPercent = 30),
                motion = draw,
                text = "#",
            )
            MEASURE_ANGLE -> TacticSpec(
                kind, around(-160f, -80f, 0f, 60f, 170f, -60f),
                style = TacticStyle(color = CYAN, widthPermille = 5, glowPercent = 30),
                motion = draw,
                text = "#°",
            )
            PEN -> TacticSpec(
                kind, around(-120f, 0f, 120f, 0f),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 7, glowPercent = 30),
                motion = draw,
                head = ArrowHead.NONE,
            )
            PEN_ARROW -> TacticSpec(
                kind, around(-120f, 0f, 120f, 0f),
                style = TacticStyle(color = Colors.WHITE, widthPermille = 8, glowPercent = 30),
                motion = draw,
            )
            PEN_MARKER -> TacticSpec(
                kind, around(-120f, 0f, 120f, 0f),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 26, opacityPercent = 45, glowPercent = 0),
                motion = draw,
                head = ArrowHead.NONE,
            )
            PLAYER_TOKEN -> mark(MarkerGlyph.STEP, Colors.RED).copy(number = "10", sizePermille = 78)

            PASS_SHORT -> TacticSpec(
                kind, around(-90f, 20f, 90f, -20f),
                style = TacticStyle(color = Colors.WHITE, widthPermille = 9),
                motion = draw.copy(enterUs = 450_000),
                head = ArrowHead.CHEVRON,
            )
            PASS_LONG -> TacticSpec(
                kind, around(-280f, 90f, 280f, -90f),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 9, dashed = true, glowPercent = 30),
                motion = draw.copy(enterUs = 1_000_000),
                bendPercent = -28,
            )
            PASS_THROUGH -> TacticSpec(
                kind, around(-170f, 60f, 170f, -60f),
                style = TacticStyle(
                    color = Colors.GREEN, color2 = Colors.WHITE, gradient = true, widthPermille = 14, glowPercent = 50,
                ),
                motion = draw,
                taper = true,
            )
            PASS_LOW_CROSS -> TacticSpec(
                kind, around(-160f, 120f, 150f, 10f),
                style = TacticStyle(color = CYAN, widthPermille = 9),
                motion = draw,
                bendPercent = -15,
            )
            PASS_ASSIST -> TacticSpec(
                kind, around(-150f, 50f, 150f, -50f),
                style = TacticStyle(color = Colors.GOLD, widthPermille = 12, glowPercent = 70),
                motion = draw.copy(loop = TacticLoop.GLOW),
            )
            PASS_CHAIN -> TacticSpec(
                kind, around(-240f, 60f, -90f, -50f, 60f, 40f, 220f, -60f),
                style = TacticStyle(color = Colors.WHITE, widthPermille = 7, glowPercent = 30),
                motion = draw.copy(enterUs = 1_400_000),
                lineHead = true,
            )
            PASS_ONE_TWO -> TacticSpec(
                kind, around(-180f, 60f, 0f, -80f, 180f, 60f),
                style = TacticStyle(color = CYAN, widthPermille = 7, glowPercent = 30),
                motion = draw.copy(enterUs = 1_000_000),
                lineHead = true,
            )

            DEF_TRAP -> TacticSpec(
                kind, around(-20f, -300f, -10f, -100f, 10f, 100f, 20f, 300f),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 6, dashed = true, glowPercent = 50),
                motion = draw.copy(loop = TacticLoop.BLINK),
            )
            DEF_COVER -> TacticSpec(
                kind, around(-120f, -60f, 120f, 60f),
                style = TacticStyle(color = BLUE, widthPermille = 8, dashed = true, glowPercent = 30),
                motion = draw,
                bendPercent = 35,
                head = ArrowHead.CHEVRON,
            )
            DEF_COMPACT -> TacticSpec(
                kind, around(-220f, -150f, 220f, 150f),
                style = TacticStyle(color = BLUE, widthPermille = 5, fillPercent = 22, dashed = true, glowPercent = 0),
                motion = TacticMotion(enter = TacticEnter.SCALE, loop = TacticLoop.PULSE),
                zone = ZoneForm.ELLIPSE,
            )
            DEF_MARK -> TacticSpec(
                kind, around(-80f, 20f, 80f, -20f),
                style = TacticStyle(color = Colors.RED, widthPermille = 5, dashed = true, glowPercent = 40),
                motion = draw.copy(loop = TacticLoop.FLOW),
            )
            DEF_BLOCK -> TacticSpec(
                kind, around(-90f, 0f, 90f, 0f),
                style = TacticStyle(color = ORANGE, widthPermille = 12, glowPercent = 40),
                motion = draw,
                head = ArrowHead.BAR,
                tail = ArrowHead.DOT,
            )
            DEF_STEP_UP -> TacticSpec(
                kind, around(-120f, 0f, 120f, 0f),
                style = TacticStyle(color = Colors.RED, widthPermille = 10, glowPercent = 40),
                motion = draw,
                twin = true,
            )

            ATT_PENETRATE -> TacticSpec(
                kind, around(-210f, 0f, 210f, 0f),
                style = TacticStyle(
                    color = ORANGE, color2 = Colors.RED, gradient = true, widthPermille = 22, glowPercent = 45,
                ),
                motion = draw.copy(enterUs = 800_000),
                taper = true,
            )
            ATT_OVERLAP -> TacticSpec(
                kind, around(-170f, 40f, 170f, 40f),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 9, dashed = true),
                motion = draw.copy(loop = TacticLoop.FLOW),
                bendPercent = -55,
            )
            ATT_DECOY -> TacticSpec(
                kind, around(-150f, 30f, 150f, -30f),
                style = TacticStyle(color = GREY, widthPermille = 8, dashed = true),
                motion = draw,
                path = ArrowPath.ZIGZAG,
            )
            ATT_OVERLOAD -> TacticSpec(
                kind, around(-170f, -110f, 170f, 110f),
                style = TacticStyle(color = Colors.GREEN, widthPermille = 5, fillPercent = 25, glowPercent = 0),
                motion = draw,
                text = "+1",
            )
            ATT_SWAP -> TacticSpec(
                kind, around(-130f, 0f, 130f, 0f),
                style = TacticStyle(color = CYAN, widthPermille = 9),
                motion = draw,
                bendPercent = 30,
                tail = ArrowHead.TRIANGLE,
            )
            ATT_OPEN_SPACE -> TacticSpec(
                kind, around(-190f, -110f, 190f, 110f),
                style = TacticStyle(color = Colors.GREEN, widthPermille = 5, fillPercent = 18, dashed = true, glowPercent = 0),
                motion = draw.copy(loop = TacticLoop.FLOW),
                zone = ZoneForm.ELLIPSE,
            )

            ZONE_PRESS -> TacticSpec(
                kind, around(-170f, -110f, 170f, 110f),
                style = TacticStyle(color = Colors.RED, widthPermille = 5, fillPercent = 30, glowPercent = 0),
                motion = TacticMotion(enter = TacticEnter.FADE, loop = TacticLoop.PULSE),
                zone = ZoneForm.ELLIPSE,
            )
            ZONE_CONTROL -> TacticSpec(
                kind, around(-220f, -140f, 220f, 140f),
                style = TacticStyle(color = BLUE, widthPermille = 5, fillPercent = 25, glowPercent = 0),
                motion = draw,
            )
            ZONE_RECEIVE -> TacticSpec(
                kind, around(-90f, -60f, 90f, 60f),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 5, fillPercent = 30, dashed = true, glowPercent = 0),
                motion = TacticMotion(enter = TacticEnter.SCALE, loop = TacticLoop.PULSE),
                zone = ZoneForm.ELLIPSE,
            )
            ZONE_POSITION -> TacticSpec(
                kind, around(-120f, -90f, 120f, 90f),
                style = TacticStyle(color = Colors.WHITE, widthPermille = 4, fillPercent = 10, dashed = true, glowPercent = 0),
                motion = draw,
            )

            MEASURE_SPEED -> TacticSpec(
                kind, around(-160f, 0f, 160f, 0f),
                style = TacticStyle(color = Colors.GREEN, widthPermille = 5, glowPercent = 30),
                motion = draw,
                text = "~ km/h",
                spanTenths = 30,
            )
            MEASURE_REFERENCE -> TacticSpec(
                kind, around(-420f, 0f, 420f, 0f),
                style = TacticStyle(color = Colors.WHITE, widthPermille = 3, dashed = true, opacityPercent = 70, glowPercent = 0),
                motion = draw,
                dots = false,
            )

            EXPLAIN_STEP -> mark(MarkerGlyph.STEP, Colors.GOLD).copy(number = "1", sizePermille = 70)
            EXPLAIN_NOTE -> TacticSpec(
                kind, around(0f, 0f),
                style = TacticStyle(color = Colors.WHITE, widthPermille = 6, glowPercent = 0),
                motion = TacticMotion(enter = TacticEnter.TYPE, enterUs = 700_000),
                look = LabelLook.BOX,
            )
            EXPLAIN_FOCUS -> TacticSpec(
                kind, around(-150f, -100f, 150f, 100f),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 7, glowPercent = 40),
                motion = TacticMotion(enter = TacticEnter.SCALE),
                zone = ZoneForm.FRAME,
            )
            EXPLAIN_STAR_PLAYER -> TacticSpec(
                kind, around(0f, 0f),
                style = TacticStyle(color = Colors.GOLD, widthPermille = 8, glowPercent = 80),
                motion = TacticMotion(enter = TacticEnter.SCALE, loop = TacticLoop.GLOW),
                ring = RingStyle.DOUBLE,
            )
        }
    }


    companion object {
        const val BLUE = 0xFF2F6BFF.toInt()
        const val CYAN = 0xFF27D3F5.toInt()
        const val ORANGE = 0xFFFF8C1A.toInt()
        const val GREY = 0xFFB8BDC7.toInt()
    }
}
