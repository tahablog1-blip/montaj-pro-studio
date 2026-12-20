package com.montajpro.rendering

import com.montajpro.core.captions.Karaoke
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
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
import com.montajpro.core.motion.TypedLetters
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/** Maps the font names stored in a project to real typefaces. */
fun interface TypefaceResolver {
    fun resolve(font: String, bold: Boolean): Typeface
}

/** One caption as it is to be drawn at an instant. */
/** [highlight] is the index of the word drawn in the style's karaoke colour, or -1 for none. */
data class DrawnText(
    val text: String,
    val style: TextStyleSpec,
    val pose: Pose = Pose.REST,
    val highlight: Int = -1,
)

/** The unrotated size of a caption's block in a frame, in that frame's pixels. */
data class TextSize(val width: Float, val height: Float)

/**
 * Draws captions with the platform text engine, so Arabic shaping, ligatures and bidirectional
 * order are correct. Preview and export use this same code.
 */
class TextRenderer(private val typefaces: TypefaceResolver) {

    /** The typeface stored under [font], for drawing that is not a caption. */
    fun typeface(font: String, bold: Boolean): Typeface = typefaces.resolve(font, bold)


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
        val layout = layout(marked(caption, pose.words, pose.letters, textSize), paint, style, width)
        val rightToLeft = layout.getParagraphDirection(0) == Layout.DIR_RIGHT_TO_LEFT

        val checkpoint = canvas.save()
        canvas.translate(
            width * (style.posXPermille / 1000f + pose.dx),
            height * (style.posYPermille / 1000f + pose.dy),
        )
        canvas.rotate(style.rotationDegrees + pose.rotationDegrees)
        canvas.scale(pose.scale, pose.scale)
        if (style.curvePercent != 0) {
            if (alpha < 1f) canvas.saveLayerAlpha(null, (alpha * 255).toInt())
            drawCurved(canvas, revealed(caption.text, pose.words, pose.letters).toString(), paint, style, textSize)
            // A curved line is drawn as plain text, so its words appear without fading.
            drawSpeaker(canvas, style, textSize, -textSize * 1.2f)
            canvas.restoreToCount(checkpoint)
            return
        }
        drawSpeaker(canvas, style, textSize, -layout.height / 2f - textSize * 0.15f)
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

    /** One line bent along an arc whose length is the width of the line, centred on the origin. */
    private fun drawCurved(canvas: Canvas, text: String, paint: TextPaint, style: TextStyleSpec, textSize: Float) {
        val line = text.replace('\n', ' ')
        val width = paint.measureText(line)
        if (width <= 0f) return
        val sweep = abs(style.curvePercent).coerceIn(1, 100) * MAX_CURVE_DEGREES / 100f
        val radius = width / Math.toRadians(sweep.toDouble()).toFloat()
        val up = style.curvePercent > 0
        val path = Path()
        // Text runs along the path from its start, so both arcs go from left to right.
        if (up) {
            path.addArc(RectF(-radius, 0f, radius, radius * 2), 270f - sweep / 2f, sweep)
        } else {
            path.addArc(RectF(-radius, -radius * 2, radius, 0f), 90f + sweep / 2f, -sweep)
        }
        paint.textAlign = Paint.Align.LEFT
        if (style.strokePermille > 0) {
            paint.style = Paint.Style.STROKE
            paint.strokeJoin = Paint.Join.ROUND
            paint.strokeWidth = textSize * style.strokePermille / 1000f * 2
            paint.color = style.strokeColorArgb.toInt()
            canvas.drawTextOnPath(line, path, 0f, textSize * 0.35f, paint)
        }
        paint.style = Paint.Style.FILL
        paint.color = style.colorArgb.toInt()
        if (style.shadow && style.shadowOpacityPercent > 0) {
            val alpha = style.shadowOpacityPercent.coerceIn(0, 100) * 255 / 100
            paint.setShadowLayer(
                (textSize * style.shadowBlurPermille / 1000f).coerceAtLeast(0.01f), 0f,
                textSize * style.shadowDistancePermille / 1000f,
                (style.shadowArgb.toInt() and 0x00FFFFFF) or (alpha shl 24),
            )
        }
        canvas.drawTextOnPath(line, path, 0f, textSize * 0.35f, paint)
        paint.clearShadowLayer()
    }

    /** The speaker's name on a small coloured tag whose bottom sits at [bottom], centred across. */
    private fun drawSpeaker(canvas: Canvas, style: TextStyleSpec, textSize: Float, bottom: Float) {
        val name = style.speaker.trim()
        if (name.isEmpty()) return
        val tag = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = typefaces.resolve(style.font, true)
            this.textSize = textSize * SPEAKER_SCALE
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
        }
        val pad = tag.textSize * 0.45f
        val width = tag.measureText(name) + pad * 2
        val height = tag.textSize * 1.5f
        val box = RectF(-width / 2f, bottom - height, width / 2f, bottom)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = style.speakerArgb.toInt() }
        canvas.drawRoundRect(box, height / 2f, height / 2f, fill)
        val metrics = tag.fontMetrics
        canvas.drawText(name, 0f, box.centerY() - (metrics.ascent + metrics.descent) / 2f, tag)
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

    /** The revealed text with the spoken word in the karaoke colour. */
    private fun marked(caption: DrawnText, fraction: Float, letters: Float = 1f, textSize: Float = 0f): CharSequence {
        val shown = revealed(caption.text, fraction, letters, caption.pose.reveal, textSize)
        val color = caption.style.karaokeArgb
        if (caption.highlight < 0 || color ushr 24 == 0L) return shown
        val word = Karaoke.range(caption.text, caption.highlight) ?: return shown
        return SpannableString(shown).apply {
            // Set first, so a word that has not appeared yet stays hidden.
            setSpan(Spoken(color.toInt()), word.first, word.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            (shown as? Spanned)?.getSpans(0, shown.length, Hidden::class.java)?.forEach {
                removeSpan(it)
                setSpan(Hidden(), shown.getSpanStart(it), shown.getSpanEnd(it), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }

    /** Colours the fill only, so the outline keeps its own colour. */
    private class Spoken(private val color: Int) : CharacterStyle() {
        override fun updateDrawState(paint: TextPaint) {
            if (paint.style == Paint.Style.FILL) {
                paint.shader = null
                paint.color = color
            }
        }
    }

    /** The text with the words that have not appeared yet made invisible, so nothing moves. */
    private fun revealed(
        text: String,
        fraction: Float,
        letters: Float = 1f,
        reveal: com.montajpro.core.motion.Reveal = com.montajpro.core.motion.Reveal.HARD,
        textSize: Float = 0f,
    ): CharSequence {
        if (reveal != com.montajpro.core.motion.Reveal.HARD && (letters < 1f || fraction < 1f)) {
            return softly(text, fraction, letters, reveal, textSize)
        }
        if (letters < 1f) {
            // Typed letter by letter; spaces count, so the pace stays even.
            val typed = TypedLetters.count(text, letters)
            if (typed >= text.length) return text
            return SpannableString(text).apply {
                setSpan(Hidden(), typed, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        if (fraction >= 1f) return text
        val words = WORD.findAll(text).toList()
        val shown = ceil(words.size * fraction.coerceAtLeast(0f)).toInt()
        val first = words.getOrNull(shown) ?: return text
        return SpannableString(text).apply {
            setSpan(Hidden(), first.range.first, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    /**
     * The text with what is still to come hidden and the part coming in fading (and rising) into
     * its place. Letters fade a few at a time; words one at a time.
     */
    private fun softly(text: String, fraction: Float, letters: Float, reveal: com.montajpro.core.motion.Reveal, textSize: Float): CharSequence {
        val out = SpannableString(text)
        val rise = reveal == com.montajpro.core.motion.Reveal.RISE
        if (letters < 1f) {
            val position = letters.coerceAtLeast(0f) * text.length
            val window = LETTER_FADE_WINDOW
            for (i in text.indices) {
                val amount = ((position - i) / window).coerceIn(0f, 1f)
                if (amount >= 1f) continue
                out.setSpan(if (amount <= 0f) Hidden() else Faded(amount, 0f), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            return out
        }
        val words = WORD.findAll(text).toList()
        if (words.isEmpty()) return text
        val position = fraction.coerceAtLeast(0f) * words.size
        words.forEachIndexed { i, word ->
            val amount = (position - i).coerceIn(0f, 1f)
            if (amount >= 1f) return@forEachIndexed
            val span = if (amount <= 0f) Hidden() else Faded(amount, if (rise) (1f - amount) * textSize * RISE_SHARE else 0f)
            out.setSpan(span, word.range.first, word.range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return out
    }

    /** Part of the way in: see-through, and lower by [dropPx] while it rises. */
    private class Faded(private val amount: Float, private val dropPx: Float) : CharacterStyle() {
        override fun updateDrawState(paint: TextPaint) {
            paint.alpha = (paint.alpha * amount).toInt().coerceIn(0, 255)
            paint.baselineShift += dropPx.toInt()
            if (amount < 0.5f) paint.clearShadowLayer()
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

private const val MAX_CURVE_DEGREES = 240f
private const val LETTER_FADE_WINDOW = 4f
private const val RISE_SHARE = 0.45f
private const val SPEAKER_SCALE = 0.42f
