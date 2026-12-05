package com.montajpro.feature.tactics

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.montajpro.core.tactics.ArrowHead
import com.montajpro.core.tactics.RingStyle
import com.montajpro.core.tactics.TacticEnter
import com.montajpro.core.tactics.TacticExit
import com.montajpro.core.tactics.TacticGroup
import com.montajpro.core.tactics.TacticLoop
import com.montajpro.core.tactics.TacticSpec
import com.montajpro.core.tactics.TacticTool
import com.montajpro.core.tactics.ZoneForm
import com.montajpro.ui.R
import com.montajpro.ui.kindRes

internal val TacticGroup.labelRes: Int
    get() = when (this) {
        TacticGroup.PLAYERS -> R.string.tactics_group_players
        TacticGroup.ARROWS -> R.string.tactics_group_arrows
        TacticGroup.LINES -> R.string.tactics_group_lines
        TacticGroup.ZONES -> R.string.tactics_group_zones
        TacticGroup.TEXT -> R.string.tactics_group_text
    }

internal val TacticTool.labelRes: Int
    get() = when (this) {
        TacticTool.PLAYER_RING -> R.string.tactics_tool_player_ring
        TacticTool.PULSE_RING -> R.string.tactics_tool_pulse_ring
        TacticTool.DIRECTION_RING -> R.string.tactics_tool_direction_ring
        TacticTool.SPOTLIGHT -> R.string.tactics_tool_spotlight
        TacticTool.PLAYER_FRAME -> R.string.tactics_tool_player_frame
        TacticTool.NAME_TAG -> R.string.tactics_tool_name_tag
        TacticTool.ARROW_PASS -> R.string.tactics_tool_arrow_pass
        TacticTool.ARROW_CURVE -> R.string.tactics_tool_arrow_curve
        TacticTool.ARROW_RUN -> R.string.tactics_tool_arrow_run
        TacticTool.ARROW_PRESS -> R.string.tactics_tool_arrow_press
        TacticTool.ARROW_ATTACK -> R.string.tactics_tool_arrow_attack
        TacticTool.ARROW_BOTH -> R.string.tactics_tool_arrow_both
        TacticTool.ARROW_TWIN -> R.string.tactics_tool_arrow_twin
        TacticTool.LINE_LINK -> R.string.tactics_tool_line_link
        TacticTool.LINE_UNIT -> R.string.tactics_tool_line_unit
        TacticTool.LINE_OFFSIDE -> R.string.tactics_tool_line_offside
        TacticTool.LINE_PRESS -> R.string.tactics_tool_line_press
        TacticTool.ZONE_RECT -> R.string.tactics_tool_zone_rect
        TacticTool.ZONE_OVAL -> R.string.tactics_tool_zone_oval
        TacticTool.ZONE_FREE -> R.string.tactics_tool_zone_free
        TacticTool.LABEL -> R.string.tactics_tool_label
    }

/** What an element is called in the list and above its settings. */
@Composable
internal fun elementName(spec: TacticSpec): String {
    val kind = stringResource(spec.kindRes)
    val words = listOf(spec.number, spec.text).filter { it.isNotBlank() }.joinToString(" ")
    return if (words.isEmpty()) kind else "$kind: \u2068$words\u2069"
}

internal val ArrowHead.labelRes: Int
    get() = when (this) {
        ArrowHead.TRIANGLE -> R.string.tactics_head_triangle
        ArrowHead.CHEVRON -> R.string.tactics_head_chevron
        ArrowHead.DOT -> R.string.tactics_head_dot
        ArrowHead.BAR -> R.string.tactics_head_bar
        ArrowHead.NONE -> R.string.tactics_head_none
    }

internal val ZoneForm.labelRes: Int
    get() = when (this) {
        ZoneForm.RECT -> R.string.tactics_zone_rect
        ZoneForm.ELLIPSE -> R.string.tactics_zone_ellipse
        ZoneForm.FRAME -> R.string.tactics_zone_frame
        ZoneForm.POLYGON -> R.string.tactics_zone_polygon
    }

internal val RingStyle.labelRes: Int
    get() = when (this) {
        RingStyle.SOLID -> R.string.tactics_ring_solid
        RingStyle.DASHED -> R.string.tactics_ring_dashed
        RingStyle.DOUBLE -> R.string.tactics_ring_double
    }

internal val TacticEnter.labelRes: Int
    get() = when (this) {
        TacticEnter.NONE -> R.string.tactics_anim_none
        TacticEnter.FADE -> R.string.tactics_anim_fade
        TacticEnter.SCALE -> R.string.tactics_anim_grow
        TacticEnter.DRAW -> R.string.tactics_anim_draw
    }

internal val TacticExit.labelRes: Int
    get() = when (this) {
        TacticExit.NONE -> R.string.tactics_anim_none
        TacticExit.FADE -> R.string.tactics_anim_fade
        TacticExit.SCALE -> R.string.tactics_anim_shrink
    }

internal val TacticLoop.labelRes: Int
    get() = when (this) {
        TacticLoop.NONE -> R.string.tactics_anim_none
        TacticLoop.PULSE -> R.string.tactics_loop_pulse
        TacticLoop.FLOW -> R.string.tactics_loop_flow
    }
