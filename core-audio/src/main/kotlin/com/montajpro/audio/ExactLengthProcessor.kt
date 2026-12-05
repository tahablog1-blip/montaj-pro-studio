@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.montajpro.audio

import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer

/**
 * Makes a clip's sound last exactly as long as the clip does on the timeline: silence is added to a
 * short one and a long one is cut. Clips on an audio track are played one after another, and a
 * decoder gives a little more or less than a file's frames add up to (an MP3 may ask for its first
 * and last samples to be dropped). Left alone, every such difference moves all the sound after it.
 */
class ExactLengthProcessor(private val durationUs: Long) : BaseAudioProcessor() {

    private var written = 0L

    private fun wanted(): Long = (durationUs * inputAudioFormat.sampleRate + 500_000) / 1_000_000

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        inputAudioFormat

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val frameBytes = inputAudioFormat.bytesPerFrame
        val offered = inputBuffer.remaining() / frameBytes
        val kept = minOf(offered.toLong(), maxOf(wanted() - written, 0)).toInt()
        val output = replaceOutputBuffer(kept * frameBytes)
        val limit = inputBuffer.limit()
        inputBuffer.limit(inputBuffer.position() + kept * frameBytes)
        output.put(inputBuffer)
        inputBuffer.limit(limit)
        // What is past the clip's end is dropped.
        inputBuffer.position(limit)
        written += kept
        output.flip()
    }

    override fun getOutput(): ByteBuffer {
        // `super.isEnded` is true once no more input will come and all of it has been taken.
        if (super.isEnded() && written < wanted()) {
            val frames = minOf(wanted() - written, SILENCE_AT_ONCE).toInt()
            val bytes = frames * inputAudioFormat.bytesPerFrame
            val output = replaceOutputBuffer(bytes)
            // Zero is silence in 16 bit and in float PCM. The buffer is reused, so it is written out.
            repeat(bytes) { output.put(0) }
            output.flip()
            written += frames
        }
        return super.getOutput()
    }

    override fun isEnded(): Boolean = super.isEnded() && written >= wanted()

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        // A seek starts part of the way through the clip.
        written = streamMetadata.positionOffsetUs * inputAudioFormat.sampleRate / 1_000_000
    }

    override fun onReset() {
        written = 0
    }

    private companion object {
        const val SILENCE_AT_ONCE = 4096L
    }
}
