package com.montajpro.core.graphics

/** A shirt in a line-up: what to write, and the photograph if there is one. */
internal class Shirt(val number: Int, val name: String, val photo: String)

/** "4-3-3" as the number of players in each line, from the back. Anything unusable is 4-3-3. */
internal fun formationLines(formation: String): List<Int> {
    val lines = formation.split('-', ' ', '.', '،', ',').mapNotNull { it.trim().toIntOrNull() }
    val usable = lines.isNotEmpty() && lines.size <= 5 && lines.all { it in 1..6 } && lines.sum() == 10
    return if (usable) lines else listOf(4, 3, 3)
}

private fun Painter.starters(): List<Shirt> {
    val players = match.team(spec.team).players.filter { !it.substitute }
    return (0 until 11).map { i ->
        val own = players.getOrNull(i)
        Shirt(own?.number?.takeIf { it > 0 } ?: (i + 1), own?.name?.ifBlank { null } ?: "${word(Word.PLAYER)} ${i + 1}", own?.photo.orEmpty())
    }
}

private fun Painter.bench(): List<Shirt> {
    val players = match.team(spec.team).players
    val named = players.filter { it.substitute } + players.filter { !it.substitute }.drop(11)
    if (named.isEmpty()) return (0 until 7).map { Shirt(12 + it, "${word(Word.PLAYER)} ${12 + it}", "") }
    return named.take(12).mapIndexed { i, p -> Shirt(p.number.takeIf { it > 0 } ?: (12 + i), p.name, p.photo) }
}

/** Where each of the eleven stands: across 0..1 and down 0..1, goalkeeper last line. */
internal fun Painter.places(formation: String): List<Pair<Float, Float>> {
    val lines = formationLines(formation)
    val places = ArrayList<Pair<Float, Float>>()
    places.add(0.5f to 0.91f)
    lines.forEachIndexed { row, count ->
        val down = if (lines.size == 1) 0.45f else 0.73f - row * (0.58f / (lines.size - 1))
        for (i in 0 until count) {
            val across = if (count == 1) 0.5f else 0.12f + 0.76f * i / (count - 1)
            places.add((if (rtl) 1 - across else across) to down)
        }
    }
    return places
}

private val lineupParts = listOf("pitch", "title", "logo", "subtitle") + (1..11).map { "player_$it" }
private val lineupTexts = listOf(TextField.TITLE, TextField.SUBTITLE, TextField.HOME_NAME, TextField.AWAY_NAME)
private val lineupLogos = listOf(PictureSlot.HOME_LOGO, PictureSlot.AWAY_LOGO)

private fun lineup(
    id: String,
    style: GraphicStyle,
    enter: EnterMotion,
    exit: ExitMotion,
    backdrop: Backdrop,
    parts: List<String> = lineupParts,
    hold: HoldMotion = HoldMotion.NONE,
    draw: Painter.() -> Unit,
) = GraphicTemplate(
    id, GraphicCategory.LINEUP, style, enter, exit, hold, FromSide.BOTTOM, backdrop, 7000, 0.5f, 0.5f,
    setOf(Uses.TEAM, Uses.FORMATION), lineupTexts, lineupLogos, parts, draw,
)

private fun Painter.heading(): String = said(TextField.TITLE, teamName(spec.team))
private fun Painter.formationName(): String = formationLines(match.team(spec.team).formation).joinToString("-")
private fun Painter.under(): String = said(TextField.SUBTITLE, "${word(Word.LINEUP)}  ${ltr(formationName())}")

/** The turn of a player when the eleven appear one after another. */
private fun Painter.popped(index: Int): Float = easeBack(ramp(time, 0.35f + index * 0.09f, 0.75f + index * 0.09f))

internal val LINEUP_TEMPLATES: List<GraphicTemplate> = listOf(
    lineup("lineup.pitch", GraphicStyle.BROADCAST, EnterMotion.FADE, ExitMotion.FADE, Backdrop.DIM) {
        val headH = 140f
        val pitchH = minOf(h - headH - 90f, 1350f)
        val pitchW = minOf(w - 60f, if (stage.landscape) 1100f else pitchH * 0.72f).coerceAtLeast(minOf(w - 60f, 760f))
        val box = Box(cx - pitchW / 2, (h - pitchH - headH) / 2 + headH, pitchW, pitchH)
        part("pitch", box.cx, box.cy) {
            panel(Shape.Rect(box, 28f), down(box, 0xFF1E7A43.toInt(), 0xFF0F4A28.toInt()))
            for (i in 0 until 8 step 2) rect(Box(box.x, box.y + box.h * i / 8f, box.w, box.h / 8f), 0x14FFFFFF)
            val white = Stroke(0x80FFFFFF.toInt(), 4f)
            val inner = box.inset(22f)
            shape(Shape.Rect(inner), stroke = white)
            rect(Box(inner.x, box.cy - 2f, inner.w, 4f), 0x80FFFFFF.toInt())
            ring(box.cx, box.cy, minOf(box.w, box.h) * 0.12f, 0x80FFFFFF.toInt(), 4f)
            for (y in listOf(inner.y, inner.bottom - box.h * 0.13f)) {
                shape(Shape.Rect(Box(box.cx - box.w * 0.26f, y, box.w * 0.52f, box.h * 0.13f)), stroke = white)
            }
        }
        val top = box.y - headH
        part("title", cx, top + 45f, 1) { text(heading(), cx, top + 48f, 62f, textColor(), maxWidth = pitchW - 260f, shadow = softShadow()) }
        part("subtitle", cx, top + 105f, 2) { text(under(), cx, top + 110f, 34f, accent(), maxWidth = pitchW - 260f) }
        part("logo", box.x + 70f, top + 70f, 2) { crest(spec.team, Box.centred(if (rtl) box.right - 70f else box.x + 70f, top + 70f, 120f)) }
        val shirts = starters()
        val radius = minOf(52f, box.h / 22f)
        places(match.team(spec.team).formation).forEachIndexed { i, (across, deep) ->
            val x = box.x + box.w * across
            val y = box.y + box.h * deep - radius * 0.4f
            val pop = popped(i)
            if (pop <= 0f) return@forEachIndexed
            part("player_${i + 1}", x, y, i % 4) {
                group(scale = pop, pivotX = x, pivotY = y) {
                    val shirt = shirts[i]
                    val color = if (i == 0) accent(Colors.GOLD) else teamColor
                    oval(x, y, radius, color = color, stroke = Stroke(teamTrim, 5f), shadow = softShadow(0.7f))
                    if (shirt.photo.isNotEmpty()) {
                        add(ImageNode(shirt.photo, Box.centred(x, y, radius * 1.84f), circle = true, cover = true))
                        oval(x + radius * 0.85f, y - radius * 0.7f, radius * 0.48f, color = color)
                        text(shirt.number.toString(), x + radius * 0.85f, y - radius * 0.7f, radius * 0.56f, Colors.on(color), maxWidth = radius * 0.8f)
                    } else {
                        text(shirt.number.toString(), x, y, radius * 0.9f, Colors.on(color), maxWidth = radius * 1.6f)
                    }
                    val room = box.w * 0.22f
                    rect(Box.centred(x, y + radius + 26f, room, 40f), 0xCC0B0F16.toInt(), 8f)
                    text(shirt.name, x, y + radius + 26f, 26f, textColor(), maxWidth = room - 12f)
                }
            }
        }
    },

    lineup("lineup.perspective", GraphicStyle.SPORTS_3D, EnterMotion.ZOOM_IN, ExitMotion.ZOOM, Backdrop.SPOTLIGHTS) {
        // In a wide frame the heading stands beside the pitch; otherwise it sits above it.
        val beside = stage.landscape
        val top = if (beside) h * 0.11f else maxOf((h - minOf(h * 0.7f, 1150f)) / 2 + 60f, 280f)
        val pitchH = if (beside) h * 0.81f else minOf(h * 0.7f, 1150f, h - top - 80f)
        val wide = if (beside) minOf(w - 620f, 1150f) else minOf(w - 40f, 1250f)
        val narrow = wide * 0.62f
        fun x(across: Float, deep: Float) = cx + (across - 0.5f) * (narrow + (wide - narrow) * deep)
        fun y(deep: Float) = top + pitchH * (deep * 0.82f + deep * deep * 0.18f)
        fun strip(from: Float, to: Float, color: Int) = poly(color, x(0f, from), y(from), x(1f, from), y(from), x(1f, to), y(to), x(0f, to), y(to))
        part("pitch", cx, top + pitchH / 2) {
            poly(Colors.darken(teamColor, 0.5f), x(0f, 1f), y(1f), x(1f, 1f), y(1f), x(1f, 1f) - 20f, y(1f) + 40f, x(0f, 1f) + 20f, y(1f) + 40f)
            strip(0f, 1f, 0xFF166534.toInt())
            for (i in 0 until 8 step 2) strip(i / 8f, (i + 1) / 8f, 0xFF1B7A3F.toInt())
            val white = 0xB3FFFFFF.toInt()
            fun across(a: Float, b: Float, deep: Float) = poly(white, x(a, deep), y(deep) - 2f, x(b, deep), y(deep) - 2f, x(b, deep), y(deep) + 2f, x(a, deep), y(deep) + 2f)
            fun along(a: Float, from: Float, to: Float) = poly(white, x(a, from) - 2f, y(from), x(a, from) + 2f, y(from), x(a, to) + 2f, y(to), x(a, to) - 2f, y(to))
            across(0.03f, 0.97f, 0.02f)
            across(0.03f, 0.97f, 0.5f)
            across(0.03f, 0.97f, 0.98f)
            along(0.03f, 0.02f, 0.98f)
            along(0.97f, 0.02f, 0.98f)
            across(0.25f, 0.75f, 0.15f)
            across(0.25f, 0.75f, 0.85f)
            for (a in listOf(0.25f, 0.75f)) {
                along(a, 0.02f, 0.15f)
                along(a, 0.85f, 0.98f)
            }
            ring(cx, y(0.5f), wide * 0.09f, white, 4f)
        }
        val headX = if (!beside) cx else if (rtl) w - 160f else 160f
        val logoY = if (beside) h * 0.3f else maxOf(80f, top - 200f)
        val titleY = if (beside) logoY + 140f else maxOf(180f, top - 100f)
        val underY = titleY + if (beside) 66f else 60f
        val headW = if (beside) 290f else w - 60f
        part("logo", headX, logoY, 1) { crest(spec.team, Box.centred(headX, logoY, 130f)) }
        part("title", headX, titleY, 2) { text(heading(), headX, titleY, 60f, textColor(), maxWidth = headW, shadow = softShadow()) }
        part("subtitle", headX, underY, 3) { text(under(), headX, underY, 32f, accent(), maxWidth = headW) }
        val shirts = starters()
        places(match.team(spec.team).formation).forEachIndexed { i, (across, deep) ->
            val near = 0.78f + 0.32f * deep
            val px = x(across, deep)
            val py = y(deep) - 40f * near
            val pop = popped(i)
            if (pop <= 0f) return@forEachIndexed
            part("player_${i + 1}", px, py, i % 4) {
                // Each one drops onto the grass from above.
                group(dy = -(1 - pop) * 160f, scale = near, pivotX = px, pivotY = py) {
                    val shirt = shirts[i]
                    val color = if (i == 0) accent(Colors.GOLD) else teamColor
                    oval(px, py + 62f, 46f, 12f, color = 0x66000000)
                    // A shirt with sleeves.
                    poly(
                        color,
                        px - 24f, py - 40f, px + 24f, py - 40f, px + 58f, py - 20f, px + 45f, py + 6f, px + 30f, py - 2f,
                        px + 30f, py + 52f, px - 30f, py + 52f, px - 30f, py - 2f, px - 45f, py + 6f, px - 58f, py - 20f,
                        stroke = Stroke(teamTrim, 4f),
                    )
                    if (shirt.photo.isNotEmpty()) {
                        add(ImageNode(shirt.photo, Box.centred(px, py - 52f, 70f), circle = true, cover = true))
                    }
                    text(shirt.number.toString(), px, py + 14f, 34f, Colors.on(color), maxWidth = 52f)
                    text(shirt.name, px, py + 86f, 26f, textColor(), maxWidth = 190f, shadow = softShadow())
                }
            }
        }
    },

    lineup(
        "lineup.list", GraphicStyle.DARK, EnterMotion.STAGGER, ExitMotion.SLIDE, Backdrop.GRADIENT,
        parts = listOf("panel", "title", "logo", "subtitle", "bench") + (1..11).map { "player_$it" },
    ) {
        val wide = stage.landscape
        val width = if (wide) minOf(w - 80f, 1500f) else minOf(w - 60f, 920f)
        val box = Box.centred(cx, cy, width, h - 80f)
        val way = if (rtl) -1f else 1f
        val start = cx - way * width / 2
        val anchor = if (rtl) Anchor.RIGHT else Anchor.LEFT
        part("panel", cx, cy) {
            panel(box, panelColor(0xE60A0D15.toInt()), 24f)
            rect(Box(box.x, box.y, box.w, 12f), teamColor, 6f)
        }
        part("logo", start + way * 90f, box.y + 90f, 1) { crest(spec.team, Box.centred(start + way * 90f, box.y + 94f, 124f)) }
        part("title", cx, box.y + 70f, 1) { text(heading(), start + way * 180f, box.y + 70f, 58f, textColor(), anchor, width - 240f) }
        part("subtitle", cx, box.y + 130f, 2) { text(under(), start + way * 180f, box.y + 132f, 32f, accent(), anchor, width - 240f) }
        val listWidth = if (wide) width * 0.55f else width
        val listTop = box.y + 190f
        val benchRows = if (wide) 0 else (bench().size + 2) / 3
        val benchHeight = if (wide) 0f else 70f + benchRows * 50f
        val row = minOf(96f, (box.bottom - listTop - benchHeight - 30f) / 11f)
        starters().forEachIndexed { i, shirt ->
            val y = listTop + row * i + row / 2
            part("player_${i + 1}", cx, y, i / 2) {
                val rowStart = start + way * 30f
                if (i % 2 == 0) rect(Box(minOf(rowStart, rowStart + way * (listWidth - 60f)), y - row / 2, listWidth - 60f, row), 0x12FFFFFF, 8f)
                rect(Box.centred(rowStart + way * 40f, y, 62f, row - 14f), if (i == 0) accent() else teamColor, 8f)
                text(shirt.number.toString(), rowStart + way * 40f, y, row * 0.46f, Colors.on(if (i == 0) accent() else teamColor), maxWidth = 54f)
                text(shirt.name, rowStart + way * 92f, y, row * 0.52f, textColor(), anchor, listWidth - 180f)
            }
        }
        part("bench", cx, box.bottom - 80f, 6) {
            val names = bench()
            if (wide) {
                val x = start + way * (listWidth + 30f)
                text(word(Word.SUBSTITUTES), x, listTop + 20f, 36f, accent(), anchor, width - listWidth - 60f)
                val gap = minOf(56f, (box.bottom - listTop - 80f) / names.size.coerceAtLeast(1))
                names.forEachIndexed { i, shirt ->
                    text("${ltr(shirt.number.toString())}  ${shirt.name}", x, listTop + 76f + i * gap, gap * 0.55f, textColor(), anchor, width - listWidth - 60f, bold = false)
                }
            } else {
                val y = box.bottom - benchHeight
                line(box.x + 30f, y, box.w - 60f, 3f, 0x33FFFFFF)
                text(word(Word.SUBSTITUTES), start + way * 40f, y + 36f, 32f, accent(), anchor, 300f)
                val column = (width - 80f) / 3
                names.forEachIndexed { i, shirt ->
                    val x = start + way * (40f + column * (i % 3))
                    text("${ltr(shirt.number.toString())}  ${shirt.name}", x, y + 90f + (i / 3) * 48f, 28f, textColor(), anchor, column - 14f, bold = false)
                }
            }
        }
    },

    lineup(
        "lineup.bench", GraphicStyle.MINIMAL, EnterMotion.REVEAL, ExitMotion.REVEAL, Backdrop.NONE,
        parts = listOf("panel", "title", "logo", "bench"),
    ) {
        val names = bench()
        val width = minOf(w - 60f, 940f)
        val rows = (names.size + 1) / 2
        val row = minOf(86f, (h - 260f) / rows)
        val box = Box.centred(cx, cy, width, 150f + rows * row + 30f)
        val way = if (rtl) -1f else 1f
        val start = cx - way * width / 2
        val anchor = if (rtl) Anchor.RIGHT else Anchor.LEFT
        val ink = textColor(Colors.on(panelColor(Colors.WHITE)))
        part("panel", cx, cy) { panel(box, panelColor(0xF7FFFFFF.toInt()), 20f) }
        part("title", cx, box.y + 75f, 1) {
            text(said(TextField.TITLE, word(Word.SUBSTITUTES)), start + way * 40f, box.y + 62f, 54f, ink, anchor, width - 240f)
            text(said(TextField.SUBTITLE, teamName(spec.team)), start + way * 40f, box.y + 118f, 30f, Colors.alpha(ink, 0.6f), anchor, width - 240f, bold = false)
        }
        part("logo", start + way * (width - 80f), box.y + 80f, 2) { crest(spec.team, Box.centred(start + way * (width - 80f), box.y + 80f, 108f)) }
        val column = (width - 60f) / 2
        part("bench", cx, box.cy, 3) {
            names.forEachIndexed { i, shirt ->
                val x = start + way * (30f + column * (i % 2))
                val y = box.y + 160f + (i / 2) * row + row / 2
                val shown = easeOut(ramp(time, 0.3f + i * 0.06f, 0.65f + i * 0.06f))
                group(alpha = shown, dy = (1 - shown) * 30f) {
                    line(minOf(x, x + way * (column - 20f)), y + row / 2 - 3f, column - 20f, 2f, Colors.alpha(ink, 0.12f))
                    text(shirt.number.toString(), x + way * 36f, y, row * 0.5f, teamColor.takeIf { Colors.brightness(it) < 0.65f } ?: ink, maxWidth = 66f)
                    text(shirt.name, x + way * 86f, y, row * 0.4f, ink, anchor, column - 120f)
                }
            }
        }
    },
)
