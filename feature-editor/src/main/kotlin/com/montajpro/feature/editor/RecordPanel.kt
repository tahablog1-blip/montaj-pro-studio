package com.montajpro.feature.editor

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.R
import com.montajpro.ui.ltr
import java.io.File
import kotlinx.coroutines.delay

/** Records the voice from the microphone and puts it on the voice track at the playhead. */
@Composable
fun RecordPanel(onRecorded: (File) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val recorder = remember { VoiceRecorder(context.applicationContext) }
    var recording by remember { mutableStateOf(false) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var level by remember { mutableFloatStateOf(0f) }
    var failed by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }

    fun begin() {
        failed = !recorder.start()
        recording = recorder.isRecording
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        if (granted) begin()
    }
    DisposableEffect(Unit) { onDispose { recorder.cancel() } }
    LaunchedEffect(recording) {
        while (recording) {
            elapsed = recorder.elapsedMs
            level = recorder.level()
            if (elapsed >= MAX_MS) {
                recording = false
                recorder.stop()?.let(onRecorded)
            }
            delay(80)
        }
    }

    Column(
        Modifier.fillMaxWidth().padding(horizontal = MpDimens.SpaceL).testTag("record-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.record_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            MpIconButton(MpIcons.Close, stringResource(R.string.common_close), onClose, Modifier.testTag("panel-close"))
        }
        Text(
            stringResource(if (recording) R.string.record_running else R.string.record_hint),
            color = MpColors.Muted,
            style = MaterialTheme.typography.bodySmall,
        )
        ltr(String.format(java.util.Locale.US, "%d:%02d", elapsed / 60_000, elapsed / 1000 % 60)).let {
            Text(it, style = MaterialTheme.typography.headlineMedium)
        }
        LinearProgressIndicator(progress = { level }, modifier = Modifier.fillMaxWidth().height(6.dp))
        val label = stringResource(if (recording) R.string.record_stop else R.string.record_start)
        Box(
            Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(if (recording) MpColors.Danger else MpColors.Violet)
                .clickable(role = Role.Button, onClickLabel = label) {
                    if (recording) {
                        recording = false
                        recorder.stop()?.let(onRecorded)
                        elapsed = 0
                        level = 0f
                    } else {
                        val has = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                        if (has) begin() else permission.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
                .testTag("record-button"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (recording) MpIcons.Stop else MpIcons.Mic, label, tint = Color.White, modifier = Modifier.size(32.dp))
        }
        Text(label, style = MaterialTheme.typography.labelLarge)
        if (failed) Text(stringResource(R.string.record_failed), color = MpColors.Danger)
        if (denied) Text(stringResource(R.string.record_denied), color = MpColors.Danger)
        Text(stringResource(R.string.record_where), color = MpColors.Muted, style = MaterialTheme.typography.bodySmall)
    }
}

private const val MAX_MS = 30 * 60_000L
