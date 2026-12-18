package com.montajpro.feature.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.montajpro.core.engine.BrandCorner
import com.montajpro.core.engine.BrandKit
import com.montajpro.ui.CaptionFonts
import com.montajpro.ui.CaptionTypefaces

/** Where the words of a cover sit. */
enum class CoverLayout { BOTTOM, CENTER, TOP }

/** The shape of a cover, for each place it is shown. */
enum class CoverSize(val width: Int, val height: Int) {
    VERTICAL(1080, 1920),
    WIDE(1280, 720),
    SQUARE(1080, 1080),
}

data class CoverSpec(
    val title: String = "",
    val subtitle: String = "",
    val layout: CoverLayout = CoverLayout.BOTTOM,
    val size: CoverSize = CoverSize.VERTICAL,
)

/** Draws a cover from a frame of the film, in the channel's own font, colours and logo. */
internal object CoverMaker {
    private const val MAX_TITLE_LINES = 3

    /** [scale] below 1 draws a smaller copy for the preview. */
    fun render(context: Context, frame: Bitmap, spec: CoverSpec, brand: BrandKit, scale: Float = 1f): Bitmap {
        val width = (spec.size.width * scale).toInt().coerceAtLeast(8)
        val height = (spec.size.height * scale).toInt().coerceAtLeast(8)
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        drawCropped(canvas, frame, width, height)

        val shortSide = minOf(width, height).toFloat()
        val margin = shortSide * 0.07f
        shade(canvas, spec.layout, width, height)

        val font = CaptionFonts.byId(brand.font)
        val bold = CaptionTypefaces.load(context, font, bold = true)
        val regular = CaptionTypefaces.load(context, font, bold = false)
        val textWidth = (width - margin * 2).toInt()

        val title = spec.title.trim()
        val subtitle = spec.subtitle.trim()
        val titleLayout = title.takeIf { it.isNotEmpty() }?.let {
            layout(it, bold, shortSide * 0.13f, brand.textArgb.toInt(), textWidth, MAX_TITLE_LINES)
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = regular
            textSize = shortSide * 0.055f
            color = readableOn(brand.accentArgb)
        }
        val subPad = shortSide * 0.025f
        val subTextWidth = if (subtitle.isEmpty()) 0f else minOf(subPaint.measureText(subtitle), textWidth - subPad * 2)
        val subHeight = if (subtitle.isEmpty()) 0f else subPaint.fontSpacing + subPad * 2
        val gap = if (titleLayout != null && subtitle.isNotEmpty()) shortSide * 0.03f else 0f
        val blockHeight = (titleLayout?.height ?: 0) + gap + subHeight

        val top = when (spec.layout) {
            CoverLayout.BOTTOM -> height - margin * 1.4f - blockHeight
            CoverLayout.CENTER -> (height - blockHeight) / 2f
            CoverLayout.TOP -> margin * 1.4f
        }
        if (spec.layout == CoverLayout.TOP) {
            val band = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = brand.accentArgb.toInt() }
            canvas.drawRect(0f, top + blockHeight + margin * 0.5f, width.toFloat(), top + blockHeight + margin * 0.5f + shortSide * 0.012f, band)
        }
        if (titleLayout != null) {
            canvas.save()
            canvas.translate(margin, top)
            outline(canvas, titleLayout, shortSide * 0.012f)
            titleLayout.draw(canvas)
            canvas.restore()
        }
        if (subtitle.isNotEmpty()) {
            val y = top + (titleLayout?.height ?: 0) + gap
            val boxWidth = subTextWidth + subPad * 2
            val left = (width - boxWidth) / 2f
            val box = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = brand.accentArgb.toInt() }
            canvas.drawRoundRect(RectF(left, y, left + boxWidth, y + subHeight), subPad, subPad, box)
            val shown = TextUtils.ellipsize(subtitle, subPaint, subTextWidth, TextUtils.TruncateAt.END).toString()
            val textX = (width - subPaint.measureText(shown)) / 2f
            canvas.drawText(shown, textX, y + subPad - subPaint.fontMetrics.ascent, subPaint)
        }
        drawLogo(canvas, brand, width, height, margin)
        return out
    }

    private fun drawCropped(canvas: Canvas, frame: Bitmap, width: Int, height: Int) {
        val target = width.toFloat() / height
        val source = frame.width.toFloat() / frame.height
        val crop = if (source > target) {
            val w = (frame.height * target).toInt()
            val x = (frame.width - w) / 2
            Rect(x, 0, x + w, frame.height)
        } else {
            val h = (frame.width / target).toInt()
            val y = (frame.height - h) / 2
            Rect(0, y, frame.width, y + h)
        }
        canvas.drawBitmap(frame, crop, Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
    }

    private fun shade(canvas: Canvas, layout: CoverLayout, width: Int, height: Int) {
        val paint = Paint()
        val h = height.toFloat()
        paint.shader = when (layout) {
            CoverLayout.BOTTOM -> LinearGradient(0f, h * 0.4f, 0f, h, 0x00000000, 0xD0000000.toInt(), Shader.TileMode.CLAMP)
            CoverLayout.TOP -> LinearGradient(0f, 0f, 0f, h * 0.6f, 0xD0000000.toInt(), 0x00000000, Shader.TileMode.CLAMP)
            CoverLayout.CENTER -> null
        }
        if (layout == CoverLayout.CENTER) paint.color = 0x80000000.toInt()
        canvas.drawRect(0f, 0f, width.toFloat(), h, paint)
    }

    private fun layout(text: String, face: android.graphics.Typeface, size: Float, color: Int, width: Int, lines: Int): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = face
            textSize = size
            this.color = color
        }
        // Long titles shrink until they fit in three lines.
        var current = paint
        var built = build(text, current, width, lines)
        while (built.lineCount >= lines && built.getEllipsisCount(lines - 1) > 0 && current.textSize > size * 0.55f) {
            current = TextPaint(current).apply { textSize *= 0.9f }
            built = build(text, current, width, lines)
        }
        return built
    }

    private fun build(text: String, paint: TextPaint, width: Int, lines: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(lines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setLineSpacing(0f, 1.05f)
            .build()

    private fun outline(canvas: Canvas, layout: StaticLayout, width: Float) {
        val paint = layout.paint
        val fill = paint.color
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.strokeJoin = Paint.Join.ROUND
        paint.color = 0xE6000000.toInt()
        layout.draw(canvas)
        paint.style = Paint.Style.FILL
        paint.color = fill
    }

    private fun drawLogo(canvas: Canvas, brand: BrandKit, width: Int, height: Int, margin: Float) {
        val logo = brand.logo ?: return
        val path = Uri.parse(logo.uri).path ?: return
        val bitmap = runCatching { BitmapFactory.decodeFile(path) }.getOrNull() ?: return
        val side = minOf(width, height) * brand.sizePercent / 100f
        val ratio = bitmap.width.toFloat() / bitmap.height
        val w = if (ratio >= 1f) side else side * ratio
        val h = if (ratio >= 1f) side / ratio else side
        val start = brand.corner == BrandCorner.TOP_START || brand.corner == BrandCorner.BOTTOM_START
        val atTop = brand.corner == BrandCorner.TOP_START || brand.corner == BrandCorner.TOP_END
        // As on the film, where the start corners are on the left.
        val left = if (start) margin else width - margin - w
        val top = if (atTop) margin else height - margin - h
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = brand.opacityPercent * 255 / 100 }
        canvas.drawBitmap(bitmap, null, RectF(left, top, left + w, top + h), paint)
        bitmap.recycle()
    }

    private fun readableOn(argb: Long): Int {
        val r = (argb shr 16 and 0xFF).toInt()
        val g = (argb shr 8 and 0xFF).toInt()
        val b = (argb and 0xFF).toInt()
        return if (r * 0.299 + g * 0.587 + b * 0.114 > 150) 0xFF111111.toInt() else 0xFFFFFFFF.toInt()
    }
}
