@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.montajpro.rendering

import android.graphics.Bitmap
import android.graphics.Matrix
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.util.Log
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import com.montajpro.core.effects.Shaders
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * One draw: a fragment shader and the values it is given. A change that mixes two clips is also
 * given the [previous] picture.
 */
data class ThumbnailPass(val fragment: String, val uniforms: Map<String, FloatArray>, val previous: Bitmap? = null)

/**
 * Runs the video shaders over a still picture, off screen, so the editor can show what an effect
 * does to the user's own footage. It uses the same sources as preview and export.
 */
class ShaderThumbnailer {

    /** An OpenGL context belongs to one thread, so all drawing happens on this one. */
    private val thread = Executors.newSingleThreadExecutor { Thread(it, "shader-thumbnails") }
        .asCoroutineDispatcher()
    private val programs = HashMap<String, GlProgram>()
    private var ready = false

    /** Returns null if this device cannot draw it; callers then show the picture as it is. */
    suspend fun render(source: Bitmap, passes: List<ThumbnailPass>): Bitmap? = withContext(thread) {
        try {
            prepare()
            renderPasses(source, passes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("ShaderThumbnailer", "Cannot draw a preview", e)
            null
        }
    }

    private fun renderPasses(source: Bitmap, passes: List<ThumbnailPass>): Bitmap {
        val width = source.width
        val height = source.height
        // The video pipeline keeps the bottom row first; a bitmap keeps the top row first.
        val upright = when (source.config) {
            Bitmap.Config.ARGB_8888 -> source
            else -> source.copy(Bitmap.Config.ARGB_8888, false) ?: source
        }
        val input = GlUtil.createTexture(flip(upright))
        val textures = IntArray(2) { GlUtil.createTexture(width, height, false) }
        val buffers = IntArray(2) { GlUtil.createFboForTexture(textures[it]) }
        try {
            var reading = input
            val all = passes.ifEmpty { listOf(ThumbnailPass(Shaders.COPY, emptyMap())) }
            var target = 0
            all.forEachIndexed { index, pass ->
                target = index % 2
                GlUtil.focusFramebufferUsingCurrentContext(buffers[target], width, height)
                val program = programs.getOrPut(pass.fragment) { fullFrameProgram(pass.fragment) }
                val previous = pass.previous?.let { GlUtil.createTexture(flip(it.copy(Bitmap.Config.ARGB_8888, false))) }
                try {
                    previous?.let { program.setSamplerTexIdUniform("uPrevious", it, /* texUnitIndex = */ 1) }
                    draw(program, reading, pass.uniforms)
                } finally {
                    previous?.let { GlUtil.deleteTexture(it) }
                }
                reading = textures[target]
            }
            val pixels = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
            GlUtil.focusFramebufferUsingCurrentContext(buffers[target], width, height)
            GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels)
            GlUtil.checkGlError()
            pixels.rewind()
            val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            result.copyPixelsFromBuffer(pixels)
            return flip(result)
        } finally {
            buffers.forEach { GlUtil.deleteFbo(it) }
            textures.forEach { GlUtil.deleteTexture(it) }
            GlUtil.deleteTexture(input)
        }
    }

    private fun flip(bitmap: Bitmap): Bitmap =
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postScale(1f, -1f) }, false)

    /** A context of its own with a throwaway surface; it lives as long as the app does. */
    private fun prepare() {
        if (ready) return
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) { "No EGL display" }
        val wanted = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val found = IntArray(1)
        check(EGL14.eglChooseConfig(display, wanted, 0, configs, 0, 1, found, 0) && found[0] > 0) { "No EGL config" }
        val context = EGL14.eglCreateContext(
            display,
            configs[0],
            EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE),
            0,
        )
        check(context != EGL14.EGL_NO_CONTEXT) { "No EGL context" }
        val surface = EGL14.eglCreatePbufferSurface(
            display,
            configs[0],
            intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE),
            0,
        )
        check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "Cannot use the EGL context" }
        ready = true
    }
}
