package com.montajpro.feature.export

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.montajpro.core.export.ExportSettings
import com.montajpro.core.export.FileFormat
import com.montajpro.core.export.Quality
import com.montajpro.core.export.Resolution
import com.montajpro.core.export.VideoCodecChoice
import com.montajpro.core.model.AspectRatio
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

/** Keys of the data passed to and from [ExportWorker]. */
internal object ExportKeys {
    const val PROJECT = "project"
    const val RESOLUTION = "resolution"
    const val FRAME_RATE = "frameRate"
    const val CODEC = "codec"
    const val QUALITY = "quality"
    const val AUDIO_BITRATE = "audioBitrate"
    const val SAMPLE_RATE = "sampleRate"
    const val ASPECT = "aspect"
    const val FORMAT = "format"
    const val TARGET_MB = "targetMb"
    const val PART_SECONDS = "partSeconds"
    const val SEQUENCE_FPS = "sequenceFps"
    const val PARTS = "parts"
    const val MIME = "mime"

    const val PERCENT = "percent"
    const val URI = "uri"
    const val WIDTH = "width"
    const val HEIGHT = "height"
    const val DURATION_MS = "durationMs"
    const val SIZE_BYTES = "sizeBytes"
    const val ERROR = "error"
}

/** Everything one export needs, besides the saved project itself. */
data class ExportRequest(
    val projectId: String,
    val settings: ExportSettings,
    /** Overrides the project's aspect for this export only; the project is not changed. */
    val aspect: AspectRatio?,
) {
    fun toData(): Data = workDataOf(
        ExportKeys.PROJECT to projectId,
        ExportKeys.RESOLUTION to settings.resolution.name,
        ExportKeys.FRAME_RATE to settings.frameRate,
        ExportKeys.CODEC to settings.codec.name,
        ExportKeys.QUALITY to settings.quality.name,
        ExportKeys.AUDIO_BITRATE to settings.audioBitrate,
        ExportKeys.SAMPLE_RATE to settings.sampleRate,
        ExportKeys.ASPECT to aspect?.name,
        ExportKeys.FORMAT to settings.format.name,
        ExportKeys.TARGET_MB to settings.targetMegabytes,
        ExportKeys.PART_SECONDS to settings.partSeconds,
        ExportKeys.SEQUENCE_FPS to settings.sequenceFps,
    )

    companion object {
        fun from(data: Data): ExportRequest? {
            val projectId = data.getString(ExportKeys.PROJECT) ?: return null
            val defaults = ExportSettings()
            val settings = ExportSettings(
                resolution = named<Resolution>(data.getString(ExportKeys.RESOLUTION)) ?: defaults.resolution,
                frameRate = data.getInt(ExportKeys.FRAME_RATE, defaults.frameRate),
                codec = named<VideoCodecChoice>(data.getString(ExportKeys.CODEC)) ?: defaults.codec,
                quality = named<Quality>(data.getString(ExportKeys.QUALITY)) ?: defaults.quality,
                audioBitrate = data.getInt(ExportKeys.AUDIO_BITRATE, defaults.audioBitrate),
                sampleRate = data.getInt(ExportKeys.SAMPLE_RATE, defaults.sampleRate),
                format = named<FileFormat>(data.getString(ExportKeys.FORMAT)) ?: defaults.format,
                targetMegabytes = data.getInt(ExportKeys.TARGET_MB, 0),
                partSeconds = data.getInt(ExportKeys.PART_SECONDS, 0),
                sequenceFps = data.getInt(ExportKeys.SEQUENCE_FPS, defaults.sequenceFps),
            )
            return ExportRequest(projectId, settings, named<AspectRatio>(data.getString(ExportKeys.ASPECT)))
        }

        private inline fun <reified T : Enum<T>> named(name: String?): T? =
            enumValues<T>().firstOrNull { it.name == name }
    }
}

/** One export runs at a time, because they share the device's hardware encoder. */
@Singleton
class ExportScheduler @Inject constructor(@ApplicationContext private val context: Context) {

    private val manager get() = WorkManager.getInstance(context)

    val jobs: Flow<List<WorkInfo>> get() = manager.getWorkInfosForUniqueWorkFlow(UNIQUE_NAME)

    fun start(request: ExportRequest): UUID {
        val work = OneTimeWorkRequestBuilder<ExportWorker>()
            .setInputData(request.toData())
            .addTag(tag(request.projectId))
            .build()
        manager.enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.REPLACE, work)
        return work.id
    }

    /** Runs the exports one after another, as one job; a failure stops the rest. */
    fun startSeries(requests: List<ExportRequest>): List<UUID> {
        val works = requests.map { request ->
            OneTimeWorkRequestBuilder<ExportWorker>()
                .setInputData(request.toData())
                .addTag(tag(request.projectId))
                .build()
        }
        var chain = manager.beginUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.REPLACE, works.first())
        for (work in works.drop(1)) chain = chain.then(work)
        chain.enqueue()
        return works.map { it.id }
    }

    fun cancel() {
        manager.cancelUniqueWork(UNIQUE_NAME)
    }

    companion object {
        const val UNIQUE_NAME = "montaj-export"

        fun tag(projectId: String) = "project:$projectId"
    }
}
