package com.montajpro.core.coach

import com.montajpro.core.tracking.Detection
import com.montajpro.core.tracking.Picture
import com.montajpro.core.tracking.PlayerDetector
import com.montajpro.core.tracking.PlayerScan
import com.montajpro.core.tracking.Teams
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Someone on one picture: where his feet are, as parts of the picture (0 to 1), and his team (0, 1, or -1). */
data class CoachPlayer(val x: Float, val y: Float, val team: Int)

/** One picture of the part read, [seconds] after its start, with who was found on it. */
data class CoachFrame(
    val seconds: Double,
    val players: List<CoachPlayer>,
    val ball: CoachPlayer?,
    /** Kit colour (0xRRGGBB) of team 0 and team 1 on this picture, or -1 when unknown. */
    val kits: IntArray = intArrayOf(-1, -1),
) {
    override fun equals(other: Any?) = other is CoachFrame && seconds == other.seconds &&
        players == other.players && ball == other.ball && kits.contentEquals(other.kits)

    override fun hashCode() = (seconds.hashCode() * 31 + players.hashCode()) * 31 + kits.contentHashCode()
}

/** What is sent with the pictures: the length read and where everyone was on each picture. */
data class CoachScene(val lengthSeconds: Double, val frames: List<CoachFrame>) {
    /** The kit of each team, taken from the first picture that shows it. */
    fun kit(team: Int): Int = frames.firstNotNullOfOrNull { f -> f.kits[team].takeIf { it >= 0 } } ?: -1
}

/** Finds the players of one picture for the reading, and keeps the two teams the same from picture to picture. */
object CoachScan {
    private const val SURE_BALL = 0.3f

    fun frame(detector: PlayerDetector, picture: Picture, seconds: Double): CoachFrame {
        val w = picture.width.toFloat()
        val h = picture.height.toFloat()
        val players = PlayerScan.scan(detector, picture)
        val teams = Teams.split(players)
        val found = players.mapIndexed { i, d -> CoachPlayer(d.box.cx / w, d.box.bottom / h, teams[i]) }
        val short = min(picture.width, picture.height).toFloat()
        val ball = PlayerScan.tiles(picture.width, picture.height)
            .flatMap { detector.balls(picture, it) }
            .filter { it.score >= SURE_BALL && it.box.width < short * 0.08f }
            .maxByOrNull { it.score }
            ?.let { CoachPlayer(it.box.cx / w, it.box.cy / h, -1) }
        val kits = IntArray(2) { team -> kitOf(picture, players.filterIndexed { i, _ -> teams[i] == team }) }
        return CoachFrame(seconds, found, ball, kits)
    }

    /**
     * Teams are named 0 and 1 afresh on every picture. This turns each picture's names round where
     * its kits are nearer the other way to the first picture that showed both kits.
     */
    fun align(frames: List<CoachFrame>): List<CoachFrame> {
        val first = frames.firstOrNull { it.kits[0] >= 0 && it.kits[1] >= 0 } ?: return frames
        val a = first.kits[0]
        val b = first.kits[1]
        return frames.map { f ->
            val swap = when {
                f.kits[0] >= 0 && f.kits[1] >= 0 -> distance(f.kits[0], b) + distance(f.kits[1], a) < distance(f.kits[0], a) + distance(f.kits[1], b)
                f.kits[0] >= 0 -> distance(f.kits[0], b) < distance(f.kits[0], a)
                f.kits[1] >= 0 -> distance(f.kits[1], a) < distance(f.kits[1], b)
                else -> false
            }
            if (!swap) f else f.copy(
                players = f.players.map { if (it.team < 0) it else it.copy(team = 1 - it.team) },
                kits = intArrayOf(f.kits[1], f.kits[0]),
            )
        }
    }

    fun distance(a: Int, b: Int): Int {
        val dr = (a shr 16 and 0xFF) - (b shr 16 and 0xFF)
        val dg = (a shr 8 and 0xFF) - (b shr 8 and 0xFF)
        val db = (a and 0xFF) - (b and 0xFF)
        return dr * dr + dg * dg + db * db
    }

    /** The average colour of the shirts of [players], leaving out grass, or -1 when none could be read. */
    fun kitOf(picture: Picture, players: List<Detection>): Int {
        var r = 0L
        var g = 0L
        var b = 0L
        var n = 0L
        for (p in players) {
            val box = p.box
            val left = max(0, (box.cx - box.width * 0.2f).roundToInt())
            val right = min(picture.width - 1, (box.cx + box.width * 0.2f).roundToInt())
            val top = max(0, (box.top + box.height * 0.2f).roundToInt())
            val bottom = min(picture.height - 1, (box.top + box.height * 0.45f).roundToInt())
            for (y in top..bottom) for (x in left..right) {
                val c = picture.rgb(x, y)
                val cr = c shr 16 and 0xFF
                val cg = c shr 8 and 0xFF
                val cb = c and 0xFF
                if (cg > cr + 12 && cg > cb + 12) continue
                r += cr; g += cg; b += cb; n++
            }
        }
        if (n == 0L) return -1
        return ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
    }
}
