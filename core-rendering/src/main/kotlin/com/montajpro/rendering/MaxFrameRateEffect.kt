@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.montajpro.rendering

import android.content.Context
import androidx.media3.common.GlObjectsProvider
import androidx.media3.common.GlTextureInfo
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import androidx.media3.effect.PassthroughShaderProgram
import com.montajpro.core.export.FrameRateGate

/**
 * Drops the frames above [maxFrameRate] without copying any pixels.
 *
 * Used instead of Media3's `FrameDropEffect`: in 1.11.1 its default strategy releases its cached
 * texture at the end of a clip and draws into it again at the start of the next one, so an export
 * of several clips fails with a GL error. Holding no texture, this one cannot.
 */
class MaxFrameRateEffect(private val maxFrameRate: Int) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        DroppingShaderProgram(FrameRateGate(maxFrameRate))

    private class DroppingShaderProgram(private val gate: FrameRateGate) : PassthroughShaderProgram() {

        override fun queueInputFrame(
            glObjectsProvider: GlObjectsProvider,
            inputTexture: GlTextureInfo,
            presentationTimeUs: Long,
        ) {
            if (gate.accept(presentationTimeUs)) {
                super.queueInputFrame(glObjectsProvider, inputTexture, presentationTimeUs)
            } else {
                // Hand the buffer straight back and ask for the next frame.
                getInputListener().onInputFrameProcessed(inputTexture)
                getInputListener().onReadyToAcceptInputFrame()
            }
        }

        override fun signalEndOfCurrentInputStream() {
            gate.reset()
            super.signalEndOfCurrentInputStream()
        }

        override fun flush() {
            gate.reset()
            super.flush()
        }
    }
}
