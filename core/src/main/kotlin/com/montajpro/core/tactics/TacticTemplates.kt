package com.montajpro.core.tactics

import com.montajpro.core.graphics.Colors
import com.montajpro.core.model.Easing

/**
 * Ready-made pictures of common moments, made of several elements at once. Each element is an
 * ordinary one afterwards, so everything can be moved, recoloured or removed.
 */
enum class TacticTemplate(
    /** Its players and ball move on their own, as a short animated play. */
    val moving: Boolean = false,
    /** How long the elements last when added. */
    val lengthUs: Long = 4_000_000L,
) {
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
    MOVING_OVERLAP(moving = true, lengthUs = 5_000_000L),
    MOVING_ONE_TWO(moving = true, lengthUs = 5_000_000L),
    MOVING_LINE_SHIFT(moving = true, lengthUs = 5_000_000L),
    MOVING_PRESS_TRAP(moving = true, lengthUs = 5_000_000L),
    MOVING_THIRD_MAN(moving = true, lengthUs = 5_500_000L),
    MOVING_COUNTER(moving = true, lengthUs = 5_500_000L),
    MOVING_CROSS(moving = true, lengthUs = 5_000_000L),
    MOVING_PRESS_LINE(moving = true, lengthUs = 5_000_000L),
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
        /** Moves a one-point element through places given as (time in ms, dx, dy) from the middle. */
        fun TacticSpec.through(vararg stops: Triple<Long, Float, Float>): TacticSpec {
            val keys = stops.map { (ms, dx, dy) -> GeometryKey(ms * 1000, points(dx, dy), Easing.EASE_IN_OUT) }
            return copy(points = keys.first().points, keys = keys)
        }
        /** Moves an element of several points: each stop is a time in ms and all its offsets. */
        fun TacticSpec.shapes(vararg stops: Pair<Long, FloatArray>): TacticSpec {
            val keys = stops.map { (ms, offsets) -> GeometryKey(ms * 1000, points(*offsets), Easing.EASE_IN_OUT) }
            return copy(points = keys.first().points, keys = keys)
        }
        fun stop(ms: Long, dx: Float, dy: Float) = Triple(ms, dx, dy)
        fun ball() = tool(TacticTool.MARK_BALL, 0f, 0f).copy(sizePermille = 60)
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
            MOVING_OVERLAP -> listOf(
                ring(0f, 0f, yellow).through(stop(0, 0f, 0f), stop(1200, 40f, -10f), stop(5000, 60f, -20f)),
                ring(-220f, 120f, yellow).through(stop(0, -220f, 120f), stop(1800, 20f, 160f), stop(3200, 260f, 120f), stop(5000, 300f, 100f)),
                ring(100f, 60f, red).through(stop(0, 100f, 60f), stop(2400, 110f, 0f), stop(5000, 130f, -10f)),
                ball().through(stop(0, 20f, 15f), stop(2600, 40f, 0f), stop(3600, 250f, 115f), stop(5000, 290f, 100f)),
                tool(TacticTool.ARROW_RUN, 0f, 0f).copy(points = points(-200f, 120f, 260f, 120f), bendPercent = 30).after(300),
            )
            MOVING_ONE_TWO -> listOf(
                ring(-200f, 60f, yellow).through(stop(0, -200f, 60f), stop(1000, -190f, 55f), stop(3000, 120f, 20f), stop(5000, 200f, 10f)),
                ring(0f, -100f, yellow).through(stop(0, 0f, -100f), stop(5000, 20f, -110f)),
                ring(-60f, 60f, red).through(stop(0, -60f, 60f), stop(2500, -80f, 40f), stop(5000, -70f, 40f)),
                ball().through(stop(0, -180f, 50f), stop(1000, -180f, 50f), stop(1800, -15f, -90f), stop(2300, -10f, -90f),
                    stop(3200, 130f, 15f), stop(5000, 210f, 10f)),
            )
            MOVING_LINE_SHIFT -> {
                val left = floatArrayOf(-60f, -300f, -25f, -100f, -10f, 100f, -50f, 300f)
                val right = floatArrayOf(-30f, -180f, 5f, 10f, 20f, 200f, -20f, 380f)
                fun corner(i: Int, ms: Long, of: FloatArray) = stop(ms, of[i * 2], of[i * 2 + 1])
                (0 until 4).map { i ->
                    ring(left[i * 2], left[i * 2 + 1], red).through(corner(i, 0, left), corner(i, 800, left), corner(i, 3200, right), corner(i, 5000, right))
                } + listOf(
                    tool(TacticTool.LINE_DEFENCE, 0f, 0f).shapes(0L to left, 800L to left, 3200L to right, 5000L to right),
                    ball().through(stop(0, 150f, -200f), stop(800, 150f, -200f), stop(2400, 160f, 250f), stop(5000, 170f, 300f)),
                )
            }
            MOVING_PRESS_TRAP -> listOf(
                ring(0f, 0f, white).through(stop(0, 0f, 0f), stop(2000, -40f, 20f), stop(5000, -60f, 30f)),
                ring(-240f, -150f, red).through(stop(0, -240f, -150f), stop(3500, -100f, -30f), stop(5000, -95f, -20f)),
                ring(-240f, 180f, red).through(stop(0, -240f, 180f), stop(3500, -100f, 80f), stop(5000, -95f, 70f)),
                ring(220f, 0f, red).through(stop(0, 220f, 0f), stop(3500, 30f, 30f), stop(5000, 20f, 30f)),
                ball().through(stop(0, 15f, 10f), stop(2000, -25f, 30f), stop(5000, -45f, 40f)),
                tool(TacticTool.ZONE_DANGER, 0f, 0f).shapes(
                    0L to floatArrayOf(-280f, -200f, 260f, 220f),
                    3500L to floatArrayOf(-140f, -70f, 60f, 110f),
                    5000L to floatArrayOf(-140f, -70f, 60f, 110f),
                ).after(400),
            )
            MOVING_THIRD_MAN -> listOf(
                ring(-260f, 120f, yellow).through(stop(0, -260f, 120f), stop(5500, -230f, 110f)),
                ring(-40f, -60f, yellow).through(stop(0, -40f, -60f), stop(5500, -20f, -70f)),
                ring(-120f, -260f, yellow).through(stop(0, -120f, -260f), stop(1500, -100f, -250f), stop(4200, 240f, -120f), stop(5500, 300f, -90f)),
                ring(40f, -150f, red).through(stop(0, 40f, -150f), stop(5500, 60f, -160f)),
                ball().through(stop(0, -240f, 110f), stop(800, -240f, 110f), stop(1700, -55f, -50f), stop(2400, -50f, -55f),
                    stop(3600, 220f, -125f), stop(5500, 290f, -95f)),
            )
            MOVING_COUNTER -> listOf(
                ring(-320f, 0f, green).through(stop(0, -320f, 0f), stop(5500, 200f, -30f)),
                ring(-300f, -200f, green).through(stop(0, -300f, -200f), stop(5500, 260f, -230f)),
                ring(-300f, 220f, green).through(stop(0, -300f, 220f), stop(5500, 280f, 180f)),
                ring(40f, -60f, red).through(stop(0, 40f, -60f), stop(5500, 230f, -60f)),
                ring(60f, 120f, red).through(stop(0, 60f, 120f), stop(5500, 240f, 90f)),
                ball().through(stop(0, -300f, 10f), stop(2500, -60f, 0f), stop(3500, 150f, -200f), stop(5500, 270f, -225f)),
            )
            MOVING_CROSS -> listOf(
                ring(-120f, -330f, yellow).through(stop(0, -120f, -330f), stop(2200, 200f, -340f), stop(5000, 230f, -330f)),
                ring(-60f, 40f, yellow).through(stop(0, -60f, 40f), stop(3000, 250f, -20f), stop(5000, 280f, -30f)),
                ring(-80f, 160f, yellow).through(stop(0, -80f, 160f), stop(3000, 230f, 110f), stop(5000, 250f, 100f)),
                ring(200f, 0f, red).through(stop(0, 200f, 0f), stop(5000, 270f, 20f)),
                ball().through(stop(0, -100f, -320f), stop(2200, 210f, -330f), stop(3300, 260f, -30f), stop(5000, 330f, -20f)),
                tool(TacticTool.ZONE_DANGER, 0f, 0f).copy(points = points(180f, -120f, 360f, 160f)).after(1800),
            )
            MOVING_PRESS_LINE -> {
                val back = floatArrayOf(-200f, -260f, -230f, -80f, -230f, 80f, -200f, 260f)
                val high = floatArrayOf(40f, -230f, 10f, -70f, 10f, 70f, 40f, 230f)
                fun corner(i: Int, ms: Long, of: FloatArray) = stop(ms, of[i * 2], of[i * 2 + 1])
                (0 until 4).map { i ->
                    ring(back[i * 2], back[i * 2 + 1], red).through(corner(i, 0, back), corner(i, 3500, high), corner(i, 5000, high))
                } + listOf(
                    tool(TacticTool.LINE_PRESS, 0f, 0f).shapes(0L to back, 3500L to high, 5000L to high),
                    ring(160f, 0f, white).through(stop(0, 160f, 0f), stop(5000, 170f, 30f)),
                    ball().through(stop(0, 180f, 10f), stop(5000, 190f, 40f)),
                )
            }
        }.map { it.sanitised() }
    }
}
