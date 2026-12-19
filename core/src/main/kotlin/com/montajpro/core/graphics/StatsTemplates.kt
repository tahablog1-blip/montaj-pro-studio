package com.montajpro.core.graphics

private val statsLogos = listOf(PictureSlot.HOME_LOGO, PictureSlot.AWAY_LOGO)
private val listTexts = listOf(TextField.TITLE, TextField.HOME_NAME, TextField.AWAY_NAME)
private val oneTexts = listOf(
    TextField.TITLE, TextField.HOME_NAME, TextField.AWAY_NAME, TextField.VALUE, TextField.SECOND_VALUE,
)

private fun stats(
    id: String,
    style: GraphicStyle,
    enter: EnterMotion,
    exit: ExitMotion,
    single: Boolean,
    hold: HoldMotion = HoldMotion.NONE,
    backdrop: Backdrop = Backdrop.NONE,
    anchorY: Float = 0.5f,
    draw: Painter.() -> Unit,
) = GraphicTemplate(
    id, GraphicCategory.STATS, style, enter, exit, hold, FromSide.BOTTOM, backdrop, 5500, 0.5f, anchorY,
    if (single) setOf(Uses.STAT, Uses.PERIOD, Uses.COUNTER) else setOf(Uses.PERIOD, Uses.COUNTER),
    if (single) oneTexts else listTexts, statsLogos,
    listOf("panel", "title", "home_logo", "away_logo", "home_name", "away_name", "stats"), draw,
)

/** The statistics to list: the ones entered, or the usual six while there are none. */
internal fun Painter.listedStats(limit: Int): List<StatKind> {
    val entered = if (spec.period == StatPeriod.FIRST_HALF) match.firstHalfStats else match.stats
    val kinds = StatKind.entries.filter { it in entered }
    return kinds.ifEmpty {
        listOf(StatKind.POSSESSION, StatKind.SHOTS, StatKind.SHOTS_ON_TARGET, StatKind.CORNERS, StatKind.FOULS, StatKind.YELLOW_CARDS)
    }.take(limit)
}

private fun Painter.statsTitle(): String = said(
    TextField.TITLE,
    word(if (spec.period == StatPeriod.FIRST_HALF) Word.FIRST_HALF_STATISTICS else Word.STATISTICS),
)

/** The two figures of the chosen statistic, typed ones first. */
private fun Painter.chosenValues(): Pair<Int, Int> {
    val stored = match.stat(spec.stat, spec.period)
    return (spec.texts[TextField.VALUE]?.toIntOrNull() ?: stored.first) to
        (spec.texts[TextField.SECOND_VALUE]?.toIntOrNull() ?: stored.second)
}

private fun Painter.written(kind: StatKind, value: Int): String =
    if (kind.percent) percentText(counted(value)) else counted(value).toString()

/** The home team's part of the two figures, a half when both are nothing. */
private fun share(pair: Pair<Int, Int>): Float {
    val total = pair.first + pair.second
    return if (total <= 0) 0.5f else pair.first.toFloat() / total
}

internal val STATS_TEMPLATES: List<GraphicTemplate> = listOf(
    stats("stats.bars", GraphicStyle.BROADCAST, EnterMotion.SLIDE, ExitMotion.SLIDE, single = false) {
        val width = minOf(w - 60f, 1080f)
        val kinds = listedStats(if (h < 1100f) 6 else 10)
        val row = minOf(112f, (h - 290f) / kinds.size)
        val box = Box.centred(cx, cy, width, 210f + row * kinds.size + 20f)
        val way = if (rtl) -1f else 1f
        part("panel", cx, cy) {
            panel(box, panelColor(0xF20E1117.toInt()), 24f)
            rect(Box(box.x, box.y + 192f, box.w, 4f), accent())
        }
        part("title", cx, box.y + 40f, 1) { text(statsTitle(), cx, box.y + 42f, 34f, accent(), maxWidth = width - 60f) }
        listOf(TeamSide.HOME to "home", TeamSide.AWAY to "away").forEach { (side, name) ->
            val x = towards(side, width / 2 - 75f)
            part("${name}_logo", x, box.y + 125f, 2) { crest(side, Box.centred(x, box.y + 125f, 104f)) }
            part("${name}_name", towards(side, 190f), box.y + 125f, 2) {
                text(teamName(side), towards(side, 190f), box.y + 125f, 46f, textColor(), maxWidth = width / 2 - 200f)
            }
        }
        part("stats", cx, box.cy, 3) {
            kinds.forEachIndexed { i, kind ->
                val pair = match.stat(kind, spec.period)
                val y = box.y + 210f + row * i + row / 2
                val grow = easeOut(ramp(time, 0.35f + i * 0.1f, 1.1f + i * 0.1f))
                text(word(kind.word), cx, y - row * 0.2f, row * 0.28f, Colors.alpha(textColor(), 0.85f), maxWidth = width - 360f, bold = false)
                text(written(kind, pair.first), towards(TeamSide.HOME, width / 2 - 75f), y - row * 0.08f, row * 0.44f, textColor(), maxWidth = 130f)
                text(written(kind, pair.second), towards(TeamSide.AWAY, width / 2 - 75f), y - row * 0.08f, row * 0.44f, textColor(), maxWidth = 130f)
                val total = width - 300f
                val left = cx - total / 2
                val thick = row * 0.13f
                val top = y + row * 0.18f
                rect(Box(left, top, total, thick), 0x22FFFFFF, thick / 2)
                val homeShare = share(pair)
                val homeLength = total * homeShare * grow
                val awayLength = total * (1 - homeShare) * grow
                // Each team's bar grows from its own side.
                val homeX = if (way < 0) left + total - homeLength else left
                val awayX = if (way < 0) left else left + total - awayLength
                rect(Box(homeX, top, (homeLength - 3f).coerceAtLeast(0f), thick), homeColor, thick / 2)
                rect(Box(awayX, top, (awayLength - 3f).coerceAtLeast(0f), thick), awayColor, thick / 2)
            }
        }
    },

    stats("stats.ring", GraphicStyle.NEON, EnterMotion.ZOOM_IN, ExitMotion.ZOOM, single = true, backdrop = Backdrop.DIM) {
        val pair = chosenValues()
        val grow = easeOut(ramp(time, 0.3f, 1.5f))
        val radius = minOf(w * 0.28f, h * 0.22f, 250f)
        val middle = cy - 20f
        val homeSweep = 360f * share(pair) * grow
        val awaySweep = 360f * (1 - share(pair)) * grow
        part("title", cx, middle - radius - 130f, 0) {
            text(statsTitle(), cx, middle - radius - 175f, 34f, accent(), maxWidth = w - 60f)
            text(word(spec.stat.word), cx, middle - radius - 110f, 66f, textColor(), maxWidth = w - 60f, shadow = softShadow())
        }
        part("panel", cx, middle) {
            oval(cx, middle, radius + 40f, color = panelColor(0xE60A0D16.toInt()))
            ring(cx, middle, radius, 0x22FFFFFF, 44f)
        }
        part("stats", cx, middle, 1) {
            // Both arcs start at the top; each runs round towards its team's side.
            val homeStart = if (rtl) -90f + 2f else -90f - homeSweep + 2f
            val awayStart = if (rtl) -90f - awaySweep + 2f else -90f + 2f
            arc(cx, middle, radius, homeStart, (homeSweep - 4f).coerceAtLeast(0f), homeColor, 44f, glow(homeColor, 30f))
            arc(cx, middle, radius, awayStart, (awaySweep - 4f).coerceAtLeast(0f), awayColor, 44f, glow(awayColor, 30f))
            text(written(spec.stat, pair.first), cx, middle - radius * 0.28f, radius * 0.42f, Colors.bright(homeColor), maxWidth = radius * 1.4f)
            line(cx - radius * 0.4f, middle - 2f, radius * 0.8f, 4f, 0x66FFFFFF)
            text(written(spec.stat, pair.second), cx, middle + radius * 0.3f, radius * 0.42f, Colors.bright(awayColor), maxWidth = radius * 1.4f)
        }
        listOf(TeamSide.HOME to "home", TeamSide.AWAY to "away").forEach { (side, name) ->
            val x = towards(side, minOf(w * 0.27f, 330f))
            val y = middle + radius + 130f
            part("${name}_logo", x, y, 2) { crest(side, Box.centred(x, y, 130f)) }
            part("${name}_name", x, y + 105f, 3) {
                val color = if (side == TeamSide.HOME) homeColor else awayColor
                text(teamName(side), x, y + 105f, 42f, textColor(), maxWidth = w * 0.42f, shadow = softShadow())
                line(x - 60f, y + 140f, 120f, 8f, color)
            }
        }
    },

    stats("stats.strip", GraphicStyle.MINIMAL, EnterMotion.REVEAL, ExitMotion.REVEAL, single = true, anchorY = 0.83f) {
        val pair = chosenValues()
        val width = minOf(stage.barWidth, 960f)
        val y = minOf(stage.bottom - 110f, h * 0.84f)
        val box = Box(cx - width / 2, y - 95f, width, 190f)
        val ink = textColor(Colors.on(panelColor(Colors.WHITE)))
        part("panel", cx, y) { panel(box, panelColor(0xF7FFFFFF.toInt()), 14f) }
        part("title", cx, y - 55f, 1) {
            text(said(TextField.TITLE, word(spec.stat.word)), cx, y - 52f, 38f, ink, maxWidth = width - 360f)
        }
        listOf(TeamSide.HOME to "home", TeamSide.AWAY to "away").forEachIndexed { i, (side, name) ->
            val value = if (i == 0) pair.first else pair.second
            val x = towards(side, width / 2 - 100f)
            part("stats", x, y - 20f, 2) { text(written(spec.stat, value), x, y - 25f, 88f, ink, maxWidth = 170f) }
            part("${name}_logo", towards(side, width / 2 - 245f), y - 20f, 2) {
                crest(side, Box.centred(towards(side, width / 2 - 245f), y - 24f, 90f))
            }
            part("${name}_name", x, y + 38f, 3) { text(teamShort(side), x, y + 40f, 30f, Colors.alpha(ink, 0.65f), maxWidth = 180f) }
        }
        part("stats", cx, y + 62f, 3) {
            val total = width - 60f
            val left = cx - total / 2
            val grow = easeInOut(ramp(time, 0.4f, 1.4f))
            // The boundary starts in the middle and slides to the real share.
            val leftShare = if (rtl) 1 - share(pair) else share(pair)
            val split = total * (0.5f + (leftShare - 0.5f) * grow)
            val leftColor = if (rtl) awayColor else homeColor
            val rightColor = if (rtl) homeColor else awayColor
            rect(Box(left, y + 66f, split - 3f, 16f), leftColor, 8f)
            rect(Box(left + split + 3f, y + 66f, (total - split - 3f).coerceAtLeast(0f), 16f), rightColor, 8f)
        }
    },

    stats("stats.columns", GraphicStyle.DARK, EnterMotion.FADE, ExitMotion.FADE, single = false, backdrop = Backdrop.STRIPES) {
        val kinds = listedStats(if (w < 1200f) 4 else 6)
        val width = minOf(w - 60f, 1500f)
        val tall = minOf(h * 0.45f, 620f)
        val base = cy + tall * 0.42f
        val column = width / kinds.size
        part("title", cx, base - tall - 190f, 0) {
            text(statsTitle(), cx, maxOf(70f, base - tall - 195f), 52f, textColor(), maxWidth = w - 60f, shadow = softShadow())
        }
        listOf(TeamSide.HOME to "home", TeamSide.AWAY to "away").forEach { (side, name) ->
            val x = towards(side, width / 4)
            val y = maxOf(165f, base - tall - 100f)
            val color = if (side == TeamSide.HOME) homeColor else awayColor
            part("${name}_logo", towards(side, width / 2 - 55f), y, 1) { crest(side, Box.centred(towards(side, width / 2 - 55f), y, 92f)) }
            part("${name}_name", x, y, 1) {
                text(teamName(side), x, y, 44f, textColor(), maxWidth = width / 2 - 150f)
                line(x - 70f, y + 36f, 140f, 10f, color)
            }
        }
        part("panel", cx, base) { rect(Box(cx - width / 2, base, width, 6f), 0x66FFFFFF) }
        part("stats", cx, base - tall / 2, 2) {
            kinds.forEachIndexed { i, kind ->
                val pair = match.stat(kind, spec.period)
                val x = cx - width / 2 + column * (if (rtl) kinds.size - 1 - i else i) + column / 2
                val most = maxOf(pair.first, pair.second, 1).toFloat()
                val grow = easeBack(ramp(time, 0.3f + i * 0.14f, 1.1f + i * 0.14f))
                val bar = minOf(70f, column * 0.3f)
                listOf(pair.first to homeColor, pair.second to awayColor).forEachIndexed { side, (value, color) ->
                    val way = if (rtl) -1f else 1f
                    val bx = x + way * (if (side == 0) -1f else 1f) * (bar * 0.55f)
                    val height = (tall * 0.82f * value / most * grow).coerceAtLeast(6f)
                    val shape = Box(bx - bar / 2, base - height, bar, height)
                    shape(Shape.Rect(shape, 12f), down(shape, Colors.lighten(color, 0.2f), Colors.darken(color, 0.25f)), shadow = softShadow(0.5f))
                    text(written(kind, value), bx, base - height - 34f, 40f, textColor(), maxWidth = bar * 1.6f)
                }
                text(word(kind.word), x, base + 52f, 28f, textColor(), maxWidth = column - 14f)
            }
        }
    },
)
