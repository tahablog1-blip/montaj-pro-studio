package com.montajpro.core.tracking

import com.montajpro.core.motion.Keyframes
import com.montajpro.core.tactics.GeometryKey
import com.montajpro.core.tactics.TacticEngine
import com.montajpro.core.tactics.TacticGeometry
import com.montajpro.core.tactics.TacticKind
import com.montajpro.core.tactics.TacticRanges
import com.montajpro.core.tactics.TacticSpec
import kotlin.math.abs
import kotlin.math.hypot

/** Where the followed player is on the film at one moment of an element, [localUs] from its start. */
data class PathPoint(val localUs: Long, val head: Place, val feet: Place) {
    val middle: Place get() = Place((head.x + feet.x) / 2, (head.y + feet.y) / 2)
}

/**
 * Hangs an element on a followed player by writing his movement into the element's own keys, so
 * that preview and export need nothing new and any moment can still be corrected by hand.
 */
object TrackBinding {
    /** Keys closer than this to the straight way between their neighbours are left out. */
    private const val TOLERANCE = 0.0025f

    /** A ring's width for each unit of the player's height. */
    private const val RING_PER_HEIGHT = 0.75f

    /** Further back than the reach within which two keys count as one. */
    private const val PIN_US = Keyframes.SNAP_US + 10_000L

    /**
     * The width a ring needs to sit under this player, in the thousandths of the film's short side
     * that elements are measured in. His middle height over the run decides it.
     */
    fun ringSize(points: List<FilmPoint>, filmWidth: Int, filmHeight: Int): Int? {
        val (width, height) = TacticEngine.designSize(filmWidth, filmHeight)
        val tall = points.map { hypot((it.feet.x - it.head.x) * width, (it.feet.y - it.head.y) * height) }.sorted()
        if (tall.isEmpty()) return null
        return (tall[tall.size / 2] * RING_PER_HEIGHT).toInt().coerceIn(TacticRanges.SIZE)
    }

    /** The place on the player an element of this kind holds on to. */
    fun anchor(kind: TacticKind, point: PathPoint): Place =
        if (kind == TacticKind.TAG) point.head else point.feet

    /**
     * The points of the element that go with the player. A line joins several players, so only its
     * corner nearest to this one goes; everything else moves as a whole.
     */
    fun boundPoints(spec: TacticSpec, atLocalUs: Long, player: PathPoint): List<Int> {
        val points = TacticGeometry.pointsAt(spec, atLocalUs)
        val count = points.size / 2
        if (spec.kind != TacticKind.LINE) return (0 until count).toList()
        val feet = player.feet
        return listOf((0 until count).minBy { hypot(points[it * 2] - feet.x, points[it * 2 + 1] - feet.y) })
    }

    /**
     * Whether the point jumps onto the player. A ring, a light, a card and the corner of a line
     * belong on him; arrows, areas and words keep the place they were given beside him.
     */
    private fun snaps(kind: TacticKind): Boolean =
        kind == TacticKind.CIRCLE || kind == TacticKind.SPOTLIGHT || kind == TacticKind.TAG || kind == TacticKind.LINE

    /**
     * The element with [bound] points following [path]. What it did before the path begins is kept;
     * after the path ends the bound points stay where it left them.
     */
    fun bind(spec: TacticSpec, path: List<PathPoint>, bound: List<Int>): TacticSpec {
        if (path.isEmpty() || bound.isEmpty()) return spec
        val ordered = path.sortedBy { it.localUs }
        val first = ordered.first()
        val last = ordered.last()
        val base = TacticGeometry.pointsAt(spec, first.localUs)
        val start = anchor(spec.kind, first)
        val offsets = bound.associateWith { i ->
            if (snaps(spec.kind)) {
                0f to 0f
            } else {
                (base[i * 2] - start.x) to (base[i * 2 + 1] - start.y)
            }
        }

        fun held(points: List<Float>, player: PathPoint): List<Float> {
            val at = anchor(spec.kind, player)
            val next = points.toMutableList()
            for (i in bound) {
                if (i * 2 + 1 >= next.size) continue
                val (dx, dy) = offsets.getValue(i)
                next[i * 2] = TacticRanges.coordinate(at.x + dx)
                next[i * 2 + 1] = TacticRanges.coordinate(at.y + dy)
            }
            return next
        }

        val followed = ordered.map { GeometryKey(it.localUs, held(TacticGeometry.pointsAt(spec, it.localUs), it)) }
        // Straight runs are kept by their two ends alone, so cutting one off here would bend what
        // is left. One more key just before the path pins what the element did up to it.
        val pin = first.localUs - PIN_US
        val before = spec.keys.filter { it.atUs < pin - Keyframes.SNAP_US } +
            if (pin > 0) listOf(GeometryKey(pin, TacticGeometry.pointsAt(spec, pin))) else emptyList()
        val after = spec.keys.filter { it.atUs > last.localUs + Keyframes.SNAP_US }
            .map { it.copy(points = held(it.points, last)) }
        val room = TacticRanges.MAX_KEYS - before.size - after.size
        if (room < 2) return spec
        var tolerance = TOLERANCE
        var kept = thin(followed, tolerance)
        while (kept.size > room) {
            tolerance *= 1.6f
            kept = thin(followed, tolerance)
        }
        // The fixed points are what shows if every key is later removed: where he started.
        return spec.copy(points = kept.first().points, keys = before + kept + after)
    }

    /** The fewest keys whose straight ways pass within [tolerance] of all the others (Douglas-Peucker in time). */
    private fun thin(keys: List<GeometryKey>, tolerance: Float): List<GeometryKey> {
        if (keys.size <= 2) return keys
        val keep = BooleanArray(keys.size)
        keep[0] = true
        keep[keys.lastIndex] = true
        val open = ArrayDeque<IntArray>()
        open.addLast(intArrayOf(0, keys.lastIndex))
        while (open.isNotEmpty()) {
            val (from, to) = open.removeLast()
            val a = keys[from]
            val b = keys[to]
            val span = (b.atUs - a.atUs).toFloat()
            var worst = tolerance
            var at = -1
            for (i in from + 1 until to) {
                val along = if (span > 0f) (keys[i].atUs - a.atUs) / span else 0f
                var off = 0f
                for (v in keys[i].points.indices) {
                    val straight = a.points[v] + (b.points[v] - a.points[v]) * along
                    off = maxOf(off, abs(keys[i].points[v] - straight))
                }
                if (off > worst) {
                    worst = off
                    at = i
                }
            }
            if (at >= 0) {
                keep[at] = true
                open.addLast(intArrayOf(from, at))
                open.addLast(intArrayOf(at, to))
            }
        }
        return keys.filterIndexed { i, _ -> keep[i] }
    }

    /** A guess longer than this is not trusted to have stayed on the same player. */
    const val LONG_DOUBT_US = 800_000L

    /**
     * The part of [points] that can be trusted to be on the player: a guess at either end, or one
     * as long as [longUs] in the middle, ends it there, so that a ring never stays on empty grass
     * once the player has been lost.
     */
    fun trusted(points: List<FilmPoint>, doubts: List<LongRange>, stepUs: Long, longUs: Long = LONG_DOUBT_US): List<FilmPoint> {
        if (points.isEmpty() || doubts.isEmpty()) return points
        val near = maxOf(stepUs, 1L) * 2
        var from = points.first().filmUs
        var until = points.last().filmUs
        for (doubt in doubts.sortedBy { it.first }) {
            if (doubt.first <= from + near && doubt.last > from) {
                from = doubt.last + 1
                continue
            }
            if (doubt.first >= from && (doubt.last >= until - near || doubt.last - doubt.first >= longUs)) {
                until = doubt.first - 1
                break
            }
        }
        return points.filter { it.filmUs in from..until }
    }
}
