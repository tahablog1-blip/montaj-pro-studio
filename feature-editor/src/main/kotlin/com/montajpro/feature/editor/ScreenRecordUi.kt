package com.montajpro.feature.editor

import android.Manifest
import android.app.Activity
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.R
import java.io.File

/**
 * Asks Android for leave to record the screen when [requested], starts the recording service,
 * shows a stop bar while it runs, and hands the finished film to [onFinished].
 */
@Composable
fun ScreenRecording(requested: Boolean, onHandled: () -> Unit, onFinished: (File) -> Unit) {
    val context = LocalContext.current
    val recording by ScreenRecordings.recording.collectAsStateWithLifecycle()
    val finished by ScreenRecordings.finished.collectAsStateWithLifecycle()

    val leave = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            ScreenRecordService.start(context, result.resultCode, data)
        }
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // Sound and the notification are optional; the screen is recorded either way.
        val manager = context.getSystemService(MediaProjectionManager::class.java)
        if (manager != null) leave.launch(manager.createScreenCaptureIntent())
    }

    LaunchedEffect(requested) {
        if (!requested) return@LaunchedEffect
        onHandled()
        val wanted = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissions.launch(wanted.toTypedArray())
    }

    LaunchedEffect(finished) {
        if (finished != null) ScreenRecordings.take()?.let(onFinished)
    }

    if (recording) {
        Popup(alignment = Alignment.TopCenter) {
            Row(
                Modifier.padding(top = 8.dp)
                    .background(MpColors.Danger, RoundedCornerShape(20.dp))
                    .padding(horizontal = 12.dp)
                    .testTag("screen-recording"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.screen_recording), color = Color.White)
                MpIconButton(
                    MpIcons.Stop,
                    stringResource(R.string.screen_stop),
                    { ScreenRecordService.stop(context) },
                    Modifier.testTag("screen-stop"),
                    tint = Color.White,
                )
            }
        }
    }
}
