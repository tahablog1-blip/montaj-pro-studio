package com.montajpro.core.render

import com.montajpro.core.model.TransformValue
import com.montajpro.core.motion.Keyframes

/** Where an overlay picture lands in a frame, in pixels, with its centre, size, turn and opacity. */
data class OverlayPlacement(
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
    val rotationDegrees: Float,
    val alpha: Float,
)

object OverlayLayout {
    /**
     * The picture is fitted inside the frame, then scaled and moved by the overlay's transform the
     * same way as a clip on the main track: X and Y are percents of the frame, positive to the
     * right and downwards.
     */
    fun place(cue: OverlayCue, localUs: Long, frameWidth: Int, frameHeight: Int, pictureWidth: Int, pictureHeight: Int): OverlayPlacement {
        val sourceUs = cue.inUs + localUs
        fun value(which: TransformValue): Float {
            val keyed = cue.transformKeys[which]
            return if (keyed.isNullOrEmpty()) (cue.transform[which] ?: which.rest).toFloat() else Keyframes.valueAt(keyed, sourceUs)
        }
        val turned = cue.rotationDegrees % 180 != 0
        val picW = (if (turned) pictureHeight else pictureWidth).coerceAtLeast(1).toFloat()
        val picH = (if (turned) pictureWidth else pictureHeight).coerceAtLeast(1).toFloat()
        val fit = minOf(frameWidth / picW, frameHeight / picH)
        val scale = fit * value(TransformValue.SCALE) / 100f
        val lengthUs = (cue.endUs - cue.startUs).coerceAtLeast(1)
        var alpha = (value(TransformValue.OPACITY) / 100f).coerceIn(0f, 1f)
        if (cue.fadeInUs > 0 && localUs < cue.fadeInUs) alpha *= localUs.toFloat() / cue.fadeInUs
        val left = lengthUs - localUs
        if (cue.fadeOutUs > 0 && left < cue.fadeOutUs) alpha *= left.coerceAtLeast(0).toFloat() / cue.fadeOutUs
        return OverlayPlacement(
            centerX = frameWidth / 2f + value(TransformValue.X) / 100f * frameWidth,
            centerY = frameHeight / 2f + value(TransformValue.Y) / 100f * frameHeight,
            width = picW * scale,
            height = picH * scale,
            rotationDegrees = value(TransformValue.ROTATION),
            alpha = alpha.coerceIn(0f, 1f),
        )
    }

    /** The overlays on screen at [timeUs], bottom first. */
    fun showing(cues: List<OverlayCue>, timeUs: Long): List<OverlayCue> =
        cues.filter { timeUs >= it.startUs && timeUs < it.endUs }
}
