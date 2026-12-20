package com.montajpro.feature.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.montajpro.core.model.Clip
import com.montajpro.core.model.Curve
import com.montajpro.core.model.Easing
import com.montajpro.core.model.Keyframe
import com.montajpro.core.model.TransformValue
import com.montajpro.core.motion.Keyframes
import com.montajpro.core.time.TimeFormat
import com.montajpro.ui.MpActionButton
import com.montajpro.ui.MpActionRow
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpCurveDialog
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIcons
import com.montajpro.ui.R
import com.montajpro.ui.ltr
import kotlin.math.abs

/**
 * The keyframes of one movement drawn as a curve over the clip's time, like the graph editor of a
 * desktop editor. Points drag in time and value; a tap between two points opens the shape of that
 * stretch. Changes are the clip's ordinary keyframes, so preview and export follow them.
 */
@Composable
internal fun GraphEditorPanel(
    clip: Clip,
    playheadSourceUs: Long,
    onChange: (Map<TransformValue, List<Keyframe>>) -> Unit,
    onGestureEnd: () -> Unit,
    onClose: () -> Unit,
) {
    var value by rememberSaveable { mutableStateOf(clip.transformKeys.keys.firstOrNull() ?: TransformValue.SCALE) }
    var shaping by remember { mutableStateOf<Int?>(null) }
    val keys = clip.transformKeys[value].orEmpty()
    val latestKeys by rememberUpdatedState(keys)
    val all by rememberUpdatedState(clip.transformKeys)
    val from = clip.sourceInUs
    val span = (clip.sourceOutUs - clip.sourceInUs).coerceAtLeast(1)
    // The value range shown: the movement's own, with room around it.
    val low = minOf(keys.minOfOrNull { it.value } ?: value.rest, value.rest).toFloat()
    val high = maxOf(keys.maxOfOrNull { it.value } ?: value.rest, value.rest).toFloat()
    val pad = maxOf((high - low) * 0.25f, (value.range.last - value.range.first) * 0.05f, 1f)
    val bottom = (low - pad).coerceAtLeast(value.range.first.toFloat())
    val top = (high + pad).coerceAtMost(value.range.last.toFloat())

    fun commit(list: List<Keyframe>) {
        val sorted = list.sortedBy { it.timeUs }
        onChange(if (sorted.isEmpty()) all - value else all + (value to sorted))
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = MpDimens.SpaceL)
            .padding(bottom = MpDimens.SpaceL).testTag("graph-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        ToolPanelHeader(R.string.ge_title, onClose)
        MpChoiceRow(
            options = TransformValue.entries,
            selected = value,
            label = { stringResource(transformName(it)) },
            onSelect = { value = it },
            tag = { "ge-value-${it.name.lowercase()}" },
            title = stringResource(R.string.ge_value),
        )
        Text(stringResource(R.string.ge_hint), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(170.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(MpColors.Surface)
                .testTag("graph-canvas")
                .pointerInput(value, span, bottom, top) {
                    fun xOf(k: Keyframe) = (k.timeUs - from).toFloat() / span * size.width
                    fun yOf(v: Float) = size.height * (1f - (v - bottom) / (top - bottom))
                    detectTapGestures { o ->
                        val list = latestKeys
                        if (list.size < 2) return@detectTapGestures
                        // A tap between two points picks that stretch.
                        val t = from + (o.x / size.width * span).toLong()
                        val i = list.indexOfLast { it.timeUs <= t }
                        if (i in 0 until list.lastIndex) shaping = i
                    }
                }
                .pointerInput(value, span, bottom, top) {
                    var index: Int? = null
                    detectDragGestures(
                        onDragStart = { o ->
                            val list = latestKeys
                            val hit = 32.dp.toPx()
                            index = list.indices.minByOrNull { i ->
                                abs((list[i].timeUs - from).toFloat() / span * size.width - o.x)
                            }?.takeIf { i -> abs((list[i].timeUs - from).toFloat() / span * size.width - o.x) < hit }
                        },
                        onDragEnd = { index = null; onGestureEnd() },
                        onDragCancel = { index = null; onGestureEnd() },
                    ) { change, _ ->
                        val i = index ?: return@detectDragGestures
                        val list = latestKeys.toMutableList()
                        if (i !in list.indices) return@detectDragGestures
                        change.consume()
                        val o = change.position
                        // A point stays between its neighbours in time.
                        val lowT = list.getOrNull(i - 1)?.timeUs?.plus(Keyframes.SNAP_US) ?: from
                        val highT = list.getOrNull(i + 1)?.timeUs?.minus(Keyframes.SNAP_US) ?: clip.sourceOutUs
                        val t = (from + (o.x / size.width * span).toLong()).coerceIn(lowT, maxOf(lowT, highT))
                        val v = (bottom + (1f - o.y / size.height) * (top - bottom)).toInt().coerceIn(value.range)
                        list[i] = list[i].copy(timeUs = t, value = v)
                        commit(list)
                    }
                },
        ) {
            val w = size.width
            val h = size.height
            fun yOf(v: Float) = h * (1f - (v - bottom) / (top - bottom))
            val rest = yOf(value.rest.toFloat())
            drawLine(MpColors.Outline, Offset(0f, rest), Offset(w, rest), 1.dp.toPx())
            if (keys.isNotEmpty()) {
                val path = Path()
                val steps = 120
                for (k in 0..steps) {
                    val t = from + span * k / steps
                    val y = yOf(Keyframes.valueAt(keys, t))
                    val x = w * k / steps
                    if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, MpColors.VioletLight, style = Stroke(2.5.dp.toPx()))
                for (k in keys) {
                    val c = Offset((k.timeUs - from).toFloat() / span * w, yOf(k.value.toFloat()))
                    drawCircle(Color.White, 7.dp.toPx(), c)
                    drawCircle(MpColors.Violet, 4.dp.toPx(), c)
                }
            }
            val play = (playheadSourceUs - from).toFloat() / span * w
            if (play in 0f..w) drawLine(Color.White.copy(alpha = 0.6f), Offset(play, 0f), Offset(play, h), 1.dp.toPx())
        }
        Text(
            ltr(stringResource(R.string.ge_points, keys.size) + " · " + TimeFormat.precise(clip.durationUs)),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.testTag("ge-count"),
        )
        MpActionRow {
            MpActionButton(
                MpIcons.Keyframe,
                stringResource(R.string.ge_add),
                {
                    val at = playheadSourceUs.coerceIn(clip.sourceInUs, clip.sourceOutUs)
                    val now = if (keys.isEmpty()) clip.fixed(value).toFloat() else Keyframes.valueAt(keys, at)
                    commit(Keyframes.set(keys, at, now.toInt()))
                    onGestureEnd()
                },
                Modifier.testTag("ge-add"),
            )
            MpActionButton(
                MpIcons.Curve,
                stringResource(R.string.ge_smooth_all),
                {
                    commit(keys.map { it.copy(easing = Easing.EASE_IN_OUT, curve = null) })
                    onGestureEnd()
                },
                Modifier.testTag("ge-smooth"),
                enabled = keys.size >= 2,
            )
            MpActionButton(
                MpIcons.KeysClear,
                stringResource(R.string.ge_clear),
                {
                    commit(emptyList())
                    onGestureEnd()
                },
                Modifier.testTag("ge-clear"),
                enabled = keys.isNotEmpty(),
            )
        }
    }
    shaping?.let { i ->
        val key = keys.getOrNull(i)
        if (key == null) {
            shaping = null
        } else {
            MpCurveDialog(
                initial = key.curve ?: Curve(0.42f, 0f, 0.58f, 1f),
                onConfirm = { curve ->
                    shaping = null
                    commit(keys.mapIndexed { j, k -> if (j == i) k.copy(easing = Easing.CURVE, curve = curve) else k })
                    onGestureEnd()
                },
                onDismiss = { shaping = null },
            )
        }
    }
}

private fun transformName(value: TransformValue): Int = when (value) {
    TransformValue.X -> R.string.ge_x
    TransformValue.Y -> R.string.ge_y
    TransformValue.SCALE -> R.string.ge_scale
    TransformValue.ROTATION -> R.string.ge_rotation
    TransformValue.OPACITY -> R.string.ge_opacity
}
