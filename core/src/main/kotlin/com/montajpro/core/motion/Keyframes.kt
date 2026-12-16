package com.montajpro.core.motion

import com.montajpro.core.model.Clip
import com.montajpro.core.model.ClipEffect
import com.montajpro.core.model.Curve
import com.montajpro.core.model.Easing
import com.montajpro.core.model.EffectValue
import com.montajpro.core.model.Keyframe
import com.montajpro.core.model.TransformValue
import com.montajpro.core.model.US_PER_MS
import com.montajpro.core.tactics.TacticEditing
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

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
        return from.value + (to.value - from.value) * ease(from.easing, along, from.curve)
    }

    /**
     * How far along the way from one keyframe to the next the value is when [x] of the time has
     * passed. 0 at the start and 1 at the end; some shapes go a little past on the way.
     */
    fun ease(easing: Easing, x: Float, curve: Curve? = null): Float {
        when (easing) {
            Easing.LINEAR -> return x
            Easing.EASE_IN -> return x * x * x
            Easing.EASE_OUT -> return MotionMath.easeOut(x)
            Easing.EASE_IN_OUT -> return x * x * (3f - 2f * x)
            Easing.HOLD -> return 0f
            else -> Unit
        }
        if (x <= 0f) return 0f
        if (x >= 1f) return 1f
        return when (easing) {
            Easing.LINEAR, Easing.EASE_IN, Easing.EASE_OUT, Easing.EASE_IN_OUT, Easing.HOLD -> x
            Easing.SINE_IN_OUT -> -(cos(PI.toFloat() * x) - 1f) / 2f
            Easing.EXPO_IN_OUT ->
                if (x < 0.5f) 2f.pow(20f * x - 10f) / 2f else (2f - 2f.pow(-20f * x + 10f)) / 2f
            Easing.BACK_IN -> BACK_C3 * x * x * x - BACK_C1 * x * x
            Easing.BACK_OUT -> 1f + BACK_C3 * (x - 1f).pow(3) + BACK_C1 * (x - 1f).pow(2)
            Easing.ELASTIC_OUT -> 2f.pow(-10f * x) * sin((x * 10f - 0.75f) * ELASTIC_C4) + 1f
            Easing.BOUNCE_OUT -> bounceOut(x)
            Easing.CURVE -> (curve ?: Curve.SMOOTH).at(x)
        }
    }

    private const val BACK_C1 = 1.70158f
    private const val BACK_C3 = BACK_C1 + 1f
    private val ELASTIC_C4 = (2.0 * PI / 3.0).toFloat()

    private fun bounceOut(x: Float): Float {
        val n = 7.5625f
        val d = 2.75f
        return when {
            x < 1f / d -> n * x * x
            x < 2f / d -> (x - 1.5f / d).let { n * it * it + 0.75f }
            x < 2.5f / d -> (x - 2.25f / d).let { n * it * it + 0.9375f }
            else -> (x - 2.625f / d).let { n * it * it + 0.984375f }
        }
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
    sourceAt((filmUs - startUs).coerceIn(0, (durationUs - US_PER_MS).coerceAtLeast(0)))

/** The value of an effect's setting at a moment of the source. */
fun ClipEffect.valueAt(value: EffectValue, sourceUs: Long): Float {
    val keyed = keys[value]
    return if (keyed.isNullOrEmpty()) fixed(value).toFloat() else Keyframes.valueAt(keyed, sourceUs).within(value.range)
}

/** A shape that goes past its keyframes may not take a value past what the setting allows. */
private fun Float.within(range: IntRange): Float = coerceIn(range.first.toFloat(), range.last.toFloat())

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

fun ClipEffect.ease(value: EffectValue, sourceUs: Long, easing: Easing, curve: Curve? = null): ClipEffect {
    val keyed = keys[value] ?: return this
    val here = Keyframes.at(keyed, sourceUs) ?: return this
    val eased = here.eased(easing, curve)
    return copy(keys = keys + (value to keyed.map { if (it === here) eased else it }))
}

/** A keyframe with a new way to the next one. Only [Easing.CURVE] keeps a curve of its own. */
fun com.montajpro.core.model.Keyframe.eased(easing: Easing, curve: Curve? = null) =
    copy(easing = easing, curve = if (easing == Easing.CURVE) curve ?: this.curve ?: Curve.SMOOTH else null)

fun Clip.valueAt(value: TransformValue, sourceUs: Long): Float {
    val keyed = transformKeys[value]
    return if (keyed.isNullOrEmpty()) fixed(value).toFloat() else Keyframes.valueAt(keyed, sourceUs).within(value.range)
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

fun Clip.ease(value: TransformValue, sourceUs: Long, easing: Easing, curve: Curve? = null): Clip {
    val keyed = transformKeys[value] ?: return this
    val here = Keyframes.at(keyed, sourceUs) ?: return this
    val changed = here.eased(easing, curve)
    val eased = keyed.map { if (it === here) changed else it }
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
