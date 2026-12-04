package com.montajpro.core.render

import com.montajpro.core.effects.ColorGrade
import com.montajpro.core.effects.ColorUniforms
import com.montajpro.core.model.TransitionKind
import com.montajpro.core.model.US_PER_SECOND
import com.montajpro.core.model.VisualEffect
import com.montajpro.core.motion.MotionMath
import com.montajpro.core.motion.MotionTarget
import com.montajpro.core.motion.Pose

/**
 * One side of a change of clips. [progress] runs from 0 (untouched) to 1 (at the cut); [side] is 1
 * on the outgoing clip and -1 on the incoming one.
 */
data class TransitionMoment(val kind: TransitionKind, val progress: Float, val side: Int)

/**
 * Answers, for any moment of the finished film, what has to be done to the picture. The preview and
 * the exporter ask the same questions, so they draw the same thing.
 */
class StageTimeline(private val segments: List<VideoSegment>) {

    /** The effects found anywhere in the film, in the order they are applied. */
    val usedEffects: List<VisualEffect> = segments.flatMap { it.effects }.map { it.type }.distinct().sorted()

    val hasColor: Boolean = segments.any { !it.color.isNeutral }
    val hasMotion: Boolean = segments.any { !it.motion.isStill }
    val hasTransitions: Boolean = segments.drop(1).any { it.transition.kind != TransitionKind.NONE }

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

    /** 0..1; 0 where the clip on screen does not use the effect. */
    fun intensity(effect: VisualEffect, timeUs: Long): Float {
        val applied = segments[indexAt(timeUs)].effects.firstOrNull { it.type == effect } ?: return 0f
        return applied.intensity.coerceIn(0, 100) / 100f
    }

    fun color(timeUs: Long): ColorUniforms = colors[indexAt(timeUs)]

    fun pose(timeUs: Long): Pose {
        val segment = segments[indexAt(timeUs)]
        return MotionMath.pose(segment.motion, timeUs - segment.startUs, segment.durationUs, MotionTarget.PICTURE)
    }

    fun transition(timeUs: Long): TransitionMoment? {
        val index = indexAt(timeUs)
        val current = segments[index]
        val next = segments.getOrNull(index + 1)
        if (next != null && next.transition.kind != TransitionKind.NONE) {
            val half = half(current, next)
            val into = timeUs - (next.startUs - half)
            if (half > 0 && into >= 0) {
                return TransitionMoment(next.transition.kind, (into.toFloat() / half).coerceAtMost(1f), 1)
            }
        }
        if (index > 0 && current.transition.kind != TransitionKind.NONE) {
            val half = half(segments[index - 1], current)
            val since = timeUs - current.startUs
            if (half > 0 && since < half) {
                return TransitionMoment(current.transition.kind, 1f - since.coerceAtLeast(0).toFloat() / half, -1)
            }
        }
        return null
    }

    /** Never more than half of either clip, so that two changes cannot collide. */
    private fun half(before: VideoSegment, after: VideoSegment): Long =
        minOf(after.transition.durationUs / 2, before.durationUs / 2, after.durationUs / 2)
}
