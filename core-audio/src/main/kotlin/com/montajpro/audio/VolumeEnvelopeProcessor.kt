@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.montajpro.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import com.montajpro.core.audio.Envelope
import java.nio.ByteBuffer

/**
 * Applies clip volume (0..200%) and linear fades to PCM audio. The same processor runs in the
 * preview and in the export. Media3's GainProcessor stops at unity gain, so it cannot be used.
 */
class VolumeEnvelopeProcessor(
    private val clipDurationUs: Long,
    private val volumePercent: Int,
    private val fadeInUs: Long,
    private val fadeOutUs: Long,
    private val points: List<com.montajpro.core.model.VolumePoint> = emptyList(),
) : BaseAudioProcessor() {

    private var framesRead = 0L
    private var offsetUs = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val encoding = inputAudioFormat.encoding
        if (encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val format = inputAudioFormat
        val frames = inputBuffer.remaining() / format.bytesPerFrame
        val output = replaceOutputBuffer(frames * format.bytesPerFrame)
        val isFloat = format.encoding == C.ENCODING_PCM_FLOAT

        repeat(frames) {
            val positionUs = offsetUs + framesRead * 1_000_000L / format.sampleRate
            val gain = Envelope.gainAt(positionUs, clipDurationUs, volumePercent, fadeInUs, fadeOutUs, points)
            repeat(format.channelCount) {
                if (isFloat) {
                    output.putFloat((inputBuffer.float * gain).coerceIn(-1f, 1f))
                } else {
                    val sample = (inputBuffer.short * gain).toInt()
                    output.putShort(sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
                }
            }
            framesRead++
        }
        output.flip()
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        framesRead = 0
        offsetUs = streamMetadata.positionOffsetUs
    }

    override fun onReset() {
        framesRead = 0
        offsetUs = 0
    }

    companion object {
        /** Returns null when the audio would pass through unchanged. */
        fun createIfNeeded(
            clipDurationUs: Long,
            volumePercent: Int,
            fadeInUs: Long,
            fadeOutUs: Long,
            points: List<com.montajpro.core.model.VolumePoint> = emptyList(),
        ): VolumeEnvelopeProcessor? =
            if (volumePercent == 100 && fadeInUs == 0L && fadeOutUs == 0L && points.isEmpty()) {
                null
            } else {
                VolumeEnvelopeProcessor(clipDurationUs, volumePercent, fadeInUs, fadeOutUs, points)
            }
    }
}
