package com.montajpro.core.camera

import com.montajpro.core.model.Easing
import com.montajpro.core.model.Keyframe
import com.montajpro.core.model.LoopMotion
import com.montajpro.core.model.TransitionKind
import com.montajpro.core.model.TransformValue
import com.montajpro.core.tracking.CameraMotion
import com.montajpro.core.tracking.CameraShift
import com.montajpro.core.tracking.FrameSource
import com.montajpro.core.tracking.PlayerDetector
import com.montajpro.core.tracking.Region
import com.montajpro.core.tracking.Thumb
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** One look at a frame: how the camera moved since the last look, and where the main person stands. */
data class CameraLook(
    val sourceUs: Long,
    val shift: CameraShift,
    /** The main person's centre across the frame, 0..1, or null when nobody was seen. */
    val subjectX: Float? = null,
)

/** Keyframes that hold the picture still, and the zoom that keeps its edges out of sight. */
data class Steady(val keys: Map<TransformValue, List<Keyframe>>, val scale: Int)

/** How a picture wider than the frame is blown up to fill it, so that it can slide left and right. */
data class Cover(
    /** Percent, for [TransformValue.SCALE]. */
    val scale: Int,
    /** The picture's width once blown up, in frame widths. */
    val factor: Float,
)

/**
 * The automatic camera: steadies a shaky clip, follows the main person when a wide picture goes into a
 * tall frame, zooms in while someone talks, keeps the loudest moments of a match, and dresses a montage.
 * Every moment here is in microseconds of the clip's source.
 */
object AutoCamera {
    /** Looks a second apart are smoothed together; shakes faster than that are taken out. */
    const val STEADY_WINDOW_US = 1_200_000L

    /** The most the picture moves to cancel a shake, as a part of the frame. */
    const val MOST_SHAKE = 0.1f

    /** Below this the clip is steady enough already. */
    const val STILL_ENOUGH = 0.004f

    /** Reads [frames] between [fromUs] and [toUs]: camera movement always, people when [detector] is given. */
    suspend fun look(
        frames: FrameSource,
        fromUs: Long,
        toUs: Long,
        stepUs: Long,
        detector: PlayerDetector? = null,
        onProgress: (Float) -> Unit = {},
    ): List<CameraLook> {
        val looks = mutableListOf<CameraLook>()
        var before: Thumb? = null
        var lastX: Float? = null
        val span = (toUs - fromUs).coerceAtLeast(1)
        frames.read(fromUs, toUs, stepUs) { timeUs, picture ->
            val thumb = Thumb.of(picture, 160)
            val previous = before
            val shift = if (previous == null || previous.width != thumb.width || previous.height != thumb.height) {
                CameraShift.NONE
            } else {
                val moved = CameraMotion.between(previous, thumb)
                if (CameraMotion.isCut(previous, thumb, moved)) CameraShift.NONE else moved
            }
            before = thumb
            val x = detector?.let { d ->
                val people = d.detect(picture, Region.whole(picture))
                subject(people.map { it.box.cx / picture.width to it.box.area / (picture.width.toFloat() * picture.height) }, lastX)
            }
            if (x != null) lastX = x
            looks += CameraLook(timeUs, shift, x)
            onProgress(((timeUs - fromUs).toFloat() / span).coerceIn(0f, 1f))
            timeUs < toUs
        }
        return looks
    }

    /**
     * The main person among [people] (centre across, share of the frame): the biggest, with a lead for
     * the one nearest the person followed until now, so that the frame does not jump between two.
     */
    fun subject(people: List<Pair<Float, Float>>, lastX: Float?): Float? {
        if (people.isEmpty()) return null
        return people.maxByOrNull { (x, area) ->
            val near = if (lastX == null) 1f else 1f + 1.5f * (1f - min(1f, abs(x - lastX) * 3f))
            val middle = 1f - 0.3f * abs(x - 0.5f)
            area * near * middle
        }?.first?.coerceIn(0f, 1f)
    }

    /** Keyframes that cancel the shake in [looks], or null when the clip is already steady. */
    fun steady(looks: List<CameraLook>): Steady? {
        if (looks.size < 3) return null
        val n = looks.size
        val px = FloatArray(n)
        val py = FloatArray(n)
        for (i in 1 until n) {
            px[i] = px[i - 1] + looks[i].shift.dx
            py[i] = py[i - 1] + looks[i].shift.dy
        }
        val times = looks.map { it.sourceUs }
        val sx = smooth(times, px, STEADY_WINDOW_US / 2)
        val sy = smooth(times, py, STEADY_WINDOW_US / 2)
        val cx = FloatArray(n) { (sx[it] - px[it]).coerceIn(-MOST_SHAKE, MOST_SHAKE) }
        val cy = FloatArray(n) { (sy[it] - py[it]).coerceIn(-MOST_SHAKE, MOST_SHAKE) }
        val big = max(cx.maxOf { abs(it) }, cy.maxOf { abs(it) })
        if (big < STILL_ENOUGH) return null
        // Blown up just enough that the picture can move this far without showing its edge.
        val scale = (100 + ceil(big * 200).toInt() + 2).coerceIn(104, 100 + (MOST_SHAKE * 200).toInt() + 2)
        val reach = (scale - 100) / 200f
        fun keys(values: FloatArray, range: IntRange) = thin(
            times.indices.map { i ->
                Keyframe(times[i], (values[i].coerceIn(-reach, reach) * 100).roundToInt().coerceIn(range))
            },
        )
        return Steady(
            mapOf(
                TransformValue.X to keys(cx, TransformValue.X.range),
                TransformValue.Y to keys(cy, TransformValue.Y.range),
                TransformValue.SCALE to listOf(Keyframe(times.first(), scale)),
            ),
            scale,
        )
    }

    /** How a picture of [sourceAspect] fills a frame of [frameAspect], or null when it is not wider. */
    fun cover(sourceAspect: Float, frameAspect: Float): Cover? {
        if (sourceAspect <= 0f || frameAspect <= 0f) return null
        val factor = sourceAspect / frameAspect
        if (factor < 1.05f) return null
        val scale = ceil(factor * 100).toInt()
        if (scale > TransformValue.SCALE.range.last) return null
        return Cover(scale, factor)
    }

    /** Keyframes across the frame that keep the main person of [looks] in the middle of a [cover]ed picture. */
    fun follow(looks: List<CameraLook>, cover: Cover): List<Keyframe> {
        if (looks.isEmpty()) return emptyList()
        val raw = looks.map { it.subjectX }
        val first = raw.firstOrNull { it != null } ?: 0.5f
        var last = first
        val filled = FloatArray(raw.size) { i -> (raw[i] ?: last).also { last = it } }
        val times = looks.map { it.sourceUs }
        val calm = smooth(times, median(filled), 700_000L)
        val reach = (cover.factor - 1f) / 2f
        return thin(
            times.indices.map { i ->
                val dx = ((0.5f - calm[i]) * cover.factor).coerceIn(-reach, reach)
                Keyframe(times[i], (dx * 100).roundToInt().coerceIn(TransformValue.X.range), Easing.LINEAR)
            },
        )
    }

    /**
     * Zoom keyframes that move in while someone talks in [speech] and back out in the pauses, between
     * [inUs] and [outUs]. The zoom changes a little from one sentence to the next, as a camera operator would.
     */
    fun talkZoom(speech: List<Pair<Long, Long>>, inUs: Long, outUs: Long, near: Int = 118, closer: Int = 126): List<Keyframe> {
        val ease = 280_000L
        val parts = speech.map { max(it.first, inUs) to min(it.second, outUs) }
            .filter { it.second - it.first >= 900_000L }
            .sortedBy { it.first }
        if (parts.isEmpty()) return emptyList()
        val keys = mutableListOf(Keyframe(inUs, 100, Easing.EASE_IN_OUT))
        parts.forEachIndexed { i, (from, to) ->
            val zoom = if (i % 2 == 0) near else closer
            val inAt = max(from, keys.last().timeUs + 1)
            val reached = min(inAt + ease, to)
            val outAt = max(reached + 1, to - ease)
            keys += Keyframe(inAt, 100, Easing.EASE_IN_OUT)
            keys += Keyframe(reached, zoom, Easing.HOLD)
            keys += Keyframe(outAt, zoom, Easing.EASE_IN_OUT)
            keys += Keyframe(min(to + 1, outUs), 100, Easing.EASE_IN_OUT)
        }
        return keys.filter { it.timeUs in inUs..outUs }.sortedBy { it.timeUs }.distinctBy { it.timeUs }
    }

    /**
     * The loudest moments of a match in [peaks] (the crowd and the commentator rise with every chance)
     * between [inUs] and [outUs]: about a quarter of the clip, at least 15 seconds. Returns the parts to cut out.
     */
    fun highlights(peaks: ByteArray, inUs: Long, outUs: Long, perSecond: Int = 25): List<Pair<Long, Long>> {
        val length = outUs - inUs
        if (length < 30_000_000L || peaks.isEmpty()) return emptyList()
        val step = 1_000_000L / perSecond
        val first = (inUs / step).toInt().coerceIn(0, peaks.size)
        val end = (outUs / step).toInt().coerceIn(first, peaks.size)
        if (end - first < perSecond * 30) return emptyList()
        // The level of each second, smoothed over three so that one shout does not count as a chance.
        val seconds = (end - first) / perSecond
        val level = FloatArray(seconds) { s ->
            var sum = 0
            for (i in 0 until perSecond) sum += peaks[first + s * perSecond + i].toInt().coerceAtLeast(0)
            sum.toFloat() / perSecond
        }
        val calm = FloatArray(seconds) { s ->
            var sum = 0f
            var n = 0
            for (k in max(0, s - 1)..min(seconds - 1, s + 1)) { sum += level[k]; n++ }
            sum / n
        }
        val target = min(120L, max(15L, seconds / 4L))
        val chosen = mutableListOf<Pair<Int, Int>>()
        val order = calm.indices.sortedByDescending { calm[it] }
        var kept = 0L
        for (peak in order) {
            if (kept >= target) break
            // The build-up matters more than what follows: seven seconds before, three after.
            val from = max(0, peak - 7)
            val to = min(seconds, peak + 3)
            if (chosen.any { from < it.second && to > it.first }) continue
            chosen += from to to
            kept += to - from
        }
        val keep = chosen.sortedBy { it.first }
        val cuts = mutableListOf<Pair<Long, Long>>()
        var at = inUs
        for ((from, to) in keep) {
            val start = inUs + from * 1_000_000L
            if (start > at) cuts += at to start
            at = max(at, inUs + to * 1_000_000L)
        }
        if (at < outUs) cuts += at to outUs
        return cuts.filter { it.second - it.first >= 200_000L }
    }

    /** Transitions that go with music, taken in turn so the montage does not repeat one. */
    val MONTAGE_TRANSITIONS = listOf(
        TransitionKind.MIX_DISSOLVE,
        TransitionKind.WHIP_PAN,
        TransitionKind.ZOOM,
        TransitionKind.FLASH,
        TransitionKind.MIX_PUSH_LEFT,
        TransitionKind.SLIDE,
    )

    /** Slow movements for the pictures, taken in turn. */
    val MONTAGE_MOTIONS = listOf(
        LoopMotion.KEN_BURNS_IN,
        LoopMotion.PAN_LEFT,
        LoopMotion.KEN_BURNS_OUT,
        LoopMotion.PAN_RIGHT,
    )

    /** A centred moving average of [values] over [halfUs] either side of each moment. */
    internal fun smooth(times: List<Long>, values: FloatArray, halfUs: Long): FloatArray {
        val out = FloatArray(values.size)
        var low = 0
        var high = 0
        var sum = 0.0
        for (i in values.indices) {
            while (high < values.size && times[high] <= times[i] + halfUs) { sum += values[high]; high++ }
            while (times[low] < times[i] - halfUs) { sum -= values[low]; low++ }
            out[i] = (sum / (high - low)).toFloat()
        }
        return out
    }

    /** Each value replaced by the middle of five around it, so one wrong look does not swing the frame. */
    internal fun median(values: FloatArray): FloatArray = FloatArray(values.size) { i ->
        val near = (max(0, i - 2)..min(values.size - 1, i + 2)).map { values[it] }.sorted()
        near[near.size / 2]
    }

    /** Drops the keyframes in the middle of a run of the same value; the ends of each run stay. */
    internal fun thin(keys: List<Keyframe>): List<Keyframe> = keys.filterIndexed { i, k ->
        i == 0 || i == keys.size - 1 || keys[i - 1].value != k.value || keys[i + 1].value != k.value
    }
}
