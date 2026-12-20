package com.montajpro.core.motion

import com.montajpro.core.model.EdgeMotion
import com.montajpro.core.model.LoopMotion
import com.montajpro.core.model.MotionSpec
import com.montajpro.core.model.US_PER_SECOND
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

/** Where something is drawn at one instant, relative to where it rests. */
data class Pose(
    /** Fraction of the frame width, positive to the right. */
    val dx: Float = 0f,
    /** Fraction of the frame height, positive downwards. */
    val dy: Float = 0f,
    val scale: Float = 1f,
    /** Clockwise. */
    val rotationDegrees: Float = 0f,
    val alpha: Float = 1f,
    /** How much of a caption has been wiped in, 0..1. */
    val wipe: Float = 1f,
    /** How much of a caption's words have appeared, 0..1. */
    val words: Float = 1f,
    /** How much of a caption's letters have been typed, 0..1. */
    val letters: Float = 1f,
    /** How the words or letters that are appearing come in. */
    val reveal: Reveal = Reveal.HARD,
) {
    val isRest: Boolean
        get() = this == REST

    companion object {
        val REST = Pose()
    }
}

/** How the next word or letter of a caption comes in: at once, fading, or rising as it fades. */
enum class Reveal { HARD, FADE, RISE }

/** What is being moved: a whole picture travels the full frame, a caption only part of it. */
enum class MotionTarget(val travel: Float, val slideFades: Boolean) {
    PICTURE(1f, false),
    CAPTION(0.35f, true),
}

/** The animations as pure functions of time, shared by preview, export and tests. */
object MotionMath {

    /** @param localUs time since the clip or caption began. */
    fun pose(spec: MotionSpec, localUs: Long, durationUs: Long, target: MotionTarget): Pose {
        if (spec.isStill || durationUs <= 0) return Pose.REST
        val local = localUs.coerceIn(0, durationUs)
        var pose = loop(spec, local, durationUs)
        if (spec.enter != EdgeMotion.NONE) {
            val length = spec.enterUs.coerceIn(1, durationUs)
            if (local < length) pose = edge(pose, spec.enter, local.toFloat() / length, false, target)
        }
        if (spec.exit != EdgeMotion.NONE) {
            val length = spec.exitUs.coerceIn(1, durationUs)
            val left = durationUs - local
            if (left < length) pose = edge(pose, spec.exit, left.toFloat() / length, true, target)
        }
        return pose
    }

    /**
     * @param presence 0 when completely gone, 1 when at rest.
     * @param leaving true for the exit, which mirrors the direction of travel.
     */
    private fun edge(base: Pose, motion: EdgeMotion, presence: Float, leaving: Boolean, target: MotionTarget): Pose {
        val raw = presence.coerceIn(0f, 1f)
        val eased = easeOut(raw)
        val away = 1f - eased
        // Entering and leaving travel in the same direction, so they sit on opposite sides.
        val side = if (leaving) -1f else 1f
        val slide = away * target.travel * side
        val slideAlpha = if (target.slideFades) eased else 1f
        return when (motion) {
            EdgeMotion.NONE -> base
            EdgeMotion.FADE -> base.copy(alpha = base.alpha * raw)
            EdgeMotion.ZOOM_IN -> base.copy(
                scale = base.scale * if (leaving) 1f + 0.5f * away else 1f - 0.5f * away,
                alpha = base.alpha * eased,
            )

            EdgeMotion.ZOOM_OUT -> base.copy(
                scale = base.scale * if (leaving) 1f - 0.5f * away else 1f + 0.5f * away,
                alpha = base.alpha * eased,
            )

            EdgeMotion.SLIDE_LEFT -> base.copy(dx = base.dx + slide, alpha = base.alpha * slideAlpha)
            EdgeMotion.SLIDE_RIGHT -> base.copy(dx = base.dx - slide, alpha = base.alpha * slideAlpha)
            EdgeMotion.SLIDE_UP -> base.copy(dy = base.dy + slide, alpha = base.alpha * slideAlpha)
            EdgeMotion.SLIDE_DOWN -> base.copy(dy = base.dy - slide, alpha = base.alpha * slideAlpha)
            EdgeMotion.SPIN -> base.copy(
                rotationDegrees = base.rotationDegrees - 180f * away * side,
                scale = base.scale * (0.2f + 0.8f * eased),
                alpha = base.alpha * eased,
            )

            EdgeMotion.POP -> base.copy(
                scale = base.scale * easeOutBack(raw).coerceAtLeast(0.01f),
                alpha = base.alpha * (raw * 3f).coerceAtMost(1f),
            )

            EdgeMotion.BOUNCE -> base.copy(
                dy = base.dy - 0.3f * (1f - bounce(raw)),
                alpha = base.alpha * (raw * 3f).coerceAtMost(1f),
            )

            EdgeMotion.WIPE -> base.copy(wipe = base.wipe * raw)
            EdgeMotion.WORDS -> base.copy(words = base.words * raw)
            EdgeMotion.TYPEWRITER -> base.copy(letters = base.letters * raw)
            EdgeMotion.WORDS_FADE -> base.copy(words = base.words * raw, reveal = Reveal.FADE)
            EdgeMotion.WORDS_RISE -> base.copy(words = base.words * raw, reveal = Reveal.RISE)
            EdgeMotion.LETTERS_FADE -> base.copy(letters = base.letters * raw, reveal = Reveal.FADE)
        }
    }

    private fun loop(spec: MotionSpec, localUs: Long, durationUs: Long): Pose {
        val strength = spec.loopPercent.coerceIn(0, 100) / 100f
        val progress = localUs.toFloat() / durationUs
        val seconds = localUs.toDouble() / US_PER_SECOND
        fun wave(hertz: Double): Float = sin(2 * PI * hertz * seconds).toFloat()
        return when (spec.loop) {
            LoopMotion.NONE -> Pose.REST
            LoopMotion.KEN_BURNS_IN -> Pose(scale = 1f + 0.4f * strength * progress)
            LoopMotion.KEN_BURNS_OUT -> Pose(scale = 1f + 0.4f * strength * (1f - progress))
            // Enlarged by as much as it travels on each side, so no edge ever shows.
            LoopMotion.PAN_LEFT -> Pose(scale = 1f + 0.3f * strength, dx = 0.15f * strength * (1f - 2f * progress))
            LoopMotion.PAN_RIGHT -> Pose(scale = 1f + 0.3f * strength, dx = -0.15f * strength * (1f - 2f * progress))
            LoopMotion.PULSE -> Pose(scale = 1f + 0.18f * strength * abs(wave(0.75)))
            LoopMotion.SWING -> Pose(rotationDegrees = 12f * strength * wave(0.8), scale = 1f + 0.12f * strength)
            LoopMotion.SHAKE -> Pose(
                dx = 0.025f * strength * wave(9.0),
                dy = 0.018f * strength * wave(11.5),
                scale = 1f + 0.06f * strength,
            )

            LoopMotion.FLOAT -> Pose(dy = 0.04f * strength * wave(0.5), scale = 1f + 0.08f * strength)
            LoopMotion.BLINK -> Pose(alpha = if ((seconds * 2) % 1.0 < 0.5) 1f else 1f - strength)
            LoopMotion.SPIN -> Pose(rotationDegrees = ((seconds * 180.0 * strength) % 360.0).toFloat())
        }
    }

    fun easeOut(x: Float): Float = 1f - (1f - x).pow(3)

    private fun easeOutBack(x: Float): Float {
        val c1 = 1.70158f
        val c3 = c1 + 1f
        return 1f + c3 * (x - 1f).pow(3) + c1 * (x - 1f).pow(2)
    }

    private fun bounce(x: Float): Float {
        val n = 7.5625f
        val d = 2.75f
        return when {
            x < 1f / d -> n * x * x
            x < 2f / d -> (x - 1.5f / d).let { n * it * it + 0.75f }
            x < 2.5f / d -> (x - 2.25f / d).let { n * it * it + 0.9375f }
            else -> (x - 2.625f / d).let { n * it * it + 0.984375f }
        }
    }
}
