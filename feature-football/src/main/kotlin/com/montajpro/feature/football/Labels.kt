package com.montajpro.feature.football

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import com.montajpro.core.graphics.Backdrop
import com.montajpro.core.graphics.ColorRole
import com.montajpro.core.graphics.EnterMotion
import com.montajpro.core.graphics.ExitMotion
import com.montajpro.core.graphics.FromSide
import com.montajpro.core.graphics.GraphicCategory
import com.montajpro.core.graphics.GraphicLanguage
import com.montajpro.core.graphics.GraphicStyle
import com.montajpro.core.graphics.HighlightKind
import com.montajpro.core.graphics.HoldMotion
import com.montajpro.core.graphics.PictureSlot
import com.montajpro.core.graphics.ScoreStatus
import com.montajpro.core.graphics.StatPeriod
import com.montajpro.core.graphics.TextField
import com.montajpro.ui.R

/** The language of the phone's screens, for the words that core already has in both. */
@Composable
internal fun uiLanguage(): GraphicLanguage =
    if (LocalConfiguration.current.locales[0].language == "ar") GraphicLanguage.ARABIC else GraphicLanguage.ENGLISH

@StringRes
internal fun templateName(id: String): Int = when (id) {
    "score.wings" -> R.string.fb_t_score_wings
    "score.capsule" -> R.string.fb_t_score_capsule
    "score.chrome" -> R.string.fb_t_score_chrome
    "score.hex" -> R.string.fb_t_score_hex
    "score.crescent" -> R.string.fb_t_score_crescent
    "score.stack" -> R.string.fb_t_score_stack
    "score.bar" -> R.string.fb_t_score_bar
    "score.bug" -> R.string.fb_t_score_bug
    "score.slant" -> R.string.fb_t_score_slant
    "score.3d" -> R.string.fb_t_score_3d
    "score.glass" -> R.string.fb_t_score_glass
    "score.cinema" -> R.string.fb_t_score_cinema
    "score.neon" -> R.string.fb_t_score_neon
    "score.minimal" -> R.string.fb_t_score_minimal
    "score.arabic" -> R.string.fb_t_score_arabic
    "score.split" -> R.string.fb_t_score_split
    "score.premium" -> R.string.fb_t_score_premium
    "score.aggregate" -> R.string.fb_t_score_aggregate
    "score.penalties" -> R.string.fb_t_score_penalties
    "event.strap" -> R.string.fb_t_event_strap
    "event.burst" -> R.string.fb_t_event_burst
    "event.card" -> R.string.fb_t_event_card
    "event.pill" -> R.string.fb_t_event_pill
    "event.screen" -> R.string.fb_t_event_screen
    "event.split" -> R.string.fb_t_event_split
    "event.board" -> R.string.fb_t_event_board
    "event.arabic" -> R.string.fb_t_event_arabic
    "player.strap" -> R.string.fb_t_player_strap
    "player.card" -> R.string.fb_t_player_card
    "player.motm" -> R.string.fb_t_player_motm
    "player.stats" -> R.string.fb_t_player_stats
    "player.compare" -> R.string.fb_t_player_compare
    "player.rating" -> R.string.fb_t_player_rating
    "player.swap" -> R.string.fb_t_player_swap
    "player.glass" -> R.string.fb_t_player_glass
    "player.arabic" -> R.string.fb_t_player_arabic
    "stats.bars" -> R.string.fb_t_stats_bars
    "stats.ring" -> R.string.fb_t_stats_ring
    "stats.strip" -> R.string.fb_t_stats_strip
    "stats.columns" -> R.string.fb_t_stats_columns
    "stats.glass" -> R.string.fb_t_stats_glass
    "lineup.pitch" -> R.string.fb_t_lineup_pitch
    "lineup.perspective" -> R.string.fb_t_lineup_perspective
    "lineup.list" -> R.string.fb_t_lineup_list
    "lineup.bench" -> R.string.fb_t_lineup_bench
    "title.kinetic" -> R.string.fb_t_title_kinetic
    "title.glitch" -> R.string.fb_t_title_glitch
    "title.cinema" -> R.string.fb_t_title_cinema
    "title.neon" -> R.string.fb_t_title_neon
    "title.ribbon" -> R.string.fb_t_title_ribbon
    "title.stack" -> R.string.fb_t_title_stack
    "title.top5" -> R.string.fb_t_title_top5
    "transition.doors" -> R.string.fb_t_transition_doors
    "transition.logo" -> R.string.fb_t_transition_logo
    "transition.circle" -> R.string.fb_t_transition_circle
    "transition.names" -> R.string.fb_t_transition_names
    "transition.blades" -> R.string.fb_t_transition_blades
    "transition.score" -> R.string.fb_t_transition_score
    "cinematic.speed" -> R.string.fb_t_cinematic_speed
    "cinematic.energy" -> R.string.fb_t_cinematic_energy
    "cinematic.smoke" -> R.string.fb_t_cinematic_smoke
    "cinematic.freeze" -> R.string.fb_t_cinematic_freeze
    "sticker.arrow_down" -> R.string.fb_st_arrow_down
    "sticker.arrow_up" -> R.string.fb_st_arrow_up
    "sticker.arrow_curved" -> R.string.fb_st_arrow_curved
    "sticker.ring_pulse" -> R.string.fb_st_ring_pulse
    "sticker.ring_dashed" -> R.string.fb_st_ring_dashed
    "sticker.focus_frame" -> R.string.fb_st_focus_frame
    "sticker.target" -> R.string.fb_st_target
    "sticker.star" -> R.string.fb_st_star
    "sticker.sparkles" -> R.string.fb_st_sparkles
    "sticker.fire" -> R.string.fb_st_fire
    "sticker.heart" -> R.string.fb_st_heart
    "sticker.hearts_rise" -> R.string.fb_st_hearts_rise
    "sticker.check" -> R.string.fb_st_check
    "sticker.cross" -> R.string.fb_st_cross
    "sticker.warning" -> R.string.fb_st_warning
    "sticker.question" -> R.string.fb_st_question
    "sticker.exclaim" -> R.string.fb_st_exclaim
    "sticker.bubble" -> R.string.fb_st_bubble
    "sticker.thought" -> R.string.fb_st_thought
    "sticker.goal_burst" -> R.string.fb_st_goal_burst
    "sticker.wow_burst" -> R.string.fb_st_wow_burst
    "sticker.amazing_burst" -> R.string.fb_st_amazing_burst
    "sticker.save_burst" -> R.string.fb_st_save_burst
    "sticker.tag_live" -> R.string.fb_st_tag_live
    "sticker.tag_replay" -> R.string.fb_st_tag_replay
    "sticker.tag_new" -> R.string.fb_st_tag_new
    "sticker.tag_skill" -> R.string.fb_st_tag_skill
    "sticker.ball" -> R.string.fb_st_ball
    "sticker.yellow_card" -> R.string.fb_st_yellow_card
    "sticker.red_card" -> R.string.fb_st_red_card
    "sticker.var" -> R.string.fb_st_var
    "sticker.offside_flag" -> R.string.fb_st_offside_flag
    "sticker.whistle" -> R.string.fb_st_whistle
    "sticker.injury" -> R.string.fb_st_injury
    "sticker.trophy" -> R.string.fb_st_trophy
    "sticker.crown" -> R.string.fb_st_crown
    "sticker.medal" -> R.string.fb_st_medal
    "sticker.lightning" -> R.string.fb_st_lightning
    "sticker.laugh" -> R.string.fb_st_laugh
    "sticker.shock" -> R.string.fb_st_shock
    "sticker.fire_eyes" -> R.string.fb_st_fire_eyes
    "sticker.clap" -> R.string.fb_st_clap
    "sticker.number_100" -> R.string.fb_st_number_100
    "sticker.speed_lines" -> R.string.fb_st_speed_lines
    "sticker.confetti" -> R.string.fb_st_confetti
    "sticker.fireworks" -> R.string.fb_st_fireworks
    "sticker.pin" -> R.string.fb_st_pin
    "sticker.stopwatch" -> R.string.fb_st_stopwatch
    "sticker.music" -> R.string.fb_st_music
    "sticker.hashtag" -> R.string.fb_st_hashtag
    "sticker.underline" -> R.string.fb_st_underline
    "sticker.glow_orb" -> R.string.fb_st_glow_orb
    else -> R.string.fb_design
}

@StringRes
internal fun categoryName(category: GraphicCategory): Int = when (category) {
    GraphicCategory.SCORE -> R.string.fb_cat_score
    GraphicCategory.EVENT -> R.string.fb_cat_event
    GraphicCategory.PLAYER -> R.string.fb_cat_player
    GraphicCategory.STATS -> R.string.fb_cat_stats
    GraphicCategory.LINEUP -> R.string.fb_cat_lineup
    GraphicCategory.TRANSITION -> R.string.fb_cat_transition
    GraphicCategory.TITLE -> R.string.fb_cat_title
    GraphicCategory.CINEMATIC -> R.string.fb_cat_cinematic
    GraphicCategory.STICKER -> R.string.fb_cat_sticker
    GraphicCategory.LOWER_THIRD -> R.string.fb_cat_lower_third
    GraphicCategory.PROMO -> R.string.fb_cat_promo
    GraphicCategory.END_SCREEN -> R.string.fb_cat_end_screen
    GraphicCategory.MEME -> R.string.fb_cat_meme
    GraphicCategory.QR -> R.string.fb_cat_qr
    GraphicCategory.EMOJI -> R.string.fb_cat_emoji
    GraphicCategory.TIMER -> R.string.fb_cat_timer
    GraphicCategory.INTRO -> R.string.fb_cat_intro
}

@StringRes
internal fun styleName(style: GraphicStyle): Int = when (style) {
    GraphicStyle.BROADCAST -> R.string.fb_style_broadcast
    GraphicStyle.EDITORIAL -> R.string.fb_style_editorial
    GraphicStyle.CINEMATIC -> R.string.fb_style_cinematic
    GraphicStyle.MINIMAL -> R.string.fb_style_minimal
    GraphicStyle.NEON -> R.string.fb_style_neon
    GraphicStyle.GLASS -> R.string.fb_style_glass
    GraphicStyle.SPORTS_3D -> R.string.fb_style_sports_3d
    GraphicStyle.DARK -> R.string.fb_style_dark
    GraphicStyle.DYNAMIC -> R.string.fb_style_dynamic
    GraphicStyle.ARABIC -> R.string.fb_style_arabic
}

@StringRes
internal fun enterName(motion: EnterMotion): Int = when (motion) {
    EnterMotion.NONE -> R.string.fb_enter_none
    EnterMotion.FADE -> R.string.fb_enter_fade
    EnterMotion.SLIDE -> R.string.fb_enter_slide
    EnterMotion.ZOOM_IN -> R.string.fb_enter_zoom_in
    EnterMotion.ZOOM_OUT -> R.string.fb_enter_zoom_out
    EnterMotion.BOUNCE -> R.string.fb_enter_bounce
    EnterMotion.FLIP -> R.string.fb_enter_flip
    EnterMotion.STAGGER -> R.string.fb_enter_stagger
    EnterMotion.REVEAL -> R.string.fb_enter_reveal
    EnterMotion.CINEMATIC -> R.string.fb_enter_cinematic
    EnterMotion.GLITCH -> R.string.fb_enter_glitch
    EnterMotion.FLASH -> R.string.fb_enter_flash
    EnterMotion.BLUR -> R.string.fb_enter_blur
}

@StringRes
internal fun holdName(motion: HoldMotion): Int = when (motion) {
    HoldMotion.NONE -> R.string.fb_hold_none
    HoldMotion.FLOAT -> R.string.fb_hold_float
    HoldMotion.PULSE -> R.string.fb_hold_pulse
    HoldMotion.SHINE -> R.string.fb_hold_shine
    HoldMotion.FLICKER -> R.string.fb_hold_flicker
    HoldMotion.SHAKE -> R.string.fb_hold_shake
    HoldMotion.DRIFT -> R.string.fb_hold_drift
}

@StringRes
internal fun exitName(motion: ExitMotion): Int = when (motion) {
    ExitMotion.NONE -> R.string.fb_exit_none
    ExitMotion.FADE -> R.string.fb_exit_fade
    ExitMotion.SLIDE -> R.string.fb_exit_slide
    ExitMotion.ZOOM -> R.string.fb_exit_zoom
    ExitMotion.FLIP -> R.string.fb_exit_flip
    ExitMotion.STAGGER -> R.string.fb_exit_stagger
    ExitMotion.REVEAL -> R.string.fb_exit_reveal
    ExitMotion.GLITCH -> R.string.fb_exit_glitch
    ExitMotion.BLUR -> R.string.fb_exit_blur
}

@StringRes
internal fun fromName(side: FromSide): Int = when (side) {
    FromSide.BOTTOM -> R.string.fb_from_bottom
    FromSide.TOP -> R.string.fb_from_top
    FromSide.LEFT -> R.string.fb_from_left
    FromSide.RIGHT -> R.string.fb_from_right
}

@StringRes
internal fun backdropName(backdrop: Backdrop): Int = when (backdrop) {
    Backdrop.NONE -> R.string.fb_backdrop_none
    Backdrop.DIM -> R.string.fb_backdrop_dim
    Backdrop.GRADIENT -> R.string.fb_backdrop_gradient
    Backdrop.STRIPES -> R.string.fb_backdrop_stripes
    Backdrop.PITCH -> R.string.fb_backdrop_pitch
    Backdrop.SPOTLIGHTS -> R.string.fb_backdrop_spotlights
    Backdrop.PARTICLES -> R.string.fb_backdrop_particles
}

@StringRes
internal fun statusName(status: ScoreStatus): Int = when (status) {
    ScoreStatus.NONE -> R.string.fb_status_none
    ScoreStatus.HALF_TIME -> R.string.fb_status_half
    ScoreStatus.FULL_TIME -> R.string.fb_status_full
    ScoreStatus.EXTRA_TIME -> R.string.fb_status_extra
    ScoreStatus.LIVE_UPDATE -> R.string.fb_status_live
}

@StringRes
internal fun periodName(period: StatPeriod): Int = when (period) {
    StatPeriod.FULL_MATCH -> R.string.fb_period_full
    StatPeriod.FIRST_HALF -> R.string.fb_period_first
}

@StringRes
internal fun textFieldName(field: TextField): Int = when (field) {
    TextField.TITLE -> R.string.fb_text_title
    TextField.SUBTITLE -> R.string.fb_text_subtitle
    TextField.MINUTE -> R.string.fb_text_minute
    TextField.PLAYER_NAME -> R.string.fb_text_player_name
    TextField.PLAYER_NUMBER -> R.string.fb_text_player_number
    TextField.SECOND_NAME -> R.string.fb_text_second_name
    TextField.SECOND_NUMBER -> R.string.fb_text_second_number
    TextField.VALUE -> R.string.fb_text_value
    TextField.HOME_NAME -> R.string.fb_text_home_name
    TextField.AWAY_NAME -> R.string.fb_text_away_name
    TextField.HOME_SCORE -> R.string.fb_text_home_score
    TextField.AWAY_SCORE -> R.string.fb_text_away_score
    TextField.COMPETITION -> R.string.fb_text_competition
    TextField.GOALS -> R.string.fb_text_goals
    TextField.ASSISTS -> R.string.fb_text_assists
    TextField.SECOND_VALUE -> R.string.fb_text_second_value
    TextField.SECOND_GOALS -> R.string.fb_text_second_goals
    TextField.SECOND_ASSISTS -> R.string.fb_text_second_assists
}

@StringRes
internal fun colorRoleName(role: ColorRole): Int = when (role) {
    ColorRole.PRIMARY -> R.string.fb_color_primary
    ColorRole.SECONDARY -> R.string.fb_color_secondary
    ColorRole.ACCENT -> R.string.fb_color_accent
    ColorRole.PANEL -> R.string.fb_color_panel
    ColorRole.TEXT -> R.string.fb_color_text
}

@StringRes
internal fun pictureName(slot: PictureSlot): Int = when (slot) {
    PictureSlot.HOME_LOGO -> R.string.fb_picture_home_logo
    PictureSlot.AWAY_LOGO -> R.string.fb_picture_away_logo
    PictureSlot.PHOTO -> R.string.fb_picture_photo
    PictureSlot.SECOND_PHOTO -> R.string.fb_picture_second_photo
    PictureSlot.LOGO -> R.string.fb_picture_logo
}

@StringRes
internal fun stepName(kind: HighlightKind): Int = when (kind) {
    HighlightKind.INTRO -> R.string.fb_step_intro
    HighlightKind.CRESTS -> R.string.fb_step_crests
    HighlightKind.SCORE -> R.string.fb_step_score
    HighlightKind.LINEUP -> R.string.fb_step_lineup
    HighlightKind.EVENT -> R.string.fb_step_event
    HighlightKind.GOAL -> R.string.fb_step_goal
    HighlightKind.SCORER -> R.string.fb_step_scorer
    HighlightKind.STATS -> R.string.fb_step_stats
    HighlightKind.BEST_PLAYER -> R.string.fb_step_best_player
    HighlightKind.FINAL -> R.string.fb_step_final
}

/** What a part of a design is called; the eleven players of a line-up are numbered. */
@Composable
internal fun partName(part: String): String {
    val player = part.removePrefix("player_").toIntOrNull()
    if (part.startsWith("player_") && player != null) {
        return androidx.compose.ui.res.stringResource(R.string.fb_part_player_n, player)
    }
    val id = when (part) {
        "panel" -> R.string.fb_part_panel
        "home_logo" -> R.string.fb_part_home_logo
        "away_logo" -> R.string.fb_part_away_logo
        "home_name" -> R.string.fb_part_home_name
        "away_name" -> R.string.fb_part_away_name
        "score" -> R.string.fb_part_score
        "competition" -> R.string.fb_part_competition
        "status" -> R.string.fb_part_status
        "title" -> R.string.fb_part_title
        "stats" -> R.string.fb_part_stats
        "icon" -> R.string.fb_part_icon
        "player" -> R.string.fb_part_player
        "minute" -> R.string.fb_part_minute
        "logo" -> R.string.fb_part_logo
        "subtitle" -> R.string.fb_part_subtitle
        "number" -> R.string.fb_part_number
        "photo" -> R.string.fb_part_photo
        "decoration" -> R.string.fb_part_decoration
        "particles" -> R.string.fb_part_particles
        "pitch" -> R.string.fb_part_pitch
        "bench" -> R.string.fb_part_bench
        else -> null
    }
    return if (id == null) part else androidx.compose.ui.res.stringResource(id)
}
