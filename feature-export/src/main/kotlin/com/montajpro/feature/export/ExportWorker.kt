@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.montajpro.feature.export

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.media3.transformer.ExportException
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.montajpro.ai.GifMaker
import com.montajpro.core.domain.ProjectRepository
import com.montajpro.core.export.ExportMath
import com.montajpro.core.export.FileFormat
import com.montajpro.core.export.QuickTime
import com.montajpro.core.export.Resolution
import com.montajpro.core.render.RenderPlanner
import com.montajpro.media.GalleryExporter
import com.montajpro.rendering.ExportEngine
import com.montajpro.ui.R
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

/** Renders a saved project to an MP4, MOV or GIF and puts it in the gallery. Survives leaving the screen. */
@HiltWorker
class ExportWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val projects: ProjectRepository,
    private val engine: ExportEngine,
    private val gallery: GalleryExporter,
    private val gifs: GifMaker,
    private val frames: com.montajpro.ai.FrameSequenceMaker,
    private val sounds: com.montajpro.media.AudioExtractor,
    private val wavs: com.montajpro.media.WavMaker,
) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val request = ExportRequest.from(inputData) ?: return failure("missing request")
        val folder = File(applicationContext.cacheDir, "exports")
        val output = File(folder, "$id.mp4")
        val gif = File(folder, "$id.gif")
        // Sound-only and picture-sequence files are made from the finished video.
        val made = File(folder, "$id.made")
        return try {
            val stored = projects.load(request.projectId) ?: return failure("project not found")
            val project = request.aspect?.let { stored.copy(aspect = it) } ?: stored
            val plan = RenderPlanner.plan(project) ?: return failure("nothing to export")

            output.parentFile?.mkdirs()
            // Files left behind if the process was killed during an earlier export.
            output.parentFile?.listFiles()?.forEach { it.delete() }
            enterForeground(project.name)

            val format = request.settings.format
            // A GIF is made from a small, quiet video, which is all it can show.
            val settings = when {
                format == FileFormat.GIF ->
                    request.settings.copy(resolution = Resolution.P480, frameRate = minOf(request.settings.frameRate, 24))
                // Only the sound is kept, so the picture is made as small and quick as it can be.
                format.isSound -> request.settings.copy(resolution = Resolution.P480, frameRate = 24, targetMegabytes = 0)
                format == FileFormat.FRAMES -> request.settings.copy(targetMegabytes = 0, quality = com.montajpro.core.export.Quality.HIGH)
                else -> request.settings
            }
            val share = if (format.isVideo) 100 else 70
            var reported = -1
            val report = { percent: Int ->
                if (percent != reported) {
                    reported = percent
                    setProgressAsync(workDataOf(ExportKeys.PERCENT to percent))
                    notifications().notify(NOTIFICATION_ID, notification(project.name, percent))
                }
            }
            val outcome = engine.export(plan, ExportMath.frameSize(project, settings.resolution), settings, output) { percent ->
                report(percent * share / 100)
            }
            // Files of one series go out side by side, so each name says its shape.
            val shape = request.aspect?.takeIf { it.w > 0 }?.let { "-${it.w}x${it.h}" }.orEmpty()
            val name = fileName(project.name + shape, format.extension)
            var width = outcome.width
            var height = outcome.height
            var durationMs = outcome.durationMs
            val uri = when (format) {
                FileFormat.GIF -> {
                    val made = gifs.make(output, gif) { percent -> report(share + percent * (100 - share) / 100) }
                    width = made.width
                    height = made.height
                    durationMs = made.durationMs
                    gallery.saveGif(gif, name)
                }

                FileFormat.MOV -> {
                    QuickTime.mark(output)
                    gallery.saveVideo(output, name, format.mimeType)
                }

                FileFormat.MP4 -> gallery.saveVideo(output, name)

                FileFormat.M4A, FileFormat.WAV -> {
                    val m4a = if (format == FileFormat.M4A) made else File(folder, "$id.m4a")
                    try {
                        if (!sounds.extract(android.net.Uri.fromFile(output), 0, Long.MAX_VALUE, m4a)) return failure(NO_SOUND)
                        report(share + (100 - share) / 2)
                        width = 0
                        height = 0
                        if (format == FileFormat.WAV) {
                            if (!wavs.make(m4a, made)) return failure(NO_SOUND)
                        }
                        gallery.saveSound(made, name, format.mimeType)
                    } finally {
                        if (m4a != made) m4a.delete()
                    }
                }

                FileFormat.FRAMES -> {
                    val result = frames.make(output, made, settings.sequenceFps) { percent ->
                        report(share + percent * (100 - share) / 100)
                    }
                    width = result.width
                    height = result.height
                    durationMs = result.durationMs
                    gallery.saveDownload(made, name, format.mimeType)
                }
            }
            // A long video is also saved in parts, for a WhatsApp status and the like.
            var parts = 1
            if (format.isVideo && settings.partSeconds > 0) {
                val ranges = ExportMath.parts(outcome.durationMs * 1000, settings.partSeconds * 1_000_000L)
                if (ranges.size > 1) {
                    ranges.forEachIndexed { index, range ->
                        val piece = File(folder, "$id-${index + 1}.mp4")
                        try {
                            engine.cut(output, range.first, range.last + 1, piece, settings)
                            gallery.saveVideo(piece, partName(name, index + 1, format.extension))
                        } finally {
                            piece.delete()
                        }
                    }
                    parts = ranges.size
                }
            }
            Result.success(
                workDataOf(
                    ExportKeys.URI to uri.toString(),
                    ExportKeys.MIME to format.mimeType,
                    ExportKeys.WIDTH to width,
                    ExportKeys.HEIGHT to height,
                    ExportKeys.DURATION_MS to durationMs,
                    ExportKeys.SIZE_BYTES to when {
                        format == FileFormat.GIF -> gif.length()
                        format.isVideo -> outcome.sizeBytes
                        else -> made.length()
                    },
                    ExportKeys.PARTS to parts,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: ExportException) {
            Log.e(TAG, "Export failed: ${e.errorCodeName}", e)
            failure(ExportFailure.of(e.errorCodeName))
        } catch (e: Exception) {
            // Anything else (full disk, revoked permission, damaged file) must reach the user too.
            Log.e(TAG, "Export failed", e)
            failure(ExportFailure.of(e))
        } finally {
            output.delete()
            gif.delete()
            made.delete()
        }
    }

    private fun failure(reason: String): Result = Result.failure(workDataOf(ExportKeys.ERROR to reason))

    private suspend fun enterForeground(projectName: String) {
        val notification = notification(projectName, 0)
        val info = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM ->
                ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING)

            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)

            else -> ForegroundInfo(NOTIFICATION_ID, notification)
        }
        try {
            setForeground(info)
        } catch (e: IllegalStateException) {
            // Android refuses a foreground service if the app is already in the background.
            // The export still runs as ordinary work.
            Log.w(TAG, "Exporting without a foreground service", e)
        }
    }

    private fun notifications(): NotificationManager =
        applicationContext.getSystemService(NotificationManager::class.java)

    private fun notification(projectName: String, percent: Int): Notification {
        val context = applicationContext
        notifications().createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.export_channel),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.export_notification_title, projectName))
            .setContentText("$percent%")
            .setProgress(100, percent, percent == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(
                0,
                context.getString(R.string.common_cancel),
                WorkManager.getInstance(context).createCancelPendingIntent(id),
            )
            .build()
    }

    private fun partName(name: String, part: Int, extension: String): String =
        name.removeSuffix(".$extension") + "-part$part.mp4"

    private fun fileName(projectName: String, extension: String): String {
        val safe = projectName.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().take(60).ifEmpty { "video" }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        return "$safe-$stamp.$extension"
    }

    private companion object {
        const val TAG = "MontajExport"
        const val CHANNEL_ID = "export"
        const val NOTIFICATION_ID = 41
        val NO_SOUND = ExportFailure.NO_SOUND.name
    }
}
