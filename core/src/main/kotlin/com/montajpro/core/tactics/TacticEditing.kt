package com.montajpro.core.tactics

import com.montajpro.core.graphics.Box
import com.montajpro.core.model.Easing
import com.montajpro.core.motion.Keyframes
import com.montajpro.core.render.TacticCue
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

enum class HandleRole { POINT, BEND, SIZE, DIRECTION }

/** Something of the selected element that can be dragged; [x] and [y] are parts of the frame. */
data class TacticHandle(val role: HandleRole, val index: Int, val x: Float, val y: Float)

/** How far outside its element the handle that sizes it stands, in design units. */
private const val SIZE_HANDLE_GAP = 45f

/** Changing the places of an element: its fixed points, or the keys it follows over time. */
object TacticEditing {
    fun keyAt(spec: TacticSpec, localUs: Long): GeometryKey? =
        spec.keys.filter { abs(it.atUs - localUs) <= Keyframes.SNAP_US }.minByOrNull { abs(it.atUs - localUs) }

    /**
     * Puts the element at [points] for the moment [localUs]. Without keys that is where it is for
     * its whole time; with keys the one at this moment changes, or a new one is made here.
     */
    fun place(spec: TacticSpec, points: List<Float>, localUs: Long): TacticSpec {
        if (!spec.kind.accepts(points) || points.size != spec.points.size) return spec
        val held = points.map(TacticRanges::coordinate)
        if (spec.keys.isEmpty()) return spec.copy(points = held)
        val here = keyAt(spec, localUs)
        val keys = if (here != null) {
            spec.keys.map { if (it === here) it.copy(points = held) else it }
        } else {
            if (spec.keys.size >= TacticRanges.MAX_KEYS) return spec
            val easing = spec.keys.lastOrNull { it.atUs < localUs }?.easing ?: Easing.LINEAR
            (spec.keys + GeometryKey(localUs, held, easing)).sortedBy { it.atUs }
        }
        return spec.copy(keys = keys)
    }

    fun moveBy(spec: TacticSpec, dx: Float, dy: Float, localUs: Long): TacticSpec {
        val now = TacticGeometry.pointsAt(spec, localUs)
        // Stop the whole element at the limit, so that dragging far away does not squash it.
        fun allowed(by: Float, from: Int): Float {
            val values = now.filterIndexed { i, _ -> i % 2 == from }
            return by.coerceIn(
                TacticRanges.MIN_COORDINATE - values.min(),
                TacticRanges.MAX_COORDINATE - values.max(),
            )
        }
        val x = allowed(dx, 0)
        val y = allowed(dy, 1)
        return place(spec, now.mapIndexed { i, v -> v + if (i % 2 == 0) x else y }, localUs)
    }

    /** Shifts the element for its whole time, keys and all: for a copy that must not hide the original. */
    fun nudge(spec: TacticSpec, dx: Float, dy: Float): TacticSpec {
        fun shifted(points: List<Float>) =
            points.mapIndexed { i, v -> TacticRanges.coordinate(v + if (i % 2 == 0) dx else dy) }
        return spec.copy(points = shifted(spec.points), keys = spec.keys.map { it.copy(points = shifted(it.points)) })
    }

    fun movePoint(spec: TacticSpec, index: Int, x: Float, y: Float, localUs: Long): TacticSpec {
        val now = TacticGeometry.pointsAt(spec, localUs)
        if (index !in 0 until now.size / 2) return spec
        val next = now.toMutableList()
        next[index * 2] = x
        next[index * 2 + 1] = y
        return place(spec, next, localUs)
    }

    /** Pins where the element is now to this moment. */
    fun addKey(spec: TacticSpec, localUs: Long): TacticSpec {
        if (keyAt(spec, localUs) != null || spec.keys.size >= TacticRanges.MAX_KEYS) return spec
        val key = GeometryKey(localUs, TacticGeometry.pointsAt(spec, localUs))
        return spec.copy(keys = (spec.keys + key).sortedBy { it.atUs })
    }

    /** Removes the key at this moment; losing the last one leaves the element where that key had it. */
    fun removeKey(spec: TacticSpec, localUs: Long): TacticSpec {
        val here = keyAt(spec, localUs) ?: return spec
        val left = spec.keys.filter { it !== here }
        return if (left.isEmpty()) spec.copy(keys = left, points = here.points) else spec.copy(keys = left)
    }

    fun moveKey(spec: TacticSpec, fromUs: Long, toUs: Long): TacticSpec {
        val here = keyAt(spec, fromUs) ?: return spec
        val others = spec.keys.filter { it !== here && abs(it.atUs - toUs) > Keyframes.SNAP_US }
        return spec.copy(keys = (others + here.copy(atUs = toUs)).sortedBy { it.atUs })
    }

    fun easeKey(spec: TacticSpec, localUs: Long, easing: Easing): TacticSpec {
        val here = keyAt(spec, localUs) ?: return spec
        return spec.copy(keys = spec.keys.map { if (it === here) it.copy(easing = easing) else it })
    }

    /** Forgets the movement and leaves the element where it is at this moment. */
    fun clearKeys(spec: TacticSpec, localUs: Long): TacticSpec =
        if (spec.keys.isEmpty()) spec else spec.copy(points = TacticGeometry.pointsAt(spec, localUs), keys = emptyList())

    /** For when the start of the element moves: keys stay on the same moments of the film. */
    fun shiftKeys(spec: TacticSpec, byUs: Long): TacticSpec =
        if (byUs == 0L || spec.keys.isEmpty()) spec else spec.copy(keys = spec.keys.map { it.copy(atUs = it.atUs + byUs) })

    private fun open(spec: TacticSpec) = spec.kind == TacticKind.LINE ||
        (spec.kind == TacticKind.ZONE && spec.zone == ZoneForm.POLYGON)

    fun canAddPoint(spec: TacticSpec): Boolean = open(spec) && spec.pointCount < spec.kind.maxPoints

    fun canRemovePoint(spec: TacticSpec): Boolean =
        open(spec) && spec.pointCount > if (spec.kind == TacticKind.ZONE) 3 else spec.kind.minPoints

    /** Adds a corner halfway along the longest side, in the fixed points and in every key. */
    fun addPoint(spec: TacticSpec, localUs: Long, width: Int, height: Int): TacticSpec {
        if (!canAddPoint(spec)) return spec
        val (w, h) = TacticEngine.designSize(width, height)
        val dots = TacticGeometry.dots(TacticGeometry.pointsAt(spec, localUs), w, h)
        val sides = if (spec.kind == TacticKind.ZONE) dots.size else dots.size - 1
        val longest = (0 until sides).maxByOrNull { (dots[(it + 1) % dots.size] - dots[it]).length } ?: return spec
        fun grow(points: List<Float>): List<Float> {
            val a = longest * 2
            val b = ((longest + 1) % (points.size / 2)) * 2
            val middle = listOf((points[a] + points[b]) / 2, (points[a + 1] + points[b + 1]) / 2)
            return points.subList(0, a + 2) + middle + points.subList(a + 2, points.size)
        }
        return spec.copy(points = grow(spec.points), keys = spec.keys.map { it.copy(points = grow(it.points)) })
    }

    fun removePoint(spec: TacticSpec, index: Int): TacticSpec {
        if (!canRemovePoint(spec) || index !in 0 until spec.pointCount) return spec
        fun shrink(points: List<Float>) = points.filterIndexed { i, _ -> i / 2 != index }
        return spec.copy(points = shrink(spec.points), keys = spec.keys.map { it.copy(points = shrink(it.points)) })
    }

    /**
     * Changes the form of a zone. A free shape needs corners to drag, so two opposite ones become
     * four; going back, many corners become the two of the box around them.
     */
    fun reform(spec: TacticSpec, form: ZoneForm): TacticSpec {
        if (spec.kind != TacticKind.ZONE || spec.zone == form) return spec
        fun corners(points: List<Float>): List<Float> {
            val xs = points.filterIndexed { i, _ -> i % 2 == 0 }
            val ys = points.filterIndexed { i, _ -> i % 2 == 1 }
            val left = xs.min()
            val top = ys.min()
            return if (form == ZoneForm.POLYGON) {
                listOf(left, top, xs.max(), top, xs.max(), ys.max(), left, ys.max())
            } else {
                listOf(left, top, xs.max(), ys.max())
            }
        }
        val reshape = if (form == ZoneForm.POLYGON) spec.pointCount < 3 else spec.pointCount > 2
        if (!reshape) return spec.copy(zone = form)
        return spec.copy(
            zone = form,
            points = corners(spec.points),
            keys = spec.keys.map { it.copy(points = corners(it.points)) },
        )
    }

    /** The topmost of the elements on screen at [atUs] that a touch lands on, or null. */
    fun pick(
        cues: List<TacticCue>,
        atUs: Long,
        x: Float,
        y: Float,
        width: Int,
        height: Int,
        slop: Float = 28f,
    ): String? = cues.lastOrNull { cue ->
        atUs >= cue.startUs && atUs < cue.endUs && hit(cue.spec, atUs - cue.startUs, x, y, width, height, slop)
    }?.clipId

    fun handles(spec: TacticSpec, localUs: Long, width: Int, height: Int): List<TacticHandle> {
        val (w, h) = TacticEngine.designSize(width, height)
        val dots = TacticGeometry.dots(TacticGeometry.pointsAt(spec, localUs), w, h)
        if (dots.isEmpty()) return emptyList()
        fun at(role: HandleRole, dot: Dot, index: Int = 0) = TacticHandle(role, index, dot.x / w, dot.y / h)
        val points = dots.mapIndexed { i, dot -> at(HandleRole.POINT, dot, i) }
        val size = spec.sizePermille.toFloat()
        val first = dots[0]
        // The handle that sizes an element stands clear of it: its mark would hide a small one.
        return when (spec.kind) {
            TacticKind.CIRCLE -> {
                val extra = ArrayList<TacticHandle>()
                extra += at(HandleRole.SIZE, Dot(first.x + size / 2 + SIZE_HANDLE_GAP, first.y))
                spec.directionDegrees?.let { degrees ->
                    val angle = Math.toRadians(degrees.toDouble())
                    extra += at(
                        HandleRole.DIRECTION,
                        Dot(
                            first.x + kotlin.math.cos(angle).toFloat() * size * 0.9f,
                            first.y + kotlin.math.sin(angle).toFloat() * size * 0.9f * spec.flattenPercent / 100f,
                        ),
                    )
                }
                points + extra
            }
            TacticKind.SPOTLIGHT ->
                points + at(HandleRole.SIZE, Dot(first.x + size * 0.58f + SIZE_HANDLE_GAP, first.y))
            TacticKind.ARROW -> {
                val path = TacticGeometry.arc(dots[0], dots[1], spec.bendPercent)
                val half = TacticGeometry.length(path) / 2
                val middle = TacticGeometry.between(path, 0f, half).lastOrNull() ?: first
                points + at(HandleRole.BEND, middle)
            }
            TacticKind.TAG -> {
                val whole = TacticEngine.card(spec, first).whole
                points + at(HandleRole.SIZE, Dot(whole.right + SIZE_HANDLE_GAP, whole.y))
            }
            TacticKind.LABEL -> {
                val box = TacticEngine.labelBox(spec, first)
                points + at(HandleRole.SIZE, Dot(box.right + SIZE_HANDLE_GAP, box.bottom))
            }
            TacticKind.MARKER -> {
                val box = TacticEngine.markerBox(spec, first)
                points + at(HandleRole.SIZE, Dot(box.right + SIZE_HANDLE_GAP, first.y))
            }
            TacticKind.CALLOUT -> {
                val box = TacticEngine.calloutBox(spec, dots[1])
                points + at(HandleRole.SIZE, Dot(box.right + SIZE_HANDLE_GAP, box.bottom))
            }
            TacticKind.LINE, TacticKind.ZONE, TacticKind.CONE, TacticKind.MEASURE, TacticKind.ANGLE,
            TacticKind.GRID, TacticKind.FREEHAND,
            -> points
        }
    }

    /** The element after [handle] has been dragged to [x], [y]. */
    fun drag(
        spec: TacticSpec,
        handle: TacticHandle,
        x: Float,
        y: Float,
        localUs: Long,
        width: Int,
        height: Int,
    ): TacticSpec {
        val (w, h) = TacticEngine.designSize(width, height)
        val dots = TacticGeometry.dots(TacticGeometry.pointsAt(spec, localUs), w, h)
        if (dots.isEmpty()) return spec
        val to = Dot(x * w, y * h)
        val first = dots[0]
        return when (handle.role) {
            HandleRole.POINT -> movePoint(spec, handle.index, x, y, localUs)
            HandleRole.SIZE -> {
                val wide = (abs(to.x - first.x) - SIZE_HANDLE_GAP).coerceAtLeast(0f)
                val size = when (spec.kind) {
                    TacticKind.SPOTLIGHT -> wide / 0.58f
                    TacticKind.TAG, TacticKind.LABEL -> {
                        // Cards grow in step with their text, so scale by how far the corner moved.
                        val box = if (spec.kind == TacticKind.TAG) {
                            TacticEngine.card(spec, first).whole
                        } else {
                            TacticEngine.labelBox(spec, first)
                        }
                        spec.sizePermille * wide / (box.w / 2).coerceAtLeast(1f)
                    }
                    TacticKind.CALLOUT -> {
                        if (dots.size < 2) return spec
                        val box = TacticEngine.calloutBox(spec, dots[1])
                        val far = (abs(to.x - dots[1].x) - SIZE_HANDLE_GAP).coerceAtLeast(0f)
                        spec.sizePermille * far / (box.w / 2).coerceAtLeast(1f)
                    }
                    TacticKind.MARKER -> wide / 0.3f
                    else -> wide * 2
                }
                spec.copy(sizePermille = size.roundToInt().coerceIn(TacticRanges.SIZE))
            }
            HandleRole.DIRECTION -> {
                val flat = spec.flattenPercent / 100f
                val degrees = Math.toDegrees(atan2((to.y - first.y) / flat, to.x - first.x).toDouble()).roundToInt()
                spec.copy(directionDegrees = (degrees + 360) % 360)
            }
            HandleRole.BEND -> {
                if (dots.size < 2) return spec
                val along = dots[1] - dots[0]
                val length = along.length
                if (length < 1f) return spec
                val side = along.unit().right()
                val off = to - (dots[0] + dots[1]) * 0.5f
                // The middle of the curve stands off half as far as its control point.
                val bend = (off.x * side.x + off.y * side.y) * 2 / length * 100
                spec.copy(bendPercent = bend.roundToInt().coerceIn(TacticRanges.BEND))
            }
        }
    }

    /** Whether a touch at [x], [y] (parts of the frame) lands on the element; [slop] is in design units. */
    fun hit(spec: TacticSpec, localUs: Long, x: Float, y: Float, width: Int, height: Int, slop: Float = 28f): Boolean {
        val (w, h) = TacticEngine.designSize(width, height)
        val points = TacticGeometry.pointsAt(spec, localUs)
        if (!spec.kind.accepts(points)) return false
        val dots = TacticGeometry.dots(points, w, h)
        val p = Dot(x * w, y * h)
        val first = dots[0]
        val reach = slop + spec.style.widthPermille / 2f
        fun within(box: Box) = p.x >= box.x - slop && p.x <= box.right + slop &&
            p.y >= box.y - slop && p.y <= box.bottom + slop
        return when (spec.kind) {
            TacticKind.CIRCLE -> {
                val rx = spec.sizePermille / 2f + slop
                val ry = spec.sizePermille * spec.flattenPercent / 200f + slop
                hypot((p.x - first.x) / rx, (p.y - first.y) / ry) <= 1f
            }
            TacticKind.ARROW ->
                TacticGeometry.distanceToPath(p, TacticGeometry.arc(first, dots[1], spec.bendPercent)) <= reach
            TacticKind.LINE -> {
                val path = if (spec.smooth && dots.size >= 3) TacticGeometry.curveThrough(dots) else dots
                TacticGeometry.distanceToPath(p, path) <= reach
            }
            TacticKind.ZONE -> {
                val corners = TacticEngine.corners(spec, dots)
                TacticGeometry.inside(p, corners) ||
                    TacticGeometry.distanceToPath(p, corners + corners.first()) <= reach
            }
            TacticKind.TAG -> within(TacticEngine.card(spec, first).whole)
            TacticKind.LABEL -> within(TacticEngine.labelBox(spec, first))
            TacticKind.SPOTLIGHT -> within(TacticEngine.body(spec, first))
            TacticKind.MARKER -> within(TacticEngine.markerBox(spec, first))
            TacticKind.CONE -> {
                val corners = TacticEngine.coneCorners(spec, first, dots[1])
                TacticGeometry.inside(p, corners) || TacticGeometry.distanceToPath(p, corners + first) <= reach
            }
            TacticKind.MEASURE -> TacticGeometry.distanceToPath(p, dots) <= reach + 20f
            TacticKind.ANGLE -> TacticGeometry.distanceToPath(p, dots) <= reach
            TacticKind.GRID -> within(TacticEngine.spread(dots))
            TacticKind.FREEHAND -> TacticGeometry.distanceToPath(p, TacticEngine.handPath(dots)) <= reach
            TacticKind.CALLOUT ->
                within(TacticEngine.calloutBox(spec, dots[1])) || TacticGeometry.distanceToPath(p, dots) <= reach
        }
    }

    // region whole-element changes

    private fun everyPlace(spec: TacticSpec, change: (List<Float>) -> List<Float>): TacticSpec =
        spec.copy(
            points = change(spec.points).map(TacticRanges::coordinate),
            keys = spec.keys.map { key -> key.copy(points = change(key.points).map(TacticRanges::coordinate)) },
        )

    /** The middle of the element's fixed points, as parts of the frame. */
    private fun centreOf(points: List<Float>): Pair<Float, Float> {
        val xs = points.filterIndexed { i, _ -> i % 2 == 0 }
        val ys = points.filterIndexed { i, _ -> i % 2 == 1 }
        return (xs.min() + xs.max()) / 2 to (ys.min() + ys.max()) / 2
    }

    /**
     * Turns the element over, left for right ([across] true) or top for bottom, around its own
     * middle. A bent arrow bends the other way, so that it keeps its look in the mirror.
     */
    fun mirror(spec: TacticSpec, across: Boolean): TacticSpec {
        val (cx, cy) = centreOf(spec.points)
        val flipped = everyPlace(spec) { points ->
            points.mapIndexed { i, v ->
                if (across && i % 2 == 0) 2 * cx - v else if (!across && i % 2 == 1) 2 * cy - v else v
            }
        }
        val direction = spec.directionDegrees?.let { d ->
            val turned = if (across) 180 - d else 360 - d
            (turned % 360 + 360) % 360
        }
        return flipped.copy(
            bendPercent = -spec.bendPercent,
            directionDegrees = direction,
            rotationDegrees = -spec.rotationDegrees,
        )
    }

    /** Runs the element the other way: an arrow points back where it came from. */
    fun reverse(spec: TacticSpec): TacticSpec {
        fun back(points: List<Float>) = points.chunked(2).asReversed().flatten()
        return everyPlace(spec, ::back).copy(bendPercent = -spec.bendPercent)
    }

    /** Grows or shrinks the element around its middle, its size included. */
    fun scale(spec: TacticSpec, factor: Float, width: Int, height: Int): TacticSpec {
        if (factor <= 0f) return spec
        val (cx, cy) = centreOf(spec.points)
        val grown = everyPlace(spec) { points ->
            points.mapIndexed { i, v -> if (i % 2 == 0) cx + (v - cx) * factor else cy + (v - cy) * factor }
        }
        val size = (spec.sizePermille * factor).roundToInt().coerceIn(TacticRanges.SIZE)
        return grown.copy(sizePermille = size)
    }

    /** Puts the element's middle on the middle of the frame, across ([across]) or down. */
    fun centre(spec: TacticSpec, across: Boolean): TacticSpec {
        val (cx, cy) = centreOf(spec.points)
        return if (across) nudge(spec, 0.5f - cx, 0f) else nudge(spec, 0f, 0.5f - cy)
    }

    /** The look of [from] on [to]: colour, width, motion and words' style, but not its places or words. */
    fun copyStyle(from: TacticSpec, to: TacticSpec): TacticSpec = to.copy(
        style = from.style,
        motion = from.motion,
        outline = from.outline,
        look = if (from.kind == to.kind || to.kind == TacticKind.LABEL || to.kind == TacticKind.CALLOUT) from.look else to.look,
        textPercent = from.textPercent,
        head = if (from.kind == to.kind) from.head else to.head,
        tail = if (from.kind == to.kind) from.tail else to.tail,
    )

    // endregion
}
