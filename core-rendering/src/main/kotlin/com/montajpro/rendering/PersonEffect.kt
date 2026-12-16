@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.montajpro.rendering

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.opengl.GLES20
import android.util.Log
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.montajpro.core.effects.PersonMask
import com.montajpro.core.effects.ShaderUniforms
import com.montajpro.core.effects.Shaders
import com.montajpro.core.render.StageTimeline
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val PERSON_TAG = "MontajPerson"
private const val PERSON_MODEL = "models/u2netp.onnx"

/** Frames this close to the last one found keep its mask, which halves the work at 30 frames a second. */
private const val REUSE_US = 40_000L

/**
 * Cuts the person out of the clips that ask for it, with the U²-Net-p model run on the phone's
 * processor. It works best on a close shot of one person; it is slow, so it slows the export.
 */
internal class PersonEffect(private val stage: StageTimeline) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        PersonProgram(stage, context.applicationContext)
}

private class PersonProgram(private val stage: StageTimeline, context: Context) :
    BaseGlShaderProgram(/* useHighPrecisionColorComponents = */ false, /* texturePoolCapacity = */ 1) {

    private val program = fullFrameProgram(Shaders.person)
    private val copy = fullFrameProgram(Shaders.COPY)
    private val environment = OrtEnvironment.getEnvironment()
    private val session: OrtSession? = try {
        val model = context.assets.open(PERSON_MODEL).use { it.readBytes() }
        OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads(2)
            environment.createSession(model, options)
        }
    } catch (e: Exception) {
        Log.w(PERSON_TAG, "model not loaded", e)
        null
    }
    private val inputName = session?.inputNames?.first()
    private val pixels = FloatArray(3 * PersonMask.SIZE * PersonMask.SIZE)
    private val tensorBuffer = ByteBuffer.allocateDirect(pixels.size * Float.SIZE_BYTES)
        .order(ByteOrder.nativeOrder()).asFloatBuffer()
    private val shape = longArrayOf(1, 3, PersonMask.SIZE.toLong(), PersonMask.SIZE.toLong())
    private val answer = FloatArray(PersonMask.SIZE * PersonMask.SIZE)
    private val maskBytes = ByteArray(PersonMask.SIZE * PersonMask.SIZE)
    private val maskBuffer = ByteBuffer.allocateDirect(maskBytes.size).order(ByteOrder.nativeOrder())
    private var read: ByteBuffer? = null
    private var readArray = ByteArray(0)
    private var maskTexture = 0
    private var lastClip = -1
    private var lastTimeUs = Long.MIN_VALUE
    private var width = 1
    private var height = 1

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        width = inputWidth
        height = inputHeight
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            val found = stage.person(presentationTimeUs)
            draw(copy, inputTexId, emptyMap())
            if (found == null || session == null) return
            val (clip, matte) = found
            val fresh = clip != lastClip || kotlin.math.abs(presentationTimeUs - lastTimeUs) >= REUSE_US
            if (fresh || maskTexture == 0) {
                findPerson()
                lastClip = clip
                lastTimeUs = presentationTimeUs
            }
            program.setSamplerTexIdUniform("uMask", maskTexture, /* texUnitIndex = */ 1)
            draw(program, inputTexId, ShaderUniforms.person(matte, width, height))
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        } catch (e: ai.onnxruntime.OrtException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    /** Reads back the frame just drawn, asks the model where the person is and loads the mask. */
    private fun findPerson() {
        val bytes = width * height * 4
        val buffer = read?.takeIf { it.capacity() == bytes }
            ?: ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder()).also { read = it }
        if (readArray.size != bytes) readArray = ByteArray(bytes)
        buffer.clear()
        GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buffer)
        GlUtil.checkGlError()
        buffer.rewind()
        buffer.get(readArray)
        PersonMask.input(readArray, width, height, pixels)
        tensorBuffer.rewind()
        tensorBuffer.put(pixels)
        tensorBuffer.rewind()
        val s = checkNotNull(session)
        OnnxTensor.createTensor(environment, tensorBuffer, shape).use { tensor ->
            s.run(mapOf(checkNotNull(inputName) to tensor)).use { result ->
                val out = (result.get(0) as OnnxTensor).floatBuffer
                out.get(answer, 0, minOf(answer.size, out.remaining()))
            }
        }
        PersonMask.texture(answer, maskBytes)
        maskBuffer.clear()
        maskBuffer.put(maskBytes)
        maskBuffer.rewind()
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        if (maskTexture == 0) {
            val ids = IntArray(1)
            GLES20.glGenTextures(1, ids, 0)
            maskTexture = ids[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, maskTexture)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        } else {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, maskTexture)
        }
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, PersonMask.SIZE, PersonMask.SIZE, 0,
            GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, maskBuffer,
        )
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GlUtil.checkGlError()
    }

    override fun release() {
        super.release()
        try {
            program.delete()
            copy.delete()
            if (maskTexture != 0) GlUtil.deleteTexture(maskTexture)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        } finally {
            session?.close()
        }
    }
}
