package com.montajpro.core.tactics

import com.montajpro.core.graphics.Colors
import kotlin.math.hypot

/** A ready-made analysis that is drawn by itself on the players who were followed. */
enum class AutoPlan {
    /** The shape, the lines of the team and the man on the ball with his passes. */
    FULL,

    /** The deepest players joined by one line that moves with them. */
    BACK_LINE,

    /** The area the team holds between its outermost players. */
    SHAPE,

    /** Defence, midfield and attack, each joined by a line of its own. */
    UNITS,

    /** The nearest players closing down the opponent on the ball, and the area they shut. */
    PRESS,

    /** Who has the ball, his run, and the team-mates he can pass to. */
    BALL_OPTIONS,
}

/**
 * Works out the elements of an [AutoPlan] from players who were already followed. Everything it
 * makes is an ordinary moving shape from [TacticLinking], so it is changed like any other.
 */
object AutoTactics {
    /** Players at the back joined by the back line. */
    const val BACK_LINE = 4

    /** Players up front in the last unit. */
    private const val FRONT = 3

    /** Team-mates a pass may go to. */
    const val PASSES = 3

    /** Players who close the man on the ball down. */
    const val PRESSERS = 3

    val PRESS_COLOUR = 0xFFFF9F1C.toInt()

    /**
     * The elements for [plan]. [team] are the followed players of the side being analysed, [ball]
     * the followed ball and [rival] the followed opponent on the ball, when there are. [ownGoalRight]
     * says the side defends the goal on the right of the picture of [width] by [height].
     */
    fun plan(
        plan: AutoPlan,
        team: List<LinkMember>,
        ball: LinkMember?,
        rival: LinkMember?,
        ownGoalRight: Boolean,
        width: Int,
        height: Int,
    ): List<LinkedElement> {
        val field = Field(width, height, ownGoalRight)
        val starts = team.map(field::start)
        val team = together(starts, width, height).map { team[it] }
        return when (plan) {
            AutoPlan.BACK_LINE -> listOfNotNull(backLine(team, field))
            AutoPlan.SHAPE -> listOfNotNull(shape(team, field))
            AutoPlan.UNITS -> units(team, field)
            AutoPlan.PRESS -> press(team, rival ?: ball, field)
            AutoPlan.BALL_OPTIONS -> ballOptions(team, ball, rival, field)
            AutoPlan.FULL -> listOfNotNull(shape(team, field)) + units(team, field) +
                ballOptions(team, ball, rival, field)
        }
    }

    /** Further from the middle of the side than this many times the usual, someone is not with it. */
    private const val STRAY = 2.5f

    /** Further from his nearest team-mate than this many times the usual, and he stands alone. */
    private const val ALONE = 3.5f

    /**
     * Which of [places] stand with the rest of the side: someone on the touchline, on the bench or
     * on an advertising board, far from everyone else, would bend every shape towards him.
     */
    fun together(places: List<Pair<Float, Float>>, width: Int, height: Int): List<Int> {
        if (places.size < 4) return places.indices.toList()
        val (w, h) = TacticEngine.designSize(width, height)
        val xs = places.map { it.first }.sorted()
        val ys = places.map { it.second }.sorted()
        val cx = xs[xs.size / 2]
        val cy = ys[ys.size / 2]
        val far = places.map { hypot((it.first - cx) * w, (it.second - cy) * h) }
        val usual = far.sorted()[far.size / 2].coerceAtLeast(1f)
        // How far each one is from the team-mate nearest him: a man on his own is not in the side.
        val nearest = places.indices.map { i ->
            places.indices.filter { it != i }.minOf { j ->
                hypot((places[i].first - places[j].first) * w, (places[i].second - places[j].second) * h)
            }
        }
        val close = nearest.sorted()[nearest.size / 2].coerceAtLeast(1f)
        return places.indices.filter { far[it] <= usual * STRAY && !(nearest[it] > close * ALONE && far[it] > usual) }
    }

    /** Whether [plan] needs the opponent on the ball followed too. */
    fun needsRival(plan: AutoPlan): Boolean = plan == AutoPlan.PRESS

    /** Whether [plan] is better with the ball followed. */
    fun wantsBall(plan: AutoPlan): Boolean =
        plan == AutoPlan.PRESS || plan == AutoPlan.BALL_OPTIONS || plan == AutoPlan.FULL

    private class Field(val width: Int, val height: Int, val ownGoalRight: Boolean) {
        val w: Float
        val h: Float

        init {
            val (dw, dh) = TacticEngine.designSize(width, height)
            w = dw
            h = dh
        }

        fun start(member: LinkMember) = TacticLinking.anchor(member.spec, 0)

        /** How near his own goal he is: the larger, the deeper. */
        fun depth(member: LinkMember): Float = start(member).first.let { if (ownGoalRight) it else 1f - it }

        fun distance(a: LinkMember, b: LinkMember): Float {
            val (ax, ay) = start(a)
            val (bx, by) = start(b)
            return hypot((ax - bx) * w, (ay - by) * h)
        }
    }

    /**
     * [shape] joining [members], dropping those who leave the picture soonest until the rest are
     * on it together long enough. Null when too few are left.
     */
    private fun together(shape: LinkShape, members: List<LinkMember>, field: Field, style: TacticSpec? = null): LinkedElement? {
        var left = members.take(shape.most)
        while (left.size >= shape.fewest) {
            TacticLinking.join(shape, left, field.width, field.height, style)?.let { return it }
            left = left - left.minBy { it.endUs }
        }
        return null
    }

    private fun backLine(team: List<LinkMember>, field: Field): LinkedElement? {
        val deepest = team.sortedByDescending(field::depth).take(BACK_LINE)
        val style = TacticLinking.defaultLook(LinkShape.LINE, colourOf(team)).let {
            it.copy(style = it.style.copy(widthPermille = 8, glowPercent = 55))
        }
        return together(LinkShape.LINE, deepest, field, style)
    }

    /** The outermost players, going round: those no straight line between others can hold. */
    private fun shape(team: List<LinkMember>, field: Field): LinkedElement? {
        val outer = hull(team, field)
        if (outer.size < LinkShape.ZONE.fewest) return null
        val style = TacticLinking.defaultLook(LinkShape.ZONE, colourOf(team)).let {
            it.copy(style = it.style.copy(fillPercent = 14, widthPermille = 4, dashed = true))
        }
        return together(LinkShape.ZONE, outer, field, style)
    }

    private fun units(team: List<LinkMember>, field: Field): List<LinkedElement> {
        if (team.size < 4) return listOfNotNull(backLine(team, field))
        val byDepth = team.sortedByDescending(field::depth)
        val back = byDepth.take(BACK_LINE.coerceAtMost(byDepth.size - 2))
        val rest = byDepth.drop(back.size)
        val front = if (rest.size >= 4) rest.takeLast(FRONT.coerceAtMost(rest.size - 2)) else emptyList()
        val middle = rest.dropLast(front.size)
        val colour = colourOf(team)
        return listOf(back, middle, front).mapIndexedNotNull { i, unit ->
            if (unit.size < 2) return@mapIndexedNotNull null
            val style = TacticLinking.defaultLook(LinkShape.LINE, colour).let {
                it.copy(style = it.style.copy(widthPermille = if (i == 0) 8 else 5, dashed = i != 0, glowPercent = 40))
            }
            together(LinkShape.LINE, unit, field, style)
        }
    }

    private fun press(team: List<LinkMember>, target: LinkMember?, field: Field): List<LinkedElement> {
        target ?: return emptyList()
        val pressers = team.sortedBy { field.distance(it, target) }.take(PRESSERS)
        val arrow = TacticLinking.defaultLook(LinkShape.ARROW, PRESS_COLOUR).let {
            it.copy(style = it.style.copy(color = PRESS_COLOUR, dashed = false, widthPermille = 10))
        }
        val arrows = pressers.mapNotNull { TacticLinking.join(LinkShape.ARROW, listOf(it, target), field.width, field.height, arrow) }
        val trap = if (pressers.size >= 2) {
            val style = TacticLinking.defaultLook(LinkShape.ZONE, PRESS_COLOUR).let {
                it.copy(style = it.style.copy(fillPercent = 18))
            }
            together(LinkShape.ZONE, pressers + target, field, style)
        } else {
            null
        }
        return listOfNotNull(trap) + arrows
    }

    private fun ballOptions(team: List<LinkMember>, ball: LinkMember?, rival: LinkMember?, field: Field): List<LinkedElement> {
        if (team.size < 2) return emptyList()
        // Without the ball, the one nearest the opponent on it, or else the one furthest forward.
        val carrier = when {
            ball != null -> team.minBy { field.distance(it, ball) }
            rival != null -> team.minBy { field.distance(it, rival) }
            else -> team.minBy(field::depth)
        }
        val mates = (team - carrier).sortedBy { field.distance(it, carrier) }.take(PASSES)
        val arrows = mates.mapNotNull { TacticLinking.join(LinkShape.ARROW, listOf(carrier, it), field.width, field.height) }
        val tail = TacticLinking.run(RunMark.TAIL, carrier, field.width, field.height)
        return arrows + listOfNotNull(tail)
    }

    private fun colourOf(team: List<LinkMember>): Int = team.firstOrNull()?.spec?.style?.color ?: Colors.WHITE

    /** The members on the outside of the team at the start, by the gift-wrapping way. */
    private fun hull(team: List<LinkMember>, field: Field): List<LinkMember> {
        if (team.size <= 3) return team
        val places = team.map { val (x, y) = field.start(it); (x * field.w) to (y * field.h) }
        val first = places.indices.minWith(compareBy({ places[it].first }, { places[it].second }))
        val out = ArrayList<Int>()
        var at = first
        do {
            out += at
            var next = (at + 1) % places.size
            for (i in places.indices) {
                if (i == at) continue
                val turn = cross(places[at], places[next], places[i])
                val further = turn == 0f &&
                    dist(places[at], places[i]) > dist(places[at], places[next])
                if (turn < 0f || further) next = i
            }
            at = next
        } while (at != first && out.size <= places.size)
        return out.distinct().map { team[it] }
    }

    private fun cross(o: Pair<Float, Float>, a: Pair<Float, Float>, b: Pair<Float, Float>) =
        (a.first - o.first) * (b.second - o.second) - (a.second - o.second) * (b.first - o.first)

    private fun dist(a: Pair<Float, Float>, b: Pair<Float, Float>) = hypot(a.first - b.first, a.second - b.second)
}
