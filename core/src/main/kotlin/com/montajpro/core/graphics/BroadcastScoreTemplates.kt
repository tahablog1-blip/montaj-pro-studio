package com.montajpro.core.graphics

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Score boards in the manner of television: curved wings, metal capsules, a raised tab in the middle
 * and round badges at the ends. None of them carries a match clock; the raised tab holds words
 * (the title typed, else the state of play, else the competition).
 */

private val HOME = TeamSide.HOME
private val AWAY = TeamSide.AWAY

private const val MAROON = 0xFF9B1C46.toInt()
private const val MAROON_DEEP = 0xFF6F1233.toInt()
private const val SILVER_LIGHT = 0xFFF1F2F4.toInt()
private const val SILVER = 0xFFC9CCD1.toInt()
private const val SILVER_DEEP = 0xFF9DA1A8.toInt()
private const val NAVY = 0xFF171D33.toInt()
private const val CURVE_STEPS = 18

private val texts = listOf(
    TextField.HOME_NAME, TextField.AWAY_NAME, TextField.HOME_SCORE, TextField.AWAY_SCORE,
    TextField.TITLE, TextField.COMPETITION,
)

private val withLogos = listOf("panel", "home_logo", "away_logo", "home_name", "away_name", "score", "title")
private val namesOnly = listOf("panel", "home_name", "away_name", "score", "title")

private fun board(
    id: String,
    style: GraphicStyle,
    enter: EnterMotion,
    exit: ExitMotion,
    hold: HoldMotion = HoldMotion.NONE,
    logos: Boolean = true,
    extraTexts: List<TextField> = emptyList(),
    extraParts: List<String> = emptyList(),
    draw: Painter.() -> Unit,
) = GraphicTemplate(
    id, GraphicCategory.SCORE, style, enter, exit, hold, FromSide.BOTTOM, Backdrop.NONE, 4000, 0.5f, 0.84f,
    setOf(Uses.STATUS, Uses.COUNTER), texts + extraTexts,
    if (logos) listOf(PictureSlot.HOME_LOGO, PictureSlot.AWAY_LOGO) else emptyList(),
    (if (logos) withLogos else namesOnly) + extraParts, draw,
)

/** The words of the raised tab. */
private fun Painter.headline(): String =
    said(TextField.TITLE, status() ?: competition().ifBlank { word(Word.RESULT) })

private fun deeper(color: Int): Int = Colors.mix(color, Colors.BLACK, 0.28f)

/** A band whose far-left top corner and far-right bottom corner sweep round. */
private fun swoosh(x0: Float, x1: Float, top: Float, bottom: Float, reach: Float): Shape {
    val height = bottom - top
    val points = ArrayList<Float>()
    for (i in 0..CURVE_STEPS) {
        val t = i / CURVE_STEPS.toFloat() * (PI.toFloat() / 2)
        points.add(x0 + reach * (1 - cos(t)))
        points.add(bottom - height * sin(t))
    }
    for (i in 0..CURVE_STEPS) {
        val t = i / CURVE_STEPS.toFloat() * (PI.toFloat() / 2)
        points.add(x1 - reach * (1 - cos(t)))
        points.add(top + height * sin(t))
    }
    return Shape.Poly(points)
}

/** A band with a flat top whose two bottom corners sweep round, like a shallow bowl. */
private fun bowl(x0: Float, x1: Float, top: Float, bottom: Float, reach: Float, reachRight: Float = reach): Shape {
    val height = bottom - top
    val points = arrayListOf(x0, top, x1, top)
    for (i in 0..CURVE_STEPS) {
        val t = i / CURVE_STEPS.toFloat() * (PI.toFloat() / 2)
        points.add(x1 - reachRight * (1 - cos(t)))
        points.add(top + height * sin(t))
    }
    for (i in CURVE_STEPS downTo 0) {
        val t = i / CURVE_STEPS.toFloat() * (PI.toFloat() / 2)
        points.add(x0 + reach * (1 - cos(t)))
        points.add(top + height * sin(t))
    }
    return Shape.Poly(points)
}

/** A four-sided shape centred on [cx] with its own width at the top and at the bottom. */
private fun trapezoid(cx: Float, top: Float, bottom: Float, topWidth: Float, bottomWidth: Float): Shape = Shape.Poly(
    listOf(
        cx - topWidth / 2, top, cx + topWidth / 2, top,
        cx + bottomWidth / 2, bottom, cx - bottomWidth / 2, bottom,
    ),
)

private fun Painter.diamonds(x: Float, y: Float, color: Int) {
    for (i in -4..4) {
        val size = if (i == 0) 11f else 8f - kotlin.math.abs(i) * 0.8f
        val at = x + i * 22f
        poly(color, at - size, y, at, y - size, at + size, y, at, y + size)
    }
}

/** Both figures with a colon of two dots between them, each team's figure on its own side. */
private fun Painter.colonScore(y: Float, size: Float, color: Int, apart: Float = 62f) {
    text(scoreValue(HOME), towards(HOME, apart), y, size, color, maxWidth = apart * 1.5f)
    text(scoreValue(AWAY), towards(AWAY, apart), y, size, color, maxWidth = apart * 1.5f)
    oval(cx, y - size * 0.16f, size * 0.07f, color = color)
    oval(cx, y + size * 0.18f, size * 0.07f, color = color)
}

/**
 * A round badge for a team: its picture when one has been chosen (a flag fills the circle, a crest
 * with a clear ground sits inside it), and a plain disc with the team's initial until then.
 */
private fun Painter.badge(side: TeamSide, x: Float, y: Float, diameter: Float, rim: Int) {
    val sized = Box.centred(x, y, diameter * spec.logoScalePercent / 100f)
    val radius = sized.w / 2
    oval(x, y, radius + 5f, color = rim, shadow = softShadow(0.6f))
    val path = picture(if (side == HOME) PictureSlot.HOME_LOGO else PictureSlot.AWAY_LOGO)
    if (path.isNotEmpty()) {
        oval(x, y, radius, color = Colors.WHITE)
        add(ImageNode(path, sized, circle = true, cover = true, badge = true))
        return
    }
    val color = if (side == HOME) homeColor else awayColor
    val trim = match.team(side).secondary.toInt()
    oval(x, y, radius, color = color)
    group(clip = Shape.Oval(sized)) { rect(Box(sized.x, y + radius * 0.34f, sized.w, radius * 0.3f), trim) }
    val initial = teamName(side).trim().removePrefix("ال").take(1).uppercase()
    text(initial, x, y - radius * 0.12f, radius * 0.95f, Colors.on(color), maxWidth = radius * 1.4f)
}

internal val BROADCAST_SCORE_TEMPLATES: List<GraphicTemplate> = listOf(
    // Curved wings in one deep colour, a raised tab and a row of small diamonds.
    board("score.wings", GraphicStyle.BROADCAST, EnterMotion.SLIDE, ExitMotion.SLIDE, HoldMotion.SHINE) {
        val bw = stage.barWidth
        val top = stage.bottom - 200f
        val bottom = top + 150f
        val main = panelColor(MAROON)
        val deep = deeper(main)
        val ink = textColor()
        val left = cx - bw / 2
        val right = cx + bw / 2
        part("panel", cx, top + 75f) {
            panel(swoosh(left - 18f, right + 18f, top, bottom, 150f), Fill.Solid(deeper(deep)))
            panel(swoosh(left - 2f, right + 2f, top, bottom, 142f), Fill.Solid(Colors.WHITE), lifted = false)
            val body = Box(left + 14f, top, bw - 28f, bottom - top)
            panel(swoosh(body.x, body.right, top, bottom, 132f), down(body, main, deep), lifted = false)
        }
        part("title", cx, top - 6f, 1) {
            shape(trapezoid(cx, top - 56f, top, 330f, 440f), Fill.Solid(deep))
            shape(trapezoid(cx, top - 1f, top + 36f, 330f, 250f), Fill.Solid(deep))
            text(headline(), cx, top - 10f, 38f, ink, maxWidth = 300f)
        }
        part("score", cx, top + 84f, 2) {
            colonScore(top + 82f, 84f, ink)
            diamonds(cx, top + 132f, accent(Colors.alpha(Colors.WHITE, 0.55f)))
        }
        listOf(HOME to "home", AWAY to "away").forEachIndexed { i, (side, name) ->
            val badgeAt = towards(side, bw / 2 - 118f)
            part("${name}_logo", badgeAt, top + 78f, i + 1) { badge(side, badgeAt, top + 78f, 96f, Colors.WHITE) }
            val inner = 132f
            val room = (bw / 2 - 186f - inner).coerceAtLeast(90f)
            val at = towards(side, inner + room / 2)
            part("${name}_name", at, top + 78f, i + 2) { text(teamShort(side), at, top + 78f, 56f, ink, maxWidth = room) }
        }
    },

    // A silver capsule holding a deep red middle, badges in the silver ends.
    board("score.capsule", GraphicStyle.BROADCAST, EnterMotion.ZOOM_IN, ExitMotion.FADE, HoldMotion.SHINE) {
        val bw = stage.barWidth
        val top = stage.bottom - 180f
        val height = 124f
        val mid = top + height / 2
        val outer = Box(cx - bw / 2, top, bw, height)
        val main = panelColor(MAROON)
        val inner = Box(cx - bw / 2 + 132f, top, bw - 264f, height)
        part("panel", cx, mid) {
            panel(Shape.Rect(outer, height / 2), down(outer, SILVER_LIGHT, SILVER_DEEP))
            panel(Shape.Rect(inner), down(inner, main, deeper(main)), lifted = false)
        }
        part("title", cx, top - 24f, 1) {
            val box = Box(cx - 220f, top - 54f, 440f, 54f)
            shape(trapezoid(cx, top - 54f, top, 340f, 450f), down(box, SILVER_LIGHT, SILVER))
            text(headline(), cx, top - 27f, 36f, accent(MAROON_DEEP), maxWidth = 310f)
        }
        part("score", cx, mid, 2) {
            colonScore(mid - 8f, 76f, textColor())
            diamonds(cx, top + height - 18f, Colors.alpha(Colors.WHITE, 0.4f))
        }
        listOf(HOME to "home", AWAY to "away").forEachIndexed { i, (side, name) ->
            val badgeAt = towards(side, bw / 2 - 66f)
            part("${name}_logo", badgeAt, mid, i + 1) { badge(side, badgeAt, mid, 92f, SILVER_DEEP) }
            val room = (bw / 2 - 132f - 140f).coerceAtLeast(90f)
            val at = towards(side, 128f + room / 2)
            part("${name}_name", at, mid, i + 2) { text(teamShort(side), at, mid, 56f, textColor(), maxWidth = room) }
        }
    },

    // Brushed silver under a dark rail, two rounded boxes for the figures.
    board("score.chrome", GraphicStyle.SPORTS_3D, EnterMotion.STAGGER, ExitMotion.SLIDE, HoldMotion.SHINE) {
        val bw = stage.barWidth
        val top = stage.bottom - 186f
        val height = 126f
        val mid = top + height / 2
        val box = Box(cx - bw / 2, top, bw, height)
        val boxColor = accent(0xFF1F6C84.toInt())
        val ink = textColor(0xFF22262B.toInt())
        part("panel", cx, mid) {
            panel(Shape.Rect(box, 34f), down(box, panelColor(SILVER_LIGHT), Colors.mix(panelColor(SILVER_LIGHT), Colors.BLACK, 0.25f)))
            rect(Box(box.x - 10f, top - 14f, box.w + 20f, 18f), 0xFF2C3036.toInt(), 9f)
        }
        part("title", cx, top - 44f, 1) {
            val tab = Box(cx - 200f, top - 70f, 400f, 56f)
            shape(Shape.Rect(tab, 18f), down(tab, SILVER_LIGHT, SILVER))
            text(headline(), cx, top - 42f, 32f, 0xFF22262B.toInt(), maxWidth = 270f)
            poly(Colors.GREEN, cx - 172f, top - 32f, cx - 158f, top - 54f, cx - 144f, top - 32f)
            poly(Colors.RED, cx + 144f, top - 52f, cx + 158f, top - 30f, cx + 172f, top - 52f)
        }
        listOf(HOME to "home", AWAY to "away").forEachIndexed { i, (side, name) ->
            val x = towards(side, 76f)
            part("score", x, mid, 2) {
                val cell = Box(x - 66f, top + 4f, 132f, height - 12f)
                // Each box sweeps round on its outer side only.
                val sweep = if (x < cx) bowl(cell.x, cell.right, cell.y, cell.bottom, 58f, 0f)
                else bowl(cell.x, cell.right, cell.y, cell.bottom, 0f, 58f)
                shape(sweep, down(cell, boxColor, deeper(boxColor)))
                text(scoreValue(side), x, mid - 3f, 78f, Colors.on(boxColor), maxWidth = 112f)
            }
            val badgeAt = towards(side, bw / 2 - 68f)
            part("${name}_logo", badgeAt, mid, i + 1) { badge(side, badgeAt, mid, 80f, Colors.WHITE) }
            val room = (bw / 2 - 150f - 124f).coerceAtLeast(90f)
            val at = towards(side, 152f + room / 2)
            part("${name}_name", at, mid, i + 2) { text(teamName(side), at, mid, 46f, ink, maxWidth = room) }
        }
    },

    // Leaning slabs for the names around a six-sided figure.
    board("score.hex", GraphicStyle.EDITORIAL, EnterMotion.REVEAL, ExitMotion.REVEAL, logos = false) {
        val bw = stage.barWidth
        val top = stage.bottom - 150f
        val mid = top + 54f
        val slab = panelColor(0xFF93A6B8.toInt())
        val blue = accent(0xFF2A2FA0.toInt())
        val blueEnd = Colors.mix(blue, 0xFF2090E0.toInt(), 0.7f)
        listOf(HOME, AWAY).forEach { side ->
            val out = if (towards(side, 1f) > cx) 1f else -1f
            part("panel", cx + out * bw / 4, mid) {
                val far = cx + out * bw / 2
                panel(
                    Shape.Poly(listOf(far, mid - 42f, cx + out * 110f, mid - 42f, cx + out * 110f, mid + 42f, far - out * 36f, mid + 42f)),
                    Fill.Solid(slab),
                )
                poly(NAVY, cx + out * 105f, mid - 54f, cx + out * 178f, mid - 54f, cx + out * 128f, mid + 66f, cx + out * 105f, mid + 66f)
            }
        }
        part("title", cx, top - 30f, 1) {
            shape(trapezoid(cx, top - 62f, top - 4f, 270f, 306f), Fill.Solid(slab))
            text(headline(), cx, top - 34f, 34f, textColor(), maxWidth = 250f)
        }
        part("score", cx, mid, 2) {
            val hex = Box(cx - 156f, mid - 66f, 312f, 132f)
            panel(
                Shape.Poly(
                    listOf(
                        hex.x, mid, hex.x + 44f, hex.y, hex.right - 44f, hex.y,
                        hex.right, mid, hex.right - 44f, hex.bottom, hex.x + 44f, hex.bottom,
                    ),
                ),
                across(hex, blue, blueEnd),
            )
            text(scoreLine(), cx, mid, 84f, textColor(), maxWidth = 240f)
        }
        listOf(HOME to "home", AWAY to "away").forEachIndexed { i, (side, name) ->
            val room = (bw / 2 - 232f).coerceAtLeast(110f)
            val at = towards(side, 184f + room / 2)
            part("${name}_name", at, mid, i + 1) { text(teamName(side), at, mid, 52f, textColor(), maxWidth = room) }
        }
    },

    // Rounded bowls of colour at both ends of a light bar, a tapered middle and a box below.
    board(
        "score.crescent", GraphicStyle.DYNAMIC, EnterMotion.BOUNCE, ExitMotion.SLIDE,
        extraTexts = listOf(TextField.SUBTITLE), extraParts = listOf("status"),
    ) {
        val bw = stage.barWidth
        val top = stage.bottom - 270f
        val bottom = top + 132f
        val mid = (top + bottom) / 2
        val blue = accent(0xFF12648F.toInt())
        val light = panelColor(0xFFECEBE9.toInt())
        val ink = textColor(0xFF3C4045.toInt())
        val half = bw / 2
        part("title", cx, top - 44f) {
            rect(Box(cx - 210f, top - 92f, 420f, 130f), blue, 38f, shadow = softShadow())
            text(headline(), cx, top - 46f, 54f, Colors.on(blue), maxWidth = 380f)
        }
        val below = said(TextField.SUBTITLE, "")
        if (below.isNotBlank()) {
            part("status", cx, bottom + 56f, 3) {
                rect(Box(cx - 132f, bottom - 40f, 264f, 142f), 0xFFC21D47.toInt(), 38f, shadow = softShadow())
                text(below, cx, bottom + 52f, 62f, Colors.WHITE, maxWidth = 230f)
            }
        }
        part("panel", cx, mid) {
            panel(bowl(cx - half, cx + half, top, bottom, 140f), Fill.Solid(0xFF77838C.toInt()))
            val leftSide = if (towards(HOME, 1f) < cx) HOME else AWAY
            val leftColor = if (leftSide == HOME) homeColor else awayColor
            val rightColor = if (leftSide == HOME) awayColor else homeColor
            val inner = bowl(cx - half + 30f, cx + half - 30f, top, bottom, 128f)
            group(clip = inner) {
                rect(Box(cx - half, top, half, bottom - top), leftColor)
                rect(Box(cx, top, half, bottom - top), rightColor)
            }
            panel(bowl(cx - half + 150f, cx + half - 150f, top, bottom, 116f), Fill.Solid(Colors.mix(light, Colors.BLACK, 0.16f)), lifted = false)
            panel(bowl(cx - half + 176f, cx + half - 176f, top, bottom - 16f, 104f), Fill.Solid(light), lifted = false)
        }
        part("score", cx, mid, 2) {
            val core = Box(cx - 176f, top - 5f, 352f, bottom - top + 10f)
            shape(trapezoid(cx, core.y, core.bottom, 352f, 232f), down(core, blue, deeper(blue)))
            colonScore(mid, 96f, Colors.on(blue), apart = 66f)
        }
        listOf(HOME to "home", AWAY to "away").forEachIndexed { i, (side, name) ->
            val badgeAt = towards(side, half - 94f)
            part("${name}_logo", badgeAt, mid - 8f, i + 1) { badge(side, badgeAt, mid - 8f, 74f, Colors.WHITE) }
            val room = (half - 176f - 206f).coerceAtLeast(96f)
            val at = towards(side, 170f + room / 2)
            part("${name}_name", at, mid - 6f, i + 2) { text(teamShort(side), at, mid - 6f, 58f, ink, maxWidth = room) }
        }
    },

    // Dark blocks: names in two long bars, the figures stacked in the middle.
    board("score.stack", GraphicStyle.DARK, EnterMotion.STAGGER, ExitMotion.STAGGER, logos = false) {
        val bw = stage.barWidth
        val top = stage.bottom - 250f
        val dark = panelColor(NAVY)
        val ink = textColor()
        val rowTop = top + 62f
        val rowBottom = rowTop + 84f
        val mid = (rowTop + rowBottom) / 2
        part("panel", cx, mid) {
            listOf(HOME, AWAY).forEach { side ->
                val out = if (towards(side, 1f) > cx) 1f else -1f
                val color = if (side == HOME) homeColor else awayColor
                val far = cx + out * bw / 2
                panel(Box(minOf(cx + out * 90f, far), rowTop, bw / 2 - 90f, 84f), dark, 4f)
                line(if (out > 0) far - 14f else far, rowTop, 14f, 84f, color)
                line(cx + out * 150f - 50f, rowBottom - 5f, 100f, 5f, color)
            }
        }
        part("title", cx, top + 27f, 1) {
            panel(Box(cx - 130f, top, 260f, 56f), dark, 4f)
            text(headline(), cx, top + 28f, 32f, ink, maxWidth = 236f)
        }
        part("score", cx, mid, 2) {
            panel(Box(cx - 82f, rowTop - 2f, 164f, 108f), dark, 4f)
            text(word(Word.VERSUS), cx, mid + 10f, 58f, accent(Colors.WHITE), maxWidth = 140f)
            panel(Box(cx - 150f, rowTop + 112f, 300f, 96f), dark, 4f)
            text(scoreLine(), cx, rowTop + 161f, 72f, ink, maxWidth = 270f)
        }
        listOf(HOME to "home", AWAY to "away").forEachIndexed { i, (side, name) ->
            val room = (bw / 2 - 150f).coerceAtLeast(110f)
            val at = towards(side, 96f + room / 2)
            part("${name}_name", at, mid, i + 1) { text(teamName(side), at, mid, 46f, ink, maxWidth = room) }
        }
    },
)
