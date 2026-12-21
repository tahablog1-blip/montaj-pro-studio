package com.montajpro.core.graphics

import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/** Keeps figures and their signs in reading order inside Arabic text. */
internal fun ltr(text: String): String = "\u2066$text\u2069"

/** A repeatable pseudo-random number in 0 until 1. */
internal fun noise(seed: Int): Float {
    val value = sin(seed * 12.9898 + 4.1414) * 43758.5453
    return (value - floor(value)).toFloat()
}

internal fun ramp(value: Float, from: Float = 0f, to: Float = 1f): Float =
    ((value - from) / (to - from)).coerceIn(0f, 1f)

internal fun easeOut(p: Float): Float = 1f - (1f - p) * (1f - p) * (1f - p)
internal fun easeInOut(p: Float): Float = if (p < 0.5f) 4 * p * p * p else 1f - (2 - 2 * p).let { it * it * it } / 2
internal fun easeBack(p: Float): Float {
    val q = p - 1f
    return 1f + 2.70158f * q * q * q + 1.70158f * q * q
}

/**
 * What a design draws with. It records [Node]s, and knows the match, the changes of this graphic
 * and the time.
 */
class Painter(
    val spec: GraphicSpec,
    val match: MatchIdentity,
    val stage: Stage,
    val template: GraphicTemplate,
    /** Seconds since the graphic appeared, and how long it stays. */
    val time: Float,
    val duration: Float,
    /** 0 to 1 while arriving and while leaving. */
    val arriving: Float,
    val leaving: Float,
    val enterMotion: EnterMotion,
    val exitMotion: ExitMotion,
) {
    private var nodes = ArrayList<Node>()

    val w = stage.width
    val h = stage.height
    val cx = stage.cx
    val cy = stage.cy

    /** Arabic broadcasts put the first team on the right, where reading starts. */
    val rtl = match.language == GraphicLanguage.ARABIC
    val font = spec.font ?: match.font

    fun result(): List<Node> = nodes

    fun add(node: Node) {
        nodes.add(node)
    }

    /** What [block] draws, without adding it. */
    fun capture(block: Painter.() -> Unit): List<Node> {
        val outer = nodes
        nodes = ArrayList()
        block()
        val inner = nodes
        nodes = outer
        return inner
    }

    fun group(
        dx: Float = 0f,
        dy: Float = 0f,
        scale: Float = 1f,
        scaleX: Float = scale,
        scaleY: Float = scale,
        rotate: Float = 0f,
        skewX: Float = 0f,
        pivotX: Float = 0f,
        pivotY: Float = 0f,
        alpha: Float = 1f,
        clip: Shape? = null,
        sweep: Sweep? = null,
        block: Painter.() -> Unit,
    ) {
        if (alpha <= 0.004f) return
        val children = capture(block)
        if (children.isNotEmpty()) {
            add(Group(children, dx, dy, scaleX, scaleY, rotate, skewX, pivotX, pivotY, alpha, clip, sweep))
        }
    }

    /**
     * One part of the design that the user can hide, move or resize. [order] is its turn when the
     * graphic arrives or leaves part by part.
     */
    fun part(id: String, pivotX: Float, pivotY: Float, order: Int = 0, block: Painter.() -> Unit) {
        val tweak = spec.parts[id] ?: PartTweak()
        if (tweak.hidden) return
        var dy = 0f
        var alpha = 1f
        if (enterMotion == EnterMotion.STAGGER && arriving < 1f) {
            val p = easeOut(ramp(arriving, order * 0.12f, order * 0.12f + 0.4f))
            dy += (1 - p) * 70f
            alpha *= p
        }
        if (exitMotion == ExitMotion.STAGGER && leaving > 0f) {
            val p = ramp(leaving, order * 0.12f, order * 0.12f + 0.4f)
            dy += p * 70f
            alpha *= 1 - p
        }
        group(
            dx = w * tweak.dx / 1000f,
            dy = h * tweak.dy / 1000f + dy,
            scale = tweak.scalePercent / 100f,
            pivotX = pivotX,
            pivotY = pivotY,
            alpha = alpha,
            block = block,
        )
    }

    // region colours and words

    fun chosen(role: ColorRole): Int? = spec.colors[role]?.toInt()

    val homeColor: Int = chosen(ColorRole.PRIMARY) ?: match.home.primary.toInt()
    val awayColor: Int = chosen(ColorRole.SECONDARY) ?: match.away.primary.toInt()

    /** For designs about one team. */
    val teamColor: Int = chosen(ColorRole.PRIMARY) ?: match.team(spec.team).primary.toInt()
    val teamTrim: Int = chosen(ColorRole.SECONDARY) ?: match.team(spec.team).secondary.toInt()

    fun accent(fallback: Int = Colors.GOLD): Int = chosen(ColorRole.ACCENT) ?: fallback
    fun panelColor(fallback: Int = Colors.INK): Int = chosen(ColorRole.PANEL) ?: fallback
    fun textColor(fallback: Int = Colors.WHITE): Int = chosen(ColorRole.TEXT) ?: fallback

    /** Text that reads on [background], unless the user picked a colour. */
    fun textOn(background: Int): Int = chosen(ColorRole.TEXT) ?: Colors.on(background)

    fun word(word: Word): String = word.of(match.language)

    fun said(field: TextField, fallback: String): String = spec.texts[field] ?: fallback

    fun teamName(side: TeamSide): String {
        val team = match.team(side)
        val own = if (side == TeamSide.HOME) TextField.HOME_NAME else TextField.AWAY_NAME
        return said(own, team.name.ifBlank { word(if (side == TeamSide.HOME) Word.HOME else Word.AWAY) })
    }

    /** Up to three or so letters, for the small designs. */
    fun teamShort(side: TeamSide): String {
        val team = match.team(side)
        val own = if (side == TeamSide.HOME) TextField.HOME_NAME else TextField.AWAY_NAME
        spec.texts[own]?.let { return it }
        if (team.shortName.isNotBlank()) return team.shortName
        val name = team.name.ifBlank { word(if (side == TeamSide.HOME) Word.HOME else Word.AWAY) }
        return if (match.language == GraphicLanguage.ARABIC) name else name.take(3).uppercase()
    }

    fun scoreValue(side: TeamSide): String {
        val field = if (side == TeamSide.HOME) TextField.HOME_SCORE else TextField.AWAY_SCORE
        return spec.texts[field] ?: counted(match.team(side).score).toString()
    }

    /** A number that runs up to its value as the graphic arrives. */
    fun counted(value: Int): Int {
        if (!spec.countUp || value <= 0) return value
        val p = ramp(time * spec.speedPercent / 100f, 0.2f, 0.9f)
        return floor((value + 1) * p).toInt().coerceAtMost(value)
    }

    fun competition(): String = said(TextField.COMPETITION, match.competition)

    fun status(): String? = when (spec.status) {
        ScoreStatus.NONE -> null
        ScoreStatus.HALF_TIME -> word(Word.HALF_TIME)
        ScoreStatus.FULL_TIME -> word(Word.FULL_TIME)
        ScoreStatus.EXTRA_TIME -> word(Word.EXTRA_TIME)
        ScoreStatus.LIVE_UPDATE -> word(Word.RESULT)
    }

    fun playerAt(index: Int): PlayerInfo? = match.team(spec.team).players.getOrNull(index)

    fun playerName(): String =
        said(TextField.PLAYER_NAME, playerAt(spec.player)?.name?.ifBlank { null } ?: word(Word.PLAYER))

    fun playerNumber(): String =
        said(TextField.PLAYER_NUMBER, (playerAt(spec.player)?.number?.takeIf { it > 0 } ?: 10).toString())

    fun secondName(): String =
        said(TextField.SECOND_NAME, playerAt(spec.secondPlayer)?.name?.ifBlank { null } ?: word(Word.SECOND_PLAYER))

    fun secondNumber(): String =
        said(TextField.SECOND_NUMBER, (playerAt(spec.secondPlayer)?.number?.takeIf { it > 0 } ?: 17).toString())

    fun minute(): String = said(TextField.MINUTE, "")

    /** "45'" shown left to right even inside Arabic text. */
    fun minuteMark(): String = minute().let { if (it.isBlank()) "" else ltr("$it'") }

    // endregion

    // region shapes

    private fun shadow(strength: Float = 1f): Shadow? {
        val amount = spec.shadowPercent / 100f * strength
        if (amount <= 0f) return null
        return Shadow(Colors.alpha(Colors.BLACK, amount * 0.85f), 10f + 34f * amount, 0f, 4f + 12f * amount)
    }

    fun glow(color: Int, size: Float = 36f, strength: Float = 1f): Shadow? {
        val amount = spec.glowPercent / 100f
        if (amount <= 0f) return null
        return Shadow(Colors.alpha(color, strength), size * (0.4f + amount))
    }

    fun softShadow(strength: Float = 1f): Shadow? = shadow(strength)

    fun rect(box: Box, color: Int, radius: Float = 0f, stroke: Stroke? = null, shadow: Shadow? = null) {
        add(ShapeNode(Shape.Rect(box, radius), Fill.Solid(color), stroke, shadow))
    }

    fun shape(shape: Shape, fill: Fill? = null, stroke: Stroke? = null, shadow: Shadow? = null) {
        add(ShapeNode(shape, fill, stroke, shadow))
    }

    fun oval(cx: Float, cy: Float, rx: Float, ry: Float = rx, color: Int, stroke: Stroke? = null, shadow: Shadow? = null) {
        add(ShapeNode(Shape.Oval(Box.centred(cx, cy, rx * 2, ry * 2)), Fill.Solid(color), stroke, shadow))
    }

    fun ring(cx: Float, cy: Float, radius: Float, color: Int, width: Float, shadow: Shadow? = null) {
        add(ShapeNode(Shape.Oval(Box.centred(cx, cy, radius * 2, radius * 2)), null, Stroke(color, width), shadow))
    }

    fun arc(cx: Float, cy: Float, radius: Float, start: Float, sweep: Float, color: Int, width: Float, shadow: Shadow? = null) {
        add(ShapeNode(Shape.Arc(Box.centred(cx, cy, radius * 2, radius * 2), start, sweep), null, Stroke(color, width), shadow))
    }

    fun poly(color: Int, vararg points: Float, stroke: Stroke? = null, shadow: Shadow? = null) {
        add(ShapeNode(Shape.Poly(points.toList()), Fill.Solid(color), stroke, shadow))
    }

    /** A thin bar; for lines that are straight across or straight down. */
    fun line(x: Float, y: Float, width: Float, height: Float, color: Int, shadow: Shadow? = null) {
        rect(Box(x, y, width, height), color, shadow = shadow)
    }

    /** A leaning four-sided shape: [lean] is how far the top is ahead of the bottom. */
    fun slant(box: Box, lean: Float): Shape = Shape.Poly(
        listOf(box.x + lean, box.y, box.right + lean, box.y, box.right, box.bottom, box.x, box.bottom),
    )

    fun across(box: Box, vararg colors: Int): Fill = Fill.Linear(box.x, box.cy, box.right, box.cy, colors.toList())

    fun down(box: Box, vararg colors: Int): Fill = Fill.Linear(box.cx, box.y, box.cx, box.bottom, colors.toList())

    /**
     * A background panel of the design: follows the panel opacity, shadow and border settings.
     */
    fun panel(
        shape: Shape,
        fill: Fill,
        edge: Int? = null,
        lifted: Boolean = true,
    ) {
        val opacity = spec.panelOpacityPercent / 100f
        val faded = when (fill) {
            is Fill.Solid -> Fill.Solid(Colors.alpha(fill.argb, opacity))
            is Fill.Linear -> fill.copy(colors = fill.colors.map { Colors.alpha(it, opacity) })
            is Fill.Radial -> fill.copy(colors = fill.colors.map { Colors.alpha(it, opacity) })
        }
        val stroke = edge?.let {
            val width = spec.borderPercent / 100f * 6f
            if (width > 0.1f) Stroke(it, width) else null
        }
        add(ShapeNode(shape, faded, stroke, if (lifted && opacity > 0.5f) shadow() else null))
    }

    fun panel(box: Box, color: Int, radius: Float = 18f, edge: Int? = null, lifted: Boolean = true) =
        panel(Shape.Rect(box, radius), Fill.Solid(color), edge, lifted)

    // endregion

    // region text and pictures

    fun text(
        value: String,
        x: Float,
        y: Float,
        size: Float,
        color: Int,
        anchor: Anchor = Anchor.CENTER,
        maxWidth: Float = w - 60f,
        bold: Boolean = true,
        shadow: Shadow? = null,
        stroke: Stroke? = null,
        fill: Fill? = null,
    ) {
        if (value.isEmpty()) return
        add(
            TextNode(
                value, x, y, size * spec.textScalePercent / 100f, fill ?: Fill.Solid(color), anchor,
                maxWidth.coerceAtLeast(1f), bold, font, stroke, shadow,
            ),
        )
    }

    fun picture(slot: PictureSlot): String {
        spec.pictures[slot]?.let { return it }
        return when (slot) {
            PictureSlot.HOME_LOGO -> match.home.logo
            PictureSlot.AWAY_LOGO -> match.away.logo
            PictureSlot.PHOTO -> playerAt(spec.player)?.photo.orEmpty()
            PictureSlot.SECOND_PHOTO -> playerAt(spec.secondPlayer)?.photo.orEmpty()
            PictureSlot.LOGO -> ""
        }
    }

    /** A team's crest, or a plain shield with its initial until one is chosen. */
    fun crest(side: TeamSide, box: Box) {
        val sized = box.scaled(spec.logoScalePercent / 100f)
        val path = picture(if (side == TeamSide.HOME) PictureSlot.HOME_LOGO else PictureSlot.AWAY_LOGO)
        if (path.isNotEmpty()) {
            add(ImageNode(path, sized))
            return
        }
        val color = if (side == TeamSide.HOME) homeColor else awayColor
        val trim = match.team(side).secondary.toInt()
        val l = sized.x + sized.w * 0.08f
        val r = sized.right - sized.w * 0.08f
        val t = sized.y + sized.h * 0.03f
        val b = sized.bottom - sized.h * 0.02f
        val waist = sized.y + sized.h * 0.62f
        val outline = Shape.Poly(listOf(l, t, r, t, r, waist, sized.cx, b, l, waist))
        add(ShapeNode(outline, Fill.Solid(color), Stroke(trim, sized.w * 0.055f)))
        add(
            ShapeNode(
                Shape.Poly(listOf(l, t, sized.cx - sized.w * 0.12f, t, l, sized.y + sized.h * 0.42f)),
                Fill.Solid(Colors.alpha(trim, 0.35f)),
            ),
        )
        val initial = teamName(side).trim().removePrefix("ال").take(1).uppercase()
        add(
            TextNode(
                initial, sized.cx, sized.y + sized.h * 0.44f, sized.h * 0.46f, Fill.Solid(Colors.on(color)),
                Anchor.CENTER, sized.w * 0.7f, true, font,
            ),
        )
    }

    /** A player's photograph, or a silhouette until one is chosen. */
    fun portrait(slot: PictureSlot, box: Box, circle: Boolean = false, radius: Float = 0f, ground: Int = 0x33FFFFFF) {
        val path = picture(slot)
        val frame = if (circle) Shape.Oval(box) else Shape.Rect(box, radius)
        if (ground ushr 24 != 0) add(ShapeNode(frame, Fill.Solid(ground)))
        if (path.isNotEmpty()) {
            add(ImageNode(path, box, circle, radius, cover = true))
            return
        }
        val size = minOf(box.w, box.h)
        val tone = 0x66FFFFFF
        group(clip = frame) {
            oval(box.cx, box.bottom - size * 0.68f, size * 0.17f, size * 0.2f, tone)
            oval(box.cx, box.bottom + size * 0.04f, size * 0.38f, size * 0.46f, tone)
        }
    }

    // endregion

    /** Small drifting lights inside [box]. */
    fun particles(box: Box, count: Int, color: Int, speed: Float = 1f, size: Float = 6f, seed: Int = 1) {
        for (i in 0 until count) {
            val base = seed * 1000 + i * 7
            val rise = (noise(base + 2) + time * speed * (0.05f + noise(base + 3) * 0.12f)) % 1f
            val x = box.x + noise(base) * box.w + sin(time * 1.7f + i) * 14f
            val y = box.bottom - rise * box.h
            val radius = size * (0.4f + noise(base + 4))
            val fade = sin(rise * Math.PI.toFloat()).coerceAtLeast(0f)
            oval(x, y, radius, radius, Colors.alpha(color, fade * (0.35f + noise(base + 5) * 0.65f)))
        }
    }

    /** Sparks flying out from a point, once, over [seconds]. */
    fun burst(cx: Float, cy: Float, count: Int, color: Int, reach: Float, from: Float = 0f, seconds: Float = 1.1f) {
        val p = ramp(time, from, from + seconds)
        if (p <= 0f || p >= 1f) return
        val out = easeOut(p)
        for (i in 0 until count) {
            val angle = (i + noise(i) * 0.8f) / count * (Math.PI * 2).toFloat()
            val distance = reach * out * (0.45f + noise(i + 99) * 0.55f)
            val x = cx + kotlin.math.cos(angle) * distance
            val y = cy + sin(angle) * distance + p * p * 90f
            oval(x, y, (1 - p) * (5f + noise(i + 7) * 9f), color = color)
        }
    }

    fun percentText(value: Int): String = ltr("$value%")

    fun whole(value: Float): Int = value.roundToInt()
}
