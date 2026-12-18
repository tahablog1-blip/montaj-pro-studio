@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.montajpro.rendering

import android.content.Context
import android.util.Log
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
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** One frame's work: a fragment shader and the values it is given. */
private class FrameDraw(val fragment: String, val uniforms: Map<String, FloatArray>)

/** What to draw for a frame at [Long] µs of the film, or null to leave that frame untouched. */
private typealias FrameChoice = (timeUs: Long, width: Int, height: Int) -> FrameDraw?

/**
 * The passes that give the film its look, in the order they are applied: colour, effects, the
 * movement of the picture, then the changes between clips, those that mix two clips last. Only what
 * the film uses is added.
 *
 * There is one effect pass for each place in the longest stack, and each frame it runs whichever
 * effect the clip on screen has in that place, so clips can stack effects in their own order.
 */
internal fun lookEffects(video: List<VideoSegment>, adjustments: List<VideoSegment> = emptyList()): List<Effect> {
    val stage = StageTimeline(video)
    fun single(fragment: String, uniforms: (Long, Int, Int) -> Map<String, FloatArray>?): Effect =
        ShaderPassEffect(listOf(fragment)) { timeUs, width, height ->
            uniforms(timeUs, width, height)?.let { FrameDraw(fragment, it) }
        }
    return buildList {
        // First, so the key reads the clip's own colours.
        if (stage.hasPerson) add(PersonEffect(stage))
        if (stage.hasMatte) {
            add(
                single(Shaders.matte) { timeUs, width, height ->
                    stage.matte(timeUs)?.let { ShaderUniforms.matte(it, width, height) }
                },
            )
        }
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
        if (stage.dipKinds.isNotEmpty()) {
            val fragments = stage.dipKinds.associateWith(Shaders::transition)
            add(
                ShaderPassEffect(fragments.values.toList()) { timeUs, width, height ->
                    stage.transition(timeUs)?.let {
                        val uniforms = ShaderUniforms.transition(it, width, height, stage.localSeconds(timeUs))
                        FrameDraw(fragments.getValue(it.kind), uniforms)
                    }
                },
            )
        }
        // Last, so that the picture held for it already has its clip's colour, effects and movement.
        if (stage.mixKinds.isNotEmpty()) add(MixEffect(stage))
        // Adjustment layers change the finished picture, whatever clip is on screen.
        if (adjustments.isNotEmpty()) addAll(colorAndEffectPasses(StageTimeline(adjustments)))
    }
}

/** The colour pass and one pass for each place in the effect stack, for the layers on [stage]. */
private fun colorAndEffectPasses(stage: StageTimeline): List<Effect> = buildList {
    if (stage.hasColor) {
        add(
            ShaderPassEffect(listOf(Shaders.color)) { timeUs, width, height ->
                val colors = stage.color(timeUs)
                if (colors == ColorUniforms.NEUTRAL) null else FrameDraw(Shaders.color, ShaderUniforms.color(colors, width, height))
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
}

/**
 * The last picture of a clip. It is kept in ordinary memory, not in a texture, so that it survives
 * the player rebuilding its OpenGL programs where one clip gives way to the next.
 */
private class HeldFrame {
    var clip = -1
    var width = 0
    var height = 0
    var pixels: ByteBuffer? = null

    /** Counts the pictures taken, so that a program knows when its texture is out of date. */
    var version = 0
}

/**
 * Shows two clips at once: it keeps the last picture of the outgoing clip and draws the incoming
 * one over it. Where that picture was never seen (a jump straight into the change while paused),
 * the incoming clip is shown as it is.
 */
private class MixEffect(private val stage: StageTimeline) : GlEffect {
    private val held = HeldFrame()

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = MixProgram(stage, held)
}

private const val MIX_TAG = "MontajMix"

private class MixProgram(private val stage: StageTimeline, private val held: HeldFrame) :
    BaseGlShaderProgram(/* useHighPrecisionColorComponents = */ false, /* texturePoolCapacity = */ 1) {

    private val programs = stage.mixKinds.associateWith { fullFrameProgram(Shaders.transition(it)) }
    private val copy = fullFrameProgram(Shaders.COPY)
    private var texture = 0
    private var textureVersion = -1
    private var width = 1
    private var height = 1

    /** The clip being held and the change being drawn, so that each is logged once. */
    private var heldLogged = -1
    private var changeLogged = -1

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        if (texture != 0 && (inputWidth != width || inputHeight != height)) {
            GlUtil.deleteTexture(texture)
            texture = 0
        }
        width = inputWidth
        height = inputHeight
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            val change = stage.mix(presentationTimeUs)
            // Only the picture of the clip just before this one will do. It is read before this
            // frame is held, which in a very short clip may happen on the same frame.
            val previous = change
                ?.takeIf { held.clip == it.from && held.width == width && held.height == height }
                ?.let { previousTexture() }
                ?.takeIf { it != 0 }
            val keep = stage.held(presentationTimeUs)
            if (keep != heldLogged) {
                heldLogged = keep ?: -1
                if (keep != null) Log.d(MIX_TAG, "holding clip $keep from $presentationTimeUs us (${width}x$height)")
            }
            val from = change?.from ?: -1
            if (from != changeLogged) {
                changeLogged = from
                if (change != null) {
                    val found = if (previous != null) "held" else "missing (have ${held.clip})"
                    Log.d(MIX_TAG, "change from clip $from at $presentationTimeUs us: previous picture $found")
                }
            }
            if (keep != null) {
                draw(copy, inputTexId, emptyMap())
                hold(keep)
            }
            if (change != null && previous != null) {
                val program = programs.getValue(change.kind)
                program.setSamplerTexIdUniform("uPrevious", previous, /* texUnitIndex = */ 1)
                draw(program, inputTexId, ShaderUniforms.mix(change.progress, width, height))
            } else if (keep == null) {
                draw(copy, inputTexId, emptyMap())
            }
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    /** Takes a copy of what has just been drawn, which belongs to [clip]. */
    private fun hold(clip: Int) {
        val bytes = width * height * 4
        val pixels = held.pixels?.takeIf { it.capacity() == bytes }
            ?: ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder()).also { held.pixels = it }
        pixels.clear()
        GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels)
        GlUtil.checkGlError()
        held.clip = clip
        held.width = width
        held.height = height
        held.version++
    }

    private fun previousTexture(): Int {
        val pixels = held.pixels ?: return 0
        if (texture != 0 && textureVersion == held.version) return texture
        if (texture == 0) texture = GlUtil.createTexture(width, height, /* useHighPrecisionColorComponents = */ false)
        pixels.rewind()
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
        GLES20.glTexSubImage2D(
            GLES20.GL_TEXTURE_2D, 0, 0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels,
        )
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GlUtil.checkGlError()
        textureVersion = held.version
        return texture
    }

    override fun release() {
        super.release()
        try {
            programs.values.forEach { it.delete() }
            copy.delete()
            if (texture != 0) GlUtil.deleteTexture(texture)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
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
