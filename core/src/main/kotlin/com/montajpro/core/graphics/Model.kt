package com.montajpro.core.graphics

/** Names of these enums are stored in projects: add to them, never rename. */

/** Stored in projects through template ids: add values, never rename. */
enum class GraphicCategory { SCORE, EVENT, PLAYER, STATS, LINEUP, TRANSITION, TITLE, CINEMATIC, STICKER, LOWER_THIRD, PROMO, END_SCREEN, MEME, QR, EMOJI, TIMER, INTRO }

enum class GraphicStyle { BROADCAST, EDITORIAL, CINEMATIC, MINIMAL, NEON, GLASS, SPORTS_3D, DARK, DYNAMIC, ARABIC }

enum class EnterMotion { NONE, FADE, SLIDE, ZOOM_IN, ZOOM_OUT, BOUNCE, FLIP, STAGGER, REVEAL, CINEMATIC, GLITCH, FLASH, BLUR }

enum class HoldMotion { NONE, FLOAT, PULSE, SHINE, FLICKER, SHAKE, DRIFT }

enum class ExitMotion { NONE, FADE, SLIDE, ZOOM, FLIP, STAGGER, REVEAL, GLITCH, BLUR }

/** Where a sliding graphic comes from, and leaves to. */
enum class FromSide { BOTTOM, TOP, LEFT, RIGHT }

/** What is drawn behind a graphic, over the video. */
enum class Backdrop { NONE, DIM, GRADIENT, STRIPES, PITCH, SPOTLIGHTS, PARTICLES }

enum class TeamSide { HOME, AWAY }

enum class ScoreStatus { NONE, HALF_TIME, FULL_TIME, EXTRA_TIME, LIVE_UPDATE }

enum class MatchEvent {
    GOAL, GREAT_GOAL, PENALTY_GOAL, OWN_GOAL, YELLOW_CARD, RED_CARD, SECOND_YELLOW, SUBSTITUTION,
    INJURY, PENALTY, VAR_NO_GOAL, VAR_GOAL, OFFSIDE, HALF_TIME, SECOND_HALF, FULL_TIME, ADDED_TIME,
}

enum class StatKind(val percent: Boolean = false) {
    POSSESSION(true), SHOTS, SHOTS_ON_TARGET, CORNERS, FOULS, PASSES, PASS_ACCURACY(true), YELLOW_CARDS,
    RED_CARDS, OFFSIDES, DISTANCE_KM,
}

enum class StatPeriod { FULL_MATCH, FIRST_HALF }

enum class GraphicLanguage { ARABIC, ENGLISH }

/** What a player card calls its player, unless the user types something else. */
enum class PlayerAward { MAN_OF_THE_MATCH, BEST_PLAYER, STAR, TOP_SCORER, ASSIST_MAKER }

/** The colours a user can change on one graphic; unchanged ones come from the match. */
enum class ColorRole { PRIMARY, SECONDARY, ACCENT, PANEL, TEXT }

/** The texts a user can override on one graphic. */
enum class TextField {
    TITLE, SUBTITLE, MINUTE, PLAYER_NAME, PLAYER_NUMBER, SECOND_NAME, SECOND_NUMBER, VALUE,
    HOME_NAME, AWAY_NAME, HOME_SCORE, AWAY_SCORE, COMPETITION, GOALS, ASSISTS, SECOND_VALUE, SECOND_GOALS,
    SECOND_ASSISTS,
}

enum class PictureSlot { HOME_LOGO, AWAY_LOGO, PHOTO, SECOND_PHOTO, LOGO }

data class PlayerInfo(
    val name: String,
    val number: Int = 0,
    val position: String = "",
    /** A file in the app's own storage, or empty. */
    val photo: String = "",
    val substitute: Boolean = false,
)

data class TeamIdentity(
    val name: String = "",
    val shortName: String = "",
    val logo: String = "",
    val primary: Long,
    val secondary: Long = 0xFFFFFFFF,
    val score: Int = 0,
    val players: List<PlayerInfo> = emptyList(),
    val formation: String = "4-3-3",
)

/** Entered once for a project; every graphic reads it unless told otherwise. */
data class MatchIdentity(
    val home: TeamIdentity = TeamIdentity(primary = 0xFF1D4ED8),
    val away: TeamIdentity = TeamIdentity(primary = 0xFFB91C1C),
    val competition: String = "",
    val details: String = "",
    val language: GraphicLanguage = GraphicLanguage.ARABIC,
    val font: String = "cairo",
    /** Score of the first of two legs. */
    val firstLegHome: Int = 0,
    val firstLegAway: Int = 0,
    /** One letter per kick: o scored, x missed. */
    val penaltiesHome: String = "",
    val penaltiesAway: String = "",
    val stats: Map<StatKind, Pair<Int, Int>> = emptyMap(),
    val firstHalfStats: Map<StatKind, Pair<Int, Int>> = emptyMap(),
) {
    fun team(side: TeamSide): TeamIdentity = if (side == TeamSide.HOME) home else away

    fun stat(kind: StatKind, period: StatPeriod = StatPeriod.FULL_MATCH): Pair<Int, Int> =
        (if (period == StatPeriod.FIRST_HALF) firstHalfStats else stats)[kind]
            ?: if (kind.percent) 50 to 50 else 0 to 0
}

/** A change to one part of one graphic. */
data class PartTweak(
    val hidden: Boolean = false,
    /** Moved by thousandths of the frame's width and height. */
    val dx: Int = 0,
    val dy: Int = 0,
    val scalePercent: Int = 100,
)

/** One graphic on the timeline: which design, and everything changed from its defaults. */
data class GraphicSpec(
    val template: String,
    val team: TeamSide = TeamSide.HOME,
    val player: Int = 0,
    val secondPlayer: Int = 1,
    val event: MatchEvent = MatchEvent.GOAL,
    val status: ScoreStatus = ScoreStatus.NONE,
    val stat: StatKind = StatKind.POSSESSION,
    val period: StatPeriod = StatPeriod.FULL_MATCH,
    val award: PlayerAward = PlayerAward.MAN_OF_THE_MATCH,
    val texts: Map<TextField, String> = emptyMap(),
    val colors: Map<ColorRole, Long> = emptyMap(),
    val pictures: Map<PictureSlot, String> = emptyMap(),
    val parts: Map<String, PartTweak> = emptyMap(),
    /** Null follows the match identity. */
    val font: String? = null,
    val textScalePercent: Int = 100,
    val logoScalePercent: Int = 100,
    val offsetX: Int = 0,
    val offsetY: Int = 0,
    val scalePercent: Int = 100,
    val opacityPercent: Int = 100,
    val panelOpacityPercent: Int = 100,
    val shadowPercent: Int = 60,
    val glowPercent: Int = 60,
    val borderPercent: Int = 50,
    /** Null keeps the design's own movement. */
    val enter: EnterMotion? = null,
    val hold: HoldMotion? = null,
    val exit: ExitMotion? = null,
    val from: FromSide? = null,
    val speedPercent: Int = 100,
    val backdrop: Backdrop? = null,
    val countUp: Boolean = true,
)

/** What each number of a graphic may be; the editor's sliders and the project reader agree on these. */
object GraphicRanges {
    val textScale = 50..200
    val logoScale = 40..220
    val offset = -1000..1000
    val scale = 25..250
    val percent = 0..100
    val speed = 25..300
    val partScale = 30..300
    val score = 0..99
    val shirt = 0..999
    val player = 0..99
    const val MAX_TEXT = 120
    const val MAX_PLAYERS = 40
    const val MAX_KICKS = 20
    const val MIN_DURATION_US = 500_000L
    const val MAX_DURATION_US = 60_000_000L
}

/** A graphic the user kept, with everything they changed, to add again later. */
data class SavedDesign(
    val id: String,
    val name: String,
    val spec: GraphicSpec,
    val durationUs: Long,
)

/** What the studio remembers between projects. */
data class StudioLibrary(
    /** Template ids, newest first. */
    val favorites: List<String> = emptyList(),
    val saved: List<SavedDesign> = emptyList(),
)
