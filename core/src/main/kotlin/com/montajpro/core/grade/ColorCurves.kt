package com.montajpro.core.grade

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** Which part of the picture a curve bends. */
enum class CurveChannel { MASTER, RED, GREEN, BLUE }

/** One point on a curve, both values 0..255. */
data class CurvePoint(val x: Int, val y: Int) {
    init {
        require(x in 0..255 && y in 0..255) { "curve point out of range" }
    }
}

/** Ready-made curve shapes. */
enum class CurvePreset { NONE, CONTRAST, SOFT, FADED, CROSS, WARM, COOL, INVERT, BLEACH, DRAMA }

/**
 * Tone curves for a clip. Each channel is a set of points from black to white; a channel
 * with no points, or only the corners, leaves its colour untouched.
 */
data class ColorCurves(val points: Map<CurveChannel, List<CurvePoint>> = emptyMap()) {

    fun pointsOf(channel: CurveChannel): List<CurvePoint> =
        normalise(points[channel].orEmpty())

    fun with(channel: CurveChannel, newPoints: List<CurvePoint>): ColorCurves {
        val clean = normalise(newPoints)
        return if (isIdentity(clean)) copy(points = points - channel) else copy(points = points + (channel to clean))
    }

    val isNeutral: Boolean get() = CurveChannel.entries.all { isIdentity(pointsOf(it)) }

    /** A 256-entry table for one channel. */
    fun table(channel: CurveChannel): IntArray = buildTable(pointsOf(channel))

    /** Applies all curves to one colour, each value 0..255. */
    fun apply(r: Int, g: Int, b: Int, tables: Tables = tables()): Triple<Int, Int, Int> =
        Triple(tables.red[tables.master[r]], tables.green[tables.master[g]], tables.blue[tables.master[b]])

    fun tables(): Tables = Tables(
        table(CurveChannel.MASTER), table(CurveChannel.RED), table(CurveChannel.GREEN), table(CurveChannel.BLUE),
    )

    class Tables(val master: IntArray, val red: IntArray, val green: IntArray, val blue: IntArray)

    companion object {
        const val MAX_POINTS = 12
        val IDENTITY = listOf(CurvePoint(0, 0), CurvePoint(255, 255))

        fun preset(preset: CurvePreset): ColorCurves {
            fun pts(vararg v: Int) = v.toList().chunked(2).map { CurvePoint(it[0], it[1]) }
            val c = ColorCurves()
            return when (preset) {
                CurvePreset.NONE -> c
                CurvePreset.CONTRAST -> c.with(CurveChannel.MASTER, pts(0, 0, 64, 48, 192, 210, 255, 255))
                CurvePreset.SOFT -> c.with(CurveChannel.MASTER, pts(0, 12, 64, 72, 192, 186, 255, 245))
                CurvePreset.FADED -> c.with(CurveChannel.MASTER, pts(0, 40, 128, 132, 255, 232))
                CurvePreset.CROSS -> c.with(CurveChannel.RED, pts(0, 0, 64, 50, 192, 215, 255, 255))
                    .with(CurveChannel.GREEN, pts(0, 0, 64, 56, 192, 205, 255, 255))
                    .with(CurveChannel.BLUE, pts(0, 30, 128, 128, 255, 220))
                CurvePreset.WARM -> c.with(CurveChannel.RED, pts(0, 0, 128, 142, 255, 255))
                    .with(CurveChannel.BLUE, pts(0, 0, 128, 114, 255, 240))
                CurvePreset.COOL -> c.with(CurveChannel.RED, pts(0, 0, 128, 116, 255, 240))
                    .with(CurveChannel.BLUE, pts(0, 8, 128, 142, 255, 255))
                CurvePreset.INVERT -> c.with(CurveChannel.MASTER, pts(0, 255, 255, 0))
                CurvePreset.BLEACH -> c.with(CurveChannel.MASTER, pts(0, 20, 96, 110, 200, 230, 255, 255))
                CurvePreset.DRAMA -> c.with(CurveChannel.MASTER, pts(0, 0, 48, 24, 128, 128, 208, 232, 255, 255))
            }
        }

        fun isIdentity(points: List<CurvePoint>): Boolean = points.all { it.x == it.y }

        /** Sorted, one point per x, ends at 0 and 255, at most [MAX_POINTS]. */
        fun normalise(raw: List<CurvePoint>): List<CurvePoint> {
            if (raw.isEmpty()) return IDENTITY
            val byX = raw.sortedBy { it.x }.distinctBy { it.x }.toMutableList()
            if (byX.first().x != 0) byX.add(0, CurvePoint(0, 0))
            if (byX.last().x != 255) byX.add(CurvePoint(255, 255))
            return if (byX.size <= MAX_POINTS) byX else byX.take(MAX_POINTS - 1) + byX.last()
        }

        /** Monotone cubic (Fritsch–Carlson) through the points. */
        fun buildTable(points: List<CurvePoint>): IntArray {
            val n = points.size
            val out = IntArray(256)
            if (n < 2) { for (i in 0..255) out[i] = i; return out }
            val xs = DoubleArray(n) { points[it].x.toDouble() }
            val ys = DoubleArray(n) { points[it].y.toDouble() }
            val d = DoubleArray(n - 1) { (ys[it + 1] - ys[it]) / (xs[it + 1] - xs[it]) }
            val m = DoubleArray(n)
            m[0] = d[0]; m[n - 1] = d[n - 2]
            for (i in 1 until n - 1) m[i] = if (d[i - 1] * d[i] <= 0) 0.0 else (d[i - 1] + d[i]) / 2
            for (i in 0 until n - 1) {
                if (d[i] == 0.0) { m[i] = 0.0; m[i + 1] = 0.0; continue }
                val a = m[i] / d[i]; val b = m[i + 1] / d[i]
                val s = a * a + b * b
                if (s > 9) { val t = 3 / kotlin.math.sqrt(s); m[i] = t * a * d[i]; m[i + 1] = t * b * d[i] }
            }
            var seg = 0
            for (x in 0..255) {
                while (seg < n - 2 && x > xs[seg + 1]) seg++
                val h = xs[seg + 1] - xs[seg]
                val t = ((x - xs[seg]) / h).coerceIn(0.0, 1.0)
                val t2 = t * t; val t3 = t2 * t
                val y = (2 * t3 - 3 * t2 + 1) * ys[seg] + (t3 - 2 * t2 + t) * h * m[seg] +
                    (-2 * t3 + 3 * t2) * ys[seg + 1] + (t3 - t2) * h * m[seg + 1]
                out[x] = y.roundToInt().coerceIn(0, 255)
            }
            return out
        }
    }
}

/** A colour lookup table read from a .cube file; values 0..1, red changes fastest. */
class LutTable(val size: Int, val data: FloatArray, val domainMin: FloatArray, val domainMax: FloatArray) {

    /** Samples the table with trilinear blending; inputs 0..1. */
    fun sample(r: Float, g: Float, b: Float, out: FloatArray) {
        fun pos(v: Float, i: Int): Float {
            val span = (domainMax[i] - domainMin[i]).takeIf { abs(it) > 1e-6f } ?: 1f
            return (((v - domainMin[i]) / span).coerceIn(0f, 1f)) * (size - 1)
        }
        val fr = pos(r, 0); val fg = pos(g, 1); val fb = pos(b, 2)
        val r0 = floor(fr).toInt().coerceIn(0, size - 1); val r1 = (r0 + 1).coerceAtMost(size - 1)
        val g0 = floor(fg).toInt().coerceIn(0, size - 1); val g1 = (g0 + 1).coerceAtMost(size - 1)
        val b0 = floor(fb).toInt().coerceIn(0, size - 1); val b1 = (b0 + 1).coerceAtMost(size - 1)
        val dr = fr - r0; val dg = fg - g0; val db = fb - b0
        for (c in 0..2) {
            fun at(ri: Int, gi: Int, bi: Int) = data[((bi * size + gi) * size + ri) * 3 + c]
            val c00 = at(r0, g0, b0) * (1 - dr) + at(r1, g0, b0) * dr
            val c10 = at(r0, g1, b0) * (1 - dr) + at(r1, g1, b0) * dr
            val c01 = at(r0, g0, b1) * (1 - dr) + at(r1, g0, b1) * dr
            val c11 = at(r0, g1, b1) * (1 - dr) + at(r1, g1, b1) * dr
            val c0 = c00 * (1 - dg) + c10 * dg
            val c1 = c01 * (1 - dg) + c11 * dg
            out[c] = (c0 * (1 - db) + c1 * db).coerceIn(0f, 1f)
        }
    }

    companion object {
        const val MAX_SIZE = 65

        /** Reads Adobe/Resolve .cube text. Returns null when the file is not a usable 3D table. */
        fun parseCube(text: String): LutTable? {
            var size = 0
            val min = floatArrayOf(0f, 0f, 0f)
            val max = floatArrayOf(1f, 1f, 1f)
            val values = ArrayList<Float>()
            for (raw in text.lineSequence()) {
                val line = raw.substringBefore('#').trim()
                if (line.isEmpty()) continue
                val parts = line.split(Regex("\\s+"))
                when (parts[0].uppercase()) {
                    "TITLE" -> Unit
                    "LUT_3D_SIZE" -> size = parts.getOrNull(1)?.toIntOrNull() ?: return null
                    "LUT_1D_SIZE" -> return null
                    "DOMAIN_MIN" -> for (i in 0..2) min[i] = parts.getOrNull(i + 1)?.toFloatOrNull() ?: return null
                    "DOMAIN_MAX" -> for (i in 0..2) max[i] = parts.getOrNull(i + 1)?.toFloatOrNull() ?: return null
                    "LUT_3D_INPUT_RANGE" -> {
                        val lo = parts.getOrNull(1)?.toFloatOrNull() ?: return null
                        val hi = parts.getOrNull(2)?.toFloatOrNull() ?: return null
                        for (i in 0..2) { min[i] = lo; max[i] = hi }
                    }
                    else -> {
                        if (parts.size < 3) return null
                        for (i in 0..2) values += parts[i].toFloatOrNull() ?: return null
                    }
                }
            }
            if (size !in 2..MAX_SIZE || values.size != size * size * size * 3) return null
            return LutTable(size, values.toFloatArray(), min, max)
        }
    }
}

/** A LUT the user imported, by its stored file path. */
data class LutRef(val path: String, val name: String, val strengthPercent: Int = 100)

/** Builds the 3D table the renderer uses for curves plus an optional LUT. */
object GradeCube {
    const val SIZE = 33

    /**
     * Returns cube[r][g][b] as ARGB colours, the layout Media3's SingleColorLut expects.
     * The LUT is blended in by [strengthPercent], then the curves are applied.
     */
    fun build(
        curves: ColorCurves,
        lut: LutTable?,
        strengthPercent: Int,
        size: Int = SIZE,
        hsl: HslMix = HslMix(),
    ): Array<Array<IntArray>> {
        val tables = curves.tables()
        val k = strengthPercent.coerceIn(0, 100) / 100f
        val tmp = FloatArray(3)
        return Array(size) { ri ->
            Array(size) { gi ->
                IntArray(size) { bi ->
                    var r = ri / (size - 1f); var g = gi / (size - 1f); var b = bi / (size - 1f)
                    if (lut != null && k > 0f) {
                        lut.sample(r, g, b, tmp)
                        r += (tmp[0] - r) * k; g += (tmp[1] - g) * k; b += (tmp[2] - b) * k
                    }
                    val (cr, cg, cb) = curves.apply(
                        (r * 255).roundToInt().coerceIn(0, 255),
                        (g * 255).roundToInt().coerceIn(0, 255),
                        (b * 255).roundToInt().coerceIn(0, 255),
                        tables,
                    )
                    if (hsl.isNeutral) return@IntArray (0xFF shl 24) or (cr shl 16) or (cg shl 8) or cb
                    tmp[0] = cr / 255f; tmp[1] = cg / 255f; tmp[2] = cb / 255f
                    hsl.apply(tmp)
                    val hr = (tmp[0] * 255).roundToInt(); val hg = (tmp[1] * 255).roundToInt(); val hb = (tmp[2] * 255).roundToInt()
                    (0xFF shl 24) or (hr shl 16) or (hg shl 8) or hb
                }
            }
        }
    }
}
