import com.montajpro.core.graphics.Box
import com.montajpro.core.graphics.Fill
import com.montajpro.core.graphics.Node
import com.montajpro.core.graphics.Scene
import com.montajpro.core.graphics.Shape
import com.montajpro.core.graphics.ShapeNode
import com.montajpro.core.graphics.Stroke
import com.montajpro.core.tactics.TacticEngine
import com.montajpro.core.tactics.TacticShot
import com.montajpro.core.tactics.TacticSpec
import com.montajpro.core.tactics.TacticTool

private const val LENGTH_US = 5_000_000L

private fun json(id: String, scene: Scene) =
    """{"id":"$id","w":${scene.width},"h":${scene.height},"nodes":${scene.nodes.joinToString(",", "[", "]") { node(it) }}}"""

/** A plain pitch and stand-ins for players, so that elements can be judged against something. */
private fun pitch(w: Float, h: Float, players: List<Triple<Float, Float, Int>>): List<Node> {
    val out = ArrayList<Node>()
    out += ShapeNode(Shape.Rect(Box(0f, 0f, w, h)), fill = Fill.Solid(0xFF2E7D32.toInt()))
    for (i in 0 until 12 step 2) {
        out += ShapeNode(Shape.Rect(Box(i * w / 12, 0f, w / 12, h)), fill = Fill.Solid(0xFF388E3C.toInt()))
    }
    val line = Stroke(0xCCFFFFFF.toInt(), 4f)
    out += ShapeNode(Shape.Line(listOf(w * 0.5f, 0f, w * 0.47f, h)), stroke = line)
    out += ShapeNode(Shape.Oval(Box.centred(w * 0.485f, h * 0.55f, 420f, 170f)), stroke = line)
    for ((x, y, colour) in players) {
        val px = x * w
        val py = y * h
        out += ShapeNode(Shape.Rect(Box(px - 14f, py - 92f, 28f, 52f), 10f), fill = Fill.Solid(colour))
        out += ShapeNode(Shape.Oval(Box.centred(px, py - 106f, 24f, 24f)), fill = Fill.Solid(0xFFE0B090.toInt()))
        out += ShapeNode(Shape.Rect(Box(px - 12f, py - 42f, 9f, 42f), 4f), fill = Fill.Solid(0xFF111111.toInt()))
        out += ShapeNode(Shape.Rect(Box(px + 3f, py - 42f, 9f, 42f), 4f), fill = Fill.Solid(0xFF111111.toInt()))
    }
    return out
}

/** Writes tactical elements as JSON for render.py. Arguments: width height time(s) [match] */
fun main(args: Array<String>) {
    val width = args[0].toInt()
    val height = args[1].toInt()
    val time = args[2].toFloat()
    val atUs = (time * 1_000_000).toLong()

    if (args.getOrNull(3) == "MATCH") {
        val red = 0xFFD32F2F.toInt()
        val white = 0xFFF5F5F5.toInt()
        val players = listOf(
            Triple(0.18f, 0.40f, white), Triple(0.22f, 0.62f, white), Triple(0.25f, 0.86f, white),
            Triple(0.36f, 0.74f, red), Triple(0.55f, 0.52f, red), Triple(0.70f, 0.78f, red),
            Triple(0.78f, 0.36f, red), Triple(0.62f, 0.40f, white), Triple(0.86f, 0.64f, white),
        )
        fun tool(t: TacticTool, x: Float, y: Float, change: (TacticSpec) -> TacticSpec = { it }) =
            TacticShot(change(t.create(x, y, width, height)), atUs, LENGTH_US)
        val shots = listOf(
            tool(TacticTool.ZONE_FREE, 0.5f, 0.5f) {
                it.copy(points = listOf(0.60f, 0.48f, 0.76f, 0.44f, 0.82f, 0.74f, 0.63f, 0.72f))
            },
            tool(TacticTool.LINE_UNIT, 0.5f, 0.5f) {
                it.copy(points = listOf(0.18f, 0.40f, 0.22f, 0.62f, 0.25f, 0.86f))
            },
            tool(TacticTool.PLAYER_RING, 0.36f, 0.74f) { it.copy(style = it.style.copy(color = 0xFFE5383B.toInt())) },
            tool(TacticTool.DIRECTION_RING, 0.55f, 0.52f) { it.copy(directionDegrees = 20) },
            tool(TacticTool.PULSE_RING, 0.70f, 0.78f),
            tool(TacticTool.ARROW_ATTACK, 0.5f, 0.5f) { it.copy(points = listOf(0.38f, 0.73f, 0.68f, 0.77f), bendPercent = 24) },
            tool(TacticTool.ARROW_PASS, 0.5f, 0.5f) { it.copy(points = listOf(0.37f, 0.72f, 0.54f, 0.54f)) },
            tool(TacticTool.ARROW_RUN, 0.5f, 0.5f) { it.copy(points = listOf(0.57f, 0.50f, 0.76f, 0.37f)) },
            tool(TacticTool.ARROW_PRESS, 0.5f, 0.5f) { it.copy(points = listOf(0.61f, 0.41f, 0.565f, 0.49f)) },
            tool(TacticTool.NAME_TAG, 0.36f, 0.74f - 0.13f) { it.copy(text = "زيزو", number = "25") },
            tool(TacticTool.LABEL, 0.73f, 0.58f) { it.copy(text = "المساحة المستغلة", sizePermille = 90) },
            tool(TacticTool.SPOTLIGHT, 0.36f, 0.74f) { it.copy(dimPercent = 35) },
        )
        val (w, h) = TacticEngine.designSize(width, height)
        val scene = TacticEngine.scene(shots, width, height)
        println("[${json("match", Scene(w, h, pitch(w, h, players) + scene.nodes))}]")
        return
    }

    val sheets = TacticTool.entries.map { tool ->
        var spec = tool.create(0.5f, 0.6f, width, height)
        if (tool == TacticTool.NAME_TAG) spec = spec.copy(text = "محمد صلاح")
        if (tool == TacticTool.LABEL) spec = spec.copy(text = "مساحة خلف الدفاع")
        json(tool.name, TacticEngine.scene(listOf(TacticShot(spec, atUs, LENGTH_US)), width, height))
    }
    println(sheets.joinToString(",", "[", "]"))
}
