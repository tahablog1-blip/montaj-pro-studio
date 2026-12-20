@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.montajpro.rendering

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import androidx.media3.common.util.Size
import androidx.media3.effect.BitmapOverlay
import com.montajpro.core.model.KeyMode
import com.montajpro.core.render.LayerMatte
import com.montajpro.core.render.OverlayCue
import com.montajpro.core.render.OverlayLayout

/**
 * Draws the videos and pictures that are over the main video at a composition time into one
 * frame-sized bitmap, placed by each overlay's transform. Drawn under the tactics, graphics and captions.
 */
internal class OverlayVideoOverlay(
    private val cues: List<OverlayCue>,
    private val frames: OverlayFrames,
    /** Gives the letters of a picture shown inside words; without it the app's default bold is used. */
    private val text: TextRenderer? = null,
) : BitmapOverlay() {

    private var frameWidth = 1
    private var frameHeight = 1
    private val empty: Bitmap by lazy { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888) }
    private var frame: Bitmap? = null
    private val readers = HashMap<String, OverlayFrames.Reader>()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private var lastKey: List<Any>? = null
    private val shaped = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val shapeMatrix = Matrix()

    /** The last picture of each overlay with its key colour taken out, kept while the frame is the same. */
    private class Keyed(val from: Bitmap, val generation: Int, val bitmap: Bitmap)
    private val keyed = HashMap<String, Keyed>()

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
            val rect = RectF(-w / 2, -h / 2, w / 2, h / 2)
            val shown = keyedPicture(cue, picture)
            val outline = LayerMatte.outline(cue.matte, w, h)
            when {
                cue.matte.text.isNotBlank() -> drawInLetters(canvas, cue, shown, rect, place.alpha)
                outline != null -> drawShaped(canvas, cue, shown, rect, outline, place.alpha)
                cue.matte.framed -> drawFramed(canvas, cue, shown, rect, place.alpha)
                else -> canvas.drawBitmap(shown, null, rect, paint)
            }
            canvas.restore()
        }
        frame = bitmap
        lastKey = key
        return bitmap
    }

    /** [picture] with the overlay's key colour see-through; the picture itself when it has no key. */
    private fun keyedPicture(cue: OverlayCue, picture: Bitmap): Bitmap {
        if (cue.matte.key != KeyMode.COLOR) return picture
        val last = keyed[cue.clipId]
        if (last != null && last.from === picture && last.generation == picture.generationId) return last.bitmap
        val reuse = last?.bitmap?.takeIf { it.width == picture.width && it.height == picture.height && it.isMutable }
        val out = reuse ?: Bitmap.createBitmap(picture.width, picture.height, Bitmap.Config.ARGB_8888)
        val soft = if (picture.config == Bitmap.Config.HARDWARE) picture.copy(Bitmap.Config.ARGB_8888, false) else picture
        val pixels = IntArray(picture.width * picture.height)
        soft.getPixels(pixels, 0, picture.width, 0, 0, picture.width, picture.height)
        LayerMatte.key(pixels, cue.matte)
        out.setPixels(pixels, 0, picture.width, 0, 0, picture.width, picture.height)
        keyed[cue.clipId] = Keyed(picture, picture.generationId, out)
        return out
    }

    /** Draws only the part of [picture] inside the shape, with a soft edge when the shape is feathered. */
    private fun drawShaped(canvas: Canvas, cue: OverlayCue, picture: Bitmap, rect: RectF, outline: FloatArray, alpha: Float) {
        val path = Path()
        path.moveTo(rect.left + outline[0], rect.top + outline[1])
        var i = 2
        while (i + 1 < outline.size) {
            path.lineTo(rect.left + outline[i], rect.top + outline[i + 1])
            i += 2
        }
        path.close()
        canvas.save()
        canvas.clipRect(rect)
        if (cue.matte.invert) path.fillType = Path.FillType.INVERSE_EVEN_ODD
        val shader = BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        shapeMatrix.setRectToRect(
            RectF(0f, 0f, picture.width.toFloat(), picture.height.toFloat()),
            rect,
            Matrix.ScaleToFit.FILL,
        )
        shader.setLocalMatrix(shapeMatrix)
        shaped.shader = shader
        shaped.alpha = (alpha * 255).toInt()
        val feather = cue.matte.feather / 100f * 0.12f * minOf(rect.width(), rect.height())
        shaped.maskFilter = if (feather >= 1f) BlurMaskFilter(feather, BlurMaskFilter.Blur.NORMAL) else null
        canvas.drawPath(path, shaped)
        shaped.shader = null
        canvas.restore()
    }

    private val letters = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** The picture seen only through the letters of the overlay's words, as big as fits its box. */
    private fun drawInLetters(canvas: Canvas, cue: OverlayCue, picture: Bitmap, rect: RectF, alpha: Float) {
        val words = cue.matte.text.trim()
        letters.typeface = text?.typeface(cue.matte.textFont, true) ?: android.graphics.Typeface.DEFAULT_BOLD
        letters.textAlign = Paint.Align.CENTER
        letters.textSize = 100f
        val measured = letters.measureText(words).coerceAtLeast(1f)
        // As wide as the box allows, and no taller than most of its height.
        letters.textSize = minOf(100f * rect.width() * 0.94f / measured, rect.height() * 0.8f)
        val shader = BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        shapeMatrix.setRectToRect(RectF(0f, 0f, picture.width.toFloat(), picture.height.toFloat()), rect, Matrix.ScaleToFit.FILL)
        shader.setLocalMatrix(shapeMatrix)
        letters.shader = shader
        letters.alpha = (alpha * 255).toInt()
        val metrics = letters.fontMetrics
        val baseline = rect.centerY() - (metrics.ascent + metrics.descent) / 2f
        if (cue.matte.borderPermille > 0) {
            // An outline round the letters, in the frame colour, so they read over any film.
            framePaint.shader = null
            framePaint.style = Paint.Style.STROKE
            framePaint.strokeWidth = letters.textSize * cue.matte.borderPermille / 1000f
            framePaint.color = cue.matte.borderArgb.toInt()
            framePaint.alpha = (alpha * 255 * ((cue.matte.borderArgb ushr 24) / 255f)).toInt()
            framePaint.typeface = letters.typeface
            framePaint.textAlign = Paint.Align.CENTER
            framePaint.textSize = letters.textSize
            canvas.drawText(words, rect.centerX(), baseline, framePaint)
            framePaint.style = Paint.Style.FILL
        }
        canvas.drawText(words, rect.centerX(), baseline, letters)
        letters.shader = null
    }

    /** The picture with rounded corners, a soft shadow under it and a coloured frame round it. */
    private fun drawFramed(canvas: Canvas, cue: OverlayCue, picture: Bitmap, rect: RectF, alpha: Float) {
        val m = cue.matte
        val short = minOf(rect.width(), rect.height())
        val radius = short * m.cornerPercent / 100f
        val path = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        if (m.shadow > 0) {
            framePaint.shader = null
            framePaint.style = Paint.Style.FILL
            framePaint.color = Color.BLACK
            framePaint.alpha = (alpha * 255).toInt()
            framePaint.setShadowLayer(short * 0.08f * m.shadow / 100f + 1f, 0f, short * 0.03f * m.shadow / 100f, Color.argb((alpha * 200 * m.shadow / 100f).toInt(), 0, 0, 0))
            canvas.drawPath(path, framePaint)
            framePaint.clearShadowLayer()
        }
        canvas.save()
        canvas.clipPath(path)
        canvas.drawBitmap(picture, null, rect, paint)
        canvas.restore()
        if (m.borderPermille > 0) {
            val width = short * m.borderPermille / 1000f
            framePaint.shader = null
            framePaint.style = Paint.Style.STROKE
            framePaint.strokeWidth = width
            framePaint.color = m.borderArgb.toInt()
            framePaint.alpha = (alpha * 255 * ((m.borderArgb ushr 24) / 255f)).toInt()
            val inset = RectF(rect.left + width / 2, rect.top + width / 2, rect.right - width / 2, rect.bottom - width / 2)
            val inner = (radius - width / 2).coerceAtLeast(0f)
            canvas.drawRoundRect(inset, inner, inner, framePaint)
            framePaint.style = Paint.Style.FILL
        }
    }

    override fun release() {
        super.release()
        keyed.clear()
        readers.values.forEach { it.close() }
        readers.clear()
    }
}
