@file:androidx.annotation.OptIn(
    androidx.media3.common.util.UnstableApi::class,
    androidx.media3.common.util.ExperimentalApi::class,
)

package com.montajpro.rendering

import android.content.Context
import android.media.MediaCodecList
import androidx.media3.common.MimeTypes
import androidx.media3.transformer.AudioEncoderSettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.montajpro.core.export.ExportMath
import com.montajpro.core.export.ExportSettings
import com.montajpro.core.export.FrameSize
import com.montajpro.core.export.VideoCodecChoice
import com.montajpro.core.render.RenderPlan
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What was actually written, which may differ from the request if the encoder had to fall back. */
data class ExportOutcome(val width: Int, val height: Int, val durationMs: Long, val sizeBytes: Long)

/** Asks the device's real encoders what they can produce. */
object EncoderSupport {
    fun isSupported(codec: VideoCodecChoice, size: FrameSize, frameRate: Int): Boolean =
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            .asSequence()
            .filter { it.isEncoder }
            .filter { info -> info.supportedTypes.any { it.equals(codec.mimeType, ignoreCase = true) } }
            .any { info ->
                val video = info.getCapabilitiesForType(codec.mimeType).videoCapabilities
                    ?: return@any false
                val rate = frameRate.toDouble()
                // Portrait video is usually encoded sideways with rotation metadata.
                video.areSizeAndRateSupported(size.width, size.height, rate) ||
                    video.areSizeAndRateSupported(size.height, size.width, rate)
            }
}

class ExportEngine(private val context: Context, private val compositions: CompositionFactory) {

    /**
     * Writes an MP4 to [output]. Cancelling the calling coroutine cancels the export.
     *
     * @throws ExportException when Media3 cannot complete the export.
     */
    suspend fun export(
        plan: RenderPlan,
        size: FrameSize,
        settings: ExportSettings,
        output: File,
        onProgress: suspend (percent: Int) -> Unit,
    ): ExportOutcome = withContext(Dispatchers.Main) {
        val composition = compositions.create(plan, size, settings.frameRate, settings.sampleRate)
        val finished = CompletableDeferred<ExportResult>()
        val videoBitrate = ExportMath.chosenBitrate(size, settings, plan.durationUs)
        val encoders = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(videoBitrate).build())
            .setRequestedAudioEncoderSettings(AudioEncoderSettings.Builder().setBitrate(settings.audioBitrate).build())
            .build()
        val transformer = Transformer.Builder(context)
            .setVideoMimeType(settings.codec.mimeType)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(encoders)
            .addListener(
                object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        finished.complete(exportResult)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException,
                    ) {
                        finished.completeExceptionally(exportException)
                    }
                },
            )
            .build()

        transformer.start(composition, output.absolutePath)
        try {
            val progress = ProgressHolder()
            while (!finished.isCompleted) {
                if (transformer.getProgress(progress) == Transformer.PROGRESS_STATE_AVAILABLE) {
                    onProgress(progress.progress)
                }
                withTimeoutOrNull(POLL_MS) { finished.join() }
            }
        } catch (e: CancellationException) {
            transformer.cancel()
            output.delete()
            throw e
        }
        val result = finished.await()
        ExportOutcome(
            width = result.width,
            height = result.height,
            durationMs = result.approximateDurationMs,
            sizeBytes = output.length(),
        )
    }

    /** Copies the stretch [fromUs] until [toUs] of a finished video into [output]. */
    suspend fun cut(input: File, fromUs: Long, toUs: Long, output: File, settings: ExportSettings): Unit =
        withContext(Dispatchers.Main) {
            val item = androidx.media3.common.MediaItem.Builder()
                .setUri(android.net.Uri.fromFile(input))
                .setClippingConfiguration(
                    androidx.media3.common.MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionUs(fromUs)
                        .setEndPositionUs(toUs)
                        .build(),
                )
                .build()
            val finished = CompletableDeferred<Unit>()
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(settings.codec.mimeType)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(
                    object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            finished.complete(Unit)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException,
                        ) {
                            finished.completeExceptionally(exportException)
                        }
                    },
                )
                .build()
            transformer.start(androidx.media3.transformer.EditedMediaItem.Builder(item).build(), output.absolutePath)
            try {
                finished.await()
            } catch (e: CancellationException) {
                transformer.cancel()
                output.delete()
                throw e
            }
        }

    private companion object {
        const val POLL_MS = 300L
    }
}
