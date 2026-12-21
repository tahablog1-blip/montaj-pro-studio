package com.montajpro.feature.effects

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.montajpro.core.grade.ColorCurves
import com.montajpro.core.grade.CurveChannel
import com.montajpro.core.grade.CurvePoint
import com.montajpro.core.grade.CurvePreset
import com.montajpro.core.model.ColorSpec
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconAction
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpLabeledSlider
import com.montajpro.ui.R
import kotlin.math.abs
import kotlin.math.roundToInt

/** Tone curves per channel, ready-made curve shapes and an imported .cube LUT. */
@Composable
internal fun CurvesSection(color: ColorSpec, actions: LookActions) {
    var channelIndex by rememberSaveable { mutableIntStateOf(0) }
    val channel = CurveChannel.entries[channelIndex]
    Text(
        stringResource(R.string.curves_title),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = MpDimens.SpaceM),
    )
    MpChoiceRow(
        options = CurvePreset.entries,
        selected = null,
        label = { stringResource(it.labelRes) },
        onSelect = {
            actions.dragColor(color.copy(curves = ColorCurves.preset(it)))
            actions.gestureEnd()
        },
        tag = { "curve-preset-${it.name.lowercase()}" },
    )
    MpChoiceRow(
        options = CurveChannel.entries,
        menu = false,
        selected = channel,
        label = { stringResource(it.labelRes) },
        onSelect = { channelIndex = it.ordinal },
        tag = { "curve-channel-${it.name.lowercase()}" },
    )
    CurveEditor(
        curves = color.curves,
        channel = channel,
        onChange = { actions.dragColor(color.copy(curves = it)) },
        onDone = actions::gestureEnd,
    )
    Text(
        stringResource(R.string.curves_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MpColors.Muted,
    )
    LutRow(color, actions)
}

@Composable
private fun CurveEditor(
    curves: ColorCurves,
    channel: CurveChannel,
    onChange: (ColorCurves) -> Unit,
    onDone: () -> Unit,
) {
    val latest by rememberUpdatedState(curves)
    var dragging by rememberSaveable { mutableIntStateOf(-1) }
    val line = when (channel) {
        CurveChannel.MASTER -> Color.White
        CurveChannel.RED -> Color(0xFFFF5A5A)
        CurveChannel.GREEN -> Color(0xFF4ADE80)
        CurveChannel.BLUE -> Color(0xFF60A5FA)
    }
    val description = stringResource(R.string.curves_editor)
    Canvas(
        Modifier
            .padding(vertical = MpDimens.SpaceS)
            .fillMaxWidth()
            .aspectRatio(1.6f)
            .clip(MaterialTheme.shapes.small)
            .background(MpColors.SurfaceHigh)
            .testTag("curve-editor")
            .semantics { contentDescription = description }
            .pointerInput(channel) {
                fun toPoint(o: Offset) = CurvePoint(
                    (o.x / size.width * 255).roundToInt().coerceIn(0, 255),
                    (255 - o.y / size.height * 255).roundToInt().coerceIn(0, 255),
                )
                fun nearest(o: Offset): Int {
                    val pts = latest.pointsOf(channel)
                    val touch = 28.dp.toPx()
                    return pts.indices.minByOrNull { i ->
                        val px = pts[i].x / 255f * size.width
                        val py = (255 - pts[i].y) / 255f * size.height
                        abs(px - o.x) + abs(py - o.y)
                    }?.takeIf { i ->
                        val px = pts[i].x / 255f * size.width
                        val py = (255 - pts[i].y) / 255f * size.height
                        abs(px - o.x) + abs(py - o.y) < touch * 1.5f
                    } ?: -1
                }
                detectDragGestures(
                    onDragStart = { o ->
                        val hit = nearest(o)
                        if (hit >= 0) {
                            dragging = hit
                        } else {
                            val pts = latest.pointsOf(channel)
                            if (pts.size < ColorCurves.MAX_POINTS) {
                                val p = toPoint(o)
                                val next = (pts + p).sortedBy { it.x }
                                onChange(latest.with(channel, next))
                                dragging = next.indexOf(p)
                            }
                        }
                    },
                    onDragEnd = { dragging = -1; onDone() },
                    onDragCancel = { dragging = -1; onDone() },
                    onDrag = { change, _ ->
                        val pts = latest.pointsOf(channel).toMutableList()
                        val i = dragging
                        if (i < 0 || i >= pts.size) return@detectDragGestures
                        val p = toPoint(change.position)
                        val minX = if (i == 0) 0 else pts[i - 1].x + 1
                        val maxX = if (i == pts.lastIndex) 255 else pts[i + 1].x - 1
                        val x = when (i) {
                            0 -> 0
                            pts.lastIndex -> 255
                            else -> p.x.coerceIn(minX, maxX)
                        }
                        pts[i] = CurvePoint(x, p.y)
                        onChange(latest.with(channel, pts))
                    },
                )
            }
            .pointerInput(channel) {
                detectTapGestures(onDoubleTap = { o ->
                    val pts = latest.pointsOf(channel)
                    val touch = 28.dp.toPx()
                    val i = pts.indices.firstOrNull { idx ->
                        val px = pts[idx].x / 255f * size.width
                        val py = (255 - pts[idx].y) / 255f * size.height
                        abs(px - o.x) + abs(py - o.y) < touch * 1.5f
                    }
                    if (i != null && i != 0 && i != pts.lastIndex) {
                        onChange(latest.with(channel, pts.filterIndexed { idx, _ -> idx != i }))
                        onDone()
                    }
                })
            },
    ) {
        val grid = Color.White.copy(alpha = 0.12f)
        for (k in 1..3) {
            val x = size.width * k / 4; val y = size.height * k / 4
            drawLine(grid, Offset(x, 0f), Offset(x, size.height))
            drawLine(grid, Offset(0f, y), Offset(size.width, y))
        }
        drawLine(grid, Offset(0f, size.height), Offset(size.width, 0f))
        val table = curves.table(channel)
        val path = Path()
        for (x in 0..255) {
            val px = x / 255f * size.width
            val py = (255 - table[x]) / 255f * size.height
            if (x == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        drawPath(path, line, style = Stroke(width = 2.5.dp.toPx()))
        curves.pointsOf(channel).forEach { p ->
            val c = Offset(p.x / 255f * size.width, (255 - p.y) / 255f * size.height)
            drawCircle(Color.Black.copy(alpha = 0.5f), 8.dp.toPx(), c)
            drawCircle(line, 6.dp.toPx(), c)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        MpIconAction(
            MpIcons.Reset,
            stringResource(R.string.curves_reset_channel),
            { onChange(curves.with(channel, ColorCurves.IDENTITY)); onDone() },
            Modifier.testTag("curve-reset-channel"),
            enabled = !ColorCurves.isIdentity(curves.pointsOf(channel)),
        )
        MpIconAction(
            MpIcons.Restore,
            stringResource(R.string.curves_reset_all),
            { onChange(ColorCurves()); onDone() },
            Modifier.testTag("curve-reset-all"),
            enabled = !curves.isNeutral,
        )
    }
}

@Composable
private fun LutRow(color: ColorSpec, actions: LookActions) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) actions.importLut(uri)
    }
    Text(
        stringResource(R.string.lut_title),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = MpDimens.SpaceM),
    )
    val lut = color.lut
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                lut?.name ?: stringResource(R.string.lut_none),
                style = MaterialTheme.typography.bodyMedium,
                color = if (lut == null) MpColors.Muted else MpColors.OnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            MpIconAction(
                MpIcons.Import,
                stringResource(R.string.lut_import),
                { picker.launch(arrayOf("*/*")) },
                Modifier.testTag("lut-import"),
            )
            if (lut != null) {
                MpIconAction(
                    MpIcons.Trash,
                    stringResource(R.string.lut_remove),
                    { actions.dragColor(color.copy(lut = null)); actions.gestureEnd() },
                    Modifier.testTag("lut-remove"),
                )
            }
        }
        if (lut != null) {
            MpLabeledSlider(
                label = stringResource(R.string.lut_strength),
                value = lut.strengthPercent,
                range = 0..100,
                valueText = "${lut.strengthPercent}%",
                onChange = { actions.dragColor(color.copy(lut = lut.copy(strengthPercent = it))) },
                onChangeFinished = actions::gestureEnd,
                resetTo = 100,
            )
        }
        Text(
            stringResource(R.string.lut_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MpColors.Muted,
        )
    }
}

internal val CurvePreset.labelRes: Int
    get() = when (this) {
        CurvePreset.NONE -> R.string.curve_preset_none
        CurvePreset.CONTRAST -> R.string.curve_preset_contrast
        CurvePreset.SOFT -> R.string.curve_preset_soft
        CurvePreset.FADED -> R.string.curve_preset_faded
        CurvePreset.CROSS -> R.string.curve_preset_cross
        CurvePreset.WARM -> R.string.curve_preset_warm
        CurvePreset.COOL -> R.string.curve_preset_cool
        CurvePreset.INVERT -> R.string.curve_preset_invert
        CurvePreset.BLEACH -> R.string.curve_preset_bleach
        CurvePreset.DRAMA -> R.string.curve_preset_drama
    }

internal val CurveChannel.labelRes: Int
    get() = when (this) {
        CurveChannel.MASTER -> R.string.curve_channel_all
        CurveChannel.RED -> R.string.curve_channel_red
        CurveChannel.GREEN -> R.string.curve_channel_green
        CurveChannel.BLUE -> R.string.curve_channel_blue
    }
