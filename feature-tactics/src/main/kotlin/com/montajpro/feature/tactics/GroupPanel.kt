package com.montajpro.feature.tactics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.montajpro.core.tactics.AlignEdge
import com.montajpro.ui.MpActionButton
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpTextDialog
import com.montajpro.ui.R

/** Several elements chosen together: moved by dragging any of them, and lined up or changed as one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GroupPanel(viewModel: TacticStudioViewModel, state: StudioUiState) {
    val count = state.group.size
    val some = count > 0
    var naming by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(MpDimens.SpaceM).testTag("tactics-group"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.tactics_group_title, count),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f).testTag("tactics-group-count"),
            )
            MpIconButton(MpIcons.Close, stringResource(R.string.common_close), viewModel::toggleMulti, Modifier.testTag("tactics-group-close"))
        }
        Text(stringResource(R.string.tactics_group_hint), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS), verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
            MpActionButton(MpIcons.SelectAll, stringResource(R.string.tactics_group_all), viewModel::chooseAll, Modifier.testTag("tactics-group-all"))
            MpActionButton(MpIcons.Close, stringResource(R.string.tactics_group_none), viewModel::clearGroup, Modifier.testTag("tactics-group-none"), enabled = some)
            MpActionButton(MpIcons.Duplicate, stringResource(R.string.tactics_group_duplicate), viewModel::duplicateGroup, Modifier.testTag("tactics-group-duplicate"), enabled = some)
            MpActionButton(MpIcons.EyeOff, stringResource(R.string.tactics_group_hide), { viewModel.setGroupHidden(true) }, Modifier.testTag("tactics-group-hide"), enabled = some)
            MpActionButton(MpIcons.Eye, stringResource(R.string.tactics_group_show), { viewModel.setGroupHidden(false) }, Modifier.testTag("tactics-group-show"), enabled = some)
            MpActionButton(MpIcons.Lock, stringResource(R.string.tactics_group_lock), { viewModel.setGroupLocked(true) }, Modifier.testTag("tactics-group-lock"), enabled = some)
            MpActionButton(MpIcons.Unlock, stringResource(R.string.tactics_group_unlock), { viewModel.setGroupLocked(false) }, Modifier.testTag("tactics-group-unlock"), enabled = some)
            MpActionButton(MpIcons.Trash, stringResource(R.string.tactics_group_delete), viewModel::deleteGroup, Modifier.testTag("tactics-group-delete"), enabled = some)
            MpActionButton(MpIcons.SaveTactic, stringResource(R.string.tactics_library_save), { naming = true }, Modifier.testTag("tactics-group-save"), enabled = some)
        }
        if (naming) {
            MpTextDialog(
                title = stringResource(R.string.tactics_library_name),
                initial = stringResource(R.string.tactics_library_default_name),
                onConfirm = { name ->
                    viewModel.saveToLibrary(name)
                    naming = false
                },
                onDismiss = { naming = false },
            )
        }
        Text(stringResource(R.string.tactics_group_align), style = MaterialTheme.typography.labelMedium, color = MpColors.Muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS), verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
            val two = count >= 2
            listOf(
                Triple(AlignEdge.LEFT, MpIcons.AlignLeft, R.string.tactics_align_left),
                Triple(AlignEdge.CENTRE_X, MpIcons.AlignCentreX, R.string.tactics_align_centre_x),
                Triple(AlignEdge.RIGHT, MpIcons.AlignRight, R.string.tactics_align_right),
                Triple(AlignEdge.TOP, MpIcons.AlignTop, R.string.tactics_align_top),
                Triple(AlignEdge.CENTRE_Y, MpIcons.AlignMiddle, R.string.tactics_align_centre_y),
                Triple(AlignEdge.BOTTOM, MpIcons.AlignBottom, R.string.tactics_align_bottom),
            ).forEach { (edge, icon, label) ->
                MpActionButton(icon, stringResource(label), { viewModel.alignGroup(edge) }, Modifier.testTag("tactics-align-${edge.name}"), enabled = two)
            }
            MpActionButton(MpIcons.SpreadAcross, stringResource(R.string.tactics_spread_across), { viewModel.distributeGroup(true) }, Modifier.testTag("tactics-spread-across"), enabled = count >= 3)
            MpActionButton(MpIcons.SpreadDown, stringResource(R.string.tactics_spread_down), { viewModel.distributeGroup(false) }, Modifier.testTag("tactics-spread-down"), enabled = count >= 3)
        }
        Text(stringResource(R.string.tactics_color), style = MaterialTheme.typography.labelMedium, color = MpColors.Muted)
        QuickColors(current = null, tag = "tactics-group-colour", allowNone = false, onChoose = { it?.let(viewModel::colourGroup) })
    }
}
