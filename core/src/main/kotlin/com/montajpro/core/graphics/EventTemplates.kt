package com.montajpro.core.graphics

import kotlin.math.sin

/** The words of one event, ready to be laid out by any of the event designs. */
internal class EventStory(
    val headline: String,
    /** Who it happened to, or what the new state is. */
    val detail: String,
    /** The second line: the team, or the player who left. */
    val sub: String,
    val minute: String,
)

private val playerEvents = setOf(
    MatchEvent.GOAL, MatchEvent.GREAT_GOAL, MatchEvent.PENALTY_GOAL, MatchEvent.OWN_GOAL,
    MatchEvent.YELLOW_CARD, MatchEvent.RED_CARD, MatchEvent.SECOND_YELLOW, MatchEvent.INJURY,
)

internal fun Painter.story(): EventStory {
    val event = spec.event
    val headline = said(TextField.TITLE, word(event.word))
    val team = teamName(spec.team)
    val detail: String
    val sub: String
    when {
        event in playerEvents -> {
            detail = playerName()
            sub = team
        }
        event == MatchEvent.SUBSTITUTION -> {
            detail = "${word(Word.IN)}: ${playerName()}"
            sub = "${word(Word.OUT)}: ${secondName()}"
        }
        event == MatchEvent.HALF_TIME || event == MatchEvent.FULL_TIME || event == MatchEvent.SECOND_HALF -> {
            // In an Arabic line the home team is written first and so stands on the right.
            detail = "${teamName(TeamSide.HOME)}  ${scoreValue(TeamSide.HOME)} - ${scoreValue(TeamSide.AWAY)}  ${teamName(TeamSide.AWAY)}"
            sub = competition()
        }
        event == MatchEvent.ADDED_TIME -> {
            detail = ltr("+${said(TextField.VALUE, "5")}")
            sub = competition()
        }
        event == MatchEvent.VAR_GOAL || event == MatchEvent.VAR_NO_GOAL -> {
            detail = team
            sub = word(Word.VAR_REVIEW)
        }
        else -> {
            detail = team
            sub = competition()
        }
    }
    return EventStory(headline, said(TextField.SUBTITLE, detail), sub, minuteMark())
}

private val eventTexts = listOf(
    TextField.TITLE, TextField.SUBTITLE, TextField.MINUTE, TextField.PLAYER_NAME, TextField.SECOND_NAME,
    TextField.VALUE, TextField.HOME_NAME, TextField.AWAY_NAME, TextField.HOME_SCORE, TextField.AWAY_SCORE,
)
private val eventUses = setOf(Uses.TEAM, Uses.EVENT, Uses.PLAYER, Uses.SECOND_PLAYER)
private val eventLogos = listOf(PictureSlot.HOME_LOGO, PictureSlot.AWAY_LOGO)
private val eventParts = listOf("panel", "icon", "title", "player", "subtitle", "minute", "logo")
private fun without(vararg parts: String) = eventParts - parts.toSet()

private fun event(
    id: String,
    style: GraphicStyle,
    enter: EnterMotion,
    exit: ExitMotion,
    hold: HoldMotion = HoldMotion.NONE,
    from: FromSide = FromSide.BOTTOM,
    backdrop: Backdrop = Backdrop.NONE,
    durationMs: Int = 3500,
    anchorX: Float = 0.5f,
    anchorY: Float = 0.5f,
    parts: List<String> = eventParts,
    draw: Painter.() -> Unit,
) = GraphicTemplate(
    id, GraphicCategory.EVENT, style, enter, exit, hold, from, backdrop, durationMs, anchorX, anchorY,
    eventUses, eventTexts, eventLogos, parts, draw,
)

private fun Painter.teamCrest(box: Box) = crest(spec.team, box)

internal val EVENT_TEMPLATES: List<GraphicTemplate> = listOf(
    // A broadcast strap in the lower third: icon block, two lines, crest.
    event("event.strap", GraphicStyle.BROADCAST, EnterMotion.SLIDE, ExitMotion.SLIDE, HoldMotion.SHINE, anchorY = 0.82f, parts = without("subtitle")) {
        val story = story()
        val color = eventColor(spec.event)
        val bw = stage.barWidth
        val way = if (rtl) -1f else 1f
        val start = cx - way * bw / 2
        val y = minOf(stage.bottom - 110f, h * 0.84f)
        part("panel", cx, y) {
            panel(Box(cx - bw / 2, y - 85f, bw, 170f), panelColor(), 18f)
            line(cx - bw / 2, y + 85f, bw, 10f, color)
        }
        part("icon", start + way * 95f, y, 1) {
            panel(Box.centred(start + way * 95f, y - 6f, 190f, 192f), color, 18f)
            eventIcon(spec.event, start + way * 95f, y - 6f, 130f)
        }
        val textStart = start + way * 220f
        val anchor = if (rtl) Anchor.RIGHT else Anchor.LEFT
        val room = bw - 420f
        part("title", textStart, y - 32f, 2) { text(story.headline, textStart, y - 34f, 66f, textColor(), anchor, room) }
        part("player", textStart, y + 44f, 3) {
            val line = listOf(story.detail, story.sub).filter { it.isNotBlank() }.joinToString("  |  ")
            text(line, textStart, y + 44f, 34f, Colors.alpha(textColor(), 0.85f), anchor, room, bold = false)
        }
        part("logo", start + way * (bw - 100f), y, 3) { teamCrest(Box.centred(start + way * (bw - 100f), y, 128f)) }
        if (story.minute.isNotEmpty()) {
            part("minute", start + way * (bw - 100f), y - 124f, 4) {
                panel(Box.centred(start + way * (bw - 100f), y - 118f, 150f, 62f), accent(Colors.WHITE), 12f)
                text(story.minute, start + way * (bw - 100f), y - 118f, 40f, textOn(accent(Colors.WHITE)), maxWidth = 130f)
            }
        }
    },

    // A full-screen shout with slanted bands, sparks and a shake.
    event("event.burst", GraphicStyle.DYNAMIC, EnterMotion.ZOOM_OUT, ExitMotion.ZOOM, HoldMotion.SHAKE, durationMs = 3000, parts = without("minute")) {
        val story = story()
        val color = eventColor(spec.event)
        part("panel", cx, cy) {
            val heights = listOf(-170f to 90f, -60f to 250f, 210f to 60f)
            heights.forEachIndexed { i, (offset, thick) ->
                val grow = easeOut(ramp(time, i * 0.07f, 0.45f + i * 0.07f))
                val reach = (w + 300f) * grow
                val left = if (i % 2 == 0) -150f else w + 150f - reach
                val fill = if (i == 1) color else Colors.alpha(if (i == 0) teamTrim else Colors.darken(color, 0.4f), 0.92f)
                poly(fill, left + 60f, cy + offset, left + reach + 60f, cy + offset - 50f, left + reach - 60f, cy + offset + thick - 50f, left - 60f, cy + offset + thick)
            }
            burst(cx, cy, 46, Colors.WHITE, maxOf(w, h) * 0.55f, from = 0.1f, seconds = 1.3f)
        }
        part("icon", cx, cy - 310f, 1) { eventIcon(spec.event, cx, cy - 300f, 230f) }
        part("title", cx, cy + 10f, 2) {
            val ink = textColor(Colors.on(color))
            val grow = 1f + 0.5f * (1f - easeOut(ramp(time, 0.15f, 0.55f)))
            group(scale = grow, pivotX = cx, pivotY = cy + 20f) {
                text(story.headline, cx, cy + 22f, 190f, ink, maxWidth = w - 80f, shadow = softShadow())
            }
        }
        part("player", cx, cy + 215f, 3) {
            text(story.detail, cx, cy + 215f, 62f, textColor(), maxWidth = w - 80f, shadow = softShadow(), stroke = Stroke(0x80000000.toInt(), 2f))
        }
        part("subtitle", cx, cy + 300f, 4) {
            val line = listOf(story.sub, story.minute).filter { it.isNotBlank() }.joinToString("   ")
            text(line, cx, cy + 305f, 40f, accent(Colors.WHITE), maxWidth = w - 80f, shadow = softShadow())
        }
        part("logo", cx, cy + 420f, 5) { teamCrest(Box.centred(cx, minOf(cy + 420f, h - 90f), 140f)) }
    },

    // A magazine-like upright card.
    event("event.card", GraphicStyle.EDITORIAL, EnterMotion.FLIP, ExitMotion.FLIP) {
        val story = story()
        val color = eventColor(spec.event)
        val box = Box.centred(cx, cy, 620f, 800f)
        val paper = panelColor(0xFFF5F2EA.toInt())
        val ink = textColor(Colors.on(paper))
        part("panel", cx, cy) {
            panel(box, paper, 10f)
            rect(Box(box.x, box.y, box.w, 340f), color, 10f)
            rect(Box(box.x, box.y + 300f, box.w, 40f), color)
            rect(Box(if (rtl) box.right - 140f else box.x + 40f, box.y + 515f, 100f, 12f), color)
        }
        part("icon", cx, box.y + 180f, 1) { eventIcon(spec.event, cx, box.y + 180f, 250f) }
        part("logo", box.right - 85f, box.y + 340f, 2) {
            oval(box.right - 100f, box.y + 340f, 74f, color = paper, shadow = softShadow(0.5f))
            teamCrest(Box.centred(box.right - 100f, box.y + 340f, 108f))
        }
        if (story.minute.isNotEmpty()) {
            part("minute", box.x + 100f, box.y + 340f, 2) {
                oval(box.x + 110f, box.y + 340f, 74f, color = Colors.INK, shadow = softShadow(0.5f))
                text(story.minute, box.x + 110f, box.y + 340f, 50f, Colors.WHITE, maxWidth = 120f)
            }
        }
        val anchor = if (rtl) Anchor.RIGHT else Anchor.LEFT
        val x = if (rtl) box.right - 40f else box.x + 40f
        part("title", cx, box.y + 455f, 3) {
            text(story.headline, x, box.y + 455f, 80f, ink, anchor, box.w - 80f)
        }
        part("player", cx, box.y + 610f, 4) { text(story.detail, x, box.y + 600f, 52f, ink, anchor, box.w - 80f) }
        part("subtitle", cx, box.y + 700f, 5) {
            text(story.sub, x, box.y + 690f, 36f, Colors.alpha(ink, 0.65f), anchor, box.w - 80f, bold = false)
        }
    },

    // A small, quiet pill at the top.
    event("event.pill", GraphicStyle.MINIMAL, EnterMotion.REVEAL, ExitMotion.REVEAL, from = FromSide.LEFT, anchorY = 0.1f, parts = without("logo")) {
        val story = story()
        val color = eventColor(spec.event)
        val width = minOf(w - 80f, 880f)
        val way = if (rtl) -1f else 1f
        val y = stage.top + 70f
        val start = cx - way * width / 2
        part("panel", cx, y) { panel(Box(cx - width / 2, y - 58f, width, 116f), panelColor(0xF2FFFFFF.toInt()), 58f) }
        val ink = textColor(Colors.on(panelColor(Colors.WHITE)))
        part("icon", start + way * 58f, y, 1) {
            oval(start + way * 58f, y, 50f, color = Colors.alpha(color, 0.22f))
            eventIcon(spec.event, start + way * 58f, y, 70f)
        }
        val anchor = if (rtl) Anchor.RIGHT else Anchor.LEFT
        val x = start + way * 130f
        part("title", x, y - 20f, 2) { text(story.headline, x, y - 21f, 40f, ink, anchor, width - 300f) }
        part("player", x, y + 28f, 3) {
            text(story.detail, x, y + 27f, 28f, Colors.alpha(ink, 0.7f), anchor, width - 300f, bold = false)
        }
        part("minute", start + way * (width - 75f), y, 3) {
            val mx = start + way * (width - 75f)
            if (story.minute.isNotEmpty()) {
                text(story.minute, mx, y, 44f, ink, maxWidth = 120f)
            } else {
                teamCrest(Box.centred(mx, y, 86f))
            }
        }
        part("subtitle", cx, y + 95f, 4) {
            line(cx - width / 2 + 60f, y + 66f, width - 120f, 6f, color)
            text(story.sub, cx, y + 106f, 28f, Colors.WHITE, shadow = softShadow())
        }
    },

    // A technical screen with corner marks and a scanning line.
    event("event.screen", GraphicStyle.NEON, EnterMotion.GLITCH, ExitMotion.GLITCH, HoldMotion.FLICKER) {
        val story = story()
        val color = Colors.bright(eventColor(spec.event))
        val width = minOf(w - 80f, 1100f)
        val box = Box.centred(cx, cy, width, 640f)
        part("panel", cx, cy) {
            panel(box, panelColor(0xE60A0F1E.toInt()), 6f)
            var y = box.y + 6f
            while (y < box.bottom) {
                rect(Box(box.x, y, box.w, 2f), 0x0DFFFFFF)
                y += 14f
            }
            val scan = box.y + (time * 260f) % box.h
            rect(Box(box.x, scan, box.w, 5f), Colors.alpha(color, 0.7f), shadow = glow(color, 30f))
            val arm = 90f
            for ((x, sx) in listOf(box.x to 1f, box.right to -1f)) {
                for ((yy, sy) in listOf(box.y to 1f, box.bottom to -1f)) {
                    rect(Box(minOf(x, x + sx * arm), yy - 5f, arm, 10f), color, shadow = glow(color, 20f))
                    rect(Box(x - 5f, minOf(yy, yy + sy * arm), 10f, arm), color, shadow = glow(color, 20f))
                }
            }
        }
        part("subtitle", cx, box.y + 70f, 1) {
            val head = story.sub.ifBlank { teamName(spec.team) }
            val on = (time * 3f).toInt() % 2 == 0
            oval(box.x + 56f, box.y + 70f, 14f, color = if (on) Colors.RED else Colors.alpha(Colors.RED, 0.3f))
            text(head, cx, box.y + 70f, 38f, color, maxWidth = box.w - 200f)
        }
        part("icon", cx, box.y + 235f, 2) { eventIcon(spec.event, cx, box.y + 230f, 210f) }
        part("title", cx, box.y + 420f, 3) {
            text(story.headline, cx, box.y + 420f, 110f, textColor(), maxWidth = box.w - 80f, shadow = glow(color, 46f))
        }
        part("player", cx, box.y + 540f, 4) { text(story.detail, cx, box.y + 535f, 48f, textColor(), maxWidth = box.w - 260f) }
        part("minute", box.right - 90f, box.bottom - 60f, 5) { text(story.minute, box.right - 100f, box.bottom - 62f, 46f, color, maxWidth = 150f) }
        part("logo", box.x + 90f, box.bottom - 70f, 5) { teamCrest(Box.centred(box.x + 96f, box.bottom - 76f, 104f)) }
    },

    // Two stacked bands: made for a change of players, and reads well for any two lines.
    event("event.split", GraphicStyle.SPORTS_3D, EnterMotion.STAGGER, ExitMotion.STAGGER, anchorY = 0.76f, parts = without("icon")) {
        val story = story()
        val color = eventColor(spec.event)
        val sub = spec.event == MatchEvent.SUBSTITUTION
        val width = minOf(stage.barWidth, 900f)
        val bottom = minOf(stage.bottom - 20f, h * 0.9f)
        val top = bottom - 330f
        val left = cx - width / 2
        val way = if (rtl) -1f else 1f
        val start = cx - way * width / 2
        val anchor = if (rtl) Anchor.RIGHT else Anchor.LEFT
        part("panel", cx, top + 45f, 0) {
            val head = Box(left, top, width, 90f)
            panel(slant(head, 20f), down(head, Colors.lighten(color, 0.15f), Colors.darken(color, 0.2f)))
        }
        part("title", cx, top + 45f, 0) { text(story.headline, cx + 10f, top + 46f, 52f, textOn(color), maxWidth = width - 280f) }
        part("logo", start + way * 70f, top + 45f, 1) { teamCrest(Box.centred(start + way * 70f, top + 44f, 76f)) }
        part("minute", start + way * (width - 70f), top + 45f, 1) {
            text(story.minute, start + way * (width - 80f), top + 46f, 44f, textOn(color), maxWidth = 120f)
        }
        val rows = if (sub) {
            listOf(
                Triple("player", playerName() to playerNumber(), true),
                Triple("subtitle", secondName() to secondNumber(), false),
            )
        } else {
            listOf(
                Triple("player", story.detail to "", true),
                Triple("subtitle", story.sub to "", false),
            )
        }
        rows.forEachIndexed { i, (id, content, first) ->
            val (name, number) = content
            val y = top + 155f + i * 110f
            if (name.isBlank()) return@forEachIndexed
            part(id, cx, y, i + 2) {
                val row = Box(left, y - 52f, width, 104f)
                panel(slant(row, 20f), down(row, 0xFFFFFFFF.toInt(), 0xFFDDE1E8.toInt()))
                val badge = start + way * 80f
                if (sub) {
                    oval(badge, y, 40f, color = if (first) Colors.GREEN else Colors.RED)
                    arrow(badge, y, 48f, first, Colors.WHITE)
                    text(name, start + way * 145f, y, 48f, Colors.INK, anchor, width - 300f)
                    text(number, start + way * (width - 75f), y, 58f, Colors.darken(color, 0.3f), maxWidth = 100f)
                } else if (first) {
                    eventIcon(spec.event, badge, y, 76f)
                    text(name, start + way * 145f, y, 50f, Colors.INK, anchor, width - 200f)
                } else {
                    rect(Box.centred(start + way * 80f, y, 14f, 68f), color)
                    text(name, start + way * 145f, y, 38f, Colors.alpha(Colors.INK, 0.8f), anchor, width - 200f, bold = false)
                }
            }
        }
    },

    // A fourth official's lamp board: one big figure made of light.
    event("event.board", GraphicStyle.DARK, EnterMotion.BOUNCE, ExitMotion.FADE, HoldMotion.PULSE, parts = without("minute")) {
        val story = story()
        val color = Colors.bright(eventColor(spec.event))
        val box = Box.centred(cx, cy, 640f, 700f)
        val screen = Box(box.x + 40f, box.y + 110f, box.w - 80f, 380f)
        part("panel", cx, cy) {
            panel(Shape.Rect(box, 44f), down(box, 0xFF2A2E36.toInt(), 0xFF14161B.toInt()), edge = 0xFF4A505C.toInt())
            rect(screen, 0xFF050607.toInt(), 16f)
            var y = screen.y + 14f
            while (y < screen.bottom - 8f) {
                var x = screen.x + 14f
                while (x < screen.right - 8f) {
                    oval(x, y, 3f, color = 0xFF1B2026.toInt())
                    x += 22f
                }
                y += 22f
            }
        }
        part("title", cx, box.y + 56f, 1) { text(story.headline, cx, box.y + 58f, 54f, textColor(), maxWidth = box.w - 60f) }
        part("icon", cx, screen.cy, 2) {
            when {
                spec.event == MatchEvent.ADDED_TIME ->
                    text(ltr("+${said(TextField.VALUE, "5")}"), cx, screen.cy, 260f, color, maxWidth = screen.w - 40f, shadow = glow(color, 50f))
                spec.event == MatchEvent.SUBSTITUTION -> {
                    text(playerNumber(), cx - 130f, screen.cy, 210f, Colors.GREEN, maxWidth = 220f, shadow = glow(Colors.GREEN, 40f))
                    text(secondNumber(), cx + 130f, screen.cy, 210f, Colors.RED, maxWidth = 220f, shadow = glow(Colors.RED, 40f))
                    rect(Box.centred(cx, screen.cy, 5f, screen.h - 80f), 0x66FFFFFF)
                }
                else -> eventIcon(spec.event, cx, screen.cy, 270f + sin(time * 4f) * 6f)
            }
        }
        part("player", cx, box.bottom - 150f, 3) { text(story.detail.takeIf { spec.event != MatchEvent.ADDED_TIME }.orEmpty(), cx, box.bottom - 150f, 50f, textColor(), maxWidth = box.w - 60f) }
        part("subtitle", cx, box.bottom - 70f, 4) {
            val line = listOf(story.sub, story.minute).filter { it.isNotBlank() }.joinToString("   ")
            text(line.ifBlank { teamName(spec.team) }, cx, box.bottom - 68f, 36f, color, maxWidth = box.w - 200f)
        }
        part("logo", box.x + 70f, box.bottom - 70f, 5) { teamCrest(Box.centred(box.x + 70f, box.bottom - 68f, 84f)) }
    },
)
