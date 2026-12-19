package com.montajpro.feature.tactics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.montajpro.core.tactics.LinkShape
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.R

/** Shown while the followed players of a moving shape are being chosen on the picture. */
@Composable
internal fun LinkingPanel(viewModel: TacticStudioViewModel, linking: Linking) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(MpDimens.SpaceM).testTag("tactics-linking"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(linking.shape.labelRes),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            MpIconButton(
                MpIcons.Close, stringResource(R.string.common_cancel), viewModel::cancelLinking,
                Modifier.testTag("tactics-link-cancel"),
            )
        }
        Text(
            if (linking.shape.most == 2) {
                stringResource(R.string.tactics_link_pick_one)
            } else {
                stringResource(R.string.tactics_link_pick_many, linking.ids.size)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MpColors.Muted,
            modifier = Modifier.testTag("tactics-link-hint"),
        )
        if (linking.shape.most > 2) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MpIconButton(
                    MpIcons.Team, stringResource(R.string.tactics_link_alike), viewModel::linkAllAlike,
                    Modifier.testTag("tactics-link-alike"), enabled = !linking.full,
                )
                Text(stringResource(R.string.tactics_link_alike), style = MaterialTheme.typography.bodyMedium)
            }
            MpPrimaryButton(
                stringResource(R.string.tactics_link_done),
                viewModel::finishLinking,
                Modifier.fillMaxWidth().testTag("tactics-link-done"),
                icon = MpIcons.Check,
                enabled = linking.ready,
            )
        }
    }
}

internal val LinkShape.labelRes: Int
    get() = when (this) {
        LinkShape.LINE -> R.string.tactics_link_line
        LinkShape.ZONE -> R.string.tactics_link_zone
        LinkShape.ARROW -> R.string.tactics_link_arrow
        LinkShape.MEASURE -> R.string.tactics_link_measure
    }
