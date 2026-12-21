package com.montajpro.core.tracking

/**
 * Splits the players of a frame into two teams by the colours of their kits. The two most unlike
 * kits among the surest players start the teams; everyone joins the one he looks more like, and
 * those like neither (referees, goalkeepers) are left out.
 */
object Teams {
    /** Kits less alike than this belong to different teams. */
    private const val APART = 0.45f

    /** Looking at least this much like his team is needed to be counted in it. */
    private const val MEMBER = 0.5f

    /**
     * For each of [players], 0 or 1 for his team, or -1 when he fits neither. All -1 when the frame
     * does not show two different kits.
     */
    fun split(players: List<Detection>): IntArray {
        val out = IntArray(players.size) { -1 }
        val looks = players.map { it.look }
        val sure = players.indices.filter { looks[it] != null && players[it].score >= 0.4f }
        if (sure.size < 2) return out
        var a = -1
        var b = -1
        var least = 2f
        for (i in sure) for (j in sure) {
            if (j <= i) continue
            val alike = looks[i]!!.similarity(looks[j]!!)
            if (alike < least) {
                least = alike
                a = i
                b = j
            }
        }
        if (a < 0 || least > APART) return out
        // Each team's kit is the average of those most like its first player, so one odd kit does not lead.
        var teamA = looks[a]!!
        var teamB = looks[b]!!
        repeat(2) {
            var nextA = teamA
            var nextB = teamB
            for (i in sure) {
                val look = looks[i]!!
                val toA = look.similarity(teamA)
                val toB = look.similarity(teamB)
                if (toA > toB && toA >= MEMBER) nextA = nextA.towards(look, 0.2f)
                if (toB > toA && toB >= MEMBER) nextB = nextB.towards(look, 0.2f)
            }
            teamA = nextA
            teamB = nextB
        }
        for (i in players.indices) {
            val look = looks[i] ?: continue
            val toA = look.similarity(teamA)
            val toB = look.similarity(teamB)
            out[i] = when {
                toA >= MEMBER && toA > toB + 0.05f -> 0
                toB >= MEMBER && toB > toA + 0.05f -> 1
                else -> -1
            }
        }
        return out
    }
}
