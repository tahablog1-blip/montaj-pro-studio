package com.montajpro.core.graphics

import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val playerLogos = listOf(PictureSlot.HOME_LOGO, PictureSlot.AWAY_LOGO, PictureSlot.PHOTO)

private fun player(
    id: String,
    style: GraphicStyle,
    enter: EnterMotion,
    exit: ExitMotion,
    parts: List<String>,
    texts: List<TextField>,
    hold: HoldMotion = HoldMotion.NONE,
    from: FromSide = FromSide.BOTTOM,
    backdrop: Backdrop = Backdrop.NONE,
    durationMs: Int = 4500,
    anchorY: Float = 0.5f,
    uses: Set<Uses> = setOf(Uses.TEAM, Uses.PLAYER),
    pictures: List<PictureSlot> = playerLogos,
    draw: Painter.() -> Unit,
) = GraphicTemplate(
    id, GraphicCategory.PLAYER, style, enter, exit, hold, from, backdrop, durationMs, 0.5f, anchorY, uses, texts,
    pictures, parts, draw,
)

private fun Painter.position(): String = said(TextField.SUBTITLE, playerAt(spec.player)?.position.orEmpty())

private fun Painter.title(): String = said(TextField.TITLE, word(spec.award.word))

private fun Painter.figure(field: TextField, fallback: String): String = said(field, fallback)

private fun number(value: String): Int = value.trim().toIntOrNull() ?: 0

internal val PLAYER_TEMPLATES: List<GraphicTemplate> = listOf(
    player(
        "player.strap", GraphicStyle.BROADCAST, EnterMotion.SLIDE, ExitMotion.SLIDE,
        listOf("panel", "number", "player", "subtitle", "logo", "photo"),
        listOf(TextField.PLAYER_NAME, TextField.PLAYER_NUMBER, TextField.SUBTITLE),
        hold = HoldMotion.SHINE, from = FromSide.RIGHT, anchorY = 0.82f,
    ) {
        val width = minOf(stage.barWidth, 900f)
        val way = if (rtl) -1f else 1f
        val start = cx - way * width / 2
        val y = minOf(stage.bottom - 100f, h * 0.84f)
        val anchor = if (rtl) Anchor.RIGHT else Anchor.LEFT
        part("panel", cx, y) {
            val body = Box(cx - width / 2, y - 65f, width, 130f)
            panel(slant(body, if (rtl) -30f else 30f), across(body, teamColor, Colors.darken(teamColor, 0.4f)))
            line(cx - width / 2, y + 65f, width, 9f, teamTrim)
        }
        part("number", start + way * 82f, y, 1) {
            val x = start + way * 82f
            panel(Box.centred(x, y - 18f, 164f, 184f), Colors.WHITE, 16f)
            text(playerNumber(), x, y - 18f, 104f, Colors.darken(teamColor, 0.2f), maxWidth = 145f)
        }
        // A cut-out above the strap when there is a photograph.
        if (picture(PictureSlot.PHOTO).isNotEmpty()) {
            part("photo", start + way * 82f, y - 250f, 3) {
                portrait(PictureSlot.PHOTO, Box.centred(start + way * 105f, y - 230f, 220f), circle = true, ground = Colors.alpha(teamColor, 0.9f))
            }
        }
        val x = start + way * 195f
        val ink = textOn(teamColor)
        part("player", x, y - 20f, 2) { text(playerName(), x, y - 20f, 60f, ink, anchor, width - 340f) }
        part("subtitle", x, y + 38f, 3) {
            val line = listOf(position(), teamName(spec.team)).filter { it.isNotBlank() }.joinToString("  •  ")
            text(line, x, y + 38f, 30f, Colors.alpha(ink, 0.85f), anchor, width - 340f, bold = false)
        }
        part("logo", start + way * (width - 75f), y, 4) { crest(spec.team, Box.centred(start + way * (width - 70f), y, 108f)) }
    },

    player(
        "player.card", GraphicStyle.CINEMATIC, EnterMotion.CINEMATIC, ExitMotion.ZOOM,
        listOf("decoration", "panel", "photo", "number", "player", "subtitle", "logo", "title"),
        listOf(TextField.TITLE, TextField.PLAYER_NAME, TextField.PLAYER_NUMBER, TextField.SUBTITLE),
        hold = HoldMotion.FLOAT, backdrop = Backdrop.DIM, durationMs = 5000,
    ) {
        val box = Box.centred(cx, cy, 660f, 880f)
        part("decoration", cx, cy) {
            val turn = time * 9f
            group(rotate = turn, pivotX = cx, pivotY = cy - 80f) {
                for (i in 0 until 14) {
                    val angle = i * (Math.PI * 2 / 14).toFloat()
                    val reach = 900f
                    shape(
                        Shape.Poly(
                            listOf(
                                cx, cy - 80f, cx + cos(angle - 0.07f) * reach, cy - 80f + sin(angle - 0.07f) * reach,
                                cx + cos(angle + 0.07f) * reach, cy - 80f + sin(angle + 0.07f) * reach,
                            ),
                        ),
                        Fill.Radial(cx, cy - 80f, reach, listOf(Colors.alpha(teamColor, 0.55f), Colors.alpha(teamColor, 0f))),
                    )
                }
            }
        }
        part("panel", cx, cy) {
            panel(Shape.Rect(box, 36f), Fill.Linear(box.x, box.y, box.right, box.bottom, listOf(Colors.darken(teamColor, 0.15f), 0xFF0B0D14.toInt())), edge = accent())
        }
        part("photo", cx, box.y + 300f, 1) {
            val frame = Box(box.x + 24f, box.y + 24f, box.w - 48f, 560f)
            portrait(PictureSlot.PHOTO, frame, radius = 24f, ground = 0x22FFFFFF)
            group(clip = Shape.Rect(frame, 24f)) {
                shape(Shape.Rect(Box(frame.x, frame.bottom - 200f, frame.w, 200f)), Fill.Linear(frame.x, frame.bottom - 200f, frame.x, frame.bottom, listOf(Colors.CLEAR, 0xE60B0D14.toInt())))
                val light = frame.x + ((time * 0.45f) % 1.8f - 0.4f) * frame.w
                shape(Shape.Poly(listOf(light, frame.y, light + 70f, frame.y, light - 110f, frame.bottom, light - 180f, frame.bottom)), Fill.Solid(0x1FFFFFFF))
            }
        }
        part("number", box.x + 110f, box.y + 110f, 2) {
            text(playerNumber(), box.x + 120f, box.y + 115f, 150f, accent(), maxWidth = 180f, shadow = softShadow())
        }
        part("logo", box.right - 105f, box.y + 105f, 2) { crest(spec.team, Box.centred(box.right - 105f, box.y + 110f, 130f)) }
        part("player", cx, box.y + 650f, 3) { text(playerName(), cx, box.y + 650f, 74f, textColor(), maxWidth = box.w - 60f, shadow = softShadow()) }
        part("subtitle", cx, box.y + 735f, 4) {
            line(cx - 120f, box.y + 700f, 240f, 4f, accent())
            val line = listOf(position(), teamName(spec.team)).filter { it.isNotBlank() }.joinToString("  •  ")
            text(line, cx, box.y + 745f, 36f, Colors.alpha(textColor(), 0.85f), maxWidth = box.w - 80f, bold = false)
        }
        part("title", cx, box.y + 825f, 5) { text(said(TextField.TITLE, word(Word.PLAYER_CARD)), cx, box.y + 825f, 28f, accent(), maxWidth = box.w - 80f) }
    },

    player(
        "player.motm", GraphicStyle.DARK, EnterMotion.FLASH, ExitMotion.FADE,
        listOf("particles", "decoration", "photo", "title", "player", "subtitle", "logo"),
        listOf(TextField.TITLE, TextField.PLAYER_NAME, TextField.PLAYER_NUMBER, TextField.SUBTITLE),
        backdrop = Backdrop.SPOTLIGHTS, durationMs = 5000,
        uses = setOf(Uses.TEAM, Uses.PLAYER, Uses.AWARD),
    ) {
        val gold = accent()
        // Short frames get a smaller portrait, so that the star above the heading stays inside.
        val radius = minOf(w * 0.31f, h * 0.22f, 270f)
        val middle = cy - if (h < 1100f) 40f else 80f
        part("particles", cx, cy) { particles(Box(0f, 0f, w, h), 55, gold, speed = 0.8f, size = 5f, seed = 3) }
        part("decoration", cx, middle, 1) {
            ring(cx, middle, radius + 22f, gold, 8f, glow(gold, 44f))
            val turn = time * 50f
            arc(cx, middle, radius + 52f, turn, 80f, gold, 6f)
            arc(cx, middle, radius + 52f, turn + 180f, 80f, gold, 6f)
        }
        part("photo", cx, middle, 2) { portrait(PictureSlot.PHOTO, Box.centred(cx, middle, radius * 2), circle = true, ground = Colors.darken(teamColor, 0.3f)) }
        part("title", cx, middle - radius - 130f, 3) {
            val y = maxOf(125f, middle - radius - 125f)
            val sparkle = 1f + 0.08f * sin(time * 5f)
            val star = (0 until 10).flatMap { i ->
                val a = i * (Math.PI / 5).toFloat() - (Math.PI / 2).toFloat()
                val r = (if (i % 2 == 0) 34f else 14f) * sparkle
                listOf(cx + cos(a) * r, y - 70f + sin(a) * r)
            }
            shape(Shape.Poly(star), Fill.Solid(gold), shadow = glow(gold, 26f))
            text(title(), cx, y, 68f, gold, maxWidth = w - 80f, shadow = softShadow())
        }
        part("player", cx, middle + radius + 110f, 4) {
            text(playerName(), cx, middle + radius + 115f, 86f, textColor(), maxWidth = w - 90f, shadow = softShadow())
        }
        part("subtitle", cx, middle + radius + 205f, 5) {
            val line = listOf(ltr("#${playerNumber()}"), position(), teamName(spec.team)).filter { it.isNotBlank() }.joinToString("  •  ")
            text(line, cx, middle + radius + 205f, 40f, gold, maxWidth = w - 90f)
        }
        part("logo", cx + radius, middle + radius, 6) {
            oval(cx + radius * 0.82f, middle + radius * 0.72f, 78f, color = Colors.INK, stroke = Stroke(gold, 5f))
            crest(spec.team, Box.centred(cx + radius * 0.82f, middle + radius * 0.72f, 108f))
        }
    },

    player(
        "player.stats", GraphicStyle.EDITORIAL, EnterMotion.STAGGER, ExitMotion.FADE,
        listOf("panel", "photo", "player", "subtitle", "title", "stats", "logo"),
        listOf(TextField.TITLE, TextField.PLAYER_NAME, TextField.PLAYER_NUMBER, TextField.SUBTITLE, TextField.GOALS, TextField.ASSISTS),
        durationMs = 6000,
    ) {
        val wide = stage.landscape
        val box = if (wide) Box.centred(cx, cy, 1240f, 720f) else Box.centred(cx, cy, minOf(w - 80f, 880f), 1160f.coerceAtMost(h - 120f))
        val paper = panelColor(0xFFF7F4EE.toInt())
        val ink = textColor(Colors.on(paper))
        val short = box.h < 1000f && !wide
        val photo = if (wide) {
            Box(if (rtl) box.right - 520f else box.x, box.y, 520f, box.h)
        } else {
            Box(box.x, box.y, box.w, if (short) 400f else 580f)
        }
        val words = if (wide) {
            Box(if (rtl) box.x else box.x + 520f, box.y, box.w - 520f, box.h)
        } else {
            Box(box.x, photo.bottom, box.w, box.h - photo.h)
        }
        part("panel", cx, cy) { panel(box, paper, 8f) }
        part("photo", photo.cx, photo.cy, 1) {
            rect(photo, teamColor, 8f)
            portrait(PictureSlot.PHOTO, photo, radius = 8f, ground = 0x1AFFFFFF)
            text(playerNumber(), photo.x + 90f, photo.y + 90f, 130f, 0xCCFFFFFF.toInt(), maxWidth = 170f)
        }
        part("logo", photo.right - 90f, photo.y + 90f, 2) { crest(spec.team, Box.centred(photo.right - 90f, photo.y + 90f, 120f)) }
        val anchor = if (rtl) Anchor.RIGHT else Anchor.LEFT
        val x = if (rtl) words.right - 40f else words.x + 40f
        val gap = if (wide) 60f else if (short) 0f else 30f
        part("title", words.cx, words.y + 45f, 2) { text(said(TextField.TITLE, teamName(spec.team)), x, words.y + 40f + gap, 32f, teamColor.takeIf { Colors.brightness(it) < 0.6f } ?: ink, anchor, words.w - 80f) }
        part("player", words.cx, words.y + 110f, 3) { text(playerName(), x, words.y + 105f + gap, 66f, ink, anchor, words.w - 80f) }
        part("subtitle", words.cx, words.y + 170f, 4) { text(position(), x, words.y + 165f + gap, 30f, Colors.alpha(ink, 0.6f), anchor, words.w - 80f, bold = false) }
        val goals = figure(TextField.GOALS, "1")
        val assists = figure(TextField.ASSISTS, "1")
        val cells = listOf(
            Word.GOALS to counted(number(goals)).toString(),
            Word.ASSISTS to counted(number(assists)).toString(),
            Word.CONTRIBUTIONS to counted(number(goals) + number(assists)).toString(),
        )
        val way = if (rtl) -1f else 1f
        val cell = (words.w - 80f) / 3
        val y = words.y + (if (wide) 330f + gap else if (short) 270f else 300f)
        cells.forEachIndexed { i, (label, value) ->
            val centre = (if (rtl) words.right - 40f else words.x + 40f) + way * cell * (i + 0.5f)
            part("stats", centre, y, i + 4) {
                rect(Box.centred(centre, y + 30f, cell - 20f, 200f.coerceAtMost((words.bottom - y) * 1.4f)), Colors.alpha(teamColor, 0.1f), 18f)
                text(value, centre, y, 96f, ink, maxWidth = cell - 40f)
                text(word(label), centre, y + 82f, 28f, Colors.alpha(ink, 0.65f), maxWidth = cell - 30f)
            }
        }
    },

    player(
        "player.compare", GraphicStyle.SPORTS_3D, EnterMotion.SLIDE, ExitMotion.SLIDE,
        listOf("photo", "player", "stats", "title"),
        listOf(
            TextField.TITLE, TextField.PLAYER_NAME, TextField.SECOND_NAME, TextField.PLAYER_NUMBER, TextField.SECOND_NUMBER,
            TextField.GOALS, TextField.ASSISTS, TextField.VALUE, TextField.SECOND_GOALS, TextField.SECOND_ASSISTS,
            TextField.SECOND_VALUE,
        ),
        backdrop = Backdrop.GRADIENT, durationMs = 6000,
        uses = setOf(Uses.TEAM, Uses.PLAYER, Uses.SECOND_PLAYER),
        pictures = listOf(PictureSlot.PHOTO, PictureSlot.SECOND_PHOTO, PictureSlot.HOME_LOGO, PictureSlot.AWAY_LOGO),
    ) {
        // The second player is looked up in the same team's list; type a name to compare across teams.
        val otherColor = chosen(ColorRole.SECONDARY) ?: match.team(if (spec.team == TeamSide.HOME) TeamSide.AWAY else TeamSide.HOME).primary.toInt()
        val width = minOf(w - 60f, 1000f)
        val tight = h < 1100f
        val photoSize = if (tight) 230f else 340f
        val top = cy - (photoSize + 530f) / 2 + 20f
        val rows = listOf(
            Triple(word(Word.GOALS), figure(TextField.GOALS, "2"), figure(TextField.SECOND_GOALS, "1")),
            Triple(word(Word.ASSISTS), figure(TextField.ASSISTS, "1"), figure(TextField.SECOND_ASSISTS, "2")),
            Triple(word(Word.RATING), figure(TextField.VALUE, "8.4"), figure(TextField.SECOND_VALUE, "7.9")),
        )
        part("title", cx, top - 40f) {
            text(said(TextField.TITLE, word(Word.COMPARISON)), cx, maxOf(60f, top - 40f), 52f, textColor(), maxWidth = w - 80f, shadow = softShadow())
        }
        val firstX = cx - (if (rtl) -1f else 1f) * width / 4
        val secondX = cx + (if (rtl) -1f else 1f) * width / 4
        listOf(
            Triple(firstX, PictureSlot.PHOTO, teamColor),
            Triple(secondX, PictureSlot.SECOND_PHOTO, otherColor),
        ).forEachIndexed { i, (x, slot, color) ->
            val name = if (i == 0) playerName() else secondName()
            val shirt = if (i == 0) playerNumber() else secondNumber()
            part("photo", x, top + photoSize / 2, i + 1) {
                val frame = Box.centred(x, top + photoSize / 2 + 20f, photoSize, photoSize)
                rect(Box(frame.x - 8f, frame.y - 8f, frame.w + 16f, frame.h + 16f), color, 28f, shadow = softShadow())
                portrait(slot, frame, radius = 22f, ground = Colors.darken(color, 0.45f))
            }
            part("player", x, top + photoSize + 90f, i + 2) {
                text(name, x, top + photoSize + 88f, 50f, textColor(), maxWidth = width / 2 - 40f, shadow = softShadow())
                text(ltr("#$shirt"), x, top + photoSize + 145f, 30f, Colors.alpha(textColor(), 0.75f), maxWidth = width / 2 - 40f)
            }
        }
        rows.forEachIndexed { i, (label, first, second) ->
            val y = top + photoSize + 240f + i * 110f
            val a = first.toFloatOrNull() ?: 0f
            val b = second.toFloatOrNull() ?: 0f
            val total = (a + b).coerceAtLeast(0.001f)
            val grow = easeOut(ramp(time, 0.5f + i * 0.15f, 1.3f + i * 0.15f))
            part("stats", cx, y, i + 3) {
                panel(Box(cx - width / 2, y - 48f, width, 96f), panelColor(0xD9101420.toInt()), 20f, lifted = false)
                text(label, cx, y - 14f, 30f, textColor(), maxWidth = width / 3)
                val half = width / 2 - 150f
                val way = if (rtl) -1f else 1f
                listOf(Triple(a, first, teamColor), Triple(b, second, otherColor)).forEachIndexed { side, (value, shown, color) ->
                    // The first player's bar grows towards his own half.
                    val dir = if (side == 0) -way else way
                    val length = half * (value / total) * grow
                    rect(Box(if (dir < 0) cx - length - 4f else cx + 4f, y + 14f, length, 18f), color, 9f)
                    text(shown, cx + dir * (width / 2 - 70f), y, 54f, textColor(), maxWidth = 120f)
                }
            }
        }
    },

    player(
        "player.rating", GraphicStyle.NEON, EnterMotion.ZOOM_IN, ExitMotion.ZOOM,
        listOf("panel", "photo", "player", "stats", "title", "logo"),
        listOf(TextField.TITLE, TextField.PLAYER_NAME, TextField.PLAYER_NUMBER, TextField.VALUE),
    ) {
        val rating = figure(TextField.VALUE, "8.5")
        val target = rating.toFloatOrNull() ?: 0f
        val shown = easeOut(ramp(time, 0.25f, 1.5f))
        val color = Colors.bright(accent(if (target >= 7f) 0xFF39FF88.toInt() else if (target >= 5f) Colors.YELLOW else Colors.RED))
        val box = Box.centred(cx, cy, 700f, 860f)
        part("panel", cx, cy) { panel(box, panelColor(0xF0080B16.toInt()), 60f, edge = color) }
        part("title", cx, box.y + 75f, 1) { text(said(TextField.TITLE, word(Word.RATING)), cx, box.y + 76f, 46f, textColor(), maxWidth = box.w - 80f, shadow = glow(color, 24f)) }
        val ringY = box.y + 370f
        part("stats", cx, ringY, 2) {
            ring(cx, ringY, 220f, 0x22FFFFFF, 34f)
            arc(cx, ringY, 220f, -90f, 360f * (target / 10f).coerceIn(0f, 1f) * shown, color, 34f, glow(color, 40f))
            val number = if (target == 0f) rating else (((target * shown) * 10).roundToInt() / 10f).toString()
            if (picture(PictureSlot.PHOTO).isEmpty()) {
                text(ltr(number), cx, ringY, 150f, textColor(), maxWidth = 320f, shadow = glow(color, 40f))
            } else {
                oval(cx + 175f, ringY + 175f, 85f, color = color, shadow = glow(color, 30f))
                text(ltr(number), cx + 175f, ringY + 175f, 68f, Colors.on(color), maxWidth = 150f)
            }
        }
        if (picture(PictureSlot.PHOTO).isNotEmpty()) {
            part("photo", cx, ringY, 3) { portrait(PictureSlot.PHOTO, Box.centred(cx, ringY, 390f), circle = true, ground = 0x22FFFFFF) }
        }
        part("player", cx, box.bottom - 170f, 4) { text(playerName(), cx, box.bottom - 175f, 66f, textColor(), maxWidth = box.w - 60f) }
        part("logo", cx, box.bottom - 75f, 5) {
            crest(spec.team, Box.centred(cx - 150f, box.bottom - 80f, 82f))
            text(ltr("#${playerNumber()}"), cx + 130f, box.bottom - 80f, 46f, color, maxWidth = 150f)
        }
    },

    player(
        "player.swap", GraphicStyle.DYNAMIC, EnterMotion.SLIDE, ExitMotion.SLIDE,
        listOf("panel", "photo", "player", "title", "icon", "minute", "logo"),
        listOf(TextField.TITLE, TextField.MINUTE, TextField.PLAYER_NAME, TextField.SECOND_NAME, TextField.PLAYER_NUMBER, TextField.SECOND_NUMBER),
        from = FromSide.LEFT, uses = setOf(Uses.TEAM, Uses.PLAYER, Uses.SECOND_PLAYER),
        pictures = listOf(PictureSlot.PHOTO, PictureSlot.SECOND_PHOTO, PictureSlot.HOME_LOGO, PictureSlot.AWAY_LOGO),
        anchorY = 0.6f,
    ) {
        val width = minOf(w - 60f, 980f)
        val panelW = width / 2 - 14f
        val tall = minOf(560f, h - 260f)
        val top = cy - tall / 2 + 30f
        // Going off on the reading side, coming on after it.
        val offX = cx - (if (rtl) -1f else 1f) * (panelW / 2 + 14f)
        val onX = cx + (if (rtl) -1f else 1f) * (panelW / 2 + 14f)
        listOf(
            Triple(offX, false, secondName() to secondNumber()),
            Triple(onX, true, playerName() to playerNumber()),
        ).forEachIndexed { i, (x, coming, who) ->
            val color = if (coming) Colors.GREEN else Colors.RED
            val box = Box(x - panelW / 2, top, panelW, tall)
            part("panel", x, box.cy, i) { panel(Shape.Rect(box, 28f), down(box, Colors.darken(teamColor, 0.2f), Colors.INK), edge = color) }
            part("photo", x, box.y + (tall - 150f) / 2, i + 1) {
                portrait(if (coming) PictureSlot.PHOTO else PictureSlot.SECOND_PHOTO, Box(box.x + 18f, box.y + 18f, box.w - 36f, tall - 180f), radius = 18f)
            }
            part("player", x, box.bottom - 80f, i + 2) {
                rect(Box(box.x, box.bottom - 145f, box.w, 12f), color)
                text(who.first, x, box.bottom - 88f, 46f, textColor(), maxWidth = panelW - 30f)
                text("${ltr("#${who.second}")}   ${word(if (coming) Word.IN else Word.OUT)}", x, box.bottom - 35f, 28f, color, maxWidth = panelW - 30f)
            }
        }
        part("icon", cx, top + (tall - 180f) / 2, 3) {
            oval(cx, top + tall * 0.34f, 66f, color = Colors.WHITE, shadow = softShadow())
            eventIcon(MatchEvent.SUBSTITUTION, cx, top + tall * 0.34f, 92f)
        }
        part("title", cx, top - 60f, 4) {
            panel(Box.centred(cx, top - 62f, 520f, 84f), accent(Colors.WHITE), 42f)
            text(said(TextField.TITLE, word(Word.SUBSTITUTION)), cx, top - 62f, 44f, textOn(accent(Colors.WHITE)), maxWidth = 460f)
        }
        part("logo", cx - 330f, top - 60f, 5) { crest(spec.team, Box.centred(cx - 340f, top - 62f, 90f)) }
        part("minute", cx + 330f, top - 60f, 5) { text(minuteMark(), cx + 340f, top - 62f, 52f, textColor(), maxWidth = 150f, shadow = softShadow()) }
    },
)
