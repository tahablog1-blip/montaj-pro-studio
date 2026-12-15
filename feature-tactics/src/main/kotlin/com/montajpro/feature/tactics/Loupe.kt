package com.montajpro.feature.tactics

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.montajpro.core.tracking.LensPicture
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.suspendCancellableCoroutine

/** How much larger the lens shows the picture. */
private const val ZOOM = 3f

/** The still for the lens is no larger than this on its long side. */
private const val STILL_LONGEST = 1280

private val LensRadius = 66.dp
private val LensLift = 100.dp

/** The picture on the video's surface as it is now, for the lens; null when it cannot be read. */
internal suspend fun stillOf(view: SurfaceView): ImageBitmap? {
    val holder = view.holder
    if (!holder.surface.isValid) return null
    val frame = holder.surfaceFrame
    if (frame.width() <= 0 || frame.height() <= 0) return null
    val scale = min(1f, STILL_LONGEST / max(frame.width(), frame.height()).toFloat())
    val bitmap = Bitmap.createBitmap(
        max(1, (frame.width() * scale).roundToInt()),
        max(1, (frame.height() * scale).roundToInt()),
        Bitmap.Config.ARGB_8888,
    )
    return suspendCancellableCoroutine { done ->
        try {
            PixelCopy.request(view, bitmap, { result ->
                if (done.isActive) done.resume(if (result == PixelCopy.SUCCESS) bitmap.asImageBitmap() else null)
            }, Handler(Looper.getMainLooper()))
        } catch (e: IllegalArgumentException) {
            if (done.isActive) done.resume(null)
        }
    }
}

/**
 * A round lens above the finger while a player is being chosen. It shows the picture under the
 * finger three times larger, with the players found marked and a cross where the choice falls, so
 * that the finger does not hide the player it is on.
 */
@Composable
internal fun Loupe(at: Offset?, still: ImageBitmap?, picking: Following.Picking?, modifier: Modifier) {
    val picture = picking?.picture
    val image = remember(picture) {
        picture?.let { Bitmap.createBitmap(it.pixels, it.width, it.height, Bitmap.Config.ARGB_8888).asImageBitmap() }
    }
    if (at == null || picking == null) return
    // The frame read from the video comes first; a copy of the screen is only for until it is read.
    val shown = if (picture != null && image != null) "tactics-loupe-picture" else "tactics-loupe-screen"
    Box(modifier.testTag("tactics-loupe")) {
        Canvas(Modifier.fillMaxSize().testTag(shown)) {
            val r = LensRadius.toPx()
            val lift = LensLift.toPx()
            // Above the finger, or below it when there is no room above.
            val y = if (at.y - lift - r >= 0f) at.y - lift else at.y + lift
            val x = if (size.width >= 2 * r) at.x.coerceIn(r, size.width - r) else size.width / 2
            val centre = Offset(x, y)
            val lens = Path().apply { addOval(Rect(centre, r)) }
            drawCircle(Color.Black.copy(alpha = 0.45f), r + 3.dp.toPx(), centre + Offset(0f, 2.dp.toPx()))
            clipPath(lens) {
                drawRect(Color.Black, Offset(centre.x - r, centre.y - r), Size(2 * r, 2 * r))
                if (picture != null && image != null) {
                    frame(image, picture, at, centre)
                } else if (still != null) {
                    piece(still, at, centre, r)
                }
                spots(picking, at, centre)
                cross(centre)
            }
            drawCircle(Color.White, r, centre, style = Stroke(2.dp.toPx()))
        }
    }
}

/**
 * The frame read from the video, laid on the stage as the film shows it (turned, mirrored, grown
 * or moved alike) and then made [ZOOM] times larger about [at], so that the lens shows exactly
 * what is under the finger.
 */
private fun DrawScope.frame(image: ImageBitmap, picture: LensPicture, at: Offset, centre: Offset) {
    val w = size.width
    val h = size.height
    val o = picture.origin
    val a = picture.across
    val d = picture.down
    val place = Matrix()
    // A pixel (u, v) of the frame lands at x = [0,0]u + [1,0]v + [3,0], y = [0,1]u + [1,1]v + [3,1].
    place[0, 0] = ZOOM * w * (a.x - o.x) / picture.width
    place[0, 1] = ZOOM * h * (a.y - o.y) / picture.width
    place[1, 0] = ZOOM * w * (d.x - o.x) / picture.height
    place[1, 1] = ZOOM * h * (d.y - o.y) / picture.height
    place[3, 0] = centre.x + ZOOM * (w * o.x - at.x)
    place[3, 1] = centre.y + ZOOM * (h * o.y - at.y)
    withTransform({ transform(place) }) { drawImage(image) }
}

/** The part of [still] around [at], drawn [ZOOM] times larger into the lens at [centre]. */
private fun DrawScope.piece(still: ImageBitmap, at: Offset, centre: Offset, r: Float) {
    val sx = still.width / size.width
    val sy = still.height / size.height
    val half = r / ZOOM
    // Only the part that lies on the picture; near an edge the rest of the lens stays dark.
    val left = max(0f, at.x - half)
    val top = max(0f, at.y - half)
    val right = min(size.width, at.x + half)
    val bottom = min(size.height, at.y + half)
    if (right <= left || bottom <= top) return
    val srcLeft = (left * sx).roundToInt().coerceIn(0, still.width - 1)
    val srcTop = (top * sy).roundToInt().coerceIn(0, still.height - 1)
    val srcWidth = ((right - left) * sx).roundToInt().coerceIn(1, still.width - srcLeft)
    val srcHeight = ((bottom - top) * sy).roundToInt().coerceIn(1, still.height - srcTop)
    drawImage(
        still,
        srcOffset = IntOffset(srcLeft, srcTop),
        srcSize = IntSize(srcWidth, srcHeight),
        dstOffset = IntOffset(
            (centre.x + (left - at.x) * ZOOM).roundToInt(),
            (centre.y + (top - at.y) * ZOOM).roundToInt(),
        ),
        dstSize = IntSize(((right - left) * ZOOM).roundToInt(), ((bottom - top) * ZOOM).roundToInt()),
    )
}

/** The players found, marked in the lens as they are on the picture. */
private fun DrawScope.spots(picking: Following.Picking, at: Offset, centre: Offset) {
    val line = 2.dp.toPx()
    fun inLens(x: Float, y: Float) = Offset(centre.x + (x * size.width - at.x) * ZOOM, centre.y + (y * size.height - at.y) * ZOOM)
    for (spot in picking.spotted) {
        val head = inLens(spot.head.x, spot.head.y)
        val feet = inLens(spot.feet.x, spot.feet.y)
        if (spot.ball) {
            drawCircle(Color(0xFFFFD60A), max(7.dp.toPx(), (feet - head).getDistance()), feet, style = Stroke(line))
            continue
        }
        val width = (feet - head).getDistance() * 0.42f
        drawOval(
            LoupeSides[if (spot.team in 0..1) spot.team else 2],
            topLeft = Offset(feet.x - width / 2, feet.y - width * 0.18f),
            size = Size(width, width * 0.36f),
            style = Stroke(line),
        )
    }
}

/** A cross with an open middle where the choice falls, clear on grass and on shirts alike. */
private fun DrawScope.cross(centre: Offset) {
    val gap = 5.dp.toPx()
    val arm = 14.dp.toPx()
    for (colour in listOf(Color.Black.copy(alpha = 0.6f) to 4.dp.toPx(), Color.White to 2.dp.toPx())) {
        val (c, w) = colour
        drawLine(c, Offset(centre.x - gap - arm, centre.y), Offset(centre.x - gap, centre.y), w)
        drawLine(c, Offset(centre.x + gap, centre.y), Offset(centre.x + gap + arm, centre.y), w)
        drawLine(c, Offset(centre.x, centre.y - gap - arm), Offset(centre.x, centre.y - gap), w)
        drawLine(c, Offset(centre.x, centre.y + gap), Offset(centre.x, centre.y + gap + arm), w)
    }
}

private val LoupeSides = listOf(Color(0xFF3A86FF), Color(0xFFE5383B), Color(0xFFB0B4C0))
