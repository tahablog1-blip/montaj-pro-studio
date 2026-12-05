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
) {
    fun filmUs(sourceUs: Long): Long = segment.startUs + (sourceUs - segment.inUs)

    fun place(sourceWidth: Int, sourceHeight: Int) = FrameMapping(
        sourceWidth, sourceHeight, film.width, film.height,
        segment.mirrored, segment.rotationDegrees, segment.fillFrame,
    )

    fun pose(filmUs: Long) = stage.pose(filmUs)

    companion object {
        /** One run goes no further than this; the user carries on from where it stopped. */
        const val LONGEST_US = 20_000_000L

        /** What can be followed from [filmUs], or null if no video is on the film there. */
        fun at(plan: RenderPlan, film: FrameSize, filmUs: Long, longestUs: Long = LONGEST_US): FollowTarget? {
            val segment = plan.video.lastOrNull { it.startUs <= filmUs } ?: return null
            if (filmUs >= segment.startUs + segment.durationUs) return null
            if (segment.media.kind != MediaKind.VIDEO) return null
            val from = segment.inUs + (filmUs - segment.startUs)
            return FollowTarget(segment, StageTimeline(plan.video), film, from, minOf(segment.outUs, from + longestUs))
        }
    }
}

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
    ) : FollowOutcome
}

/** Follows the player the user points at, from the video's frames to places on the film. */
object PlayerFollowing {
    /** Faster footage is not all looked at: a player moves very little in between. */
    const val STEP_US = 65_000L

    /** Until the frames show their own spacing. */
    private const val USUAL_US = 66_667L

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
    ): FollowOutcome {
        var follower: Follower? = null
        var mapping: FrameMapping? = null
        var anything = false
        var stopped = false
        var firstUs = 0L
        var lastUs = 0L
        var count = 0
        val span = (target.toUs - target.fromUs).coerceAtLeast(1)
        frames.read(target.fromUs, target.toUs, STEP_US) { timeUs, picture ->
            val following = follower
            if (following == null) {
                anything = true
                val map = target.place(picture.width, picture.height)
                mapping = map
                val at = map.toSource(tap, target.pose(target.filmUs(target.fromUs)))
                val chosen = Follower.find(detector, picture, at.x, at.y) ?: return@read false
                follower = Follower.start(detector, timeUs, picture, chosen)
                firstUs = timeUs
                lastUs = timeUs
                count = 1
                !stopRequested()
            } else {
                val goOn = following.next(timeUs, picture)
                if (goOn) {
                    lastUs = timeUs
                    count++
                    onProgress(((timeUs - target.fromUs).toFloat() / span).coerceIn(0f, 1f))
                }
                if (goOn && stopRequested()) {
                    stopped = true
                    false
                } else {
                    goOn
                }
            }
        }
        if (!anything) return FollowOutcome.Unreadable
        val following = follower ?: return FollowOutcome.NobodyThere
        val map = checkNotNull(mapping)
        val result = following.finish(if (stopped || stopRequested()) TrackEnd.STOPPED else TrackEnd.REACHED)
        val tapUs = target.filmUs(target.fromUs)
        val points = TrackSmoothing.smooth(result.samples).map { sample ->
            // The frame on screen when he was pointed at may be stamped a moment earlier.
            val filmUs = maxOf(target.filmUs(sample.timeUs), tapUs)
            val pose = target.pose(filmUs)
            FilmPoint(
                filmUs,
                map.toFilm(Place(sample.cx, sample.headY), pose),
                map.toFilm(Place(sample.cx, sample.feetY), pose),
            )
        }
        val doubts = result.doubts().map { target.filmUs(it.first)..target.filmUs(it.last) }
        val step = if (count > 1) (lastUs - firstUs) / (count - 1) else USUAL_US
        return FollowOutcome.Followed(points, result.end, doubts, step)
    }
}
