package com.montajpro.feature.templates

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import com.montajpro.core.export.ExportMath
import com.montajpro.core.export.FrameSize
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.Project
import com.montajpro.core.templates.MontageTemplate
import com.montajpro.core.templates.Moment
import com.montajpro.rendering.DrawnText
import com.montajpro.rendering.TextRenderer

/**
 * Sample art that stands where the user's pictures will go. It is drawn here, so that a template
 * can be shown without shipping or borrowing anyone's photographs.
 */
internal object TemplateScenes {

    fun frame(aspect: AspectRatio, shortSide: Int): FrameSize =
        ExportMath.frameSize(Project(id = "frame", name = "frame", aspect = aspect), shortSide)

    /** A different picture for each [index], so that the changes between shots can be seen. */
    fun scene(template: MontageTemplate, index: Int, size: FrameSize): Bitmap {
        val bitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val width = size.width.toFloat()
        val height = size.height.toFloat()
        val turn = HUE_TURNS[index % HUE_TURNS.size]
        val top = turned(template.topArgb.toInt(), turn)
        val bottom = turned(template.bottomArgb.toInt(), turn)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, width * 0.4f, height, top, bottom, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width, height, paint)
        paint.shader = null

        val short = minOf(width, height)
        val right = index % 2 == 0
        paint.color = Color.argb(46, 255, 255, 255)
        canvas.drawCircle(if (right) width * 0.76f else width * 0.24f, height * 0.2f, short * 0.2f, paint)
        paint.color = Color.argb(28, 255, 255, 255)
        canvas.drawCircle(if (right) width * 0.76f else width * 0.24f, height * 0.2f, short * 0.3f, paint)

        // Two ridges, further and nearer.
        paint.color = Color.argb(60, 0, 0, 0)
        canvas.drawPath(ridge(width, height, 0.72f, index), paint)
        paint.color = Color.argb(110, 0, 0, 0)
        canvas.drawPath(ridge(width, height, 0.84f, index + 2), paint)

        paint.color = Color.argb(120, 255, 255, 255)
        paint.textSize = short * 0.12f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText((index + 1).toString(), width / 2f, height * 0.95f, paint)
        return bitmap
    }

    /** The first shot with the words that stand on it, as the card of a template shows it. */
    fun still(template: MontageTemplate, arabic: Boolean, renderer: TextRenderer, shortSide: Int): Bitmap {
        val size = frame(template.aspect, shortSide)
        val picture = scene(template, 0, size)
        val words = template.texts
            .filter { it.moment == Moment.Whole || it.moment == Moment.Opening || it.moment == Moment.Shot(0) }
            .map { DrawnText(it.sample.of(arabic), it.style) }
        if (words.isNotEmpty()) {
            val layer = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
            renderer.draw(layer, words)
            Canvas(picture).drawBitmap(layer, 0f, 0f, null)
            layer.recycle()
        }
        return picture
    }

    private fun ridge(width: Float, height: Float, level: Float, seed: Int): Path {
        val rise = RIDGES[seed % RIDGES.size]
        return Path().apply {
            moveTo(0f, height)
            lineTo(0f, height * (level + rise[0]))
            rise.drop(1).forEachIndexed { step, offset ->
                lineTo(width * (step + 1) / (rise.size - 1), height * (level + offset))
            }
            lineTo(width, height)
            close()
        }
    }

    private fun turned(argb: Int, degrees: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(argb, hsv)
        hsv[0] = (hsv[0] + degrees + 360f) % 360f
        return Color.HSVToColor(hsv)
    }

    private val HUE_TURNS = floatArrayOf(0f, 34f, -30f, 66f, -62f, 18f)
    private val RIDGES = listOf(
        floatArrayOf(0.02f, -0.05f, 0.03f, -0.02f, 0.04f),
        floatArrayOf(-0.03f, 0.04f, -0.06f, 0.01f, -0.02f),
        floatArrayOf(0.05f, 0.00f, -0.04f, 0.05f, -0.01f),
        floatArrayOf(-0.01f, -0.04f, 0.04f, -0.05f, 0.02f),
    )
}
