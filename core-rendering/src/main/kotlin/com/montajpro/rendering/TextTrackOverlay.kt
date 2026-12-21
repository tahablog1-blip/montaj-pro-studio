@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.montajpro.rendering

import com.montajpro.core.captions.Karaoke
import android.graphics.Bitmap
import androidx.media3.common.util.Size
import androidx.media3.effect.BitmapOverlay
import com.montajpro.core.model.Pins
import com.montajpro.core.motion.MotionMath
import com.montajpro.core.motion.MotionTarget
import com.montajpro.core.render.TextCue

/**
 * Burns the captions that are active at a composition time into each frame, moved as their
 * animation asks. One frame-sized bitmap is kept and only redrawn when what it shows changes.
 */
internal class TextTrackOverlay(
    private val cues: List<TextCue>,
    private val renderer: TextRenderer,
) : BitmapOverlay() {

    private var frameWidth = 1
    private var frameHeight = 1
    private val empty: Bitmap by lazy { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888) }
    private var shown: List<DrawnText> = emptyList()
    private var frame: Bitmap? = null

    override fun configure(videoSize: Size) {
        super.configure(videoSize)
        if (videoSize.width != frameWidth || videoSize.height != frameHeight) {
            frameWidth = videoSize.width
            frameHeight = videoSize.height
            frame = null
        }
    }

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val active = cues
            .filter { presentationTimeUs >= it.startUs && presentationTimeUs < it.endUs }
            .map {
                val pose = MotionMath.pose(
                    it.motion,
                    presentationTimeUs - it.startUs,
                    it.endUs - it.startUs,
                    MotionTarget.CAPTION,
                )
                val (dx, dy) = Pins.at(it.pin, presentationTimeUs - it.startUs)
                val spoken = if (it.style.karaokeArgb ushr 24 == 0L) -1 else {
                    Karaoke.wordAt(it.text, (presentationTimeUs - it.startUs).toFloat() / (it.endUs - it.startUs).coerceAtLeast(1))
                }
                DrawnText(it.text, it.style, pose.copy(dx = pose.dx + dx / 1000f, dy = pose.dy + dy / 1000f), spoken)
            }
        if (active.isEmpty()) return empty
        val current = frame
        if (current != null && active == shown) return current
        // Redrawing changes the bitmap's generation, which makes Media3 upload it again.
        val bitmap = current ?: Bitmap.createBitmap(frameWidth, frameHeight, Bitmap.Config.ARGB_8888)
        renderer.draw(bitmap, active)
        frame = bitmap
        shown = active
        return bitmap
    }
}
