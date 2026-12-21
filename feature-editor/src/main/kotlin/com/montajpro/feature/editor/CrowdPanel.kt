@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.montajpro.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.montajpro.core.audio.CrowdMoment
import com.montajpro.core.audio.CrowdReactions
import com.montajpro.core.time.TimeFormat
import com.montajpro.ui.MpActionButton
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.R

internal fun crowdSoundName(id: String): Int = when (id) {
    "amb1" -> R.string.crowd_sound_amb1
    "amb2" -> R.string.crowd_sound_amb2
    "amb3" -> R.string.crowd_sound_amb3
    "amb4" -> R.string.crowd_sound_amb4
    "bld1" -> R.string.crowd_sound_bld1
    "bld2" -> R.string.crowd_sound_bld2
    "bld3" -> R.string.crowd_sound_bld3
    "bld4" -> R.string.crowd_sound_bld4
    "ooh1" -> R.string.crowd_sound_ooh1
    "ooh2" -> R.string.crowd_sound_ooh2
    "ooh3" -> R.string.crowd_sound_ooh3
    "ooh4" -> R.string.crowd_sound_ooh4
    "goal1" -> R.string.crowd_sound_goal1
    "goal2" -> R.string.crowd_sound_goal2
    "goal3" -> R.string.crowd_sound_goal3
    "goal4" -> R.string.crowd_sound_goal4
    "goal5" -> R.string.crowd_sound_goal5
    "cel1" -> R.string.crowd_sound_cel1
    "cel2" -> R.string.crowd_sound_cel2
    "cel3" -> R.string.crowd_sound_cel3
    "cel4" -> R.string.crowd_sound_cel4
    "save1" -> R.string.crowd_sound_save1
    "save2" -> R.string.crowd_sound_save2
    "save3" -> R.string.crowd_sound_save3
    "foul1" -> R.string.crowd_sound_foul1
    "foul2" -> R.string.crowd_sound_foul2
    "foul3" -> R.string.crowd_sound_foul3
    "foul4" -> R.string.crowd_sound_foul4
    "boo1" -> R.string.crowd_sound_boo1
    "boo2" -> R.string.crowd_sound_boo2
    "boo3" -> R.string.crowd_sound_boo3
    "ten1" -> R.string.crowd_sound_ten1
    "ten2" -> R.string.crowd_sound_ten2
    "ten3" -> R.string.crowd_sound_ten3
    "ten4" -> R.string.crowd_sound_ten4
    "ch1" -> R.string.crowd_sound_ch1
    "ch2" -> R.string.crowd_sound_ch2
    "ch3" -> R.string.crowd_sound_ch3
    "ch4" -> R.string.crowd_sound_ch4
    "ch5" -> R.string.crowd_sound_ch5
    "ch6" -> R.string.crowd_sound_ch6
    "clap1" -> R.string.crowd_sound_clap1
    "clap2" -> R.string.crowd_sound_clap2
    "clap3" -> R.string.crowd_sound_clap3
    "fin1" -> R.string.crowd_sound_fin1
    "fin2" -> R.string.crowd_sound_fin2
    "fin3" -> R.string.crowd_sound_fin3
    "dis1" -> R.string.crowd_sound_dis1
    "dis2" -> R.string.crowd_sound_dis2
    "dis3" -> R.string.crowd_sound_dis3
    "trial1" -> R.string.crowd_sound_trial1
    "trial2" -> R.string.crowd_sound_trial2
    "trial3" -> R.string.crowd_sound_trial3
    else -> R.string.crowd_title
}

internal fun crowdMomentName(moment: CrowdMoment): Int = when (moment) {
    CrowdMoment.AMBIENCE -> R.string.crowd_moment_ambience
    CrowdMoment.BUILDUP -> R.string.crowd_moment_buildup
    CrowdMoment.NEAR_MISS -> R.string.crowd_moment_near_miss
    CrowdMoment.GOAL -> R.string.crowd_moment_goal
    CrowdMoment.CELEBRATION -> R.string.crowd_moment_celebration
    CrowdMoment.SAVE -> R.string.crowd_moment_save
    CrowdMoment.FOUL -> R.string.crowd_moment_foul
    CrowdMoment.PROTEST -> R.string.crowd_moment_protest
    CrowdMoment.TENSION -> R.string.crowd_moment_tension
    CrowdMoment.CHANT -> R.string.crowd_moment_chant
    CrowdMoment.CLAP -> R.string.crowd_moment_clap
    CrowdMoment.FINAL_WHISTLE -> R.string.crowd_moment_final_whistle
    CrowdMoment.DISAPPOINT -> R.string.crowd_moment_disappoint
}


internal fun crowdMomentIcon(moment: CrowdMoment) = when (moment) {
    CrowdMoment.GOAL -> MpIcons.Goal
    CrowdMoment.NEAR_MISS, CrowdMoment.DISAPPOINT -> MpIcons.Miss
    CrowdMoment.BUILDUP -> MpIcons.RunArrow
    CrowdMoment.CELEBRATION -> MpIcons.StarFull
    CrowdMoment.SAVE -> MpIcons.Ball
    CrowdMoment.FOUL, CrowdMoment.PROTEST -> MpIcons.Warning
    CrowdMoment.TENSION -> MpIcons.Clock
    CrowdMoment.CHANT, CrowdMoment.CLAP -> MpIcons.Music
    CrowdMoment.FINAL_WHISTLE -> MpIcons.Sfx
    CrowdMoment.AMBIENCE -> MpIcons.Team
}

/** What the stands panel can ask the editor to do. */
internal class CrowdActions(
    val detect: () -> Unit,
    val addHere: (CrowdMoment) -> Unit,
    val setKind: (Int, CrowdMoment) -> Unit,
    val remove: (Int) -> Unit,
    val seek: (Long) -> Unit,
    val setBed: (Boolean) -> Unit,
    val place: () -> Unit,
    val placeAgain: () -> Unit,
    val removeAll: () -> Unit,
    val duck: () -> Unit,
    val record: () -> Unit,
    val listen: (String) -> Unit,
    val add: (String) -> Unit,
    val close: () -> Unit,
)

/** The crowd of an Egyptian stadium answering the moments of the clip, under the commentary. */
@Composable
internal fun CrowdPanel(state: CrowdState, actions: CrowdActions) {
    var library by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = MpDimens.SpaceL).padding(bottom = MpDimens.SpaceL).testTag("crowd-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.crowd_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            MpIconButton(MpIcons.Close, stringResource(R.string.common_close), actions.close, Modifier.testTag("panel-close"))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
            MpActionButton(MpIcons.Bookmark, stringResource(R.string.crowd_tab_moments), { library = false }, Modifier.testTag("crowd-tab-moments"), selected = !library)
            MpActionButton(MpIcons.Music, stringResource(R.string.crowd_tab_library), { library = true }, Modifier.testTag("crowd-tab-library"), selected = library)
        }
        // One scroll for the whole body: the header stays, everything under it slides.
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).testTag("crowd-body"),
            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
        ) {
            if (library) CrowdLibrary(state, actions) else CrowdMoments(state, actions)
            Text(stringResource(R.string.crowd_note), color = MpColors.Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun CrowdMoments(state: CrowdState, actions: CrowdActions) {
    var adding by remember { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS), verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
        MpActionButton(MpIcons.Ai, stringResource(R.string.crowd_detect), actions.detect, Modifier.testTag("crowd-detect"), enabled = state.detectingPercent == null)
        Box {
            MpActionButton(MpIcons.Plus, stringResource(R.string.crowd_add_here), { adding = true }, Modifier.testTag("crowd-add-here"))
            MomentMenu(adding, { adding = false }) { actions.addHere(it); adding = false }
        }
        MpActionButton(MpIcons.Retry, stringResource(R.string.crowd_place_again), actions.placeAgain, Modifier.testTag("crowd-place-again"), enabled = state.moments.isNotEmpty())
        MpActionButton(MpIcons.Mic, stringResource(R.string.crowd_record), actions.record, Modifier.testTag("crowd-record"))
        MpActionButton(MpIcons.Volume, stringResource(R.string.crowd_duck), actions.duck, Modifier.testTag("crowd-duck"))
        MpActionButton(MpIcons.Trash, stringResource(R.string.crowd_remove), actions.removeAll, Modifier.testTag("crowd-remove"))
    }
    state.detectingPercent?.let { percent ->
        Text(stringResource(R.string.crowd_detecting, percent), style = MaterialTheme.typography.bodySmall)
        LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.crowd_bed), modifier = Modifier.weight(1f))
        Switch(state.withBed, actions.setBed, Modifier.testTag("crowd-bed"))
    }
    if (state.moments.isEmpty()) {
        Text(stringResource(R.string.crowd_empty), color = MpColors.Muted, style = MaterialTheme.typography.bodySmall)
    } else {
        Column {
            state.moments.forEachIndexed { index, moment ->
                var open by remember(index) { mutableStateOf(false) }
                Row(
                    Modifier.fillMaxWidth().testTag("crowd-moment-$index"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
                ) {
                    Text(
                        TimeFormat.short(moment.atUs),
                        Modifier.clickable { actions.seek(moment.atUs) }.padding(MpDimens.SpaceS),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Box(Modifier.weight(1f)) {
                        val name = stringResource(crowdMomentName(moment.moment))
                        Row(
                            Modifier.clip(MaterialTheme.shapes.small).background(MpColors.SurfaceHigh)
                                .clickable { open = true }.padding(horizontal = MpDimens.SpaceM, vertical = MpDimens.SpaceS),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
                        ) {
                            androidx.compose.material3.Icon(crowdMomentIcon(moment.moment), stringResource(R.string.crowd_moment_kind, name))
                            Text(name)
                        }
                        MomentMenu(open, { open = false }) { actions.setKind(index, it); open = false }
                    }
                    MpIconButton(MpIcons.Trash, stringResource(R.string.crowd_moment_remove), { actions.remove(index) })
                }
            }
        }
    }
    MpPrimaryButton(
        stringResource(R.string.crowd_place),
        actions.place,
        Modifier.fillMaxWidth().testTag("crowd-place"),
        icon = MpIcons.Team,
        enabled = state.moments.isNotEmpty() || state.withBed,
    )
}

@Composable
private fun MomentMenu(open: Boolean, dismiss: () -> Unit, pick: (CrowdMoment) -> Unit) {
    DropdownMenu(expanded = open, onDismissRequest = dismiss) {
        for (m in CrowdMoment.entries) {
            DropdownMenuItem(
                text = { Text(stringResource(crowdMomentName(m))) },
                onClick = { pick(m) },
                leadingIcon = { androidx.compose.material3.Icon(crowdMomentIcon(m), null) },
            )
        }
    }
}

@Composable
private fun CrowdLibrary(state: CrowdState, actions: CrowdActions) {
    var kind by rememberSaveable { mutableStateOf(CrowdMoment.GOAL) }
    // Categories slide sideways, so the sounds start right under them on any screen.
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
        for (m in CrowdMoment.entries) {
            MpActionButton(crowdMomentIcon(m), stringResource(crowdMomentName(m)), { kind = m }, Modifier.testTag("crowd-kind-${m.name.lowercase()}"), selected = m == kind)
        }
    }
    Text(stringResource(crowdMomentName(kind)), style = MaterialTheme.typography.titleSmall)
    Column {
        for (sound in CrowdReactions.of(kind)) {
            val playing = state.playingId == sound.id
            Row(Modifier.fillMaxWidth().testTag("crowd-sound-${sound.id}"), verticalAlignment = Alignment.CenterVertically) {
                MpIconButton(
                    if (playing) MpIcons.Stop else MpIcons.Play,
                    stringResource(if (playing) R.string.crowd_stop else R.string.crowd_listen),
                    { actions.listen(sound.id) },
                )
                Column(Modifier.weight(1f)) {
                    Text(stringResource(crowdSoundName(sound.id)))
                    Text(TimeFormat.short(sound.durationUs), color = MpColors.Muted, style = MaterialTheme.typography.bodySmall)
                }
                MpIconButton(MpIcons.Plus, stringResource(R.string.crowd_add), { actions.add(sound.id) })
            }
        }
    }
}
