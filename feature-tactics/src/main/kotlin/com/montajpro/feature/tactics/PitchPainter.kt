package com.montajpro.feature.tactics

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.net.Uri
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.tactics.BoardShape
import com.montajpro.core.tactics.PitchLayout
import com.montajpro.core.tactics.PitchLook
import java.io.File
import kotlin.math.min

/**
 * Draws a pitch to its real measures (105 by 68 metres) where [PitchLayout] puts it, so that
 * the players of a board stand on the lines they should.
 */
object PitchPainter {

    fun draw(shape: BoardShape, look: PitchLook, scale: Float = 1f): Bitmap {
        val width = (shape.width * scale).toInt().coerceAtLeast(16)
        val height = (shape.height * scale).toInt().coerceAtLeast(16)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val area = PitchLayout.area(shape)
        val colours = colours(look)
        canvas.drawColor(colours.surround)

        val left = area.left * width
        val top = area.top * height
        val w = area.width * width
        val h = area.height * height
        // Metres along the pitch (from the home goal) and across it (from the home left) to pixels.
        val lengthPx = if (area.vertical) h else w
        val widthPx = if (area.vertical) w else h
        fun x(along: Float, across: Float) = if (area.vertical) left + across / PitchLayout.WIDTH_M * widthPx else left + along / PitchLayout.LENGTH_M * lengthPx
        fun y(along: Float, across: Float) = if (area.vertical) top + h - along / PitchLayout.LENGTH_M * lengthPx else top + across / PitchLayout.WIDTH_M * widthPx
        val perMetre = lengthPx / PitchLayout.LENGTH_M

        // The grass, in bands across the pitch as a mower leaves it.
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        fill.color = colours.grass
        canvas.drawRect(left, top, left + w, top + h, fill)
        if (colours.stripe != colours.grass) {
            fill.color = colours.stripe
            val bands = 14
            for (i in 0 until bands step 2) {
                val a0 = PitchLayout.LENGTH_M * i / bands
                val a1 = PitchLayout.LENGTH_M * (i + 1) / bands
                canvas.drawRect(rect(x(a0, 0f), y(a0, 0f), x(a1, PitchLayout.WIDTH_M), y(a1, PitchLayout.WIDTH_M)), fill)
            }
        }

        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = colours.line
            strokeWidth = (min(width, height) * 0.0042f).coerceAtLeast(1.5f)
            strokeCap = Paint.Cap.ROUND
        }
        val spot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colours.line }
        fun box(a0: Float, c0: Float, a1: Float, c1: Float) = canvas.drawRect(rect(x(a0, c0), y(a0, c0), x(a1, c1), y(a1, c1)), line)
        val half = PitchLayout.WIDTH_M / 2

        box(0f, 0f, PitchLayout.LENGTH_M, PitchLayout.WIDTH_M)
        canvas.drawLine(x(52.5f, 0f), y(52.5f, 0f), x(52.5f, PitchLayout.WIDTH_M), y(52.5f, PitchLayout.WIDTH_M), line)
        canvas.drawCircle(x(52.5f, half), y(52.5f, half), 9.15f * perMetre, line)
        canvas.drawCircle(x(52.5f, half), y(52.5f, half), 0.45f * perMetre, spot)

        for (end in listOf(0f, PitchLayout.LENGTH_M)) {
            val inward = if (end == 0f) 1f else -1f
            // Penalty area, goal area, penalty spot and the arc outside the area.
            box(end, half - 20.16f, end + inward * 16.5f, half + 20.16f)
            box(end, half - 9.16f, end + inward * 5.5f, half + 9.16f)
            val spotAlong = end + inward * 11f
            canvas.drawCircle(x(spotAlong, half), y(spotAlong, half), 0.4f * perMetre, spot)
            arc(canvas, line, x(spotAlong, half), y(spotAlong, half), 9.15f * perMetre, area.vertical, inward, 16.5f - 11f, perMetre)
            // Corner arcs.
            for (side in listOf(0f, PitchLayout.WIDTH_M)) {
                val cx = x(end, side)
                val cy = y(end, side)
                canvas.drawCircle(cx, cy, 1f * perMetre, line)
            }
        }
        // The corner arcs were drawn whole; cover the parts outside the pitch with the surround.
        val outside = Paint().apply { color = colours.surround }
        canvas.drawRect(0f, 0f, width.toFloat(), top - line.strokeWidth, outside)
        canvas.drawRect(0f, top + h + line.strokeWidth, width.toFloat(), height.toFloat(), outside)
        canvas.drawRect(0f, top - line.strokeWidth, left - line.strokeWidth, top + h + line.strokeWidth, outside)
        canvas.drawRect(left + w + line.strokeWidth, top - line.strokeWidth, width.toFloat(), top + h + line.strokeWidth, outside)
        // The goals stand outside the lines, so they are drawn again over the cover.
        val goal = Paint(line).apply { strokeWidth = line.strokeWidth * 1.4f }
        for (end in listOf(0f, PitchLayout.LENGTH_M)) {
            val inward = if (end == 0f) 1f else -1f
            canvas.drawRect(rect(x(end, half - 3.66f), y(end, half - 3.66f), x(end - inward * 1.8f, half + 3.66f), y(end - inward * 1.8f, half + 3.66f)), goal)
        }
        return bitmap
    }

    /** The part of the penalty arc that lies outside the area. */
    private fun arc(canvas: Canvas, paint: Paint, cx: Float, cy: Float, r: Float, vertical: Boolean, inward: Float, gap: Float, perMetre: Float) {
        val reach = gap * perMetre
        if (reach >= r) return
        val half = Math.toDegrees(kotlin.math.acos((reach / r).toDouble())).toFloat()
        // The arc faces the middle of the pitch.
        val facing = when {
            !vertical && inward > 0 -> 0f
            !vertical -> 180f
            inward > 0 -> 270f
            else -> 90f
        }
        val path = Path()
        path.addArc(RectF(cx - r, cy - r, cx + r, cy + r), facing - half, 2 * half)
        canvas.drawPath(path, paint)
    }

    private fun rect(x0: Float, y0: Float, x1: Float, y1: Float) = RectF(min(x0, x1), min(y0, y1), maxOf(x0, x1), maxOf(y0, y1))

    private data class LookColours(val surround: Int, val grass: Int, val stripe: Int, val line: Int)

    private fun colours(look: PitchLook) = when (look) {
        PitchLook.GRASS -> LookColours(0xFF1E5C2E.toInt(), 0xFF2E7D3A.toInt(), 0xFF338A40.toInt(), 0xEEFFFFFF.toInt())
        PitchLook.DARK -> LookColours(0xFF0B0E14.toInt(), 0xFF141A24.toInt(), 0xFF171E2A.toInt(), 0xCCE4E8F0.toInt())
        PitchLook.CHALK -> LookColours(0xFF14261C.toInt(), 0xFF1C3427.toInt(), 0xFF1C3427.toInt(), 0xDDF4F1E6.toInt())
    }

    /** Saves the pitch where the project can find it again, and names it as a picture of the film. */
    fun save(context: Context, shape: BoardShape, look: PitchLook): MediaRef {
        val folder = File(context.filesDir, "boards").apply { mkdirs() }
        val file = File(folder, "pitch-${shape.name.lowercase()}-${look.name.lowercase()}-v1.png")
        if (!file.exists() || file.length() == 0L) {
            val bitmap = draw(shape, look)
            val temp = File(folder, file.name + ".part")
            temp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            if (!temp.renameTo(file)) {
                temp.copyTo(file, overwrite = true)
                temp.delete()
            }
        }
        return MediaRef(
            uri = Uri.fromFile(file).toString(),
            name = file.name,
            kind = MediaKind.IMAGE,
            durationUs = 0,
            width = shape.width,
            height = shape.height,
        )
    }
}
