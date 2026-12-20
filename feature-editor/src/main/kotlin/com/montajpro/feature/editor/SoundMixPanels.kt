package com.montajpro.feature.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.montajpro.audio.WaveformExtractor
import com.montajpro.core.audio.Envelope
import com.montajpro.core.model.Clip
import com.montajpro.core.model.MAIN_TRACK_ID
import com.montajpro.core.model.MAX_VOLUME_PERCENT
import com.montajpro.core.model.Project
import com.montajpro.core.model.VolumePoint
import com.montajpro.core.time.TimeFormat
import com.montajpro.ui.MpActionButton
import com.montajpro.ui.MpActionRow
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpLabeledSlider
import com.montajpro.ui.MpSection
import com.montajpro.ui.R
import com.montajpro.ui.ltr
import kotlin.math.abs

/** A level for each track of sound, with mute and solo, as on a mixing desk. */
@Composable
internal fun MixerPanel(
    project: Project,
    onVolume: (trackId: String, percent: Int) -> Unit,
    onMute: (trackId: String) -> Unit,
    onSolo: (trackId: String, solo: Boolean) -> Unit,
    onGestureEnd: () -> Unit,
    onClose: () -> Unit,
) {
    val tracks = project.tracks.filter { it.id == MAIN_TRACK_ID || it.type.isAudio }.filter { it.id == MAIN_TRACK_ID || it.clips.isNotEmpty() }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = MpDimens.SpaceL)
            .padding(bottom = MpDimens.SpaceL).testTag("mixer-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        ToolPanelHeader(R.string.mix_title, onClose)
        Text(stringResource(R.string.mix_hint), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
        if (project.tracks.any { it.solo }) {
            Text(stringResource(R.string.mix_solo_on), style = MaterialTheme.typography.bodySmall, color = MpColors.Warning)
        }
        tracks.forEachIndexed { index, track ->
            val sameType = project.tracks.filter { it.type == track.type }
            val name = if (track.id == MAIN_TRACK_ID) {
                stringResource(R.string.tt_track_main)
            } else {
                val kind = stringResource(trackTypeName(track.type))
                if (sameType.size > 1) "$kind ${sameType.indexOf(track) + 1}" else kind
            }
            MpSection(name, icon = MpIcons.Volume, tag = "mix-track-$index", summary = "${track.volumePercent}%") {
                MpLabeledSlider(
                    label = stringResource(R.string.mix_level),
                    value = track.volumePercent,
                    range = 0..MAX_VOLUME_PERCENT,
                    onChange = { onVolume(track.id, it) },
                    onChangeFinished = onGestureEnd,
                    valueText = "${track.volumePercent}%",
                    resetTo = 100,
                    modifier = Modifier.testTag("mix-level-$index"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                    FilterChip(
                        selected = track.muted,
                        onClick = { onMute(track.id) },
                        label = { Text(stringResource(R.string.mix_mute)) },
                        modifier = Modifier.testTag("mix-mute-$index"),
                    )
                    FilterChip(
                        selected = track.solo,
                        onClick = { onSolo(track.id, !track.solo) },
                        label = { Text(stringResource(R.string.mix_solo)) },
                        modifier = Modifier.testTag("mix-solo-$index"),
                    )
                }
            }
        }
    }
}

/**
 * The level of one clip's sound drawn over its waveform. A tap adds a point there, a drag moves the
 * nearest point, a long press takes it away. The sound follows the line between points.
 */
@Composable
internal fun LevelsPanel(
    clip: Clip,
    waveform: ByteArray?,
    playheadLocalUs: Long,
    onChange: (List<VolumePoint>) -> Unit,
    onGestureEnd: () -> Unit,
    onClose: () -> Unit,
) {
    val points by rememberUpdatedState(clip.volumePoints)
    val change by rememberUpdatedState(onChange)
    val length = clip.durationUs.coerceAtLeast(1)
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = MpDimens.SpaceL)
            .padding(bottom = MpDimens.SpaceL).testTag("levels-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        ToolPanelHeader(R.string.lv_title, onClose)
        Text(stringResource(R.string.lv_hint), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(MpColors.Surface)
                .testTag("levels-canvas")
                .pointerInput(clip.id) {
                    fun timeAt(x: Float) = (x / size.width * length).toLong().coerceIn(0, length)
                    fun levelAt(y: Float) = ((1f - y / size.height) * MAX_VOLUME_PERCENT).toInt().coerceIn(0, MAX_VOLUME_PERCENT)
                    fun nearest(o: Offset): Int? {
                        val list = points
                        val hit = 28.dp.toPx()
                        return list.indices.minByOrNull { i ->
                            val p = list[i]
                            val px = p.atUs.toFloat() / length * size.width
                            val py = (1f - p.percent.toFloat() / MAX_VOLUME_PERCENT) * size.height
                            abs(px - o.x) + abs(py - o.y)
                        }?.takeIf { i ->
                            val p = list[i]
                            abs(p.atUs.toFloat() / length * size.width - o.x) < hit
                        }
                    }
                    detectTapGestures(
                        onTap = { o ->
                            change(points + VolumePoint(timeAt(o.x), levelAt(o.y)))
                            onGestureEnd()
                        },
                        onLongPress = { o ->
                            nearest(o)?.let { i ->
                                change(points.filterIndexed { j, _ -> j != i })
                                onGestureEnd()
                            }
                        },
                    )
                }
                .pointerInput(clip.id) {
                    var index: Int? = null
                    detectDragGestures(
                        onDragStart = { o ->
                            val list = points
                            val hit = 28.dp.toPx()
                            index = list.indices.minByOrNull { i -> abs(list[i].atUs.toFloat() / length * size.width - o.x) }
                                ?.takeIf { i -> abs(list[i].atUs.toFloat() / length * size.width - o.x) < hit }
                        },
                        onDragEnd = { index = null; onGestureEnd() },
                        onDragCancel = { index = null; onGestureEnd() },
                    ) { change2, _ ->
                        val i = index ?: return@detectDragGestures
                        change2.consume()
                        val o = change2.position
                        val list = points.toMutableList()
                        if (i !in list.indices) return@detectDragGestures
                        val at = (o.x / size.width * length).toLong().coerceIn(0, length)
                        val level = ((1f - o.y / size.height) * MAX_VOLUME_PERCENT).toInt().coerceIn(0, MAX_VOLUME_PERCENT)
                        list[i] = VolumePoint(at, level)
                        change(list)
                    }
                },
        ) {
            val w = size.width
            val h = size.height
            // The sound itself, faint, from the part of the source the clip plays.
            if (waveform != null && waveform.isNotEmpty()) {
                var x = 0f
                val step = 3.dp.toPx()
                while (x < w) {
                    val local = (x / w * length).toLong()
                    val source = clip.sourceAt(local)
                    val bucket = (source * WaveformExtractor.PEAKS_PER_SECOND / 1_000_000L).toInt()
                    if (bucket in waveform.indices) {
                        val half = (waveform[bucket] / 100f * h * 0.45f).coerceAtLeast(1f)
                        drawLine(Color.White.copy(alpha = 0.25f), Offset(x, h / 2 - half), Offset(x, h / 2 + half), 2.dp.toPx(), StrokeCap.Round)
                    }
                    x += step
                }
            }
            // The normal level, for reference.
            val unity = h * (1f - 100f / MAX_VOLUME_PERCENT)
            drawLine(MpColors.Muted, Offset(0f, unity), Offset(w, unity), 1.dp.toPx())
            val line = Path()
            val steps = 80
            for (k in 0..steps) {
                val local = length * k / steps
                val level = Envelope.pointLevel(clip.volumePoints, local) * 100f
                val y = h * (1f - level / MAX_VOLUME_PERCENT)
                val x = w * k / steps
                if (k == 0) line.moveTo(x, y) else line.lineTo(x, y)
            }
            drawPath(line, MpColors.VioletLight, style = Stroke(2.dp.toPx()))
            for (p in clip.volumePoints) {
                drawCircle(Color.White, 6.dp.toPx(), Offset(p.atUs.toFloat() / length * w, h * (1f - p.percent.toFloat() / MAX_VOLUME_PERCENT)))
            }
            val play = playheadLocalUs.toFloat() / length * w
            if (play in 0f..w) drawLine(Color.White.copy(alpha = 0.7f), Offset(play, 0f), Offset(play, h), 1.dp.toPx())
        }
        Text(
            ltr(stringResource(R.string.lv_count, clip.volumePoints.size) + " · " + TimeFormat.precise(clip.durationUs)),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.testTag("levels-count"),
        )
        MpActionRow {
            MpActionButton(
                MpIcons.Plus,
                stringResource(R.string.lv_add_here),
                {
                    val at = playheadLocalUs.coerceIn(0, length)
                    val level = (Envelope.pointLevel(clip.volumePoints, at) * 100).toInt()
                    onChange(clip.volumePoints + VolumePoint(at, level))
                    onGestureEnd()
                },
                Modifier.testTag("levels-add-here"),
            )
            MpActionButton(
                MpIcons.Down,
                stringResource(R.string.lv_dip),
                {
                    // A dip in the middle: full, down to a quarter, and back, for talking over music.
                    val a = length / 4
                    val b = length * 3 / 4
                    onChange(listOf(VolumePoint(0, 100), VolumePoint(a, 100), VolumePoint(a + 300_000, 25), VolumePoint(b - 300_000, 25), VolumePoint(b, 100)).filter { it.atUs <= length })
                    onGestureEnd()
                },
                Modifier.testTag("levels-dip"),
            )
            MpActionButton(
                MpIcons.Trash,
                stringResource(R.string.lv_clear),
                {
                    onChange(emptyList())
                    onGestureEnd()
                },
                Modifier.testTag("levels-clear"),
                enabled = clip.volumePoints.isNotEmpty(),
            )
        }
    }
}
