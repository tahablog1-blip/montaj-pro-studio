package com.montajpro.feature.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.montajpro.core.engine.PlaceMode
import com.montajpro.core.engine.ProEditor
import com.montajpro.core.engine.SoundCut
import com.montajpro.core.model.Clip
import com.montajpro.core.model.MAIN_TRACK_ID
import com.montajpro.core.model.Project
import com.montajpro.core.model.Track
import com.montajpro.core.model.TrackType
import com.montajpro.core.time.TimeFormat
import com.montajpro.ui.MpActionButton
import com.montajpro.ui.MpActionRow
import com.montajpro.ui.MpActionStyle
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpLabeledSlider
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.MpSection
import com.montajpro.ui.MpTextDialog
import com.montajpro.ui.R
import com.montajpro.ui.ltr

@Composable
internal fun ToolPanelHeader(title: Int, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        MpIconButton(MpIcons.Close, stringResource(R.string.common_close), onClose, Modifier.testTag("panel-close"))
    }
}

@Composable
internal fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, tag: String, note: String? = null) {
    Column {
        Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.testTag(tag))
        }
        if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
    }
}

@Composable
private fun Hint(res: Int) {
    Text(stringResource(res), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
}

/** Tools for the whole film: cutting all tracks, a stretch out, where new clips go, notes, gestures. */
@Composable
internal fun TimelineToolsPanel(
    project: Project,
    state: TimelineToolsState,
    tools: TimelineToolsController,
    playheadUs: Long,
    onSeek: (Long) -> Unit,
    onClose: () -> Unit,
    onFinalPreview: () -> Unit = {},
) {
    var noteDialog by remember { mutableStateOf<Int?>(null) }
    androidx.compose.runtime.SideEffect {
        android.util.Log.i("TimelineTools", "panel shows ${state.rangeInUs} ${state.rangeOutUs} tools ${System.identityHashCode(tools)}")
    }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = MpDimens.SpaceL)
            .padding(bottom = MpDimens.SpaceL).testTag("timeline-tools-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        ToolPanelHeader(R.string.tt_title, onClose)
        MpSection(stringResource(R.string.tt_cut_section), icon = MpIcons.Split, tag = "tt-cut") {
            Hint(R.string.tt_split_all_hint)
            MpPrimaryButton(
                stringResource(R.string.tt_split_all),
                tools::splitAll,
                icon = MpIcons.Split,
                modifier = Modifier.fillMaxWidth().testTag("tt-split-all"),
            )
            Hint(R.string.tt_jump_hint)
            MpActionButton(
                MpIcons.ZoomIn,
                stringResource(R.string.tt_jump),
                tools::smoothJumpCuts,
                Modifier.fillMaxWidth().testTag("tt-smooth-jumps"),
            )
        }
        val range = state.range
        SpeechSearch(project, onSeek)
        MpSection(
            stringResource(R.string.tt_range_section),
            icon = MpIcons.Scenes,
            tag = "tt-range",
            summary = range?.let { ltr("${TimeFormat.precise(it.first)} - ${TimeFormat.precise(it.last)}") },
        ) {
            Hint(R.string.tt_range_hint)
            MpActionRow {
                MpActionButton(MpIcons.TrimStart, stringResource(R.string.tt_mark_in), { android.util.Log.i("TimelineTools", "mark-in tapped"); tools.markIn() }, Modifier.testTag("tt-mark-in"))
                MpActionButton(MpIcons.TrimEnd, stringResource(R.string.tt_mark_out), tools::markOut, Modifier.testTag("tt-mark-out"))
                MpActionButton(MpIcons.Close, stringResource(R.string.tt_clear_range), tools::clearRange, enabled = state.rangeInUs != null || state.rangeOutUs != null)
            }
            Text(
                ltr(
                    "${state.rangeInUs?.let(TimeFormat::precise) ?: "--"}  →  ${state.rangeOutUs?.let(TimeFormat::precise) ?: "--"}",
                ),
                modifier = Modifier.testTag("tt-range-text"),
            )
            MpPrimaryButton(
                stringResource(R.string.tt_delete_range),
                tools::deleteRange,
                icon = MpIcons.Trash,
                enabled = range != null && range.last - range.first >= 100_000,
                modifier = Modifier.fillMaxWidth().testTag("tt-delete-range"),
            )
        }
        MpSection(stringResource(R.string.tt_final_section), icon = MpIcons.Play, tag = "tt-final", startOpen = false) {
            Hint(R.string.tt_final_hint)
            MpPrimaryButton(
                stringResource(R.string.tt_final_make),
                onFinalPreview,
                icon = MpIcons.Play,
                modifier = Modifier.fillMaxWidth().testTag("tt-final-make"),
            )
        }
        MpSection(stringResource(R.string.tt_place_section), icon = MpIcons.Plus, tag = "tt-place") {
            MpChoiceRow(
                options = PlaceMode.entries,
                selected = state.placeMode,
                label = { stringResource(placeName(it)) },
                onSelect = tools::setPlaceMode,
                tag = { "tt-place-${it.name.lowercase()}" },
            )
            Hint(
                when (state.placeMode) {
                    PlaceMode.AFTER_CLIP -> R.string.tt_place_after_hint
                    PlaceMode.INSERT -> R.string.tt_place_insert_hint
                    PlaceMode.OVERWRITE -> R.string.tt_place_overwrite_hint
                },
            )
        }
        MpSection(
            stringResource(R.string.tt_notes_section),
            icon = MpIcons.Bookmark,
            tag = "tt-notes",
            summary = if (project.timeNotes.isEmpty()) null else stringResource(R.string.tt_notes_count, project.timeNotes.size),
        ) {
            MpPrimaryButton(
                stringResource(R.string.tt_note_add, TimeFormat.short(playheadUs)),
                { noteDialog = -1 },
                icon = MpIcons.Plus,
                modifier = Modifier.fillMaxWidth().testTag("tt-note-add"),
            )
            if (project.timeNotes.isEmpty()) Hint(R.string.tt_notes_empty)
            project.timeNotes.forEachIndexed { i, note ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("tt-note-$i")) {
                    Text(
                        ltr(TimeFormat.short(note.atUs)),
                        color = MpColors.VioletLight,
                        modifier = Modifier.clickable { onSeek(note.atUs) }.padding(end = MpDimens.SpaceS),
                    )
                    Text(note.text, modifier = Modifier.weight(1f).clickable { onSeek(note.atUs) }, maxLines = 2)
                    MpIconButton(MpIcons.Edit, stringResource(R.string.common_rename), { noteDialog = i })
                    MpIconButton(MpIcons.Trash, stringResource(R.string.tt_note_remove), { tools.removeNote(i) })
                }
            }
        }
        MpSection(stringResource(R.string.tt_track_section), icon = MpIcons.Layers, tag = "tt-track", startOpen = false) {
            var chosen by rememberSaveable { mutableStateOf(MAIN_TRACK_ID) }
            val tracks = project.tracks.filter { it.clips.isNotEmpty() }
            MpChoiceRow(
                options = tracks.map { it.id },
                selected = chosen.takeIf { id -> tracks.any { it.id == id } },
                label = { id -> trackName(project, tracks.first { it.id == id }) },
                onSelect = { chosen = it },
                tag = { "tt-track-${tracks.indexOfFirst { t -> t.id == it }}" },
                menu = true,
            )
            Hint(R.string.tt_track_hint)
            MpPrimaryButton(
                stringResource(R.string.tt_track_copy),
                { tools.duplicateTrack(chosen) },
                icon = MpIcons.Duplicate,
                enabled = tracks.any { it.id == chosen },
                modifier = Modifier.fillMaxWidth().testTag("tt-track-copy"),
            )
        }
        MpSection(stringResource(R.string.tt_control_section), icon = MpIcons.Settings, tag = "tt-control", startOpen = false) {
            ToggleRow(stringResource(R.string.tt_scrub_sound), state.scrubSound, tools::setScrubSound, "tt-scrub", stringResource(R.string.tt_scrub_hint))
            ToggleRow(stringResource(R.string.tt_gestures), state.gestures, tools::setGestures, "tt-gestures", stringResource(R.string.tt_gestures_hint))
        }
    }
    noteDialog?.let { index ->
        MpTextDialog(
            title = stringResource(R.string.tt_note_title),
            initial = if (index >= 0) project.timeNotes.getOrNull(index)?.text.orEmpty() else "",
            onConfirm = {
                noteDialog = null
                if (index >= 0) tools.editNote(index, it) else tools.addNote(it)
            },
            onDismiss = { noteDialog = null },
        )
    }
}

@Composable
private fun trackName(project: Project, track: Track): String {
    if (track.id == MAIN_TRACK_ID) return stringResource(R.string.tt_track_main)
    val sameType = project.tracks.filter { it.type == track.type }
    val kind = stringResource(trackTypeName(track.type))
    return if (sameType.size > 1) "$kind ${sameType.indexOf(track) + 1}" else kind
}

internal fun trackTypeName(type: TrackType): Int = when (type) {
    TrackType.VIDEO -> R.string.tt_track_main
    TrackType.TEXT -> R.string.tt_track_text
    TrackType.MUSIC -> R.string.tt_track_music
    TrackType.SFX -> R.string.tt_track_sfx
    TrackType.VOICE -> R.string.tt_track_voice
    TrackType.GRAPHIC -> R.string.tt_track_graphic
    TrackType.TACTIC -> R.string.tt_track_tactic
    TrackType.OVERLAY -> R.string.tt_track_overlay
    TrackType.ADJUST -> R.string.tt_track_adjust
}

private fun placeName(mode: PlaceMode): Int = when (mode) {
    PlaceMode.AFTER_CLIP -> R.string.tt_place_after
    PlaceMode.INSERT -> R.string.tt_place_insert
    PlaceMode.OVERWRITE -> R.string.tt_place_overwrite
}

/** Fine cutting of one video: slipping, J and L cuts, fit to fill. */
@Composable
internal fun ClipCutPanel(
    clip: Clip,
    isLast: Boolean,
    pro: ProEditor,
    tools: TimelineToolsController,
    onFitToFill: () -> Unit,
    onClose: () -> Unit,
    onSubclip: (String) -> Unit = {},
    onMicSync: () -> Unit = {},
) {
    var naming by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = MpDimens.SpaceL)
            .padding(bottom = MpDimens.SpaceL).testTag("clip-cut-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        ToolPanelHeader(R.string.cc_title, onClose)
        val slip = pro.slipRange(clip)
        MpSection(stringResource(R.string.cc_slip_section), icon = MpIcons.Ripple, tag = "cc-slip") {
            Hint(R.string.cc_slip_hint)
            Text(
                ltr("${TimeFormat.precise(clip.sourceInUs)} - ${TimeFormat.precise(clip.sourceOutUs)}"),
                modifier = Modifier.testTag("cc-slip-source"),
            )
            MpActionRow {
                val steps = listOf(-1_000_000L to "-1s", -33_333L to "-1f", 33_333L to "+1f", 1_000_000L to "+1s")
                for ((delta, name) in steps) {
                    MpActionButton(
                        if (delta < 0) MpIcons.PrevFrame else MpIcons.NextFrame,
                        ltr(name),
                        { tools.slip(delta) },
                        Modifier.testTag("cc-slip-$name"),
                        enabled = if (delta < 0) slip.first < 0 else slip.last > 0,
                    )
                }
            }
        }
        var kind by rememberSaveable { mutableStateOf(SoundCut.L) }
        var amount by rememberSaveable { mutableStateOf(1_000) }
        MpSection(stringResource(R.string.cc_jl_section), icon = MpIcons.Wave, tag = "cc-jl") {
            if (isLast) {
                Hint(R.string.cc_jl_last)
            } else {
                MpChoiceRow(
                    options = SoundCut.entries,
                    selected = kind,
                    label = { stringResource(if (it == SoundCut.J) R.string.cc_j else R.string.cc_l) },
                    onSelect = { kind = it },
                    tag = { "cc-${it.name.lowercase()}" },
                )
                Hint(if (kind == SoundCut.J) R.string.cc_j_hint else R.string.cc_l_hint)
                MpLabeledSlider(
                    label = stringResource(R.string.cc_amount),
                    value = amount,
                    range = 200..3_000,
                    onChange = { amount = it - it % 100 },
                    valueText = ltr("${amount / 1000.0}s"),
                )
                MpPrimaryButton(
                    stringResource(R.string.cc_apply_cut),
                    { tools.soundCut(kind, amount * 1_000L) },
                    icon = MpIcons.Unlink,
                    enabled = clip.media?.hasAudio == true,
                    modifier = Modifier.fillMaxWidth().testTag("cc-apply-cut"),
                )
            }
        }
        MpSection(stringResource(R.string.cc_fit_section), icon = MpIcons.Replace, tag = "cc-fit", startOpen = false) {
            Hint(R.string.cc_fit_hint)
            MpPrimaryButton(
                stringResource(R.string.cc_fit_pick),
                onFitToFill,
                icon = MpIcons.Replace,
                modifier = Modifier.fillMaxWidth().testTag("cc-fit-pick"),
            )
        }
        if (clip.media?.kind == com.montajpro.core.model.MediaKind.VIDEO) {
            MpSection(stringResource(R.string.cc_part_section), icon = MpIcons.Star, tag = "cc-part", startOpen = false) {
                Hint(R.string.cc_part_hint)
                MpActionButton(MpIcons.Star, stringResource(R.string.cc_part_save), { naming = true }, Modifier.fillMaxWidth().testTag("cc-part-save"))
            }
            MpSection(stringResource(R.string.cc_mic_section), icon = MpIcons.Mic, tag = "cc-mic", startOpen = false) {
                Hint(R.string.cc_mic_hint)
                MpActionButton(MpIcons.Mic, stringResource(R.string.cc_mic_pick), onMicSync, Modifier.fillMaxWidth().testTag("cc-mic-pick"))
            }
        }
    }
    if (naming) {
        MpTextDialog(
            title = stringResource(R.string.cc_part_name),
            initial = clip.media?.name.orEmpty(),
            onConfirm = {
                naming = false
                onSubclip(it)
            },
            onDismiss = { naming = false },
        )
    }
}

/** Plays the stretch made at the export quality, on a player of its own. */
@Composable
internal fun FinalPreviewDialog(path: String, onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember(path) {
        androidx.media3.exoplayer.ExoPlayer.Builder(context).build().apply {
            setMediaItem(androidx.media3.common.MediaItem.fromUri(android.net.Uri.fromFile(java.io.File(path))))
            repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE
            prepare()
            playWhenReady = true
        }
    }
    androidx.compose.runtime.DisposableEffect(player) { onDispose { player.release() } }
    var size by remember { mutableStateOf(com.montajpro.core.export.FrameSize(720, 1280)) }
    androidx.compose.runtime.DisposableEffect(player) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) size = com.montajpro.core.export.FrameSize(videoSize.width, videoSize.height)
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tt_final_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                PreviewSurface(
                    player = player,
                    size = size,
                    modifier = Modifier.fillMaxWidth().aspectRatio(size.width.toFloat() / size.height).testTag("final-preview"),
                )
                Text(stringResource(R.string.tt_final_note), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss, modifier = Modifier.testTag("final-preview-close")) {
                Text(stringResource(R.string.common_close))
            }
        },
    )
}
