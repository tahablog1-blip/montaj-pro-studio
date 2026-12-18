package com.montajpro.core.tracking

import com.montajpro.core.model.ClipSpeed
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.PinPoint
import com.montajpro.core.model.Pins
import com.montajpro.core.render.RenderPlan
import com.montajpro.core.render.VideoSegment
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Where the followed thing was in one frame: its centre as fractions of the frame, and how sure. */
data class Spot(val x: Float, val y: Float, val sure: Float)

/**
 * Follows one small thing (a face, a ball, a car, a sign) from frame to frame by looking for the
 * patch of picture that looks most like it, near where it was last.
 *
 * Every frame is first made small and grey, so that following stays quick on a phone. The patch it
 * looks for drifts slowly towards what it last saw, so that a thing that turns or changes light is
 * not lost, and it is let go when nothing nearby looks enough like it.
 */
class ObjectTracker(
    startX: Float,
    startY: Float,
    /** The patch's side, as a fraction of the frame's width. */
    size: Float,
    /** How wide each frame is made before it is looked at. */
    private val work: Int = WORK,
) {
    private var x = startX.coerceIn(0f, 1f)
    private var y = startY.coerceIn(0f, 1f)
    private val size = size.coerceIn(0.02f, 0.5f)
    private var patch: FloatArray? = null
    private var side = 0
    private var lost = false

    /** True once the thing could no longer be found; nothing more is followed after that. */
    val isLost: Boolean get() = lost

    /** Where the thing is in [picture], or null once it has been lost. */
    fun next(picture: Picture): Spot? {
        if (lost) return null
        val grey = Grey.of(picture, work)
        val current = patch
        if (current == null) {
            side = max(6, (size * grey.width).roundToInt()) or 1
            patch = grey.cut((x * grey.width).roundToInt(), (y * grey.height).roundToInt(), side)
            return Spot(x, y, 1f)
        }
        val cx = (x * grey.width).roundToInt()
        val cy = (y * grey.height).roundToInt()
        val reach = max(4, side)
        // A coarse look over the whole reach, then a fine one around the best guess.
        var best = Triple(cx, cy, -2f)
        var gy = cy - reach
        while (gy <= cy + reach) {
            var gx = cx - reach
            while (gx <= cx + reach) {
                val s = grey.match(current, side, gx, gy)
                if (s > best.third) best = Triple(gx, gy, s)
                gx += 2
            }
            gy += 2
        }
        val (bx, by) = best
        for (fy in by - 2..by + 2) for (fx in bx - 2..bx + 2) {
            val s = grey.match(current, side, fx, fy)
            if (s > best.third) best = Triple(fx, fy, s)
        }
        val sure = best.third
        if (sure < LET_GO) {
            lost = true
            return null
        }
        x = (best.first.toFloat() / grey.width).coerceIn(0f, 1f)
        y = (best.second.toFloat() / grey.height).coerceIn(0f, 1f)
        if (sure > REFRESH) {
            val seen = grey.cut(best.first, best.second, side)
            for (i in current.indices) current[i] = current[i] * (1 - DRIFT) + seen[i] * DRIFT
        }
        return Spot(x, y, sure)
    }

    /** A small grey copy of a frame, with what it needs to compare patches. */
    private class Grey(val width: Int, val height: Int, val v: FloatArray) {
        fun at(px: Int, py: Int): Float = v[min(height - 1, max(0, py)) * width + min(width - 1, max(0, px))]

        fun cut(cx: Int, cy: Int, side: Int): FloatArray {
            val half = side / 2
            return FloatArray(side * side) { i -> at(cx - half + i % side, cy - half + i / side) }
        }

        /** How alike the patch is to the picture around ([cx], [cy]), from -1 to 1. */
        fun match(patch: FloatArray, side: Int, cx: Int, cy: Int): Float {
            val half = side / 2
            if (cx - half < 0 || cy - half < 0 || cx + half >= width || cy + half >= height) return -2f
            var sa = 0f
            var sb = 0f
            var sab = 0f
            var saa = 0f
            var sbb = 0f
            var i = 0
            for (py in cy - half until cy - half + side) {
                val row = py * width
                for (px in cx - half until cx - half + side) {
                    val a = patch[i++]
                    val b = v[row + px]
                    sa += a; sb += b; sab += a * b; saa += a * a; sbb += b * b
                }
            }
            val n = (side * side).toFloat()
            val cov = sab - sa * sb / n
            val va = saa - sa * sa / n
            val vb = sbb - sb * sb / n
            if (va < 1f || vb < 1f) return if (va < 1f && vb < 1f) 1f else 0f
            return cov / sqrt(va * vb)
        }

        companion object {
            fun of(picture: Picture, widest: Int): Grey {
                val w = min(widest, picture.width)
                val h = max(1, (picture.height.toLong() * w / picture.width).toInt())
                val sx = picture.width.toFloat() / w
                val sy = picture.height.toFloat() / h
                val v = FloatArray(w * h)
                for (py in 0 until h) {
                    val y = min(picture.height - 1, (py * sy + sy / 2).toInt())
                    for (px in 0 until w) {
                        v[py * w + px] = picture.luma(min(picture.width - 1, (px * sx + sx / 2).toInt()), y).toFloat()
                    }
                }
                return Grey(w, h, v)
            }
        }
    }

    companion object {
        const val WORK = 240
        private const val LET_GO = 0.35f
        private const val REFRESH = 0.7f
        private const val DRIFT = 0.12f
    }
}

/**
 * Follows a thing through [source] from [fromUs] to [toUs], starting where it is at [fromUs], and
 * says where it was about every [stepUs]. It stops early when the thing is lost.
 */
suspend fun followObject(
    source: FrameSource,
    fromUs: Long,
    toUs: Long,
    startX: Float,
    startY: Float,
    size: Float,
    stepUs: Long = 100_000,
    onProgress: (Float) -> Unit = {},
): List<Pair<Long, Spot>> {
    val tracker = ObjectTracker(startX, startY, size)
    val path = ArrayList<Pair<Long, Spot>>()
    val span = (toUs - fromUs).coerceAtLeast(1)
    source.read(fromUs, toUs, stepUs) { timeUs, picture ->
        val spot = tracker.next(picture)
        if (spot != null) path += timeUs to spot
        onProgress(((timeUs - fromUs).toFloat() / span).coerceIn(0f, 1f))
        spot != null
    }
    return path
}

/** The video under a text or graphic, and where in it to follow something. */
data class PinJob(
    val segment: VideoSegment,
    /** Film time to start from and stop at. */
    val fromFilmUs: Long,
    val toFilmUs: Long,
    /** Where the overlay begins in the film, so that its path is kept in its own time. */
    val overlayStartUs: Long,
    val startX: Float,
    val startY: Float,
)

object PinPaths {
    /**
     * What to follow under an overlay that runs from [overlayStartUs] to [overlayEndUs], starting at
     * [playheadUs] (or at the overlay's start when the playhead is outside it), from the point
     * ([x], [y]) of the frame. Null when there is no moving video under it then.
     */
    fun job(
        plan: RenderPlan,
        overlayStartUs: Long,
        overlayEndUs: Long,
        playheadUs: Long,
        x: Float,
        y: Float,
    ): PinJob? {
        val from = if (playheadUs in overlayStartUs until overlayEndUs) playheadUs else overlayStartUs
        val segment = plan.video.firstOrNull { from >= it.startUs && from < it.startUs + it.durationUs } ?: return null
        if (segment.media.kind != MediaKind.VIDEO) return null
        val to = minOf(overlayEndUs, segment.startUs + segment.durationUs)
        if (to - from < 100_000) return null
        return PinJob(segment, from, to, overlayStartUs, x, y)
    }

    /** Source time of the segment's video at a film time. */
    fun sourceUs(job: PinJob, filmUs: Long): Long = job.segment.sourceAt(filmUs - job.segment.startUs)

    /** Film time at a source time of the segment's video. */
    fun filmUs(job: PinJob, sourceUs: Long): Long =
        job.segment.startUs + ClipSpeed.onTimeline(
            sourceUs - job.segment.inUs, job.segment.speedPercent, job.segment.speedCurve, job.segment.outUs - job.segment.inUs,
        )

    /** The followed spots, in source time, turned into the overlay's path. */
    fun path(job: PinJob, spots: List<Pair<Long, Spot>>): List<PinPoint> {
        val mirror = job.segment.mirrored
        return Pins.clean(
            spots.map { (sourceUs, spot) ->
                val sx = if (mirror) 1f - spot.x else spot.x
                PinPoint(
                    localUs = filmUs(job, sourceUs) - job.overlayStartUs,
                    dx = ((sx - job.startX) * 1000).roundToInt(),
                    dy = ((spot.y - job.startY) * 1000).roundToInt(),
                )
            },
        )
    }

    /** Where to start looking in the decoded (unmirrored) frame. */
    fun lookX(job: PinJob): Float = if (job.segment.mirrored) 1f - job.startX else job.startX
}
