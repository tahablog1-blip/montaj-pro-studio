package com.montajpro.core.tracking

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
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
    private var tracker: PlayerTracker,
    first: TrackSample,
    private var thumb: Thumb,
    /** Frames come in going back in time. */
    val backward: Boolean,
    /** What his kit looks like, learnt slowly while he is seen clearly. */
    private var look: Appearance?,
    /** Whether to look for him again after losing sight of him, rather than stop. */
    private val searchAgain: Boolean,
    /** The kits on the pitch when he was chosen, so that he is never swapped for a rival. */
    private val kits: Kits?,
) {
    private val samples = arrayListOf(first)
    private var cameraX = 0f
    private var cameraY = 0f
    private var lastUs = first.timeUs

    /** Why following ended, or null while it goes on. */
    var end: TrackEnd? = null
        private set

    val latest: TrackSample get() = samples.last()

    /** How many times he was lost from sight and found again. */
    var refound = 0
        private set

    /** His pixels when last seen clearly, looked for when the detector misses him. */
    private var patch: PlayerPatch? = null

    /** How many frames were held by his pixels alone. */
    var matched = 0
        private set

    /** While he is being looked for again: where he was last, moved with the camera, and since when. */
    private var lostBox: TrackBox? = null

    /** How much frames of this shot usually differ, see [CameraMotion.isCut]. */
    private var motion = CameraMotion.USUAL_WHOLE
    private var lostSeconds = 0f
    private var doubtAfterRefind = 0f

    /** Takes the next frame. Returns false once there is nothing more to follow. */
    fun next(timeUs: Long, picture: Picture): Boolean {
        if (end != null) return false
        if (if (backward) timeUs >= lastUs else timeUs <= lastUs) return true
        val dt = abs(timeUs - lastUs) / 1_000_000f
        val now = Thumb.of(picture)
        val shift = CameraMotion.between(thumb, now)
        if (CameraMotion.isCut(thumb, now, shift, motion)) {
            end = TrackEnd.CUT
            return false
        }
        motion = motion * 0.9f + shift.whole * 0.1f
        thumb = now
        lastUs = timeUs
        cameraX += shift.dx
        cameraY += shift.dy
        val dx = shift.dx * picture.width
        val dy = shift.dy * picture.height
        lostBox?.let { return search(timeUs, picture, dt, it.movedBy(dx, dy)) }
        val region = tracker.region(dx, dy)
        val found = detector.detect(picture, region).map { it.copy(look = Appearance.of(picture, it.box)) }
        var step = tracker.step(dt, dx, dy, found, region)
        // Missed by the detector: look for his own pixels around where he was heading.
        if (step.sight == Sight.GUESSED) {
            val match = patch?.find(picture, step.box)
            if (match != null && match.score >= SAME_PIXELS && looksLikeHim(picture, match.box)) {
                tracker.nudge(match.box)
                step = step.copy(box = tracker.box, sight = Sight.SEEN, confidence = minOf(step.confidence, match.score * 0.7f))
                matched++
            }
        }
        if (step.sight == Sight.LOST) {
            if (!searchAgain) {
                end = if (atEdge()) TrackEnd.LEFT else TrackEnd.LOST
                return false
            }
            lostBox = step.box
            lostSeconds = 0f
            return true
        }
        if (step.sight == Sight.SEEN && step.confidence >= LEARN_LOOK && !step.doubtful) {
            val seen = Appearance.of(picture, step.box)
            val known = look
            look = if (known == null || seen == null) known ?: seen else known.towards(seen, 0.05f)
        }
        if (step.sight == Sight.SEEN && found.any { it.box == step.box } && step.confidence >= LEARN_LOOK && !step.doubtful) {
            PlayerPatch.of(picture, step.box)?.let { patch = it }
        }
        doubtAfterRefind = max(0f, doubtAfterRefind - dt)
        val doubtful = step.doubtful || doubtAfterRefind > 0f
        samples.add(sample(timeUs, step.box, step.sight, step.confidence, picture, cameraX, cameraY, doubtful))
        return true
    }

    /**
     * Looks for him again around where he was lost, a wider part of the frame the longer it takes:
     * only someone dressed like him, of about his size, is taken. Gives up after [SEARCH_SECONDS].
     */
    private fun search(timeUs: Long, picture: Picture, dt: Float, last: TrackBox): Boolean {
        lostSeconds += dt
        lostBox = last
        if (lostSeconds > SEARCH_SECONDS) {
            end = if (atEdge()) TrackEnd.LEFT else TrackEnd.LOST
            return false
        }
        val known = look
        val grow = 1f + lostSeconds / SEARCH_SECONDS * 2f
        val side = max(last.height * 5f, 0.35f * min(picture.width, picture.height)) * grow
        val region = Region.around(last.cx, last.cy, side, picture.width, picture.height)
        var best: Detection? = null
        var bestScore = 0f
        for (d in detector.detect(picture, region)) {
            if (d.score < PlayerTracker.SURE) continue
            val size = d.box.height / max(last.height, 1f)
            if (size < 0.6f || size > 1.7f) continue
            val seen = Appearance.of(picture, d.box)
            val alike = if (known == null || seen == null) 0.5f else known.similarity(seen)
            if (alike < SAME_KIT_AGAIN || kits?.fits(seen) == false) continue
            val far = hypot(d.box.cx - last.cx, d.box.cy - last.cy) / side
            val score = alike + d.score * 0.3f - far
            if (score > bestScore) {
                bestScore = score
                best = d.copy(look = seen)
            }
        }
        val found = best ?: return true
        tracker = PlayerTracker(found, picture.width, picture.height, kits)
        PlayerPatch.of(picture, found.box)?.let { patch = it }
        lostBox = null
        refound++
        doubtAfterRefind = DOUBT_AFTER_REFIND
        samples.add(sample(timeUs, found.box, Sight.SEEN, found.score.coerceIn(0f, 1f), picture, cameraX, cameraY, true))
        return true
    }

    /**
     * Whether his pixels, found without the detector, really show him: a person standing on the
     * grass there, not grass or a line, and not someone in another kit.
     */
    private fun looksLikeHim(picture: Picture, box: TrackBox): Boolean {
        val look = Appearance.of(picture, box) ?: return false
        val known = this.look
        if (known != null && known.similarity(look) < PlayerTracker.DIFFERENT_CLOTHES) return false
        return kits?.fits(look) != false && Pitch.grassIn(picture, box) < MOSTLY_GRASS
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
        val kept = samples.subList(0, last + 1).toList()
        return TrackResult(if (backward) kept.reversed() else kept, ended)
    }

    companion object {
        private const val EDGE = 0.03f
        private const val WORTH_KEEPING = 0.4f

        /** How long he is looked for after being lost before giving up. */
        const val SEARCH_SECONDS = 2.5f
        private const val SAME_KIT_AGAIN = 0.62f
        private const val DOUBT_AFTER_REFIND = 0.6f
        private const val LEARN_LOOK = 0.6f

        /** How alike his pixels must be to hold him where the detector missed him. */
        const val SAME_PIXELS = 0.6f

        /** A box this much grass holds nobody. */
        private const val MOSTLY_GRASS = 0.8f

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

        fun start(
            detector: PlayerDetector,
            timeUs: Long,
            picture: Picture,
            chosen: Detection,
            backward: Boolean = false,
            searchAgain: Boolean = true,
            /** The players of this frame, if already looked for; otherwise they are looked for here. */
            everyone: List<Detection>? = null,
        ): Follower {
            val chosenLook = chosen.look ?: Appearance.of(picture, chosen.box)
            val kits = Kits.of(everyone ?: PlayerScan.scan(detector, picture), chosen.copy(look = chosenLook))
            val tracker = PlayerTracker(chosen.copy(look = chosenLook), picture.width, picture.height, kits)
            val first = sample(timeUs, chosen.box, Sight.SEEN, chosen.score.coerceIn(0f, 1f), picture, 0f, 0f)
            return Follower(detector, tracker, first, Thumb.of(picture), backward, chosenLook, searchAgain, kits).also {
                it.patch = PlayerPatch.of(picture, chosen.box)
            }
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
