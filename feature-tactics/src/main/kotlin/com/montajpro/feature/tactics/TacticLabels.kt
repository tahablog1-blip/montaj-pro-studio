package com.montajpro.feature.tactics

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.montajpro.core.tactics.ArrowHead
import com.montajpro.core.tactics.ArrowPath
import com.montajpro.core.tactics.LabelLook
import com.montajpro.core.tactics.MarkerGlyph
import com.montajpro.core.tactics.PlayerMark
import com.montajpro.core.tactics.RingStyle
import com.montajpro.core.tactics.TacticEnter
import com.montajpro.core.tactics.TacticExit
import com.montajpro.core.tactics.TacticGroup
import com.montajpro.core.tactics.TacticLoop
import com.montajpro.core.tactics.TacticSpec
import com.montajpro.core.tactics.TacticTemplate
import com.montajpro.core.tactics.TacticTool
import com.montajpro.core.tactics.ZoneForm
import com.montajpro.ui.R
import com.montajpro.ui.kindRes

internal val TacticGroup.labelRes: Int
    get() = when (this) {
        TacticGroup.PLAYERS -> R.string.tactics_group_players
        TacticGroup.ARROWS -> R.string.tactics_group_arrows
        TacticGroup.PASSING -> R.string.tactics_group_passing
        TacticGroup.DEFENCE -> R.string.tactics_group_defence
        TacticGroup.ATTACK -> R.string.tactics_group_attack
        TacticGroup.EXPLAIN -> R.string.tactics_group_explain
        TacticGroup.LINES -> R.string.tactics_group_lines
        TacticGroup.ZONES -> R.string.tactics_group_zones
        TacticGroup.TEXT -> R.string.tactics_group_text
        TacticGroup.MARKS -> R.string.tactics_group_marks
        TacticGroup.MEASURE -> R.string.tactics_group_measure
        TacticGroup.DRAW -> R.string.tactics_group_draw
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
        TacticTool.RING_DOUBLE -> R.string.tactics_tool_ring_double
        TacticTool.RING_SPIN -> R.string.tactics_tool_ring_spin
        TacticTool.RING_DISC -> R.string.tactics_tool_ring_disc
        TacticTool.VISION_CONE -> R.string.tactics_tool_vision_cone
        TacticTool.PRESS_CONE -> R.string.tactics_tool_press_cone
        TacticTool.ARROW_DRIBBLE -> R.string.tactics_tool_arrow_dribble
        TacticTool.ARROW_ZIGZAG -> R.string.tactics_tool_arrow_zigzag
        TacticTool.ARROW_SHOT -> R.string.tactics_tool_arrow_shot
        TacticTool.ARROW_CROSS -> R.string.tactics_tool_arrow_cross
        TacticTool.LINE_DEFENCE -> R.string.tactics_tool_line_defence
        TacticTool.LINE_CHAIN -> R.string.tactics_tool_line_chain
        TacticTool.ZONE_TRIANGLE -> R.string.tactics_tool_zone_triangle
        TacticTool.ZONE_DANGER -> R.string.tactics_tool_zone_danger
        TacticTool.ZONE_SPACE -> R.string.tactics_tool_zone_space
        TacticTool.GRID_LANES -> R.string.tactics_tool_grid_lanes
        TacticTool.GRID_THIRDS -> R.string.tactics_tool_grid_thirds
        TacticTool.GRID_BOXES -> R.string.tactics_tool_grid_boxes
        TacticTool.TITLE_BANNER -> R.string.tactics_tool_title_banner
        TacticTool.TEXT_PLAIN -> R.string.tactics_tool_text_plain
        TacticTool.TEXT_BUBBLE -> R.string.tactics_tool_text_bubble
        TacticTool.TEXT_OUTLINE -> R.string.tactics_tool_text_outline
        TacticTool.CALLOUT -> R.string.tactics_tool_callout
        TacticTool.MARK_CROSS -> R.string.tactics_tool_mark_cross
        TacticTool.MARK_CHECK -> R.string.tactics_tool_mark_check
        TacticTool.MARK_QUESTION -> R.string.tactics_tool_mark_question
        TacticTool.MARK_EXCLAIM -> R.string.tactics_tool_mark_exclaim
        TacticTool.MARK_STAR -> R.string.tactics_tool_mark_star
        TacticTool.MARK_BALL -> R.string.tactics_tool_mark_ball
        TacticTool.MARK_STEP -> R.string.tactics_tool_mark_step
        TacticTool.MARK_WARNING -> R.string.tactics_tool_mark_warning
        TacticTool.MEASURE_DISTANCE -> R.string.tactics_tool_measure_distance
        TacticTool.MEASURE_GAP -> R.string.tactics_tool_measure_gap
        TacticTool.MEASURE_ANGLE -> R.string.tactics_tool_measure_angle
        TacticTool.PEN -> R.string.tactics_tool_pen
        TacticTool.PEN_ARROW -> R.string.tactics_tool_pen_arrow
        TacticTool.PEN_MARKER -> R.string.tactics_tool_pen_marker
        TacticTool.PLAYER_TOKEN -> R.string.tactics_tool_player_token
        TacticTool.PASS_SHORT -> R.string.tactics_tool_pass_short
        TacticTool.PASS_LONG -> R.string.tactics_tool_pass_long
        TacticTool.PASS_THROUGH -> R.string.tactics_tool_pass_through
        TacticTool.PASS_LOW_CROSS -> R.string.tactics_tool_pass_low_cross
        TacticTool.PASS_ASSIST -> R.string.tactics_tool_pass_assist
        TacticTool.PASS_CHAIN -> R.string.tactics_tool_pass_chain
        TacticTool.PASS_ONE_TWO -> R.string.tactics_tool_pass_one_two
        TacticTool.DEF_TRAP -> R.string.tactics_tool_def_trap
        TacticTool.DEF_COVER -> R.string.tactics_tool_def_cover
        TacticTool.DEF_COMPACT -> R.string.tactics_tool_def_compact
        TacticTool.DEF_MARK -> R.string.tactics_tool_def_mark
        TacticTool.DEF_BLOCK -> R.string.tactics_tool_def_block
        TacticTool.DEF_STEP_UP -> R.string.tactics_tool_def_step_up
        TacticTool.ATT_PENETRATE -> R.string.tactics_tool_att_penetrate
        TacticTool.ATT_OVERLAP -> R.string.tactics_tool_att_overlap
        TacticTool.ATT_DECOY -> R.string.tactics_tool_att_decoy
        TacticTool.ATT_OVERLOAD -> R.string.tactics_tool_att_overload
        TacticTool.ATT_SWAP -> R.string.tactics_tool_att_swap
        TacticTool.ATT_OPEN_SPACE -> R.string.tactics_tool_att_open_space
        TacticTool.ZONE_PRESS -> R.string.tactics_tool_zone_press
        TacticTool.ZONE_CONTROL -> R.string.tactics_tool_zone_control
        TacticTool.ZONE_RECEIVE -> R.string.tactics_tool_zone_receive
        TacticTool.ZONE_POSITION -> R.string.tactics_tool_zone_position
        TacticTool.MEASURE_SPEED -> R.string.tactics_tool_measure_speed
        TacticTool.MEASURE_REFERENCE -> R.string.tactics_tool_measure_reference
        TacticTool.EXPLAIN_STEP -> R.string.tactics_tool_explain_step
        TacticTool.EXPLAIN_NOTE -> R.string.tactics_tool_explain_note
        TacticTool.EXPLAIN_FOCUS -> R.string.tactics_tool_explain_focus
        TacticTool.EXPLAIN_STAR_PLAYER -> R.string.tactics_tool_explain_star_player
    }

internal val TacticTemplate.labelRes: Int
    get() = when (this) {
        TacticTemplate.BACK_FOUR -> R.string.tactics_template_back_four
        TacticTemplate.PASSING_TRIANGLE -> R.string.tactics_template_passing_triangle
        TacticTemplate.HIGH_PRESS -> R.string.tactics_template_high_press
        TacticTemplate.OVERLOAD -> R.string.tactics_template_overload
        TacticTemplate.OFFSIDE_TRAP -> R.string.tactics_template_offside_trap
        TacticTemplate.SPACE_BEHIND -> R.string.tactics_template_space_behind
        TacticTemplate.COUNTER_ATTACK -> R.string.tactics_template_counter_attack
        TacticTemplate.WALL_PASS -> R.string.tactics_template_wall_pass
        TacticTemplate.MARKING -> R.string.tactics_template_marking
        TacticTemplate.SWITCH_PLAY -> R.string.tactics_template_switch_play
        TacticTemplate.MOVING_OVERLAP -> R.string.tactics_template_moving_overlap
        TacticTemplate.MOVING_ONE_TWO -> R.string.tactics_template_moving_one_two
        TacticTemplate.MOVING_LINE_SHIFT -> R.string.tactics_template_moving_line_shift
        TacticTemplate.MOVING_PRESS_TRAP -> R.string.tactics_template_moving_press_trap
        TacticTemplate.MOVING_THIRD_MAN -> R.string.tactics_template_moving_third_man
        TacticTemplate.MOVING_COUNTER -> R.string.tactics_template_moving_counter
        TacticTemplate.MOVING_CROSS -> R.string.tactics_template_moving_cross
        TacticTemplate.MOVING_PRESS_LINE -> R.string.tactics_template_moving_press_line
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

internal val ArrowPath.labelRes: Int
    get() = when (this) {
        ArrowPath.STRAIGHT -> R.string.tactics_path_straight
        ArrowPath.WAVE -> R.string.tactics_path_wave
        ArrowPath.ZIGZAG -> R.string.tactics_path_zigzag
    }

internal val LabelLook.labelRes: Int
    get() = when (this) {
        LabelLook.BOX -> R.string.tactics_look_box
        LabelLook.PLAIN -> R.string.tactics_look_plain
        LabelLook.BANNER -> R.string.tactics_look_banner
        LabelLook.BUBBLE -> R.string.tactics_look_bubble
        LabelLook.OUTLINE -> R.string.tactics_look_outline
    }

internal val MarkerGlyph.labelRes: Int
    get() = when (this) {
        MarkerGlyph.CROSS -> R.string.tactics_glyph_cross
        MarkerGlyph.CHECK -> R.string.tactics_glyph_check
        MarkerGlyph.QUESTION -> R.string.tactics_glyph_question
        MarkerGlyph.EXCLAIM -> R.string.tactics_glyph_exclaim
        MarkerGlyph.STAR -> R.string.tactics_glyph_star
        MarkerGlyph.BALL -> R.string.tactics_glyph_ball
        MarkerGlyph.STEP -> R.string.tactics_glyph_step
        MarkerGlyph.WARNING -> R.string.tactics_glyph_warning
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
        RingStyle.SPOTLIGHT -> R.string.tactics_ring_spotlight
    }

internal val TacticEnter.labelRes: Int
    get() = when (this) {
        TacticEnter.NONE -> R.string.tactics_anim_none
        TacticEnter.FADE -> R.string.tactics_anim_fade
        TacticEnter.SCALE -> R.string.tactics_anim_grow
        TacticEnter.DRAW -> R.string.tactics_anim_draw
        TacticEnter.SLIDE -> R.string.tactics_anim_slide
        TacticEnter.POP -> R.string.tactics_anim_pop
        TacticEnter.TYPE -> R.string.tactics_anim_type
    }

internal val TacticExit.labelRes: Int
    get() = when (this) {
        TacticExit.NONE -> R.string.tactics_anim_none
        TacticExit.FADE -> R.string.tactics_anim_fade
        TacticExit.SCALE -> R.string.tactics_anim_shrink
        TacticExit.SLIDE -> R.string.tactics_anim_slide
        TacticExit.DRAW -> R.string.tactics_anim_undraw
    }

internal val TacticLoop.labelRes: Int
    get() = when (this) {
        TacticLoop.NONE -> R.string.tactics_anim_none
        TacticLoop.PULSE -> R.string.tactics_loop_pulse
        TacticLoop.FLOW -> R.string.tactics_loop_flow
        TacticLoop.BLINK -> R.string.tactics_loop_blink
        TacticLoop.SPIN -> R.string.tactics_loop_spin
        TacticLoop.BOUNCE -> R.string.tactics_loop_bounce
        TacticLoop.GLOW -> R.string.tactics_loop_glow
    }

internal val PlayerMark.labelRes: Int
    get() = when (this) {
        PlayerMark.PULSE -> R.string.tactics_mark_pulse
        PlayerMark.SPOTLIGHT -> R.string.tactics_mark_spotlight
        PlayerMark.SPIN -> R.string.tactics_mark_spin
        PlayerMark.PLAIN -> R.string.tactics_mark_plain
    }
