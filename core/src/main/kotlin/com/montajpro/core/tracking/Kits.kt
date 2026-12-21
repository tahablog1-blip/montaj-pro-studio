package com.montajpro.core.tracking

/**
 * The kits on the pitch when a player is chosen: his team's, and the other kits he must never be
 * taken for. A far player's own colours are few pixels and easily confused; a whole team's kit,
 * taken from many players, is steady. Someone who looks more like another team than like the
 * chosen player's team is not him, however close he runs.
 */
class Kits private constructor(
    /** His team's kit, or his own colours when he is in neither team (a referee, a goalkeeper). */
    private val own: Appearance,
    /** The kits he is not wearing. */
    private val others: List<Appearance>,
) {
    /** Whether someone in [look] could be the chosen player. Unknown colours are given the benefit of the doubt. */
    fun fits(look: Appearance?): Boolean {
        look ?: return true
        val mine = likeness(look)
        return mine >= LEAST && others.none { look.similarity(it) > mine + MARGIN }
    }

    /** How much [look] is like the chosen player's kit. */
    fun likeness(look: Appearance): Float = look.similarity(own)

    companion object {
        /** How much more like another kit someone must look to be ruled out. */
        private const val MARGIN = 0.04f

        /** Less like his kit than this is someone else, even in a kit seen nowhere else (a referee). */
        private const val LEAST = 0.3f

        /** Someone in neither team is a kit to keep apart only when this unlike the chosen player's. */
        private const val OUTSIDER = 0.4f

        /** Players needed in a team for its kit to be trusted over one player's colours. */
        private const val TEAM = 2

        /**
         * The kits seen in [everyone] (the players of the frame, with their looks), as they stand for
         * [chosen]. Null when the frame shows no second kit to tell him from.
         */
        fun of(everyone: List<Detection>, chosen: Detection): Kits? {
            val look = chosen.look ?: return null
            val players = everyone.filter { it.look != null && it.box.overlap(chosen.box) < 0.5f } + chosen
            val teams = Teams.split(players)
            val mine = teams.last()
            val own = (if (mine in 0..1) kitOf(players, teams, mine) else null) ?: look
            // The other team, and those in neither team: referees and goalkeepers.
            val others = (0..1).filter { it != mine }.mapNotNull { kitOf(players, teams, it) } +
                players.filterIndexed { i, _ -> teams[i] == -1 && i != players.lastIndex }
                    .mapNotNull { it.look }
                    .filter { it.similarity(own) < OUTSIDER }
            return if (others.isEmpty()) null else Kits(own, others)
        }

        private fun kitOf(players: List<Detection>, teams: IntArray, team: Int): Appearance? {
            val members = players.filterIndexed { i, _ -> teams[i] == team }
            return if (members.size >= TEAM) average(members) else null
        }

        private fun average(members: List<Detection>): Appearance? {
            var kit: Appearance? = null
            members.forEachIndexed { n, member ->
                val look = member.look ?: return@forEachIndexed
                kit = kit?.towards(look, 1f / (n + 1)) ?: look
            }
            return kit
        }
    }
}
