@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.montajpro.feature.editor

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.Project
import com.montajpro.core.model.ProjectLimits
import com.montajpro.core.model.StoryShot
import com.montajpro.core.time.TimeFormat
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconAction
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpThumbnail
import com.montajpro.ui.R

/** The project's own notes and its planned shots, kept inside the project file. */
@Composable
internal fun NotesPanel(
    project: Project,
    revision: Int,
    onChange: (String, List<StoryShot>) -> Unit,
    onClearMarkers: () -> Unit,
    onClose: () -> Unit,
) {
    // Undo and redo bring back the saved words, so the boxes start again from the project.
    var notes by remember(revision) { mutableStateOf(project.notes) }
    var shots by remember(revision) { mutableStateOf(project.storyboard) }
    fun save() = onChange(notes, shots)

    Column(
        Modifier.fillMaxWidth().padding(horizontal = MpDimens.SpaceL).padding(bottom = MpDimens.SpaceL).testTag("notes-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.notes_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            MpIconButton(MpIcons.Close, stringResource(R.string.common_close), onClose, Modifier.testTag("panel-close"))
        }
        Column(
            Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
        ) {
            OutlinedTextField(
                value = notes,
                onValueChange = {
                    notes = it.take(ProjectLimits.MAX_NOTES)
                    save()
                },
                label = { Text(stringResource(R.string.notes_label)) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth().testTag("notes-text"),
            )
            Text(stringResource(R.string.notes_storyboard), style = MaterialTheme.typography.titleSmall)
            if (shots.isEmpty()) {
                Text(stringResource(R.string.notes_storyboard_empty), color = MpColors.Muted, style = MaterialTheme.typography.bodySmall)
            }
            shots.forEachIndexed { i, shot ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("shot-$i")) {
                    Checkbox(
                        checked = shot.done,
                        onCheckedChange = { done ->
                            shots = shots.toMutableList().also { it[i] = shot.copy(done = done) }
                            save()
                        },
                    )
                    OutlinedTextField(
                        value = shot.text,
                        onValueChange = { text ->
                            shots = shots.toMutableList().also { it[i] = shot.copy(text = text.take(300)) }
                            save()
                        },
                        placeholder = { Text(stringResource(R.string.notes_shot_hint, i + 1)) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            textDecoration = if (shot.done) TextDecoration.LineThrough else TextDecoration.None,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    MpIconButton(
                        MpIcons.Trash,
                        stringResource(R.string.notes_shot_remove),
                        {
                            shots = shots.toMutableList().also { it.removeAt(i) }
                            save()
                        },
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                MpIconAction(
                    MpIcons.Plus,
                    stringResource(R.string.notes_shot_add),
                    {
                        if (shots.size < ProjectLimits.MAX_SHOTS) {
                            shots = shots + StoryShot("")
                            save()
                        }
                    },
                    Modifier.testTag("notes-add-shot"),
                )
                MpIconAction(
                    MpIcons.KeysClear,
                    stringResource(R.string.notes_clear_markers, project.markers.size),
                    onClearMarkers,
                    Modifier.testTag("notes-clear-markers"),
                    enabled = project.markers.isNotEmpty(),
                )
            }
        }
    }
}

/**
 * Three-point editing: the person chooses the part of a video to use, and it goes into the film
 * at the playhead.
 */
@Composable
internal fun RangeDialog(
    source: MediaRef,
    loadThumbnail: suspend (Long) -> Bitmap?,
    onInsert: (Long, Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val total = source.durationUs.coerceAtLeast(1L).toFloat()
    var range by remember(source.uri) { mutableStateOf(0f..total) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.range_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                Text(stringResource(R.string.range_intro), color = MpColors.Muted, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                    val inUs = range.start.toLong()
                    val outUs = range.endInclusive.toLong()
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        MpThumbnail(inUs / 100_000, { loadThumbnail(inUs) }, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                        Text(stringResource(R.string.range_in, TimeFormat.precise(inUs)), style = MaterialTheme.typography.bodySmall)
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        MpThumbnail(outUs / 100_000 + 1_000_000_000L, { loadThumbnail(outUs) }, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                        Text(stringResource(R.string.range_out, TimeFormat.precise(outUs)), style = MaterialTheme.typography.bodySmall)
                    }
                }
                RangeSlider(
                    value = range,
                    onValueChange = { range = it },
                    valueRange = 0f..total,
                    modifier = Modifier.testTag("range-slider"),
                )
                Text(
                    stringResource(R.string.range_length, TimeFormat.precise((range.endInclusive - range.start).toLong())),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onInsert(range.start.toLong(), range.endInclusive.toLong()) },
                enabled = range.endInclusive - range.start >= 100_000f,
                modifier = Modifier.testTag("range-insert"),
            ) { Text(stringResource(R.string.range_insert)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}
