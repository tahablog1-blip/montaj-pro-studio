package com.montajpro.core.graphics

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Small drawn pictures for what happened, so that no event depends on an image file. */

private fun pentagon(cx: Float, cy: Float, radius: Float, turn: Float): FloatArray {
    val points = FloatArray(10)
    for (i in 0 until 5) {
        val angle = turn + i * (2 * PI / 5).toFloat()
        points[i * 2] = cx + cos(angle) * radius
        points[i * 2 + 1] = cy + sin(angle) * radius
    }
    return points
}

internal fun Painter.ball(cx: Float, cy: Float, radius: Float, turn: Float = 0f) {
    oval(cx, cy, radius, color = Colors.WHITE, shadow = softShadow())
    group(rotate = turn, pivotX = cx, pivotY = cy, clip = Shape.Oval(Box.centred(cx, cy, radius * 2))) {
        val top = -(PI / 2).toFloat()
        poly(Colors.INK, *pentagon(cx, cy, radius * 0.36f, top))
        for (i in 0 until 5) {
            val angle = top + i * (2 * PI / 5).toFloat()
            val x = cx + cos(angle) * radius * 0.95f
            val y = cy + sin(angle) * radius * 0.95f
            poly(Colors.INK, *pentagon(x, y, radius * 0.27f, angle + PI.toFloat()))
            val a = cx + cos(angle) * radius * 0.34f
            val b = cy + sin(angle) * radius * 0.34f
            val half = radius * 0.025f
            poly(
                Colors.INK,
                a - sin(angle) * half, b + cos(angle) * half, x - sin(angle) * half, y + cos(angle) * half,
                x + sin(angle) * half, y - cos(angle) * half, a + sin(angle) * half, b - cos(angle) * half,
            )
        }
    }
    ring(cx, cy, radius, Colors.INK, radius * 0.045f)
}

internal fun Painter.card(cx: Float, cy: Float, height: Float, color: Int, turn: Float = 8f) {
    group(rotate = turn, pivotX = cx, pivotY = cy) {
        val box = Box.centred(cx, cy, height * 0.68f, height)
        shape(Shape.Rect(box, height * 0.08f), down(box, Colors.lighten(color, 0.2f), color), shadow = softShadow())
        shape(
            Shape.Poly(listOf(box.x + box.w * 0.55f, box.y + 6f, box.x + box.w * 0.8f, box.y + 6f, box.x + box.w * 0.35f, box.bottom - 6f, box.x + box.w * 0.1f, box.bottom - 6f)),
            Fill.Solid(0x24FFFFFF),
        )
    }
}

/** An arrow pointing up or down, [size] tall. */
internal fun Painter.arrow(cx: Float, cy: Float, size: Float, up: Boolean, color: Int) {
    val way = if (up) -1f else 1f
    val tip = cy + way * size / 2
    val neck = cy
    val tail = cy - way * size / 2
    poly(
        color,
        cx, tip, cx + size * 0.45f, neck, cx + size * 0.18f, neck, cx + size * 0.18f, tail,
        cx - size * 0.18f, tail, cx - size * 0.18f, neck, cx - size * 0.45f, neck,
        shadow = softShadow(0.5f),
    )
}

private fun Painter.screen(cx: Float, cy: Float, size: Float, color: Int) {
    val box = Box.centred(cx, cy - size * 0.06f, size, size * 0.66f)
    shape(Shape.Rect(box, size * 0.08f), Fill.Solid(Colors.INK), Stroke(color, size * 0.07f), softShadow())
    rect(Box(cx - size * 0.05f, box.bottom, size * 0.1f, size * 0.14f), color)
    rect(Box(cx - size * 0.24f, box.bottom + size * 0.12f, size * 0.48f, size * 0.07f), color, size * 0.03f)
    text("VAR", cx, box.cy, size * 0.27f, Colors.WHITE, maxWidth = size * 0.85f)
}

private fun Painter.whistle(cx: Float, cy: Float, size: Float, color: Int) {
    rect(Box(cx - size * 0.02f, cy - size * 0.24f, size * 0.52f, size * 0.22f), color, size * 0.05f)
    oval(cx - size * 0.1f, cy + size * 0.05f, size * 0.31f, color = color, shadow = softShadow(0.5f))
    oval(cx - size * 0.1f, cy + size * 0.05f, size * 0.12f, color = Colors.INK)
    // Three short strokes of sound.
    for (i in -1..1) {
        group(rotate = i * 32f, pivotX = cx - size * 0.1f, pivotY = cy + size * 0.05f) {
            rect(Box(cx - size * 0.125f, cy - size * 0.49f, size * 0.05f, size * 0.14f), color, size * 0.025f)
        }
    }
}

private fun Painter.flag(cx: Float, cy: Float, size: Float) {
    val pole = cx - size * 0.3f
    rect(Box(pole - size * 0.03f, cy - size * 0.46f, size * 0.06f, size * 0.94f), 0xFFE8EAF0.toInt(), size * 0.03f)
    val wave = sin(time * 7f) * size * 0.04f
    val top = cy - size * 0.44f
    val cell = size * 0.2f
    for (row in 0 until 2) {
        for (column in 0 until 3) {
            val x = pole + column * cell
            val a = wave * column / 2f
            val b = wave * (column + 1) / 2f
            val color = if ((row + column) % 2 == 0) Colors.YELLOW else Colors.RED
            poly(
                color,
                x, top + row * cell + a, x + cell, top + row * cell + b,
                x + cell, top + (row + 1) * cell + b, x, top + (row + 1) * cell + a,
            )
        }
    }
}

private fun Painter.goalFrame(cx: Float, cy: Float, size: Float) {
    val box = Box.centred(cx, cy - size * 0.1f, size, size * 0.6f)
    var x = box.x + size * 0.16f
    while (x < box.right - 4f) {
        rect(Box(x, box.y, size * 0.012f, box.h), 0x66FFFFFF)
        x += size * 0.16f
    }
    var y = box.y + size * 0.15f
    while (y < box.bottom - 4f) {
        rect(Box(box.x, y, box.w, size * 0.012f), 0x66FFFFFF)
        y += size * 0.15f
    }
    rect(Box(box.x, box.y, box.w, size * 0.07f), Colors.WHITE)
    rect(Box(box.x, box.y, size * 0.07f, box.h), Colors.WHITE)
    rect(Box(box.right - size * 0.07f, box.y, size * 0.07f, box.h), Colors.WHITE)
    ball(cx, cy + size * 0.33f, size * 0.15f)
}

private fun Painter.firstAid(cx: Float, cy: Float, size: Float) {
    // A white cross on green: the red cross on white is a protected emblem.
    shape(Shape.Rect(Box.centred(cx, cy, size * 0.9f), size * 0.18f), Fill.Solid(0xFF12924A.toInt()), shadow = softShadow())
    rect(Box.centred(cx, cy, size * 0.2f, size * 0.6f), Colors.WHITE)
    rect(Box.centred(cx, cy, size * 0.6f, size * 0.2f), Colors.WHITE)
}

/** The colour that says what kind of event this is. */
internal fun Painter.eventColor(event: MatchEvent): Int = accent(
    when (event) {
        MatchEvent.GOAL, MatchEvent.PENALTY_GOAL -> teamColor
        MatchEvent.GREAT_GOAL -> Colors.GOLD
        MatchEvent.OWN_GOAL -> 0xFF8D5CF6.toInt()
        MatchEvent.YELLOW_CARD -> Colors.YELLOW
        MatchEvent.RED_CARD, MatchEvent.SECOND_YELLOW, MatchEvent.VAR_NO_GOAL -> Colors.RED
        MatchEvent.SUBSTITUTION, MatchEvent.VAR_GOAL, MatchEvent.SECOND_HALF -> Colors.GREEN
        MatchEvent.INJURY -> 0xFF12924A.toInt()
        MatchEvent.PENALTY, MatchEvent.OFFSIDE -> 0xFFFF8A00.toInt()
        MatchEvent.HALF_TIME, MatchEvent.FULL_TIME -> Colors.GOLD
        MatchEvent.ADDED_TIME -> 0xFF00B4D8.toInt()
    },
)

/** The picture of an event inside a square of [size] around a point. */
internal fun Painter.eventIcon(event: MatchEvent, cx: Float, cy: Float, size: Float) {
    val turn = time * 90f * (1f - ramp(time, 0f, 2.2f) * 0.8f)
    when (event) {
        MatchEvent.GOAL, MatchEvent.PENALTY_GOAL -> ball(cx, cy, size * 0.45f, turn)
        MatchEvent.GREAT_GOAL -> {
            val rays = time * 24f
            group(rotate = rays, pivotX = cx, pivotY = cy) {
                for (i in 0 until 10) {
                    val angle = i * (2 * PI / 10).toFloat()
                    poly(
                        Colors.alpha(Colors.GOLD, 0.8f),
                        cx + cos(angle - 0.09f) * size * 0.4f, cy + sin(angle - 0.09f) * size * 0.4f,
                        cx + cos(angle) * size * 0.62f, cy + sin(angle) * size * 0.62f,
                        cx + cos(angle + 0.09f) * size * 0.4f, cy + sin(angle + 0.09f) * size * 0.4f,
                    )
                }
            }
            ball(cx, cy, size * 0.37f, turn)
        }
        MatchEvent.OWN_GOAL -> {
            ball(cx, cy, size * 0.36f, -turn)
            arc(cx, cy, size * 0.47f, 130f, 250f, Colors.RED, size * 0.08f)
            poly(Colors.RED, cx + size * 0.46f, cy + size * 0.17f, cx + size * 0.55f, cy - size * 0.02f, cx + size * 0.35f, cy)
        }
        MatchEvent.YELLOW_CARD -> card(cx, cy, size * 0.9f, Colors.YELLOW)
        MatchEvent.RED_CARD -> card(cx, cy, size * 0.9f, Colors.RED)
        MatchEvent.SECOND_YELLOW -> {
            card(cx - size * 0.14f, cy, size * 0.82f, Colors.YELLOW, -9f)
            val slide = (1f - easeOut(ramp(time, 0.45f, 0.95f))) * size * 0.5f
            card(cx + size * 0.16f + slide, cy + size * 0.04f, size * 0.82f, Colors.RED, 11f)
        }
        MatchEvent.SUBSTITUTION -> {
            val bob = sin(time * 5f) * size * 0.04f
            arrow(cx - size * 0.22f, cy - bob, size * 0.82f, true, Colors.GREEN)
            arrow(cx + size * 0.22f, cy + bob, size * 0.82f, false, Colors.RED)
        }
        MatchEvent.INJURY -> firstAid(cx, cy, size)
        MatchEvent.PENALTY -> goalFrame(cx, cy, size)
        MatchEvent.VAR_NO_GOAL, MatchEvent.VAR_GOAL -> {
            val good = event == MatchEvent.VAR_GOAL
            screen(cx, cy, size, if (good) Colors.GREEN else Colors.RED)
            val x = cx + size * 0.36f
            val y = cy + size * 0.3f
            val r = size * 0.18f
            oval(x, y, r, color = if (good) Colors.GREEN else Colors.RED, stroke = Stroke(Colors.WHITE, size * 0.025f))
            if (good) {
                group(rotate = -45f, pivotX = x, pivotY = y) {
                    rect(Box(x - r * 0.5f, y - r * 0.05f, r * 0.22f, r * 0.5f), Colors.WHITE)
                    rect(Box(x - r * 0.5f, y + r * 0.25f, r * 1.05f, r * 0.2f), Colors.WHITE)
                }
            } else {
                group(rotate = 45f, pivotX = x, pivotY = y) {
                    rect(Box.centred(x, y, r * 1.1f, r * 0.22f), Colors.WHITE)
                    rect(Box.centred(x, y, r * 0.22f, r * 1.1f), Colors.WHITE)
                }
            }
        }
        MatchEvent.OFFSIDE -> flag(cx, cy, size)
        MatchEvent.HALF_TIME, MatchEvent.FULL_TIME, MatchEvent.SECOND_HALF ->
            whistle(cx, cy, size, eventColor(event))
        MatchEvent.ADDED_TIME -> {
            val box = Box.centred(cx, cy, size * 0.95f, size * 0.7f)
            shape(Shape.Rect(box, size * 0.1f), Fill.Solid(Colors.INK), Stroke(eventColor(event), size * 0.05f), softShadow())
            text(ltr("+${said(TextField.VALUE, "5")}"), cx, cy, size * 0.45f, Colors.WHITE, maxWidth = size * 0.8f)
        }
    }
}
