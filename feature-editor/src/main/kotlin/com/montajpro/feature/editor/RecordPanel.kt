package com.montajpro.feature.editor

import android.Manifest
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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

/**
 * Records the voice from the microphone and puts it on the voice track where recording began.
 * It can count down 3, 2, 1 first, and play the film while the person speaks over it.
 *
 * @param onBegin starts the film when asked to and gives the moment the recording begins.
 * @param onEnd stops the film.
 */
@Composable
fun RecordPanel(
    onBegin: (playFilm: Boolean) -> Long,
    onEnd: () -> Unit,
    onRecorded: (File, Long) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val recorder = remember { VoiceRecorder(context.applicationContext) }
    var recording by remember { mutableStateOf(false) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var level by remember { mutableFloatStateOf(0f) }
    var failed by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    var countIn by rememberSaveable { mutableStateOf(true) }
    var playFilm by rememberSaveable { mutableStateOf(true) }
    var counting by remember { mutableStateOf<Int?>(null) }
    var startedAt by remember { mutableLongStateOf(0L) }

    fun begin() {
        failed = !recorder.start()
        recording = recorder.isRecording
        if (recording) startedAt = onBegin(playFilm)
    }
    fun finish() {
        recording = false
        onEnd()
        recorder.stop()?.let { onRecorded(it, startedAt) }
        elapsed = 0
        level = 0f
    }
    fun go() {
        if (countIn) counting = COUNT_FROM else begin()
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        if (granted) go()
    }
    DisposableEffect(Unit) {
        onDispose {
            if (recorder.isRecording) onEnd()
            recorder.cancel()
        }
    }
    LaunchedEffect(counting) {
        val n = counting ?: return@LaunchedEffect
        delay(1_000)
        if (n <= 1) {
            counting = null
            begin()
        } else {
            counting = n - 1
        }
    }
    LaunchedEffect(recording) {
        while (recording) {
            elapsed = recorder.elapsedMs
            level = recorder.level()
            if (elapsed >= MAX_MS) finish()
            delay(80)
        }
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = MpDimens.SpaceL).testTag("record-panel"),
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
        counting?.let { n ->
            Text(n.toString(), style = MaterialTheme.typography.displayLarge, color = MpColors.Warning, modifier = Modifier.testTag("record-count"))
        }
        if (!recording && counting == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.record_count_in), modifier = Modifier.weight(1f))
                Switch(countIn, { countIn = it }, Modifier.testTag("record-count-in"))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.record_play_film), modifier = Modifier.weight(1f))
                Switch(playFilm, { playFilm = it }, Modifier.testTag("record-play-film"))
            }
        }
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
                        finish()
                    } else if (counting != null) {
                        counting = null
                    } else {
                        val has = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                        if (has) go() else permission.launch(Manifest.permission.RECORD_AUDIO)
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
private const val COUNT_FROM = 3
