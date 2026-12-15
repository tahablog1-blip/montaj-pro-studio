package com.montajpro.core.tactics

import com.montajpro.core.graphics.Colors

/**
 * Ready-made pictures of common moments, made of several elements at once. Each element is an
 * ordinary one afterwards, so everything can be moved, recoloured or removed.
 */
enum class TacticTemplate {
    BACK_FOUR,
    PASSING_TRIANGLE,
    HIGH_PRESS,
    OVERLOAD,
    OFFSIDE_TRAP,
    SPACE_BEHIND,
    COUNTER_ATTACK,
    WALL_PASS,
    MARKING,
    SWITCH_PLAY,
    ;

    /**
     * The elements of this template around [x], [y] (parts of the frame), each with the delay
     * after which it arrives, so that the picture builds up step by step.
     */
    fun create(x: Float, y: Float, width: Int, height: Int): List<TacticSpec> {
        val (w, h) = TacticEngine.designSize(width, height)
        fun at(dx: Float, dy: Float) = Pair(x + dx / w, y + dy / h)
        fun tool(t: TacticTool, dx: Float, dy: Float) = t.create(at(dx, dy).first, at(dx, dy).second, width, height)
        fun points(vararg offsets: Float): List<Float> = List(offsets.size) { i ->
            TacticRanges.coordinate(if (i % 2 == 0) x + offsets[i] / w else y + offsets[i] / h)
        }
        fun TacticSpec.after(ms: Long) = copy(motion = motion.copy(delayUs = ms * 1000))
        fun ring(dx: Float, dy: Float, colour: Int, delay: Long = 0) =
            tool(TacticTool.PLAYER_RING, dx, dy).copy(style = TacticStyle(color = colour, widthPermille = 7)).after(delay)
        val red = Colors.RED
        val yellow = Colors.YELLOW
        val white = Colors.WHITE
        val green = Colors.GREEN
        return when (this) {
            BACK_FOUR -> listOf(
                ring(-60f, -300f, red), ring(-25f, -100f, red), ring(-10f, 100f, red), ring(-50f, 300f, red),
                tool(TacticTool.LINE_DEFENCE, 0f, 0f).copy(points = points(-60f, -300f, -25f, -100f, -10f, 100f, -50f, 300f))
                    .after(500),
                tool(TacticTool.MEASURE_GAP, 0f, 0f).copy(points = points(-25f, -100f, -10f, 100f)).after(1000),
            )
            PASSING_TRIANGLE -> listOf(
                ring(-180f, 100f, yellow), ring(0f, -140f, yellow, 150), ring(180f, 100f, yellow, 300),
                tool(TacticTool.ZONE_TRIANGLE, 0f, 0f).copy(points = points(-180f, 100f, 0f, -140f, 180f, 100f))
                    .copy(style = TacticStyle(color = yellow, widthPermille = 5, fillPercent = 18, glowPercent = 0)).after(500),
                tool(TacticTool.ARROW_PASS, 0f, 0f).copy(points = points(-160f, 85f, -20f, -120f)).after(900),
                tool(TacticTool.ARROW_PASS, 0f, 0f).copy(points = points(20f, -120f, 160f, 85f)).after(1300),
            )
            HIGH_PRESS -> listOf(
                ring(0f, 0f, white),
                ring(-220f, -120f, red, 200), ring(-220f, 140f, red, 300), ring(200f, -10f, red, 400),
                tool(TacticTool.ARROW_PRESS, 0f, 0f).copy(points = points(-200f, -110f, -60f, -30f)).after(700),
                tool(TacticTool.ARROW_PRESS, 0f, 0f).copy(points = points(-200f, 130f, -60f, 35f)).after(800),
                tool(TacticTool.ARROW_PRESS, 0f, 0f).copy(points = points(180f, -10f, 70f, 0f)).after(900),
                tool(TacticTool.ZONE_DANGER, 0f, 0f).copy(points = points(-110f, -80f, 110f, 80f)).after(1300),
            )
            OVERLOAD -> listOf(
                ring(-120f, -60f, yellow), ring(-120f, 90f, yellow, 100), ring(60f, 10f, red, 200),
                tool(TacticTool.MARK_STEP, -120f, -150f).copy(number = "2").after(600),
                tool(TacticTool.MARK_STEP, 60f, -80f).copy(number = "1", style = TacticStyle(color = red, widthPermille = 8)).after(700),
                tool(TacticTool.ARROW_RUN, 0f, 0f).copy(points = points(-110f, 90f, 160f, 150f)).after(1100),
                tool(TacticTool.ARROW_PASS, 0f, 0f).copy(points = points(-110f, -60f, 150f, 140f)).after(1600),
            )
            OFFSIDE_TRAP -> listOf(
                ring(-40f, -220f, red), ring(-30f, -70f, red), ring(-25f, 80f, red), ring(-35f, 230f, red),
                ring(30f, 0f, yellow, 200),
                tool(TacticTool.LINE_OFFSIDE, 0f, 0f).copy(points = points(-28f, -420f, -28f, 420f)).after(600),
                tool(TacticTool.ARROW_PRESS, 0f, 0f).copy(points = points(-30f, -150f, 50f, -150f)).after(1000),
                tool(TacticTool.MARK_CROSS, 30f, -90f).after(1500),
            )
            SPACE_BEHIND -> listOf(
                ring(-120f, -120f, red), ring(-110f, 120f, red),
                tool(TacticTool.ZONE_SPACE, 0f, 0f).copy(points = points(-60f, -150f, 220f, 150f)).after(400),
                tool(TacticTool.ARROW_RUN, 0f, 0f).copy(points = points(-260f, 40f, 160f, 0f)).after(900),
                tool(TacticTool.TEXT_BUBBLE, 90f, -200f).after(1300),
            )
            COUNTER_ATTACK -> listOf(
                ring(-300f, 60f, green),
                tool(TacticTool.ARROW_ATTACK, 0f, 0f).copy(points = points(-280f, 50f, 260f, -60f)).after(300),
                tool(TacticTool.ARROW_RUN, 0f, 0f).copy(points = points(-260f, -160f, 200f, -220f)).after(600),
                tool(TacticTool.ARROW_RUN, 0f, 0f).copy(points = points(-260f, 230f, 220f, 170f)).after(700),
                tool(TacticTool.MARK_BALL, -300f, 0f).after(200),
            )
            WALL_PASS -> listOf(
                ring(-200f, 60f, yellow), ring(0f, -80f, yellow, 100), ring(-20f, 80f, red, 200),
                tool(TacticTool.ARROW_PASS, 0f, 0f).copy(points = points(-180f, 50f, -20f, -70f)).after(600),
                tool(TacticTool.ARROW_PASS, 0f, 0f).copy(points = points(10f, -70f, 200f, 20f)).after(1100),
                tool(TacticTool.ARROW_RUN, 0f, 0f).copy(points = points(-190f, 80f, 190f, 40f), bendPercent = 25).after(1100),
            )
            MARKING -> listOf(
                ring(-80f, 0f, yellow), ring(80f, 0f, red, 150),
                tool(TacticTool.LINE_LINK, 0f, 0f).copy(points = points(-80f, 0f, 80f, 0f)).after(400),
                tool(TacticTool.MEASURE_DISTANCE, 0f, 0f).copy(points = points(-80f, 60f, 80f, 60f)).after(800),
            )
            SWITCH_PLAY -> listOf(
                ring(-320f, 200f, yellow), ring(320f, -220f, yellow, 150),
                tool(TacticTool.ARROW_CROSS, 0f, 0f).copy(points = points(-300f, 190f, 300f, -210f), bendPercent = -25)
                    .after(500),
                tool(TacticTool.GRID_THIRDS, 0f, 0f).copy(points = points(-420f, -300f, 420f, 300f)).after(0),
            )
        }.map { it.sanitised() }
    }
}
