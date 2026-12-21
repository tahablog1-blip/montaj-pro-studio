package com.montajpro.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.montajpro.core.effects.ColorGrade
import com.montajpro.core.effects.ShaderUniforms
import com.montajpro.core.effects.Shaders
import com.montajpro.core.model.ClipEffect
import com.montajpro.core.model.ColorAdjustment
import com.montajpro.core.model.ColorFilter
import com.montajpro.core.model.ColorSpec
import com.montajpro.core.model.KeyMode
import com.montajpro.core.model.MaskShape
import com.montajpro.core.model.Matte
import com.montajpro.core.model.TransitionKind
import com.montajpro.core.model.VisualEffect
import com.montajpro.core.motion.Pose
import com.montajpro.core.render.TransitionMoment
import com.montajpro.rendering.ShaderThumbnailer
import com.montajpro.rendering.ThumbnailPass
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

private const val WIDTH = 180
private const val HEIGHT = 320

/** A pixel counts as changed when its channels differ by more than this in total. */
private const val NOTICEABLE = 12
private val GRAIN_ONLY = setOf(VisualEffect.SKIN_SMOOTH, VisualEffect.DENOISE)

/**
 * Every shader compiled and run by this device's own OpenGL driver, on a picture with edges,
 * gradients, bright spots and shadows. A shader that does not compile, or whose values do not reach
 * it, leaves the picture unchanged and fails here. The results are saved as one sheet to look at.
 */
@RunWith(AndroidJUnit4::class)
class ShaderTest {

    private val thumbnailer = ShaderThumbnailer()
    private val picture = sample()
    private val drawn = mutableListOf<Pair<String, Bitmap>>()

    @Test
    fun everyLookDrawsOnThisDevice() {
        val failures = mutableListOf<String>()

        val copy = checkNotNull(render(listOf(ThumbnailPass(Shaders.COPY, emptyMap())))) { "Cannot draw at all" }
        assertTrue("A plain copy changed ${changed(picture, copy)} of the picture", changed(picture, copy) < 0.01)
        drawn += "ORIGINAL" to copy

        fun expectChange(name: String, atLeast: Double, vararg attempts: List<ThumbnailPass>, from: Bitmap = picture) {
            var best = 0.0
            var shown: Bitmap? = null
            for (passes in attempts) {
                val result = render(passes, from) ?: continue
                val amount = changed(from, result)
                if (shown == null || amount > best) {
                    best = amount
                    shown = result
                }
            }
            Log.i("Acceptance", "Shader $name changed $best")
            if (shown != null) drawn += name to shown
            if (best < atLeast) failures += "$name changed only $best"
        }

        VisualEffect.entries.forEach { effect ->
            // Some effects move with time and are at rest at particular moments.
            val moments = listOf(0.6f, 0.13f, 1.37f).map { passes(ClipEffect(effect, intensity = 100), it) }
            // Smoothing keeps clean edges and flat colour as they are, so it is shown grainy skin.
            // Bars are only taken away where the film has them.
            val from = when {
                effect in GRAIN_ONLY -> grainySkin
                effect == VisualEffect.BARS_REMOVE -> letterboxed
                else -> picture
            }
            expectChange(effect.name, 0.005, *moments.toTypedArray(), from = from)
        }

        // A setting the device's driver does not pass on would leave the effect as it was.
        val tinted = ClipEffect(VisualEffect.VIGNETTE, intensity = 100, colorArgb = 0xFF00E5FF)
        val corner = checkNotNull(render(passes(tinted, 0.6f))).getPixel(2, 2)
        if (Color.blue(corner) < 150 || Color.red(corner) > 90) {
            failures += "A chosen vignette colour did not reach the picture: ${Integer.toHexString(corner)}"
        }
        val faint = ClipEffect(VisualEffect.PIXELATE, intensity = 100, opacityPercent = 0)
        val untouched = checkNotNull(render(passes(faint, 0.6f)))
        if (changed(picture, untouched) > 0.01) failures += "An effect at no opacity still changed the picture"

        ColorFilter.entries.filter { it != ColorFilter.NONE }.forEach { filter ->
            expectChange(filter.name, 0.05, color(ColorSpec(filter)))
        }
        ColorAdjustment.entries.forEach { adjustment ->
            expectChange(adjustment.name, 0.05, color(ColorSpec(adjustments = mapOf(adjustment to 70))))
        }
        // A mixing change is given a second picture: the sample in negative, unlike it everywhere.
        val other = negative(picture)
        TransitionKind.entries.filter { it.mixes }.forEach { kind ->
            fun at(progress: Float) = listOf(
                ThumbnailPass(Shaders.transition(kind), ShaderUniforms.mix(progress, WIDTH, HEIGHT), other),
            )
            expectChange(kind.name, 0.1, at(0.55f))
            val start = render(at(0f))
            val end = render(at(1f))
            if (start == null || changed(other, start) > 0.01) failures += "$kind does not start on the old picture"
            if (end == null || changed(picture, end) > 0.01) failures += "$kind does not end on the new picture"
        }
        TransitionKind.entries.filter { it != TransitionKind.NONE && !it.mixes }.forEach { kind ->
            val uniforms = ShaderUniforms.transition(TransitionMoment(kind, 0.55f, 1), WIDTH, HEIGHT, 0.6f)
            expectChange(kind.name, 0.1, listOf(ThumbnailPass(Shaders.transition(kind), uniforms)))
        }

        // A circle in the middle keeps the picture there and blacks out the corners.
        val circle = Matte(mask = MaskShape.ELLIPSE, maskWidth = 50, maskHeight = 30, feather = 0)
        fun matte(m: Matte) = listOf(ThumbnailPass(Shaders.matte, ShaderUniforms.matte(m, WIDTH, HEIGHT)))
        expectChange("MASK", 0.3, matte(circle))
        val masked = checkNotNull(render(matte(circle)))
        if (brightness(masked.getPixel(2, 2)) > 6) failures += "The mask left a corner showing"
        if (changed(picture, checkNotNull(render(matte(circle.copy(invert = true))))) < 0.05) {
            failures += "An inverted mask changed nothing"
        }
        expectChange("KEY", 0.01, matte(Matte(key = KeyMode.COLOR, keyColorArgb = 0xFFB5527A, tolerance = 60)))

        // A quarter of the height downwards: the top must be empty and the bottom must not.
        val moved = checkNotNull(
            render(listOf(ThumbnailPass(Shaders.motion, ShaderUniforms.motion(Pose(dy = 0.25f), WIDTH, HEIGHT)))),
        )
        drawn += "MOVED DOWN" to moved
        val above = moved.getPixel(WIDTH / 2, HEIGHT / 10)
        val below = moved.getPixel(WIDTH / 2, HEIGHT * 9 / 10)
        if (brightness(above) > 6) failures += "Moving down left the top filled: ${Integer.toHexString(above)}"
        if (brightness(below) <= 6) failures += "Moving down emptied the bottom"

        saveSheet()
        assertTrue(failures.joinToString("; "), failures.isEmpty())
    }

    private fun render(passes: List<ThumbnailPass>, from: Bitmap = picture): Bitmap? =
        runBlocking { thumbnailer.render(from, passes) }

    /** Skin-coloured picture with grain in it, which smoothing and denoising should calm. */
    private val grainySkin: Bitmap by lazy {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val random = java.util.Random(7)
        for (y in 0 until HEIGHT) {
            for (x in 0 until WIDTH) {
                val grain = random.nextInt(41) - 20
                bitmap.setPixel(
                    x,
                    y,
                    Color.rgb((224 + grain).coerceIn(0, 255), (172 + grain).coerceIn(0, 255), (140 + grain).coerceIn(0, 255)),
                )
            }
        }
        bitmap
    }

    private fun passes(effect: ClipEffect, seconds: Float): List<ThumbnailPass> = listOf(
        ThumbnailPass(Shaders.effect(effect.type), ShaderUniforms.effect(effect, WIDTH, HEIGHT, seconds)),
    )

    private fun color(spec: ColorSpec): List<ThumbnailPass> =
        listOf(ThumbnailPass(Shaders.color, ShaderUniforms.color(ColorGrade.uniforms(spec), WIDTH, HEIGHT)))

    private fun negative(source: Bitmap): Bitmap {
        val pixels = IntArray(WIDTH * HEIGHT)
        source.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT)
        for (index in pixels.indices) pixels[index] = pixels[index] xor 0x00FFFFFF
        return Bitmap.createBitmap(pixels, WIDTH, HEIGHT, Bitmap.Config.ARGB_8888).copy(Bitmap.Config.ARGB_8888, true)
    }

    private fun brightness(pixel: Int): Int = Color.red(pixel) + Color.green(pixel) + Color.blue(pixel)

    /** The fraction of pixels that visibly differ. */
    private fun changed(first: Bitmap, second: Bitmap): Double {
        var different = 0
        var total = 0
        for (y in 0 until HEIGHT step 2) {
            for (x in 0 until WIDTH step 2) {
                val a = first.getPixel(x, y)
                val b = second.getPixel(x, y)
                val distance = abs(Color.red(a) - Color.red(b)) +
                    abs(Color.green(a) - Color.green(b)) +
                    abs(Color.blue(a) - Color.blue(b))
                if (distance > NOTICEABLE) different++
                total++
            }
        }
        return different.toDouble() / total
    }

    /** The sample picture with black bars above and below it, as a wide film shown tall. */
    private val letterboxed: Bitmap by lazy {
        val bitmap = picture.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(bitmap)
        val paint = Paint().apply { color = Color.BLACK }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT * 0.15f, paint)
        canvas.drawRect(0f, HEIGHT * 0.85f, WIDTH.toFloat(), HEIGHT.toFloat(), paint)
        bitmap
    }

    private fun sample(): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(
            0f,
            0f,
            WIDTH.toFloat(),
            HEIGHT.toFloat(),
            intArrayOf(0xFF1B2A6B.toInt(), 0xFFB5527A.toInt(), 0xFFE8B04B.toInt()),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), paint)
        paint.shader = null
        for (row in 0 until 6) {
            for (column in 0 until 6) {
                paint.color = if ((row + column) % 2 == 0) 0xFFEDEDED.toInt() else 0xFF202020.toInt()
                val x = 30f + column * 20f
                val y = 100f + row * 20f
                canvas.drawRect(x, y, x + 20f, y + 20f, paint)
            }
        }
        paint.color = Color.WHITE
        canvas.drawCircle(130f, 55f, 26f, paint)
        paint.color = 0xFF14A06A.toInt()
        canvas.drawCircle(55f, 265f, 34f, paint)
        return bitmap
    }

    private fun saveSheet() {
        // Half size: there are hundreds of looks, and the sheet is only for looking over.
        val columns = 16
        val label = 18
        val width = WIDTH / 2
        val height = HEIGHT / 2
        val rows = (drawn.size + columns - 1) / columns
        val sheet = Bitmap.createBitmap(columns * (width + 6), rows * (height + label + 6), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.DKGRAY)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 10f
        }
        drawn.forEachIndexed { index, (name, bitmap) ->
            val x = (index % columns) * (width + 6f)
            val y = (index / columns) * (height + label + 6f)
            canvas.drawText(name, x + 2, y + 14, text)
            canvas.drawBitmap(bitmap, null, RectF(x, y + label, x + width, y + label + height), null)
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = File(context.filesDir, "screenshots").apply { mkdirs() }
        File(folder, "shader-sheet.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
