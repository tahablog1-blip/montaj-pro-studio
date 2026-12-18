@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.montajpro.rendering

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import androidx.media3.common.util.Size
import androidx.media3.effect.BitmapOverlay
import com.montajpro.core.render.OverlayCue
import com.montajpro.core.render.OverlayLayout

/**
 * Draws the videos and pictures that are over the main video at a composition time into one
 * frame-sized bitmap, placed by each overlay's transform. Drawn under the tactics, graphics and captions.
 */
internal class OverlayVideoOverlay(
    private val cues: List<OverlayCue>,
    private val frames: OverlayFrames,
) : BitmapOverlay() {

    private var frameWidth = 1
    private var frameHeight = 1
    private val empty: Bitmap by lazy { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888) }
    private var frame: Bitmap? = null
    private val readers = HashMap<String, OverlayFrames.Reader>()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private var lastKey: List<Any>? = null

    override fun configure(videoSize: Size) {
        super.configure(videoSize)
        if (videoSize.width != frameWidth || videoSize.height != frameHeight) {
            frameWidth = videoSize.width
            frameHeight = videoSize.height
            frame = null
            lastKey = null
        }
    }

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val showing = OverlayLayout.showing(cues, presentationTimeUs)
        if (showing.isEmpty()) return empty
        val drawn = showing.mapNotNull { cue ->
            val local = presentationTimeUs - cue.startUs
            val reader = readers.getOrPut(cue.clipId) { frames.reader(cue.media) }
            val picture = reader.at(cue.inUs + local) ?: return@mapNotNull null
            Triple(cue, picture, OverlayLayout.place(cue, local, frameWidth, frameHeight, picture.width, picture.height))
        }
        if (drawn.isEmpty()) return empty
        // A still picture that has not moved needs no new upload.
        val key = drawn.flatMap { listOf(it.second, it.second.generationId, it.third) }
        val current = frame
        if (current != null && key == lastKey) return current
        val bitmap = current ?: Bitmap.createBitmap(frameWidth, frameHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        for ((cue, picture, place) in drawn) {
            if (place.alpha <= 0f) continue
            paint.alpha = (place.alpha * 255).toInt()
            canvas.save()
            canvas.translate(place.centerX, place.centerY)
            canvas.rotate(place.rotationDegrees + cue.rotationDegrees)
            if (cue.mirrored) canvas.scale(-1f, 1f)
            // The placement is measured on the turned picture; draw the picture in its own frame.
            val turned = cue.rotationDegrees % 180 != 0
            val w = if (turned) place.height else place.width
            val h = if (turned) place.width else place.height
            canvas.drawBitmap(picture, null, RectF(-w / 2, -h / 2, w / 2, h / 2), paint)
            canvas.restore()
        }
        frame = bitmap
        lastKey = key
        return bitmap
    }

    override fun release() {
        super.release()
        readers.values.forEach { it.close() }
        readers.clear()
    }
}
