package com.montajpro.core.graphics

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/*
 * Overlays to lay across a cut. Each one covers the whole picture at its middle, so the change of
 * footage underneath is not seen. They animate by their own clock: longer means slower.
 */

private val passTexts = listOf(TextField.TITLE, TextField.HOME_NAME, TextField.AWAY_NAME)
private val passLogos = listOf(PictureSlot.HOME_LOGO, PictureSlot.AWAY_LOGO)

private fun pass(
    id: String,
    style: GraphicStyle,
    parts: List<String>,
    uses: Set<Uses> = emptySet(),
    texts: List<TextField> = passTexts,
    durationMs: Int = 1600,
    draw: Painter.() -> Unit,
) = GraphicTemplate(
    id, GraphicCategory.TRANSITION, style, EnterMotion.NONE, ExitMotion.NONE, HoldMotion.NONE, FromSide.LEFT,
    Backdrop.NONE, durationMs, 0.5f, 0.5f, uses, texts, passLogos, parts, draw,
)

/** How far the cover has closed, and how far it has opened again. */
private fun Painter.closing(): Float = easeInOut(ramp(time / duration, 0f, 0.36f))
private fun Painter.opening(): Float = easeInOut(ramp(time / duration, 0.66f, 1f))
private fun Painter.shown(): Float = closing() * (1f - opening())

internal val TRANSITION_TEMPLATES: List<GraphicTemplate> = listOf(
    // Two doors of colour meet and part.
    pass("transition.doors", GraphicStyle.BROADCAST, listOf("panel", "logo", "title")) {
        val close = closing()
        val open = opening()
        val lean = 180f
        val reach = w / 2 + lean
        part("panel", cx, cy) {
            val left = -reach * (1 - close) - reach * open
            val right = reach * (1 - close) + reach * open
            val leftColor = if (rtl) awayColor else homeColor
            val rightColor = if (rtl) homeColor else awayColor
            poly(leftColor, left - lean, 0f, left + cx + lean / 2 + 4f, 0f, left + cx - lean / 2 + 4f, h, left - lean, h)
            poly(rightColor, right + cx + lean / 2, 0f, right + w + lean, 0f, right + w + lean, h, right + cx - lean / 2, h)
            poly(Colors.WHITE, left + cx + lean / 2 - 8f, 0f, left + cx + lean / 2 + 8f, 0f, left + cx - lean / 2 + 8f, h, left + cx - lean / 2 - 8f, h)
        }
        val seen = ramp(close, 0.75f, 1f) * (1 - ramp(open, 0f, 0.3f))
        part("logo", cx, cy - 40f) {
            group(alpha = seen, scale = 0.7f + 0.3f * seen, pivotX = cx, pivotY = cy) {
                oval(cx, cy - 40f, 190f, color = Colors.WHITE, shadow = softShadow())
                crest(TeamSide.HOME, Box.centred(towards(TeamSide.HOME, 80f), cy - 40f, 150f))
                crest(TeamSide.AWAY, Box.centred(towards(TeamSide.AWAY, 80f), cy - 40f, 150f))
            }
        }
        part("title", cx, cy + 220f) {
            group(alpha = seen) { text(said(TextField.TITLE, competition()), cx, cy + 220f, 64f, Colors.WHITE, maxWidth = w - 80f, shadow = softShadow()) }
        }
    },

    // A badge flies at the camera out of the dark.
    pass("transition.logo", GraphicStyle.CINEMATIC, listOf("panel", "logo", "title"), setOf(Uses.TEAM), durationMs = 2200) {
        val p = time / duration
        val seen = shown()
        part("panel", cx, cy) {
            group(alpha = ramp(seen, 0f, 0.85f)) {
                shape(Shape.Rect(Box(0f, 0f, w, h)), Fill.Radial(cx, cy, maxOf(w, h) * 0.7f, listOf(Colors.darken(teamColor, 0.2f), Colors.BLACK)))
                particles(Box(0f, 0f, w, h), 60, accent(), speed = 1.6f, size = 4f, seed = 41)
            }
        }
        part("logo", cx, cy - 30f) {
            val arrive = easeOut(ramp(p, 0.08f, 0.5f))
            val leave = ramp(p, 0.68f, 1f)
            val size = 380f
            val scale = 3.4f - 2.4f * arrive + leave * leave * 5f
            group(scale = scale, pivotX = cx, pivotY = cy - 30f, alpha = arrive * (1 - ramp(leave, 0.4f, 1f))) {
                val light = if (p in 0.45f..0.75f) cx - 360f + 720f * ramp(p, 0.45f, 0.75f) else -9000f
                group(sweep = Sweep(light, 120f, 0.5f, 0xB3FFFFFF.toInt())) { crest(spec.team, Box.centred(cx, cy - 30f, size)) }
            }
            val flare = ramp(p, 0.42f, 0.52f) * (1 - ramp(p, 0.52f, 0.7f))
            if (flare > 0f) rect(Box(0f, cy - 34f, w, 8f), Colors.alpha(Colors.WHITE, flare), shadow = glow(accent(), 60f))
        }
        part("title", cx, cy + 270f) {
            group(alpha = ramp(p, 0.35f, 0.5f) * (1 - ramp(p, 0.68f, 0.85f))) {
                text(said(TextField.TITLE, teamName(spec.team)), cx, cy + 260f, 72f, textColor(), maxWidth = w - 80f)
            }
        }
    },

    // A disc grows until it fills the picture, then closes on itself.
    pass("transition.circle", GraphicStyle.MINIMAL, listOf("panel", "logo", "title"), setOf(Uses.TEAM)) {
        val full = hypot(w, h) / 2 + 20f
        val close = closing()
        val open = opening()
        part("panel", cx, cy) {
            if (open <= 0f) {
                oval(cx, cy, full * close, color = teamColor)
                ring(cx, cy, full * easeOut(ramp(close, 0.15f, 1f)) * 0.82f, Colors.alpha(teamTrim, 0.5f), 26f)
                ring(cx, cy, full * easeOut(ramp(close, 0.35f, 1f)) * 0.62f, Colors.alpha(teamTrim, 0.35f), 18f)
            } else {
                // What is left is the frame outside a growing hole: a very thick ring.
                val inner = full * open
                val thick = full - inner + 4f
                ring(cx, cy, inner + thick / 2, teamColor, thick)
                ring(cx, cy, inner, teamTrim, 14f)
            }
        }
        val seen = ramp(close, 0.6f, 1f) * (1 - ramp(open, 0f, 0.35f))
        part("logo", cx, cy - 40f) { group(alpha = seen, scale = 0.5f + 0.5f * seen, pivotX = cx, pivotY = cy) { crest(spec.team, Box.centred(cx, cy - 40f, 300f)) } }
        part("title", cx, cy + 190f) {
            group(alpha = seen) { text(said(TextField.TITLE, teamName(spec.team)), cx, cy + 195f, 60f, textOn(teamColor), maxWidth = w - 80f) }
        }
    },

    // The two clubs' names on two halves that slide past each other.
    pass("transition.names", GraphicStyle.DARK, listOf("panel", "title", "logo", "home_name", "away_name"), durationMs = 2400) {
        val close = closing()
        val open = opening()
        listOf(TeamSide.HOME to -1f, TeamSide.AWAY to 1f).forEach { (side, way) ->
            val color = if (side == TeamSide.HOME) homeColor else awayColor
            val dx = way * w * (1 - close) - way * w * open
            val y = if (way < 0) 0f else cy
            val name = if (side == TeamSide.HOME) "home_name" else "away_name"
            group(dx = dx) {
                part("panel", cx, y + h / 4) {
                    val half = Box(0f, y, w, h / 2 + 2f)
                    shape(Shape.Rect(half), across(half, Colors.darken(color, 0.45f), color, Colors.darken(color, 0.45f)))
                    text(teamName(side), cx + (time * 40f) * way, y + h / 4, 300f, 0x14FFFFFF, maxWidth = w * 1.6f)
                }
                part(name, cx, y + h / 4) {
                    val textY = if (way < 0) cy - 170f else cy + 170f
                    text(teamName(side), cx, textY, 110f, textOn(color), maxWidth = w - 120f, shadow = softShadow())
                }
                part("logo", cx, y + h / 4) {
                    val logoY = if (way < 0) cy - 380f else cy + 380f
                    crest(side, Box.centred(cx, logoY.coerceIn(120f, h - 120f), 200f))
                }
            }
        }
        part("title", cx, cy) {
            val seen = ramp(close, 0.8f, 1f) * (1 - ramp(open, 0f, 0.3f))
            group(alpha = seen, scale = 1.6f - 0.6f * seen, pivotX = cx, pivotY = cy) {
                oval(cx, cy, 90f, color = Colors.WHITE, shadow = softShadow())
                text(said(TextField.TITLE, word(Word.VERSUS)), cx, cy, 70f, Colors.INK, maxWidth = 150f)
            }
        }
    },

    // Fast diagonal blades carrying one word: for halves, statistics or the next goal.
    pass("transition.blades", GraphicStyle.DYNAMIC, listOf("panel", "title", "logo"), setOf(Uses.TEAM)) {
        val p = time / duration
        val colors = listOf(teamColor, teamTrim, Colors.darken(teamColor, 0.45f), accent(), teamColor)
        part("panel", cx, cy) {
            val lean = h * 0.45f
            val span = w + lean * 2
            colors.forEachIndexed { i, color ->
                val lag = i * 0.045f
                val head = easeInOut(ramp(p, lag, lag + 0.3f))
                val tail = easeInOut(ramp(p, 0.62f + lag, 0.8f + lag))
                if (head <= tail) return@forEachIndexed
                val x0 = -lean + span * tail
                val x1 = -lean + span * head
                poly(color, x0, 0f, x1 + lean * (if (head < 1f) 0.2f else 1f), 0f, x1 - lean * (if (head < 1f) 0.8f else 0f), h, x0 - lean * (if (tail > 0f) 1f else 0f), h)
            }
            for (i in 0 until 18) {
                val y = noise(i * 3) * h
                val x = ((noise(i * 5) + time * (1.4f + noise(i))) % 1.4f - 0.2f) * w
                rect(Box(x, y, 120f + noise(i + 2) * 260f, 4f), Colors.alpha(Colors.WHITE, 0.55f * shown()))
            }
        }
        val seen = ramp(p, 0.3f, 0.42f) * (1 - ramp(p, 0.64f, 0.76f))
        part("title", cx, cy) {
            group(alpha = seen, dx = (0.5f - p) * 260f) {
                text(said(TextField.TITLE, word(Word.HIGHLIGHTS)), cx, cy + 60f, 130f, textColor(), maxWidth = w - 80f, shadow = softShadow())
            }
        }
        part("logo", cx, cy - 150f) { group(alpha = seen) { crest(spec.team, Box.centred(cx, cy - 150f, 220f)) } }
    },

    // The score slams in over a dark screen.
    pass(
        "transition.score", GraphicStyle.SPORTS_3D, listOf("panel", "score", "title", "home_logo", "away_logo", "home_name", "away_name"),
        texts = passTexts + listOf(TextField.HOME_SCORE, TextField.AWAY_SCORE), durationMs = 2600,
    ) {
        val p = time / duration
        val seen = shown()
        part("panel", cx, cy) {
            val cover = ramp(seen, 0f, 0.9f)
            rect(Box(0f, 0f, w, cy * cover + 2f), Colors.darken(homeColor, 0.55f))
            rect(Box(0f, h - cy * cover - 2f, w, cy * cover + 2f), Colors.darken(awayColor, 0.55f))
            rect(Box(0f, cy - 6f, w * cover, 12f), accent())
        }
        val slam = ramp(p, 0.3f, 0.42f)
        val gone = ramp(p, 0.66f, 0.8f)
        part("score", cx, cy) {
            group(scale = 4f - 3f * easeOut(slam), pivotX = cx, pivotY = cy, alpha = slam * (1 - gone)) {
                text(scoreLine(), cx, cy, 300f, textColor(), maxWidth = w - 120f, shadow = glow(accent(), 60f))
            }
            burst(cx, cy, 36, accent(), maxOf(w, h) * 0.5f, from = duration * 0.42f, seconds = duration * 0.25f)
        }
        listOf(TeamSide.HOME to "home", TeamSide.AWAY to "away").forEach { (side, name) ->
            val x = towards(side, minOf(w * 0.25f, 380f))
            group(alpha = ramp(p, 0.36f, 0.46f) * (1 - gone)) {
                part("${name}_logo", x, cy - 300f) { crest(side, Box.centred(x, cy - 300f, 190f)) }
                part("${name}_name", x, cy + 240f) { text(teamName(side), x, cy + 240f, 56f, textColor(), maxWidth = w * 0.46f) }
            }
        }
        part("title", cx, cy + 360f) {
            group(alpha = ramp(p, 0.4f, 0.5f) * (1 - gone)) { text(said(TextField.TITLE, competition()), cx, cy + 360f, 40f, accent(), maxWidth = w - 80f) }
        }
    },
)
