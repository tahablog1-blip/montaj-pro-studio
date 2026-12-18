package com.montajpro.core.graphics

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Designs for any kind of video, not only football: name bars, price cards, end screens, memes,
 * QR codes, emoji reactions and timers. They read only the texts the user types, so they work
 * without a match.
 */

private fun general(
    id: String,
    category: GraphicCategory,
    style: GraphicStyle,
    enter: EnterMotion,
    exit: ExitMotion,
    texts: List<TextField>,
    parts: List<String>,
    hold: HoldMotion = HoldMotion.NONE,
    from: FromSide = FromSide.BOTTOM,
    backdrop: Backdrop = Backdrop.NONE,
    durationMs: Int = 4000,
    anchorY: Float = 0.5f,
    pictures: List<PictureSlot> = emptyList(),
    draw: Painter.() -> Unit,
) = GraphicTemplate(
    id, category, style, enter, exit, hold, from, backdrop, durationMs, 0.5f, anchorY,
    emptySet(), texts, pictures, parts, draw,
)

private fun Painter.say(arabic: String, english: String) = if (rtl) arabic else english

/** Where a bar starts: the reading side. */
private fun Painter.startX(margin: Float) = if (rtl) w - margin else margin
private fun Painter.toward(from: Float, by: Float) = if (rtl) from - by else from + by
private fun Painter.startAnchor() = if (rtl) Anchor.RIGHT else Anchor.LEFT

private val nameTexts = listOf(TextField.TITLE, TextField.SUBTITLE)
private val nameParts = listOf("bar", "name", "role")

private fun Painter.personName() = said(TextField.TITLE, say("الاسم هنا", "Name here"))
private fun Painter.personRole() = said(TextField.SUBTITLE, say("الوظيفة أو الوصف", "Role or description"))

internal val LOWER_THIRD_TEMPLATES: List<GraphicTemplate> = listOf(
    // A white bar with a colour stripe on the reading side.
    general("lower.clean", GraphicCategory.LOWER_THIRD, GraphicStyle.MINIMAL, EnterMotion.SLIDE, ExitMotion.SLIDE, nameTexts, nameParts, anchorY = 0.82f) {
        val y = stage.bottom - 150f
        val width = minOf(w * 0.7f, 760f)
        val grow = easeOut(ramp(time, 0f, 0.5f))
        val left = if (rtl) w - 50f - width else 50f
        part("bar", cx, y, 0) {
            panel(Box(left, y, width * grow, 150f), panelColor(Colors.WHITE), 10f)
            rect(Box(if (rtl) w - 62f else 50f, y, 12f, 150f), accent(teamColor), 4f)
        }
        part("name", cx, y + 50f, 1) {
            text(personName(), toward(startX(50f), 40f), y + 52f, 56f, textColor(Colors.INK), startAnchor(), width - 70f)
        }
        part("role", cx, y + 112f, 2) {
            text(personRole(), toward(startX(50f), 40f), y + 112f, 34f, Colors.alpha(textColor(Colors.INK), 0.7f), startAnchor(), width - 70f, bold = false)
        }
    },

    // A bold colour block with the name on a dark bar under it.
    general("lower.bold", GraphicCategory.LOWER_THIRD, GraphicStyle.DYNAMIC, EnterMotion.STAGGER, ExitMotion.STAGGER, nameTexts, nameParts, anchorY = 0.82f) {
        val y = stage.bottom - 170f
        val width = minOf(w * 0.75f, 820f)
        val left = if (rtl) w - 40f - width else 40f
        part("bar", cx, y, 0) {
            val skew = if (rtl) -24f else 24f
            poly(accent(), left, y, left + width, y, left + width - skew, y + 96f, left - skew, y + 96f, shadow = softShadow())
            rect(Box(if (rtl) left + width * 0.2f else left, y + 96f, width * 0.8f, 70f), panelColor(Colors.INK))
        }
        part("name", cx, y + 48f, 1) {
            text(personName().uppercase(), toward(startX(40f), 34f), y + 50f, 58f, Colors.on(accent()), startAnchor(), width - 60f)
        }
        part("role", cx, y + 131f, 2) {
            text(personRole(), toward(startX(40f), 34f), y + 131f, 32f, textColor(), startAnchor(), width * 0.8f - 50f, bold = false)
        }
    },

    // Frosted glass with a thin line that draws itself under the name.
    general("lower.glass", GraphicCategory.LOWER_THIRD, GraphicStyle.GLASS, EnterMotion.FADE, ExitMotion.FADE, nameTexts, nameParts, HoldMotion.FLOAT, anchorY = 0.82f) {
        val y = stage.bottom - 160f
        val width = minOf(w * 0.72f, 780f)
        val box = Box(cx - width / 2, y, width, 160f)
        part("bar", cx, y + 80f, 0) {
            panel(box, Colors.alpha(panelColor(Colors.INK), 0.55f), 26f, edge = Colors.alpha(Colors.WHITE, 0.35f))
            val reach = width * 0.6f * easeInOut(ramp(time, 0.2f, 1.1f))
            line(cx - reach / 2, y + 96f, reach, 4f, accent())
        }
        part("name", cx, y + 55f, 1) { text(personName(), cx, y + 56f, 54f, textColor(), maxWidth = width - 60f) }
        part("role", cx, y + 128f, 2) { text(personRole(), cx, y + 128f, 32f, Colors.alpha(textColor(), 0.8f), maxWidth = width - 60f, bold = false) }
    },

    // A two-level news strip with a live tag.
    general(
        "lower.news", GraphicCategory.LOWER_THIRD, GraphicStyle.BROADCAST, EnterMotion.REVEAL, ExitMotion.REVEAL,
        listOf(TextField.TITLE, TextField.SUBTITLE, TextField.VALUE), listOf("bar", "tag", "name", "role"), anchorY = 0.85f,
    ) {
        val y = stage.bottom - 140f
        val width = stage.barWidth
        val left = cx - width / 2
        val tagWidth = 190f
        part("bar", cx, y, 0) {
            rect(Box(left, y, width, 82f), panelColor(0xFFB71C1C.toInt()))
            rect(Box(left, y + 82f, width, 58f), Colors.WHITE)
        }
        part("tag", cx, y + 41f, 1) {
            val tagX = if (rtl) left + width - tagWidth else left
            val blink = 0.75f + 0.25f * sin(time * 6f)
            rect(Box(tagX, y, tagWidth, 82f), Colors.alpha(accent(), blink))
            text(said(TextField.VALUE, say("مباشر", "LIVE")), tagX + tagWidth / 2, y + 42f, 38f, Colors.on(accent()), maxWidth = tagWidth - 20f)
        }
        part("name", cx, y + 41f, 2) {
            text(personName(), if (rtl) left + width - tagWidth - 24f else left + tagWidth + 24f, y + 42f, 44f, textColor(), startAnchor(), width - tagWidth - 50f)
        }
        part("role", cx, y + 111f, 3) {
            val travel = (time * 120f) % (width + 400f)
            val x = if (rtl) left - 200f + travel else left + width + 200f - travel
            group(clip = Shape.Rect(Box(left, y + 82f, width, 58f), 0f)) {
                text(personRole(), x, y + 112f, 32f, Colors.INK, maxWidth = width * 2f, bold = false)
            }
        }
    },
)

private val promoTexts = listOf(TextField.TITLE, TextField.VALUE, TextField.SECOND_VALUE, TextField.SUBTITLE)

internal val PROMO_TEMPLATES: List<GraphicTemplate> = listOf(
    // A price in a bursting circle, with the old price struck through.
    general("promo.price", GraphicCategory.PROMO, GraphicStyle.DYNAMIC, EnterMotion.BOUNCE, ExitMotion.ZOOM, promoTexts, listOf("burst", "price", "old", "product"), HoldMotion.PULSE) {
        val r = minOf(w, h) * 0.2f
        part("burst", cx, cy, 0) {
            val tips = 18
            val points = FloatArray(tips * 4)
            val turn = time * 20f
            for (i in 0 until tips * 2) {
                val angle = ((turn + i * 180f / tips) / 180f * PI).toFloat()
                val radius = if (i % 2 == 0) r * 1.25f else r
                points[i * 2] = cx + cos(angle) * radius
                points[i * 2 + 1] = cy + sin(angle) * radius
            }
            poly(accent(0xFFE53935.toInt()), *points, shadow = softShadow())
        }
        part("price", cx, cy, 1) { text(said(TextField.VALUE, say("99 ريال", "$99")), cx, cy - 10f, r * 0.48f, textColor(), maxWidth = r * 1.8f) }
        part("old", cx, cy + r * 0.45f, 2) {
            val old = said(TextField.SECOND_VALUE, say("بدلاً من 150", "was $150"))
            text(old, cx, cy + r * 0.45f, r * 0.2f, Colors.alpha(textColor(), 0.85f), maxWidth = r * 1.6f, bold = false)
            line(cx - r * 0.55f, cy + r * 0.45f, r * 1.1f, 4f, Colors.alpha(textColor(), 0.85f))
        }
        part("product", cx, cy + r * 1.55f, 3) {
            panel(Box.centred(cx, cy + r * 1.6f, minOf(w - 80f, 760f), 90f), panelColor(Colors.INK), 45f)
            text(said(TextField.TITLE, say("اسم المنتج", "Product name")), cx, cy + r * 1.6f, 46f, textColor(), maxWidth = minOf(w - 120f, 720f))
        }
    },

    // A large sale badge with the discount.
    general("promo.sale", GraphicCategory.PROMO, GraphicStyle.BROADCAST, EnterMotion.ZOOM_IN, ExitMotion.FADE, promoTexts, listOf("badge", "percent", "label", "details"), HoldMotion.SHINE) {
        val size = minOf(w, h) * 0.42f
        val box = Box.centred(cx, cy - 40f, size, size)
        part("badge", cx, cy, 0) {
            group(rotate = -8f, pivotX = cx, pivotY = cy - 40f) {
                rect(box, accent(0xFFFFD600.toInt()), 34f, shadow = softShadow())
                rect(Box(box.x + 16f, box.y + 16f, box.w - 32f, box.h - 32f), Colors.INK, 24f, stroke = Stroke(Colors.INK, 6f, dash = 18f, gap = 12f))
            }
        }
        part("label", cx, box.y + size * 0.25f, 1) { text(say("خصم", "SALE"), cx, box.y + size * 0.26f, size * 0.16f, accent(0xFFFFD600.toInt())) }
        part("percent", cx, cy - 40f, 2) { text(said(TextField.VALUE, "50%"), cx, cy - 20f, size * 0.3f, Colors.WHITE, maxWidth = size * 0.85f) }
        part("details", cx, box.bottom + 70f, 3) {
            text(said(TextField.TITLE, say("على كل المنتجات", "on everything")), cx, box.bottom + 72f, 50f, textColor(), maxWidth = w - 80f, shadow = softShadow())
        }
    },

    // An offer card with a ribbon in the corner.
    general("promo.offer", GraphicCategory.PROMO, GraphicStyle.EDITORIAL, EnterMotion.FLIP, ExitMotion.FLIP, promoTexts, listOf("card", "ribbon", "title", "details", "price")) {
        val width = minOf(w - 90f, 860f)
        val height = 420f
        val box = Box.centred(cx, cy, width, height)
        part("card", cx, cy, 0) { panel(box, panelColor(Colors.WHITE), 30f) }
        part("ribbon", box.right - 80f, box.y + 60f, 1) {
            val x = if (rtl) box.x else box.right
            val d = if (rtl) 1f else -1f
            poly(accent(0xFFE53935.toInt()), x + d * 170f, box.y, x + d * 250f, box.y, x, box.y + 250f, x, box.y + 170f)
            group(rotate = if (rtl) -45f else 45f, pivotX = x + d * 105f, pivotY = box.y + 105f) {
                text(say("عرض", "OFFER"), x + d * 105f, box.y + 105f, 34f, Colors.WHITE)
            }
        }
        part("title", cx, box.y + 110f, 2) { text(said(TextField.TITLE, say("عرض اليوم", "Today's offer")), cx, box.y + 110f, 62f, textColor(Colors.INK), maxWidth = width - 260f) }
        part("details", cx, box.y + 200f, 3) {
            text(said(TextField.SUBTITLE, say("التفاصيل هنا", "Details here")), cx, box.y + 200f, 36f, Colors.alpha(textColor(Colors.INK), 0.7f), maxWidth = width - 80f, bold = false)
        }
        part("price", cx, box.y + 320f, 4) {
            panel(Box.centred(cx, box.y + 320f, 360f, 100f), accent(teamColor), 50f)
            text(said(TextField.VALUE, say("49 ريال", "$49")), cx, box.y + 322f, 54f, Colors.on(accent(teamColor)), maxWidth = 330f)
        }
    },
)

internal val END_SCREEN_TEMPLATES: List<GraphicTemplate> = listOf(
    // A subscribe button that is pressed, and a bell that rings.
    general(
        "end.subscribe", GraphicCategory.END_SCREEN, GraphicStyle.MINIMAL, EnterMotion.BOUNCE, ExitMotion.FADE,
        listOf(TextField.TITLE, TextField.SUBTITLE), listOf("button", "bell", "channel"), durationMs = 5000,
    ) {
        val press = ramp(time, 1.2f, 1.5f)
        val pressed = press >= 1f
        val bw = minOf(w * 0.6f, 560f)
        part("button", cx, cy, 0) {
            val scale = if (press in 0.01f..0.99f) 0.92f else 1f
            group(scale = scale, pivotX = cx, pivotY = cy) {
                rect(Box.centred(cx, cy, bw, 130f), if (pressed) 0xFF606060.toInt() else 0xFFE53935.toInt(), 65f, shadow = softShadow())
                text(if (pressed) say("تم الاشتراك", "Subscribed") else say("اشترك", "Subscribe"), cx, cy + 2f, 56f, Colors.WHITE, maxWidth = bw - 60f)
            }
        }
        part("bell", toward(cx, bw / 2 + 110f), cy, 1) {
            val bx = toward(cx, bw / 2 + 110f)
            val swing = if (pressed) sin(time * 18f) * 22f * (1f - ramp(time, 1.5f, 3f)) else 0f
            group(rotate = swing, pivotX = bx, pivotY = cy - 50f) {
                oval(bx, cy, 70f, 70f, Colors.WHITE, shadow = softShadow())
                poly(Colors.INK, bx - 30f, cy + 22f, bx - 24f, cy - 18f, bx, cy - 36f, bx + 24f, cy - 18f, bx + 30f, cy + 22f)
                oval(bx, cy + 30f, 10f, 10f, Colors.INK)
            }
        }
        part("channel", cx, cy + 150f, 2) {
            text(said(TextField.TITLE, say("اسم القناة", "Channel name")), cx, cy + 150f, 50f, textColor(), maxWidth = w - 80f, shadow = softShadow())
            text(said(TextField.SUBTITLE, say("فعّل الجرس ليصلك كل جديد", "Turn on the bell")), cx, cy + 215f, 34f, Colors.alpha(textColor(), 0.85f), maxWidth = w - 80f, bold = false)
        }
    },

    // Thanks for watching, with two boxes where suggested videos go.
    general(
        "end.thanks", GraphicCategory.END_SCREEN, GraphicStyle.CINEMATIC, EnterMotion.CINEMATIC, ExitMotion.FADE,
        listOf(TextField.TITLE, TextField.SUBTITLE), listOf("title", "videos", "note"), backdrop = Backdrop.DIM, durationMs = 6000,
    ) {
        val portrait = stage.portrait
        part("title", cx, h * 0.22f, 0) { text(said(TextField.TITLE, say("شكراً للمشاهدة", "Thanks for watching")), cx, h * 0.22f, 84f, textColor(), maxWidth = w - 80f, shadow = softShadow()) }
        part("videos", cx, cy, 1) {
            val bw = if (portrait) minOf(w - 120f, 760f) else minOf(w * 0.36f, 640f)
            val bh = bw * 9f / 16f
            val boxes = if (portrait) listOf(Box.centred(cx, cy - bh * 0.58f, bw, bh), Box.centred(cx, cy + bh * 0.58f, bw, bh))
            else listOf(Box.centred(cx - bw * 0.56f, cy, bw, bh), Box.centred(cx + bw * 0.56f, cy, bw, bh))
            val march = time * 40f
            for (box in boxes) {
                rect(box, Colors.alpha(Colors.WHITE, 0.08f), 22f, stroke = Stroke(Colors.alpha(Colors.WHITE, 0.8f), 4f, dash = 22f, gap = 14f, phase = march))
                text(say("فيديو مقترح", "Suggested video"), box.cx, box.cy, 38f, Colors.alpha(textColor(), 0.75f), maxWidth = box.w - 40f, bold = false)
            }
        }
        part("note", cx, h * 0.86f, 2) { text(said(TextField.SUBTITLE, say("نلقاكم في الفيديو القادم", "See you in the next one")), cx, h * 0.86f, 40f, accent(), maxWidth = w - 80f) }
    },

    // A follow card with the account name.
    general(
        "end.follow", GraphicCategory.END_SCREEN, GraphicStyle.NEON, EnterMotion.GLITCH, ExitMotion.GLITCH,
        listOf(TextField.VALUE, TextField.TITLE), listOf("card", "handle", "call"), HoldMotion.FLICKER,
    ) {
        val width = minOf(w - 100f, 820f)
        val box = Box.centred(cx, cy, width, 300f)
        part("card", cx, cy, 0) {
            panel(box, Colors.alpha(Colors.INK, 0.85f), 36f, edge = accent(0xFF00E5FF.toInt()))
            oval(box.x + 120f, cy, 70f, 70f, accent(0xFF00E5FF.toInt()))
            text("@", box.x + 120f, cy + 4f, 72f, Colors.INK)
        }
        part("handle", cx + 60f, cy - 40f, 1) {
            text(said(TextField.VALUE, "@montajpro"), box.x + 220f, cy - 40f, 56f, textColor(), Anchor.LEFT, width - 260f, shadow = Shadow(accent(0xFF00E5FF.toInt()), 18f))
        }
        part("call", cx + 60f, cy + 60f, 2) {
            text(said(TextField.TITLE, say("تابعنا لمزيد من الفيديوهات", "Follow for more")), box.x + 220f, cy + 60f, 34f, Colors.alpha(textColor(), 0.85f), Anchor.LEFT, width - 260f, bold = false)
        }
    },
)

internal val MEME_TEMPLATES: List<GraphicTemplate> = listOf(
    // White words with a black edge at the top and the bottom.
    general("meme.classic", GraphicCategory.MEME, GraphicStyle.MINIMAL, EnterMotion.NONE, ExitMotion.NONE, listOf(TextField.TITLE, TextField.SUBTITLE), listOf("top", "bottom")) {
        val edge = Stroke(Colors.BLACK, 12f, round = true)
        part("top", cx, stage.top + 70f, 0) {
            rect(Box(-10f, stage.top - 20f, w + 20f, 200f), 0x44000000)
            text(said(TextField.TITLE, say("لما تقول هعمل دايت", "When you say diet")), cx, stage.top + 80f, 86f, Colors.WHITE, maxWidth = w - 60f, stroke = edge)
        }
        part("bottom", cx, stage.bottom - 70f, 1) {
            rect(Box(-10f, stage.bottom - 180f, w + 20f, 200f), 0x44000000)
            text(said(TextField.SUBTITLE, say("وبعدها بساعة", "One hour later")), cx, stage.bottom - 80f, 86f, Colors.WHITE, maxWidth = w - 60f, stroke = edge)
        }
    },

    // A white band over the picture with black words, as on social media.
    general("meme.caption", GraphicCategory.MEME, GraphicStyle.EDITORIAL, EnterMotion.FADE, ExitMotion.FADE, listOf(TextField.TITLE), listOf("band", "caption")) {
        val bandHeight = h * 0.17f
        part("band", cx, bandHeight / 2, 0) {
            rect(Box(-10f, -10f, w + 20f, bandHeight + 10f), Colors.WHITE)
            rect(Box(-10f, bandHeight, w + 20f, 6f), 0x33000000)
        }
        part("caption", cx, bandHeight / 2, 1) { text(said(TextField.TITLE, say("أنا عند رؤية الفاتورة:", "Me seeing the bill:")), cx, bandHeight / 2, 62f, Colors.BLACK, maxWidth = w - 70f) }
    },
)

private fun Painter.qr(value: String, box: Box, dark: Int) {
    val grid = QrCode.encode(value) ?: QrCode.encode(value.take(QrCode.MAX_BYTES / 4)) ?: return
    val cell = box.w / (grid.size + 8)
    val x0 = box.x + cell * 4
    val y0 = box.y + cell * 4
    for (y in grid.indices) {
        var x = 0
        while (x < grid.size) {
            if (!grid[y][x]) {
                x++
                continue
            }
            var run = 1
            while (x + run < grid.size && grid[y][x + run]) run++
            rect(Box(x0 + x * cell, y0 + y * cell, run * cell + 0.6f, cell + 0.6f), dark)
            x += run
        }
    }
}

private fun Painter.qrValue() = said(TextField.VALUE, "https://youtube.com")

internal val QR_TEMPLATES: List<GraphicTemplate> = listOf(
    // A white card with the code and a line under it.
    general("qr.card", GraphicCategory.QR, GraphicStyle.MINIMAL, EnterMotion.ZOOM_IN, ExitMotion.ZOOM, listOf(TextField.VALUE, TextField.TITLE), listOf("card", "code", "label"), durationMs = 5000) {
        val size = minOf(w, h) * 0.46f
        val box = Box.centred(cx, cy - 40f, size, size)
        part("card", cx, cy, 0) { panel(Box(box.x - 20f, box.y - 20f, box.w + 40f, box.h + 150f), Colors.WHITE, 30f) }
        part("code", cx, cy - 40f, 1) { qr(qrValue(), box, Colors.BLACK) }
        part("label", cx, box.bottom + 60f, 2) { text(said(TextField.TITLE, say("امسح الرمز", "Scan me")), cx, box.bottom + 62f, 46f, Colors.INK, maxWidth = box.w) }
    },

    // A smaller code in a coloured frame with a call to scan.
    general("qr.frame", GraphicCategory.QR, GraphicStyle.DYNAMIC, EnterMotion.SLIDE, ExitMotion.SLIDE, listOf(TextField.VALUE, TextField.TITLE), listOf("frame", "code", "label"), HoldMotion.FLOAT, durationMs = 5000) {
        val size = minOf(w, h) * 0.34f
        val box = Box.centred(cx, cy, size, size)
        part("frame", cx, cy, 0) {
            rect(Box(box.x - 26f, box.y - 26f, box.w + 52f, box.h + 52f), accent(teamColor), 34f, shadow = softShadow())
            rect(box, Colors.WHITE, 16f)
            val corner = 60f
            val glow = Colors.alpha(Colors.WHITE, 0.5f + 0.5f * sin(time * 4f))
            for ((x, y) in listOf(box.x - 40f to box.y - 40f, box.right + 40f - corner to box.y - 40f, box.x - 40f to box.bottom + 40f - corner, box.right + 40f - corner to box.bottom + 40f - corner)) {
                rect(Box(x, y, corner, corner), Colors.alpha(Colors.WHITE, 0f), 12f, stroke = Stroke(glow, 6f))
            }
        }
        part("code", cx, cy, 1) { qr(qrValue(), box, Colors.INK) }
        part("label", cx, box.bottom + 110f, 2) {
            panel(Box.centred(cx, box.bottom + 112f, minOf(w - 80f, 620f), 84f), panelColor(Colors.INK), 42f)
            text(said(TextField.TITLE, say("امسح بالكاميرا", "Scan with your camera")), cx, box.bottom + 113f, 40f, textColor(), maxWidth = minOf(w - 120f, 580f))
        }
    },
)

private fun emoji(id: String, symbol: String, rays: Int, draw: (Painter.(Float) -> Unit)? = null) =
    general(id, GraphicCategory.EMOJI, GraphicStyle.DYNAMIC, EnterMotion.BOUNCE, ExitMotion.ZOOM, listOf(TextField.VALUE), listOf("emoji", "burst"), HoldMotion.PULSE, durationMs = 2500) {
        val size = minOf(w, h) * 0.28f
        part("burst", cx, cy, 0) {
            val grow = easeOut(ramp(time, 0f, 0.6f))
            for (i in 0 until rays) {
                val angle = (i * 2 * PI / rays + time * 0.6f).toFloat()
                val inner = size * 0.75f * grow
                val outer = size * (1.05f + 0.1f * sin(time * 5f + i)) * grow
                poly(
                    Colors.alpha(accent(), 0.85f),
                    cx + cos(angle - 0.06f) * inner, cy + sin(angle - 0.06f) * inner,
                    cx + cos(angle) * outer, cy + sin(angle) * outer,
                    cx + cos(angle + 0.06f) * inner, cy + sin(angle + 0.06f) * inner,
                )
            }
            draw?.invoke(this, size)
        }
        part("emoji", cx, cy, 1) {
            val wobble = sin(time * 7f) * 8f
            group(rotate = wobble, pivotX = cx, pivotY = cy) {
                text(said(TextField.VALUE, symbol), cx, cy, size, Colors.WHITE, maxWidth = w, bold = false)
            }
        }
    }

internal val EMOJI_TEMPLATES: List<GraphicTemplate> = listOf(
    emoji("emoji.laugh", "😂", 12) { size ->
        for (i in 0 until 4) {
            val t = (time * 0.9f + i * 0.25f) % 1f
            text("😂", cx + (i - 1.5f) * size * 0.7f, cy + size - t * size * 2.2f, size * 0.3f, Colors.alpha(Colors.WHITE, 1f - t), bold = false)
        }
    },
    emoji("emoji.fire", "🔥", 16) { size ->
        for (i in 0 until 6) {
            val t = (time * 1.4f + i / 6f) % 1f
            oval(cx + sin(i * 2.1f + time) * size * 0.6f, cy + size * 0.5f - t * size * 1.6f, 10f * (1f - t) + 2f, color = Colors.alpha(0xFFFF9800.toInt(), 1f - t))
        }
    },
    emoji("emoji.heart", "❤️", 10) { size ->
        for (i in 0 until 5) {
            val t = (time * 0.7f + i * 0.2f) % 1f
            text("❤", cx + sin(i * 1.7f + t * 4f) * size * 0.9f, cy + size * 0.8f - t * size * 2f, size * 0.22f, Colors.alpha(0xFFE91E63.toInt(), 1f - t), bold = false)
        }
    },
    emoji("emoji.wow", "😮", 20) { size -> ring(cx, cy, size * (0.8f + (time % 1f) * 0.6f), Colors.alpha(Colors.WHITE, 1f - time % 1f), 6f) },
    emoji("emoji.clap", "👏", 8) { size ->
        for (i in 0 until 3) ring(cx, cy, size * (0.7f + ((time * 1.5f + i / 3f) % 1f) * 0.7f), Colors.alpha(accent(), 0.6f), 5f)
    },
    emoji("emoji.like", "👍", 14) { size ->
        for (i in 0 until 8) {
            val angle = i * PI.toFloat() / 4f
            val d = size * (0.9f + 0.15f * sin(time * 6f))
            oval(cx + cos(angle) * d, cy + sin(angle) * d, 9f, color = Colors.WHITE)
        }
    },
)

private fun clock(seconds: Float, hundredths: Boolean = false): String {
    val whole = seconds.coerceAtLeast(0f)
    val minutes = (whole / 60f).toInt()
    val secs = (whole % 60f).toInt()
    val base = "${minutes.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
    return if (hundredths) base + "." + ((whole * 100f).toInt() % 100).toString().padStart(2, '0') else base
}

/** How long the countdown runs: what the user typed, in seconds, or the whole graphic. */
private fun Painter.countFrom(): Float = said(TextField.VALUE, "").trim().toFloatOrNull()?.takeIf { it > 0f } ?: duration

internal val TIMER_TEMPLATES: List<GraphicTemplate> = listOf(
    // A ring that empties as the seconds count down.
    general("timer.countdown", GraphicCategory.TIMER, GraphicStyle.MINIMAL, EnterMotion.ZOOM_IN, ExitMotion.FADE, listOf(TextField.VALUE, TextField.TITLE), listOf("ring", "time", "label"), durationMs = 10000) {
        val total = countFrom()
        val left = (total - time).coerceAtLeast(0f)
        val r = minOf(w, h) * 0.22f
        part("ring", cx, cy, 0) {
            oval(cx, cy, r + 30f, color = Colors.alpha(panelColor(Colors.INK), 0.7f))
            ring(cx, cy, r, Colors.alpha(Colors.WHITE, 0.2f), 22f)
            arc(cx, cy, r, -90f, 360f * (left / total), if (left < 4f) 0xFFE53935.toInt() else accent(), 22f)
        }
        part("time", cx, cy, 1) { text(clock(kotlin.math.ceil(left.toDouble()).toFloat()), cx, cy, r * 0.5f, textColor(), maxWidth = r * 1.8f) }
        part("label", cx, cy + r + 90f, 2) { text(said(TextField.TITLE, say("الوقت المتبقي", "Time left")), cx, cy + r + 92f, 40f, textColor(), maxWidth = w - 80f, shadow = softShadow()) }
    },

    // A stopwatch that counts up with hundredths.
    general("timer.stopwatch", GraphicCategory.TIMER, GraphicStyle.DARK, EnterMotion.SLIDE, ExitMotion.SLIDE, listOf(TextField.TITLE), listOf("panel", "time", "label"), from = FromSide.TOP, durationMs = 10000) {
        val y = stage.top + 40f
        val width = minOf(w - 100f, 560f)
        part("panel", cx, y + 70f, 0) {
            panel(Box.centred(cx, y + 70f, width, 140f), panelColor(Colors.INK), 24f, edge = accent())
            oval(cx - width / 2 + 50f, y + 70f, 14f, color = if (sin(time * 6f) > 0) 0xFFE53935.toInt() else Colors.alpha(0xFFE53935.toInt(), 0.3f))
        }
        part("time", cx, y + 70f, 1) { text(clock(time, hundredths = true), cx + 20f, y + 72f, 72f, textColor(), maxWidth = width - 110f) }
        part("label", cx, y + 180f, 2) { text(said(TextField.TITLE, say("الوقت", "Time")), cx, y + 182f, 34f, textColor(), maxWidth = w - 80f, shadow = softShadow()) }
    },

    // A bar along the bottom that shows how much of the graphic has passed.
    general("timer.progress", GraphicCategory.TIMER, GraphicStyle.BROADCAST, EnterMotion.FADE, ExitMotion.FADE, listOf(TextField.TITLE), listOf("track", "fill", "label"), durationMs = 15000, anchorY = 0.9f) {
        val y = stage.bottom - 30f
        val left = 50f
        val width = w - 100f
        val done = (time / duration).coerceIn(0f, 1f)
        part("track", cx, y, 0) { rect(Box(left, y, width, 18f), Colors.alpha(Colors.WHITE, 0.3f), 9f) }
        part("fill", cx, y, 1) {
            val reach = width * done
            rect(Box(if (rtl) left + width - reach else left, y, reach.coerceAtLeast(18f), 18f), accent(), 9f)
            oval(if (rtl) left + width - reach else left + reach, y + 9f, 16f, color = Colors.WHITE, shadow = softShadow())
        }
        part("label", cx, y - 40f, 2) {
            text(said(TextField.TITLE, say("التقدم", "Progress")) + "  ${(done * 100).toInt()}%", startX(left), y - 38f, 34f, textColor(), startAnchor(), width, shadow = softShadow())
        }
    },
)


/** The user's logo, or a round badge with the channel name's first letter until one is chosen. */
private fun Painter.channelLogo(x: Float, y: Float, size: Float) {
    val path = picture(PictureSlot.LOGO)
    val box = Box.centred(x, y, size, size)
    if (path.isNotEmpty()) {
        add(ImageNode(path, box))
        return
    }
    oval(x, y, size / 2f, color = accent(), shadow = softShadow())
    val name = said(TextField.TITLE, say("قناتي", "My channel")).trim()
    text(name.removePrefix("ال").take(1).ifEmpty { "M" }, x, y + size * 0.02f, size * 0.5f, Colors.on(accent()), maxWidth = size * 0.8f)
}

private val introTexts = listOf(TextField.TITLE, TextField.SUBTITLE)
private val introParts = listOf("glow", "logo", "name", "tagline")

private fun Painter.channelName() = said(TextField.TITLE, say("قناتي", "My channel"))
private fun Painter.tagline() = said(TextField.SUBTITLE, say("اشترك وفعّل الجرس", "Subscribe for more"))

internal val INTRO_TEMPLATES: List<GraphicTemplate> = listOf(
    // The logo pops in with a ring burst, then the name rises under it.
    general("intro.pop", GraphicCategory.INTRO, GraphicStyle.DYNAMIC, EnterMotion.FADE, ExitMotion.ZOOM, introTexts, introParts, backdrop = Backdrop.DIM, durationMs = 3000, pictures = listOf(PictureSlot.LOGO)) {
        val size = minOf(w, h) * 0.34f
        val pop = easeOut(ramp(time, 0f, 0.5f))
        val bounce = 1f + 0.12f * sin(ramp(time, 0.35f, 0.8f) * PI.toFloat())
        part("glow", cx, cy, 0) {
            for (i in 0 until 3) {
                val t = ramp(time, 0.2f + i * 0.12f, 1.1f + i * 0.12f)
                if (t > 0f && t < 1f) ring(cx, cy - 60f, size * (0.55f + t * 0.9f), Colors.alpha(accent(), 1f - t), 10f * (1f - t) + 2f)
            }
        }
        part("logo", cx, cy - 60f, 1) {
            group(scale = pop * bounce, pivotX = cx, pivotY = cy - 60f) { channelLogo(cx, cy - 60f, size) }
        }
        val rise = easeOut(ramp(time, 0.55f, 1.05f))
        part("name", cx, cy + size * 0.5f + 40f, 2) {
            group(dy = (1f - rise) * 50f, alpha = rise) {
                text(channelName(), cx, cy + size * 0.5f + 40f, 70f, textColor(), maxWidth = w - 100f, shadow = softShadow())
            }
        }
        val late = easeOut(ramp(time, 0.85f, 1.3f))
        part("tagline", cx, cy + size * 0.5f + 120f, 3) {
            group(alpha = late) {
                text(tagline(), cx, cy + size * 0.5f + 120f, 36f, Colors.alpha(textColor(), 0.8f), maxWidth = w - 100f, bold = false, shadow = softShadow())
            }
        }
    },

    // The logo spins in from far away while light rays turn behind it.
    general("intro.spin", GraphicCategory.INTRO, GraphicStyle.CINEMATIC, EnterMotion.FADE, ExitMotion.FADE, introTexts, introParts, backdrop = Backdrop.SPOTLIGHTS, durationMs = 3500, pictures = listOf(PictureSlot.LOGO)) {
        val size = minOf(w, h) * 0.32f
        val p = easeOut(ramp(time, 0f, 0.9f))
        part("glow", cx, cy - 50f, 0) {
            for (i in 0 until 12) {
                val angle = (i * PI / 6 + time * 0.5f).toFloat()
                val reach = size * 1.3f * p
                poly(
                    Colors.alpha(accent(), 0.18f),
                    cx, cy - 50f,
                    cx + cos(angle - 0.12f) * reach, cy - 50f + sin(angle - 0.12f) * reach,
                    cx + cos(angle + 0.12f) * reach, cy - 50f + sin(angle + 0.12f) * reach,
                )
            }
        }
        part("logo", cx, cy - 50f, 1) {
            group(scale = 0.2f + 0.8f * p, rotate = (1f - p) * -360f, pivotX = cx, pivotY = cy - 50f, alpha = p) { channelLogo(cx, cy - 50f, size) }
        }
        val show = easeOut(ramp(time, 0.8f, 1.3f))
        part("name", cx, cy + size * 0.5f + 40f, 2) {
            group(scaleX = 0.6f + 0.4f * show, pivotX = cx, pivotY = cy + size * 0.5f + 40f, alpha = show) {
                text(channelName(), cx, cy + size * 0.5f + 40f, 66f, textColor(), maxWidth = w - 100f, shadow = softShadow())
            }
        }
        part("tagline", cx, cy + size * 0.5f + 115f, 3) {
            group(alpha = easeOut(ramp(time, 1.1f, 1.6f))) {
                rect(Box.centred(cx, cy + size * 0.5f + 82f, 220f * show, 6f), accent(), 3f)
                text(tagline(), cx, cy + size * 0.5f + 125f, 34f, Colors.alpha(textColor(), 0.8f), maxWidth = w - 100f, bold = false)
            }
        }
    },

    // A panel slides across and leaves the logo and the name side by side.
    general("intro.reveal", GraphicCategory.INTRO, GraphicStyle.MINIMAL, EnterMotion.FADE, ExitMotion.SLIDE, introTexts, introParts, backdrop = Backdrop.GRADIENT, durationMs = 3000, pictures = listOf(PictureSlot.LOGO)) {
        val size = minOf(w, h) * 0.24f
        val wipe = easeOut(ramp(time, 0f, 0.6f))
        val width = minOf(w - 80f, size + 600f)
        part("glow", cx, cy, 0) {
            val reach = width * wipe
            rect(Box(if (rtl) cx + width / 2 - reach else cx - width / 2, cy - size / 2 - 30f, reach, size + 60f), panelColor(Colors.INK), 24f, shadow = softShadow())
        }
        val shown = easeOut(ramp(time, 0.45f, 0.9f))
        val logoX = if (rtl) cx + width / 2 - size / 2 - 30f else cx - width / 2 + size / 2 + 30f
        part("logo", logoX, cy, 1) {
            group(scale = 0.6f + 0.4f * shown, pivotX = logoX, pivotY = cy, alpha = shown) { channelLogo(logoX, cy, size) }
        }
        val textX = if (rtl) logoX - size / 2 - 30f else logoX + size / 2 + 30f
        val room = width - size - 90f
        part("name", textX, cy - 25f, 2) {
            group(dx = (if (rtl) 1f else -1f) * (1f - shown) * 40f, alpha = shown) {
                text(channelName(), textX, cy - 22f, 58f, textColor(), startAnchor(), room)
            }
        }
        part("tagline", textX, cy + 45f, 3) {
            group(alpha = easeOut(ramp(time, 0.7f, 1.1f))) {
                text(tagline(), textX, cy + 48f, 32f, Colors.alpha(textColor(), 0.75f), startAnchor(), room, bold = false)
            }
        }
    },
)

internal val GENERAL_TEMPLATES: List<GraphicTemplate> =
    LOWER_THIRD_TEMPLATES + PROMO_TEMPLATES + END_SCREEN_TEMPLATES + MEME_TEMPLATES + QR_TEMPLATES + EMOJI_TEMPLATES + TIMER_TEMPLATES +
        INTRO_TEMPLATES
