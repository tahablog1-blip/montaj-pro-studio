package com.montajpro.rendering

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import com.montajpro.core.graphics.Anchor
import com.montajpro.core.graphics.Box
import com.montajpro.core.graphics.Fill
import com.montajpro.core.graphics.Group
import com.montajpro.core.graphics.ImageNode
import com.montajpro.core.graphics.Node
import com.montajpro.core.graphics.Scene
import com.montajpro.core.graphics.Shadow
import com.montajpro.core.graphics.Shape
import com.montajpro.core.graphics.ShapeNode
import com.montajpro.core.graphics.Stroke
import com.montajpro.core.graphics.TextNode
import com.montajpro.core.model.hasArabic
import java.io.File

/**
 * Draws match graphics with the platform's canvas. Preview, export, still images and the studio's
 * moving thumbnails all go through here.
 *
 * Only for software canvases (a canvas over a bitmap): blurred shadows need one. Safe to call from
 * several threads at once.
 */
class GraphicRenderer(private val typefaces: TypefaceResolver) {

    private val pictures = object : LruCache<String, Bitmap>(PICTURE_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    /** Clears [bitmap], which stands for the whole frame, and draws the scenes, later on top. */
    fun draw(bitmap: Bitmap, scenes: List<Scene>) {
        bitmap.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(bitmap)
        scenes.forEach { draw(canvas, it, bitmap.width, bitmap.height) }
    }

    /** Draws [scene] over what is already on [canvas], which is [width] by [height] pixels. */
    fun draw(canvas: Canvas, scene: Scene, width: Int, height: Int) {
        val unit = minOf(width, height) / 1000f
        if (unit <= 0f) return
        canvas.save()
        canvas.scale(unit, unit)
        scene.nodes.forEach { node(canvas, it, scene) }
        canvas.restore()
    }

    private fun node(canvas: Canvas, node: Node, scene: Scene) {
        when (node) {
            is ShapeNode -> shape(canvas, node)
            is TextNode -> text(canvas, node)
            is ImageNode -> image(canvas, node)
            is Group -> group(canvas, node, scene)
        }
    }

    private fun group(canvas: Canvas, group: Group, scene: Scene) {
        val sweep = group.sweep
        val layered = group.alpha < OPAQUE || sweep != null
        if (layered) {
            if (group.alpha <= 0f) return
            val paint = Paint().apply { alpha = (group.alpha.coerceIn(0f, 1f) * 255).toInt() }
            canvas.saveLayer(null, paint)
        }
        canvas.save()
        canvas.translate(group.dx, group.dy)
        canvas.translate(group.pivotX, group.pivotY)
        canvas.rotate(group.rotate)
        canvas.skew(group.skewX, 0f)
        canvas.scale(group.scaleX, group.scaleY)
        canvas.translate(-group.pivotX, -group.pivotY)
        group.clip?.let { canvas.clipPath(path(it)) }
        group.children.forEach { node(canvas, it, scene) }
        canvas.restore()

        if (sweep != null) {
            // A leaning band of light, drawn only over what this layer already holds.
            val height = scene.height
            val clear = sweep.argb and 0x00FFFFFF
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                shader = LinearGradient(
                    sweep.x - sweep.width / 2, 0f, sweep.x + sweep.width / 2, 0f,
                    intArrayOf(clear, sweep.argb, clear), null, Shader.TileMode.CLAMP,
                )
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
            }
            canvas.save()
            canvas.translate(sweep.slant * height / 2, 0f)
            canvas.skew(-sweep.slant, 0f)
            canvas.drawRect(sweep.x - sweep.width / 2, -height, sweep.x + sweep.width / 2, height * 2, paint)
            canvas.restore()
        }
        if (layered) canvas.restore()
    }

    private fun shape(canvas: Canvas, node: ShapeNode) {
        val path = path(node.shape)
        val fill = node.fill.takeUnless { node.shape is Shape.Arc || node.shape is Shape.Line }
        val stroke = node.stroke?.takeIf { it.width > 0f }
        node.shadow?.let { shadow ->
            if (fill != null) {
                shadowPaint(shadow, strongestAlpha(fill))?.let { drawShifted(canvas, shadow) { drawPath(path, it) } }
            } else if (stroke != null) {
                shadowPaint(shadow, Color.alpha(stroke.argb))?.let {
                    outline(it, stroke)
                    drawShifted(canvas, shadow) { drawPath(path, it) }
                }
            }
        }
        if (fill != null) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
            apply(paint, fill)
            canvas.drawPath(path, paint)
        }
        if (stroke != null) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = stroke.argb }
            outline(paint, stroke)
            canvas.drawPath(path, paint)
        }
    }

    private fun outline(paint: Paint, stroke: Stroke) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke.width
        if (stroke.round) {
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
        }
        if (stroke.dash > 0f && stroke.gap > 0f) {
            paint.pathEffect = DashPathEffect(floatArrayOf(stroke.dash, stroke.gap), stroke.phase)
        }
    }

    private fun text(canvas: Canvas, node: TextNode) {
        if (node.text.isEmpty() || node.size <= 0f) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
            typeface = typefaces.resolve(node.font, node.bold)
            textSize = node.size
            textAlign = when (node.anchor) {
                Anchor.LEFT -> Paint.Align.LEFT
                Anchor.CENTER -> Paint.Align.CENTER
                Anchor.RIGHT -> Paint.Align.RIGHT
            }
        }
        // A right-to-left mark first makes Arabic lines read from the right whatever they start with.
        val line = if (hasArabic(node.text)) "\u200f${node.text}" else node.text
        val wide = paint.measureText(line)
        if (node.maxWidth > 0f && wide > node.maxWidth) paint.textSize = node.size * node.maxWidth / wide

        // Centre the em box on y.
        val metrics = paint.fontMetrics
        val ascent = -metrics.ascent
        val descent = metrics.descent
        val baseline = node.y + paint.textSize * (ascent - descent) / (2 * (ascent + descent).coerceAtLeast(1f))

        node.stroke?.takeIf { it.width > 0f }?.let { stroke ->
            val outline = Paint(paint).apply {
                style = Paint.Style.STROKE
                strokeJoin = Paint.Join.ROUND
                strokeWidth = stroke.width * 2
                color = stroke.argb
            }
            canvas.drawText(line, node.x, baseline, outline)
        }
        node.shadow?.let { shadow ->
            val blurred = Paint(paint)
            val alpha = Color.alpha(shadow.argb) * strongestAlpha(node.fill) / 255
            if (alpha > 0) {
                blurred.color = (shadow.argb and 0x00FFFFFF) or (alpha shl 24)
                blur(shadow)?.let { blurred.maskFilter = it }
                drawShifted(canvas, shadow) { drawText(line, node.x, baseline, blurred) }
            }
        }
        apply(paint, node.fill)
        canvas.drawText(line, node.x, baseline, paint)
    }

    private fun image(canvas: Canvas, node: ImageNode) {
        val box = node.box
        if (box.w <= 0f || box.h <= 0f) return
        val bitmap = picture(node.path)
        if (bitmap == null) {
            // The file is gone: say so quietly rather than leaving a hole.
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MISSING }
            if (node.circle) canvas.drawOval(rect(box), paint)
            else canvas.drawRoundRect(rect(box), node.radius, node.radius, paint)
            return
        }
        if (node.badge && clearCorners(bitmap)) {
            // A crest, not a flag: the whole of it inside the disc.
            val side = box.w * CREST_INSIDE
            val inside = Box.centred(box.cx, box.cy, side, side)
            image(canvas, node.copy(box = inside, circle = false, cover = false, badge = false))
            return
        }
        val wider = box.w / bitmap.width
        val taller = box.h / bitmap.height
        val scale = if (node.cover) maxOf(wider, taller) else minOf(wider, taller)
        val drawn = Box.centred(box.cx, box.cy, bitmap.width * scale, bitmap.height * scale)
        val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        shader.setLocalMatrix(
            Matrix().apply {
                setScale(scale, scale)
                postTranslate(drawn.x, drawn.y)
            },
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
        val shown = rect(if (node.cover) box else drawn)
        if (node.circle) {
            canvas.save()
            // A fitted picture keeps its own edges inside the circle.
            if (!node.cover) canvas.clipRect(shown)
            canvas.drawOval(rect(box), paint)
            canvas.restore()
        } else {
            canvas.drawRoundRect(shown, node.radius, node.radius, paint)
        }
    }

    private fun clearCorners(bitmap: Bitmap): Boolean {
        if (!bitmap.hasAlpha()) return false
        val right = bitmap.width - 1
        val bottom = bitmap.height - 1
        return listOf(0 to 0, right to 0, 0 to bottom, right to bottom)
            .all { (x, y) -> Color.alpha(bitmap.getPixel(x, y)) < 32 }
    }

    private fun picture(path: String): Bitmap? {
        val file = File(path)
        if (!file.isFile) return null
        val key = "$path:${file.lastModified()}:${file.length()}"
        pictures.get(key)?.let { return it }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_PICTURE_SIDE) sample *= 2
        val decoded = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        pictures.put(key, decoded)
        return decoded
    }

    private fun path(shape: Shape): Path = Path().apply {
        when (shape) {
            is Shape.Rect -> {
                val box = shape.box
                if (box.w > 0f && box.h > 0f) {
                    val radius = shape.radius.coerceIn(0f, minOf(box.w, box.h) / 2)
                    addRoundRect(rect(box), radius, radius, Path.Direction.CW)
                }
            }
            is Shape.Oval -> addOval(rect(shape.box), Path.Direction.CW)
            is Shape.Poly -> {
                val points = shape.points
                if (points.size >= 4) {
                    moveTo(points[0], points[1])
                    for (i in 2 until points.size - 1 step 2) lineTo(points[i], points[i + 1])
                    close()
                }
            }
            is Shape.Arc -> if (shape.sweep >= 360f) {
                addOval(rect(shape.box), Path.Direction.CW)
            } else {
                addArc(rect(shape.box), shape.start, shape.sweep)
            }
            is Shape.Line -> {
                val points = shape.points
                if (points.size >= 4) {
                    moveTo(points[0], points[1])
                    for (i in 2 until points.size - 1 step 2) lineTo(points[i], points[i + 1])
                }
            }
            is Shape.Cutout -> {
                addRect(rect(shape.outer), Path.Direction.CW)
                // Taken out one at a time, so that two lights that overlap stay lit where they meet.
                shape.holes.forEach { hole ->
                    op(Path().apply { addOval(rect(hole), Path.Direction.CW) }, Path.Op.DIFFERENCE)
                }
            }
        }
    }

    private fun rect(box: Box) = RectF(box.x, box.y, box.right, box.bottom)

    private fun apply(paint: Paint, fill: Fill) {
        when (fill) {
            is Fill.Solid -> {
                paint.shader = null
                paint.color = fill.argb
            }
            is Fill.Linear -> {
                // The gradient carries its own transparency.
                paint.color = Color.BLACK
                paint.shader = LinearGradient(
                    fill.x0, fill.y0, fill.x1, fill.y1, atLeastTwo(fill.colors), null, Shader.TileMode.CLAMP,
                )
            }
            is Fill.Radial -> {
                paint.color = Color.BLACK
                paint.shader = RadialGradient(
                    fill.cx, fill.cy, maxOf(fill.radius, 1f), atLeastTwo(fill.colors), null, Shader.TileMode.CLAMP,
                )
            }
        }
    }

    private fun atLeastTwo(colors: List<Int>): IntArray = when (colors.size) {
        0 -> intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT)
        1 -> intArrayOf(colors[0], colors[0])
        else -> colors.toIntArray()
    }

    private fun strongestAlpha(fill: Fill): Int = when (fill) {
        is Fill.Solid -> Color.alpha(fill.argb)
        is Fill.Linear -> fill.colors.maxOfOrNull { Color.alpha(it) } ?: 0
        is Fill.Radial -> fill.colors.maxOfOrNull { Color.alpha(it) } ?: 0
    }

    private fun shadowPaint(shadow: Shadow, casterAlpha: Int): Paint? {
        val alpha = Color.alpha(shadow.argb) * casterAlpha / 255
        if (alpha <= 0) return null
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (shadow.argb and 0x00FFFFFF) or (alpha shl 24)
            blur(shadow)?.let { maskFilter = it }
        }
    }

    /** The blur of [shadow] has the spread a web canvas gives the same number. */
    private fun blur(shadow: Shadow): BlurMaskFilter? {
        val radius = (shadow.blur / 2 - 0.5f) / BLUR_SIGMA_PER_RADIUS
        return if (radius > 0.1f) BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL) else null
    }

    private inline fun drawShifted(canvas: Canvas, shadow: Shadow, draw: Canvas.() -> Unit) {
        canvas.save()
        canvas.translate(shadow.dx, shadow.dy)
        canvas.draw()
        canvas.restore()
    }

    private companion object {
        const val OPAQUE = 0.999f
        const val BLUR_SIGMA_PER_RADIUS = 0.57735f
        const val MAX_PICTURE_SIDE = 1280
        const val PICTURE_CACHE_BYTES = 24 * 1024 * 1024
        const val MISSING = 0x66808890

        /** A square this wide, of the disc, stays inside it. */
        const val CREST_INSIDE = 0.74f
    }
}
