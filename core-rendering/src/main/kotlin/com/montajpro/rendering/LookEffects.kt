@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.montajpro.rendering

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.Effect
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.montajpro.core.effects.ColorUniforms
import com.montajpro.core.effects.ShaderUniforms
import com.montajpro.core.effects.Shaders
import com.montajpro.core.render.StageTimeline
import com.montajpro.core.render.VideoSegment

/** The values for a frame at [Long] µs of the film, or null to leave that frame untouched. */
private typealias FrameUniforms = (timeUs: Long, width: Int, height: Int) -> Map<String, FloatArray>?

/**
 * The passes that give the film its look, in the order they are applied: colour, effects, the
 * movement of the picture, then the changes between clips. Only what the film uses is added.
 */
internal fun lookEffects(video: List<VideoSegment>): List<Effect> {
    val stage = StageTimeline(video)
    return buildList {
        if (stage.hasColor) {
            add(
                ShaderPassEffect(Shaders.color) { timeUs, width, height ->
                    val colors = stage.color(timeUs)
                    if (colors == ColorUniforms.NEUTRAL) null else ShaderUniforms.color(colors, width, height)
                },
            )
        }
        stage.usedEffects.forEach { effect ->
            Shaders.passes(effect).forEach { pass ->
                add(
                    ShaderPassEffect(pass.fragment) { timeUs, width, height ->
                        val intensity = stage.intensity(effect, timeUs)
                        if (intensity <= 0f) {
                            null
                        } else {
                            ShaderUniforms.effect(pass, width, height, stage.localSeconds(timeUs), intensity)
                        }
                    },
                )
            }
        }
        if (stage.hasMotion) {
            add(
                ShaderPassEffect(Shaders.motion) { timeUs, width, height ->
                    val pose = stage.pose(timeUs)
                    if (pose.isRest) null else ShaderUniforms.motion(pose, width, height)
                },
            )
        }
        if (stage.hasTransitions) {
            add(
                ShaderPassEffect(Shaders.transition) { timeUs, width, height ->
                    stage.transition(timeUs)?.let {
                        ShaderUniforms.transition(it, width, height, stage.localSeconds(timeUs))
                    }
                },
            )
        }
    }
}

/** One draw of one fragment shader over the whole frame. */
private class ShaderPassEffect(private val fragment: String, private val uniforms: FrameUniforms) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        ShaderPassProgram(fragment, uniforms)
}

private class ShaderPassProgram(fragment: String, private val uniforms: FrameUniforms) :
    BaseGlShaderProgram(/* useHighPrecisionColorComponents = */ false, /* texturePoolCapacity = */ 1) {

    private val effect = fullFrameProgram(fragment)
    private val copy = fullFrameProgram(Shaders.COPY)
    private var width = 1
    private var height = 1

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        width = inputWidth
        height = inputHeight
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            val values = uniforms(presentationTimeUs, width, height)
            draw(if (values == null) copy else effect, inputTexId, values.orEmpty())
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        try {
            effect.delete()
            copy.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }
}

/** Compiles [fragment] with the shared vertex shader, ready to cover the whole frame. */
internal fun fullFrameProgram(fragment: String): GlProgram =
    try {
        GlProgram(Shaders.VERTEX, fragment).apply {
            setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
            )
        }
    } catch (e: GlUtil.GlException) {
        throw VideoFrameProcessingException(e)
    }

/** Draws [inputTexId] through [program] into whatever framebuffer is focused. */
internal fun draw(program: GlProgram, inputTexId: Int, uniforms: Map<String, FloatArray>) {
    program.use()
    program.setSamplerTexIdUniform("uTexSampler", inputTexId, /* texUnitIndex = */ 0)
    // A uniform the compiler found no use for does not exist, hence "if present".
    uniforms.forEach { (name, value) -> program.setFloatsUniformIfPresent(name, value) }
    program.bindAttributesAndUniforms()
    GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    GlUtil.checkGlError()
}
