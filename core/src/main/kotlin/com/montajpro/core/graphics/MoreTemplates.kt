package com.montajpro.core.graphics

import kotlin.math.cos
import kotlin.math.sin

/* Frosted glass and modern Arabic: designs of those two looks for events, players and figures. */

/** A pane of glass over two soft colours. The video behind it is tinted, not blurred. */
private fun Painter.pane(box: Box, radius: Float, first: Int, second: Int) {
    val drift = sin(time * 0.8f) * 26f
    oval(box.x + box.w * 0.18f + drift, box.y + box.h * 0.16f, minOf(box.w, box.h) * 0.2f, color = Colors.alpha(first, 0.7f), shadow = Shadow(first, 100f))
    oval(box.right - box.w * 0.18f - drift, box.bottom - box.h * 0.16f, minOf(box.w, box.h) * 0.2f, color = Colors.alpha(second, 0.7f), shadow = Shadow(second, 100f))
    panel(
        Shape.Rect(box, radius),
        Fill.Linear(box.x, box.y, box.right, box.bottom, listOf(0x80FFFFFF.toInt(), 0x30FFFFFF, 0x55FFFFFF)),
        edge = 0xC0FFFFFF.toInt(),
    )
}

/** An eight-pointed star, the corner stone of Arabic ornament. */
internal fun Painter.eightStar(x: Float, y: Float, radius: Float, color: Int, turn: Float = 0f, shadow: Shadow? = null) {
    val points = (0 until 16).flatMap { i ->
        val angle = i / 16f * (Math.PI * 2).toFloat() + turn
        val r = if (i % 2 == 0) radius else radius * 0.76f
        listOf(x + cos(angle) * r, y + sin(angle) * r)
    }
    shape(Shape.Poly(points), Fill.Solid(color), shadow = shadow)
}

/** A lattice of small stars, for the ground of the Arabic panels. */
private fun Painter.lattice(box: Box, color: Int, step: Float = 92f) {
    group(clip = Shape.Rect(box, 24f)) {
        var y = box.y + step / 2
        var row = 0
        while (y < box.bottom + step / 2) {
            var x = box.x + if (row % 2 == 0) step / 2 else step
            while (x < box.right + step / 2) {
                eightStar(x, y, step * 0.22f, color)
                x += step
            }
            y += step
            row++
        }
    }
}

internal val ARABIC_EVENT: GraphicTemplate = GraphicTemplate(
    "event.arabic", GraphicCategory.EVENT, GraphicStyle.ARABIC, EnterMotion.BOUNCE, ExitMotion.ZOOM, HoldMotion.SHINE,
    FromSide.BOTTOM, Backdrop.NONE, 3500, 0.5f, 0.72f,
    setOf(Uses.TEAM, Uses.EVENT, Uses.PLAYER, Uses.SECOND_PLAYER),
    listOf(
        TextField.TITLE, TextField.SUBTITLE, TextField.MINUTE, TextField.PLAYER_NAME, TextField.SECOND_NAME,
        TextField.VALUE, TextField.HOME_NAME, TextField.AWAY_NAME,
    ),
    listOf(PictureSlot.HOME_LOGO, PictureSlot.AWAY_LOGO),
    listOf("panel", "icon", "title", "player", "subtitle", "minute", "logo"),
) {
    val story = story()
    val color = eventColor(spec.event)
    val gold = Colors.GOLD
    val deep = panelColor(0xFF123C3F.toInt())
    val width = minOf(w - 90f, 900f)
    val middle = minOf(stage.bottom - 190f, h * 0.74f)
    val box = Box.centred(cx, middle, width, 320f)
    part("panel", cx, middle) {
        panel(Shape.Rect(box, 24f), down(box, Colors.lighten(deep, 0.08f), deep), edge = gold)
        lattice(box, 0x14FFFFFF)
        shape(Shape.Rect(box.inset(14f), 14f), stroke = Stroke(Colors.alpha(gold, 0.7f), 2.5f))
    }
    part("icon", cx, box.y, 1) {
        eightStar(cx, box.y, 118f, gold, time * 0.2f, softShadow())
        eightStar(cx, box.y, 100f, deep, time * 0.2f)
        eventIcon(spec.event, cx, box.y, 108f)
    }
    // The star hangs 118 units into the panel, and the team's tab covers its lower edge.
    part("title", cx, middle, 2) { text(story.headline, cx, middle + 14f, 76f, gold, maxWidth = width - 260f, shadow = softShadow()) }
    part("player", cx, middle, 3) { text(story.detail, cx, middle + 94f, 38f, textColor(), maxWidth = width - 80f) }
    part("logo", box.x + 80f, box.y + 80f, 4) {
        crest(spec.team, Box.centred(if (rtl) box.right - 84f else box.x + 84f, box.y + 70f, 96f))
    }
    part("minute", box.right - 80f, box.y + 70f, 4) {
        if (story.minute.isNotEmpty()) {
            val x = if (rtl) box.x + 84f else box.right - 84f
            eightStar(x, box.y + 70f, 52f, color)
            text(story.minute, x, box.y + 70f, 32f, Colors.on(color), maxWidth = 66f)
        }
    }
    part("subtitle", cx, box.bottom, 5) {
        if (story.sub.isNotBlank()) {
            val tab = Box.centred(cx, box.bottom + 8f, minOf(width - 160f, 520f), 62f)
            panel(tab, color, 31f)
            text(story.sub, cx, tab.cy, 30f, Colors.on(color), maxWidth = tab.w - 40f)
        }
    }
}

internal val MORE_PLAYER_TEMPLATES: List<GraphicTemplate> = listOf(
    GraphicTemplate(
        "player.glass", GraphicCategory.PLAYER, GraphicStyle.GLASS, EnterMotion.ZOOM_IN, ExitMotion.FADE, HoldMotion.FLOAT,
        FromSide.BOTTOM, Backdrop.NONE, 4500, 0.5f, 0.74f, setOf(Uses.TEAM, Uses.PLAYER),
        listOf(TextField.PLAYER_NAME, TextField.PLAYER_NUMBER, TextField.SUBTITLE),
        listOf(PictureSlot.PHOTO, PictureSlot.HOME_LOGO, PictureSlot.AWAY_LOGO),
        listOf("panel", "photo", "player", "subtitle", "number", "logo"),
    ) {
        val width = minOf(w - 70f, 940f)
        val middle = minOf(stage.bottom - 150f, h * 0.76f)
        val box = Box.centred(cx, middle, width, 280f)
        val way = if (rtl) -1f else 1f
        val start = cx - way * width / 2
        val anchor = if (rtl) Anchor.RIGHT else Anchor.LEFT
        part("panel", cx, middle) { pane(box, 48f, teamColor, teamTrim) }
        part("photo", start + way * 140f, middle, 1) {
            val x = start + way * 140f
            ring(x, middle, 112f, Colors.WHITE, 6f, softShadow(0.6f))
            portrait(PictureSlot.PHOTO, Box.centred(x, middle, 212f), circle = true, ground = Colors.alpha(teamColor, 0.85f))
        }
        val x = start + way * 285f
        part("player", x, middle - 35f, 2) { text(playerName(), x, middle - 38f, 62f, textColor(), anchor, width - 440f, shadow = softShadow(0.7f)) }
        part("subtitle", x, middle + 45f, 3) {
            val line = listOf(said(TextField.SUBTITLE, playerAt(spec.player)?.position.orEmpty()), teamName(spec.team))
                .filter { it.isNotBlank() }.joinToString("  •  ")
            text(line, x, middle + 45f, 32f, textColor(), anchor, width - 440f, bold = false, shadow = softShadow(0.7f))
        }
        part("number", start + way * (width - 80f), middle - 40f, 3) {
            text(playerNumber(), start + way * (width - 85f), middle - 40f, 100f, textColor(), maxWidth = 130f, shadow = softShadow())
        }
        part("logo", start + way * (width - 80f), middle + 65f, 4) { crest(spec.team, Box.centred(start + way * (width - 85f), middle + 65f, 90f)) }
    },

    GraphicTemplate(
        "player.arabic", GraphicCategory.PLAYER, GraphicStyle.ARABIC, EnterMotion.REVEAL, ExitMotion.FADE, HoldMotion.SHINE,
        FromSide.TOP, Backdrop.GRADIENT, 5000, 0.5f, 0.5f, setOf(Uses.TEAM, Uses.PLAYER, Uses.AWARD),
        listOf(TextField.TITLE, TextField.PLAYER_NAME, TextField.PLAYER_NUMBER, TextField.SUBTITLE),
        listOf(PictureSlot.PHOTO, PictureSlot.HOME_LOGO, PictureSlot.AWAY_LOGO),
        listOf("decoration", "photo", "title", "player", "number", "subtitle", "logo"),
    ) {
        val gold = accent()
        val width = minOf(w - 160f, 640f)
        val tall = minOf(h - 460f, width * 1.15f)
        val top = (h - tall - 340f) / 2 + 150f
        val left = cx - width / 2
        val shoulder = top + width * 0.45f
        // A pointed arch, point by point.
        val arch = buildList {
            add(left); add(top + tall)
            add(left); add(shoulder)
            for (i in 1..12) {
                val t = i / 12f
                add(left + width / 2 * t)
                add(shoulder - (shoulder - top) * sin(t * Math.PI.toFloat() / 2) * (0.86f + 0.14f * t * t))
            }
            for (i in 11 downTo 0) {
                val t = i / 12f
                add(left + width - width / 2 * t)
                add(shoulder - (shoulder - top) * sin(t * Math.PI.toFloat() / 2) * (0.86f + 0.14f * t * t))
            }
            add(left + width); add(top + tall)
        }
        part("decoration", cx, top + tall / 2) {
            shape(Shape.Poly(arch), Fill.Solid(Colors.darken(teamColor, 0.5f)), shadow = softShadow())
            lattice(Box(left, shoulder, width, top + tall - shoulder), 0x12FFFFFF)
            for (way in listOf(-1f, 1f)) {
                eightStar(cx + way * (width / 2 + 46f), shoulder, 26f, gold, time * 0.4f * way)
                eightStar(cx + way * (width / 2 + 46f), shoulder + 90f, 14f, gold, -time * 0.5f * way)
            }
        }
        part("photo", cx, top + tall / 2, 1) {
            group(clip = Shape.Poly(arch)) {
                portrait(PictureSlot.PHOTO, Box(left, top + width * 0.12f, width, tall - width * 0.12f), ground = 0)
            }
            shape(Shape.Poly(arch), stroke = Stroke(gold, 8f))
        }
        part("title", cx, top - 70f, 2) { text(said(TextField.TITLE, word(spec.award.word)), cx, maxOf(70f, top - 70f), 60f, gold, maxWidth = w - 80f, shadow = softShadow()) }
        part("number", cx, top + tall, 3) {
            eightStar(cx, top + tall, 68f, gold, 0f, softShadow())
            text(playerNumber(), cx, top + tall, 56f, Colors.INK, maxWidth = 90f)
        }
        part("player", cx, top + tall + 130f, 4) { text(playerName(), cx, top + tall + 128f, 70f, textColor(), maxWidth = w - 80f, shadow = softShadow()) }
        part("subtitle", cx, top + tall + 210f, 5) {
            val line = listOf(said(TextField.SUBTITLE, playerAt(spec.player)?.position.orEmpty()), teamName(spec.team))
                .filter { it.isNotBlank() }.joinToString("  •  ")
            text(line, cx, top + tall + 208f, 36f, gold, maxWidth = w - 80f)
        }
        part("logo", left, top + 60f, 6) { crest(spec.team, Box.centred(maxOf(90f, left - 10f), top + 40f, 120f)) }
    },
)

internal val GLASS_STATS: GraphicTemplate = GraphicTemplate(
    "stats.glass", GraphicCategory.STATS, GraphicStyle.GLASS, EnterMotion.STAGGER, ExitMotion.FADE, HoldMotion.NONE,
    FromSide.BOTTOM, Backdrop.NONE, 5500, 0.5f, 0.5f, setOf(Uses.PERIOD, Uses.COUNTER),
    listOf(TextField.TITLE, TextField.HOME_NAME, TextField.AWAY_NAME),
    listOf(PictureSlot.HOME_LOGO, PictureSlot.AWAY_LOGO),
    listOf("panel", "title", "home_logo", "away_logo", "home_name", "away_name", "stats"),
) {
    // Each figure on its own pill of glass, the larger side lit in its colour.
    val width = minOf(w - 70f, 920f)
    val kinds = listedStats(5)
    val row = minOf(150f, (h - 420f) / kinds.size)
    val top = (h - (270f + row * kinds.size)) / 2
    val head = Box(cx - width / 2, top, width, 240f)
    part("panel", cx, head.cy) { pane(head, 48f, homeColor, awayColor) }
    part("title", cx, top + 190f, 1) {
        val label = said(TextField.TITLE, word(if (spec.period == StatPeriod.FIRST_HALF) Word.FIRST_HALF_STATISTICS else Word.STATISTICS))
        text(label, cx, top + 194f, 38f, textColor(), maxWidth = width - 60f, shadow = softShadow(0.7f))
    }
    listOf(TeamSide.HOME to "home", TeamSide.AWAY to "away").forEach { (side, name) ->
        val x = towards(side, width / 2 - 95f)
        part("${name}_logo", x, top + 90f, 1) { crest(side, Box.centred(x, top + 90f, 120f)) }
        part("${name}_name", towards(side, 140f), top + 90f, 2) {
            text(teamName(side), towards(side, 140f), top + 90f, 44f, textColor(), maxWidth = width / 2 - 200f, shadow = softShadow(0.7f))
        }
    }
    kinds.forEachIndexed { i, kind ->
        val pair = match.stat(kind, spec.period)
        val y = top + 262f + row * i + row / 2
        part("stats", cx, y, i + 2) {
            rect(Box(cx - width / 2, y - row / 2 + 8f, width, row - 16f), 0x4DFFFFFF, (row - 16f) / 2, Stroke(0x80FFFFFF.toInt(), 2f))
            text(word(kind.word), cx, y, row * 0.24f, textColor(), maxWidth = width - 420f, shadow = softShadow(0.7f))
            listOf(TeamSide.HOME to pair.first, TeamSide.AWAY to pair.second).forEach { (side, value) ->
                val other = if (side == TeamSide.HOME) pair.second else pair.first
                val x = towards(side, width / 2 - 100f)
                if (value >= other) {
                    val color = if (side == TeamSide.HOME) homeColor else awayColor
                    rect(Box.centred(x, y, 168f, row - 34f), color, (row - 34f) / 2, shadow = glow(color, 26f))
                }
                val figure = if (kind.percent) percentText(counted(value)) else counted(value).toString()
                text(figure, x, y, row * 0.4f, Colors.WHITE, maxWidth = 150f, shadow = softShadow(0.5f))
            }
        }
    }
}
