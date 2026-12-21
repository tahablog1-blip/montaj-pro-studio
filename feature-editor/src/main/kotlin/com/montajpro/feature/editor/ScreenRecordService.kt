package com.montajpro.feature.editor

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.montajpro.ui.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import kotlin.math.min

/** Where a screen recording stands, seen by the editor while the service runs in the same process. */
object ScreenRecordings {
    private val recordingFlow = MutableStateFlow(false)
    private val finishedFlow = MutableStateFlow<File?>(null)
    val recording: StateFlow<Boolean> = recordingFlow.asStateFlow()

    /** The last finished recording, until the editor takes it. */
    val finished: StateFlow<File?> = finishedFlow.asStateFlow()

    internal fun started() { recordingFlow.value = true }

    internal fun stopped(file: File?) {
        recordingFlow.value = false
        if (file != null) finishedFlow.value = file
    }

    fun take(): File? = finishedFlow.value.also { finishedFlow.value = null }
}

/**
 * Records the phone's screen, and the microphone when the user allowed it, after they agreed in
 * Android's own dialog. A notification stays up the whole time with a button to stop.
 */
class ScreenRecordService : Service() {
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var recorder: MediaRecorder? = null
    private var file: File? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val code = intent.getIntExtra(EXTRA_CODE, Activity.RESULT_CANCELED)
                val data = IntentCompat.getParcelableExtra(intent, EXTRA_DATA, Intent::class.java)
                if (code != Activity.RESULT_OK || data == null || recorder != null) return START_NOT_STICKY
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), FOREGROUND_TYPE)
                if (!start(code, data)) finish()
            }
            ACTION_STOP -> finish()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    private fun start(code: Int, data: Intent): Boolean {
        val manager = getSystemService(MediaProjectionManager::class.java) ?: return false
        val metrics = resources.displayMetrics
        val (width, height) = size(metrics.widthPixels, metrics.heightPixels)
        val withSound = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val dir = File(filesDir, "recordings").apply { mkdirs() }
        val out = File(dir, "screen-${System.currentTimeMillis()}.mp4")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder()
        return try {
            if (withSound) r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setOutputFile(out.absolutePath)
            r.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            r.setVideoSize(width, height)
            r.setVideoFrameRate(FRAME_RATE)
            r.setVideoEncodingBitRate(BIT_RATE)
            if (withSound) {
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                r.setAudioSamplingRate(44_100)
                r.setAudioEncodingBitRate(128_000)
            }
            r.prepare()
            val p = manager.getMediaProjection(code, data) ?: run {
                r.release()
                return false
            }
            // Android 14 wants the callback before the display is made.
            p.registerCallback(
                object : MediaProjection.Callback() {
                    override fun onStop() = finish()
                },
                Handler(Looper.getMainLooper()),
            )
            display = p.createVirtualDisplay(
                "montaj-screen", width, height, metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, null,
            )
            r.start()
            projection = p
            recorder = r
            file = out
            ScreenRecordings.started()
            true
        } catch (e: Exception) {
            r.release()
            out.delete()
            false
        }
    }

    private fun finish() {
        val done = release()
        ScreenRecordings.stopped(done)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Stops everything; returns the recording when it holds something. */
    private fun release(): File? {
        val r = recorder ?: return null
        recorder = null
        val stopped = runCatching { r.stop() }.isSuccess
        r.release()
        display?.release()
        display = null
        projection?.stop()
        projection = null
        val out = file
        file = null
        return out?.takeIf { stopped && it.length() > 0 } ?: run { out?.delete(); null }
    }

    private fun notification(): android.app.Notification {
        NotificationManagerCompat.from(this).createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(getString(R.string.screen_channel))
                .build(),
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, ScreenRecordService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 2, it, PendingIntent.FLAG_IMMUTABLE)
        }
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle(getString(R.string.screen_recording))
            .setContentText(getString(R.string.screen_recording_hint))
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, getString(R.string.screen_stop), stop)
            .build()
    }

    companion object {
        private const val ACTION_START = "com.montajpro.screen.START"
        private const val ACTION_STOP = "com.montajpro.screen.STOP"
        private const val EXTRA_CODE = "code"
        private const val EXTRA_DATA = "data"
        private const val CHANNEL = "screen-recording"
        private const val NOTIFICATION_ID = 4107
        private const val FRAME_RATE = 30
        private const val BIT_RATE = 8_000_000
        private const val SHORT_SIDE = 1080
        private val FOREGROUND_TYPE =
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION else 0

        fun start(context: Context, code: Int, data: Intent) {
            val intent = Intent(context, ScreenRecordService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_CODE, code)
                .putExtra(EXTRA_DATA, data)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, ScreenRecordService::class.java).setAction(ACTION_STOP))
        }

        /** The screen's size with its short side at most 1080, both sides a multiple of 16 for the encoder. */
        internal fun size(width: Int, height: Int): Pair<Int, Int> {
            val scale = min(1f, SHORT_SIDE.toFloat() / min(width, height))
            fun round(v: Int) = ((v * scale).toInt() / 16 * 16).coerceAtLeast(16)
            return round(width) to round(height)
        }
    }
}
