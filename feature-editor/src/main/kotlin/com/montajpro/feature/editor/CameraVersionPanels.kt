package com.montajpro.feature.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import com.montajpro.core.engine.Difference
import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType
import com.montajpro.core.time.TimeFormat
import com.montajpro.ui.MpActionButton
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.MpSection
import com.montajpro.ui.MpTextDialog
import com.montajpro.ui.R
import com.montajpro.core.audio.AudioSync

/** Cameras of one moment: line them up by sound, then switch the picture between them. */
@Composable
internal fun MulticamPanel(
    project: Project,
    playheadUs: Long,
    sync: SyncState,
    onPick: () -> Unit,
    onSwitch: (Int) -> Unit,
    onClose: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = MpDimens.SpaceL)
            .padding(bottom = MpDimens.SpaceL).testTag("multicam-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        ToolPanelHeader(R.string.cam_title, onClose)
        val cams = project.multicam
        if (sync.working) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                CircularProgressIndicator(Modifier.padding(4.dp))
                Text(stringResource(R.string.cam_working))
            }
        }
        sync.problem?.let { Text(stringResource(it), color = MpColors.Danger, modifier = Modifier.testTag("cam-problem")) }
        if (sync.lined.any { it < AudioSync.TRUSTED }) {
            Text(stringResource(R.string.cam_unsure), color = MpColors.Warning, style = MaterialTheme.typography.bodySmall)
        }
        if (cams == null) {
            Text(stringResource(R.string.cam_hint), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
        } else {
            val under = project.mainTrack.clips.firstOrNull { playheadUs >= it.startUs && playheadUs < it.endUs }
            val showing = cams.angleOf(under?.media?.uri)
            Text(stringResource(R.string.cam_switch_hint), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
            cams.angles.forEachIndexed { i, angle ->
                MpActionButton(
                    MpIcons.Video,
                    stringResource(R.string.cam_angle, i + 1, angle.media.name),
                    { onSwitch(i) },
                    Modifier.fillMaxWidth().testTag("cam-angle-$i"),
                    enabled = !sync.working && showing >= 0,
                    selected = i == showing,
                )
            }
        }
        MpPrimaryButton(
            stringResource(if (cams == null) R.string.cam_pick else R.string.cam_pick_again),
            onPick,
            icon = MpIcons.Plus,
            enabled = !sync.working,
            modifier = Modifier.fillMaxWidth().testTag("cam-pick"),
        )
    }
}

/** Named copies of the project: keep one, compare it with now, or go back to it. */
@Composable
internal fun VersionsPanel(
    versions: List<ProjectVersion>,
    compare: Pair<ProjectVersion, List<Difference>>?,
    onSave: (String) -> Unit,
    onCompare: (ProjectVersion) -> Unit,
    onCloseCompare: () -> Unit,
    onRestore: (ProjectVersion) -> Unit,
    onDelete: (ProjectVersion) -> Unit,
    onClose: () -> Unit,
) {
    var naming by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = MpDimens.SpaceL)
            .padding(bottom = MpDimens.SpaceL).testTag("versions-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        ToolPanelHeader(R.string.version_title, onClose)
        Text(stringResource(R.string.version_hint), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
        MpPrimaryButton(
            stringResource(R.string.version_save),
            { naming = true },
            icon = MpIcons.Bookmark,
            modifier = Modifier.fillMaxWidth().testTag("version-save"),
        )
        if (versions.isEmpty()) {
            Text(stringResource(R.string.version_empty), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
        }
        versions.forEachIndexed { i, v ->
            Row(
                Modifier.fillMaxWidth().clickable { onCompare(v) }.padding(vertical = 4.dp).testTag("version-$i"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(v.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    Text(
                        "${android.text.format.DateFormat.format("yyyy/MM/dd HH:mm", v.savedAtMs)} · ${TimeFormat.short(v.durationUs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MpColors.Muted,
                    )
                }
                MpIconButton(MpIcons.Trash, stringResource(R.string.version_delete), { onDelete(v) })
            }
        }
    }
    if (naming) {
        MpTextDialog(
            title = stringResource(R.string.version_name),
            initial = stringResource(R.string.version_default_name, versions.size + 1),
            onConfirm = {
                naming = false
                onSave(it)
            },
            onDismiss = { naming = false },
        )
    }
    compare?.let { (version, differences) ->
        AlertDialog(
            onDismissRequest = onCloseCompare,
            title = { Text(stringResource(R.string.version_compare_title, version.name)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.testTag("version-compare")) {
                    if (differences.isEmpty()) Text(stringResource(R.string.version_same))
                    differences.forEach { Text("• " + differenceText(it)) }
                }
            },
            confirmButton = {
                TextButton(onClick = { onRestore(version) }, modifier = Modifier.testTag("version-restore")) {
                    Text(stringResource(R.string.version_restore))
                }
            },
            dismissButton = {
                TextButton(onClick = onCloseCompare, modifier = Modifier.testTag("version-compare-close")) {
                    Text(stringResource(R.string.common_close))
                }
            },
        )
    }
}

@Composable
private fun differenceText(d: Difference): String = when (d) {
    is Difference.Length -> stringResource(R.string.version_diff_length, TimeFormat.short(d.thenUs), TimeFormat.short(d.nowUs))
    is Difference.Clips -> stringResource(R.string.version_diff_clips, stringResource(trackTypeName(d.type)), d.then, d.now)
    is Difference.Texts -> stringResource(R.string.version_diff_texts, d.added, d.removed, d.changed)
    is Difference.Looks -> stringResource(R.string.version_diff_looks, d.changedClips)
    is Difference.Shape -> stringResource(R.string.version_diff_shape)
}

/** Words said in the film, as its captions hold them, with notes and markers: tap one to go there. */
@Composable
internal fun SpeechSearch(project: Project, onSeek: (Long) -> Unit) {
    var query by remember { mutableStateOf("") }
    MpSection(stringResource(R.string.search_title), icon = MpIcons.Search, startOpen = false, tag = "tt-search") {
        Column(verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
            Text(stringResource(R.string.search_hint), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(60) },
                singleLine = true,
                label = { Text(stringResource(R.string.search_field)) },
                modifier = Modifier.fillMaxWidth().testTag("search-field"),
            )
            val words = query.trim()
            if (words.length >= 2) {
                val found = searchFilm(project, words)
                if (found.isEmpty()) {
                    Text(stringResource(R.string.search_none), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
                }
                found.take(SEARCH_MOST).forEachIndexed { i, (at, text) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onSeek(at) }.padding(vertical = 4.dp).testTag("search-hit-$i"),
                        horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
                    ) {
                        Text(TimeFormat.short(at), color = MpColors.Muted, style = MaterialTheme.typography.bodySmall)
                        Text(text, maxLines = 2, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

private const val SEARCH_MOST = 30

/** Arabic letters that people write in more than one way are matched as one. */
internal fun foldArabic(text: String): String = buildString {
    for (c in text.lowercase()) {
        when (c) {
            'أ', 'إ', 'آ', 'ٱ' -> append('ا')
            'ة' -> append('ه')
            'ى' -> append('ي')
            'ؤ' -> append('و')
            'ئ' -> append('ي')
            in '\u064B'..'\u0652', '\u0640' -> Unit
            else -> append(c)
        }
    }
}

/** Captions, time notes and the moments they are at, that hold [query]. */
internal fun searchFilm(project: Project, query: String): List<Pair<Long, String>> {
    val wanted = foldArabic(query)
    val captions = project.tracks.filter { it.type == TrackType.TEXT }.flatMap { it.clips }
        .mapNotNull { c -> c.text?.takeIf { foldArabic(it).contains(wanted) }?.let { c.startUs to it } }
    val notes = project.timeNotes.filter { foldArabic(it.text).contains(wanted) }.map { it.atUs to it.text }
    return (captions + notes).sortedBy { it.first }
}
