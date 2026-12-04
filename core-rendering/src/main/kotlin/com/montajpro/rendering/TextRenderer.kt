package com.montajpro.rendering

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import com.montajpro.core.model.TextAlignSpec
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.render.TextCue
import kotlin.math.ceil

/** Maps the font names stored in a project to real typefaces. */
fun interface TypefaceResolver {
    fun resolve(font: String, bold: Boolean): Typeface
}

/**
 * Draws captions with the platform text engine, so Arabic shaping, ligatures and bidirectional
 * order are correct. Preview and export use this same code.
 */
class TextRenderer(private val typefaces: TypefaceResolver) {

    /** A transparent frame-sized bitmap holding every cue, later cues on top. */
    fun render(cues: List<TextCue>, width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        cues.forEach { draw(canvas, it.text, it.style, width, height) }
        return bitmap
    }

    private fun draw(canvas: Canvas, text: String, style: TextStyleSpec, width: Int, height: Int) {
        val textSize = minOf(width, height) * style.sizePermille / 1000f
        if (textSize <= 0f) return
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = typefaces.resolve(style.font, style.bold)
            this.textSize = textSize
            letterSpacing = style.letterSpacingPermille / 1000f
        }
        val maxWidth = (width * 0.92f).toInt().coerceAtLeast(1)
        val wanted = ceil(Layout.getDesiredWidth(text, paint)).toInt().coerceIn(1, maxWidth)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, wanted)
            .setAlignment(
                when (style.align) {
                    TextAlignSpec.START -> Layout.Alignment.ALIGN_NORMAL
                    TextAlignSpec.CENTER -> Layout.Alignment.ALIGN_CENTER
                    TextAlignSpec.END -> Layout.Alignment.ALIGN_OPPOSITE
                },
            )
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
            .setIncludePad(true)
            .build()

        val checkpoint = canvas.save()
        canvas.translate(width * style.posXPermille / 1000f, height * style.posYPermille / 1000f)
        canvas.rotate(style.rotationDegrees.toFloat())
        canvas.translate(-layout.width / 2f, -layout.height / 2f)
        if (style.opacityPercent < 100) {
            canvas.saveLayerAlpha(null, (style.opacityPercent.coerceIn(0, 100) * 255) / 100)
        }

        val background = style.backgroundArgb.toInt()
        if (background ushr 24 != 0) {
            val pad = textSize * 0.25f
            canvas.drawRoundRect(
                RectF(-pad, -pad / 2, layout.width + pad, layout.height + pad / 2),
                pad,
                pad,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = background },
            )
        }

        var shadowPending = style.shadow
        fun applyShadow() {
            if (shadowPending) {
                paint.setShadowLayer(textSize * 0.1f, 0f, textSize * 0.05f, SHADOW)
                shadowPending = false
            } else {
                paint.clearShadowLayer()
            }
        }

        if (style.strokePermille > 0) {
            applyShadow()
            paint.style = Paint.Style.STROKE
            paint.strokeJoin = Paint.Join.ROUND
            // Half of the stroke is hidden under the fill drawn afterwards.
            paint.strokeWidth = textSize * style.strokePermille / 1000f * 2
            paint.color = style.strokeColorArgb.toInt()
            layout.draw(canvas)
        }
        applyShadow()
        paint.style = Paint.Style.FILL
        paint.color = style.colorArgb.toInt()
        layout.draw(canvas)
        canvas.restoreToCount(checkpoint)
    }

    private companion object {
        const val SHADOW = 0xA6000000.toInt()
    }
}
