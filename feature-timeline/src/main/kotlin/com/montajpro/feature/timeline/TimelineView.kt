package com.montajpro.feature.timeline

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.montajpro.audio.WaveformExtractor
import com.montajpro.core.graphics.GraphicCatalog
import com.montajpro.core.graphics.GraphicCategory
import com.montajpro.core.graphics.GraphicSpec
import com.montajpro.core.model.Clip
import com.montajpro.core.model.MAIN_TRACK_ID
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.Project
import com.montajpro.core.model.Track
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.TransitionKind
import com.montajpro.core.model.VerseRef
import com.montajpro.core.quran.SURAHS
import com.montajpro.core.time.TimeFormat
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpThumbnail
import com.montajpro.ui.R
import com.montajpro.ui.clipLabelColor
import com.montajpro.ui.kindRes
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val RulerHeight = 24.dp
private val LaneHeight = 52.dp
private val ThumbWidth = 48.dp
private val HandleTouch = 40.dp
private val HandleBar = 12.dp
private val HeaderWidth = 44.dp
private val SnapDistance = 8.dp
private val OffscreenMargin = 64.dp
private val CutTouch = 32.dp
private val CutCircle = 24.dp
private val OverviewHeight = 16.dp

/** A clip narrower than this on screen is left whole, with no button over its edges. */
private val CutRoom = 44.dp

private data class ClipDrag(val clipId: String, val offsetPx: Float)

/**
 * Multi-track timeline. The playhead stays in the middle and the content moves under it.
 * Time runs left to right in every language, as on every editing desk.
 */
@Composable
fun TimelineView(
    project: Project,
    positionUs: Long,
    selectedClipId: String?,
    state: TimelineState,
    waveforms: Map<String, ByteArray>,
    loadThumbnail: suspend (uri: String, isImage: Boolean, atUs: Long) -> Bitmap?,
    actions: TimelineActions,
    modifier: Modifier = Modifier,
    markers: List<Long> = emptyList(),
    /** Moments that carry a note of the person's own. */
    notes: List<Long> = emptyList(),
    /** A stretch marked for taking out, shaded over every lane. */
    range: LongRange? = null,
    /** Two fingers drawn down over the lanes; null when the gesture is off. */
    onTwoFingerSwipe: (() -> Unit)? = null,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier.fillMaxWidth().clipToBounds().testTag("timeline")) {
            val density = LocalDensity.current
            val widthPx = constraints.maxWidth.toFloat()
            val heightPx = constraints.maxHeight.toFloat()
            val pxPerUs = with(density) { state.dpPerSecond.dp.toPx() } / 1_000_000f
            val lanePx = with(density) { LaneHeight.toPx() }
            val rulerPx = with(density) { RulerHeight.toPx() }
            val overviewPx = with(density) { OverviewHeight.toPx() }
            val marginPx = with(density) { OffscreenMargin.toPx() }
            val snapUs = (with(density) { SnapDistance.toPx() } / pxPerUs).toLong()
            val cutRoomPx = with(density) { CutRoom.toPx() }

            val tracks = remember(project.tracks) { project.tracks.sortedBy { laneOrder(it.type) } }
            val maxScroll by rememberUpdatedState(max(0f, tracks.size * lanePx - (heightPx - rulerPx - overviewPx)))
            var scrollY by remember { mutableFloatStateOf(0f) }
            var drag by remember { mutableStateOf<ClipDrag?>(null) }
            val currentActions by rememberUpdatedState(actions)
            val swipe by rememberUpdatedState(onTwoFingerSwipe)
            val swipePx = with(density) { 64.dp.toPx() }

            fun xOf(timeUs: Long): Float = widthPx / 2f + (timeUs - positionUs) * pxPerUs

            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        // Watches without taking the touch, so the pan and zoom below still work.
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var startX = 0f
                            var startY = Float.NaN
                            var fired = false
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val down = event.changes.filter { it.pressed }
                                if (down.size >= 2 && swipe != null) {
                                    val x = down.map { it.position.x }.average().toFloat()
                                    val y = down.map { it.position.y }.average().toFloat()
                                    if (startY.isNaN()) {
                                        startX = x
                                        startY = y
                                    } else if (!fired && y - startY > swipePx && kotlin.math.abs(x - startX) < swipePx) {
                                        fired = true
                                        swipe?.invoke()
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    .pointerInput(state) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            if (zoom != 1f) state.zoomBy(zoom)
                            val scale = state.dpPerSecond.dp.toPx() / 1_000_000f
                            if (pan.x != 0f) currentActions.onScrub((-pan.x / scale).toLong())
                            scrollY = (scrollY - pan.y).coerceIn(0f, maxScroll)
                        }
                    }
                    .pointerInput(Unit) { detectTapGestures { currentActions.onSelect(null) } },
            ) {
                Ruler(positionUs, pxPerUs, state.dpPerSecond, markers, notes)

                Box(Modifier.fillMaxSize().padding(top = RulerHeight, bottom = OverviewHeight).clipToBounds()) {
                    tracks.forEachIndexed { index, track ->
                        key(track.id) {
                            val top = (index * lanePx - scrollY.coerceAtMost(maxScroll)).roundToInt()
                            Box(
                                Modifier
                                    .offset { IntOffset(0, top) }
                                    .fillMaxWidth()
                                    .height(LaneHeight)
                                    .padding(vertical = 2.dp)
                                    .testTag("lane-${track.type.name}"),
                            ) {
                                track.clips.forEachIndexed { clipIndex, clip ->
                                    val left = xOf(clip.startUs)
                                    val right = xOf(clip.endUs)
                                    val dragOffset = drag?.takeIf { it.clipId == clip.id }?.offsetPx ?: 0f
                                    val dragged = drag?.clipId == clip.id
                                    if (dragged || (right > -marginPx && left < widthPx + marginPx)) {
                                        key(clip.id) {
                                            ClipBlock(
                                                clip = clip,
                                                track = track,
                                                index = clipIndex,
                                                left = left,
                                                visibleLeft = max(left, -marginPx),
                                                visibleRight = min(right, widthPx + marginPx),
                                                pxPerUs = pxPerUs,
                                                selected = clip.id == selectedClipId,
                                                dragOffset = dragOffset,
                                                waveform = clip.media?.uri?.let(waveforms::get),
                                                loadThumbnail = loadThumbnail,
                                                onSelect = { currentActions.onSelect(clip.id) },
                                                onDrag = { total -> drag = ClipDrag(clip.id, total) },
                                                onDrop = { total ->
                                                    drag = null
                                                    val deltaUs = (total / pxPerUs).toLong()
                                                    if (track.id == MAIN_TRACK_ID) {
                                                        val center = clip.startUs + clip.durationUs / 2 + deltaUs
                                                        val target = track.clips.count {
                                                            it.id != clip.id && it.startUs + it.durationUs / 2 < center
                                                        }
                                                        currentActions.onReorder(clip.id, target)
                                                    } else if (deltaUs != 0L) {
                                                        currentActions.onMoveFree(clip.id, clip.startUs + deltaUs, snapUs)
                                                    }
                                                    currentActions.onGestureEnd()
                                                },
                                                onDragCancel = { drag = null },
                                                onFade = if (clip.id == selectedClipId && !track.locked && (track.type.isAudio || (track.id == MAIN_TRACK_ID && clip.media?.hasAudio == true))) {
                                                    { startEdge, us, done ->
                                                        if (done) currentActions.onGestureEnd() else currentActions.onFade(clip.id, startEdge, us)
                                                    }
                                                } else {
                                                    null
                                                },
                                            )
                                        }
                                    }
                                }
                                // A button on every cut of the main track, for the change of clips there.
                                if (track.id == MAIN_TRACK_ID && !track.locked && drag == null) {
                                    track.clips.zipWithNext().forEachIndexed { cut, (before, after) ->
                                        // The cuts of the selected clip belong to its trim handles.
                                        val handled = selectedClipId == before.id || selectedClipId == after.id
                                        val narrow = min(before.durationUs, after.durationUs) * pxPerUs < cutRoomPx
                                        val edge = xOf(after.startUs)
                                        if (!handled && !narrow && edge > -marginPx && edge < widthPx + marginPx) {
                                            key("cut", after.id) {
                                                CutButton(
                                                    index = cut + 1,
                                                    edge = edge,
                                                    set = after.transition.kind != TransitionKind.NONE,
                                                    onClick = { currentActions.onTransition(after.id) },
                                                )
                                            }
                                        }
                                    }
                                }
                                val selected = track.clips.firstOrNull { it.id == selectedClipId }
                                if (selected != null && !track.locked && drag == null) {
                                    listOf(true, false).forEach { startEdge ->
                                        val edge = xOf(if (startEdge) selected.startUs else selected.endUs)
                                        if (edge > -marginPx && edge < widthPx + marginPx) {
                                            key(selected.id, startEdge) {
                                                TrimHandle(
                                                    clipId = selected.id,
                                                    startEdge = startEdge,
                                                    edge = edge,
                                                    pxPerUs = pxPerUs,
                                                    snapUs = snapUs,
                                                    actions = currentActions,
                                                    // The handle leans over the neighbour; a tap there means that clip.
                                                    onTap = { x ->
                                                        val timeUs = positionUs + ((x - widthPx / 2f) / pxPerUs).toLong()
                                                        track.clips
                                                            .firstOrNull { timeUs >= it.startUs && timeUs < it.endUs }
                                                            ?.takeIf { it.id != selected.id }
                                                            ?.let { currentActions.onSelect(it.id) }
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (markers.isNotEmpty()) MarkerLines(markers, positionUs, pxPerUs)
                    if (notes.isNotEmpty()) NoteLines(notes, positionUs, pxPerUs)
                    if (range != null) RangeShade(range, positionUs, pxPerUs)
                    tracks.forEachIndexed { index, track ->
                        key("header-${track.id}") {
                            val top = (index * lanePx - scrollY.coerceAtMost(maxScroll)).roundToInt()
                            TrackHeader(track, currentActions, Modifier.offset { IntOffset(0, top) })
                        }
                    }
                }
            }
            Overview(
                project = project,
                markers = markers,
                positionUs = positionUs,
                visibleUs = (widthPx / pxPerUs).toLong(),
                onScrub = { currentActions.onScrub(it) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
            Playhead()
        }
    }
}

/** Faint lines down the lanes at every marker, so that a cut can be lined up with a beat. */
@Composable
private fun MarkerLines(markers: List<Long>, positionUs: Long, pxPerUs: Float) {
    Canvas(Modifier.fillMaxSize()) {
        val halfUs = (size.width / 2f / pxPerUs).toLong()
        val dashes = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
        for (m in markers) {
            if (m < positionUs - halfUs || m > positionUs + halfUs) continue
            val x = size.width / 2f + (m - positionUs) * pxPerUs
            drawLine(MpColors.Warning.copy(alpha = 0.55f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx(), pathEffect = dashes)
        }
    }
}

/** A solid line at every note of the person's own. */
@Composable
private fun NoteLines(notes: List<Long>, positionUs: Long, pxPerUs: Float) {
    Canvas(Modifier.fillMaxSize().testTag("timeline-notes")) {
        val halfUs = (size.width / 2f / pxPerUs).toLong()
        for (n in notes) {
            if (n < positionUs - halfUs || n > positionUs + halfUs) continue
            val x = size.width / 2f + (n - positionUs) * pxPerUs
            drawLine(MpColors.VioletLight.copy(alpha = 0.8f), Offset(x, 0f), Offset(x, size.height), 1.5.dp.toPx())
        }
    }
}

/** The stretch marked for taking out of the whole film. */
@Composable
private fun RangeShade(range: LongRange, positionUs: Long, pxPerUs: Float) {
    Canvas(Modifier.fillMaxSize().testTag("timeline-range")) {
        val from = size.width / 2f + (range.first - positionUs) * pxPerUs
        val to = size.width / 2f + (range.last - positionUs) * pxPerUs
        val left = from.coerceIn(0f, size.width)
        val right = to.coerceIn(0f, size.width)
        if (right > left) {
            drawRect(MpColors.Danger.copy(alpha = 0.18f), Offset(left, 0f), androidx.compose.ui.geometry.Size(right - left, size.height))
        }
        drawLine(MpColors.Danger, Offset(from, 0f), Offset(from, size.height), 1.5.dp.toPx())
        drawLine(MpColors.Danger, Offset(to, 0f), Offset(to, size.height), 1.5.dp.toPx())
    }
}

/**
 * The whole film in one thin bar under the lanes: the video clips, the markers, the part shown
 * above and the playhead. A tap or drag on it goes to that moment.
 */
@Composable
private fun Overview(
    project: Project,
    markers: List<Long>,
    positionUs: Long,
    visibleUs: Long,
    onScrub: (Long) -> Unit,
    modifier: Modifier,
) {
    val total = max(project.durationUs, 1L)
    val position by rememberUpdatedState(positionUs)
    val scrub by rememberUpdatedState(onScrub)
    val totalNow by rememberUpdatedState(total)
    val description = stringResource(R.string.timeline_overview)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(OverviewHeight)
            .background(MpColors.Background)
            .testTag("timeline-overview")
            .semantics { contentDescription = description }
            .pointerInput(Unit) {
                fun go(x: Float) {
                    val target = (x / size.width).coerceIn(0f, 1f) * totalNow
                    scrub(target.toLong() - position)
                }
                detectTapGestures { go(it.x) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val target = (change.position.x / size.width).coerceIn(0f, 1f) * totalNow
                    scrub(target.toLong() - position)
                }
            },
    ) {
        val pad = 3.dp.toPx()
        val h = size.height - pad * 2
        fun x(t: Long) = t.toFloat() / total * size.width
        project.mainTrack.clips.forEachIndexed { i, clip ->
            val color = if (i % 2 == 0) MpColors.TrackVideo else MpColors.TrackVideo.copy(alpha = 0.6f)
            drawRect(color, Offset(x(clip.startUs), pad), androidx.compose.ui.geometry.Size(max(x(clip.endUs) - x(clip.startUs) - 1f, 1f), h))
        }
        for (m in markers) drawLine(MpColors.Warning, Offset(x(m), 0f), Offset(x(m), pad + h / 2), 1.dp.toPx())
        val from = x(positionUs - visibleUs / 2)
        val to = x(positionUs + visibleUs / 2)
        drawRect(
            Color.White,
            Offset(from.coerceAtLeast(0f), 1f),
            androidx.compose.ui.geometry.Size((min(to, size.width) - from.coerceAtLeast(0f)).coerceAtLeast(2f), size.height - 2f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()),
        )
        drawLine(Color.White, Offset(x(positionUs), 0f), Offset(x(positionUs), size.height), 2.dp.toPx())
    }
}

private fun laneOrder(type: TrackType): Int = when (type) {
    TrackType.VIDEO -> 0
    TrackType.OVERLAY -> 1
    TrackType.ADJUST -> 1
    TrackType.GRAPHIC -> 2
    TrackType.TEXT -> 3
    TrackType.MUSIC -> 4
    TrackType.SFX -> 5
    TrackType.VOICE -> 6
    TrackType.TACTIC -> 7
}

@Composable
private fun Ruler(positionUs: Long, pxPerUs: Float, dpPerSecond: Float, markers: List<Long>, notes: List<Long> = emptyList()) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MpColors.Muted)
    val stepSeconds = listOf(1, 2, 5, 10, 15, 30, 60, 120, 300, 600).firstOrNull { it * dpPerSecond >= 64f } ?: 600
    Canvas(Modifier.fillMaxWidth().height(RulerHeight)) {
        val stepUs = stepSeconds * 1_000_000L
        val halfUs = (size.width / 2f / pxPerUs).toLong()
        var tick = max(0L, (positionUs - halfUs) / stepUs) * stepUs
        while (tick <= positionUs + halfUs + stepUs) {
            val x = size.width / 2f + (tick - positionUs) * pxPerUs
            drawLine(MpColors.Outline, Offset(x, size.height - 6.dp.toPx()), Offset(x, size.height), 1.dp.toPx())
            val label = measurer.measure(TimeFormat.short(tick), style)
            val labelX = x - label.size.width / 2f
            if (labelX > -label.size.width && labelX < size.width) drawText(label, topLeft = Offset(labelX, 0f))
            tick += stepUs
        }
        // A small flag at every marker, such as a beat of the music.
        val flag = 5.dp.toPx()
        for (m in markers) {
            if (m < positionUs - halfUs || m > positionUs + halfUs) continue
            val x = size.width / 2f + (m - positionUs) * pxPerUs
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(x - flag, size.height - flag * 1.6f)
                lineTo(x + flag, size.height - flag * 1.6f)
                lineTo(x, size.height)
                close()
            }
            drawPath(path, MpColors.Warning)
        }
        for (n in notes) {
            if (n < positionUs - halfUs || n > positionUs + halfUs) continue
            val x = size.width / 2f + (n - positionUs) * pxPerUs
            drawCircle(MpColors.VioletLight, flag * 0.9f, Offset(x, size.height - flag))
        }
    }
}

@Composable
private fun Playhead() {
    Canvas(Modifier.fillMaxSize()) {
        val x = size.width / 2f
        drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx(), StrokeCap.Round)
        drawCircle(Color.White, 5.dp.toPx(), Offset(x, 5.dp.toPx()))
    }
}

@Composable
private fun ClipBlock(
    clip: Clip,
    track: Track,
    index: Int,
    left: Float,
    visibleLeft: Float,
    visibleRight: Float,
    pxPerUs: Float,
    selected: Boolean,
    dragOffset: Float,
    waveform: ByteArray?,
    loadThumbnail: suspend (String, Boolean, Long) -> Bitmap?,
    onSelect: () -> Unit,
    onDrag: (Float) -> Unit,
    onDrop: (Float) -> Unit,
    onDragCancel: () -> Unit,
    /** Set on a selected clip with sound: drags its fade handles (edge, new length, finished). */
    onFade: ((Boolean, Long, Boolean) -> Unit)? = null,
) {
    val density = LocalDensity.current
    // Only the on-screen part is laid out: a long clip at high zoom is wider than Compose allows.
    val widthPx = max(visibleRight - visibleLeft, 2f)
    val width = with(density) { widthPx.toDp() }
    val graphic = clip.graphic
    val verse = clip.verse
    val tactic = clip.tactic
    // A narrow block would cut an ayah in the middle, so it is named by its place instead.
    val name = when {
        graphic != null -> stringResource(graphicKind(graphic))
        tactic != null -> stringResource(tactic.kindRes)
        verse != null -> verseName(verse)
        track.type == TrackType.ADJUST -> stringResource(R.string.track_adjust)
        else -> clip.text ?: clip.media?.name.orEmpty()
    }
    // Captions and graphics are known by what they are, other clips by how long they last.
    val named = clip.isText || clip.isGraphic || clip.isTactic || track.type == TrackType.ADJUST
    val description = stringResource(R.string.timeline_clip_description, name, TimeFormat.precise(clip.durationUs))
    val select by rememberUpdatedState(onSelect)
    val move by rememberUpdatedState(onDrag)
    val drop by rememberUpdatedState(onDrop)
    val cancel by rememberUpdatedState(onDragCancel)
    val locked = track.locked
    val shape = RoundedCornerShape(8.dp)

    Box(
        Modifier
            // A clip being dragged floats above its neighbours.
            .zIndex(if (dragOffset != 0f) 1f else 0f)
            .offset { IntOffset((visibleLeft + dragOffset).roundToInt(), 0) }
            .width(width)
            .fillMaxHeight()
            .padding(horizontal = 0.5.dp)
            .clip(shape)
            .background(laneColor(track.type))
            .border(
                width = if (selected) 2.dp else 0.dp,
                color = if (selected) MpColors.VioletLight else Color.Transparent,
                shape = shape,
            )
            .testTag("clip-${track.type.name}-$index")
            .semantics {
                contentDescription = description
                this.selected = selected
            }
            .pointerInput(clip.id) { detectTapGestures { select() } }
            .pointerInput(clip.id, locked) {
                if (locked) return@pointerInput
                var total = 0f
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        total = 0f
                        select()
                        move(0f)
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        total += amount.x
                        move(total)
                    },
                    onDragEnd = { drop(total) },
                    onDragCancel = { cancel() },
                )
            },
    ) {
        val media = clip.media
        val hidden = visibleLeft - left
        when {
            (track.type == TrackType.VIDEO || track.type == TrackType.OVERLAY) && media != null -> {
                val thumbPx = with(density) { ThumbWidth.toPx() }
                val first = floor(hidden / thumbPx).toInt().coerceAtLeast(0)
                val last = ceil((hidden + widthPx) / thumbPx).toInt()
                for (slot in first until last) {
                    key(slot) {
                        val isImage = media.kind == MediaKind.IMAGE
                        // Rounded to half seconds so scrolling and zooming reuse cached frames.
                        val atUs = if (isImage) {
                            0L
                        } else {
                            val raw = clip.sourceAt(((slot + 0.5f) * thumbPx / pxPerUs).toLong())
                            raw.coerceAtMost(clip.sourceOutUs) / 500_000L * 500_000L
                        }
                        MpThumbnail(
                            key = "${media.uri}@$atUs",
                            load = { loadThumbnail(media.uri, isImage, atUs) },
                            modifier = Modifier
                                .offset { IntOffset((slot * thumbPx - hidden).roundToInt(), 0) }
                                .width(ThumbWidth)
                                .fillMaxHeight(),
                            placeholder = if (isImage) MpIcons.Image else MpIcons.Video,
                        )
                    }
                }
            }

            track.type.isAudio -> Canvas(Modifier.fillMaxSize()) {
                if (waveform == null || waveform.isEmpty()) return@Canvas
                val step = 3.dp.toPx()
                var x = 0f
                while (x < size.width) {
                    val sourceUs = clip.sourceInUs + ((hidden + x) / pxPerUs).toLong()
                    val bucket = (sourceUs * WaveformExtractor.PEAKS_PER_SECOND / 1_000_000L).toInt()
                    if (bucket in waveform.indices) {
                        val half = max(1.dp.toPx(), waveform[bucket] / 100f * size.height * 0.45f)
                        drawLine(
                            Color.White.copy(alpha = 0.55f),
                            Offset(x, size.height / 2 - half),
                            Offset(x, size.height / 2 + half),
                            2.dp.toPx(),
                            StrokeCap.Round,
                        )
                    }
                    x += step
                }
            }
        }

        // Fades drawn as slopes over the clip, and on the selected one two handles to drag them.
        if (track.type.isAudio || onFade != null) {
            val inPx = clip.fadeInUs * pxPerUs - hidden
            val outPx = (clip.durationUs - clip.fadeOutUs) * pxPerUs - hidden
            val fullPx = clip.durationUs * pxPerUs - hidden
            if (clip.fadeInUs > 0 || clip.fadeOutUs > 0) {
                Canvas(Modifier.fillMaxSize()) {
                    val shade = Color.Black.copy(alpha = 0.35f)
                    if (clip.fadeInUs > 0) {
                        val path = androidx.compose.ui.graphics.Path().apply {
                            moveTo(-hidden, 0f); lineTo(inPx, 0f); lineTo(-hidden, size.height); close()
                        }
                        drawPath(path, shade)
                        drawLine(Color.White, Offset(-hidden, size.height), Offset(inPx, 0f), 1.5.dp.toPx())
                    }
                    if (clip.fadeOutUs > 0) {
                        val path = androidx.compose.ui.graphics.Path().apply {
                            moveTo(outPx, 0f); lineTo(fullPx, 0f); lineTo(fullPx, size.height); close()
                        }
                        drawPath(path, shade)
                        drawLine(Color.White, Offset(outPx, 0f), Offset(fullPx, size.height), 1.5.dp.toPx())
                    }
                }
            }
            if (onFade != null) {
                val fade by rememberUpdatedState(onFade)
                val knob = 22.dp
                val knobPx = with(density) { knob.toPx() }
                listOf(true, false).forEach { startEdge ->
                    // Kept clear of the trim handle that sits on the clip's edge.
                    val inset = with(density) { 30.dp.toPx() }
                    val x = if (startEdge) inPx + inset else outPx - inset
                    val base = if (startEdge) clip.fadeInUs else clip.fadeOutUs
                    Box(
                        Modifier
                            .offset { IntOffset((x - knobPx / 2).roundToInt().coerceIn(0, max(0, (widthPx - knobPx).roundToInt())), 0) }
                            .size(knob)
                            .clip(CircleShape)
                            .background(MpColors.VioletLight)
                            .border(1.dp, Color.White, CircleShape)
                            .testTag("fade-${if (startEdge) "in" else "out"}")
                            .pointerInput(clip.id, startEdge, base) {
                                var total = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { total = 0f },
                                    onDragEnd = { fade?.invoke(startEdge, 0, true) },
                                    onDragCancel = { fade?.invoke(startEdge, 0, true) },
                                ) { change, amount ->
                                    change.consume()
                                    total += amount
                                    val deltaUs = (total / pxPerUs).toLong()
                                    val next = (if (startEdge) base + deltaUs else base - deltaUs).coerceIn(0, clip.durationUs)
                                    fade?.invoke(startEdge, next, false)
                                }
                            },
                    )
                }
            }
        }

        clipLabelColor(clip.label)?.let { mark ->
            Box(Modifier.align(Alignment.TopStart).fillMaxWidth().height(4.dp).background(mark).testTag("clip-label-${clip.label}"))
        }

        // The label follows the visible part of the clip, clear of the track header.
        val labelStart = with(density) { max(0f, HeaderWidth.toPx() - visibleLeft).toDp() }
        Text(
            text = if (named) name else "\u2066${TimeFormat.precise(clip.durationUs)}\u2069",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(if (named) Alignment.CenterStart else Alignment.BottomStart)
                .padding(start = labelStart + 6.dp, end = 4.dp, bottom = 2.dp)
                .background(if (named) Color.Transparent else Color(0x99000000), RoundedCornerShape(4.dp))
                .padding(horizontal = 2.dp),
        )
    }
}

/** The button where two clips meet; filled once a change has been chosen there. */
@Composable
private fun CutButton(index: Int, edge: Float, set: Boolean, onClick: () -> Unit) {
    val half = with(LocalDensity.current) { CutTouch.toPx() / 2 }
    val description = stringResource(if (set) R.string.timeline_cut_set else R.string.timeline_cut_add)
    Box(
        Modifier
            .offset { IntOffset((edge - half).roundToInt(), 0) }
            .width(CutTouch)
            .fillMaxHeight()
            .clickable(onClick = onClick)
            .testTag("cut-$index")
            .semantics {
                contentDescription = description
                selected = set
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(CutCircle)
                .background(if (set) MpColors.VioletLight else MpColors.Background, CircleShape)
                .border(1.5.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                MpIcons.Transition,
                contentDescription = null,
                tint = if (set) MpColors.Background else Color.White,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun TrimHandle(
    clipId: String,
    startEdge: Boolean,
    edge: Float,
    pxPerUs: Float,
    snapUs: Long,
    actions: TimelineActions,
    onTap: (Float) -> Unit,
) {
    val density = LocalDensity.current
    val tap by rememberUpdatedState(onTap)
    val scale by rememberUpdatedState(pxPerUs)
    val threshold by rememberUpdatedState(snapUs)
    val current by rememberUpdatedState(actions)
    // The touch area leans outwards so short clips keep a reachable body.
    val inward = with(density) { HandleBar.toPx() }
    val touch = with(density) { HandleTouch.toPx() }
    val x = if (startEdge) edge - (touch - inward) else edge - inward
    val left by rememberUpdatedState(x)
    Box(
        Modifier
            .offset { IntOffset(x.roundToInt(), 0) }
            .width(HandleTouch)
            .fillMaxHeight()
            .testTag(if (startEdge) "trim-start" else "trim-end")
            .pointerInput(clipId, startEdge) { detectTapGestures { tap(left + it.x) } }
            .pointerInput(clipId, startEdge) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = { current.onGestureEnd() },
                    onDragCancel = { current.onGestureEnd() },
                ) { change, amount ->
                    change.consume()
                    total += amount
                    current.onTrim(clipId, startEdge, (total / scale).toLong(), threshold)
                }
            },
    ) {
        Box(
            Modifier
                .align(if (startEdge) Alignment.CenterEnd else Alignment.CenterStart)
                .width(HandleBar)
                .fillMaxHeight()
                .background(MpColors.VioletLight, RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(width = 2.dp, height = 18.dp).background(MpColors.Background))
        }
    }
}

@Composable
private fun TrackHeader(track: Track, actions: TimelineActions, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    val label = stringResource(trackLabel(track.type))
    val description = stringResource(R.string.track_options, label)
    Box(
        modifier
            .width(HeaderWidth)
            .height(LaneHeight)
            .padding(vertical = 2.dp)
            .background(MpColors.Background.copy(alpha = 0.88f))
            .clickable { open = true }
            .testTag("header-${track.type.name}")
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(trackIcon(track.type), contentDescription = null, tint = MpColors.OnSurface, modifier = Modifier.size(20.dp))
        if (track.locked) Badge(MpIcons.Lock, Modifier.align(Alignment.TopEnd))
        val picture = !track.type.isAudio && track.type != TrackType.VIDEO
        if (track.muted) Badge(if (picture) MpIcons.EyeOff else MpIcons.Mute, Modifier.align(Alignment.BottomEnd))
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(
                            when {
                                picture && track.muted -> R.string.track_show
                                picture -> R.string.track_hide
                                track.muted -> R.string.track_unmute
                                else -> R.string.track_mute
                            },
                        ),
                    )
                },
                leadingIcon = {
                    Icon(if (!picture) MpIcons.Mute else if (track.muted) MpIcons.Eye else MpIcons.EyeOff, contentDescription = null)
                },
                onClick = {
                    open = false
                    actions.onToggleMute(track.id)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(if (track.locked) R.string.track_unlock else R.string.track_lock)) },
                leadingIcon = { Icon(if (track.locked) MpIcons.Unlock else MpIcons.Lock, contentDescription = null) },
                onClick = {
                    open = false
                    actions.onToggleLock(track.id)
                },
            )
        }
    }
}

@Composable
private fun Badge(icon: ImageVector, modifier: Modifier) {
    Icon(icon, contentDescription = null, tint = MpColors.Warning, modifier = modifier.size(14.dp))
}

private fun laneColor(type: TrackType): Color = when (type) {
    TrackType.VIDEO -> MpColors.TrackVideo
    TrackType.GRAPHIC -> MpColors.TrackGraphic
    TrackType.TEXT -> MpColors.TrackText
    TrackType.MUSIC -> MpColors.TrackMusic
    TrackType.SFX -> MpColors.TrackSfx
    TrackType.VOICE -> MpColors.TrackVoice
    TrackType.TACTIC -> MpColors.TrackTactic
    TrackType.OVERLAY -> MpColors.TrackOverlay
    TrackType.ADJUST -> MpColors.TrackAdjust
}

private fun trackIcon(type: TrackType): ImageVector = when (type) {
    TrackType.VIDEO -> MpIcons.Video
    TrackType.GRAPHIC -> MpIcons.Ball
    TrackType.TEXT -> MpIcons.Text
    TrackType.MUSIC -> MpIcons.Music
    TrackType.SFX -> MpIcons.Sfx
    TrackType.VOICE -> MpIcons.Mic
    TrackType.TACTIC -> MpIcons.Tactics
    TrackType.OVERLAY -> MpIcons.Pip
    TrackType.ADJUST -> MpIcons.Adjust
}

/** What a graphic on the timeline is called: its kind of design. */
private fun graphicKind(spec: GraphicSpec): Int = when (GraphicCatalog.byId(spec.template)?.category) {
    GraphicCategory.SCORE -> R.string.fb_cat_score
    GraphicCategory.EVENT -> R.string.fb_cat_event
    GraphicCategory.PLAYER -> R.string.fb_cat_player
    GraphicCategory.STATS -> R.string.fb_cat_stats
    GraphicCategory.LINEUP -> R.string.fb_cat_lineup
    GraphicCategory.TRANSITION -> R.string.fb_cat_transition
    GraphicCategory.TITLE -> R.string.fb_cat_title
    GraphicCategory.CINEMATIC -> R.string.fb_cat_cinematic
    GraphicCategory.STICKER -> R.string.fb_cat_sticker
    GraphicCategory.LOWER_THIRD -> R.string.fb_cat_lower_third
    GraphicCategory.PROMO -> R.string.fb_cat_promo
    GraphicCategory.END_SCREEN -> R.string.fb_cat_end_screen
    GraphicCategory.MEME -> R.string.fb_cat_meme
    GraphicCategory.QR -> R.string.fb_cat_qr
    GraphicCategory.EMOJI -> R.string.fb_cat_emoji
    GraphicCategory.TIMER -> R.string.fb_cat_timer
    GraphicCategory.INTRO -> R.string.fb_cat_intro
    null -> R.string.track_graphic
}

private fun trackLabel(type: TrackType): Int = when (type) {
    TrackType.VIDEO -> R.string.track_main
    TrackType.GRAPHIC -> R.string.track_graphic
    TrackType.TEXT -> R.string.track_text
    TrackType.MUSIC -> R.string.track_music
    TrackType.SFX -> R.string.track_sfx
    TrackType.VOICE -> R.string.track_voice
    TrackType.TACTIC -> R.string.track_tactic
    TrackType.OVERLAY -> R.string.track_overlay
    TrackType.ADJUST -> R.string.track_adjust
}

@Composable
private fun verseName(verse: VerseRef): String {
    val surah = SURAHS[verse.surah - 1]
    val name = if (LocalConfiguration.current.locales[0].language == "ar") surah.arabic else surah.english
    return if (verse.ayah == 0) {
        stringResource(R.string.quran_basmala_name)
    } else {
        stringResource(R.string.quran_ayah_name, name, verse.ayah)
    }
}
