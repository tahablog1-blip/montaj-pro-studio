package com.montajpro.feature.football

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.montajpro.core.export.FrameSize
import com.montajpro.core.graphics.GraphicEngine
import com.montajpro.core.graphics.GraphicSpec
import com.montajpro.core.graphics.MatchIdentity
import com.montajpro.core.graphics.Scene
import com.montajpro.rendering.GraphicRenderer
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** At most two previews are drawn at once, so a screen full of them leaves the app responsive. */
private val drawing = Dispatchers.Default.limitedParallelism(2)

private const val FRAME_MS = 70L

/** The empty moment between two loops, so that the way in can be seen starting. */
private const val REST_US = 450_000L

/** The pixel size of a preview whose longer side is [longSide]. */
internal fun previewSize(aspect: Float, longSide: Int): FrameSize = if (aspect >= 1f) {
    FrameSize(longSide, (longSide / aspect).roundToInt().coerceAtLeast(2))
} else {
    FrameSize((longSide * aspect).roundToInt().coerceAtLeast(2), longSide)
}

/** Draws into two bitmaps by turns, and only when the picture would change. */
private class Frames(size: FrameSize) {
    private val bitmaps = Array(2) { Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888) }
    private var next = 0
    private var last: Scene? = null

    fun draw(renderer: GraphicRenderer, scene: Scene): ImageBitmap? {
        if (scene == last) return null
        last = scene
        val bitmap = bitmaps[next]
        next = 1 - next
        renderer.draw(bitmap, listOf(scene))
        return bitmap.asImageBitmap()
    }
}

/**
 * A design moving on a picture, exactly as the video will show it: the same engine and the same
 * drawing as preview and export.
 *
 * @param stillAtUs when not null, one still instant is shown instead of the movement.
 * @param startSettled the movement begins with the design already in place, so that a thumbnail shows
 * it at once; it then leaves and comes in again.
 */
@Composable
fun GraphicPreview(
    spec: GraphicSpec,
    match: MatchIdentity,
    durationUs: Long,
    size: FrameSize,
    renderer: GraphicRenderer,
    background: ImageBitmap?,
    description: String,
    modifier: Modifier = Modifier,
    stillAtUs: Long? = null,
    startSettled: Boolean = false,
) {
    var frame by remember(size) { mutableStateOf<ImageBitmap?>(null) }
    val frames = remember(size) { Frames(size) }
    val currentSpec by rememberUpdatedState(spec)
    val currentMatch by rememberUpdatedState(match)
    val currentDuration by rememberUpdatedState(durationUs)
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    LaunchedEffect(size, renderer, stillAtUs, lifecycle) {
        // Not drawn while the app is out of sight.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val started = System.nanoTime()
            while (true) {
                val length = currentDuration.coerceAtLeast(1)
                val ahead = if (startSettled) length / 2 else 0L
                val time = stillAtUs ?: (((System.nanoTime() - started) / 1000 + ahead) % (length + REST_US))
                val drawn = withContext(drawing) {
                    val scene =
                        GraphicEngine.scene(currentSpec, currentMatch, size.width, size.height, time, length)
                    frames.draw(renderer, scene)
                }
                if (drawn != null) frame = drawn
                delay(FRAME_MS)
            }
        }
    }

    Box(modifier.clipToBounds().semantics { contentDescription = description }) {
        PreviewGround(background)
        // Each frame is wrapped anew, so Compose draws it even when the bitmap underneath is reused.
        frame?.let { Image(it, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
    }
}

/** The video under the playhead, or a plain pitch when there is none yet. */
@Composable
private fun PreviewGround(background: ImageBitmap?) {
    if (background != null) {
        Image(background, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        return
    }
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF14251C), Color(0xFF0B120F))))
        val line = Color(0x22FFFFFF)
        drawCircle(line, size.minDimension * 0.22f, center, style = Stroke(2f))
        drawLine(line, Offset(center.x, 0f), Offset(center.x, size.height), 2f)
        drawRect(
            line,
            topLeft = Offset(size.width * 0.05f, size.height * 0.07f),
            size = Size(size.width * 0.9f, size.height * 0.86f),
            style = Stroke(2f),
        )
    }
}
