package com.montajpro.core.tracking

import kotlin.math.min

/**
 * Where the followed player was at one moment of the source video. Places and sizes are parts of the
 * frame. [cameraX], [cameraY] add up how far the camera has moved the picture since the start.
 */
data class TrackSample(
    val timeUs: Long,
    val cx: Float,
    val cy: Float,
    val width: Float,
    val height: Float,
    val sight: Sight,
    val confidence: Float,
    val cameraX: Float = 0f,
    val cameraY: Float = 0f,
    /** Worth a second look, see [TrackStep.doubtful]. */
    val doubtful: Boolean = false,
) {
    val feetY: Float get() = cy + height / 2
    val headY: Float get() = cy - height / 2
}

enum class TrackEnd {
    /** The part of the video asked for was followed to its end. */
    REACHED,

    /** The player could not be found any more. */
    LOST,

    /** The player left the picture. */
    LEFT,

    /** The film cut to another shot. */
    CUT,

    /** The user stopped it. */
    STOPPED,
}

/** Finding a player in a frame and following him through the ones after it. */
class Follower private constructor(
    private val detector: PlayerDetector,
    private val tracker: PlayerTracker,
    first: TrackSample,
    private var thumb: Thumb,
) {
    private val samples = arrayListOf(first)
    private var cameraX = 0f
    private var cameraY = 0f
    private var lastUs = first.timeUs

    /** Why following ended, or null while it goes on. */
    var end: TrackEnd? = null
        private set

    val latest: TrackSample get() = samples.last()

    /** Takes the next frame. Returns false once there is nothing more to follow. */
    fun next(timeUs: Long, picture: Picture): Boolean {
        if (end != null) return false
        if (timeUs <= lastUs) return true
        val dt = (timeUs - lastUs) / 1_000_000f
        val now = Thumb.of(picture)
        val shift = CameraMotion.between(thumb, now)
        if (CameraMotion.isCut(thumb, now, shift)) {
            end = TrackEnd.CUT
            return false
        }
        thumb = now
        lastUs = timeUs
        cameraX += shift.dx
        cameraY += shift.dy
        val dx = shift.dx * picture.width
        val dy = shift.dy * picture.height
        val region = tracker.region(dx, dy)
        val found = detector.detect(picture, region).map { it.copy(look = Appearance.of(picture, it.box)) }
        val step = tracker.step(dt, dx, dy, found, region)
        if (step.sight == Sight.LOST) {
            end = if (atEdge()) TrackEnd.LEFT else TrackEnd.LOST
            return false
        }
        samples.add(sample(timeUs, step.box, step.sight, step.confidence, picture, cameraX, cameraY, step.doubtful))
        return true
    }

    /** Whether he was last seen touching the side of the picture. */
    private fun atEdge(): Boolean {
        val last = samples.last { it.sight == Sight.SEEN }
        return last.cx - last.width / 2 < EDGE || last.cx + last.width / 2 > 1f - EDGE ||
            last.headY < EDGE || last.feetY > 1f - EDGE
    }

    /** Closes the run and returns what was seen, without the guesses made after the last sighting. */
    fun finish(reason: TrackEnd = TrackEnd.REACHED): TrackResult {
        val ended = end ?: reason
        end = ended
        var last = samples.indexOfLast { it.sight == Sight.SEEN }
        if (ended == TrackEnd.LOST) {
            // The last moments before losing him are where he is most likely to be wrong.
            val sure = samples.indexOfLast { it.sight == Sight.SEEN && it.confidence >= WORTH_KEEPING }
            if (sure >= 0) last = sure
        }
        return TrackResult(samples.subList(0, last + 1).toList(), ended)
    }

    companion object {
        private const val EDGE = 0.03f
        private const val WORTH_KEEPING = 0.4f

        /** Too faint a box is not offered as the player a finger meant. */
        private const val TAPPABLE = 0.3f

        private fun sure(found: List<Detection>) = found.filter { it.score >= TAPPABLE }

        /** How much of the frame's height is looked at around the finger, the wider first. */
        private val LOOK_AROUND = floatArrayOf(0.45f, 0.22f)

        /**
         * The player at [x], [y] (parts of the frame), looked for closely around that point, or null
         * if the detector sees nobody there.
         */
        fun find(detector: PlayerDetector, picture: Picture, x: Float, y: Float): Detection? {
            val px = x * picture.width
            val py = y * picture.height
            for (part in LOOK_AROUND) {
                val region = Region.around(px, py, part * picture.height, picture.width, picture.height)
                val chosen = playerAt(sure(detector.detect(picture, region)), px, py)
                if (chosen != null) return chosen.copy(look = Appearance.of(picture, chosen.box))
            }
            // A player filling much of the picture is larger than the close looks.
            val whole = Region.whole(picture)
            val side = min(picture.width, picture.height).toFloat()
            val chosen = playerAt(sure(detector.detect(picture, whole)).filter { it.box.height > side * 0.18f }, px, py)
            return chosen?.copy(look = Appearance.of(picture, chosen.box))
        }

        fun start(detector: PlayerDetector, timeUs: Long, picture: Picture, chosen: Detection): Follower {
            val tracker = PlayerTracker(chosen, picture.width, picture.height)
            val first = sample(timeUs, chosen.box, Sight.SEEN, chosen.score.coerceIn(0f, 1f), picture, 0f, 0f)
            return Follower(detector, tracker, first, Thumb.of(picture))
        }

        private fun sample(
            timeUs: Long,
            box: TrackBox,
            sight: Sight,
            confidence: Float,
            picture: Picture,
            cameraX: Float,
            cameraY: Float,
            doubtful: Boolean = false,
        ) = TrackSample(
            timeUs,
            box.cx / picture.width,
            box.cy / picture.height,
            box.width / picture.width,
            box.height / picture.height,
            sight,
            confidence,
            cameraX,
            cameraY,
            doubtful,
        )
    }
}

data class TrackResult(val samples: List<TrackSample>, val end: TrackEnd) {
    /** Stretches of the video, in microseconds, that the user should look at before trusting them. */
    fun doubts(joinUs: Long = 500_000L): List<LongRange> {
        val ranges = ArrayList<LongRange>()
        for (sample in samples) {
            if (!sample.doubtful) continue
            val last = ranges.lastOrNull()
            if (last != null && sample.timeUs - last.last <= joinUs) {
                ranges[ranges.lastIndex] = last.first..sample.timeUs
            } else {
                ranges.add(sample.timeUs..sample.timeUs)
            }
        }
        return ranges
    }
}
