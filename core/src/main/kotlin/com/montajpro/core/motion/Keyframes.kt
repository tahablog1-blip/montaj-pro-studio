package com.montajpro.core.motion

import com.montajpro.core.model.Clip
import com.montajpro.core.model.ClipEffect
import com.montajpro.core.model.Easing
import com.montajpro.core.model.EffectValue
import com.montajpro.core.model.Keyframe
import com.montajpro.core.model.TransformValue
import com.montajpro.core.model.US_PER_MS
import com.montajpro.core.tactics.TacticEditing
import kotlin.math.abs
import kotlin.math.roundToInt

/** Reading and editing lists of keyframes. Every list is kept sorted by time. */
object Keyframes {
    /** Keyframes closer than this are the same moment: a little more than one frame at 30 fps. */
    const val SNAP_US = 40_000L

    /** The value at [timeUs]; the first and last keyframes hold before and after them. */
    fun valueAt(keys: List<Keyframe>, timeUs: Long): Float {
        require(keys.isNotEmpty())
        val next = keys.indexOfFirst { it.timeUs > timeUs }
        if (next == 0) return keys.first().value.toFloat()
        if (next < 0) return keys.last().value.toFloat()
        val from = keys[next - 1]
        val to = keys[next]
        val along = (timeUs - from.timeUs).toFloat() / (to.timeUs - from.timeUs)
        return from.value + (to.value - from.value) * ease(from.easing, along)
    }

    fun ease(easing: Easing, x: Float): Float = when (easing) {
        Easing.LINEAR -> x
        Easing.EASE_IN -> x * x * x
        Easing.EASE_OUT -> MotionMath.easeOut(x)
        Easing.EASE_IN_OUT -> x * x * (3f - 2f * x)
        Easing.HOLD -> 0f
    }

    /** The keyframe at this moment, if there is one. */
    fun at(keys: List<Keyframe>, timeUs: Long): Keyframe? =
        keys.filter { abs(it.timeUs - timeUs) <= SNAP_US }.minByOrNull { abs(it.timeUs - timeUs) }

    /** Changes the keyframe at this moment, or adds one. */
    fun set(keys: List<Keyframe>, timeUs: Long, value: Int): List<Keyframe> {
        val existing = at(keys, timeUs)
        val changed = existing?.copy(value = value) ?: Keyframe(timeUs, value)
        return (keys.filter { it !== existing } + changed).sortedBy { it.timeUs }
    }

    fun shift(keys: List<Keyframe>, byUs: Long): List<Keyframe> =
        if (byUs == 0L) keys else keys.map { it.copy(timeUs = it.timeUs + byUs) }
}

/**
 * The moment of the clip's source that is on screen at [filmUs]. The very end of a clip already
 * shows the next one, so the answer stays just inside.
 */
fun Clip.sourceTime(filmUs: Long): Long =
    sourceInUs + (filmUs - startUs).coerceIn(0, (durationUs - US_PER_MS).coerceAtLeast(0))

/** The value of an effect's setting at a moment of the source. */
fun ClipEffect.valueAt(value: EffectValue, sourceUs: Long): Float {
    val keyed = keys[value]
    return if (keyed.isNullOrEmpty()) fixed(value).toFloat() else Keyframes.valueAt(keyed, sourceUs)
}

/**
 * What moving a slider does: a value without keyframes changes as a whole, one with keyframes gets
 * (or changes) the keyframe at the playhead.
 */
fun ClipEffect.change(value: EffectValue, to: Int, sourceUs: Long): ClipEffect {
    val keyed = keys[value]
    if (keyed.isNullOrEmpty()) return withFixed(value, to)
    return copy(keys = keys + (value to Keyframes.set(keyed, sourceUs, to.coerceIn(value.range))))
}

/** Adds a keyframe at the playhead, or removes the one that is there. */
fun ClipEffect.toggleKey(value: EffectValue, sourceUs: Long): ClipEffect {
    val keyed = keys[value].orEmpty()
    val here = Keyframes.at(keyed, sourceUs)
    if (here == null) {
        val now = valueAt(value, sourceUs).roundToInt()
        return copy(keys = keys + (value to Keyframes.set(keyed, sourceUs, now)))
    }
    val left = keyed.filter { it !== here }
    // Removing the last keyframe leaves the value where that keyframe had it.
    return if (left.isEmpty()) withFixed(value, here.value).copy(keys = keys - value)
    else copy(keys = keys + (value to left))
}

fun ClipEffect.ease(value: EffectValue, sourceUs: Long, easing: Easing): ClipEffect {
    val keyed = keys[value] ?: return this
    val here = Keyframes.at(keyed, sourceUs) ?: return this
    return copy(keys = keys + (value to keyed.map { if (it === here) it.copy(easing = easing) else it }))
}

fun Clip.valueAt(value: TransformValue, sourceUs: Long): Float {
    val keyed = transformKeys[value]
    return if (keyed.isNullOrEmpty()) fixed(value).toFloat() else Keyframes.valueAt(keyed, sourceUs)
}

fun Clip.change(value: TransformValue, to: Int, sourceUs: Long): Clip {
    val held = to.coerceIn(value.range)
    val keyed = transformKeys[value]
    if (keyed.isNullOrEmpty()) {
        return copy(transform = if (held == value.rest) transform - value else transform + (value to held))
    }
    return copy(transformKeys = transformKeys + (value to Keyframes.set(keyed, sourceUs, held)))
}

fun Clip.toggleKey(value: TransformValue, sourceUs: Long): Clip {
    val keyed = transformKeys[value].orEmpty()
    val here = Keyframes.at(keyed, sourceUs)
    if (here == null) {
        val now = valueAt(value, sourceUs).roundToInt()
        return copy(transformKeys = transformKeys + (value to Keyframes.set(keyed, sourceUs, now)))
    }
    val left = keyed.filter { it !== here }
    if (left.isNotEmpty()) return copy(transformKeys = transformKeys + (value to left))
    return copy(transformKeys = transformKeys - value).change(value, here.value, sourceUs)
}

fun Clip.ease(value: TransformValue, sourceUs: Long, easing: Easing): Clip {
    val keyed = transformKeys[value] ?: return this
    val here = Keyframes.at(keyed, sourceUs) ?: return this
    val eased = keyed.map { if (it === here) it.copy(easing = easing) else it }
    return copy(transformKeys = transformKeys + (value to eased))
}

/**
 * Moves everything pinned to a moment of the source, for when the source times of a clip are
 * renumbered or its look is copied to a clip that starts elsewhere in its own source.
 */
fun ClipEffect.shifted(byUs: Long): ClipEffect {
    if (byUs == 0L) return this
    return copy(
        fromUs = if (fromUs == 0L) 0 else fromUs + byUs,
        toUs = if (toUs == Long.MAX_VALUE) toUs else toUs + byUs,
        keys = keys.mapValues { Keyframes.shift(it.value, byUs) },
    )
}

fun Clip.shiftPinned(byUs: Long): Clip {
    if (byUs == 0L) return this
    return copy(
        effects = effects.map { it.shifted(byUs) },
        transformKeys = transformKeys.mapValues { Keyframes.shift(it.value, byUs) },
        tactic = tactic?.let { TacticEditing.shiftKeys(it, byUs) },
    )
}
