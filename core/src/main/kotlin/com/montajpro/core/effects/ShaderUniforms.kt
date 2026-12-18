package com.montajpro.core.effects

import com.montajpro.core.model.ClipEffect
import com.montajpro.core.model.KeyMode
import com.montajpro.core.model.FreehandMask
import com.montajpro.core.model.MaskShape
import com.montajpro.core.model.Matte
import com.montajpro.core.model.MatteFill
import com.montajpro.core.motion.Pose
import com.montajpro.core.render.EffectState
import com.montajpro.core.render.TransitionMoment
import kotlin.math.cos
import kotlin.math.sin

/**
 * The values each shader in [Shaders] is given, keyed by the name used in the GLSL. The video
 * pipeline and the previews in the editor both take them from here.
 */
object ShaderUniforms {

    fun effect(state: EffectState, width: Int, height: Int): Map<String, FloatArray> {
        // Clockwise on screen; textures count upwards, so the vertical part is turned over.
        val angle = Math.toRadians(state.angleDegrees.toDouble())
        val color = state.colorArgb
        return mapOf(
            "uResolution" to size(width, height),
            "uTime" to one(state.seconds),
            "uIntensity" to one(state.strength),
            "uScale" to one(state.scale),
            "uOpacity" to one(state.opacity),
            "uColor" to floatArrayOf(channel(color, 16), channel(color, 8), channel(color, 0)),
            "uColored" to one(if (color ushr 24 == 0L) 0f else 1f),
            "uDir" to floatArrayOf(cos(angle).toFloat(), -sin(angle).toFloat()),
        )
    }

    /** An effect with its fixed settings, [seconds] into its animation. */
    fun effect(effect: ClipEffect, width: Int, height: Int, seconds: Float): Map<String, FloatArray> = effect(
        EffectState(
            type = effect.type,
            strength = effect.intensity / 100f,
            opacity = effect.opacityPercent / 100f,
            scale = effect.scalePercent / 100f,
            colorArgb = effect.colorArgb,
            angleDegrees = effect.angleDegrees.toFloat(),
            seconds = seconds * effect.speedPercent / 100f,
        ),
        width,
        height,
    )

    private fun channel(argb: Long, shift: Int): Float = ((argb shr shift) and 0xFF) / 255f

    fun color(colors: ColorUniforms, width: Int, height: Int): Map<String, FloatArray> = mapOf(
        "uResolution" to size(width, height),
        "uExposure" to one(colors.exposure),
        "uBrightness" to one(colors.brightness),
        "uContrast" to one(colors.contrast),
        "uSaturation" to one(colors.saturation),
        "uTemperature" to one(colors.temperature),
        "uTint" to one(colors.tint),
        "uHighlights" to one(colors.highlights),
        "uShadows" to one(colors.shadows),
        "uSepia" to one(colors.sepia),
        "uFade" to one(colors.fade),
        "uTeal" to one(colors.teal),
        "uGamma" to one(colors.gamma),
        "uHue" to one(Math.toRadians(colors.hue.toDouble()).toFloat()),
        "uMono" to one(colors.mono),
        "uMonoWeights" to three(colors.monoWeights),
        "uShadowTint" to three(colors.shadowTint),
        "uHighlightTint" to three(colors.highlightTint),
    )

    /** Percent values become the fractions the matte shader works in; screen y grows downwards. */
    fun matte(m: Matte, width: Int, height: Int): Map<String, FloatArray> {
        val short = minOf(width, height).toFloat().coerceAtLeast(1f)
        val key = m.keyColorArgb
        val fill = m.fillColorArgb
        val kind = when (m.mask) {
            MaskShape.NONE -> 0f
            MaskShape.RECTANGLE -> 1f
            MaskShape.ELLIPSE -> 2f
            MaskShape.LINE -> 3f
            MaskShape.FREEHAND -> if (m.points.size == FreehandMask.POINTS * 2) 4f else 0f
            MaskShape.HEART -> 5f
            MaskShape.STAR -> 6f
        }
        return mapOf(
            "uResolution" to size(width, height),
            "uKeyOn" to one(if (m.key == KeyMode.COLOR) 1f else 0f),
            "uKey" to floatArrayOf(channel(key, 16), channel(key, 8), channel(key, 0)),
            "uTolerance" to one(0.02f + m.tolerance / 100f * 0.3f),
            "uSoftness" to one(m.softness / 100f * 0.2f),
            "uSpill" to one(m.spill / 100f),
            "uMaskKind" to one(kind),
            "uCenter" to floatArrayOf(m.maskX / 100f, 1f - m.maskY / 100f),
            // Half the size, in short sides of the frame.
            "uHalf" to floatArrayOf(m.maskWidth / 200f * width / short, m.maskHeight / 200f * height / short),
            "uAngle" to one(Math.toRadians(m.maskAngle.toDouble()).toFloat()),
            "uFeather" to one(m.feather / 100f * 0.5f),
            "uInvert" to one(if (m.invert) 1f else 0f),
            "uFillBlur" to one(
                when (m.fill) {
                    MatteFill.COLOR -> 0f
                    MatteFill.BLUR -> 1f
                    MatteFill.PATCH -> 2f
                },
            ),
            "uFill" to floatArrayOf(channel(fill, 16), channel(fill, 8), channel(fill, 0)),
        ) + freehand(m.points)
    }

    /** The drawn outline as six vec4s (two points each) in texture coordinates. */
    private fun freehand(points: List<Int>): Map<String, FloatArray> =
        (0 until FreehandMask.POINTS / 2).associate { i ->
            "uP$i" to FloatArray(4) { k ->
                val v = points.getOrNull(i * 4 + k) ?: 0
                if (k % 2 == 0) v / 100f else 1f - v / 100f
            }
        }

    /** What shows behind the person cut out of a clip. */
    fun person(m: Matte, width: Int, height: Int): Map<String, FloatArray> {
        val fill = m.fillColorArgb
        val line = m.outlineColorArgb
        val short = minOf(width, height).toFloat().coerceAtLeast(1f)
        val reach = m.outline / 1000f
        return mapOf(
            "uResolution" to size(width, height),
            // The outline's reach in texture units along each axis, so the ring is round on any frame.
            "uOutline" to floatArrayOf(reach * short / width.coerceAtLeast(1), reach * short / height.coerceAtLeast(1)),
            "uOutlineColor" to floatArrayOf(channel(line, 16), channel(line, 8), channel(line, 0)),
            "uFillBlur" to one(if (m.fill == MatteFill.COLOR) 0f else 1f),
            "uFill" to floatArrayOf(channel(fill, 16), channel(fill, 8), channel(fill, 0)),
        )
    }

    /** [Pose] counts downwards and in degrees; textures count upwards and the shader in radians. */
    fun motion(pose: Pose, width: Int, height: Int): Map<String, FloatArray> = mapOf(
        "uResolution" to size(width, height),
        "uOffset" to floatArrayOf(pose.dx, -pose.dy),
        "uScale" to one(pose.scale),
        "uAngle" to one(Math.toRadians(pose.rotationDegrees.toDouble()).toFloat()),
        "uAlpha" to one(pose.alpha),
    )

    fun transition(moment: TransitionMoment, width: Int, height: Int, seconds: Float): Map<String, FloatArray> = mapOf(
        "uResolution" to size(width, height),
        "uTime" to one(seconds),
        "uProgress" to one(moment.progress),
        "uSide" to one(moment.side.toFloat()),
    )

    /** What a mixing change is given, besides the two pictures. */
    fun mix(progress: Float, width: Int, height: Int): Map<String, FloatArray> = mapOf(
        "uResolution" to size(width, height),
        "uProgress" to one(progress),
    )

    private fun one(value: Float) = floatArrayOf(value)

    private fun three(value: Rgb) = floatArrayOf(value.red, value.green, value.blue)

    private fun size(width: Int, height: Int) = floatArrayOf(width.toFloat(), height.toFloat())
}
