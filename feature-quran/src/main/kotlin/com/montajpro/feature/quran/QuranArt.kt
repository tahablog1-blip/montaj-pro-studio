package com.montajpro.feature.quran

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.quran.QuranLook
import com.montajpro.core.quran.VerseFitter
import com.montajpro.rendering.TextRenderer
import java.io.File
import java.io.IOException
import java.util.Random
import kotlin.math.max
import kotlin.math.min

/** The width and height of a frame of [aspect] whose shorter side is [short]. */
internal fun frameOf(aspect: AspectRatio, short: Int): Pair<Int, Int> = if (aspect.w >= aspect.h) {
    short * aspect.w / aspect.h to short
} else {
    short to short * aspect.h / aspect.w
}

/** Measures Quran text with the engine that will draw it, against the room an ayah has. */
class TextVerseFitter(private val renderer: TextRenderer) : VerseFitter {
    override fun fits(text: String, style: TextStyleSpec, aspect: AspectRatio): Boolean =
        fitsIn(text, style, aspect, ROOM_PERCENT)

    override fun fitsIn(text: String, style: TextStyleSpec, aspect: AspectRatio, roomPercent: Int): Boolean {
        val (width, height) = frameOf(aspect, MEASURE_SHORT_SIDE)
        return renderer.measure(text, style, width, height).height <= height * roomPercent / 100f
    }

    private companion object {
        const val MEASURE_SHORT_SIDE = 1080

        /** The part of the frame between the surah's name and the reciter's, with air around it. */
        const val ROOM_PERCENT = 55
    }
}

/**
 * The backgrounds of the ready looks, drawn by the app: skies, paper and geometric ornament only,
 * with nothing living in any of them.
 */
internal object QuranArt {
    private const val SHORT_SIDE = 1080

    /** The picture of [look] as a file the timeline can use; drawn the first time it is wanted. */
    fun file(context: Context, look: QuranLook, aspect: AspectRatio): MediaRef {
        val (width, height) = frameOf(aspect, SHORT_SIDE)
        val folder = File(context.filesDir, "quran-backgrounds")
        if (!folder.mkdirs() && !folder.isDirectory) throw IOException("Cannot create ${folder.path}")
        val file = File(folder, "${look.id}-${width}x$height-v1.png")
        if (file.length() == 0L) {
            val bitmap = draw(look, width, height)
            val part = File(folder, "${file.name}.part")
            part.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            if (!part.renameTo(file)) throw IOException("Cannot write ${file.path}")
        }
        return MediaRef(
            uri = Uri.fromFile(file).toString(),
            name = file.name,
            kind = MediaKind.IMAGE,
            durationUs = 0,
            width = width,
            height = height,
        )
    }

    fun draw(look: QuranLook, width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val w = width.toFloat()
        val h = height.toFloat()
        when (look.id) {
            "night" -> night(canvas, w, h)
            "mushaf" -> mushaf(canvas, w, h)
            "emerald" -> emerald(canvas, w, h)
            "dawn" -> dawn(canvas, w, h)
            "mine" -> canvas.drawColor(Color.rgb(38, 38, 46))
            else -> black(canvas, w, h)
        }
        return bitmap
    }

    private fun paint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun line(color: Int, width: Float) = paint(color).apply {
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeJoin = Paint.Join.MITER
    }

    private fun vertical(canvas: Canvas, w: Float, h: Float, colors: IntArray, stops: FloatArray) {
        val shade = Paint(Paint.DITHER_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, h, colors, stops, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w, h, shade)
    }

    private fun night(canvas: Canvas, w: Float, h: Float) {
        vertical(
            canvas, w, h,
            intArrayOf(0xFF0A0F26.toInt(), 0xFF1A2149.toInt(), 0xFF080A18.toInt()),
            floatArrayOf(0f, 0.55f, 1f),
        )
        val random = Random(7)
        val unit = min(w, h)
        val star = paint(Color.WHITE)
        repeat(170) {
            star.alpha = 40 + random.nextInt(150)
            canvas.drawCircle(random.nextFloat() * w, random.nextFloat() * h, unit * (0.0008f + random.nextFloat() * 0.0022f), star)
        }
        // A pointed arch, like a niche around the words.
        val gold = line(Color.argb(80, 232, 195, 106), unit * 0.004f)
        val left = w * 0.055f
        val right = w * 0.945f
        val shoulder = h * 0.24f
        val arch = Path().apply {
            moveTo(left, h * 0.955f)
            lineTo(left, shoulder)
            cubicTo(left, h * 0.09f, w * 0.34f, h * 0.085f, w / 2, h * 0.035f)
            cubicTo(w * 0.66f, h * 0.085f, right, h * 0.09f, right, shoulder)
            lineTo(right, h * 0.955f)
        }
        canvas.drawPath(arch, gold)
    }

    private fun mushaf(canvas: Canvas, w: Float, h: Float) {
        canvas.drawColor(0xFFF4ECD6.toInt())
        val unit = min(w, h)
        // The grain of the paper.
        val random = Random(11)
        val grain = paint(Color.rgb(140, 118, 70))
        repeat(2600) {
            grain.alpha = 10 + random.nextInt(22)
            canvas.drawCircle(random.nextFloat() * w, random.nextFloat() * h, unit * 0.0015f, grain)
        }
        val gold = 0xFFB28A2E.toInt()
        val outer = unit * 0.035f
        val inner = unit * 0.058f
        canvas.drawRect(outer, outer, w - outer, h - outer, line(gold, unit * 0.008f))
        canvas.drawRect(inner, inner, w - inner, h - inner, line(0xFF1F5C43.toInt(), unit * 0.003f))
        val middle = (outer + inner) / 2
        for (x in floatArrayOf(middle, w - middle)) {
            for (y in floatArrayOf(middle, h - middle)) {
                star(canvas, x, y, unit * 0.034f, paint(gold))
                star(canvas, x, y, unit * 0.016f, paint(0xFF1F5C43.toInt()))
            }
        }
    }

    private fun emerald(canvas: Canvas, w: Float, h: Float) {
        vertical(canvas, w, h, intArrayOf(0xFF11473A.toInt(), 0xFF0A2C24.toInt()), floatArrayOf(0f, 1f))
        val unit = min(w, h)
        val step = unit / 6
        val outline = line(Color.argb(26, 233, 203, 123), unit * 0.0025f)
        var row = 0
        var y = 0f
        while (y < h + step) {
            var x = if (row % 2 == 0) 0f else step / 2
            while (x < w + step) {
                star(canvas, x, y, step * 0.42f, outline)
                x += step
            }
            y += step
            row++
        }
        // Calmer behind the words than at the edges.
        val calm = Paint(Paint.DITHER_FLAG).apply {
            shader = RadialGradient(
                w / 2, h / 2, max(w, h) * 0.55f,
                intArrayOf(Color.argb(190, 9, 40, 32), Color.argb(0, 9, 40, 32)), null, Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w, h, calm)
        canvas.drawRect(unit * 0.04f, unit * 0.04f, w - unit * 0.04f, h - unit * 0.04f, line(Color.argb(150, 233, 203, 123), unit * 0.004f))
    }

    private fun dawn(canvas: Canvas, w: Float, h: Float) {
        vertical(
            canvas, w, h,
            intArrayOf(
                0xFF1A1842.toInt(), 0xFF4A3874.toInt(), 0xFF76507A.toInt(),
                0xFFC9707A.toInt(), 0xFFF2AC66.toInt(),
            ),
            floatArrayOf(0f, 0.38f, 0.62f, 0.78f, 0.9f),
        )
        hills(canvas, w, h, floatArrayOf(0.86f, 0.80f, 0.85f, 0.81f, 0.87f, 0.83f), 0xFF3C2347.toInt())
        hills(canvas, w, h, floatArrayOf(0.90f, 0.88f, 0.84f, 0.90f, 0.86f, 0.91f), 0xFF1D1130.toInt())
    }

    /** A ridge whose height at evenly spaced places is [crest], as parts of the frame from the top. */
    private fun hills(canvas: Canvas, w: Float, h: Float, crest: FloatArray, color: Int) {
        val gap = w / (crest.size - 1)
        val ridge = Path().apply {
            moveTo(0f, h)
            lineTo(0f, h * crest[0])
            for (index in 1 until crest.size) {
                val fromX = gap * (index - 1)
                val toX = gap * index
                cubicTo(fromX + gap / 2, h * crest[index - 1], toX - gap / 2, h * crest[index], toX, h * crest[index])
            }
            lineTo(w, h)
            close()
        }
        canvas.drawPath(ridge, paint(color))
    }

    private fun black(canvas: Canvas, w: Float, h: Float) {
        canvas.drawColor(0xFF08080A.toInt())
        val glow = Paint(Paint.DITHER_FLAG).apply {
            shader = RadialGradient(w / 2, h / 2, max(w, h) * 0.6f, 0xFF18181D.toInt(), 0xFF08080A.toInt(), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w, h, glow)
    }

    /** The eight-pointed star made of two squares. */
    private fun star(canvas: Canvas, x: Float, y: Float, radius: Float, paint: Paint) {
        val half = radius * 0.72f
        val square = RectF(x - half, y - half, x + half, y + half)
        canvas.drawRect(square, paint)
        val saved = canvas.save()
        canvas.rotate(45f, x, y)
        canvas.drawRect(square, paint)
        canvas.restoreToCount(saved)
    }
}
