package com.montajpro.core.graphics

import kotlin.math.cos
import kotlin.math.sin

private val titleTexts = listOf(TextField.TITLE, TextField.SUBTITLE)
private val titleParts = listOf("decoration", "title", "subtitle", "logo")
private val titleLogos = listOf(PictureSlot.HOME_LOGO, PictureSlot.AWAY_LOGO)

private fun title(
    id: String,
    style: GraphicStyle,
    enter: EnterMotion,
    exit: ExitMotion,
    hold: HoldMotion = HoldMotion.NONE,
    backdrop: Backdrop = Backdrop.NONE,
    durationMs: Int = 3500,
    draw: Painter.() -> Unit,
) = GraphicTemplate(
    id, GraphicCategory.TITLE, style, enter, exit, hold, FromSide.BOTTOM, backdrop, durationMs, 0.5f, 0.5f,
    emptySet(), titleTexts, titleLogos, titleParts, draw,
)

private fun Painter.headline(): String = said(TextField.TITLE, word(Word.HIGHLIGHTS))

/** "Home x Away", unless something else was typed. */
private fun Painter.strapline(): String {
    val teams = "${teamName(TeamSide.HOME)}  ×  ${teamName(TeamSide.AWAY)}"
    return said(TextField.SUBTITLE, listOf(teams, competition()).filter { it.isNotBlank() }.joinToString("  |  "))
}

private fun Painter.bothCrests(y: Float, apart: Float, size: Float) {
    part("logo", cx, y, 3) {
        crest(TeamSide.HOME, Box.centred(towards(TeamSide.HOME, apart), y, size))
        crest(TeamSide.AWAY, Box.centred(towards(TeamSide.AWAY, apart), y, size))
    }
}

/** The titles a user can pick with one tap, in the match's language. */
val TITLE_CHOICES: List<Word> = listOf(
    Word.HIGHLIGHTS, Word.ALL_GOALS, Word.COMEBACK, Word.FIERY, Word.FIRST_HALF_SUMMARY,
    Word.SECOND_HALF_SUMMARY, Word.BEST_MOMENTS, Word.GREAT_GOAL, Word.BEST_SAVES, Word.THE_END,
)

internal val TITLE_TEMPLATES: List<GraphicTemplate> = listOf(
    // Letters of colour racing past a very large line.
    title("title.kinetic", GraphicStyle.DYNAMIC, EnterMotion.BLUR, ExitMotion.SLIDE) {
        val gold = accent()
        part("decoration", cx, cy) {
            for (i in 0 until 3) {
                val speed = 420f + i * 170f
                val y = cy - 250f + i * 245f
                val direction = if (i % 2 == 0) 1f else -1f
                val travel = (time * speed) % 520f
                var x = -520f + if (direction > 0) travel else 520f - travel
                while (x < w + 200f) {
                    poly(Colors.alpha(if (i == 1) gold else teamColor, 0.85f), x + 60f, y, x + 380f, y, x + 320f, y + 22f, x, y + 22f)
                    x += 520f
                }
            }
        }
        part("title", cx, cy, 1) {
            val line = headline()
            val room = w - 80f
            val skew = if (rtl) 0.16f else -0.16f
            group(skewX = skew, pivotX = cx, pivotY = cy) {
                for (i in 3 downTo 1) {
                    val lag = i * 9f * (1f + sin(time * 3f) * 0.3f)
                    text(line, cx - lag, cy + lag, 170f, Colors.alpha(if (i % 2 == 0) teamColor else gold, 0.5f), maxWidth = room)
                }
                text(line, cx, cy, 170f, textColor(), maxWidth = room, shadow = softShadow())
            }
        }
        part("subtitle", cx, cy + 170f, 2) {
            panel(Box.centred(cx, cy + 172f, minOf(w - 80f, 820f), 72f), panelColor(Colors.INK), 8f)
            text(strapline(), cx, cy + 172f, 34f, textColor(), maxWidth = minOf(w - 130f, 780f))
        }
        bothCrests(cy - 300f, 150f, 130f)
    },

    // The line breaks apart into colour channels.
    title("title.glitch", GraphicStyle.NEON, EnterMotion.GLITCH, ExitMotion.GLITCH, backdrop = Backdrop.DIM) {
        val step = (time * 12f).toInt()
        val jolt = if (noise(step * 7 + 3) > 0.72f) (noise(step) - 0.5f) * 46f else 3f
        part("decoration", cx, cy) {
            for (i in 0 until 7) {
                if (noise(step * 13 + i) < 0.6f) continue
                val y = cy - 220f + noise(step + i * 31) * 440f
                rect(Box(noise(step + i) * w * 0.7f, y, 80f + noise(step + i * 5) * 420f, 4f + noise(i) * 12f), if (i % 2 == 0) 0x9900E5FF.toInt() else 0x99FF2D75.toInt())
            }
        }
        part("title", cx, cy, 1) {
            val line = headline()
            text(line, cx - jolt, cy, 160f, 0xCC00E5FF.toInt(), maxWidth = w - 80f)
            text(line, cx + jolt, cy, 160f, 0xCCFF2D75.toInt(), maxWidth = w - 80f)
            text(line, cx, cy, 160f, textColor(), maxWidth = w - 80f)
        }
        part("subtitle", cx, cy + 150f, 2) { text(strapline(), cx, cy + 155f, 38f, accent(0xFF00E5FF.toInt()), maxWidth = w - 80f) }
        bothCrests(cy - 240f, 140f, 120f)
    },

    // A slow, letterboxed film title.
    title("title.cinema", GraphicStyle.CINEMATIC, EnterMotion.CINEMATIC, ExitMotion.FADE, HoldMotion.DRIFT, Backdrop.PARTICLES, 4500) {
        val gold = accent()
        val bars = h * 0.1f
        part("decoration", cx, cy) {
            rect(Box(-80f, -80f, w + 160f, bars + 80f), Colors.BLACK)
            rect(Box(-80f, h - bars, w + 160f, bars + 80f), Colors.BLACK)
            val reach = minOf(w * 0.44f, 620f) * easeInOut(ramp(time, 0.5f, 1.8f))
            for (y in listOf(cy - 130f, cy + 120f)) {
                shape(
                    Shape.Rect(Box(cx - reach, y, reach * 2, 3f)),
                    Fill.Linear(cx - reach, y, cx + reach, y, listOf(Colors.alpha(gold, 0f), gold, Colors.alpha(gold, 0f))),
                )
            }
            val flare = cx - w * 0.5f + w * ((time * 0.22f) % 1f)
            oval(flare, cy - 128f, 60f, 5f, Colors.WHITE, shadow = glow(gold, 50f))
        }
        part("title", cx, cy, 1) {
            val line = headline()
            text(
                line, cx, cy, 140f, textColor(), maxWidth = w - 120f, shadow = softShadow(),
                fill = Fill.Linear(cx, cy - 80f, cx, cy + 80f, listOf(Colors.WHITE, spec.colors[ColorRole.TEXT]?.toInt() ?: Colors.lighten(gold, 0.35f))),
            )
        }
        part("subtitle", cx, cy + 190f, 2) { text(strapline(), cx, cy + 190f, 40f, gold, maxWidth = w - 100f, bold = false) }
        bothCrests(cy - 260f, 130f, 130f)
    },

    // Tubes of light.
    title("title.neon", GraphicStyle.NEON, EnterMotion.FLASH, ExitMotion.FADE, HoldMotion.FLICKER) {
        val tube = Colors.bright(accent(0xFFFF2D75.toInt()))
        val other = Colors.bright(teamColor)
        val width = minOf(w - 90f, 980f)
        val box = Box.centred(cx, cy, width, 420f)
        part("decoration", cx, cy) {
            panel(box, panelColor(0xD9080A12.toInt()), 56f)
            shape(Shape.Rect(box.inset(18f), 44f), stroke = Stroke(tube, 9f), shadow = glow(tube, 44f))
            shape(Shape.Rect(box.inset(40f), 28f), stroke = Stroke(other, 4f), shadow = glow(other, 26f))
            for (i in 0 until 16) {
                val on = (i + (time * 8f).toInt()) % 4 == 0
                val x = box.x + 60f + i * (width - 120f) / 15f
                oval(x, box.bottom + 46f, 9f, color = if (on) Colors.WHITE else Colors.alpha(tube, 0.5f), shadow = if (on) glow(tube, 26f) else null)
            }
        }
        part("title", cx, cy - 30f, 1) { text(headline(), cx, cy - 32f, 124f, Colors.WHITE, maxWidth = width - 120f, shadow = glow(tube, 55f)) }
        part("subtitle", cx, cy + 100f, 2) { text(strapline(), cx, cy + 105f, 34f, other, maxWidth = width - 130f, shadow = glow(other, 20f)) }
        bothCrests(box.y - 100f, 110f, 120f)
    },

    // A folded ribbon, warm and Arabic in feel.
    title("title.ribbon", GraphicStyle.ARABIC, EnterMotion.REVEAL, ExitMotion.REVEAL, HoldMotion.SHINE) {
        val gold = accent()
        val deep = panelColor(0xFF6B1230.toInt())
        val width = minOf(w - 120f, 940f)
        part("decoration", cx, cy) {
            for (way in listOf(-1f, 1f)) {
                val end = cx + way * width / 2
                poly(
                    Colors.darken(deep, 0.4f),
                    end - way * 60f, cy - 30f, end + way * 55f, cy - 30f, end + way * 10f, cy + 45f,
                    end + way * 55f, cy + 120f, end - way * 60f, cy + 120f,
                )
            }
            val band = Box.centred(cx, cy, width, 190f)
            panel(Shape.Rect(band, 6f), down(band, Colors.lighten(deep, 0.1f), deep))
            line(band.x + 20f, band.y + 14f, width - 40f, 4f, gold)
            line(band.x + 20f, band.bottom - 18f, width - 40f, 4f, gold)
            // A row of eight-pointed stars above.
            for (i in -3..3) {
                val x = cx + i * 74f
                val y = cy - 150f
                val size = if (i == 0) 34f else 22f - kotlin.math.abs(i) * 2f
                val turn = time * 0.5f * if (i % 2 == 0) 1f else -1f
                val star = (0 until 16).flatMap { k ->
                    val a = k / 16f * (Math.PI * 2).toFloat() + turn
                    val r = if (k % 2 == 0) size else size * 0.62f
                    listOf(x + cos(a) * r, y + sin(a) * r)
                }
                shape(Shape.Poly(star), Fill.Solid(gold), shadow = softShadow(0.4f))
            }
        }
        part("title", cx, cy, 1) { text(headline(), cx, cy, 104f, textColor(0xFFFFF3D6.toInt()), maxWidth = width - 90f, shadow = softShadow()) }
        part("subtitle", cx, cy + 190f, 2) { text(strapline(), cx, cy + 190f, 38f, gold, maxWidth = w - 80f, shadow = softShadow()) }
        bothCrests(cy - 270f, 120f, 120f)
    },

    // Word over word, each on its own block.
    title("title.stack", GraphicStyle.MINIMAL, EnterMotion.STAGGER, ExitMotion.STAGGER) {
        val color = accent(teamColor)
        val words = headline().split(' ').filter { it.isNotBlank() }
        val lines = if (words.size > 3) words.chunked((words.size + 2) / 3).map { it.joinToString(" ") } else words
        val row = minOf(170f, (h - 380f) / lines.size.coerceAtLeast(1))
        val top = cy - row * lines.size / 2
        val way = if (rtl) -1f else 1f
        val start = cx - way * minOf(w - 160f, 820f) / 2
        val anchor = if (rtl) Anchor.RIGHT else Anchor.LEFT
        part("decoration", start - way * 30f, cy) {
            val grow = easeOut(ramp(time, 0f, 0.7f))
            rect(Box.centred(start - way * 30f, cy, 18f, row * lines.size * grow), color)
        }
        lines.forEachIndexed { i, word ->
            val y = top + row * i + row / 2
            part("title", cx, y, i) {
                val ink = if (i % 2 == 0) textColor() else color
                text(word, start, y, row * 0.82f, ink, anchor, minOf(w - 160f, 820f), shadow = softShadow())
            }
        }
        part("subtitle", cx, top + row * lines.size + 50f, lines.size) {
            text(strapline(), start, top + row * lines.size + 55f, 34f, textColor(), anchor, minOf(w - 160f, 820f), bold = false, shadow = softShadow())
        }
        part("logo", cx, top - 100f, lines.size + 1) {
            crest(TeamSide.HOME, Box.centred(start + way * 55f, top - 90f, 108f))
            crest(TeamSide.AWAY, Box.centred(start + way * 185f, top - 90f, 108f))
        }
    },

    // A ranking of five, shown from fifth to first so the best comes last.
    GraphicTemplate(
        "title.top5", GraphicCategory.TITLE, GraphicStyle.SPORTS_3D, EnterMotion.FADE, ExitMotion.FADE, HoldMotion.NONE,
        FromSide.BOTTOM, Backdrop.NONE, 7000, 0.5f, 0.5f, emptySet(), titleTexts, emptyList(),
        listOf("title", "rows"),
    ) { topFive() },
)

/** The five names typed in the second line, split at commas; placeholders where fewer were typed. */
internal fun rankedNames(typed: String?, rtl: Boolean): List<String> {
    val names = typed.orEmpty().split('،', ',', '|', '\n').map { it.trim() }.filter { it.isNotEmpty() }.take(5)
    return List(5) { i -> names.getOrNull(i) ?: if (rtl) "الاسم ${i + 1}" else "Name ${i + 1}" }
}

private fun Painter.topFive() {
    val color = accent(Colors.GOLD)
    val names = rankedNames(spec.texts[TextField.SUBTITLE], rtl)
    val width = minOf(w - 160f, 980f)
    val row = minOf(130f, (h - 340f) / 5.6f)
    val top = cy - row * 2.5f + 40f
    val way = if (rtl) -1f else 1f
    val near = cx - way * width / 2
    part("title", cx, top - row) {
        val shown = easeOut(ramp(time, 0f, 0.5f))
        text(
            said(TextField.TITLE, if (rtl) "أفضل 5" else "TOP 5"), cx, top - row * 0.9f, row * 0.7f, textColor(),
            maxWidth = width, shadow = softShadow(),
        )
        rect(Box.centred(cx, top - row * 0.35f, width * 0.4f * shown, 8f), color, radius = 4f)
    }
    part("rows", cx, cy) {
        for (rank in 5 downTo 1) {
            val i = rank - 1
            // Fifth comes first; each one a beat after the one before, and first place
            // lands by the middle of the graphic however short it is.
            val beat = (duration * 0.5f / 5.5f).coerceIn(0.12f, 0.55f)
            val begin = beat + (5 - rank) * beat
            val p = easeOut(ramp(time, begin, begin + beat * 0.85f))
            if (p <= 0f) continue
            val y = top + row * i + row / 2
            val box = Box.centred(cx, y, width, row * 0.82f)
            group(dx = -way * (1f - p) * 120f, alpha = p) {
                val first = rank == 1
                rect(box, if (first) Colors.alpha(color, 0.92f) else Colors.alpha(panelColor(Colors.INK), 0.86f), radius = 18f, shadow = softShadow(0.7f))
                val badge = Box.centred(near + way * row * 0.5f, y, row * 0.74f, row * 0.74f)
                oval(badge.cx, badge.cy, badge.w / 2, color = if (first) Colors.WHITE else color)
                text(ltr("$rank"), badge.cx, badge.cy + row * 0.02f, row * 0.48f, if (first) color else Colors.on(color))
                val anchor = if (rtl) Anchor.RIGHT else Anchor.LEFT
                text(
                    names[i], near + way * row * 1.05f, y, row * 0.42f,
                    if (first) Colors.on(color) else textOn(panelColor(Colors.INK)), anchor, width - row * 1.3f,
                )
                if (first) burst(badge.cx, badge.cy, 14, Colors.WHITE, row * 1.1f, from = begin + beat * 0.5f)
            }
        }
    }
}
