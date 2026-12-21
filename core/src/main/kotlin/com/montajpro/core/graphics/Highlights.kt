package com.montajpro.core.graphics

/** The moments of a match summary, in the order a new summary offers them. */
enum class HighlightKind { INTRO, CRESTS, SCORE, LINEUP, EVENT, GOAL, SCORER, STATS, BEST_PLAYER, FINAL }

/** One step of a summary: a design, its choices and how long it stays. */
data class HighlightStep(
    val kind: HighlightKind,
    val spec: GraphicSpec,
    val durationUs: Long,
)

object Highlights {

    /** The designs that make sense for a step; the first is the one a new summary uses. */
    fun choices(kind: HighlightKind): List<GraphicTemplate> {
        val ids = when (kind) {
            HighlightKind.INTRO -> listOf("title.cinema", "title.kinetic", "title.glitch", "title.neon", "title.ribbon", "title.stack")
            HighlightKind.CRESTS -> listOf("transition.names", "transition.doors", "transition.logo", "transition.circle", "transition.blades")
            HighlightKind.SCORE, HighlightKind.FINAL ->
                listOf("score.wings", "score.capsule", "score.chrome", "score.cinema", "score.premium", "transition.score") +
                    GraphicCatalog.of(GraphicCategory.SCORE).map { it.id }
            HighlightKind.LINEUP -> GraphicCatalog.of(GraphicCategory.LINEUP).map { it.id }
            HighlightKind.EVENT -> listOf("event.strap") + GraphicCatalog.of(GraphicCategory.EVENT).map { it.id }
            HighlightKind.GOAL -> listOf("event.burst") + GraphicCatalog.of(GraphicCategory.EVENT).map { it.id }
            HighlightKind.SCORER ->
                listOf("cinematic.energy") + GraphicCatalog.of(GraphicCategory.CINEMATIC).map { it.id } + "player.strap"
            HighlightKind.STATS -> GraphicCatalog.of(GraphicCategory.STATS).map { it.id }
            HighlightKind.BEST_PLAYER -> listOf("player.motm") + GraphicCatalog.of(GraphicCategory.PLAYER).map { it.id }
        }
        return ids.distinct().mapNotNull { GraphicCatalog.byId(it) }
    }

    fun step(kind: HighlightKind, templateId: String? = null): HighlightStep {
        val template = templateId?.let { GraphicCatalog.byId(it) } ?: choices(kind).first()
        val spec = GraphicSpec(
            template = template.id,
            event = if (kind == HighlightKind.EVENT) MatchEvent.YELLOW_CARD else MatchEvent.GOAL,
            status = if (kind == HighlightKind.FINAL) ScoreStatus.FULL_TIME else ScoreStatus.NONE,
        )
        return HighlightStep(kind, spec, template.durationMs * 1000L)
    }

    /** A first draft of a summary, which the user then reorders, trims and adds to. */
    fun draft(): List<HighlightStep> = listOf(
        HighlightKind.INTRO, HighlightKind.CRESTS, HighlightKind.SCORE, HighlightKind.LINEUP, HighlightKind.GOAL,
        HighlightKind.SCORER, HighlightKind.STATS, HighlightKind.BEST_PLAYER, HighlightKind.FINAL,
    ).map { step(it) }
}
