package com.montajpro.core.effects

import com.montajpro.core.motion.Pose
import com.montajpro.core.render.TransitionMoment

/**
 * The values each shader in [Shaders] is given, keyed by the name used in the GLSL. The video
 * pipeline and the previews in the editor both take them from here.
 */
object ShaderUniforms {

    fun effect(
        pass: EffectPass,
        width: Int,
        height: Int,
        seconds: Float,
        intensity: Float,
    ): Map<String, FloatArray> = mapOf(
        "uResolution" to size(width, height),
        "uTime" to one(seconds),
        "uIntensity" to one(intensity),
        "uDirection" to floatArrayOf(pass.directionX, pass.directionY),
    )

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
    )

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
        "uKind" to one(Shaders.transitionCode(moment.kind).toFloat()),
        "uProgress" to one(moment.progress),
        "uSide" to one(moment.side.toFloat()),
    )

    private fun one(value: Float) = floatArrayOf(value)

    private fun size(width: Int, height: Int) = floatArrayOf(width.toFloat(), height.toFloat())
}
