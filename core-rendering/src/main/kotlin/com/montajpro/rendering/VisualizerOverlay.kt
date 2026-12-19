@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.montajpro.rendering

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.RectF
import androidx.media3.common.util.Size
import androidx.media3.effect.BitmapOverlay
import com.montajpro.core.audio.SoundAnalysis
import com.montajpro.core.model.ClipSpeed
import com.montajpro.core.model.VisualizerStyle
import com.montajpro.core.render.VisualizerCue
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Draws sound bars that move with each clip's sound. The loudness is read once per file and kept,
 * so drawing a frame only looks values up.
 */
internal class VisualizerOverlay(
    private val cues: List<VisualizerCue>,
    private val peaks: (String) -> ByteArray?,
) : BitmapOverlay() {

    private var frameWidth = 1
    private var frameHeight = 1
    private val empty: Bitmap by lazy { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888) }
    private var frame: Bitmap? = null
    private val loaded = HashMap<String, ByteArray?>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()

    override fun configure(videoSize: Size) {
        super.configure(videoSize)
        if (videoSize.width != frameWidth || videoSize.height != frameHeight) {
            frameWidth = videoSize.width
            frameHeight = videoSize.height
            frame = null
        }
    }

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val active = cues.filter { presentationTimeUs >= it.startUs && presentationTimeUs < it.endUs }
        if (active.isEmpty()) return empty
        val bitmap = frame ?: Bitmap.createBitmap(frameWidth, frameHeight, Bitmap.Config.ARGB_8888).also { frame = it }
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        for (cue in active) {
            val data = loaded.getOrPut(cue.uri) { peaks(cue.uri) } ?: continue
            val sourceUs = cue.inUs + ClipSpeed.inSource(presentationTimeUs - cue.startUs, cue.speedPercent)
            draw(canvas, cue, SoundAnalysis.barsAt(data, sourceUs, BARS))
        }
        // Drawing into the same bitmap changes its generation, so Media3 uploads it again.
        return bitmap
    }

    private fun draw(canvas: Canvas, cue: VisualizerCue, levels: FloatArray) {
        paint.color = cue.argb.toInt()
        paint.style = Paint.Style.FILL
        val w = frameWidth.toFloat()
        val h = frameHeight.toFloat()
        val short = minOf(w, h)
        val centreY = h * cue.yPermille / 1000f
        val maxBar = short * 0.16f
        when (cue.style) {
            VisualizerStyle.NONE -> Unit
            VisualizerStyle.BARS, VisualizerStyle.MIRROR -> {
                val span = w * 0.8f
                val slot = span / levels.size
                val left = (w - span) / 2f
                val radius = slot * 0.3f
                levels.forEachIndexed { i, level ->
                    val bar = maxBar * (0.06f + 0.94f * level)
                    val x = left + i * slot + slot * 0.15f
                    val top = if (cue.style == VisualizerStyle.MIRROR) centreY - bar / 2 else centreY + maxBar / 2 - bar
                    rect.set(x, top, x + slot * 0.7f, top + bar)
                    canvas.drawRoundRect(rect, radius, radius, paint)
                }
            }
            VisualizerStyle.CIRCLE -> {
                val cx = w / 2f
                val inner = short * 0.12f
                paint.strokeWidth = (2 * PI * inner / levels.size * 0.55f).toFloat()
                paint.strokeCap = Paint.Cap.ROUND
                levels.forEachIndexed { i, level ->
                    val angle = 2 * PI * i / levels.size - PI / 2
                    val length = inner * 0.15f + maxBar * 0.7f * level
                    val c = cos(angle).toFloat()
                    val s = sin(angle).toFloat()
                    canvas.drawLine(cx + c * inner, centreY + s * inner, cx + c * (inner + length), centreY + s * (inner + length), paint)
                }
            }
            VisualizerStyle.LINE -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = short * 0.008f
                paint.strokeJoin = Paint.Join.ROUND
                path.reset()
                val span = w * 0.86f
                val left = (w - span) / 2f
                levels.forEachIndexed { i, level ->
                    val x = left + span * i / (levels.size - 1)
                    val sign = if (i % 2 == 0) -1f else 1f
                    val y = centreY + sign * maxBar * 0.5f * level
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                canvas.drawPath(path, paint)
            }
        }
    }

    private companion object {
        const val BARS = 32
    }
}
