package com.montajpro.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.montajpro.core.model.Curve
import com.montajpro.core.model.Easing
import com.montajpro.core.motion.Keyframes

/** The lowest and highest value a small drawing of a shape shows, so the ones that go past fit. */
private const val THUMB_LOW = -0.35f
private const val THUMB_HIGH = 1.45f

/** Ready-made curves to start drawing from, with the name each is known by. */
private val Starts = listOf(
    Easing.EASE_IN_OUT to Curve.SMOOTH,
    Easing.EASE_OUT to Curve(0f, 0f, 0.58f, 1f),
    Easing.EASE_IN to Curve(0.42f, 0f, 1f, 1f),
    Easing.BACK_OUT to Curve.of(0.34f, 1.5f, 0.64f, 1f),
    Easing.BACK_IN to Curve.of(0.36f, 0f, 0.66f, -0.5f),
    Easing.LINEAR to Curve.LINEAR,
)

/**
 * The ways a value can travel to the next keyframe, each drawn as its own little curve so it can
 * be told apart at a glance.
 */
@Composable
fun MpEasingPicker(
    shapes: List<Easing>,
    selected: Easing,
    curve: Curve?,
    tag: String,
    onSelect: (Easing) -> Unit,
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(vertical = MpDimens.SpaceXs),
        horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        shapes.forEach { easing ->
            val chosen = easing == selected
            val name = stringResource(easing.labelRes)
            Column(
                Modifier
                    .width(64.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, if (chosen) MpColors.Violet else MpColors.Outline, RoundedCornerShape(10.dp))
                    .clickable { onSelect(easing) }
                    .padding(MpDimens.SpaceXs)
                    .testTag("ease-$tag-${easing.name}")
                    .semantics {
                        this.selected = chosen
                        contentDescription = name
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Canvas(Modifier.size(44.dp)) {
                    drawShape(
                        { x -> Keyframes.ease(easing, x, if (easing == Easing.CURVE) curve else null) },
                        low = THUMB_LOW,
                        high = THUMB_HIGH,
                        line = if (chosen) MpColors.VioletLight else MpColors.Muted,
                        width = 2.dp.toPx(),
                        hold = easing == Easing.HOLD,
                    )
                }
                Text(
                    name,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (chosen) MpColors.OnSurface else MpColors.Muted,
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Draws how a value goes from 0 to 1, with faint lines at both. Time runs left to right. */
private fun DrawScope.drawShape(
    shape: (Float) -> Float,
    low: Float,
    high: Float,
    line: Color,
    width: Float,
    hold: Boolean = false,
) {
    fun y(v: Float) = size.height * (high - v) / (high - low)
    val guide = MpColors.Outline
    drawLine(guide, Offset(0f, y(0f)), Offset(size.width, y(0f)), 1f)
    drawLine(guide, Offset(0f, y(1f)), Offset(size.width, y(1f)), 1f)
    val path = Path()
    if (hold) {
        path.moveTo(0f, y(0f))
        path.lineTo(size.width, y(0f))
        path.lineTo(size.width, y(1f))
    } else {
        val steps = 48
        for (i in 0..steps) {
            val x = i / steps.toFloat()
            val px = size.width * x
            val py = y(shape(x).coerceIn(low, high))
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
    }
    drawPath(path, line, style = Stroke(width))
}

/**
 * Draws a keyframe's own curve by hand: two handles pulled with a finger, a few curves to start
 * from, and a dot that moves the way the value will.
 */
@Composable
fun MpCurveDialog(initial: Curve, onConfirm: (Curve) -> Unit, onDismiss: () -> Unit) {
    var curve by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.curve_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                Text(stringResource(R.string.curve_hint), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
                // Time runs from the left here, as on the timeline, in Arabic too.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    CurveCanvas(curve) { curve = it }
                    MotionPreview(curve)
                }
                Text(stringResource(R.string.curve_start_from), style = MaterialTheme.typography.labelMedium)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
                ) {
                    Starts.forEach { (easing, start) ->
                        val name = stringResource(easing.labelRes)
                        Column(
                            Modifier
                                .width(60.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    1.dp,
                                    if (start == curve) MpColors.Violet else MpColors.Outline,
                                    RoundedCornerShape(10.dp),
                                )
                                .clickable { curve = start }
                                .padding(MpDimens.SpaceXs)
                                .testTag("curve-start-${easing.name}")
                                .semantics { contentDescription = name },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Canvas(Modifier.size(36.dp)) {
                                drawShape(start::at, THUMB_LOW, THUMB_HIGH, MpColors.Muted, 2.dp.toPx())
                            }
                            Text(name, style = MaterialTheme.typography.labelSmall, color = MpColors.Muted, maxLines = 1)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(curve) }, modifier = Modifier.testTag("curve-save")) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

/** The square from the first keyframe (bottom left) to the next (top right), with room above and below. */
@Composable
private fun CurveCanvas(curve: Curve, onChange: (Curve) -> Unit) {
    val current by androidx.compose.runtime.rememberUpdatedState(curve)
    val changed by androidx.compose.runtime.rememberUpdatedState(onChange)
    var dragging by remember { mutableIntStateOf(0) }
    val first = stringResource(R.string.curve_handle_first)
    val second = stringResource(R.string.curve_handle_second)
    Canvas(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1.1f)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, MpColors.Outline, RoundedCornerShape(12.dp))
            .testTag("curve-canvas")
            .semantics {
                contentDescription = "$first ${fmt(curve.x1)} ${fmt(curve.y1)}, $second ${fmt(curve.x2)} ${fmt(curve.y2)}"
            }
            .pointerInput(Unit) {
                val pad = 18.dp.toPx()
                fun toCurve(o: Offset): Pair<Float, Float> {
                    val w = size.width - 2 * pad
                    val h = size.height - 2 * pad
                    val x = (o.x - pad) / w
                    val v = Curve.HIGHEST - (o.y - pad) / h * (Curve.HIGHEST - Curve.LOWEST)
                    return x to v
                }
                fun toScreen(x: Float, v: Float): Offset {
                    val w = size.width - 2 * pad
                    val h = size.height - 2 * pad
                    return Offset(pad + x * w, pad + (Curve.HIGHEST - v) / (Curve.HIGHEST - Curve.LOWEST) * h)
                }
                detectDragGestures(
                    onDragStart = { at ->
                        val c = current
                        val a = (toScreen(c.x1, c.y1) - at).getDistance()
                        val b = (toScreen(c.x2, c.y2) - at).getDistance()
                        dragging = if (a <= b) 1 else 2
                    },
                    onDragEnd = { dragging = 0 },
                    onDragCancel = { dragging = 0 },
                ) { change, _ ->
                    change.consume()
                    val (x, v) = toCurve(change.position)
                    val c = current
                    changed(
                        if (dragging == 1) Curve.of(x, v, c.x2, c.y2) else Curve.of(c.x1, c.y1, x, v),
                    )
                }
            },
    ) {
        val pad = 18.dp.toPx()
        val w = size.width - 2 * pad
        val h = size.height - 2 * pad
        fun at(x: Float, v: Float) = Offset(pad + x * w, pad + (Curve.HIGHEST - v) / (Curve.HIGHEST - Curve.LOWEST) * h)
        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
        // The two keyframes' levels and the start and end of the time between them.
        drawLine(MpColors.Outline, at(0f, 0f), at(1f, 0f), 1.dp.toPx(), pathEffect = dash)
        drawLine(MpColors.Outline, at(0f, 1f), at(1f, 1f), 1.dp.toPx(), pathEffect = dash)
        drawLine(MpColors.Outline, at(0f, Curve.LOWEST), at(0f, Curve.HIGHEST), 1.dp.toPx())
        drawLine(MpColors.Outline, at(1f, Curve.LOWEST), at(1f, Curve.HIGHEST), 1.dp.toPx())
        val path = Path()
        for (i in 0..96) {
            val x = i / 96f
            val p = at(x, curve.at(x))
            if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        drawPath(path, MpColors.VioletLight, style = Stroke(3.dp.toPx()))
        val one = at(curve.x1, curve.y1)
        val two = at(curve.x2, curve.y2)
        drawLine(MpColors.Warning, at(0f, 0f), one, 1.5.dp.toPx())
        drawLine(MpColors.Warning, at(1f, 1f), two, 1.5.dp.toPx())
        drawCircle(MpColors.Muted, 4.dp.toPx(), at(0f, 0f))
        drawCircle(MpColors.Muted, 4.dp.toPx(), at(1f, 1f))
        drawCircle(MpColors.Warning, (if (dragging == 1) 11 else 9).dp.toPx(), one)
        drawCircle(MpColors.Warning, (if (dragging == 2) 11 else 9).dp.toPx(), two)
    }
}

/** A dot that crosses a line again and again, moving the way the value will. */
@Composable
private fun MotionPreview(curve: Curve) {
    val name = stringResource(R.string.curve_preview)
    val loop = rememberInfiniteTransition(label = "curve-preview")
    val t by loop.animateFloat(
        initialValue = 0f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "curve-preview-time",
    )
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(28.dp)
            .semantics { contentDescription = name },
    ) {
        val pad = 14.dp.toPx()
        val w = size.width - 2 * pad
        val mid = size.height / 2
        drawLine(MpColors.Outline, Offset(pad, mid), Offset(pad + w, mid), 2.dp.toPx())
        // The last part of each round rests at the end, so the arrival can be seen.
        val along = curve.at(t.coerceAtMost(1f)).coerceIn(-0.25f, 1.25f)
        drawCircle(MpColors.Violet, 9.dp.toPx(), Offset(pad + along * w, mid))
    }
}

private fun fmt(v: Float) = "%.2f".format(java.util.Locale.US, v)
