package com.montajpro.core.tactics

import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.TimelineEditor
import com.montajpro.core.graphics.Colors
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.DEFAULT_IMAGE_US
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.Project

/**
 * A tactics board: a drawn pitch with no film under it, on which the studio's own tools work.
 * Places on the pitch are given along its length from the home goal (0) to the away goal (1),
 * and across it from the home team's left touchline (0) to its right (1).
 */
enum class BoardShape(val aspect: AspectRatio, val width: Int, val height: Int) {
    /** The pitch lies across the screen, the home team attacking to the right. */
    LANDSCAPE(AspectRatio.R16_9, 1920, 1080),

    /** The pitch stands up the screen, the home team attacking upwards. */
    PORTRAIT(AspectRatio.R9_16, 1080, 1920),

    SQUARE(AspectRatio.R1_1, 1080, 1080),
    ;

    val vertical: Boolean get() = this == PORTRAIT
}

/** The look of the drawn pitch. */
enum class PitchLook { GRASS, DARK, CHALK }

/** Where the pitch lies in the frame, as parts of the frame. */
data class PitchArea(val left: Float, val top: Float, val width: Float, val height: Float, val vertical: Boolean) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
}

object PitchLayout {
    /** A real pitch is 105 by 68 metres. */
    const val LENGTH_M = 105f
    const val WIDTH_M = 68f

    fun area(shape: BoardShape): PitchArea {
        val frameW = shape.width.toFloat()
        val frameH = shape.height.toFloat()
        val ratio = LENGTH_M / WIDTH_M
        return if (shape.vertical) {
            // Long side up the screen: as wide as fits, leaving room for titles above and below.
            var w = frameW * 0.88f
            var h = w * ratio
            if (h > frameH * 0.84f) {
                h = frameH * 0.84f
                w = h / ratio
            }
            PitchArea((frameW - w) / 2 / frameW, (frameH - h) / 2 / frameH, w / frameW, h / frameH, vertical = true)
        } else {
            var h = frameH * 0.82f
            var w = h * ratio
            if (w > frameW * 0.94f) {
                w = frameW * 0.94f
                h = w / ratio
            }
            PitchArea((frameW - w) / 2 / frameW, (frameH - h) / 2 / frameH, w / frameW, h / frameH, vertical = false)
        }
    }

    /** A place on the pitch ([along] from the home goal, [across] from the home left) in parts of the frame. */
    fun toFrame(shape: BoardShape, along: Float, across: Float): Pair<Float, Float> {
        val a = area(shape)
        return if (a.vertical) {
            // The home goal is at the bottom; the home team's left is on the left of the screen.
            (a.left + across * a.width) to (a.bottom - along * a.height)
        } else {
            // The home goal is on the left; facing right, the team's left is at the top.
            (a.left + along * a.width) to (a.top + across * a.height)
        }
    }

    /** Metres of the real pitch that the width of the frame covers, for measuring tools. */
    fun frameWidthMetres(shape: BoardShape): Int {
        val a = area(shape)
        // Across the screen lies the pitch's width when it stands up, its length when it lies down.
        val metresAcrossScreen = if (a.vertical) WIDTH_M else LENGTH_M
        return (metresAcrossScreen / a.width).toInt().coerceIn(TacticRanges.SCALE_METRES)
    }
}

/**
 * A team shape: the outfield lines from the back, each with its players' shirt numbers from the
 * team's left to its right.
 */
enum class Formation(val label: String, val lines: List<List<String>>) {
    F433("4-3-3", listOf(listOf("3", "4", "5", "2"), listOf("10", "6", "8"), listOf("11", "9", "7"))),
    F4231("4-2-3-1", listOf(listOf("3", "4", "5", "2"), listOf("6", "8"), listOf("11", "10", "7"), listOf("9"))),
    F442("4-4-2", listOf(listOf("3", "4", "5", "2"), listOf("11", "6", "8", "7"), listOf("10", "9"))),
    F4141("4-1-4-1", listOf(listOf("3", "4", "5", "2"), listOf("6"), listOf("11", "8", "10", "7"), listOf("9"))),
    F4411("4-4-1-1", listOf(listOf("3", "4", "5", "2"), listOf("11", "6", "8", "7"), listOf("10"), listOf("9"))),
    F4321("4-3-2-1", listOf(listOf("3", "4", "5", "2"), listOf("8", "6", "4"), listOf("10", "7"), listOf("9"))),
    F352("3-5-2", listOf(listOf("4", "5", "6"), listOf("3", "8", "10", "7", "2"), listOf("11", "9"))),
    F343("3-4-3", listOf(listOf("4", "5", "6"), listOf("3", "8", "10", "2"), listOf("11", "9", "7"))),
    F532("5-3-2", listOf(listOf("3", "4", "5", "6", "2"), listOf("10", "8", "7"), listOf("11", "9"))),
    F541("5-4-1", listOf(listOf("3", "4", "5", "6", "2"), listOf("11", "8", "10", "7"), listOf("9"))),
    ;

    val outfield: Int get() = lines.sumOf { it.size }
}

/** How high the team presses: where its back line and its front line stand along the pitch. */
enum class PressLevel(val back: Float, val front: Float) {
    LOW(0.10f, 0.40f),
    MID(0.17f, 0.50f),
    HIGH(0.28f, 0.66f),
}

data class BoardPlayer(val number: String, val along: Float, val across: Float, val keeper: Boolean)

data class BoardSetup(
    val shape: BoardShape = BoardShape.LANDSCAPE,
    val look: PitchLook = PitchLook.GRASS,
    val bothTeams: Boolean = true,
    val homeFormation: Formation = Formation.F433,
    val awayFormation: Formation = Formation.F442,
    val homePress: PressLevel = PressLevel.MID,
    val awayPress: PressLevel = PressLevel.MID,
    val homeColor: Int = HOME_RED,
    val awayColor: Int = AWAY_BLUE,
    val homeName: String = "",
    val awayName: String = "",
    val ball: Boolean = true,
    /** A line across the pitch where the home team's front line presses from. */
    val pressLine: Boolean = false,
    val durationUs: Long = 12_000_000,
) {
    companion object {
        const val HOME_RED = 0xFFE5383B.toInt()
        const val AWAY_BLUE = 0xFF2F6BFF.toInt()
        const val KEEPER_HOME = 0xFFFFD60A.toInt()
        const val KEEPER_AWAY = 0xFF2DC653.toInt()
        const val SHORTEST_US = 3_000_000L
        const val LONGEST_US = 120_000_000L
    }
}

object TacticBoard {

    /** The eleven of a team on its own pitch: the keeper first, then each line from the back. */
    fun players(formation: Formation, press: PressLevel): List<BoardPlayer> {
        val keeper = BoardPlayer("1", 0.035f, 0.5f, keeper = true)
        val lines = formation.lines
        val outfield = lines.mapIndexed { index, line ->
            val along = if (lines.size == 1) press.back else press.back + (press.front - press.back) * index / (lines.size - 1)
            line.mapIndexed { i, number -> BoardPlayer(number, along, across(i, line.size), keeper = false) }
        }.flatten()
        return listOf(keeper) + outfield
    }

    /** Spreads [count] players across the pitch, wide lines touching the flanks. */
    private fun across(index: Int, count: Int): Float = when (count) {
        1 -> 0.5f
        2 -> if (index == 0) 0.36f else 0.64f
        else -> {
            val margin = if (count >= 5) 0.08f else if (count == 4) 0.12f else 0.2f
            margin + (1 - 2 * margin) * index / (count - 1)
        }
    }

    /** The away team on the same pitch: its own shape turned round to face the other way. */
    fun mirrored(player: BoardPlayer): BoardPlayer = player.copy(along = 1f - player.along, across = 1f - player.across)

    /** Everything a new board shows, as studio elements, home team first. */
    fun specs(setup: BoardSetup): List<TacticSpec> {
        val shape = setup.shape
        val result = mutableListOf<TacticSpec>()
        fun token(player: BoardPlayer, color: Int): TacticSpec {
            val (x, y) = PitchLayout.toFrame(shape, player.along, player.across)
            return TacticSpec(
                TacticKind.MARKER,
                listOf(x, y).map(TacticRanges::coordinate),
                style = TacticStyle(color = color, widthPermille = 6, glowPercent = 20),
                motion = TacticMotion(enter = TacticEnter.POP, enterUs = 350_000, exit = TacticExit.NONE),
                glyph = MarkerGlyph.STEP,
                number = player.number,
                sizePermille = 78,
            )
        }
        for (player in players(setup.homeFormation, setup.homePress)) {
            result += token(player, if (player.keeper) BoardSetup.KEEPER_HOME else setup.homeColor)
        }
        if (setup.bothTeams) {
            for (player in players(setup.awayFormation, setup.awayPress).map(::mirrored)) {
                result += token(player, if (player.keeper) BoardSetup.KEEPER_AWAY else setup.awayColor)
            }
        }
        if (setup.ball) {
            val (x, y) = PitchLayout.toFrame(shape, 0.5f, 0.5f)
            result += TacticSpec(
                TacticKind.MARKER, listOf(x, y),
                style = TacticStyle(color = Colors.WHITE, widthPermille = 6, glowPercent = 30),
                motion = TacticMotion(enter = TacticEnter.POP, exit = TacticExit.NONE),
                glyph = MarkerGlyph.BALL,
                sizePermille = 46,
            )
        }
        if (setup.pressLine) {
            val along = setup.homePress.front + 0.04f
            val (x0, y0) = PitchLayout.toFrame(shape, along, 0.02f)
            val (x1, y1) = PitchLayout.toFrame(shape, along, 0.98f)
            result += TacticSpec(
                TacticKind.LINE, listOf(x0, y0, x1, y1),
                style = TacticStyle(color = Colors.YELLOW, widthPermille = 7, dashed = true, glowPercent = 40),
                motion = TacticMotion(enter = TacticEnter.DRAW, enterUs = 700_000, exit = TacticExit.NONE, loop = TacticLoop.FLOW),
                dots = false,
            )
        }
        val titles = listOfNotNull(
            setup.homeName.trim().takeIf { it.isNotEmpty() }?.let { it to setup.homeColor },
            setup.awayName.trim().takeIf { it.isNotEmpty() && setup.bothTeams }?.let { it to setup.awayColor },
        )
        if (titles.isNotEmpty()) {
            val area = PitchLayout.area(shape)
            val y = (area.top / 2).coerceAtLeast(0.03f)
            titles.forEachIndexed { i, (name, color) ->
                val x = if (titles.size == 1) 0.5f else if (i == 0) 0.3f else 0.7f
                result += TacticSpec(
                    TacticKind.LABEL, listOf(x, y),
                    style = TacticStyle(color = color, widthPermille = 6, glowPercent = 0),
                    motion = TacticMotion(enter = TacticEnter.SLIDE, exit = TacticExit.NONE),
                    look = LabelLook.BANNER,
                    text = name.take(TacticRanges.MAX_TEXT),
                    sizePermille = 110,
                )
            }
        }
        return result.map { it.sanitised() }
    }
}

/** Makes a new board: the drawn pitch as a still for the whole length, and the players on it. */
class TacticBoardBuilder(private val editor: TimelineEditor) {
    fun build(empty: Project, pitch: MediaRef, setup: BoardSetup): Project {
        val length = setup.durationUs.coerceIn(BoardSetup.SHORTEST_US, BoardSetup.LONGEST_US)
        var project = (editor.appendToMain(empty, listOf(pitch)) as? EditResult.Success)?.project
            ?: error("The pitch picture was refused")
        val still = project.mainTrack.clips.first()
        (editor.trimEnd(project, still.id, length - DEFAULT_IMAGE_US) as? EditResult.Success)?.let { project = it.project }
        val total = project.mainTrack.clips.first().durationUs
        for (spec in TacticBoard.specs(setup)) {
            (editor.addTactic(project, spec, 0, total) as? EditResult.Success)?.let { project = it.project }
        }
        return project
    }
}
