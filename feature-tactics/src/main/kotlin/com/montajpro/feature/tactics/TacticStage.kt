@file:androidx.annotation.OptIn(
    androidx.media3.common.util.UnstableApi::class,
    androidx.media3.common.util.ExperimentalApi::class,
)

package com.montajpro.feature.tactics

import com.montajpro.core.tactics.TacticGeometry
import com.montajpro.core.tactics.TacticArrange
import com.montajpro.core.tactics.GridStep
import android.graphics.Bitmap
import android.view.SurfaceView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.montajpro.core.graphics.Scene
import com.montajpro.core.tactics.HandleRole
import com.montajpro.core.tactics.Placement
import com.montajpro.core.tactics.TacticEditing
import com.montajpro.core.tactics.TacticEngine
import com.montajpro.core.tactics.TacticHandle
import com.montajpro.core.tactics.TacticLinking
import com.montajpro.core.tactics.TacticShot
import com.montajpro.core.tactics.placement
import com.montajpro.core.tactics.through
import com.montajpro.core.tracking.LiveFollow
import com.montajpro.feature.editor.PreviewSurface
import com.montajpro.rendering.GraphicRenderer
import com.montajpro.ui.MpColors
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext

/** How long after the picture stops the lens takes its still. */
private const val STILL_AFTER_MS = 150L

/** The drawing over the picture is no finer than this across its short side. */
private const val OVERLAY_SHORT_SIDE = 720

/** How far from a handle a finger still takes hold of it, and how near an element counts as on it. */
private val HandleReach = 24.dp
private val TouchSlop = 14.dp

/** An element that is only being drawn is given this much time, which only its movement looks at. */
private const val DRAFT_US = 4_000_000L

/** The video, the tactical drawing over it, and the handles of the element being changed. */
@Composable
internal fun TacticStage(viewModel: TacticStudioViewModel, state: StudioUiState, modifier: Modifier = Modifier) {
    val player by viewModel.preview.player.collectAsStateWithLifecycle()
    val position by viewModel.preview.positionUs.collectAsStateWithLifecycle()
    val playing by viewModel.preview.isPlaying.collectAsStateWithLifecycle()
    val frame = state.frame

    // The picture is never mirrored, in any language.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier.background(Color.Black).clipToBounds(), contentAlignment = Alignment.Center) {
            val ratio = frame.width.toFloat() / frame.height
            val width = if (maxWidth / maxHeight > ratio) maxHeight * ratio else maxWidth
            val height = if (maxWidth / maxHeight > ratio) maxHeight else maxWidth / ratio
            val density = LocalDensity.current
            val widthPx = with(density) { width.toPx() }
            val heightPx = with(density) { height.toPx() }

            Box(Modifier.size(width, height).testTag("tactics-stage")) {
                var surface by remember { mutableStateOf<SurfaceView?>(null) }
                // Turning the phone lays the screen out anew, and a stopped player leaves the new
                // surface black until it is asked for the frame again.
                PreviewSurface(player, frame, Modifier.fillMaxSize(), viewModel.preview::redrawFrame) { surface = it }

                // While a player is being chosen, a lens above the finger shows what is under it.
                val picking = state.following as? Following.Picking
                var lens by remember { mutableStateOf<Offset?>(null) }
                var still by remember { mutableStateOf<ImageBitmap?>(null) }
                // A tool put down by one touch aims with the lens too.
                val placing = picking == null && state.linking == null &&
                    state.armed?.placement.let { it == Placement.TAP || it == Placement.POINTS }
                val choosing = picking != null || placing
                LaunchedEffect(choosing, position, surface) {
                    still = null
                    if (placing) viewModel.readLens()
                    val view = surface ?: return@LaunchedEffect
                    if (!choosing) return@LaunchedEffect
                    // Give the stopped picture a moment to reach the surface.
                    delay(STILL_AFTER_MS)
                    still = stillOf(view)
                }
                val pickingNow by rememberUpdatedState(choosing)

                val shots = shots(state, position, playing)
                Overlay(shots, widthPx, heightPx, viewModel.renderer, Modifier.fillMaxSize())
                if (state.guides) Guides(Modifier.fillMaxSize())
                if (state.grid != GridStep.OFF) GridLines(state.grid, frame.width, frame.height, Modifier.fillMaxSize())
                (state.following as? Following.Picking)?.let { Spots(it, Modifier.fillMaxSize()) }
                (state.following as? Following.Working)?.live?.let { LiveRings(it, Modifier.fillMaxSize()) }
                if (!playing) Marks(viewModel, state, position, Modifier.fillMaxSize())
                val framed = picking?.picture ?: state.lens?.takeIf { placing && it.atUs == position }?.picture
                Loupe(lens, still, framed, picking?.spotted.orEmpty(), Modifier.fillMaxSize())

                val reach = with(density) { HandleReach.toPx() }
                val slop = with(density) { TouchSlop.toPx() }
                val currentWidth by rememberUpdatedState(widthPx)
                val currentHeight by rememberUpdatedState(heightPx)
                Box(
                    Modifier
                        .fillMaxSize()
                        .testTag("tactics-touch")
                        .pointerInput(viewModel) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                val w = currentWidth
                                val h = currentHeight
                                if (w <= 0f || h <= 0f) return@awaitEachGesture
                                val start = down.position
                                if (pickingNow) lens = start
                                viewModel.touchStart(
                                    start.x / w, start.y / h, reach / w, reach / h,
                                    viewModel.designUnits(slop, minOf(w, h)),
                                )
                                down.consume()
                                var moved = false
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || event.changes.any { it.id != down.id && it.pressed }) {
                                        lens = null
                                        viewModel.touchCancel()
                                        break
                                    }
                                    if (!change.pressed) {
                                        lens = null
                                        change.consume()
                                        viewModel.touchEnd(moved)
                                        break
                                    }
                                    if (pickingNow) {
                                        // The lens follows the finger, and the choice or the place with it.
                                        lens = change.position
                                        viewModel.touchDrag(change.position.x / w, change.position.y / h)
                                        change.consume()
                                        continue
                                    }
                                    if (!moved &&
                                        (change.position - start).getDistance() > viewConfiguration.touchSlop
                                    ) {
                                        moved = true
                                    }
                                    if (moved) {
                                        viewModel.touchDrag(change.position.x / w, change.position.y / h)
                                        change.consume()
                                    }
                                }
                            }
                        },
                )
            }
        }
    }
}

/**
 * What to draw now. While the film is stopped, elements stand complete so that they can be seen and
 * adjusted; while it plays they arrive, move and leave exactly as in the exported video.
 */
private fun shots(state: StudioUiState, positionUs: Long, playing: Boolean): List<TacticShot> {
    val shots = state.cues
        .filter { positionUs >= it.startUs && positionUs < it.endUs }
        .mapTo(ArrayList()) { TacticShot(it.spec, positionUs - it.startUs, it.endUs - it.startUs, settled = !playing) }
    val frame = state.frame
    val draft = state.stroke ?: state.armed?.through(state.points, frame.width, frame.height)
    if (draft != null) shots.add(TacticShot(draft, 0, DRAFT_US, settled = true))
    return shots
}

/** Draws into two bitmaps by turns, and only when the picture would change. */
private class Frames(width: Int, height: Int) {
    private val bitmaps = Array(2) { Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888) }
    private var next = 0
    private var last: Scene? = null

    fun draw(renderer: GraphicRenderer, shots: List<TacticShot>): ImageBitmap? {
        val bitmap = bitmaps[next]
        val scene = TacticEngine.scene(shots, bitmap.width, bitmap.height)
        if (scene == last) return null
        last = scene
        next = 1 - next
        renderer.draw(bitmap, listOf(scene))
        return bitmap.asImageBitmap()
    }
}

/** The same engine and the same drawing as the export, at the size the picture is shown. */
@Composable
private fun Overlay(
    shots: List<TacticShot>,
    widthPx: Float,
    heightPx: Float,
    renderer: GraphicRenderer,
    modifier: Modifier,
) {
    val short = minOf(widthPx, heightPx)
    if (short < 2f) return
    val shrink = minOf(1f, OVERLAY_SHORT_SIDE / short)
    val width = (widthPx * shrink).roundToInt().coerceAtLeast(2)
    val height = (heightPx * shrink).roundToInt().coerceAtLeast(2)
    val frames = remember(width, height) { Frames(width, height) }
    var picture by remember(width, height) { mutableStateOf<ImageBitmap?>(null) }
    val latest by rememberUpdatedState(shots)

    LaunchedEffect(frames, renderer) {
        // When drawing falls behind, only the newest moment is drawn.
        snapshotFlow { latest }.conflate().collect { now ->
            val drawn = withContext(Dispatchers.Default) { frames.draw(renderer, now) }
            if (drawn != null) picture = drawn
        }
    }
    picture?.let { Image(it, contentDescription = null, modifier, contentScale = ContentScale.FillBounds) }
}

/** Handles of the selected element, and the points touched for a new one. */
@Composable
private fun Marks(viewModel: TacticStudioViewModel, state: StudioUiState, positionUs: Long, modifier: Modifier) {
    val selected = state.selected
    val local = selected?.let { viewModel.localUs(it.clip, positionUs) }
    val handles: List<TacticHandle> =
        if (state.linking == null && selected != null && local != null && !selected.track.muted && !selected.track.locked) {
            // An element placed by one point is simply dragged: a mark in its middle would hide it.
            val onePoint = selected.spec.kind.maxPoints == 1
            TacticEditing.handles(selected.spec, local, state.frame.width, state.frame.height)
                .filterNot { onePoint && it.role == HandleRole.POINT }
        } else {
            emptyList()
        }
    // Players already chosen for a line, an area or an arrow between them.
    val chosen = state.linking?.ids.orEmpty().mapNotNull { id ->
        val element = state.elements.firstOrNull { it.clip.id == id } ?: return@mapNotNull null
        val at = viewModel.localUs(element.clip, positionUs) ?: return@mapNotNull null
        TacticLinking.anchor(element.spec, at)
    }
    // The bounds of every element chosen together, so the group can be seen at a glance.
    val grouped = state.grouped.mapNotNull { element ->
        val at = viewModel.localUs(element.clip, positionUs) ?: return@mapNotNull null
        val points = TacticGeometry.pointsAt(element.spec, at)
        val xs = points.filterIndexed { i, _ -> i % 2 == 0 }
        val ys = points.filterIndexed { i, _ -> i % 2 == 1 }
        floatArrayOf(xs.min(), ys.min(), xs.max(), ys.max())
    }
    Canvas(modifier) {
        val pad = 16.dp.toPx()
        val dash = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx()))
        grouped.forEach { (l, t, r, b) ->
            val topLeft = Offset(l * size.width - pad, t * size.height - pad)
            val box = androidx.compose.ui.geometry.Size((r - l) * size.width + 2 * pad, (b - t) * size.height + 2 * pad)
            drawRect(Color.Black.copy(alpha = 0.5f), topLeft, box, style = Stroke(4.dp.toPx()))
            drawRect(MpColors.VioletLight, topLeft, box, style = Stroke(2.dp.toPx(), pathEffect = dash))
        }
        chosen.forEachIndexed { index, (x, y) ->
            val centre = Offset(x * size.width, y * size.height)
            drawCircle(Color.Black.copy(alpha = 0.45f), 17.dp.toPx(), centre, style = Stroke(5.dp.toPx()))
            drawCircle(MpColors.Success, 17.dp.toPx(), centre, style = Stroke(3.dp.toPx()))
            drawCircle(MpColors.Success, 5.dp.toPx(), centre)
            if (index > 0) {
                val (px, py) = chosen[index - 1]
                drawLine(
                    MpColors.Success,
                    Offset(px * size.width, py * size.height),
                    centre,
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())),
                )
            }
        }
        val radius = 7.dp.toPx()
        fun mark(x: Float, y: Float, colour: Color) {
            val centre = Offset(x * size.width, y * size.height)
            drawCircle(Color.Black.copy(alpha = 0.45f), radius + 2.dp.toPx(), centre)
            drawCircle(Color.White, radius, centre)
            drawCircle(colour, radius - 2.5.dp.toPx(), centre)
        }
        handles.forEach { handle ->
            mark(
                handle.x,
                handle.y,
                when (handle.role) {
                    HandleRole.POINT -> MpColors.Violet
                    HandleRole.BEND -> MpColors.Blue
                    HandleRole.SIZE -> MpColors.VioletLight
                    HandleRole.DIRECTION -> MpColors.Success
                },
            )
        }
        val points = state.points.chunked(2)
        points.zipWithNext().forEach { (from, to) ->
            drawLine(
                Color.White,
                Offset(from[0] * size.width, from[1] * size.height),
                Offset(to[0] * size.width, to[1] * size.height),
                strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())),
            )
        }
        points.forEach { mark(it[0], it[1], MpColors.Violet) }
        if (state.armed != null) {
            drawRect(MpColors.VioletLight, style = Stroke(2.dp.toPx()))
        }
    }
}

/** Thirds and the middle lines, faint, to place things by. */
@Composable
private fun Guides(modifier: Modifier) {
    Canvas(modifier.testTag("tactics-guides")) {
        val line = 1.dp.toPx()
        val faint = Color.White.copy(alpha = 0.35f)
        val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))
        for (part in listOf(1f / 3, 2f / 3)) {
            drawLine(faint, Offset(size.width * part, 0f), Offset(size.width * part, size.height), line)
            drawLine(faint, Offset(0f, size.height * part), Offset(size.width, size.height * part), line)
        }
        val middle = Color.White.copy(alpha = 0.5f)
        drawLine(middle, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), line, pathEffect = dash)
        drawLine(middle, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), line, pathEffect = dash)
    }
}

/** Colours of the two sides found on the frame, and of a kit that fits neither. */
private val SideColours = listOf(Color(0xFF3A86FF), Color(0xFFE5383B), Color(0xFFB0B4C0))

/** Each one being followed, ringed where the following has got to, so the ring runs with him. */
@Composable
private fun LiveRings(live: LiveFollow, modifier: Modifier) {
    val beat by rememberInfiniteTransition(label = "live").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "beat",
    )
    Canvas(modifier.testTag("tactics-live")) {
        val line = 2.5.dp.toPx()
        for (place in live.places) {
            place ?: continue
            val head = Offset(place.head.x * size.width, place.head.y * size.height)
            val feet = Offset(place.feet.x * size.width, place.feet.y * size.height)
            val width = maxOf((feet - head).getDistance() * 0.5f, 14.dp.toPx())
            val oval = androidx.compose.ui.geometry.Size(width, width * 0.36f)
            val corner = Offset(feet.x - width / 2, feet.y - width * 0.18f)
            drawOval(Color.Black.copy(alpha = 0.45f), corner, oval, style = Stroke(line * 2.2f))
            drawOval(LiveColour, corner, oval, style = Stroke(line))
            // A wave that spreads out from the ring and fades, so the one being followed stands out.
            val grow = 1f + 0.7f * beat
            val wave = androidx.compose.ui.geometry.Size(width * grow, width * 0.36f * grow)
            drawOval(
                LiveColour.copy(alpha = 1f - beat),
                Offset(feet.x - wave.width / 2, feet.y - wave.height / 2),
                wave,
                style = Stroke(line * (1f - 0.5f * beat)),
            )
        }
    }
}

private val LiveColour = Color.White

/** The players and the ball found on the frame, marked so that a touch can choose one. */
@Composable
private fun Spots(picking: Following.Picking, modifier: Modifier) {
    if (picking.spotted.isEmpty()) return
    Canvas(modifier.testTag("tactics-spots")) {
        val line = 2.dp.toPx()
        for (spot in picking.spotted) {
            val head = Offset(spot.head.x * size.width, spot.head.y * size.height)
            val feet = Offset(spot.feet.x * size.width, spot.feet.y * size.height)
            if (spot.ball) {
                val r = maxOf(7.dp.toPx(), (feet - head).getDistance())
                drawCircle(Color.Black.copy(alpha = 0.5f), r + line, feet, style = Stroke(line * 2))
                drawCircle(Color(0xFFFFD60A), r, feet, style = Stroke(line))
                continue
            }
            val colour = SideColours[if (spot.team in 0..1) spot.team else 2]
            val tall = (feet - head).getDistance()
            val width = maxOf(tall * 0.42f, 10.dp.toPx())
            drawOval(
                colour,
                topLeft = Offset(feet.x - width / 2, feet.y - width * 0.18f),
                size = androidx.compose.ui.geometry.Size(width, width * 0.36f),
                style = Stroke(line),
            )
            drawCircle(colour, 3.dp.toPx(), Offset(head.x, head.y - 4.dp.toPx()))
        }
    }
}

/** The grid that moved elements snap to: square cells over the whole picture. */
@Composable
private fun GridLines(step: GridStep, width: Int, height: Int, modifier: Modifier) {
    val (cellX, cellY) = TacticArrange.cell(step, width, height)
    Canvas(modifier.testTag("tactics-grid")) {
        if (cellX <= 0f || cellY <= 0f) return@Canvas
        val faint = Color.White.copy(alpha = 0.16f)
        val line = 1.dp.toPx()
        var x = cellX
        while (x < 1f) {
            drawLine(faint, Offset(x * size.width, 0f), Offset(x * size.width, size.height), line)
            x += cellX
        }
        var y = cellY
        while (y < 1f) {
            drawLine(faint, Offset(0f, y * size.height), Offset(size.width, y * size.height), line)
            y += cellY
        }
    }
}
