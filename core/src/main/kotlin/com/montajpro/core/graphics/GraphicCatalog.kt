package com.montajpro.core.graphics

/** Every design of the football studio. */
object GraphicCatalog {

    val templates: List<GraphicTemplate> =
        BROADCAST_SCORE_TEMPLATES + SCORE_TEMPLATES + EVENT_TEMPLATES + ARABIC_EVENT + PLAYER_TEMPLATES + MORE_PLAYER_TEMPLATES +
            STATS_TEMPLATES + GLASS_STATS + LINEUP_TEMPLATES + TITLE_TEMPLATES + TRANSITION_TEMPLATES +
            CINEMATIC_TEMPLATES + STICKER_TEMPLATES + GENERAL_TEMPLATES

    private val byId: Map<String, GraphicTemplate> = templates.associateBy { it.id }

    fun byId(id: String): GraphicTemplate? = byId[id]

    fun of(category: GraphicCategory): List<GraphicTemplate> = templates.filter { it.category == category }
}
