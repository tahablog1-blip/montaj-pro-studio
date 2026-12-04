package com.montajpro.core.graphics

/** Turns a graphic on the timeline into the shapes of one instant of it. */
object GraphicEngine {

    private const val ENTER_SECONDS = 0.75f
    private const val EXIT_SECONDS = 0.5f
    private const val STAGGER_EXTRA = 1.3f

    fun designStage(width: Int, height: Int): Stage {
        val unit = minOf(width, height).coerceAtLeast(1) / 1000f
        return Stage(width / unit, height / unit)
    }

    /**
     * @param timeUs since the graphic appeared.
     * @param durationUs how long it is on screen.
     */
    fun scene(
        spec: GraphicSpec,
        match: MatchIdentity,
        width: Int,
        height: Int,
        timeUs: Long,
        durationUs: Long,
    ): Scene {
        val stage = designStage(width, height)
        val template = GraphicCatalog.byId(spec.template)
        if (template == null || timeUs < 0 || timeUs >= durationUs || width <= 0 || height <= 0) {
            return Scene(stage.width, stage.height, emptyList())
        }
        val time = timeUs / 1_000_000f
        val duration = durationUs / 1_000_000f
        val enter = spec.enter ?: template.enter
        val exit = spec.exit ?: template.exit
        val hold = spec.hold ?: template.hold
        val from = spec.from ?: template.from
        val speed = spec.speedPercent.coerceIn(25, 400) / 100f
        val enterSeconds = minOf(
            ENTER_SECONDS / speed * if (enter == EnterMotion.STAGGER) STAGGER_EXTRA else 1f,
            duration * 0.45f,
        )
        val exitSeconds = minOf(
            EXIT_SECONDS / speed * if (exit == ExitMotion.STAGGER) STAGGER_EXTRA else 1f,
            duration * 0.35f,
        )
        val arriving = if (enter == EnterMotion.NONE) 1f else ramp(time, 0f, enterSeconds)
        val leaving = if (exit == ExitMotion.NONE) 0f else ramp(time, duration - exitSeconds, duration)

        val painter = Painter(spec, match, stage, template, time, duration, arriving, leaving, enter, exit)
        val ground = painter.capture { backdrop(spec.backdrop ?: template.backdrop) }
        val drawn = painter.capture(template.draw)

        val nodes = ArrayList<Node>()
        if (ground.isNotEmpty()) {
            val alpha = minOf(ramp(arriving, 0f, 0.6f), 1f - ramp(leaving, 0.4f, 1f))
            if (alpha > 0.004f) nodes.add(Group(ground, alpha = alpha))
        }
        nodes.addAll(Motion.apply(drawn, painter, hold, from))

        val opacity = spec.opacityPercent.coerceIn(0, 100) / 100f
        val scale = spec.scalePercent.coerceIn(20, 300) / 100f
        val placed = if (spec.offsetX == 0 && spec.offsetY == 0 && scale == 1f && opacity == 1f) {
            nodes
        } else {
            listOf<Node>(
                Group(
                    nodes,
                    dx = stage.width * spec.offsetX / 1000f,
                    dy = stage.height * spec.offsetY / 1000f,
                    scaleX = scale,
                    scaleY = scale,
                    pivotX = stage.width * template.anchorX,
                    pivotY = stage.height * template.anchorY,
                    alpha = opacity,
                ),
            )
        }
        return Scene(stage.width, stage.height, if (opacity <= 0f) emptyList() else placed)
    }
}
