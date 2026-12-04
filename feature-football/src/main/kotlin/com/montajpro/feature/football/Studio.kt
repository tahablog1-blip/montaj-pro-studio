package com.montajpro.feature.football

import com.montajpro.core.graphics.GraphicCategory
import com.montajpro.core.graphics.GraphicSpec
import com.montajpro.core.graphics.GraphicTemplate
import com.montajpro.core.graphics.HighlightStep
import com.montajpro.core.graphics.MatchIdentity
import com.montajpro.core.graphics.SavedDesign

/** The screens of the football studio, each shown over the editor. */
enum class StudioPage { BROWSE, MATCH, HIGHLIGHTS }

/** The tabs of the grid of designs. */
sealed interface StudioTab {
    data object Featured : StudioTab
    data class Category(val category: GraphicCategory) : StudioTab
    data object Favorites : StudioTab
    data object Mine : StudioTab
}

/** What the studio asks of the editor; every change to the project goes through it, so it can be undone. */
interface StudioActions {
    /** Adds a graphic at the playhead; [edit] opens its editor afterwards. */
    fun addGraphic(spec: GraphicSpec, durationUs: Long, edit: Boolean)

    /** Adds the steps of a summary one after another from the playhead. */
    fun addHighlights(steps: List<HighlightStep>)

    fun setMatch(match: MatchIdentity)

    /** Null closes the studio. */
    fun showStudio(page: StudioPage?)
}

/** One design of the grid, from the catalogue or saved by the user. */
internal class Design(
    val key: String,
    val template: GraphicTemplate,
    val spec: GraphicSpec,
    val durationUs: Long,
    val saved: SavedDesign? = null,
)

/** What the studio needs to know of the project it is working for. */
data class StudioContext(
    val match: MatchIdentity,
    /** Width over height of the video. */
    val aspect: Float,
    val hasVideo: Boolean,
    /** Video left after the playhead. */
    val remainingUs: Long,
)
