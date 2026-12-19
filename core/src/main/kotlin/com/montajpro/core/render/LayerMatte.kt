package com.montajpro.core.render

import com.montajpro.core.model.KeyMode
import com.montajpro.core.model.MaskShape
import com.montajpro.core.model.Matte
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The colour key and the shape of a picture in picture, worked out on the picture itself, which is
 * drawn without shaders. They follow the film's matte shader so a key or a shape looks the same.
 */
object LayerMatte {

    /**
     * The outline that a shape keeps, in pixels of a picture [width] × [height] with y growing
     * downwards, as x, y, x, y…; null when there is no shape. A line keeps what lies below it.
     */
    fun outline(m: Matte, width: Float, height: Float, steps: Int = 96): FloatArray? {
        val cx = m.maskX / 100f * width
        val cy = m.maskY / 100f * height
        val hx = m.maskWidth / 200f * width
        val hy = m.maskHeight / 200f * height
        // Unit points, y upwards, before they are sized, turned and placed.
        val unit: List<Pair<Float, Float>> = when (m.mask) {
            MaskShape.NONE -> return null
            MaskShape.FREEHAND -> {
                if (m.points.size < 6) return null
                return FloatArray(m.points.size) { i -> m.points[i] / 100f * if (i % 2 == 0) width else height }
            }
            MaskShape.RECTANGLE -> listOf(-1f to 1f, 1f to 1f, 1f to -1f, -1f to -1f)
            MaskShape.ELLIPSE -> (0 until steps).map {
                val a = 2 * PI * it / steps
                cos(a).toFloat() to sin(a).toFloat()
            }
            MaskShape.HEART -> (0 until steps).map {
                val t = 2 * PI * it / steps
                val x = 16 * sin(t).pow(3)
                val y = 13 * cos(t) - 5 * cos(2 * t) - 2 * cos(3 * t) - cos(4 * t)
                (x / 16).toFloat() to ((y + 2.5) / 14.5).toFloat()
            }
            MaskShape.STAR -> (0 until 10).map {
                val a = PI / 2 + PI * it / 5
                val r = if (it % 2 == 0) 1.0 else 0.45
                (r * cos(a)).toFloat() to (r * sin(a)).toFloat()
            }
            MaskShape.LINE -> {
                // Far enough out to cover any part of the picture below the line.
                val far = (width + height) * 4 / max(1f, max(hx, hy))
                listOf(-far to 0f, far to 0f, far to -far, -far to -far)
            }
        }
        val sizeX = if (m.mask == MaskShape.LINE) max(hx, hy) else hx
        val sizeY = if (m.mask == MaskShape.LINE) max(hx, hy) else hy
        val turn = Math.toRadians(m.maskAngle.toDouble())
        val c = cos(turn).toFloat()
        val s = sin(turn).toFloat()
        val out = FloatArray(unit.size * 2)
        unit.forEachIndexed { i, (ux, uy) ->
            val x = ux * sizeX
            val y = -uy * sizeY
            // Clockwise on screen, where y grows downwards.
            out[i * 2] = cx + x * c - y * s
            out[i * 2 + 1] = cy + x * s + y * c
        }
        return out
    }

    /**
     * Takes the key colour out of [pixels] (ARGB, as a bitmap holds them): what is near it becomes
     * see-through, and its tint on the edges is greyed. Returns false when there is no key.
     */
    fun key(pixels: IntArray, m: Matte): Boolean {
        if (m.key != KeyMode.COLOR) return false
        val tolerance = 0.02f + m.tolerance / 100f * 0.3f
        val softness = m.softness / 100f * 0.2f
        val spill = m.spill / 100f
        val keyR = (m.keyColorArgb shr 16 and 0xFF) / 255f
        val keyG = (m.keyColorArgb shr 8 and 0xFF) / 255f
        val keyB = (m.keyColorArgb and 0xFF) / 255f
        val keyU = chromaU(keyR, keyG, keyB)
        val keyV = chromaV(keyR, keyG, keyB)
        for (i in pixels.indices) {
            val p = pixels[i]
            val alpha = p ushr 24
            if (alpha == 0) continue
            var r = (p shr 16 and 0xFF) / 255f
            var g = (p shr 8 and 0xFF) / 255f
            var b = (p and 0xFF) / 255f
            val du = chromaU(r, g, b) - keyU
            val dv = chromaV(r, g, b) - keyV
            val d = sqrt(du * du + dv * dv)
            val keep = smooth(tolerance, tolerance + softness + 0.001f, d)
            if (keep >= 1f) continue
            val near = 1f - smooth(tolerance, tolerance + softness + 0.2f, d)
            val l = 0.299f * r + 0.587f * g + 0.114f * b
            val mix = spill * near
            r += (l - r) * mix
            g += (l - g) * mix
            b += (l - b) * mix
            val a = (alpha * keep).toInt().coerceIn(0, 255)
            pixels[i] = (a shl 24) or (byte(r) shl 16) or (byte(g) shl 8) or byte(b)
        }
        return true
    }

    private fun chromaU(r: Float, g: Float, b: Float) = -0.1687f * r - 0.3313f * g + 0.5f * b
    private fun chromaV(r: Float, g: Float, b: Float) = 0.5f * r - 0.4187f * g - 0.0813f * b
    private fun byte(v: Float) = (v * 255f + 0.5f).toInt().coerceIn(0, 255)

    private fun smooth(edge0: Float, edge1: Float, x: Float): Float {
        val t = min(1f, max(0f, (x - edge0) / (edge1 - edge0)))
        return t * t * (3 - 2 * t)
    }
}
