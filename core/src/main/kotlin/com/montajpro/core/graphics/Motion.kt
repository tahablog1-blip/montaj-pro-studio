package com.montajpro.core.graphics

import kotlin.math.PI
import kotlin.math.sin

/** Moves a drawn design as a whole: its arrival, what it does while shown, and its departure. */
internal object Motion {

    private const val GLITCH_STRIPS = 9
    private const val BLUR_TRAILS = 4

    fun apply(content: List<Node>, painter: Painter, hold: HoldMotion, from: FromSide): List<Node> {
        var moved = content
        moved = held(moved, painter, hold)
        if (painter.arriving < 1f) moved = passing(moved, painter, painter.enterMotion.name, painter.arriving, from, true)
        if (painter.leaving > 0f) {
            moved = passing(moved, painter, painter.exitMotion.name, 1f - painter.leaving, from, false)
        }
        return moved
    }

    private fun held(content: List<Node>, painter: Painter, hold: HoldMotion): List<Node> {
        val t = painter.time
        val px = painter.w * painter.template.anchorX
        val py = painter.h * painter.template.anchorY
        return when (hold) {
            HoldMotion.NONE -> content
            HoldMotion.FLOAT -> listOf(Group(content, dy = sin(t * 2.1f) * 9f))
            HoldMotion.PULSE -> {
                val s = 1f + 0.018f * sin(t * 4.2f)
                listOf(Group(content, scaleX = s, scaleY = s, pivotX = px, pivotY = py))
            }
            HoldMotion.SHINE -> {
                val phase = (t % 2.4f) / 1.1f
                if (phase >= 1f || painter.arriving < 1f) {
                    content
                } else {
                    val x = painter.w * (-0.3f + 1.6f * phase)
                    listOf(Group(content, sweep = Sweep(x, 170f, 0.45f, 0x80FFFFFF.toInt())))
                }
            }
            HoldMotion.FLICKER -> {
                val step = (t * 14f).toInt()
                val dim = noise(step * 31 + 5)
                listOf(Group(content, alpha = if (dim > 0.86f) 0.62f else 1f))
            }
            HoldMotion.SHAKE -> {
                val left = 1f - ramp(t, 0.05f, 1.1f)
                if (left <= 0f) {
                    content
                } else {
                    val step = (t * 30f).toInt()
                    listOf(
                        Group(
                            content,
                            dx = (noise(step) - 0.5f) * 56f * left,
                            dy = (noise(step + 500) - 0.5f) * 44f * left,
                            rotate = (noise(step + 900) - 0.5f) * 3f * left,
                            pivotX = px,
                            pivotY = py,
                        ),
                    )
                }
            }
            HoldMotion.DRIFT -> {
                val s = 1f + 0.05f * ramp(t, 0f, painter.duration)
                listOf(Group(content, scaleX = s, scaleY = s, pivotX = px, pivotY = py))
            }
        }
    }

    /**
     * [p] runs from 0 (away) to 1 (in place), whether the design is arriving or leaving. Enter and
     * exit motions share names, so one rule serves both.
     */
    private fun passing(
        content: List<Node>,
        painter: Painter,
        motion: String,
        p: Float,
        from: FromSide,
        entering: Boolean,
    ): List<Node> {
        val w = painter.w
        val h = painter.h
        val px = w * painter.template.anchorX
        val py = h * painter.template.anchorY
        val eased = easeOut(p)
        val fade = ramp(p, 0f, 0.45f)
        val (ux, uy) = when (from) {
            FromSide.BOTTOM -> 0f to 1f
            FromSide.TOP -> 0f to -1f
            FromSide.LEFT -> -1f to 0f
            FromSide.RIGHT -> 1f to 0f
        }
        fun scaled(sx: Float, sy: Float = sx, alpha: Float = fade, skew: Float = 0f) =
            listOf(Group(content, scaleX = sx, scaleY = sy, skewX = skew, pivotX = px, pivotY = py, alpha = alpha))

        return when (motion) {
            "NONE" -> content
            "FADE" -> listOf(Group(content, alpha = p))
            "SLIDE" -> {
                val distance = if (ux != 0f) w * 0.75f else 460f
                listOf(Group(content, dx = ux * distance * (1 - eased), dy = uy * distance * (1 - eased), alpha = fade))
            }
            "ZOOM_IN", "ZOOM" -> scaled(0.55f + 0.45f * eased)
            "ZOOM_OUT" -> scaled(1.7f - 0.7f * eased)
            "BOUNCE" -> scaled((0.35f + 0.65f * easeBack(p)).coerceAtLeast(0.01f), alpha = ramp(p, 0f, 0.25f))
            "FLIP" -> scaled(1f, sin(p * PI.toFloat() / 2).coerceAtLeast(0.01f), skew = (1 - eased) * 0.35f)
            // The parts move themselves; the whole only needs to be there.
            "STAGGER" -> listOf(Group(content, alpha = ramp(p, 0f, 0.15f)))
            "REVEAL" -> {
                val box = when (from) {
                    FromSide.LEFT -> Box(0f, 0f, w * eased, h)
                    FromSide.RIGHT -> Box(w * (1 - eased), 0f, w * eased, h)
                    else -> Box(px - w * eased, 0f, w * 2 * eased, h)
                }
                listOf(Group(content, clip = Shape.Rect(box)))
            }
            "CINEMATIC" -> {
                val band = h * 2 * eased
                val s = 1.16f - 0.16f * eased
                listOf(
                    Group(
                        listOf(Group(content, scaleX = s, scaleY = s, pivotX = px, pivotY = py)),
                        clip = Shape.Rect(Box(0f, py - band / 2, w, band)),
                        alpha = ramp(p, 0f, 0.7f),
                    ),
                )
            }
            "GLITCH" -> {
                val away = 1f - p
                val step = (painter.time * 24f).toInt()
                (0 until GLITCH_STRIPS).map { i ->
                    val offset = (noise(step * 13 + i) - 0.5f) * 260f * away
                    val shown = if (noise(step * 7 + i * 3) < away * 0.45f) 0.25f else 1f
                    Group(
                        content,
                        dx = offset,
                        alpha = shown * ramp(p, 0f, 0.2f),
                        clip = Shape.Rect(Box(-w, h * i / GLITCH_STRIPS, w * 3, h / GLITCH_STRIPS + 0.5f)),
                    )
                }
            }
            "FLASH" -> {
                val white = if (entering) (1f - ramp(p, 0.1f, 0.65f)) * ramp(p, 0f, 0.1f) else 0f
                val body = if (p > 0.1f) scaled(1.1f - 0.1f * ramp(p, 0.1f, 0.8f), alpha = ramp(p, 0.1f, 0.3f)) else emptyList()
                body + ShapeNode(Shape.Rect(Box(0f, 0f, w, h)), Fill.Solid(Colors.alpha(Colors.WHITE, white * 0.92f)))
            }
            "BLUR" -> {
                val away = 1f - eased
                val reach = if (ux != 0f) w * 0.6f else 380f
                val trails = (BLUR_TRAILS downTo 1).map { k ->
                    val lag = away * reach + k * 75f * away
                    Group(content, dx = ux * lag, dy = uy * lag, alpha = 0.16f * fade * ramp(away, 0f, 0.15f))
                }
                trails + Group(content, dx = ux * away * reach, dy = uy * away * reach, alpha = fade)
            }
            else -> content
        }
    }
}
