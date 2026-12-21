package com.montajpro.core.tracking

/**
 * Someone found on the frame shown when a scan started. Places are parts of the film's frame;
 * [team] is 0 or 1, or -1 when the kit fits neither side.
 */
data class Spotted(
    val head: Place,
    val feet: Place,
    val team: Int,
    val score: Float,
    val ball: Boolean = false,
)

/** Looks for every player, and the ball, on one frame, so that the user can choose by touch. */
object PlayerSpotting {
    /** Balls less sure than this are not offered. */
    private const val SURE_BALL = 0.3f

    /**
     * The players and the ball on the frame at the start of [target], or null when no frame can
     * be read there.
     */
    suspend fun spot(
        detector: PlayerDetector,
        frames: FrameSource,
        target: FollowTarget,
        onPicture: (LensPicture) -> Unit = {},
    ): List<Spotted>? {
        var found: List<Spotted>? = null
        frames.read(target.fromUs, target.fromUs + PlayerFollowing.STEP_US * 3, PlayerFollowing.STEP_US) { _, picture ->
            // The lens can show the frame while the players on it are still being looked for.
            onPicture(LensPicture.of(picture, target))
            found = spotIn(detector, picture, target)
            false
        }
        return found
    }

    /** The frame at the start of [target] for the lens alone, or null when none can be read there. */
    suspend fun picture(frames: FrameSource, target: FollowTarget): LensPicture? {
        var found: LensPicture? = null
        frames.read(target.fromUs, target.fromUs + PlayerFollowing.STEP_US * 3, PlayerFollowing.STEP_US) { _, picture ->
            found = LensPicture.of(picture, target)
            false
        }
        return found
    }

    fun spotIn(detector: PlayerDetector, picture: Picture, target: FollowTarget): List<Spotted> {
        val map = target.place(picture.width, picture.height)
        val pose = target.pose(target.filmUs(target.fromUs))
        val w = picture.width.toFloat()
        val h = picture.height.toFloat()
        val players = PlayerScan.scan(detector, picture)
        val teams = Teams.split(players)
        val out = players.mapIndexed { i, d ->
            Spotted(
                head = map.toFilm(Place(d.box.cx / w, d.box.top / h), pose),
                feet = map.toFilm(Place(d.box.cx / w, d.box.bottom / h), pose),
                team = teams[i],
                score = d.score,
            )
        }.toMutableList()
        val short = minOf(picture.width, picture.height).toFloat()
        val ball = PlayerScan.tiles(picture.width, picture.height)
            .flatMap { detector.balls(picture, it) }
            .filter { it.score >= SURE_BALL && it.box.width < short * 0.08f }
            .maxByOrNull { it.score }
        if (ball != null) {
            val middle = map.toFilm(Place(ball.box.cx / w, ball.box.cy / h), pose)
            out += Spotted(middle, middle, -1, ball.score, ball = true)
        }
        return out
    }
}
