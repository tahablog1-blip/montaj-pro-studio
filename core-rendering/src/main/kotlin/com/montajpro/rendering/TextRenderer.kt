package com.montajpro.rendering

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.style.CharacterStyle
import com.montajpro.core.model.TextAlignSpec
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.model.hasArabic
import com.montajpro.core.motion.Pose
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/** Maps the font names stored in a project to real typefaces. */
fun interface TypefaceResolver {
    fun resolve(font: String, bold: Boolean): Typeface
}

/** One caption as it is to be drawn at an instant. */
data class DrawnText(val text: String, val style: TextStyleSpec, val pose: Pose = Pose.REST)

/** The unrotated size of a caption's block in a frame, in that frame's pixels. */
data class TextSize(val width: Float, val height: Float)

/**
 * Draws captions with the platform text engine, so Arabic shaping, ligatures and bidirectional
 * order are correct. Preview and export use this same code.
 */
class TextRenderer(private val typefaces: TypefaceResolver) {

    /** Clears [bitmap], which stands for the whole frame, and draws every caption, later on top. */
    fun draw(bitmap: Bitmap, captions: List<DrawnText>) {
        bitmap.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(bitmap)
        captions.forEach { draw(canvas, it, bitmap.width, bitmap.height) }
    }

    /** How big the caption is at rest, background included. Used to outline it in the editor. */
    fun measure(text: String, style: TextStyleSpec, width: Int, height: Int): TextSize {
        val textSize = textSize(style, width, height)
        if (textSize <= 0f) return TextSize(0f, 0f)
        val layout = layout(text, paint(text, style, textSize), style, width)
        val pad = textSize * style.backgroundPaddingPermille / 1000f
        return TextSize(layout.width + pad * 2, layout.height + pad)
    }

    private fun textSize(style: TextStyleSpec, width: Int, height: Int): Float =
        minOf(width, height) * style.sizePermille / 1000f

    private fun paint(text: String, style: TextStyleSpec, textSize: Float) =
        TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = typefaces.resolve(style.font, style.bold)
            this.textSize = textSize
            // Spacing letters apart would break the joins of Arabic script.
            letterSpacing = if (hasArabic(text)) 0f else style.letterSpacingPermille / 1000f
        }

    private fun layout(text: CharSequence, paint: TextPaint, style: TextStyleSpec, frameWidth: Int): StaticLayout {
        val maxWidth = (frameWidth * style.maxWidthPercent.coerceIn(10, 100) / 100f).toInt().coerceAtLeast(1)
        val wanted = ceil(Layout.getDesiredWidth(text, paint)).toInt().coerceIn(1, maxWidth)
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, wanted)
            .setAlignment(
                when (style.align) {
                    TextAlignSpec.START -> Layout.Alignment.ALIGN_NORMAL
                    TextAlignSpec.CENTER -> Layout.Alignment.ALIGN_CENTER
                    TextAlignSpec.END -> Layout.Alignment.ALIGN_OPPOSITE
                },
            )
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
            .setLineSpacing(0f, style.lineSpacingPercent.coerceIn(50, 300) / 100f)
            .setIncludePad(true)
            .build()
    }

    private fun draw(canvas: Canvas, caption: DrawnText, width: Int, height: Int) {
        val style = caption.style
        val pose = caption.pose
        val textSize = textSize(style, width, height)
        val alpha = style.opacityPercent.coerceIn(0, 100) / 100f * pose.alpha.coerceIn(0f, 1f)
        if (textSize <= 0f || alpha <= 0f || pose.scale <= 0f || pose.wipe <= 0f) return
        val paint = paint(caption.text, style, textSize)
        val layout = layout(revealed(caption.text, pose.words), paint, style, width)
        val rightToLeft = layout.getParagraphDirection(0) == Layout.DIR_RIGHT_TO_LEFT

        val checkpoint = canvas.save()
        canvas.translate(
            width * (style.posXPermille / 1000f + pose.dx),
            height * (style.posYPermille / 1000f + pose.dy),
        )
        canvas.rotate(style.rotationDegrees + pose.rotationDegrees)
        canvas.scale(pose.scale, pose.scale)
        canvas.translate(-layout.width / 2f, -layout.height / 2f)
        if (pose.wipe < 1f) {
            // Uncovered from where reading starts, with room for the outline, shadow and halo.
            val margin = textSize
            val shown = (layout.width + margin * 2) * pose.wipe
            val left = if (rightToLeft) layout.width + margin - shown else -margin
            canvas.clipRect(left, -margin, left + shown, layout.height + margin)
        }
        if (alpha < 1f) canvas.saveLayerAlpha(null, (alpha * 255).toInt())

        drawBackground(canvas, layout, style, textSize)
        drawGlow(canvas, layout, paint, style, textSize)

        var shadowPending = style.shadow && style.shadowOpacityPercent > 0
        fun applyShadow() {
            if (shadowPending) {
                val distance = textSize * style.shadowDistancePermille / 1000f
                val angle = Math.toRadians(style.shadowAngleDegrees.toDouble())
                val colorAlpha = style.shadowOpacityPercent.coerceIn(0, 100) * 255 / 100
                paint.setShadowLayer(
                    // A radius of zero would switch the shadow off altogether.
                    (textSize * style.shadowBlurPermille / 1000f).coerceAtLeast(0.01f),
                    (distance * cos(angle)).toFloat(),
                    (distance * sin(angle)).toFloat(),
                    (style.shadowArgb.toInt() and 0x00FFFFFF) or (colorAlpha shl 24),
                )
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
        if (style.gradientArgb ushr 24 != 0L) {
            paint.color = Color.BLACK
            paint.shader = gradient(layout, style, rightToLeft)
        }
        layout.draw(canvas)
        canvas.restoreToCount(checkpoint)
    }

    private fun drawBackground(canvas: Canvas, layout: Layout, style: TextStyleSpec, textSize: Float) {
        val color = style.backgroundArgb.toInt()
        if (color ushr 24 == 0) return
        val pad = textSize * style.backgroundPaddingPermille / 1000f
        val radius = textSize * style.backgroundRadiusPermille / 1000f
        canvas.drawRoundRect(
            RectF(-pad, -pad / 2, layout.width + pad, layout.height + pad / 2),
            radius,
            radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color },
        )
    }

    private fun drawGlow(canvas: Canvas, layout: Layout, paint: TextPaint, style: TextStyleSpec, textSize: Float) {
        val color = style.glowArgb.toInt()
        val radius = textSize * style.glowPermille / 1000f
        if (color ushr 24 == 0 || radius <= 0f) return
        paint.style = Paint.Style.FILL
        paint.color = color
        paint.setShadowLayer(radius, 0f, 0f, color)
        // Drawn twice, because one soft shadow is too faint to read as light.
        repeat(2) { layout.draw(canvas) }
        paint.clearShadowLayer()
    }

    private fun gradient(layout: Layout, style: TextStyleSpec, rightToLeft: Boolean): Shader {
        val width = layout.width.toFloat()
        val first = style.colorArgb.toInt()
        val second = style.gradientArgb.toInt()
        return if (style.gradientVertical) {
            LinearGradient(0f, 0f, 0f, layout.height.toFloat(), first, second, Shader.TileMode.CLAMP)
        } else {
            // The first colour is where reading starts.
            val from = if (rightToLeft) width else 0f
            LinearGradient(from, 0f, width - from, 0f, first, second, Shader.TileMode.CLAMP)
        }
    }

    /** The text with the words that have not appeared yet made invisible, so nothing moves. */
    private fun revealed(text: String, fraction: Float): CharSequence {
        if (fraction >= 1f) return text
        val words = WORD.findAll(text).toList()
        val shown = ceil(words.size * fraction.coerceAtLeast(0f)).toInt()
        val first = words.getOrNull(shown) ?: return text
        return SpannableString(text).apply {
            setSpan(Hidden(), first.range.first, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private class Hidden : CharacterStyle() {
        override fun updateDrawState(paint: TextPaint) {
            paint.shader = null
            paint.clearShadowLayer()
            paint.color = Color.TRANSPARENT
        }
    }

    private companion object {
        val WORD = Regex("\\S+")
    }
}
