@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.montajpro.feature.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.montajpro.core.audio.MadeSound
import com.montajpro.core.checks.CheckItem
import com.montajpro.core.checks.CheckKind
import com.montajpro.core.checks.LoudnessTarget
import com.montajpro.core.time.TimeFormat
import com.montajpro.ui.MpActionButton
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconAction
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.R

/** The names the sounds go by on the timeline and in the panel. */
internal fun madeSoundName(sound: MadeSound): Int = when (sound) {
    MadeSound.BLEEP -> R.string.sound_bleep
    MadeSound.CROWD -> R.string.sound_crowd
    MadeSound.CHEER -> R.string.sound_cheer
    MadeSound.GROAN -> R.string.sound_groan
    MadeSound.WHISTLE -> R.string.sound_whistle
    MadeSound.FINAL_WHISTLE -> R.string.sound_final_whistle
    MadeSound.CLICK -> R.string.sound_click
    MadeSound.TICK -> R.string.sound_tick
    MadeSound.DRUM_ROLL -> R.string.sound_drum_roll
}

private fun madeSoundIcon(sound: MadeSound) = when (sound) {
    MadeSound.CROWD, MadeSound.CHEER, MadeSound.GROAN -> MpIcons.Team
    MadeSound.WHISTLE, MadeSound.FINAL_WHISTLE -> MpIcons.Sfx
    MadeSound.BLEEP -> MpIcons.Mute
    MadeSound.CLICK, MadeSound.TICK -> MpIcons.Clock
    MadeSound.DRUM_ROLL -> MpIcons.Music
}

/** Stadium sounds and small effects made inside the app, free to use anywhere. */
@Composable
internal fun SoundsPanel(onAdd: (MadeSound) -> Unit, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = MpDimens.SpaceL).padding(bottom = MpDimens.SpaceL).testTag("sounds-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.sounds_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            MpIconButton(MpIcons.Close, stringResource(R.string.common_close), onClose, Modifier.testTag("panel-close"))
        }
        Text(stringResource(R.string.sounds_note), color = MpColors.Muted, style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS), verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
            for (sound in MadeSound.entries) {
                MpActionButton(
                    madeSoundIcon(sound),
                    stringResource(madeSoundName(sound)),
                    { onAdd(sound) },
                    Modifier.testTag("sound-${sound.name.lowercase()}"),
                )
            }
        }
    }
}

/** What to look at before export: the first seconds, long still shots and loudness. */
@Composable
internal fun ChecksPanel(state: ChecksState, onSeek: (Long) -> Unit, onRun: () -> Unit, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = MpDimens.SpaceL).padding(bottom = MpDimens.SpaceL).testTag("checks-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.checks_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            MpIconAction(MpIcons.Retry, stringResource(R.string.checks_again), onRun, Modifier.testTag("checks-again"), enabled = !state.measuring)
            MpIconButton(MpIcons.Close, stringResource(R.string.common_close), onClose, Modifier.testTag("panel-close"))
        }
        Column(
            Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
        ) {
            Text(stringResource(R.string.checks_picture), style = MaterialTheme.typography.titleSmall)
            if (state.items.isEmpty() && !state.measuring) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                    Icon(MpIcons.Check, contentDescription = null, tint = MpColors.Success)
                    Text(stringResource(R.string.checks_all_good))
                }
            }
            state.items.forEachIndexed { i, item -> CheckRow(item, Modifier.testTag("check-$i")) { onSeek(item.startUs) } }

            Text(stringResource(R.string.checks_loudness), style = MaterialTheme.typography.titleSmall)
            val loud = state.loudness
            when {
                state.measuring -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                    CircularProgressIndicator(Modifier.padding(4.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.checks_measuring))
                }
                loud == null -> Text(stringResource(R.string.checks_no_sound), color = MpColors.Muted)
                else -> {
                    Text(stringResource(R.string.checks_loudness_value, loud.lufs, loud.peakDb), modifier = Modifier.testTag("checks-loudness"))
                    if (loud.peakDb >= 0) Text(stringResource(R.string.checks_clipping), color = MpColors.Danger)
                    for (target in LoudnessTarget.entries) {
                        val change = loud.changeFor(target)
                        val line = when {
                            change == 0 -> stringResource(R.string.checks_target_ok, target.label, target.lufs)
                            change > 0 -> stringResource(R.string.checks_target_up, target.label, target.lufs, change)
                            else -> stringResource(R.string.checks_target_down, target.label, target.lufs, -change)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                            Icon(
                                if (change == 0) MpIcons.Check else MpIcons.Warning,
                                contentDescription = null,
                                tint = if (change == 0) MpColors.Success else MpColors.Warning,
                            )
                            Text(line, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Text(stringResource(R.string.checks_loudness_note), color = MpColors.Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun CheckRow(item: CheckItem, modifier: Modifier, onClick: () -> Unit) {
    val text = when (item.kind) {
        CheckKind.HOOK_NO_TEXT -> stringResource(R.string.check_hook_no_text)
        CheckKind.HOOK_SLOW_START -> stringResource(R.string.check_hook_slow)
        CheckKind.HOOK_FADE_IN -> stringResource(R.string.check_hook_fade)
        CheckKind.HOOK_QUIET -> stringResource(R.string.check_hook_quiet)
        CheckKind.LONG_SHOT -> stringResource(
            R.string.check_long_shot,
            TimeFormat.short(item.startUs),
            ((item.endUs - item.startUs) / 1_000_000L).toInt(),
        )
        CheckKind.BLACK_FRAMES -> stringResource(R.string.check_black, TimeFormat.short(item.startUs))
        CheckKind.SMALL_GAP -> stringResource(R.string.check_gap, TimeFormat.short(item.startUs))
        CheckKind.FLASH_FRAME -> stringResource(R.string.check_flash, TimeFormat.short(item.startUs))
        CheckKind.REPEATED_SHOT -> stringResource(R.string.check_repeat, TimeFormat.short(item.startUs))
    }
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Icon(MpIcons.Warning, contentDescription = null, tint = MpColors.Warning)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Clips kept for every project; tap one to add it at the playhead. */
@Composable
internal fun LibraryPanel(
    items: List<com.montajpro.core.model.MediaRef>,
    onAdd: (com.montajpro.core.model.MediaRef) -> Unit,
    onRemove: (com.montajpro.core.model.MediaRef) -> Unit,
    onClose: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = MpDimens.SpaceL).padding(bottom = MpDimens.SpaceL).testTag("library-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.library_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            MpIconButton(MpIcons.Close, stringResource(R.string.common_close), onClose, Modifier.testTag("panel-close"))
        }
        if (items.isEmpty()) {
            Text(stringResource(R.string.library_empty), color = MpColors.Muted, style = MaterialTheme.typography.bodySmall)
        }
        Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
            items.forEachIndexed { i, media ->
                Row(
                    Modifier.fillMaxWidth().clickable { onAdd(media) }.padding(vertical = 4.dp).testTag("library-$i"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
                ) {
                    val icon = when (media.kind) {
                        com.montajpro.core.model.MediaKind.VIDEO -> MpIcons.Video
                        com.montajpro.core.model.MediaKind.IMAGE -> MpIcons.Image
                        com.montajpro.core.model.MediaKind.AUDIO -> MpIcons.Music
                    }
                    Icon(icon, contentDescription = null, tint = MpColors.Muted)
                    Column(Modifier.weight(1f)) {
                        Text(media.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        if (media.durationUs > 0) {
                            Text(TimeFormat.short(media.durationUs), color = MpColors.Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    MpIconButton(MpIcons.Trash, stringResource(R.string.library_remove), { onRemove(media) })
                }
            }
        }
    }
}
