package com.montajpro.core.graphics

import kotlin.math.cos
import kotlin.math.sin

private val heroTexts = listOf(TextField.TITLE, TextField.PLAYER_NAME, TextField.PLAYER_NUMBER, TextField.MINUTE)
private val heroPictures = listOf(PictureSlot.PHOTO, PictureSlot.HOME_LOGO, PictureSlot.AWAY_LOGO)
private val heroParts = listOf("decoration", "particles", "photo", "title", "player", "number", "logo")

private fun hero(
    id: String,
    style: GraphicStyle,
    enter: EnterMotion,
    exit: ExitMotion,
    hold: HoldMotion,
    backdrop: Backdrop,
    durationMs: Int = 4000,
    draw: Painter.() -> Unit,
) = GraphicTemplate(
    id, GraphicCategory.CINEMATIC, style, enter, exit, hold, FromSide.BOTTOM, backdrop, durationMs, 0.5f, 0.5f,
    setOf(Uses.TEAM, Uses.PLAYER), heroTexts, heroPictures, heroParts, draw,
)

private fun Painter.shout(): String = said(TextField.TITLE, word(Word.GOAL))

private fun Painter.numberAndMinute(): String =
    listOf(ltr("#${playerNumber()}"), minuteMark()).filter { it.isNotBlank() }.joinToString("   ")

/** The photo's box: tall, and as large as the frame allows. */
private fun Painter.heroBox(): Box {
    val tall = minOf(h * 0.52f, 900f)
    val wide = minOf(w * 0.78f, tall * 0.8f)
    return Box.centred(cx, cy - h * 0.07f, wide, tall)
}

internal val CINEMATIC_TEMPLATES: List<GraphicTemplate> = listOf(
    // Speed lines rushing inward around the scorer.
    hero("cinematic.speed", GraphicStyle.DYNAMIC, EnterMotion.ZOOM_OUT, ExitMotion.BLUR, HoldMotion.SHAKE, Backdrop.DIM) {
        val light = Colors.bright(teamColor)
        part("decoration", cx, cy) {
            val far = maxOf(w, h)
            for (i in 0 until 70) {
                val angle = noise(i * 17) * (Math.PI * 2).toFloat()
                val phase = (time * (1.1f + noise(i) * 1.3f) + noise(i + 3)) % 1f
                val near = far * (0.62f - phase * 0.4f)
                val long = far * (0.08f + noise(i + 9) * 0.2f)
                val half = 0.004f + noise(i + 1) * 0.007f
                val color = if (i % 3 == 0) Colors.WHITE else light
                poly(
                    Colors.alpha(color, 0.75f * (1 - phase * 0.5f)),
                    cx + cos(angle) * near, cy + sin(angle) * near,
                    cx + cos(angle - half) * (near + long), cy + sin(angle - half) * (near + long),
                    cx + cos(angle + half) * (near + long), cy + sin(angle + half) * (near + long),
                )
            }
        }
        part("particles", cx, cy) { burst(cx, cy, 50, accent(), maxOf(w, h) * 0.6f, from = 0.15f, seconds = 1.4f) }
        val box = heroBox()
        part("photo", box.cx, box.cy, 1) {
            val frame = slant(box, 60f)
            shape(frame, down(box, teamColor, Colors.darken(teamColor, 0.6f)), shadow = glow(light, 50f))
            group(clip = frame) { portrait(PictureSlot.PHOTO, Box(box.x, box.y, box.w + 60f, box.h), ground = 0) }
            shape(frame, stroke = Stroke(Colors.WHITE, 8f))
        }
        part("title", cx, box.bottom - 20f, 2) {
            group(skewX = if (rtl) 0.18f else -0.18f, pivotX = cx, pivotY = box.bottom) {
                text(shout(), cx, box.bottom + 20f, 210f, textColor(), maxWidth = w - 60f, shadow = softShadow(), stroke = Stroke(teamColor, 7f))
            }
        }
        part("player", cx, box.bottom + 170f, 3) { text(playerName(), cx, minOf(box.bottom + 165f, h - 140f), 76f, textColor(), maxWidth = w - 80f, shadow = softShadow()) }
        part("number", cx, box.bottom + 250f, 4) { text(numberAndMinute(), cx, minOf(box.bottom + 250f, h - 55f), 44f, accent(), maxWidth = w - 80f) }
        part("logo", box.right, box.y, 5) { crest(spec.team, Box.centred(minOf(box.right, w - 100f), maxOf(box.y, 100f), 160f)) }
    },

    // A ring of energy breathing around the player.
    hero("cinematic.energy", GraphicStyle.NEON, EnterMotion.FLASH, ExitMotion.ZOOM, HoldMotion.NONE, Backdrop.PARTICLES) {
        val aura = Colors.bright(accent(teamColor))
        val radius = minOf(w * 0.33f, h * 0.21f, 340f)
        val middle = cy - h * if (h < 1100f) 0.04f else 0.07f
        part("decoration", cx, middle) {
            for (layer in 0 until 4) {
                val points = (0 until 64).flatMap { k ->
                    val a = k / 64f * (Math.PI * 2).toFloat()
                    val wave = sin(a * (5 + layer) + time * (3.5f + layer)) * (14f + layer * 9f) +
                        noise(k * 11 + layer + (time * 14f).toInt() * 101) * 18f
                    val r = radius + 26f + layer * 24f + wave
                    listOf(cx + cos(a) * r, middle + sin(a) * r)
                }
                shape(Shape.Poly(points), stroke = Stroke(Colors.alpha(aura, 0.9f - layer * 0.2f), 7f - layer), shadow = glow(aura, 40f))
            }
            val beat = (time * 1.4f) % 1f
            ring(cx, middle, radius + beat * 300f, Colors.alpha(aura, (1 - beat) * 0.7f), 10f * (1 - beat) + 2f)
        }
        part("particles", cx, middle) { particles(Box(cx - radius * 1.4f, middle - radius * 1.6f, radius * 2.8f, radius * 2.8f), 60, aura, speed = 2.2f, size = 5f, seed = 77) }
        part("photo", cx, middle, 1) { portrait(PictureSlot.PHOTO, Box.centred(cx, middle, radius * 2), circle = true, ground = Colors.darken(teamColor, 0.4f)) }
        part("title", cx, middle - radius - 200f, 2) { text(shout(), cx, maxOf(130f, middle - radius - 190f), 140f, Colors.WHITE, maxWidth = w - 60f, shadow = glow(aura, 60f)) }
        part("player", cx, middle + radius + 190f, 3) { text(playerName(), cx, middle + radius + 190f, 82f, textColor(), maxWidth = w - 80f, shadow = glow(aura, 30f)) }
        part("number", cx, middle + radius + 285f, 4) { text(numberAndMinute(), cx, middle + radius + 285f, 46f, aura, maxWidth = w - 80f) }
        part("logo", cx - radius, middle + radius, 5) { crest(spec.team, Box.centred(cx - radius * 0.85f, middle + radius * 0.8f, 150f)) }
    },

    // Smoke rolling up through two beams of light.
    hero("cinematic.smoke", GraphicStyle.CINEMATIC, EnterMotion.CINEMATIC, ExitMotion.FADE, HoldMotion.DRIFT, Backdrop.DIM, 4500) {
        val gold = accent()
        val box = heroBox()
        part("decoration", cx, cy) {
            for ((at, color) in listOf(0.1f to teamColor, 0.9f to gold)) {
                val sway = sin(time * 0.9f + at * 5f) * 90f
                shape(
                    Shape.Poly(listOf(w * at - 30f, -20f, w * at + 30f, -20f, cx + sway + 260f, h, cx + sway - 260f, h)),
                    Fill.Linear(w * at, 0f, cx, h, listOf(Colors.alpha(Colors.bright(color), 0.45f), Colors.alpha(color, 0f))),
                )
            }
        }
        part("photo", box.cx, box.cy, 1) {
            portrait(PictureSlot.PHOTO, box, radius = 20f, ground = Colors.darken(teamColor, 0.55f))
            shape(Shape.Rect(box, 20f), stroke = Stroke(gold, 4f), shadow = glow(gold, 30f))
        }
        part("particles", cx, box.bottom) {
            for (i in 0 until 34) {
                val rise = (time * (0.07f + noise(i) * 0.09f) + noise(i + 5)) % 1f
                val x = noise(i + 11) * w + sin(time * 0.8f + i) * 60f
                val y = h + 120f - rise * h * 0.6f
                val radius = 110f + noise(i + 2) * 190f * (0.5f + rise)
                val tint = if (i % 4 == 0) Colors.lighten(teamColor, 0.5f) else 0xFFC9CED8.toInt()
                val strength = 0.26f * (1 - rise)
                shape(
                    Shape.Oval(Box.centred(x, y, radius * 2, radius * 1.5f)),
                    Fill.Radial(x, y, radius, listOf(Colors.alpha(tint, strength), Colors.alpha(tint, 0f))),
                )
            }
        }
        part("title", cx, box.bottom + 30f, 2) { text(shout(), cx, box.bottom + 20f, 170f, textColor(), maxWidth = w - 70f, shadow = glow(gold, 44f)) }
        part("player", cx, box.bottom + 155f, 3) { text(playerName(), cx, minOf(box.bottom + 155f, h - 130f), 68f, textColor(), maxWidth = w - 80f, shadow = softShadow()) }
        part("number", cx, box.bottom + 235f, 4) { text(numberAndMinute(), cx, minOf(box.bottom + 235f, h - 50f), 40f, gold, maxWidth = w - 80f) }
        part("logo", box.x, box.y, 5) { crest(spec.team, Box.centred(box.x, box.y, 150f)) }
    },

    // A camera flash and a framed still, with the picture underneath left to show through.
    hero("cinematic.freeze", GraphicStyle.EDITORIAL, EnterMotion.FLASH, ExitMotion.FADE, HoldMotion.NONE, Backdrop.NONE, 3000) {
        val margin = 46f
        val frame = Box(margin, margin, w - margin * 2, h - margin * 2)
        val settle = easeOut(ramp(time, 0f, 0.5f))
        part("decoration", cx, cy) {
            val grown = frame.scaled(1.08f - 0.08f * settle)
            shape(Shape.Rect(grown, 4f), stroke = Stroke(Colors.WHITE, 14f), shadow = softShadow())
            val arm = 110f
            val inner = grown.inset(34f)
            for ((x, sx) in listOf(inner.x to 1f, inner.right to -1f)) {
                for ((y, sy) in listOf(inner.y to 1f, inner.bottom to -1f)) {
                    rect(Box(minOf(x, x + sx * arm), y - 4f, arm, 8f), accent())
                    rect(Box(x - 4f, minOf(y, y + sy * arm), 8f, arm), accent())
                }
            }
        }
        val plateW = minOf(w - 200f, 860f)
        val plateY = h - 250f
        val way = if (rtl) -1f else 1f
        val start = cx - way * plateW / 2
        val anchor = if (rtl) Anchor.RIGHT else Anchor.LEFT
        part("player", cx, plateY, 1) {
            panel(Box(cx - plateW / 2, plateY - 80f, plateW, 160f), panelColor(Colors.WHITE), 8f)
            rect(Box.centred(start + way * 8f, plateY, 16f, 160f), teamColor)
            text(playerName(), start + way * 190f, plateY - 28f, 60f, textColor(Colors.on(panelColor(Colors.WHITE))), anchor, plateW - 340f)
        }
        part("number", start + way * 190f, plateY + 40f, 2) {
            text(numberAndMinute(), start + way * 190f, plateY + 40f, 34f, Colors.alpha(textColor(Colors.on(panelColor(Colors.WHITE))), 0.65f), anchor, plateW - 340f)
        }
        part("photo", start + way * 100f, plateY, 2) { portrait(PictureSlot.PHOTO, Box.centred(start + way * 105f, plateY, 134f), circle = true, ground = teamColor) }
        part("logo", start + way * (plateW - 80f), plateY, 3) { crest(spec.team, Box.centred(start + way * (plateW - 80f), plateY, 118f)) }
        part("title", cx, margin + 130f, 4) {
            val label = Box.centred(cx, margin + 130f, minOf(w - 260f, 520f), 104f)
            panel(slant(label, 22f), Fill.Solid(teamColor))
            text(shout(), cx + 11f, label.cy, 64f, textOn(teamColor), maxWidth = label.w - 50f)
        }
        part("particles", cx, cy) {
            val flash = 1f - ramp(time, 0f, 0.35f)
            if (flash > 0f) rect(Box(0f, 0f, w, h), Colors.alpha(Colors.WHITE, flash * 0.9f))
        }
    },
)
