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

/** One frame's work: a fragment shader and the values it is given. */
private class FrameDraw(val fragment: String, val uniforms: Map<String, FloatArray>)

/** What to draw for a frame at [Long] µs of the film, or null to leave that frame untouched. */
private typealias FrameChoice = (timeUs: Long, width: Int, height: Int) -> FrameDraw?

/**
 * The passes that give the film its look, in the order they are applied: colour, effects, the
 * movement of the picture, then the changes between clips. Only what the film uses is added.
 *
 * There is one effect pass for each place in the longest stack, and each frame it runs whichever
 * effect the clip on screen has in that place, so clips can stack effects in their own order.
 */
internal fun lookEffects(video: List<VideoSegment>): List<Effect> {
    val stage = StageTimeline(video)
    fun single(fragment: String, uniforms: (Long, Int, Int) -> Map<String, FloatArray>?): Effect =
        ShaderPassEffect(listOf(fragment)) { timeUs, width, height ->
            uniforms(timeUs, width, height)?.let { FrameDraw(fragment, it) }
        }
    return buildList {
        if (stage.hasColor) {
            add(
                single(Shaders.color) { timeUs, width, height ->
                    val colors = stage.color(timeUs)
                    if (colors == ColorUniforms.NEUTRAL) null else ShaderUniforms.color(colors, width, height)
                },
            )
        }
        for (slot in 0 until stage.effectSlots) {
            val fragments = stage.effectsInSlot(slot).associateWith(Shaders::effect)
            add(
                ShaderPassEffect(fragments.values.toList()) { timeUs, width, height ->
                    stage.effect(slot, timeUs)?.let {
                        FrameDraw(fragments.getValue(it.type), ShaderUniforms.effect(it, width, height))
                    }
                },
            )
        }
        if (stage.hasMotion) {
            add(
                single(Shaders.motion) { timeUs, width, height ->
                    val pose = stage.pose(timeUs)
                    if (pose.isRest) null else ShaderUniforms.motion(pose, width, height)
                },
            )
        }
        if (stage.hasTransitions) {
            val fragments = stage.transitionKinds.associateWith(Shaders::transition)
            add(
                ShaderPassEffect(fragments.values.toList()) { timeUs, width, height ->
                    stage.transition(timeUs)?.let {
                        val uniforms = ShaderUniforms.transition(it, width, height, stage.localSeconds(timeUs))
                        FrameDraw(fragments.getValue(it.kind), uniforms)
                    }
                },
            )
        }
    }
}

/** One draw over the whole frame, by one of [fragments]. */
private class ShaderPassEffect(private val fragments: List<String>, private val choose: FrameChoice) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        ShaderPassProgram(fragments, choose)
}

private class ShaderPassProgram(fragments: List<String>, private val choose: FrameChoice) :
    BaseGlShaderProgram(/* useHighPrecisionColorComponents = */ false, /* texturePoolCapacity = */ 1) {

    // All compiled up front, so that no frame waits for a compiler in the middle of playback.
    private val programs = fragments.associateWith(::fullFrameProgram)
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
            val chosen = choose(presentationTimeUs, width, height)
            if (chosen == null) {
                draw(copy, inputTexId, emptyMap())
            } else {
                draw(programs.getValue(chosen.fragment), inputTexId, chosen.uniforms)
            }
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        try {
            programs.values.forEach { it.delete() }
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
