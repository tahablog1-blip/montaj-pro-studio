package com.montajpro.feature.effects

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import com.montajpro.core.model.Clip
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.R

/** Where a video or picture over the main video sits: its place, size, turn and opacity, with keyframes. */
@Composable
fun OverlayPanel(
    clip: Clip,
    playhead: () -> Long,
    actions: LookActions,
    onSplit: () -> Unit,
    onCorner: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = MpDimens.SpaceL).testTag("overlay-panel")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.overlay_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            MpIconButton(MpIcons.Pip, stringResource(R.string.overlay_corner), onCorner, Modifier.testTag("overlay-corner"))
            MpIconButton(MpIcons.SplitScreen, stringResource(R.string.overlay_split), onSplit, Modifier.testTag("overlay-split"))
            MpIconButton(MpIcons.Close, stringResource(R.string.common_close), onClose, Modifier.testTag("panel-close"))
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = MpDimens.SpaceL)) {
            TransformControls(clip, playhead, actions)
        }
    }
}
