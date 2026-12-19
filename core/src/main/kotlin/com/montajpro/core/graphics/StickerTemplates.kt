package com.montajpro.core.graphics

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/*
 * Stickers: small drawings that move by themselves for as long as they are on screen, to point
 * at a player, mark a moment or add a reaction. Each sits in the middle of the picture and is
 * moved and sized like any other graphic.
 */

private const val S = 260f
private const val TAU = (PI * 2).toFloat()

private fun sticker(
    id: String,
    hold: HoldMotion = HoldMotion.NONE,
    texts: List<TextField> = emptyList(),
    enter: EnterMotion = EnterMotion.BOUNCE,
    draw: Painter.() -> Unit,
) = GraphicTemplate(
    id, GraphicCategory.STICKER, GraphicStyle.DYNAMIC, enter, ExitMotion.ZOOM, hold, FromSide.BOTTOM,
    Backdrop.NONE, 3000, 0.5f, 0.5f, emptySet(), texts, emptyList(), listOf("sticker"), draw,
)

/** The one part of a sticker, so it can be hidden, moved and resized like the parts of other designs. */
private fun Painter.body(block: Painter.() -> Unit) = part("sticker", cx, cy, block = block)

private fun Painter.pick(arabic: String, english: String) = if (rtl) arabic else english

private fun Painter.starPoints(x: Float, y: Float, outer: Float, inner: Float, tips: Int, turn: Float = -90f): FloatArray {
    val points = FloatArray(tips * 4)
    for (i in 0 until tips * 2) {
        val angle = (turn + i * 180f / tips) / 180f * PI.toFloat()
        val r = if (i % 2 == 0) outer else inner
        points[i * 2] = x + cos(angle) * r
        points[i * 2 + 1] = y + sin(angle) * r
    }
    return points
}

private fun Painter.heart(x: Float, y: Float, size: Float, color: Int) {
    val points = ArrayList<Float>()
    for (i in 0 until 48) {
        val t = i / 48f * TAU
        val hx = 16 * sin(t) * sin(t) * sin(t)
        val hy = 13 * cos(t) - 5 * cos(2 * t) - 2 * cos(3 * t) - cos(4 * t)
        points += x + hx * size / 34f
        points += y - hy * size / 34f
    }
    shape(Shape.Poly(points), Fill.Radial(x - size * 0.15f, y - size * 0.2f, size * 0.7f, listOf(Colors.lighten(color, 0.3f), color)), shadow = softShadow(0.6f))
}

private fun Painter.flame(x: Float, y: Float, size: Float, color: Int, sway: Float) {
    val points = ArrayList<Float>()
    for (i in 0 until 40) {
        val t = i / 40f * TAU
        val up = cos(t)
        val top = if (up > 0) up * size * 1.05f else up * size * 0.45f
        points += x + sin(t) * size * 0.31f + sway * ramp(up, 0f, 1f) * size * 0.25f
        points += y - top
    }
    shape(Shape.Poly(points), Fill.Linear(x, y - size, x, y + size * 0.4f, listOf(Colors.lighten(color, 0.4f), color)))
}

private fun Painter.textBurst(fallbackAr: String, fallbackEn: String, color: Int, spikes: Int = 14) {
    body {
        val turn = time * 18f
        val beat = 1f + sin(time * 6f) * 0.05f
        group(scale = beat, pivotX = cx, pivotY = cy) {
            shape(Shape.Poly(starPoints(cx, cy, S * 0.72f, S * 0.52f, spikes, turn).toList()), Fill.Solid(Colors.INK), shadow = softShadow())
            shape(Shape.Poly(starPoints(cx, cy, S * 0.64f, S * 0.46f, spikes, turn).toList()), Fill.Radial(cx, cy, S * 0.64f, listOf(Colors.lighten(color, 0.35f), color)))
            text(said(TextField.TITLE, pick(fallbackAr, fallbackEn)), cx, cy + S * 0.08f, S * 0.3f, Colors.WHITE, maxWidth = S * 0.95f, stroke = Stroke(Colors.INK, 10f, round = true))
        }
    }
}

private fun Painter.tag(fallbackAr: String, fallbackEn: String, color: Int, dot: Boolean = false) {
    body {
        val box = Box.centred(cx, cy, S * 1.25f, S * 0.42f)
        rect(box, color, radius = S * 0.08f, shadow = softShadow())
        val shine = (time * 0.6f) % 1.6f
        group(clip = Shape.Rect(box, S * 0.08f)) {
            val x = box.x - S * 0.3f + shine * box.w
            poly(0x40FFFFFF, x, box.y, x + S * 0.14f, box.y, x - S * 0.06f, box.bottom, x - S * 0.2f, box.bottom)
        }
        val left = if (dot) S * 0.12f else 0f
        if (dot) {
            val blink = if (sin(time * 6f) > 0) 1f else 0.25f
            oval(box.x + S * 0.17f, cy, S * 0.055f, color = Colors.alpha(Colors.WHITE, blink))
        }
        text(said(TextField.TITLE, pick(fallbackAr, fallbackEn)), cx + left / 2, cy + S * 0.07f, S * 0.2f, Colors.on(color), maxWidth = box.w - S * 0.15f - left)
    }
}

internal val STICKER_TEMPLATES: List<GraphicTemplate> = listOf(
    sticker("sticker.arrow_down") {
        body {
            val bob = abs(sin(time * 4f)) * S * 0.18f
            arrow(cx, cy - S * 0.1f + bob, S * 0.8f, up = false, color = accent())
        }
    },
    sticker("sticker.arrow_up") {
        body {
            val bob = abs(sin(time * 4f)) * S * 0.18f
            arrow(cx, cy + S * 0.1f - bob, S * 0.8f, up = true, color = accent(Colors.GREEN))
        }
    },
    sticker("sticker.arrow_curved") {
        body {
            val grow = ramp((time * 0.7f) % 1.2f, 0f, 0.8f)
            val sweep = 200f * easeOut(grow)
            arc(cx, cy, S * 0.4f, 160f, sweep, accent(Colors.WHITE), S * 0.07f, shadow = softShadow(0.5f))
            val end = (160f + sweep) / 180f * PI.toFloat()
            val hx = cx + cos(end) * S * 0.4f
            val hy = cy + sin(end) * S * 0.4f
            val dir = end + PI.toFloat() / 2
            val a = S * 0.13f
            poly(
                accent(Colors.WHITE),
                hx + cos(dir) * a, hy + sin(dir) * a,
                hx + cos(dir + 2.4f) * a, hy + sin(dir + 2.4f) * a,
                hx + cos(dir - 2.4f) * a, hy + sin(dir - 2.4f) * a,
            )
        }
    },
    sticker("sticker.ring_pulse", enter = EnterMotion.ZOOM_IN) {
        body {
            val color = accent(Colors.YELLOW)
            for (i in 0 until 3) {
                val p = (time * 0.8f + i / 3f) % 1f
                ring(cx, cy, S * (0.25f + p * 0.35f), Colors.alpha(color, 1f - p), S * 0.04f)
            }
            ring(cx, cy, S * 0.25f, color, S * 0.05f, shadow = glow(color, 20f))
        }
    },
    sticker("sticker.ring_dashed", enter = EnterMotion.ZOOM_IN) {
        body {
            val color = accent(Colors.WHITE)
            shape(Shape.Oval(Box.centred(cx, cy, S * 0.8f)), null, Stroke(color, S * 0.045f, S * 0.12f, S * 0.07f, time * 90f, round = true), softShadow(0.5f))
            shape(Shape.Oval(Box.centred(cx, cy, S * 0.6f)), null, Stroke(Colors.alpha(color, 0.6f), S * 0.02f, S * 0.05f, S * 0.05f, -time * 60f))
        }
    },
    sticker("sticker.focus_frame", enter = EnterMotion.ZOOM_OUT) {
        body {
            val color = accent(Colors.WHITE)
            val half = S * (0.42f + sin(time * 4f) * 0.03f)
            val arm = S * 0.18f
            val t = S * 0.04f
            for ((sx, sy) in listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f)) {
                val x = cx + sx * half
                val y = cy + sy * half
                rect(Box(if (sx < 0) x else x - arm, if (sy < 0) y else y - t, arm, t), color, shadow = softShadow(0.4f))
                rect(Box(if (sx < 0) x else x - t, if (sy < 0) y else y - arm, t, arm), color, shadow = softShadow(0.4f))
            }
        }
    },
    sticker("sticker.target", enter = EnterMotion.ZOOM_OUT) {
        body {
            val color = accent(Colors.RED)
            group(rotate = time * 40f, pivotX = cx, pivotY = cy) {
                ring(cx, cy, S * 0.36f, color, S * 0.035f, shadow = softShadow(0.4f))
                for (i in 0 until 4) {
                    group(rotate = i * 90f, pivotX = cx, pivotY = cy) {
                        rect(Box(cx - S * 0.02f, cy - S * 0.5f, S * 0.04f, S * 0.2f), color)
                    }
                }
            }
            oval(cx, cy, S * 0.05f * (1f + sin(time * 8f) * 0.3f), color = color)
        }
    },
    sticker("sticker.star", HoldMotion.PULSE) {
        body {
            group(rotate = sin(time * 2f) * 12f, pivotX = cx, pivotY = cy) {
                val pts = starPoints(cx, cy, S * 0.45f, S * 0.2f, 5)
                shape(Shape.Poly(pts.toList()), Fill.Radial(cx, cy - S * 0.1f, S * 0.5f, listOf(0xFFFFF3B0.toInt(), Colors.GOLD)), shadow = glow(Colors.GOLD, 30f))
            }
        }
    },
    sticker("sticker.sparkles", enter = EnterMotion.FADE) {
        body {
            for (i in 0 until 6) {
                val a = i / 6f * TAU + 0.4f
                val r = S * (0.15f + noise(i + 3) * 0.32f)
                val tw = (sin(time * 5f + i * 1.7f) + 1f) / 2f
                val size = S * (0.08f + noise(i + 9) * 0.08f) * (0.4f + tw * 0.6f)
                val x = cx + cos(a) * r
                val y = cy + sin(a) * r
                shape(Shape.Poly(starPoints(x, y, size, size * 0.28f, 4, time * 30f).toList()), Fill.Solid(Colors.alpha(accent(Colors.WHITE), 0.3f + tw * 0.7f)), shadow = glow(Colors.WHITE, 12f))
            }
        }
    },
    sticker("sticker.fire", enter = EnterMotion.ZOOM_IN) {
        body {
            val sway = sin(time * 9f)
            flame(cx, cy + S * 0.35f, S * 0.55f, 0xFFE63912.toInt(), sway)
            flame(cx, cy + S * 0.35f, S * 0.4f, 0xFFFF8A00.toInt(), -sway * 0.8f)
            flame(cx, cy + S * 0.35f, S * 0.22f, 0xFFFFE066.toInt(), sway * 0.5f)
        }
    },
    sticker("sticker.heart") {
        body {
            val beat = 1f + maxOf(0f, sin(time * 7f)) * 0.14f
            group(scale = beat, pivotX = cx, pivotY = cy) { heart(cx, cy, S * 0.8f, accent(Colors.RED)) }
        }
    },
    sticker("sticker.hearts_rise", enter = EnterMotion.FADE) {
        body {
            for (i in 0 until 5) {
                val p = (time * 0.45f + i / 5f) % 1f
                val x = cx + (noise(i) - 0.5f) * S * 0.7f + sin(time * 3f + i) * S * 0.06f
                val y = cy + S * 0.45f - p * S
                group(alpha = sin(p * PI.toFloat())) { heart(x, y, S * (0.2f + noise(i + 4) * 0.15f), accent(Colors.RED)) }
            }
        }
    },
    sticker("sticker.check") {
        body {
            val color = accent(Colors.GREEN)
            oval(cx, cy, S * 0.42f, color = color, shadow = softShadow())
            val draw = easeOut(ramp(time, 0.2f, 0.8f))
            val pts = listOf(cx - S * 0.2f, cy, cx - S * 0.05f, cy + S * 0.15f, cx + S * 0.22f, cy - S * 0.15f)
            val shown = if (draw < 0.4f) {
                val q = draw / 0.4f
                listOf(pts[0], pts[1], pts[0] + (pts[2] - pts[0]) * q, pts[1] + (pts[3] - pts[1]) * q)
            } else {
                val q = (draw - 0.4f) / 0.6f
                listOf(pts[0], pts[1], pts[2], pts[3], pts[2] + (pts[4] - pts[2]) * q, pts[3] + (pts[5] - pts[3]) * q)
            }
            shape(Shape.Line(shown), null, Stroke(Colors.WHITE, S * 0.08f, round = true))
        }
    },
    sticker("sticker.cross", HoldMotion.SHAKE) {
        body {
            val color = accent(Colors.RED)
            oval(cx, cy, S * 0.42f, color = color, shadow = softShadow())
            val d = S * 0.17f
            shape(Shape.Line(listOf(cx - d, cy - d, cx + d, cy + d)), null, Stroke(Colors.WHITE, S * 0.08f, round = true))
            shape(Shape.Line(listOf(cx + d, cy - d, cx - d, cy + d)), null, Stroke(Colors.WHITE, S * 0.08f, round = true))
        }
    },
    sticker("sticker.warning", HoldMotion.PULSE) {
        body {
            val color = accent(Colors.YELLOW)
            poly(color, cx, cy - S * 0.42f, cx + S * 0.46f, cy + S * 0.36f, cx - S * 0.46f, cy + S * 0.36f, stroke = Stroke(Colors.INK, S * 0.04f, round = true), shadow = softShadow())
            rect(Box(cx - S * 0.035f, cy - S * 0.16f, S * 0.07f, S * 0.27f), Colors.INK, radius = S * 0.03f)
            oval(cx, cy + S * 0.22f, S * 0.045f, color = Colors.INK)
        }
    },
    sticker("sticker.question", HoldMotion.FLOAT) {
        body {
            oval(cx, cy, S * 0.4f, color = accent(0xFF3A86FF.toInt()), shadow = softShadow())
            group(rotate = sin(time * 3f) * 10f, pivotX = cx, pivotY = cy) { text("?", cx, cy + S * 0.16f, S * 0.5f, Colors.WHITE) }
        }
    },
    sticker("sticker.exclaim", HoldMotion.SHAKE) {
        body {
            oval(cx, cy, S * 0.4f, color = accent(Colors.RED), shadow = softShadow())
            text("!", cx, cy + S * 0.16f, S * 0.5f, Colors.WHITE)
        }
    },
    sticker("sticker.bubble", HoldMotion.FLOAT, listOf(TextField.TITLE)) {
        body {
            val box = Box.centred(cx, cy - S * 0.05f, S * 1.3f, S * 0.6f)
            shape(Shape.Rect(box, S * 0.22f), Fill.Solid(panelColor(Colors.WHITE)), shadow = softShadow())
            poly(panelColor(Colors.WHITE), box.x + S * 0.3f, box.bottom - 2f, box.x + S * 0.55f, box.bottom - 2f, box.x + S * 0.18f, box.bottom + S * 0.2f)
            text(said(TextField.TITLE, pick("شوف ده!", "Look at this!")), cx, cy + S * 0.02f, S * 0.18f, textOn(panelColor(Colors.WHITE)), maxWidth = box.w - S * 0.15f)
        }
    },
    sticker("sticker.thought", HoldMotion.FLOAT, listOf(TextField.TITLE)) {
        body {
            val c = panelColor(Colors.WHITE)
            for ((dx, dy, r) in listOf(Triple(-0.45f, -0.05f, 0.22f), Triple(-0.15f, -0.2f, 0.28f), Triple(0.2f, -0.18f, 0.27f), Triple(0.45f, -0.02f, 0.22f), Triple(0f, 0.08f, 0.3f))) {
                oval(cx + dx * S, cy + dy * S, r * S, color = c, shadow = softShadow(0.4f))
            }
            oval(cx - S * 0.42f, cy + S * 0.32f, S * 0.07f, color = c)
            oval(cx - S * 0.55f, cy + S * 0.45f, S * 0.04f, color = c)
            text(said(TextField.TITLE, pick("فكرة!", "Idea!")), cx, cy + S * 0.02f, S * 0.17f, textOn(c), maxWidth = S * 1.1f)
        }
    },
    sticker("sticker.goal_burst", texts = listOf(TextField.TITLE)) { textBurst("هدف!", "GOAL!", accent(Colors.RED)) },
    sticker("sticker.wow_burst", texts = listOf(TextField.TITLE)) { textBurst("واو!", "WOW!", accent(0xFF8338EC.toInt()), 18) },
    sticker("sticker.amazing_burst", texts = listOf(TextField.TITLE)) { textBurst("خرافي", "INSANE", accent(0xFFFF6B00.toInt()), 12) },
    sticker("sticker.save_burst", texts = listOf(TextField.TITLE)) { textBurst("تصدي!", "SAVE!", accent(0xFF00A6FB.toInt()), 16) },
    sticker("sticker.tag_live", texts = listOf(TextField.TITLE), enter = EnterMotion.SLIDE) { tag("مباشر", "LIVE", accent(Colors.RED), dot = true) },
    sticker("sticker.tag_replay", texts = listOf(TextField.TITLE), enter = EnterMotion.SLIDE) { tag("إعادة", "REPLAY", accent(0xFF3A86FF.toInt())) },
    sticker("sticker.tag_new", texts = listOf(TextField.TITLE), enter = EnterMotion.SLIDE) { tag("جديد", "NEW", accent(Colors.GREEN)) },
    sticker("sticker.tag_skill", texts = listOf(TextField.TITLE), enter = EnterMotion.SLIDE) { tag("مهارة", "SKILL", accent(Colors.GOLD)) },
    sticker("sticker.ball", enter = EnterMotion.ZOOM_IN) {
        body {
            val bounce = abs(sin(time * 3.5f))
            oval(cx, cy + S * 0.42f, S * 0.28f * (0.6f + 0.4f * (1 - bounce)), S * 0.05f, Colors.alpha(Colors.BLACK, 0.35f))
            ball(cx, cy + S * 0.15f - bounce * S * 0.3f, S * 0.24f, time * 220f)
        }
    },
    sticker("sticker.yellow_card", HoldMotion.SHAKE) { body { group(rotate = sin(time * 5f) * 6f, pivotX = cx, pivotY = cy + S * 0.4f) { card(cx, cy, S * 0.8f, Colors.YELLOW) } } },
    sticker("sticker.red_card", HoldMotion.SHAKE) { body { group(rotate = sin(time * 5f) * 6f, pivotX = cx, pivotY = cy + S * 0.4f) { card(cx, cy, S * 0.8f, Colors.RED) } } },
    sticker("sticker.var", HoldMotion.PULSE) { body { eventIcon(MatchEvent.VAR_GOAL, cx, cy, S * 0.9f) } },
    sticker("sticker.offside_flag", HoldMotion.NONE) { body { eventIcon(MatchEvent.OFFSIDE, cx, cy, S * 0.9f) } },
    sticker("sticker.whistle", HoldMotion.SHAKE) { body { eventIcon(MatchEvent.FULL_TIME, cx, cy, S * 0.9f) } },
    sticker("sticker.injury", HoldMotion.PULSE) { body { eventIcon(MatchEvent.INJURY, cx, cy, S * 0.9f) } },
    sticker("sticker.trophy", HoldMotion.FLOAT) {
        body {
            val gold = Fill.Linear(cx - S * 0.3f, cy, cx + S * 0.3f, cy, listOf(0xFFB8860B.toInt(), 0xFFFFE680.toInt(), 0xFFB8860B.toInt()))
            arc(cx - S * 0.26f, cy - S * 0.18f, S * 0.12f, 90f, 180f, Colors.GOLD, S * 0.04f)
            arc(cx + S * 0.26f, cy - S * 0.18f, S * 0.12f, -90f, 180f, Colors.GOLD, S * 0.04f)
            shape(Shape.Poly(listOf(cx - S * 0.28f, cy - S * 0.36f, cx + S * 0.28f, cy - S * 0.36f, cx + S * 0.2f, cy - S * 0.02f, cx + S * 0.06f, cy + S * 0.08f, cx - S * 0.06f, cy + S * 0.08f, cx - S * 0.2f, cy - S * 0.02f)), gold, shadow = softShadow())
            rect(Box(cx - S * 0.05f, cy + S * 0.08f, S * 0.1f, S * 0.14f), Colors.GOLD)
            shape(Shape.Rect(Box(cx - S * 0.2f, cy + S * 0.22f, S * 0.4f, S * 0.12f), S * 0.03f), gold)
            group(sweep = Sweep(cx - S + (time * 0.7f % 1.4f) * S * 1.6f, S * 0.15f, 0.4f, 0xB3FFFFFF.toInt())) {
                shape(Shape.Poly(listOf(cx - S * 0.28f, cy - S * 0.36f, cx + S * 0.28f, cy - S * 0.36f, cx + S * 0.2f, cy - S * 0.02f, cx - S * 0.2f, cy - S * 0.02f)), Fill.Solid(0x22FFFFFF))
            }
        }
    },
    sticker("sticker.crown", HoldMotion.FLOAT) {
        body {
            group(rotate = sin(time * 2.4f) * 8f, pivotX = cx, pivotY = cy + S * 0.2f) {
                val pts = listOf(cx - S * 0.4f, cy + S * 0.2f, cx - S * 0.45f, cy - S * 0.2f, cx - S * 0.2f, cy, cx, cy - S * 0.32f, cx + S * 0.2f, cy, cx + S * 0.45f, cy - S * 0.2f, cx + S * 0.4f, cy + S * 0.2f)
                shape(Shape.Poly(pts), Fill.Linear(cx, cy - S * 0.3f, cx, cy + S * 0.2f, listOf(0xFFFFE680.toInt(), Colors.GOLD)), shadow = glow(Colors.GOLD, 24f))
                for ((x, y) in listOf(cx - S * 0.45f to cy - S * 0.2f, cx to cy - S * 0.32f, cx + S * 0.45f to cy - S * 0.2f)) oval(x, y, S * 0.05f, color = Colors.RED)
            }
        }
    },
    sticker("sticker.medal", HoldMotion.FLOAT) {
        body {
            poly(Colors.RED, cx - S * 0.22f, cy - S * 0.48f, cx - S * 0.06f, cy - S * 0.48f, cx + S * 0.06f, cy - S * 0.1f, cx - S * 0.08f, cy - S * 0.1f)
            poly(0xFF3A86FF.toInt(), cx + S * 0.22f, cy - S * 0.48f, cx + S * 0.06f, cy - S * 0.48f, cx - S * 0.06f, cy - S * 0.1f, cx + S * 0.08f, cy - S * 0.1f)
            group(scaleX = abs(cos(time * 2.5f)).coerceAtLeast(0.15f), pivotX = cx, pivotY = cy) {
                oval(cx, cy + S * 0.1f, S * 0.25f, color = Colors.GOLD, shadow = softShadow())
                shape(Shape.Poly(starPoints(cx, cy + S * 0.1f, S * 0.14f, S * 0.06f, 5).toList()), Fill.Solid(0xFFB8860B.toInt()))
            }
        }
    },
    sticker("sticker.lightning", HoldMotion.FLICKER) {
        body {
            val c = accent(Colors.YELLOW)
            poly(c, cx + S * 0.08f, cy - S * 0.48f, cx - S * 0.25f, cy + S * 0.05f, cx - S * 0.02f, cy + S * 0.05f, cx - S * 0.1f, cy + S * 0.48f, cx + S * 0.25f, cy - S * 0.08f, cx + S * 0.02f, cy - S * 0.08f, shadow = glow(c, 30f))
        }
    },
    sticker("sticker.laugh", HoldMotion.SHAKE) {
        body {
            oval(cx, cy, S * 0.42f, color = Colors.YELLOW, shadow = softShadow())
            arc(cx - S * 0.15f, cy - S * 0.08f, S * 0.07f, 200f, 140f, Colors.INK, S * 0.04f)
            arc(cx + S * 0.15f, cy - S * 0.08f, S * 0.07f, 200f, 140f, Colors.INK, S * 0.04f)
            shape(Shape.Poly(listOf(cx - S * 0.24f, cy + S * 0.05f, cx + S * 0.24f, cy + S * 0.05f, cx + S * 0.14f, cy + S * 0.24f, cx, cy + S * 0.28f, cx - S * 0.14f, cy + S * 0.24f)), Fill.Solid(Colors.INK))
            val drop = (time * 1.2f) % 1f
            oval(cx - S * 0.3f, cy - S * 0.02f + drop * S * 0.3f, S * 0.04f, S * 0.06f, Colors.alpha(0xFF5DADE2.toInt(), 1 - drop))
            oval(cx + S * 0.3f, cy - S * 0.02f + drop * S * 0.3f, S * 0.04f, S * 0.06f, Colors.alpha(0xFF5DADE2.toInt(), 1 - drop))
        }
    },
    sticker("sticker.shock", HoldMotion.SHAKE) {
        body {
            oval(cx, cy, S * 0.42f, color = Colors.YELLOW, shadow = softShadow())
            oval(cx - S * 0.14f, cy - S * 0.1f, S * 0.07f, S * 0.09f, Colors.WHITE, Stroke(Colors.INK, S * 0.02f))
            oval(cx + S * 0.14f, cy - S * 0.1f, S * 0.07f, S * 0.09f, Colors.WHITE, Stroke(Colors.INK, S * 0.02f))
            oval(cx - S * 0.14f, cy - S * 0.1f, S * 0.03f, color = Colors.INK)
            oval(cx + S * 0.14f, cy - S * 0.1f, S * 0.03f, color = Colors.INK)
            oval(cx, cy + S * 0.18f, S * 0.08f, S * (0.08f + abs(sin(time * 5f)) * 0.04f), Colors.INK)
        }
    },
    sticker("sticker.fire_eyes", HoldMotion.PULSE) {
        body {
            oval(cx, cy, S * 0.42f, color = Colors.YELLOW, shadow = softShadow())
            for (sx in listOf(-1f, 1f)) heart(cx + sx * S * 0.15f, cy - S * 0.08f, S * 0.16f * (1f + maxOf(0f, sin(time * 7f)) * 0.2f), Colors.RED)
            arc(cx, cy + S * 0.05f, S * 0.2f, 20f, 140f, Colors.INK, S * 0.04f)
        }
    },
    sticker("sticker.clap", HoldMotion.NONE) {
        body {
            val c = (sin(time * 10f) + 1f) / 2f
            for (sx in listOf(-1f, 1f)) {
                group(rotate = sx * (8f + c * 14f), pivotX = cx, pivotY = cy + S * 0.4f) {
                    shape(Shape.Rect(Box.centred(cx + sx * S * (0.08f + c * 0.06f), cy, S * 0.22f, S * 0.5f), S * 0.1f), Fill.Solid(0xFFF5C28E.toInt()), Stroke(0xFFC68B59.toInt(), S * 0.015f), softShadow(0.4f))
                }
            }
            if (c < 0.2f) for (i in 0 until 3) {
                val a = (-60f - i * 30f) / 180f * PI.toFloat()
                rect(Box.centred(cx + cos(a) * S * 0.42f, cy + sin(a) * S * 0.42f, S * 0.03f, S * 0.1f), Colors.GOLD)
            }
        }
    },
    sticker("sticker.number_100", HoldMotion.PULSE) {
        body {
            group(rotate = -8f, pivotX = cx, pivotY = cy) {
                text(ltr("100"), cx, cy + S * 0.1f, S * 0.42f, Colors.RED, stroke = Stroke(Colors.WHITE, 8f, round = true))
                rect(Box(cx - S * 0.4f, cy + S * 0.2f, S * 0.8f, S * 0.04f), Colors.RED, radius = 4f)
                rect(Box(cx - S * 0.34f, cy + S * 0.28f, S * 0.68f, S * 0.04f), Colors.RED, radius = 4f)
            }
        }
    },
    sticker("sticker.speed_lines", enter = EnterMotion.FADE) {
        body {
            for (i in 0 until 7) {
                val p = (time * 2.2f + noise(i) ) % 1f
                val y = cy - S * 0.4f + i * S * 0.13f
                val len = S * (0.3f + noise(i + 5) * 0.5f)
                val x = cx + S * 0.6f - p * S * 1.4f
                rect(Box(x, y, len, S * 0.03f), Colors.alpha(accent(Colors.WHITE), sin(p * PI.toFloat())), radius = 4f)
            }
        }
    },
    sticker("sticker.confetti", enter = EnterMotion.NONE) {
        body {
            val colors = listOf(Colors.RED, Colors.GOLD, Colors.GREEN, 0xFF3A86FF.toInt(), 0xFFFF6FB5.toInt())
            for (i in 0 until 30) {
                val p = (time * (0.3f + noise(i) * 0.3f) + noise(i + 40)) % 1f
                val x = cx + (noise(i + 10) - 0.5f) * S * 1.6f + sin(time * 3f + i) * S * 0.06f
                val y = cy - S * 0.6f + p * S * 1.2f
                group(rotate = time * 300f * (noise(i + 20) - 0.5f), pivotX = x, pivotY = y) {
                    rect(Box.centred(x, y, S * 0.05f, S * 0.025f), colors[i % colors.size])
                }
            }
        }
    },
    sticker("sticker.fireworks", enter = EnterMotion.NONE) {
        body {
            val colors = listOf(Colors.GOLD, Colors.RED, 0xFF3A86FF.toInt(), Colors.GREEN)
            for (k in 0 until 3) {
                val period = 1.4f
                val local = (time + k * 0.47f) % period
                val p = ramp(local, 0f, 1.1f)
                val ox = cx + (noise(k + (time / period).toInt() * 3) - 0.5f) * S * 0.9f
                val oy = cy + (noise(k + 50 + (time / period).toInt() * 3) - 0.5f) * S * 0.6f
                if (p in 0.001f..0.999f) for (i in 0 until 18) {
                    val a = i / 18f * TAU
                    val d = easeOut(p) * S * 0.34f
                    val fall = p * p * S * 0.1f
                    val color = colors[k % colors.size]
                    val size = S * 0.06f * (1f - 0.6f * p)
                    oval(ox + cos(a) * d * 0.78f, oy + sin(a) * d * 0.78f + fall, size * 0.55f, color = Colors.alpha(color, 0.6f))
                    oval(ox + cos(a) * d, oy + sin(a) * d + fall, size, color = color, shadow = glow(color, 10f))
                }
            }
        }
    },
    sticker("sticker.pin", enter = EnterMotion.SLIDE) {
        body {
            val drop = abs(sin(time * 3f)) * S * 0.1f
            oval(cx, cy + S * 0.42f, S * 0.12f, S * 0.035f, Colors.alpha(Colors.BLACK, 0.35f))
            val y = cy - drop
            val c = accent(Colors.RED)
            poly(c, cx - S * 0.2f, y - S * 0.05f, cx + S * 0.2f, y - S * 0.05f, cx, y + S * 0.4f, shadow = softShadow())
            oval(cx, y - S * 0.12f, S * 0.24f, color = c)
            oval(cx, y - S * 0.12f, S * 0.09f, color = Colors.WHITE)
        }
    },
    sticker("sticker.stopwatch", enter = EnterMotion.ZOOM_IN) {
        body {
            rect(Box(cx - S * 0.06f, cy - S * 0.5f, S * 0.12f, S * 0.08f), Colors.INK, radius = 6f)
            oval(cx, cy, S * 0.4f, color = Colors.WHITE, stroke = Stroke(Colors.INK, S * 0.05f), shadow = softShadow())
            val sweep = (time * 120f) % 360f
            arc(cx, cy, S * 0.3f, -90f, sweep, Colors.alpha(accent(Colors.RED), 0.6f), S * 0.18f)
            group(rotate = sweep, pivotX = cx, pivotY = cy) { rect(Box(cx - S * 0.015f, cy - S * 0.32f, S * 0.03f, S * 0.32f), Colors.INK) }
            oval(cx, cy, S * 0.035f, color = Colors.INK)
        }
    },
    sticker("sticker.music", HoldMotion.FLOAT) {
        body {
            val c = accent(0xFF8338EC.toInt())
            for ((i, dx) in listOf(-0.18f, 0.18f).withIndex()) {
                val bob = sin(time * 4f + i) * S * 0.05f
                oval(cx + dx * S, cy + S * 0.22f + bob, S * 0.1f, S * 0.075f, c)
                rect(Box(cx + dx * S + S * 0.07f, cy - S * 0.28f + bob, S * 0.035f, S * 0.5f), c)
            }
            poly(c, cx - S * 0.11f + S * 0.0f, cy - S * 0.33f, cx + S * 0.29f, cy - S * 0.38f, cx + S * 0.29f, cy - S * 0.26f, cx - S * 0.11f, cy - S * 0.21f)
        }
    },
    sticker("sticker.hashtag", HoldMotion.PULSE, listOf(TextField.TITLE)) {
        body {
            val box = Box.centred(cx, cy, S * 1.3f, S * 0.36f)
            rect(box, accent(Colors.INK), radius = box.h / 2, shadow = softShadow())
            text(said(TextField.TITLE, pick("#كورة", "#football")), cx, cy + S * 0.065f, S * 0.18f, Colors.WHITE, maxWidth = box.w - S * 0.1f)
        }
    },
    sticker("sticker.underline", enter = EnterMotion.REVEAL) {
        body {
            val draw = easeOut(ramp((time * 0.8f) % 1.6f, 0f, 0.6f))
            val pts = ArrayList<Float>()
            val n = (24 * draw).toInt().coerceAtLeast(2)
            for (i in 0 until n) {
                val t = i / 23f
                pts += cx - S * 0.6f + t * S * 1.2f
                pts += cy + sin(t * TAU * 2f) * S * 0.06f
            }
            shape(Shape.Line(pts), null, Stroke(accent(Colors.YELLOW), S * 0.06f, round = true), softShadow(0.4f))
        }
    },
    sticker("sticker.glow_orb", enter = EnterMotion.FADE) {
        body {
            val c = accent(0xFF00F5D4.toInt())
            val r = S * (0.28f + sin(time * 3f) * 0.04f)
            shape(Shape.Oval(Box.centred(cx, cy, r * 3f)), Fill.Radial(cx, cy, r * 1.5f, listOf(Colors.alpha(c, 0.6f), Colors.alpha(c, 0f))))
            oval(cx, cy, r * 0.5f, color = Colors.WHITE, shadow = glow(c, 40f))
        }
    },
)
