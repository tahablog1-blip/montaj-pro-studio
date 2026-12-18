package com.montajpro.feature.editor

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.montajpro.ui.MpActionStyle
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpIconAction
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.R
import kotlinx.coroutines.delay
import java.io.File

private const val MIN_WPM = 80f
private const val MAX_WPM = 200f
private const val START_WPM = 130f
private const val COUNTDOWN = 3

/**
 * Films with the phone's camera while the script scrolls over the top half, like a teleprompter.
 * The finished take goes to [onFilmed] and the editor puts it on the main track.
 */
@Composable
fun TeleprompterCamera(startScript: String, onFilmed: (File) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(has(context, Manifest.permission.CAMERA)) }
    var withSound by remember { mutableStateOf(has(context, Manifest.permission.RECORD_AUDIO)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        allowed = result[Manifest.permission.CAMERA] == true || has(context, Manifest.permission.CAMERA)
        withSound = result[Manifest.permission.RECORD_AUDIO] == true || has(context, Manifest.permission.RECORD_AUDIO)
    }
    LaunchedEffect(Unit) {
        if (!allowed || !withSound) ask.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).testTag("teleprompter")) {
            if (!allowed) {
                Column(
                    Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(stringResource(R.string.film_needs_camera), color = Color.White, textAlign = TextAlign.Center)
                    MpIconAction(
                        MpIcons.Permission,
                        stringResource(R.string.film_allow),
                        { ask.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) },
                        Modifier.testTag("film-allow"),
                    )
                }
                MpIconButton(MpIcons.Close, stringResource(R.string.film_close), onClose, Modifier.align(Alignment.TopStart))
            } else {
                Filming(startScript, withSound, onFilmed, onClose)
            }
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
private fun Filming(startScript: String, withSound: Boolean, onFilmed: (File) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var front by remember { mutableStateOf(true) }
    var script by remember { mutableStateOf(startScript) }
    var wpm by remember { mutableFloatStateOf(START_WPM) }
    var textSize by remember { mutableIntStateOf(26) }
    var capture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var countdown by remember { mutableIntStateOf(0) }
    var problem by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val preview = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }

    DisposableEffect(front, owner) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        future.addListener({
            runCatching {
                val p = future.get()
                provider = p
                val shown = Preview.Builder().build().also { it.setSurfaceProvider(preview.surfaceProvider) }
                val recorder = Recorder.Builder()
                    .setQualitySelector(
                        QualitySelector.from(Quality.FHD, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)),
                    )
                    .build()
                val video = VideoCapture.withOutput(recorder)
                val side = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                p.unbindAll()
                p.bindToLifecycle(owner, side, shown, video)
                capture = video
            }.onFailure { problem = true }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            recording?.stop()
            recording = null
            capture = null
            provider?.unbindAll()
        }
    }

    fun start() {
        val video = capture ?: return
        val dir = File(context.filesDir, "recordings").apply { mkdirs() }
        val file = File(dir, "camera-${System.currentTimeMillis()}.mp4")
        var pending = video.output.prepareRecording(context, FileOutputOptions.Builder(file).build())
        if (withSound) pending = pending.withAudioEnabled()
        recording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            if (event is VideoRecordEvent.Finalize) {
                recording = null
                val ok = event.error == VideoRecordEvent.Finalize.ERROR_NONE || file.length() > 0
                if (ok) onFilmed(file) else { file.delete(); problem = true }
            }
        }
    }

    // The countdown, then filming starts and the script scrolls at the chosen speed.
    LaunchedEffect(countdown) {
        if (countdown <= 0) return@LaunchedEffect
        delay(1_000)
        if (countdown == 1) {
            countdown = 0
            start()
            val words = script.split(Regex("\\s+")).count { it.isNotBlank() }.coerceAtLeast(1)
            val ms = (words / wpm * 60_000f).toInt().coerceAtLeast(2_000)
            scroll.scrollTo(0)
            scroll.animateScrollTo(scroll.maxValue, tween(ms, easing = LinearEasing))
        } else {
            countdown -= 1
        }
    }

    val filming = recording != null
    Box(Modifier.fillMaxSize()) {
        AndroidView({ preview }, Modifier.fillMaxSize())

        // The script over the top half, near the lens so the eyes stay on the camera.
        Box(
            Modifier.fillMaxWidth().height(260.dp).padding(top = 56.dp, start = 12.dp, end = 12.dp)
                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(12.dp)),
        ) {
            if (filming || countdown > 0) {
                Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp)) {
                    Spacer(Modifier.height(60.dp))
                    Text(script, color = Color.White, fontSize = textSize.sp, lineHeight = (textSize * 1.4f).sp,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(180.dp))
                }
            } else {
                OutlinedTextField(
                    value = script,
                    onValueChange = { script = it },
                    placeholder = { Text(stringResource(R.string.film_script_hint)) },
                    modifier = Modifier.fillMaxSize().padding(8.dp).testTag("film-script"),
                )
            }
        }

        if (countdown > 0) {
            Text(
                countdown.toString(),
                color = Color.White,
                style = MaterialTheme.typography.displayLarge,
                modifier = Modifier.align(Alignment.Center).testTag("film-countdown"),
            )
        }

        Row(Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            MpIconButton(MpIcons.Close, stringResource(R.string.film_close), onClose, tint = Color.White)
            Row {
                MpIconButton(MpIcons.Smaller, stringResource(R.string.film_text_smaller),
                    { textSize = (textSize - 2).coerceAtLeast(16) }, tint = Color.White)
                MpIconButton(MpIcons.Bigger, stringResource(R.string.film_text_bigger),
                    { textSize = (textSize + 2).coerceAtMost(48) }, tint = Color.White)
                MpIconButton(MpIcons.Rotate, stringResource(R.string.film_flip), { front = !front },
                    Modifier.testTag("film-flip"), enabled = !filming && countdown == 0, tint = Color.White)
            }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.5f)).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (problem) Text(stringResource(R.string.film_failed), color = MpColors.Danger)
            if (!filming && countdown == 0) {
                Text(stringResource(R.string.film_speed, wpm.toInt()), color = Color.White)
                Slider(wpm, { wpm = it }, valueRange = MIN_WPM..MAX_WPM, modifier = Modifier.testTag("film-speed"))
            }
            if (filming) {
                MpIconAction(MpIcons.Stop, stringResource(R.string.film_stop), { recording?.stop() },
                    Modifier.testTag("film-stop"), style = MpActionStyle.PRIMARY)
            } else {
                MpIconAction(MpIcons.Camera, stringResource(R.string.film_start),
                    { problem = false; countdown = COUNTDOWN }, Modifier.testTag("film-start"),
                    enabled = capture != null && countdown == 0, style = MpActionStyle.PRIMARY)
            }
        }
    }
}

private fun has(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
