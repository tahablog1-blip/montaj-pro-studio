package com.montajpro.core.render

import com.montajpro.core.effects.ColorGrade
import com.montajpro.core.effects.ColorUniforms
import com.montajpro.core.model.EffectValue
import com.montajpro.core.model.KeyMode
import com.montajpro.core.model.Matte
import com.montajpro.core.model.TransformValue
import com.montajpro.core.model.TransitionKind
import com.montajpro.core.model.US_PER_SECOND
import com.montajpro.core.model.VisualEffect
import com.montajpro.core.motion.Keyframes
import com.montajpro.core.motion.MotionMath
import com.montajpro.core.motion.MotionTarget
import com.montajpro.core.motion.Pose
import com.montajpro.core.motion.valueAt

/**
 * One side of a change of clips. [progress] runs from 0 (untouched) to 1 (at the cut); [side] is 1
 * on the outgoing clip and -1 on the incoming one.
 */
data class TransitionMoment(val kind: TransitionKind, val progress: Float, val side: Int)

/**
 * A mixing change under way: [progress] runs from 0 (only the old picture) to 1 (only the new one)
 * and [from] is the place of the clip whose last picture is the old one.
 */
data class MixMoment(val kind: TransitionKind, val progress: Float, val from: Int)

/** One effect as it has to be drawn at one instant; every value is ready for its shader. */
data class EffectState(
    val type: VisualEffect,
    /** 0..1. */
    val strength: Float,
    /** 0..1. */
    val opacity: Float,
    /** 1 is the effect's own size. */
    val scale: Float,
    val colorArgb: Long,
    /** Degrees clockwise from the right. */
    val angleDegrees: Float,
    /** Time of the animation, already multiplied by the speed. */
    val seconds: Float,
)

/**
 * Answers, for any moment of the finished film, what has to be done to the picture. The preview and
 * the exporter ask the same questions, so they draw the same thing.
 */
class StageTimeline(private val segments: List<VideoSegment>) {

    /** The longest stack of effects on one clip: the number of passes the pipeline needs. */
    val effectSlots: Int = segments.maxOfOrNull { it.effects.size } ?: 0

    /** The effects that will ever be drawn in this place of a stack. */
    fun effectsInSlot(slot: Int): Set<VisualEffect> =
        segments.mapNotNullTo(LinkedHashSet()) { it.effects.getOrNull(slot)?.type }

    val hasMatte: Boolean = segments.any { it.matte.usesShader }

    /** The matte of the clip on screen, or null when it removes nothing with the shader. */
    fun matte(timeUs: Long): Matte? {
        val segment = segments.getOrNull(indexAt(timeUs)) ?: return null
        val matte = segment.matte.takeIf { it.usesShader } ?: return null
        return MaskPaths.moved(matte, segment.maskPath, timeUs - segment.startUs)
    }

    val hasPerson: Boolean = segments.any { it.matte.key == KeyMode.PERSON }

    /** The matte of the clip on screen when it cuts the person out, and that clip's place. */
    fun person(timeUs: Long): Pair<Int, Matte>? {
        val index = indexAt(timeUs)
        val matte = segments.getOrNull(index)?.matte ?: return null
        return if (matte.key == KeyMode.PERSON) index to matte else null
    }

    val hasColor: Boolean = segments.any { !it.color.isNeutral }
    val hasMotion: Boolean = segments.any {
        !it.motion.isStill || it.transform.isNotEmpty() || it.transformKeys.isNotEmpty()
    }
    /** The changes between clips that the film uses; the first clip has nothing to change from. */
    val transitionKinds: Set<TransitionKind> =
        segments.drop(1).mapTo(LinkedHashSet()) { it.transition.kind } - TransitionKind.NONE
    val hasTransitions: Boolean = transitionKinds.isNotEmpty()
    /** Changes that darken, move or distort one clip at a time. */
    val dipKinds: Set<TransitionKind> = transitionKinds.filterNotTo(LinkedHashSet()) { it.mixes }
    /** Changes that show both clips at once. */
    val mixKinds: Set<TransitionKind> = transitionKinds.filterTo(LinkedHashSet()) { it.mixes }

    private val colors: List<ColorUniforms> = segments.map { ColorGrade.uniforms(it.color) }

    private fun indexAt(timeUs: Long): Int {
        var low = 0
        var high = segments.lastIndex
        while (low < high) {
            val middle = (low + high + 1) / 2
            if (segments[middle].startUs <= timeUs) low = middle else high = middle - 1
        }
        return low
    }

    /** Seconds since the clip on screen began; drives the animated effects. */
    fun localSeconds(timeUs: Long): Float {
        val segment = segments[indexAt(timeUs)]
        return (timeUs - segment.startUs).coerceAtLeast(0).toFloat() / US_PER_SECOND
    }

    /** What to draw in this place of the stack, or null to leave the picture as it is. */
    fun effect(slot: Int, timeUs: Long): EffectState? {
        val segment = segments[indexAt(timeUs)]
        val applied = segment.effects.getOrNull(slot) ?: return null
        val sourceUs = segment.sourceAt((timeUs - segment.startUs).coerceAtLeast(0))
        if (sourceUs < applied.fromUs || sourceUs >= applied.toUs) return null
        val opacity = applied.valueAt(EffectValue.OPACITY, sourceUs) / 100f
        if (opacity <= 0f) return null
        // The animation starts when the effect appears on this clip.
        val sinceUs = sourceUs - maxOf(applied.fromUs, segment.inUs)
        return EffectState(
            type = applied.type,
            strength = applied.valueAt(EffectValue.STRENGTH, sourceUs) / 100f,
            opacity = opacity,
            scale = applied.valueAt(EffectValue.SCALE, sourceUs) / 100f,
            colorArgb = applied.colorArgb,
            angleDegrees = applied.valueAt(EffectValue.ANGLE, sourceUs),
            seconds = sinceUs.toFloat() / US_PER_SECOND * applied.speedPercent / 100f,
        )
    }

    fun color(timeUs: Long): ColorUniforms = colors[indexAt(timeUs)]

    /** The ready-made movement of the clip on screen, on top of where the user put it. */
    fun pose(timeUs: Long): Pose {
        val segment = segments[indexAt(timeUs)]
        val localUs = timeUs - segment.startUs
        val moving = MotionMath.pose(segment.motion, localUs, segment.durationUs, MotionTarget.PICTURE)
        if (segment.transform.isEmpty() && segment.transformKeys.isEmpty()) return moving
        val sourceUs = segment.sourceAt(localUs.coerceIn(0, segment.durationUs))
        fun value(which: TransformValue): Float {
            val keyed = segment.transformKeys[which]
            return if (keyed.isNullOrEmpty()) {
                (segment.transform[which] ?: which.rest).toFloat()
            } else {
                Keyframes.valueAt(keyed, sourceUs)
            }
        }
        return moving.copy(
            dx = moving.dx + value(TransformValue.X) / 100f,
            dy = moving.dy + value(TransformValue.Y) / 100f,
            scale = moving.scale * value(TransformValue.SCALE) / 100f,
            rotationDegrees = moving.rotationDegrees + value(TransformValue.ROTATION),
            alpha = moving.alpha * (value(TransformValue.OPACITY) / 100f).coerceIn(0f, 1f),
        )
    }

    fun transition(timeUs: Long): TransitionMoment? {
        val index = indexAt(timeUs)
        val current = segments[index]
        val next = segments.getOrNull(index + 1)
        if (next != null && dips(next)) {
            val half = half(current, next)
            val into = timeUs - (next.startUs - half)
            if (half > 0 && into >= 0) {
                return TransitionMoment(next.transition.kind, (into.toFloat() / half).coerceAtMost(1f), 1)
            }
        }
        if (index > 0 && dips(current)) {
            val half = half(segments[index - 1], current)
            val since = timeUs - current.startUs
            if (half > 0 && since < half) {
                return TransitionMoment(current.transition.kind, 1f - since.coerceAtLeast(0).toFloat() / half, -1)
            }
        }
        return null
    }

    private fun dips(segment: VideoSegment): Boolean =
        segment.transition.kind != TransitionKind.NONE && !segment.transition.kind.mixes

    /** The mixing change on screen, on the first part of the incoming clip. */
    fun mix(timeUs: Long): MixMoment? {
        val index = indexAt(timeUs + SLACK_US)
        val current = segments[index]
        if (index == 0 || !current.transition.kind.mixes) return null
        val length = mixLength(current)
        val since = (timeUs - current.startUs).coerceAtLeast(0)
        if (since >= length) return null
        return MixMoment(current.transition.kind, since.toFloat() / length, index - 1)
    }

    /**
     * The place of the clip on screen when its picture will be needed by the change into the next
     * one: during its last moments. The last frame seen in them is the one held.
     */
    fun held(timeUs: Long): Int? {
        val index = indexAt(timeUs + SLACK_US)
        val next = segments.getOrNull(index + 1) ?: return null
        return index.takeIf { next.transition.kind.mixes && timeUs >= next.startUs - HOLD_US }
    }

    /** The whole of the chosen length, unless the incoming clip is too short for it. */
    private fun mixLength(segment: VideoSegment): Long =
        minOf(segment.transition.durationUs, segment.durationUs / 2)

    /** Never more than half of either clip, so that two changes cannot collide. */
    private fun half(before: VideoSegment, after: VideoSegment): Long =
        minOf(after.transition.durationUs / 2, before.durationUs / 2, after.durationUs / 2)

    private companion object {
        /** Long enough to catch a frame of footage as slow as five a second. */
        const val HOLD_US = 250_000L

        /**
         * A frame this close before a cut belongs to the clip after it: lengths given to the player
         * in milliseconds may put its first frame a little early, and it must not be held as the
         * last picture of the clip before.
         */
        const val SLACK_US = 2_000L
    }
}
