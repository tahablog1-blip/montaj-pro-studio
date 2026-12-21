package com.montajpro.core.tracking

import com.montajpro.core.export.FrameSize
import com.montajpro.core.model.MediaKind
import com.montajpro.core.render.RenderPlan
import com.montajpro.core.render.StageTimeline
import com.montajpro.core.render.VideoSegment

/** The frames of one video, in the order they are shown. */
fun interface FrameSource {
    /**
     * Hands [onFrame] the frames from [fromUs] to [toUs] of the video, about [stepUs] apart, until
     * it answers false. A picture is only good until [onFrame] returns.
     */
    suspend fun read(fromUs: Long, toUs: Long, stepUs: Long, onFrame: (timeUs: Long, picture: Picture) -> Boolean)
}

/** Where on the film the followed player was, [filmUs] from the film's start: his head and his feet. */
data class FilmPoint(val filmUs: Long, val head: Place, val feet: Place)

/** The part of one clip that a player can be followed through, from the moment he is pointed at. */
class FollowTarget private constructor(
    val segment: VideoSegment,
    private val stage: StageTimeline,
    private val film: FrameSize,
    /** Times of the source video. */
    val fromUs: Long,
    val toUs: Long,
    /** The earliest time of the source video on the film, for following backwards. */
    val earliestUs: Long,
) {
    fun filmUs(sourceUs: Long): Long = segment.startUs + (sourceUs - segment.inUs)

    fun place(sourceWidth: Int, sourceHeight: Int) = FrameMapping(
        sourceWidth, sourceHeight, film.width, film.height,
        segment.mirrored, segment.rotationDegrees, segment.fillFrame,
    )

    fun pose(filmUs: Long) = stage.pose(filmUs)

    companion object {
        /** One run goes no further than this: ten minutes of a clip. The user may stop it any time. */
        const val LONGEST_US = 600_000_000L

        /** What can be followed from [filmUs], or null if no video is on the film there. */
        fun at(plan: RenderPlan, film: FrameSize, filmUs: Long, longestUs: Long = LONGEST_US): FollowTarget? {
            val segment = plan.video.lastOrNull { it.startUs <= filmUs } ?: return null
            if (filmUs >= segment.startUs + segment.durationUs) return null
            // A photo is followed like a video whose picture never changes.
            if (segment.media.kind == MediaKind.AUDIO) return null
            val from = segment.inUs + (filmUs - segment.startUs)
            return FollowTarget(
                segment, StageTimeline(plan.video), film, from, minOf(segment.outUs, from + longestUs),
                maxOf(segment.inUs, from - longestUs),
            )
        }
    }
}

/** What is followed: a player or the ball. */
enum class FollowKind { PLAYER, BALL }

/** Which way through the clip, from the moment pointed at. */
enum class FollowWay { FORWARD, BACKWARD }

/** One thing to follow: where it was pointed at on the film, and what it is. */
data class FollowRequest(val tap: Place, val kind: FollowKind = FollowKind.PLAYER)

sealed interface FollowOutcome {
    /** No picture could be read from the video there. */
    data object Unreadable : FollowOutcome

    /** The detector sees nobody where the user pointed. */
    data object NobodyThere : FollowOutcome

    data class Followed(
        val points: List<FilmPoint>,
        val end: TrackEnd,
        /** Stretches of the film worth a second look before trusting them. */
        val doubts: List<LongRange>,
        /** How far apart the frames that were looked at are. */
        val stepUs: Long,
        /** How many times the player was lost from sight and found again. */
        val refound: Int = 0,
        /** The samples as followed, in source time, for figures such as distance and speed. */
        val samples: List<TrackSample> = emptyList(),
    ) : FollowOutcome
}

/** Following one thing through frames, a player or the ball. */
private class Run(val kind: FollowKind, val player: Follower?, val ball: BallFollower?) {
    fun next(timeUs: Long, picture: Picture): Boolean = player?.next(timeUs, picture) ?: ball!!.next(timeUs, picture)
    fun finish(reason: TrackEnd): TrackResult = player?.finish(reason) ?: ball!!.finish(reason)
    val ended: Boolean get() = (player?.end ?: ball?.end) != null
    val refound: Int get() = player?.refound ?: 0
    val latest: TrackSample get() = player?.latest ?: ball!!.latest
}

/** Where each followed thing is at [filmUs], as it is being followed: null for one not found or ended. */
data class LiveFollow(val filmUs: Long, val places: List<FilmPoint?>)

/** Follows the player the user points at, from the video's frames to places on the film. */
object PlayerFollowing {
    /** Faster footage is not all looked at: a player moves very little in between. */
    const val STEP_US = 65_000L

    /** From this many followed at once, frames are read [MANY_STEP_US] apart. */
    const val MANY = 3

    /** The gap between frames when many are followed at once: still about ten frames a second. */
    const val MANY_STEP_US = 100_000L

    /** Until the frames show their own spacing. */
    private const val USUAL_US = 66_667L

    /** Going backwards, frames are read forwards a piece at a time and kept, smaller, for this long. */
    const val BACK_PIECE_US = 1_000_000L

    /**
     * [tap] is where the user pointed, on the film as shown at the start of [target].
     * [stopRequested] ends the run keeping what was followed so far.
     */
    suspend fun follow(
        detector: PlayerDetector,
        frames: FrameSource,
        target: FollowTarget,
        tap: Place,
        stopRequested: () -> Boolean = { false },
        onProgress: (Float) -> Unit = {},
        way: FollowWay = FollowWay.FORWARD,
        kind: FollowKind = FollowKind.PLAYER,
    ): FollowOutcome = followMany(detector, frames, target, listOf(FollowRequest(tap, kind)), stopRequested, onProgress, way).first()

    /**
     * Follows several things at once through the same frames, each from where it was pointed at.
     * The answers come in the order of [requests].
     */
    suspend fun followMany(
        looker: PlayerDetector,
        frames: FrameSource,
        target: FollowTarget,
        requests: List<FollowRequest>,
        stopRequested: () -> Boolean = { false },
        onProgress: (Float) -> Unit = {},
        way: FollowWay = FollowWay.FORWARD,
        onLive: (LiveFollow) -> Unit = {},
    ): List<FollowOutcome> {
        if (requests.isEmpty()) return emptyList()
        // Several followed at once share each frame's looks, and are looked at a little less often.
        val share = if (requests.size > 1) FrameShare(looker) else null
        val detector: PlayerDetector = share ?: looker
        val stepUs = if (requests.size >= MANY) MANY_STEP_US else STEP_US
        var runs: List<Run?>? = null
        var mapping: FrameMapping? = null
        var stopped = false
        var firstUs = 0L
        var lastUs = 0L
        var count = 0
        val backward = way == FollowWay.BACKWARD
        val endUs = if (backward) target.earliestUs else target.toUs
        val span = kotlin.math.abs(endUs - target.fromUs).coerceAtLeast(1)

        /** Where each one is on the film now, for showing the following as it goes. */
        fun report(timeUs: Long, all: List<Run?>) {
            val map = mapping ?: return
            val filmUs = target.filmUs(timeUs)
            val pose = target.pose(filmUs)
            onLive(
                LiveFollow(
                    filmUs,
                    all.map { run ->
                        if (run == null || run.ended) return@map null
                        val s = run.latest
                        if (s.timeUs != timeUs) return@map null
                        if (run.kind == FollowKind.BALL) {
                            val middle = map.toFilm(Place(s.cx, s.cy), pose)
                            FilmPoint(filmUs, middle, middle)
                        } else {
                            FilmPoint(filmUs, map.toFilm(Place(s.cx, s.headY), pose), map.toFilm(Place(s.cx, s.feetY), pose))
                        }
                    },
                ),
            )
        }

        fun take(timeUs: Long, picture: Picture): Boolean {
            share?.newFrame()
            val live = runs
            if (live == null) {
                val map = target.place(picture.width, picture.height)
                mapping = map
                val pose = target.pose(target.filmUs(target.fromUs))
                // The kits on the pitch are learnt once, for everyone followed from this frame.
                val everyone by lazy { PlayerScan.scan(detector, picture) }
                runs = requests.map { request ->
                    val at = map.toSource(request.tap, pose)
                    when (request.kind) {
                        FollowKind.PLAYER -> Follower.find(detector, picture, at.x, at.y)
                            ?.let { Run(FollowKind.PLAYER, Follower.start(detector, timeUs, picture, it, backward, everyone = everyone), null) }
                        FollowKind.BALL -> BallFollower.find(detector, picture, at.x, at.y)
                            ?.let { Run(FollowKind.BALL, null, BallFollower.start(detector, timeUs, picture, it, backward)) }
                    }
                }
                firstUs = timeUs
                lastUs = timeUs
                count = 1
                return runs!!.any { it != null } && !stopRequested()
            }
            var any = false
            for (run in live) {
                if (run == null || run.ended) continue
                if (run.next(timeUs, picture)) any = true
            }
            if (any) {
                lastUs = timeUs
                count++
                onProgress((kotlin.math.abs(timeUs - target.fromUs).toFloat() / span).coerceIn(0f, 1f))
                report(timeUs, live)
            }
            if (any && stopRequested()) {
                stopped = true
                return false
            }
            return any
        }

        var anything = false
        if (!backward) {
            frames.read(target.fromUs, target.toUs, stepUs) { timeUs, picture ->
                anything = true
                take(timeUs, picture)
            }
        } else {
            // Pieces are read forwards, kept small, and handed over last frame first.
            var pieceEnd = target.fromUs
            var goOn = true
            while (goOn && pieceEnd > target.earliestUs) {
                val pieceStart = maxOf(target.earliestUs, pieceEnd - BACK_PIECE_US)
                val kept = ArrayList<Pair<Long, ArrayPicture>>()
                frames.read(pieceStart, pieceEnd, stepUs) { timeUs, picture ->
                    if (timeUs <= pieceEnd) kept.add(timeUs to ArrayPicture.copyOf(picture))
                    true
                }
                if (kept.isEmpty()) break
                anything = true
                for ((timeUs, picture) in kept.asReversed()) {
                    // The first piece starts at the frame pointed at, the next ones just before the last.
                    if (runs != null && timeUs >= lastUs) continue
                    if (!take(timeUs, picture)) {
                        goOn = false
                        break
                    }
                }
                if (pieceStart <= target.earliestUs) break
                pieceEnd = pieceStart
            }
        }
        if (!anything) return requests.map { FollowOutcome.Unreadable }
        val all = runs ?: return requests.map { FollowOutcome.NobodyThere }
        val map = checkNotNull(mapping)
        val step = if (count > 1) kotlin.math.abs(lastUs - firstUs) / (count - 1) else USUAL_US
        val reason = if (stopped || stopRequested()) TrackEnd.STOPPED else TrackEnd.REACHED
        val tapUs = target.filmUs(target.fromUs)
        return all.map { run ->
            if (run == null) return@map FollowOutcome.NobodyThere
            val result = run.finish(reason)
            val smoothed = if (run.kind == FollowKind.PLAYER) TrackSmoothing.smooth(result.samples) else result.samples
            val points = smoothed.map { sample ->
                // The frame on screen when he was pointed at may be stamped a moment earlier.
                val filmUs = if (backward) minOf(target.filmUs(sample.timeUs), tapUs) else maxOf(target.filmUs(sample.timeUs), tapUs)
                val pose = target.pose(filmUs)
                if (run.kind == FollowKind.BALL) {
                    val middle = map.toFilm(Place(sample.cx, sample.cy), pose)
                    FilmPoint(filmUs, middle, middle)
                } else {
                    FilmPoint(
                        filmUs,
                        map.toFilm(Place(sample.cx, sample.headY), pose),
                        map.toFilm(Place(sample.cx, sample.feetY), pose),
                    )
                }
            }
            val doubts = result.doubts().map { target.filmUs(it.first)..target.filmUs(it.last) }
            FollowOutcome.Followed(points, result.end, doubts, step, run.refound, result.samples)
        }
    }
}
