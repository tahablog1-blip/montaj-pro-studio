package com.montajpro.core.tracking

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Follows the ball through the frames after the one it was pointed at in. The detector looks for it
 * around where it should be, the camera's own movement taken out; when it is hidden for a moment
 * (under a foot, in the air against the crowd) its way is carried on for a short while.
 */
class BallFollower private constructor(
    private val detector: PlayerDetector,
    first: TrackSample,
    private var box: TrackBox,
    private var thumb: Thumb,
    val backward: Boolean,
    private val frameWidth: Int,
    private val frameHeight: Int,
) {
    private val samples = arrayListOf(first)
    private var lastUs = first.timeUs
    private var vx = 0f
    private var vy = 0f
    private var unseen = 0f
    private var cameraX = 0f
    private var cameraY = 0f
    private var motion = CameraMotion.USUAL_WHOLE

    var end: TrackEnd? = null
        private set

    val latest: TrackSample get() = samples.last()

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
        val ahead = box.movedBy(dx + vx * dt, dy + vy * dt)
        val short = min(picture.width, picture.height).toFloat()
        val side = max(short * LOOK, ahead.width * 14f) * (1f + min(unseen, 1f) * 1.5f)
        val region = Region.around(ahead.cx, ahead.cy, side, picture.width, picture.height)
        val gate = side * 0.5f
        val chosen = detector.balls(picture, region)
            .filter { it.score >= FAINT && it.box.width < short * 0.08f }
            .map { it to hypot(it.box.cx - ahead.cx, it.box.cy - ahead.cy) }
            .filter { it.second <= gate }
            .maxByOrNull { (d, far) -> d.score - far / gate * 0.5f }
            ?.first
        if (chosen != null) {
            if (dt > 0f) {
                val seenVx = (chosen.box.cx - (box.cx + dx)) / max(dt, unseen + dt)
                val seenVy = (chosen.box.cy - (box.cy + dy)) / max(dt, unseen + dt)
                val limit = short * MAX_SPEED
                vx = (vx * 0.4f + seenVx * 0.6f).coerceIn(-limit, limit)
                vy = (vy * 0.4f + seenVy * 0.6f).coerceIn(-limit, limit)
            }
            box = chosen.box
            unseen = 0f
            samples.add(sample(timeUs, box, Sight.SEEN, chosen.score.coerceIn(0f, 1f), chosen.score < DOUBTFUL))
        } else {
            unseen += dt
            if (unseen > PATIENCE) {
                end = if (atEdge(ahead)) TrackEnd.LEFT else TrackEnd.LOST
                return false
            }
            box = ahead
            vx *= 0.9f
            vy *= 0.9f
            samples.add(sample(timeUs, box, Sight.GUESSED, 0.2f, true))
        }
        return true
    }

    private fun atEdge(at: TrackBox): Boolean =
        at.cx < frameWidth * 0.04f || at.cx > frameWidth * 0.96f || at.cy < frameHeight * 0.04f || at.cy > frameHeight * 0.96f

    private fun sample(timeUs: Long, at: TrackBox, sight: Sight, confidence: Float, doubtful: Boolean) = TrackSample(
        timeUs, at.cx / frameWidth, at.cy / frameHeight, at.width / frameWidth, at.height / frameHeight,
        sight, confidence, cameraX, cameraY, doubtful,
    )

    /** What was followed, without the guesses made after the ball was last seen. */
    fun finish(reason: TrackEnd = TrackEnd.REACHED): TrackResult {
        val ended = end ?: reason
        end = ended
        val last = samples.indexOfLast { it.sight == Sight.SEEN }
        val kept = samples.subList(0, last + 1).toList()
        return TrackResult(if (backward) kept.reversed() else kept, ended)
    }

    companion object {
        /** How much of the frame's short side is looked at around the ball. */
        private const val LOOK = 0.28f
        private const val FAINT = 0.2f
        private const val DOUBTFUL = 0.35f

        /** Seconds the ball may stay hidden before following stops. */
        const val PATIENCE = 1.2f

        /** Short sides of the frame a second: a hard shot. */
        private const val MAX_SPEED = 3f

        /** The ball nearest to [x], [y] (parts of the frame), or null if none is seen there. */
        fun find(detector: PlayerDetector, picture: Picture, x: Float, y: Float): Detection? {
            val px = x * picture.width
            val py = y * picture.height
            val short = min(picture.width, picture.height).toFloat()
            for (part in floatArrayOf(0.2f, 0.4f)) {
                val region = Region.around(px, py, short * part, picture.width, picture.height)
                val near = detector.balls(picture, region)
                    .filter { it.score >= 0.25f && it.box.width < short * 0.08f }
                    .minByOrNull { hypot(it.box.cx - px, it.box.cy - py) - it.score * short * 0.05f }
                if (near != null) return near
            }
            return null
        }

        fun start(detector: PlayerDetector, timeUs: Long, picture: Picture, ball: Detection, backward: Boolean = false): BallFollower {
            val w = picture.width.toFloat()
            val h = picture.height.toFloat()
            val first = TrackSample(timeUs, ball.box.cx / w, ball.box.cy / h, ball.box.width / w, ball.box.height / h, Sight.SEEN, ball.score.coerceIn(0f, 1f))
            return BallFollower(detector, first, ball.box, Thumb.of(picture), backward, picture.width, picture.height)
        }
    }
}
