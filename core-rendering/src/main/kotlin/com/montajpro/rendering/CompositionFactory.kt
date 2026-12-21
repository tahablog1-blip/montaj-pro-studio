@file:androidx.annotation.OptIn(
    androidx.media3.common.util.UnstableApi::class,
    androidx.media3.common.util.ExperimentalApi::class,
)

package com.montajpro.rendering

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.SpeedParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import com.montajpro.audio.AudioFxProcessor
import com.montajpro.audio.ExactLengthProcessor
import com.montajpro.audio.VolumeEnvelopeProcessor
import com.montajpro.core.export.FrameSize
import com.montajpro.core.model.ClipSpeed
import com.montajpro.core.model.SpeedCurve
import com.montajpro.core.model.MediaKind
import com.montajpro.core.render.AudioLane
import com.montajpro.core.render.AudioSegment
import com.montajpro.core.render.RenderPlan
import com.montajpro.core.render.VideoSegment

/**
 * Turns a [RenderPlan] into a Media3 [Composition]. The preview player and the exporter both call
 * this, with only the frame size and output limits differing.
 */
class CompositionFactory(
    private val textRenderer: TextRenderer,
    private val graphicRenderer: GraphicRenderer,
    /** Without it, videos and pictures over the main video are left out. */
    private val overlayFrames: OverlayFrames? = null,
    /** Reads a file's loudness for sound bars; without it, sound bars are left out. */
    private val peaks: ((String) -> ByteArray?)? = null,
) {

    /**
     * @param maxFrameRate frames above this rate are dropped; no frames are ever invented.
     * @param sampleRate resample the final mix, or null to keep the source rate.
     */
    fun create(
        plan: RenderPlan,
        size: FrameSize,
        maxFrameRate: Int? = null,
        sampleRate: Int? = null,
    ): Composition {
        val stillFrameRate = maxFrameRate ?: PREVIEW_STILL_FRAME_RATE
        val mainHasAudio = plan.video.any { it.media.kind == MediaKind.VIDEO && it.media.hasAudio }

        val frameShape = size.width.toFloat() / size.height
        val videoItems = plan.video.map { videoItem(it, mainHasAudio, stillFrameRate, frameShape) }
        val sequences = mutableListOf(
            if (mainHasAudio) {
                EditedMediaItemSequence.withAudioAndVideoFrom(videoItems)
            } else {
                EditedMediaItemSequence.withVideoFrom(videoItems)
            },
        )
        plan.audioLanes.forEach { sequences.add(audioSequence(it)) }

        val videoEffects = mutableListOf<Effect>()
        if (maxFrameRate != null) {
            videoEffects.add(MaxFrameRateEffect(maxFrameRate))
        }
        videoEffects.add(Presentation.createForWidthAndHeight(size.width, size.height, Presentation.LAYOUT_SCALE_TO_FIT))
        // On the finished frame, and before what is drawn over it, so that graphics stay sharp.
        videoEffects.addAll(lookEffects(plan.video, plan.adjustments))
        val overlays = mutableListOf<TextureOverlay>()
        // Videos and pictures over the main one come first: everything drawn lies on top of them.
        if (plan.overlays.isNotEmpty() && overlayFrames != null) {
            overlays.add(OverlayVideoOverlay(plan.overlays, overlayFrames, textRenderer))
        }
        // The tactical drawing lies on the picture itself, under match graphics.
        if (plan.tactics.isNotEmpty()) overlays.add(TacticTrackOverlay(plan.tactics, graphicRenderer))
        if (plan.graphics.isNotEmpty()) {
            overlays.add(GraphicTrackOverlay(plan.graphics, plan.match, graphicRenderer))
        }
        if (plan.visualizers.isNotEmpty() && peaks != null) overlays.add(VisualizerOverlay(plan.visualizers, peaks))
        // Captions last: they stay readable over a graphic.
        if (plan.texts.isNotEmpty()) overlays.add(TextTrackOverlay(plan.texts, textRenderer))
        if (overlays.isNotEmpty()) videoEffects.add(OverlayEffect(overlays.toList()))
        val audioEffects = mutableListOf<AudioProcessor>()
        if (sampleRate != null) {
            audioEffects.add(SonicAudioProcessor().apply { setOutputSampleRateHz(sampleRate) })
        }

        return Composition.Builder(sequences)
            .setEffects(Effects(audioEffects, videoEffects))
            // Captions are drawn in SDR; HDR footage is tone mapped so colours stay correct.
            .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
            .build()
    }

    private fun videoItem(
        segment: VideoSegment,
        keepAudio: Boolean,
        stillFrameRate: Int,
        frameShape: Float,
    ): EditedMediaItem {
        val media = segment.media
        val isImage = media.kind == MediaKind.IMAGE
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(media.uri))
            .apply {
                if (isImage) {
                    setImageDurationMs((segment.durationUs + 500) / 1000)
                } else {
                    setClippingConfiguration(clipping(segment.inUs, segment.outUs))
                }
            }
            .build()

        val videoEffects = mutableListOf<Effect>()
        if (segment.rotationDegrees != 0 || segment.mirrored) {
            videoEffects.add(
                ScaleAndRotateTransformation.Builder()
                    .setScale(if (segment.mirrored) -1f else 1f, 1f)
                    // Media3 rotates counter-clockwise; the editor's button turns clockwise.
                    .setRotationDegrees(((360 - segment.rotationDegrees) % 360).toFloat())
                    .build(),
            )
        }
        // Cropped from the source at its own resolution, after it has been turned the right way up.
        if (segment.fillFrame) {
            videoEffects.add(Presentation.createForAspectRatio(frameShape, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP))
        }
        GradeLuts.effectFor(segment.color)?.let(videoEffects::add)
        val audible = keepAudio && !isImage && media.hasAudio
        val audioProcessors: List<AudioProcessor> = if (audible) {
            AudioFxProcessor.forClip(segment.audio) + listOfNotNull(
                VolumeEnvelopeProcessor.createIfNeeded(
                    segment.durationUs,
                    segment.volumePercent,
                    segment.fadeInUs,
                    segment.fadeOutUs,
                    segment.volumePoints,
                ),
            )
        } else {
            emptyList()
        }

        val builder = EditedMediaItem.Builder(mediaItem)
            .setDurationUs(if (isImage) segment.durationUs else media.durationUs)
            .setRemoveAudio(!audible)
            .setEffects(Effects(audioProcessors, videoEffects))
        if (isImage) builder.setFrameRate(stillFrameRate)
        val curved = !isImage && segment.speedCurve != SpeedCurve.NONE
        if (curved) {
            val steps = ClipSpeed.steps(segment.speedPercent, segment.speedCurve)
            builder.setSpeed(SpeedParameters(SteppedSpeed(steps, segment.outUs - segment.inUs), segment.keepPitch))
            if (steps.any { it > ClipSpeed.NORMAL }) builder.setFrameRate(MAX_SPED_UP_FRAME_RATE)
        } else if (!isImage && segment.speedPercent != ClipSpeed.NORMAL) {
            builder.setSpeed(SpeedParameters(ConstantSpeed(segment.speedPercent / 100f), segment.keepPitch))
            // A faster clip shows more source frames each second; keep only as many as the film needs.
            if (segment.speedPercent > ClipSpeed.NORMAL) builder.setFrameRate(MAX_SPED_UP_FRAME_RATE)
        }
        return builder.build()
    }

    /** One speed for the whole clip. */
    private class ConstantSpeed(private val speed: Float) : SpeedProvider {
        override fun getSpeed(timeUs: Long): Float = speed
        override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
    }

    /**
     * A speed that changes in equal parts of the clip's source, as [ClipSpeed.onTimeline] plans it.
     * Times are source time from the start of the clipped part.
     */
    private class SteppedSpeed(private val steps: IntArray, spanUs: Long) : SpeedProvider {
        private val partUs = (spanUs / steps.size).coerceAtLeast(1)
        private fun index(timeUs: Long) = (timeUs.coerceAtLeast(0) / partUs).toInt().coerceAtMost(steps.lastIndex)
        override fun getSpeed(timeUs: Long): Float = steps[index(timeUs)] / 100f
        override fun getNextSpeedChangeTimeUs(timeUs: Long): Long {
            val next = index(timeUs) + 1
            return if (next > steps.lastIndex) C.TIME_UNSET else next * partUs
        }
    }

    private fun audioSequence(lane: AudioLane): EditedMediaItemSequence {
        val builder = EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO))
        lane.segments.forEach { segment ->
            if (segment.gapBeforeUs > 0) builder.addGap(segment.gapBeforeUs)
            builder.addItem(audioItem(segment))
        }
        return builder.build()
    }

    private fun audioItem(segment: AudioSegment): EditedMediaItem {
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(segment.media.uri))
            .setClippingConfiguration(clipping(segment.inUs, segment.outUs))
            .build()
        val length = segment.outUs - segment.inUs
        val processors: List<AudioProcessor> = AudioFxProcessor.forClip(segment.audio) + listOfNotNull(
            VolumeEnvelopeProcessor.createIfNeeded(
                length,
                segment.volumePercent,
                segment.fadeInUs,
                segment.fadeOutUs,
                segment.volumePoints,
            ),
            // Last, so that the sound of one clip never moves the ones after it.
            ExactLengthProcessor(length),
        )
        return EditedMediaItem.Builder(mediaItem)
            .setDurationUs(segment.media.durationUs)
            .setRemoveVideo(true)
            .setEffects(Effects(processors, emptyList()))
            .build()
    }

    private fun clipping(inUs: Long, outUs: Long): MediaItem.ClippingConfiguration =
        MediaItem.ClippingConfiguration.Builder()
            .setStartPositionUs(inUs)
            .setEndPositionUs(outUs)
            .build()

    private companion object {
        const val PREVIEW_STILL_FRAME_RATE = 30
        const val MAX_SPED_UP_FRAME_RATE = 60
    }
}
