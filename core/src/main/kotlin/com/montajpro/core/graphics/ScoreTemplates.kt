package com.montajpro.core.graphics

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val HOME = TeamSide.HOME
private val AWAY = TeamSide.AWAY

/** x of something [offset] from the middle towards [side]'s half. */
internal fun Painter.towards(side: TeamSide, offset: Float): Float =
    if ((side == TeamSide.HOME) == rtl) cx + offset else cx - offset

/** The anchor of text that starts at [side]'s outer edge and runs inwards. */
internal fun Painter.outer(side: TeamSide): Anchor =
    if ((side == TeamSide.HOME) == rtl) Anchor.RIGHT else Anchor.LEFT

/** "2 - 1" read in the same order as the teams are placed. */
internal fun Painter.scoreLine(): String {
    val first = if (rtl) scoreValue(AWAY) else scoreValue(HOME)
    val second = if (rtl) scoreValue(HOME) else scoreValue(AWAY)
    return ltr("$first - $second")
}

private val scoreTexts = listOf(
    TextField.HOME_NAME, TextField.AWAY_NAME, TextField.HOME_SCORE, TextField.AWAY_SCORE, TextField.COMPETITION,
)
private val logos = listOf(PictureSlot.HOME_LOGO, PictureSlot.AWAY_LOGO)
private val scoreUses = setOf(Uses.STATUS, Uses.COUNTER)
private val scoreParts = listOf("panel", "home_logo", "away_logo", "home_name", "away_name", "score", "competition", "status")

private fun score(
    id: String,
    style: GraphicStyle,
    enter: EnterMotion,
    exit: ExitMotion,
    hold: HoldMotion = HoldMotion.NONE,
    from: FromSide = FromSide.BOTTOM,
    backdrop: Backdrop = Backdrop.NONE,
    anchorX: Float = 0.5f,
    anchorY: Float = 0.5f,
    parts: List<String> = scoreParts,
    uses: Set<Uses> = scoreUses,
    texts: List<TextField> = scoreTexts,
    durationMs: Int = 4000,
    draw: Painter.() -> Unit,
) = GraphicTemplate(
    id, GraphicCategory.SCORE, style, enter, exit, hold, from, backdrop, durationMs, anchorX, anchorY, uses,
    texts, logos, parts, draw,
)

internal val SCORE_TEMPLATES: List<GraphicTemplate> = listOf(
    score("score.bar", GraphicStyle.BROADCAST, EnterMotion.SLIDE, ExitMotion.SLIDE, HoldMotion.SHINE, anchorY = 0.85f) {
        val bw = stage.barWidth
        val bh = 136f
        val top = stage.bottom - 190f
        val box = Box(cx - bw / 2, top, bw, bh)
        part("panel", cx, box.cy) {
            panel(box, panelColor(), 22f)
            rect(Box(towards(HOME, bw / 2 - 10f) - 10f, top, 20f, bh), homeColor, 8f)
            rect(Box(towards(AWAY, bw / 2 - 10f) - 10f, top, 20f, bh), awayColor, 8f)
        }
        listOf(HOME to "home", AWAY to "away").forEachIndexed { i, (side, name) ->
            part("${name}_logo", towards(side, bw / 2 - 90f), box.cy, i + 1) {
                crest(side, Box.centred(towards(side, bw / 2 - 90f), box.cy, 108f))
            }
            val inner = 132f
            val room = bw / 2 - 160f - inner
            part("${name}_name", towards(side, inner + room / 2), box.cy, i + 1) {
                text(teamName(side), towards(side, inner + room / 2), box.cy, 50f, textColor(), maxWidth = room)
            }
        }
        part("score", cx, box.cy) {
            panel(Box(cx - 122f, top - 12f, 244f, bh + 24f), Colors.WHITE, 18f)
            text(scoreValue(HOME), towards(HOME, 62f), box.cy, 92f, Colors.INK)
            text(scoreValue(AWAY), towards(AWAY, 62f), box.cy, 92f, Colors.INK)
            line(cx - 12f, box.cy - 4f, 24f, 8f, accent())
        }
        if (competition().isNotBlank()) {
            part("competition", cx, top - 46f, 3) {
                panel(slant(Box(cx - 220f, top - 72f, 440f, 52f), 0f), Fill.Solid(accent()), lifted = false)
                text(competition(), cx, top - 46f, 30f, textOn(accent()), maxWidth = 410f)
            }
        }
        status()?.let { label ->
            part("status", cx, box.bottom + 42f, 4) {
                panel(Box(cx - 200f, box.bottom + 18f, 400f, 50f), panelColor(), 12f)
                text(label, cx, box.bottom + 43f, 28f, textColor(), maxWidth = 370f)
            }
        }
    },

    score("score.bug", GraphicStyle.MINIMAL, EnterMotion.SLIDE, ExitMotion.SLIDE, from = FromSide.TOP, anchorX = 0.82f, anchorY = 0.1f) {
        val width = 430f
        val x = if (rtl) w - width - 36f else 36f
        var y = stage.top
        if (competition().isNotBlank()) {
            part("competition", x + width / 2, y + 22f) {
                panel(Box(x, y, width, 44f), accent(), 8f)
                text(competition(), x + width / 2, y + 22f, 24f, textOn(accent()), maxWidth = width - 24f)
            }
            y += 50f
        }
        listOf(HOME to "home", AWAY to "away").forEachIndexed { i, (side, name) ->
            val row = y + i * 80f
            val color = if (side == HOME) homeColor else awayColor
            val start = if (rtl) x + width else x
            val way = if (rtl) -1f else 1f
            part("panel", x + width / 2, row + 38f, i) {
                panel(Box(x, row, width, 76f), panelColor(), 8f)
                rect(Box(if (rtl) start - 14f else start, row, 14f, 76f), color, 4f)
            }
            part("${name}_logo", start + way * 58f, row + 38f, i + 1) {
                crest(side, Box.centred(start + way * 58f, row + 38f, 58f))
            }
            part("${name}_name", start + way * 190f, row + 38f, i + 1) {
                text(
                    teamShort(side), start + way * 102f, row + 38f, 38f, textColor(),
                    anchor = if (rtl) Anchor.RIGHT else Anchor.LEFT, maxWidth = 220f,
                )
            }
            part("score", start + way * (width - 52f), row + 38f, i + 2) {
                rect(Box(start + way * (width - 52f) - 46f, row + 7f, 92f, 62f), Colors.WHITE, 8f)
                text(scoreValue(side), start + way * (width - 52f), row + 38f, 48f, Colors.INK, maxWidth = 80f)
            }
        }
        status()?.let { label ->
            part("status", x + width / 2, y + 182f, 3) {
                panel(Box(x, y + 160f, width, 44f), panelColor(), 8f)
                text(label, x + width / 2, y + 182f, 24f, accent(), maxWidth = width - 24f)
            }
        }
    },

    score("score.slant", GraphicStyle.DYNAMIC, EnterMotion.SLIDE, ExitMotion.SLIDE, HoldMotion.SHINE, FromSide.TOP, anchorY = 0.14f) {
        val bw = stage.barWidth
        val wing = bw / 2 - 40f
        val top = stage.top + 60f
        listOf(HOME to "home", AWAY to "away").forEachIndexed { i, (side, name) ->
            val color = if (side == HOME) homeColor else awayColor
            val onLeft = towards(side, 100f) < cx
            val box = if (onLeft) Box(cx - 40f - wing, top, wing - 40f, 110f) else Box(cx + 80f, top, wing - 40f, 110f)
            part("panel", box.cx, box.cy, i) {
                panel(slant(box, if (onLeft) 36f else -36f), across(box, color, Colors.darken(color, 0.35f)))
                line(box.x, box.bottom + 8f, box.w, 8f, match.team(side).secondary.toInt())
            }
            part("${name}_logo", towards(side, bw / 2 - 40f), top + 55f, i + 1) {
                crest(side, Box.centred(towards(side, bw / 2 - 40f), top + 55f, 140f))
            }
            part("${name}_name", towards(side, 235f), top + 55f, i + 1) {
                text(teamName(side), towards(side, 235f), top + 55f, 46f, textOn(color), maxWidth = wing - 190f)
            }
        }
        part("score", cx, top + 55f) {
            panel(Shape.Poly(listOf(cx, top - 44f, cx + 140f, top + 55f, cx, top + 154f, cx - 140f, top + 55f)), Fill.Solid(Colors.WHITE), edge = accent())
            text(scoreLine(), cx, top + 55f, 68f, Colors.INK, maxWidth = 196f)
        }
        if (competition().isNotBlank()) {
            part("competition", cx, top - 70f, 3) {
                text(competition(), cx, top - 72f, 30f, textColor(), shadow = softShadow())
            }
        }
        status()?.let { label ->
            part("status", cx, top + 200f, 4) {
                panel(slant(Box(cx - 190f, top + 168f, 360f, 52f), 24f), Fill.Solid(accent()))
                text(label, cx, top + 194f, 28f, textOn(accent()), maxWidth = 320f)
            }
        }
    },

    score("score.3d", GraphicStyle.SPORTS_3D, EnterMotion.FLIP, ExitMotion.FLIP, anchorY = 0.72f) {
        val bw = stage.barWidth
        val base = minOf(stage.bottom - 90f, h * 0.8f)
        val depth = 34f
        fun block(box: Box, color: Int) {
            poly(Colors.lighten(color, 0.35f), box.x, box.y, box.x + depth, box.y - depth, box.right + depth, box.y - depth, box.right, box.y)
            poly(Colors.darken(color, 0.45f), box.right, box.y, box.right + depth, box.y - depth, box.right + depth, box.bottom - depth, box.right, box.bottom)
            panel(Shape.Rect(box), down(box, color, Colors.darken(color, 0.2f)))
        }
        // Drawn from left to right, so that each block hides the side of the one before it.
        val sides = if (rtl) listOf(AWAY, HOME) else listOf(HOME, AWAY)
        val nameWidth = bw / 2 - 170f
        val boxes = listOf(
            Box(cx - bw / 2, base - 120f, nameWidth, 120f),
            Box(cx - bw / 2 + nameWidth, base - 170f, 150f, 170f),
            Box(cx - 5f, base - 170f, 150f, 170f),
            Box(cx + 145f, base - 120f, nameWidth, 120f),
        )
        val left = sides[0]
        val right = sides[1]
        part("panel", boxes[0].cx, boxes[0].cy, 0) { block(boxes[0], if (left == HOME) homeColor else awayColor) }
        part("score", boxes[1].cx, boxes[1].cy, 1) {
            block(boxes[1], 0xFFE9ECF2.toInt())
            text(scoreValue(left), boxes[1].cx, boxes[1].cy, 120f, Colors.INK, maxWidth = 130f)
        }
        part("score", boxes[2].cx, boxes[2].cy, 2) {
            block(boxes[2], 0xFFE9ECF2.toInt())
            text(scoreValue(right), boxes[2].cx, boxes[2].cy, 120f, Colors.INK, maxWidth = 130f)
        }
        part("panel", boxes[3].cx, boxes[3].cy, 3) { block(boxes[3], if (right == HOME) homeColor else awayColor) }
        listOf(left to boxes[0], right to boxes[3]).forEach { (side, box) ->
            val name = if (side == HOME) "home" else "away"
            val color = if (side == HOME) homeColor else awayColor
            part("${name}_name", box.cx, box.cy, 2) {
                text(teamName(side), box.cx, box.cy, 48f, textOn(color), maxWidth = box.w - 36f, shadow = softShadow(0.6f))
            }
            part("${name}_logo", box.cx, box.y - 120f, 3) { crest(side, Box.centred(box.cx, box.y - 125f, 165f)) }
        }
        if (competition().isNotBlank()) {
            part("competition", cx, base - 250f, 4) {
                text(competition(), cx, base - 245f, 34f, accent(), maxWidth = 320f, shadow = softShadow())
            }
        }
        status()?.let { label ->
            part("status", cx, base + 48f, 5) {
                panel(Box(cx - 200f, base + 18f, 400f, 56f), panelColor(), 10f)
                text(label, cx, base + 46f, 30f, textColor(), maxWidth = 370f)
            }
        }
    },

    score("score.glass", GraphicStyle.GLASS, EnterMotion.ZOOM_IN, ExitMotion.ZOOM, HoldMotion.FLOAT) {
        val cardW = minOf(stage.barWidth, 940f)
        val box = Box.centred(cx, cy, cardW, 520f)
        part("panel", cx, cy) {
            oval(box.x + 120f, box.y + 70f, 130f, color = Colors.alpha(homeColor, 0.75f), shadow = Shadow(homeColor, 110f))
            oval(box.right - 120f, box.bottom - 70f, 130f, color = Colors.alpha(awayColor, 0.75f), shadow = Shadow(awayColor, 110f))
            panel(Shape.Rect(box, 56f), Fill.Linear(box.x, box.y, box.right, box.bottom, listOf(0x73FFFFFF, 0x26FFFFFF, 0x45FFFFFF)), edge = 0xB3FFFFFF.toInt())
            shape(Shape.Poly(listOf(box.x + 60f, box.y + 6f, box.x + box.w * 0.52f, box.y + 6f, box.x + box.w * 0.2f, box.bottom - 6f, box.x + 20f, box.bottom - 70f)), Fill.Solid(0x14FFFFFF))
        }
        if (competition().isNotBlank()) {
            part("competition", cx, box.y + 62f, 1) {
                text(competition(), cx, box.y + 62f, 36f, textColor(), maxWidth = cardW - 100f, shadow = softShadow(0.7f))
                line(cx - 90f, box.y + 100f, 180f, 3f, 0x80FFFFFF.toInt())
            }
        }
        listOf(HOME to "home", AWAY to "away").forEachIndexed { i, (side, name) ->
            val x = towards(side, cardW / 2 - 160f)
            part("${name}_logo", x, cy - 40f, i + 1) { crest(side, Box.centred(x, cy - 40f, 190f)) }
            part("${name}_name", x, cy + 110f, i + 2) {
                text(teamName(side), x, cy + 110f, 44f, textColor(), maxWidth = 270f, shadow = softShadow(0.7f))
            }
        }
        part("score", cx, cy - 30f, 2) {
            text(scoreLine(), cx, cy - 30f, 140f, textColor(), maxWidth = cardW - 500f, shadow = softShadow())
        }
        status()?.let { label ->
            part("status", cx, box.bottom - 66f, 4) {
                rect(Box(cx - 200f, box.bottom - 98f, 400f, 64f), 0x40FFFFFF, 32f, Stroke(0x80FFFFFF.toInt(), 2f))
                text(label, cx, box.bottom - 66f, 30f, textColor(), maxWidth = 360f)
            }
        }
    },

    score("score.cinema", GraphicStyle.CINEMATIC, EnterMotion.CINEMATIC, ExitMotion.FADE, HoldMotion.DRIFT, backdrop = Backdrop.DIM, durationMs = 5000) {
        val bars = h * 0.09f
        part("panel", cx, cy) {
            rect(Box(-60f, -60f, w + 120f, bars + 60f), Colors.BLACK)
            rect(Box(-60f, h - bars, w + 120f, bars + 60f), Colors.BLACK)
            val flare = Box(0f, cy - 130f, w, 260f)
            shape(Shape.Oval(flare.inset(-w * 0.1f, 95f)), Fill.Radial(cx + sin(time * 0.7f) * w * 0.2f, cy, w * 0.55f, listOf(Colors.alpha(accent(), 0.55f), Colors.CLEAR)))
            val reach = w * 0.42f * easeOut(ramp(time, 0.2f, 1.4f))
            line(cx - reach, cy - 150f, reach * 2, 3f, accent(), glow(accent(), 22f))
            line(cx - reach, cy + 147f, reach * 2, 3f, accent(), glow(accent(), 22f))
        }
        part("score", cx, cy, 1) {
            text(scoreLine(), cx, cy, 230f, textColor(), maxWidth = w - 360f, bold = false, shadow = glow(accent(), 40f, 0.8f))
        }
        listOf(HOME to "home", AWAY to "away").forEachIndexed { i, (side, name) ->
            val x = towards(side, w * 0.25f)
            part("${name}_logo", x, cy - 290f, i + 2) { crest(side, Box.centred(x, cy - 275f, 170f)) }
            part("${name}_name", x, cy + 215f, i + 2) {
                text(teamName(side), x, cy + 215f, 52f, textColor(), maxWidth = w * 0.44f, shadow = softShadow())
            }
        }
        if (competition().isNotBlank()) {
            part("competition", cx, cy - 430f, 4) { text(competition(), cx, maxOf(bars + 60f, cy - 420f), 34f, accent()) }
        }
        status()?.let { label ->
            part("status", cx, cy + 330f, 5) { text(label, cx, minOf(h - bars - 55f, cy + 320f), 38f, accent()) }
        }
    },

    score("score.neon", GraphicStyle.NEON, EnterMotion.FADE, ExitMotion.FADE, HoldMotion.FLICKER, anchorY = 0.5f) {
        val bw = stage.barWidth
        val box = Box.centred(cx, cy, bw, 330f)
        val homeGlow = Colors.bright(homeColor)
        val awayGlow = Colors.bright(awayColor)
        val pulse = 1f + 0.25f * sin(time * 5f)
        part("panel", cx, cy) {
            panel(Shape.Rect(box, 40f), Fill.Solid(0xE6070912.toInt()))
            val leftGlow = if (towards(HOME, 10f) < cx) homeGlow else awayGlow
            val rightGlow = if (leftGlow == homeGlow) awayGlow else homeGlow
            val r = 40f
            for ((color, left) in listOf(leftGlow to true, rightGlow to false)) {
                val x0 = if (left) box.x else cx + 16f
                val x1 = if (left) cx - 16f else box.right
                val light = glow(color, 34f * pulse)
                line(x0 + if (left) r else 0f, box.y - 4f, x1 - x0 - r, 8f, color, light)
                line(x0 + if (left) r else 0f, box.bottom - 4f, x1 - x0 - r, 8f, color, light)
                line(if (left) box.x - 4f else box.right - 4f, box.y + r, 8f, box.h - r * 2, color, light)
                val ax = if (left) box.x else box.right - r * 2
                arc(ax + r, box.y + r, r, if (left) 180f else 270f, 90f, color, 8f, light)
                arc(ax + r, box.bottom - r, r, if (left) 90f else 0f, 90f, color, 8f, light)
            }
        }
        part("score", cx, cy, 1) {
            text(scoreValue(HOME), towards(HOME, 90f), cy - 14f, 170f, Colors.WHITE, shadow = glow(homeGlow, 50f * pulse))
            text(scoreValue(AWAY), towards(AWAY, 90f), cy - 14f, 170f, Colors.WHITE, shadow = glow(awayGlow, 50f * pulse))
            oval(cx, cy - 36f, 10f, color = Colors.WHITE, shadow = glow(Colors.WHITE, 20f))
            oval(cx, cy + 14f, 10f, color = Colors.WHITE, shadow = glow(Colors.WHITE, 20f))
        }
        listOf(HOME to "home", AWAY to "away").forEachIndexed { i, (side, name) ->
            val x = towards(side, bw / 2 - 135f)
            val color = if (side == HOME) homeGlow else awayGlow
            part("${name}_logo", x, cy - 40f, i + 2) {
                ring(x, cy - 40f, 88f, color, 6f, glow(color, 26f))
                crest(side, Box.centred(x, cy - 40f, 118f))
            }
            part("${name}_name", x, cy + 100f, i + 3) {
                text(teamName(side), x, cy + 100f, 40f, Colors.WHITE, maxWidth = 230f, shadow = glow(color, 20f))
            }
        }
        if (competition().isNotBlank()) {
            part("competition", cx, box.y - 60f, 4) { text(competition(), cx, box.y - 58f, 38f, textColor(), shadow = glow(accent(0xFF00E5FF.toInt()), 30f)) }
        }
        status()?.let { label ->
            part("status", cx, box.bottom + 64f, 5) { text(label, cx, box.bottom + 62f, 40f, accent(0xFF00E5FF.toInt()), shadow = glow(accent(0xFF00E5FF.toInt()), 26f)) }
        }
    },

    score("score.minimal", GraphicStyle.MINIMAL, EnterMotion.REVEAL, ExitMotion.REVEAL, from = FromSide.LEFT, anchorY = 0.82f, parts = scoreParts - "panel") {
        val y = minOf(stage.bottom - 130f, h * 0.84f)
        part("score", cx, y - 40f) {
            text(scoreValue(HOME), towards(HOME, 100f), y - 40f, 170f, textColor(), shadow = softShadow())
            text(scoreValue(AWAY), towards(AWAY, 100f), y - 40f, 170f, textColor(), shadow = softShadow())
            line(cx - 2.5f, y - 120f, 5f, 160f, textColor(), softShadow())
        }
        listOf(HOME to "home", AWAY to "away").forEachIndexed { i, (side, name) ->
            val x = towards(side, 330f)
            val color = if (side == HOME) homeColor else awayColor
            part("${name}_name", x, y - 40f, i + 1) {
                text(teamName(side), x, y - 40f, 54f, textColor(), maxWidth = 270f, shadow = softShadow())
                line(x - 90f, y + 12f, 180f, 10f, color)
            }
            part("${name}_logo", towards(side, 100f), y - 200f, i + 2) {
                crest(side, Box.centred(towards(side, 100f), y - 200f, 100f))
            }
        }
        part("competition", cx, y + 80f, 3) { text(competition(), cx, y + 80f, 32f, textColor(), shadow = softShadow()) }
        status()?.let { label ->
            part("status", cx, y + 135f, 4) { text(label, cx, y + 135f, 30f, accent(), shadow = softShadow()) }
        }
    },

    score("score.arabic", GraphicStyle.ARABIC, EnterMotion.BOUNCE, ExitMotion.ZOOM, HoldMotion.SHINE) {
        val gold = accent()
        val deep = panelColor(0xFF0B3B3C.toInt())
        val bw = stage.barWidth
        fun star(radius: Float, turn: Float): List<Float> = (0 until 16).flatMap { i ->
            val angle = i / 16f * (PI * 2).toFloat() + turn
            val r = if (i % 2 == 0) radius else radius * 0.82f
            listOf(cx + cos(angle) * r, cy + sin(angle) * r)
        }
        listOf(HOME to "home", AWAY to "away").forEachIndexed { i, (side, name) ->
            val onLeft = towards(side, 100f) < cx
            val way = if (onLeft) -1f else 1f
            val color = if (side == HOME) homeColor else awayColor
            val end = cx + way * bw / 2
            part("panel", cx + way * bw / 4, cy, i) {
                val banner = listOf(cx, cy - 78f, end - way * 50f, cy - 78f, end, cy, end - way * 50f, cy + 78f, cx, cy + 78f)
                panel(Shape.Poly(banner), Fill.Linear(cx, cy, end, cy, listOf(deep, color)), edge = gold)
                line(minOf(cx, end - way * 60f), cy - 62f, bw / 2 - 60f, 3f, gold)
                line(minOf(cx, end - way * 60f), cy + 59f, bw / 2 - 60f, 3f, gold)
            }
            val x = cx + way * (bw / 4 + 70f)
            part("${name}_name", x, cy, i + 1) {
                text(teamName(side), x, cy, 52f, textColor(), maxWidth = bw / 2 - 215f, shadow = softShadow(0.6f))
            }
            part("${name}_logo", x, cy - 190f, i + 2) { crest(side, Box.centred(x, cy - 180f, 160f)) }
        }
        part("score", cx, cy, 1) {
            shape(Shape.Poly(star(190f, time * 0.15f)), Fill.Solid(gold), shadow = softShadow())
            shape(Shape.Poly(star(166f, time * 0.15f)), Fill.Solid(deep))
            ring(cx, cy, 122f, gold, 4f)
            text(scoreLine(), cx, cy, 90f, textColor(), maxWidth = 226f)
        }
        if (competition().isNotBlank()) {
            part("competition", cx, cy - 260f, 3) {
                val y = cy - 290f
                text(competition(), cx, y, 40f, gold, maxWidth = 460f, shadow = softShadow())
                for (way in listOf(-1f, 1f)) {
                    val x = cx + way * 270f
                    poly(gold, x, y - 12f, x + 12f, y, x, y + 12f, x - 12f, y)
                    line(if (way < 0) x - 130f else x + 20f, y - 1.5f, 110f, 3f, gold)
                }
            }
        }
        status()?.let { label ->
            part("status", cx, cy + 260f, 4) {
                panel(Box(cx - 220f, cy + 228f, 440f, 66f), deep, 33f, edge = gold)
                text(label, cx, cy + 261f, 32f, gold, maxWidth = 390f)
            }
        }
    },

    score("score.split", GraphicStyle.DYNAMIC, EnterMotion.BLUR, ExitMotion.BLUR, from = FromSide.LEFT, durationMs = 3500) {
        val stacked = stage.portrait
        val first = if (rtl) AWAY else HOME
        val second = if (first == HOME) AWAY else HOME
        fun colorOf(side: TeamSide) = if (side == HOME) homeColor else awayColor
        val lean = if (stacked) 90f else 130f
        part("panel", cx, cy) {
            // In a tall frame the first half is the top one; otherwise it is the left one.
            val top = if (stacked) HOME else first
            val bottom = if (stacked) AWAY else second
            if (stacked) {
                poly(colorOf(top), 0f, 0f, w, 0f, w, cy - lean, 0f, cy + lean)
                poly(colorOf(bottom), 0f, cy + lean, w, cy - lean, w, h, 0f, h)
                poly(Colors.WHITE, 0f, cy + lean - 9f, w, cy - lean - 9f, w, cy - lean + 9f, 0f, cy + lean + 9f)
            } else {
                poly(colorOf(top), 0f, 0f, cx + lean, 0f, cx - lean, h, 0f, h)
                poly(colorOf(bottom), cx + lean, 0f, w, 0f, w, h, cx - lean, h)
                poly(Colors.WHITE, cx + lean - 9f, 0f, cx + lean + 9f, 0f, cx - lean + 9f, h, cx - lean - 9f, h)
            }
        }
        val places = if (stacked) {
            listOf(HOME to (cx to h * 0.25f), AWAY to (cx to h * 0.7f))
        } else {
            listOf(first to (w * 0.23f to cy - 60f), second to (w * 0.77f to cy - 60f))
        }
        places.forEachIndexed { i, (side, at) ->
            val (x, y) = at
            val name = if (side == HOME) "home" else "away"
            val ink = textOn(colorOf(side))
            val tight = stacked && h < 1500f
            val unit = if (stacked) 0.8f else 1f
            if (!tight) part("${name}_logo", x, y - 90f, i + 1) { crest(side, Box.centred(x, y - 90f, 250f * unit)) }
            val nameY = y + 85f * unit - (if (tight) 70f else 0f)
            val scoreY = y + 240f * unit - (if (tight) 90f else 0f)
            part("${name}_name", x, nameY, i + 2) { text(teamName(side), x, nameY, 64f, ink, maxWidth = if (stacked) w - 80f else w * 0.4f) }
            part("score", x, scoreY, i + 3) { text(scoreValue(side), x, scoreY, 240f * unit, ink, shadow = softShadow()) }
        }
        part("status", cx, cy, 4) {
            val label = status() ?: word(Word.VERSUS)
            oval(cx, cy, 105f, color = panelColor(), stroke = Stroke(Colors.WHITE, 8f), shadow = softShadow())
            text(label, cx, cy, 52f, textColor(), maxWidth = 180f)
        }
        if (competition().isNotBlank()) {
            part("competition", cx, stage.top + 30f, 5) {
                panel(Box(cx - 250f, stage.top - 4f, 500f, 64f), panelColor(), 32f)
                text(competition(), cx, stage.top + 28f, 30f, textColor(), maxWidth = 450f)
            }
        }
    },

    score("score.premium", GraphicStyle.DARK, EnterMotion.STAGGER, ExitMotion.STAGGER, anchorY = 0.78f) {
        val gold = accent()
        val cardW = minOf(stage.barWidth, 860f)
        val rowH = 118f
        val bottom = minOf(stage.bottom - 30f, h * 0.9f)
        val top = bottom - rowH * 2 - 90f
        val box = Box(cx - cardW / 2, top, cardW, rowH * 2 + 90f)
        part("panel", cx, box.cy, 0) {
            panel(Shape.Rect(box, 6f), down(box, panelColor(0xFF17150F.toInt()), 0xFF060606.toInt()))
            line(box.x, box.y, box.w, 4f, gold)
            line(box.x, box.bottom - 4f, box.w, 4f, gold)
        }
        val label = status()
        part("competition", cx, top + 42f, 1) {
            val x = if (label == null) cx else towards(HOME, cardW / 4)
            text(competition().ifBlank { word(Word.RESULT) }, x, top + 42f, 30f, gold, maxWidth = if (label == null) cardW - 60f else cardW / 2 - 40f)
        }
        label?.let {
            part("status", cx, top + 42f, 1) {
                val x = towards(AWAY, cardW / 4)
                rect(Box.centred(x, top + 42f, cardW / 2 - 60f, 52f), gold, 4f)
                text(it, x, top + 42f, 28f, Colors.INK, maxWidth = cardW / 2 - 90f)
            }
        }
        val start = if (rtl) box.right else box.x
        val way = if (rtl) -1f else 1f
        listOf(HOME to "home", AWAY to "away").forEachIndexed { i, (side, name) ->
            val y = top + 84f + rowH * i + rowH / 2
            val color = if (side == HOME) homeColor else awayColor
            part("panel", cx, y, i + 2) {
                line(box.x + 30f, y - rowH / 2, box.w - 60f, 2f, 0x33F2C14E)
                rect(Box.centred(start + way * 8f, y, 16f, rowH - 24f), color)
            }
            part("${name}_logo", start + way * 90f, y, i + 2) { crest(side, Box.centred(start + way * 90f, y, 90f)) }
            part("${name}_name", cx, y, i + 3) {
                text(teamName(side), start + way * 165f, y, 52f, textColor(), anchor = if (rtl) Anchor.RIGHT else Anchor.LEFT, maxWidth = cardW - 340f)
            }
            part("score", start + way * (cardW - 80f), y, i + 3) {
                val x = start + way * (cardW - 80f)
                shape(Shape.Rect(Box.centred(x, y, 112f, 92f), 8f), down(Box.centred(x, y, 112f, 92f), 0xFFFFE9A8.toInt(), gold))
                text(scoreValue(side), x, y, 68f, Colors.INK, maxWidth = 96f)
            }
        }
    },

    score(
        "score.aggregate", GraphicStyle.EDITORIAL, EnterMotion.SLIDE, ExitMotion.FADE,
        parts = listOf("panel", "title", "home_logo", "away_logo", "home_name", "away_name", "score"),
        uses = setOf(Uses.COUNTER), durationMs = 5000,
    ) {
        val cardW = minOf(stage.barWidth, 960f)
        val box = Box.centred(cx, cy, cardW, 470f)
        part("panel", cx, cy) {
            panel(box, panelColor(0xFFF4F5F7.toInt()), 28f)
            rect(Box(box.x, box.y, box.w, 96f), accent(0xFF111827.toInt()), 28f)
            rect(Box(box.x, box.y + 60f, box.w, 36f), accent(0xFF111827.toInt()))
        }
        val headInk = Colors.on(accent(0xFF111827.toInt()))
        part("title", cx, box.y + 48f, 1) {
            text(competition().ifBlank { word(Word.AGGREGATE) }, cx, box.y + 48f, 38f, headInk, maxWidth = box.w - 60f)
        }
        val ink = textColor(Colors.on(panelColor(0xFFF4F5F7.toInt())))
        val way = if (rtl) -1f else 1f
        val start = if (rtl) box.right else box.x
        val columns = listOf(cardW - 330f, cardW - 205f, cardW - 72f).map { start + way * it }
        listOf(Word.FIRST_LEG, Word.SECOND_LEG, Word.AGGREGATE).forEachIndexed { i, label ->
            part("score", columns[i], box.y + 150f, 2) { text(word(label), columns[i], box.y + 146f, 28f, Colors.alpha(ink, 0.65f), maxWidth = 118f) }
        }
        listOf(HOME to "home", AWAY to "away").forEachIndexed { i, (side, name) ->
            val y = box.y + 245f + i * 140f
            val color = if (side == HOME) homeColor else awayColor
            val leg = if (side == HOME) match.firstLegHome else match.firstLegAway
            val now = spec.texts[if (side == HOME) TextField.HOME_SCORE else TextField.AWAY_SCORE]?.toIntOrNull() ?: match.team(side).score
            part("panel", cx, y, i + 2) { line(box.x + 24f, y - 70f, box.w - 48f, 3f, Colors.alpha(ink, 0.15f)) }
            part("${name}_logo", start + way * 80f, y, i + 2) { crest(side, Box.centred(start + way * 80f, y, 100f)) }
            part("${name}_name", start + way * 250f, y, i + 2) {
                text(teamName(side), start + way * 150f, y, 46f, ink, anchor = if (rtl) Anchor.RIGHT else Anchor.LEFT, maxWidth = cardW - 550f)
            }
            part("score", columns[1], y, i + 3) {
                text(leg.toString(), columns[0], y, 56f, ink)
                text(now.toString(), columns[1], y, 56f, ink)
                rect(Box.centred(columns[2], y, 108f, 96f), color, 16f)
                text(counted(leg + now).toString(), columns[2], y, 64f, Colors.on(color), maxWidth = 96f)
            }
        }
    },

    score(
        "score.penalties", GraphicStyle.BROADCAST, EnterMotion.SLIDE, ExitMotion.SLIDE, anchorY = 0.8f,
        parts = listOf("panel", "title", "home_logo", "away_logo", "home_name", "away_name", "score", "stats"),
        uses = emptySet(), texts = listOf(TextField.HOME_NAME, TextField.AWAY_NAME, TextField.TITLE),
        durationMs = 6000,
    ) {
        val cardW = minOf(stage.barWidth, 960f)
        val bottom = minOf(stage.bottom - 20f, h * 0.9f)
        val box = Box(cx - cardW / 2, bottom - 360f, cardW, 360f)
        part("panel", cx, box.cy) { panel(box, panelColor(), 24f) }
        part("title", cx, box.y + 48f, 1) {
            rect(Box(cx - 210f, box.y + 20f, 420f, 60f), accent(), 30f)
            text(said(TextField.TITLE, word(Word.PENALTIES)), cx, box.y + 50f, 32f, textOn(accent()), maxWidth = 380f)
        }
        val way = if (rtl) -1f else 1f
        val start = if (rtl) box.right else box.x
        val kicks = maxOf(5, match.penaltiesHome.length, match.penaltiesAway.length).coerceAtMost(12)
        val room = cardW - 450f
        val gap = minOf(62f, room / kicks)
        listOf(HOME to "home", AWAY to "away").forEachIndexed { i, (side, name) ->
            val y = box.y + 160f + i * 125f
            val results = if (side == HOME) match.penaltiesHome else match.penaltiesAway
            // The kicks appear one by one, in the order they were taken, team after team.
            val shown = results.indices.count { time > 0.8f + (it * 2 + i) * 0.22f }
            part("${name}_logo", start + way * 66f, y, i + 1) { crest(side, Box.centred(start + way * 66f, y, 86f)) }
            part("${name}_name", start + way * 200f, y, i + 1) {
                text(teamShort(side), start + way * 122f, y, 40f, textColor(), anchor = if (rtl) Anchor.RIGHT else Anchor.LEFT, maxWidth = 190f)
            }
            part("stats", start + way * (330f + room / 2), y, i + 2) {
                for (k in 0 until kicks) {
                    val x = start + way * (338f + gap * k)
                    val result = if (k < shown) results[k] else ' '
                    val radius = minOf(23f, gap * 0.38f)
                    when (result) {
                        'o' -> oval(x, y, radius, color = Colors.GREEN, shadow = glow(Colors.GREEN, 14f))
                        'x' -> {
                            oval(x, y, radius, color = Colors.RED)
                            group(rotate = 45f, pivotX = x, pivotY = y) {
                                line(x - radius * 0.6f, y - 3f, radius * 1.2f, 6f, Colors.WHITE)
                                line(x - 3f, y - radius * 0.6f, 6f, radius * 1.2f, Colors.WHITE)
                            }
                        }
                        else -> ring(x, y, radius - 2f, 0x66FFFFFF, 4f)
                    }
                }
            }
            part("score", start + way * (cardW - 66f), y, i + 3) {
                val x = start + way * (cardW - 66f)
                rect(Box.centred(x, y, 96f, 90f), if (side == HOME) homeColor else awayColor, 14f)
                text(results.take(shown).count { it == 'o' }.toString(), x, y, 60f, Colors.on(if (side == HOME) homeColor else awayColor))
            }
        }
    },
)
