import com.montajpro.core.graphics.*

/** Writes the scenes of the football designs as JSON, for render.py to draw without a device. */

private fun quote(text: String): String = buildString {
    append('"')
    for (c in text) {
        when (c) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            else -> if (c < ' ') append(' ') else append(c)
        }
    }
    append('"')
}

private fun num(v: Float): String = if (v.isNaN() || v.isInfinite()) error("bad number") else v.toString()
private fun nums(values: List<Float>) = values.joinToString(",", "[", "]") { num(it) }
private fun color(c: Int): String = "[${(c ushr 16) and 255},${(c ushr 8) and 255},${c and 255},${((c ushr 24) and 255) / 255f}]"
private fun box(b: Box) = nums(listOf(b.x, b.y, b.w, b.h))

private fun shape(s: Shape): String = when (s) {
    is Shape.Rect -> """{"t":"rect","b":${box(s.box)},"r":${num(s.radius)}}"""
    is Shape.Oval -> """{"t":"oval","b":${box(s.box)}}"""
    is Shape.Poly -> """{"t":"poly","p":${nums(s.points)}}"""
    is Shape.Arc -> """{"t":"arc","b":${box(s.box)},"a":${num(s.start)},"s":${num(s.sweep)}}"""
    is Shape.Line -> """{"t":"line","p":${nums(s.points)}}"""
    is Shape.Cutout -> """{"t":"cutout","b":${box(s.outer)},"holes":${s.holes.joinToString(",", "[", "]") { box(it) }}}"""
}

private fun fill(f: Fill?): String = when (f) {
    null -> "null"
    is Fill.Solid -> """{"t":"solid","c":${color(f.argb)}}"""
    is Fill.Linear -> """{"t":"linear","p":${nums(listOf(f.x0, f.y0, f.x1, f.y1))},"c":${f.colors.joinToString(",", "[", "]") { color(it) }}}"""
    is Fill.Radial -> """{"t":"radial","p":${nums(listOf(f.cx, f.cy, f.radius))},"c":${f.colors.joinToString(",", "[", "]") { color(it) }}}"""
}

private fun stroke(s: Stroke?) = if (s == null) "null" else """{"c":${color(s.argb)},"w":${num(s.width)},"dash":${num(s.dash)},"gap":${num(s.gap)},"phase":${num(s.phase)},"round":${s.round}}"""
private fun shadow(s: Shadow?) = if (s == null) "null" else """{"c":${color(s.argb)},"blur":${num(s.blur)},"dx":${num(s.dx)},"dy":${num(s.dy)}}"""

fun node(n: Node): String = when (n) {
    is ShapeNode -> """{"n":"shape","shape":${shape(n.shape)},"fill":${fill(n.fill)},"stroke":${stroke(n.stroke)},"shadow":${shadow(n.shadow)}}"""
    is TextNode -> """{"n":"text","text":${quote(n.text)},"x":${num(n.x)},"y":${num(n.y)},"size":${num(n.size)},"fill":${fill(n.fill)},"anchor":"${n.anchor}","max":${num(n.maxWidth)},"bold":${n.bold},"stroke":${stroke(n.stroke)},"shadow":${shadow(n.shadow)}}"""
    is ImageNode -> """{"n":"image","path":${quote(n.path)},"box":${box(n.box)},"circle":${n.circle},"radius":${num(n.radius)},"cover":${n.cover}}"""
    is Group -> """{"n":"group","dx":${num(n.dx)},"dy":${num(n.dy)},"sx":${num(n.scaleX)},"sy":${num(n.scaleY)},"rotate":${num(n.rotate)},"skew":${num(n.skewX)},"px":${num(n.pivotX)},"py":${num(n.pivotY)},"alpha":${num(n.alpha)},"clip":${n.clip?.let { shape(it) } ?: "null"},"sweep":${n.sweep?.let { """{"x":${num(it.x)},"w":${num(it.width)},"slant":${num(it.slant)},"c":${color(it.argb)}}""" } ?: "null"},"children":${n.children.joinToString(",", "[", "]") { node(it) }}}"""
}

fun sampleMatch(language: GraphicLanguage = GraphicLanguage.ARABIC): MatchIdentity {
    val names = listOf("سالم الحارس", "خالد ناصر", "فهد علي", "ماجد حسن", "سعد محمد", "ياسر أحمد", "نواف سعيد", "عمر يوسف", "تركي صالح", "ريان عادل", "بدر فيصل", "أنس طارق", "جود سامي", "حسام وليد")
    val players = names.mapIndexed { i, name -> PlayerInfo(name, listOf(1, 2, 4, 5, 3, 6, 8, 10, 7, 9, 11, 12, 15, 19)[i], substitute = i > 10) }
    return MatchIdentity(
        home = TeamIdentity("النجوم", "نجم", primary = 0xFF1D4ED8, secondary = 0xFFFACC15, score = 3, players = players, formation = "4-3-3"),
        away = TeamIdentity("الصقور", "صقر", primary = 0xFFB91C1C, secondary = 0xFFFFFFFF, score = 2, players = players),
        competition = "كأس الأبطال",
        language = language,
        firstLegHome = 1,
        firstLegAway = 2,
        penaltiesHome = "ooxoo",
        penaltiesAway = "oxoox",
        stats = mapOf(
            StatKind.POSSESSION to (58 to 42), StatKind.SHOTS to (14 to 9), StatKind.SHOTS_ON_TARGET to (7 to 4),
            StatKind.CORNERS to (6 to 3), StatKind.FOULS to (9 to 13), StatKind.PASS_ACCURACY to (87 to 79),
            StatKind.YELLOW_CARDS to (1 to 3),
        ),
    )
}

/** Arguments: width height time(s) [event] [template prefix] */
fun main(args: Array<String>) {
    val width = args[0].toInt()
    val height = args[1].toInt()
    val time = args[2].toFloat()
    val event = args.getOrNull(3)?.takeIf { it != "-" }?.let { MatchEvent.valueOf(it) } ?: MatchEvent.GOAL
    val prefix = args.getOrNull(4).orEmpty()
    val match = sampleMatch()
    val out = StringBuilder("[")
    var first = true
    for (template in GraphicCatalog.templates) {
        if (!template.id.startsWith(prefix)) continue
        val spec = GraphicSpec(
            template = template.id,
            event = event,
            player = 9,
            secondPlayer = 12,
            texts = if (template.category == GraphicCategory.EVENT) mapOf(TextField.MINUTE to "67") else emptyMap(),
            status = if (template.id == "score.bar" || template.id == "score.premium") ScoreStatus.FULL_TIME else ScoreStatus.NONE,
        )
        val durationUs = template.durationMs * 1000L
        val at = if (time < 0) (durationUs * -time).toLong() else (time * 1_000_000).toLong()
        val scene = GraphicEngine.scene(spec, match, width, height, at, durationUs)
        if (!first) out.append(',')
        first = false
        out.append("""{"id":${quote(template.id)},"w":${num(scene.width)},"h":${num(scene.height)},"nodes":${scene.nodes.joinToString(",", "[", "]") { node(it) }}}""")
    }
    out.append(']')
    println(out)
}
