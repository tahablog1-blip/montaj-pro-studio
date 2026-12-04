package com.montajpro.core.graphics

import kotlin.math.cos
import kotlin.math.sin

/** Moving grounds drawn behind a design, covering the whole frame. */
internal fun Painter.backdrop(kind: Backdrop) {
    val all = Box(0f, 0f, w, h)
    val home = if (template.category == GraphicCategory.SCORE) homeColor else teamColor
    val away = if (template.category == GraphicCategory.SCORE) awayColor else Colors.darken(teamColor, 0.55f)
    when (kind) {
        Backdrop.NONE -> Unit
        Backdrop.DIM -> rect(all, 0x99000000.toInt())
        Backdrop.GRADIENT -> {
            val turn = sin(time * 0.6f) * w * 0.25f
            shape(
                Shape.Rect(all),
                Fill.Linear(
                    turn, 0f, w - turn, h,
                    listOf(Colors.darken(home, 0.25f), 0xF2101018.toInt(), Colors.darken(away, 0.25f)),
                ),
            )
        }
        Backdrop.STRIPES -> {
            rect(all, 0xF50D1018.toInt())
            val step = 190f
            var x = -h - step + (time * 70f) % step
            var i = 0
            while (x < w + step) {
                val color = if (i % 2 == 0) home else away
                poly(
                    Colors.alpha(color, 0.2f),
                    x + h * 0.5f, 0f, x + h * 0.5f + 70f, 0f, x + 70f, h, x, h,
                )
                x += step
                i++
            }
        }
        Backdrop.PITCH -> {
            shape(Shape.Rect(all), Fill.Linear(0f, 0f, 0f, h, listOf(0xF20B3D20.toInt(), 0xF2145A2E.toInt(), 0xF20B3D20.toInt())))
            for (i in 0 until 10 step 2) rect(Box(0f, h * i / 10f, w, h / 10f), 0x12FFFFFF)
            val white = Stroke(0x4DFFFFFF, 5f)
            val drift = sin(time * 0.5f) * 10f
            shape(Shape.Rect(Box(40f, 40f + drift, w - 80f, h - 80f)), stroke = white)
            rect(Box(40f, cy - 2.5f + drift, w - 80f, 5f), 0x4DFFFFFF)
            ring(cx, cy + drift, minOf(w, h) * 0.17f, 0x4DFFFFFF, 5f)
            shape(Shape.Rect(Box(cx - w * 0.22f, 40f + drift, w * 0.44f, h * 0.13f)), stroke = white)
            shape(Shape.Rect(Box(cx - w * 0.22f, h - 40f - h * 0.13f + drift, w * 0.44f, h * 0.13f)), stroke = white)
        }
        Backdrop.SPOTLIGHTS -> {
            shape(Shape.Rect(all), Fill.Radial(cx, cy, maxOf(w, h) * 0.75f, listOf(0xF01A2036.toInt(), 0xFA05060A.toInt())))
            listOf(0.12f to home, 0.5f to Colors.WHITE, 0.88f to away).forEachIndexed { i, (at, color) ->
                val swing = sin(time * (0.9f + i * 0.23f) + i * 2f) * w * 0.2f
                val sx = w * at
                shape(
                    Shape.Poly(listOf(sx - 14f, -20f, sx + 14f, -20f, sx + swing + w * 0.17f, h, sx + swing - w * 0.17f, h)),
                    Fill.Linear(sx, 0f, sx + swing, h, listOf(Colors.alpha(color, 0.42f), Colors.alpha(color, 0f))),
                )
                oval(sx, 4f, 26f, 14f, Colors.WHITE, shadow = Shadow(color, 60f))
            }
        }
        Backdrop.PARTICLES -> {
            shape(Shape.Rect(all), Fill.Radial(cx, cy, maxOf(w, h) * 0.7f, listOf(Colors.alpha(home, 0.7f), 0xF206070C.toInt())))
            particles(all, 90, Colors.bright(away), speed = 0.7f, size = 5f, seed = 11)
            particles(all, 40, Colors.WHITE, speed = 1.4f, size = 3f, seed = 29)
            val sweep = (time * 0.35f) % 1.6f - 0.3f
            val at = w * sweep
            shape(
                Shape.Poly(listOf(at, 0f, at + 90f, 0f, at - 160f + cos(time) * 20f, h, at - 250f, h)),
                Fill.Solid(0x14FFFFFF),
            )
        }
    }
}
