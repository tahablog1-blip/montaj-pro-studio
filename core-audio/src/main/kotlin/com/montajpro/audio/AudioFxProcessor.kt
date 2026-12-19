@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.montajpro.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import com.montajpro.core.audio.AudioFxDsp
import com.montajpro.core.model.AudioFx
import java.nio.ByteBuffer
import kotlin.math.pow

/**
 * Runs a clip's tone, voice effect, left and right, noise reduction and ducking. The same processor
 * runs in the preview and in the export, so both sound the same.
 */
class AudioFxProcessor(private val fx: AudioFx) : BaseAudioProcessor() {

    private var dsp: AudioFxDsp? = null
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
        val channels = format.channelCount
        val chain = dsp ?: AudioFxDsp(fx, format.sampleRate, channels).also { dsp = it }
        val frames = inputBuffer.remaining() / format.bytesPerFrame
        val output = replaceOutputBuffer(frames * format.bytesPerFrame)
        val isFloat = format.encoding == C.ENCODING_PCM_FLOAT
        val frame = FloatArray(channels)
        repeat(frames) {
            for (ch in 0 until channels) {
                frame[ch] = if (isFloat) inputBuffer.float else inputBuffer.short / 32768f
            }
            chain.processFrame(frame, offsetUs + framesRead * 1_000_000L / format.sampleRate)
            for (ch in 0 until channels) {
                if (isFloat) output.putFloat(frame[ch])
                else output.putShort((frame[ch] * 32767f).toInt().coerceIn(-32768, 32767).toShort())
            }
            framesRead++
        }
        output.flip()
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        framesRead = 0
        offsetUs = streamMetadata.positionOffsetUs
        dsp = null
    }

    override fun onReset() {
        framesRead = 0
        offsetUs = 0
        dsp = null
    }

    companion object {
        /** The processors a clip's sound settings need, empty when there is nothing to do. */
        fun forClip(fx: AudioFx): List<AudioProcessor> {
            if (fx.isNeutral) return emptyList()
            val list = mutableListOf<AudioProcessor>()
            val chainNeeded = fx.copy(voice = if (fx.pitchSemitones != 0f) com.montajpro.core.model.VoiceFx.NONE else fx.voice)
            if (!chainNeeded.isNeutral) list += AudioFxProcessor(chainNeeded)
            if (fx.pitchSemitones != 0f) {
                list += SonicAudioProcessor().apply { setPitch(2f.pow(fx.pitchSemitones / 12f)) }
            }
            return list
        }
    }
}
