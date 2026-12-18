package com.montajpro.feature.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.montajpro.core.model.FreehandMask
import com.montajpro.ui.MpColors
import com.montajpro.ui.R

/**
 * A frame-shaped pad: the user draws a closed outline with a finger, and on release it becomes the
 * mask's points. The preview above shows the result while the pad shows the outline.
 */
@Composable
internal fun FreehandPad(points: List<Int>, aspect: Float, onDrawn: (List<Int>) -> Unit) {
    val stroke = remember { mutableStateListOf<Offset>() }
    val shape = RoundedCornerShape(8.dp)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .heightIn(max = 260.dp)
                .aspectRatio(aspect.coerceIn(0.3f, 3f), matchHeightConstraintsFirst = aspect < 1f)
                .background(MpColors.Surface, shape)
                .border(1.dp, MpColors.Muted.copy(alpha = 0.5f), shape)
                .testTag("matte-freehand-pad")
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { stroke.clear(); stroke += it },
                        onDrag = { change, _ -> stroke += change.position },
                        onDragEnd = {
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val outline = FreehandMask.outline(stroke.map { it.x / w * 100f to it.y / h * 100f })
                            stroke.clear()
                            if (outline.isNotEmpty()) onDrawn(outline)
                        },
                        onDragCancel = { stroke.clear() },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            val accent = MpColors.VioletLight
            Canvas(Modifier.matchParentSize()) {
                if (stroke.size > 1) {
                    val path = Path().apply {
                        moveTo(stroke[0].x, stroke[0].y)
                        stroke.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    drawPath(path, accent, style = Stroke(width = 3.dp.toPx()))
                } else if (points.size >= 6) {
                    val path = Path().apply {
                        for (i in 0 until points.size / 2) {
                            val x = points[2 * i] / 100f * size.width
                            val y = points[2 * i + 1] / 100f * size.height
                            if (i == 0) moveTo(x, y) else lineTo(x, y)
                        }
                        close()
                    }
                    drawPath(path, accent.copy(alpha = 0.25f))
                    drawPath(path, accent, style = Stroke(width = 2.dp.toPx()))
                }
            }
            if (points.isEmpty() && stroke.isEmpty()) {
                Text(
                    stringResource(R.string.matte_freehand_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MpColors.Muted,
                )
            }
        }
    }
}
