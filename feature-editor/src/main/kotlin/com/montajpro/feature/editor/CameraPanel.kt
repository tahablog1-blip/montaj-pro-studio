package com.montajpro.feature.editor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconAction
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.R

@Composable
fun CameraPanel(state: CameraState, controller: CameraController, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = MpDimens.SpaceL).padding(bottom = MpDimens.SpaceL).testTag("camera-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.camera_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            MpIconButton(MpIcons.Close, stringResource(R.string.common_close), onClose, Modifier.testTag("panel-close"))
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
            CameraTool.entries.forEach { tool ->
                MpIconAction(
                    cameraIcon(tool),
                    stringResource(cameraLabel(tool)),
                    { controller.run(tool) },
                    Modifier.testTag("camera-${tool.name.lowercase()}"),
                    enabled = state.running == null,
                )
            }
        }
        val running = state.running
        if (running != null) {
            Text(stringResource(cameraLabel(running)))
            LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.camera_working), color = MpColors.Muted, modifier = Modifier.weight(1f))
                MpIconButton(MpIcons.Stop, stringResource(R.string.camera_stop), controller::cancel, Modifier.testTag("camera-stop"))
            }
        } else {
            Text(stringResource(R.string.camera_hint), color = MpColors.Muted, style = MaterialTheme.typography.bodySmall)
        }
        state.done?.let { Text(stringResource(it, state.count), modifier = Modifier.testTag("camera-done")) }
        state.problem?.let { Text(stringResource(it), color = MpColors.Danger, modifier = Modifier.testTag("camera-problem")) }
    }
}

private fun cameraIcon(tool: CameraTool): ImageVector = when (tool) {
    CameraTool.STEADY -> MpIcons.Steady
    CameraTool.VERTICAL -> MpIcons.Vertical
    CameraTool.TALK_ZOOM -> MpIcons.ZoomIn
    CameraTool.HIGHLIGHTS -> MpIcons.Highlights
    CameraTool.MONTAGE -> MpIcons.Sparkle
}

private fun cameraLabel(tool: CameraTool): Int = when (tool) {
    CameraTool.STEADY -> R.string.camera_steady
    CameraTool.VERTICAL -> R.string.camera_vertical
    CameraTool.TALK_ZOOM -> R.string.camera_talk_zoom
    CameraTool.HIGHLIGHTS -> R.string.camera_highlights
    CameraTool.MONTAGE -> R.string.camera_montage
}
