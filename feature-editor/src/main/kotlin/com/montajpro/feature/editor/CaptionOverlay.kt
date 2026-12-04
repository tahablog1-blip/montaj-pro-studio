package com.montajpro.feature.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.montajpro.core.export.FrameSize
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.rendering.DrawnText
import com.montajpro.rendering.TextRenderer
import com.montajpro.ui.MpColors

/**
 * The caption being worked on; [clipId] is null for one that has not been added yet, which the
 * player therefore cannot show.
 */
internal data class CaptionOnStage(val clipId: String?, val text: String, val style: TextStyleSpec)

/**
 * Lies exactly over the picture: outlines the caption, lets one finger move it and two fingers
 * resize and turn it, and draws a caption that is still being written.
 *
 * @param frame the size of the preview's picture, which captions are measured and drawn against.
 */
@Composable
internal fun CaptionOverlay(
    caption: CaptionOnStage,
    frame: FrameSize,
    renderer: TextRenderer,
    onTransform: (base: TextStyleSpec, dx: Float, dy: Float, zoom: Float, turnDegrees: Float) -> Unit,
    onTransformEnd: () -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val style by rememberUpdatedState(caption.style)
    val transform by rememberUpdatedState(onTransform)
    val end by rememberUpdatedState(onTransformEnd)
    val tap by rememberUpdatedState(onTap)

    // A picture is not mirrored for Arabic, so neither is anything placed over it.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            modifier
                .testTag("caption-stage")
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var pan = Offset.Zero
                        var zoom = 1f
                        var turn = 0f
                        var base: TextStyleSpec? = null
                        while (true) {
                            val event = awaitPointerEvent()
                            val fingers = event.changes.count { it.pressed }
                            if (fingers == 0) break
                            pan += event.calculatePan()
                            zoom *= event.calculateZoom()
                            turn += event.calculateRotation()
                            if (base == null && (pan.getDistance() > viewConfiguration.touchSlop || fingers > 1)) {
                                base = style
                            }
                            base?.let { from ->
                                transform(from, pan.x / size.width, pan.y / size.height, zoom, turn)
                                event.changes.forEach { it.consume() }
                            }
                        }
                        if (base == null) tap() else end()
                    }
                },
        ) {
            val scale = constraints.maxWidth.toFloat() / frame.width
            if (caption.clipId == null && caption.text.isNotBlank()) {
                val drawn = remember(caption.text, caption.style, frame) {
                    Bitmap.createBitmap(frame.width, frame.height, Bitmap.Config.ARGB_8888).also {
                        renderer.draw(it, listOf(DrawnText(caption.text, caption.style)))
                    }
                }
                Image(
                    drawn.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (caption.text.isNotBlank()) {
                val block = remember(caption.text, caption.style, frame) {
                    renderer.measure(caption.text, caption.style, frame.width, frame.height)
                }
                Box(Modifier.fillMaxSize()) {
                    Canvas(Modifier.fillMaxSize()) {
                        val centre = Offset(
                            size.width * caption.style.posXPermille / 1000f,
                            size.height * caption.style.posYPermille / 1000f,
                        )
                        val margin = 6.dp.toPx()
                        val box = Size(block.width * scale + margin * 2, block.height * scale + margin * 2)
                        val corner = Offset(centre.x - box.width / 2, centre.y - box.height / 2)
                        val dashes = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx()))
                        rotate(caption.style.rotationDegrees.toFloat(), centre) {
                            // Dark under light, so that the outline shows on any footage.
                            drawRect(Color.Black, corner, box, alpha = 0.5f, style = Stroke(3.dp.toPx()))
                            drawRect(
                                MpColors.VioletLight,
                                corner,
                                box,
                                style = Stroke(1.5.dp.toPx(), pathEffect = dashes),
                            )
                        }
                    }
                }
            }
        }
    }
}
