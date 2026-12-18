package com.montajpro.rendering

import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.SingleColorLut
import com.montajpro.core.grade.GradeCube
import com.montajpro.core.grade.LutTable
import com.montajpro.core.model.ColorSpec
import java.io.File

/** Turns a clip's curves and imported LUT into one colour table, kept while it is unchanged. */
@UnstableApi
internal object GradeLuts {
    private const val KEEP = 8
    private val cache = object : LinkedHashMap<String, SingleColorLut>(KEEP, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SingleColorLut>?) = size > KEEP
    }
    private val tables = HashMap<String, LutTable?>()

    fun effectFor(color: ColorSpec): SingleColorLut? {
        if (!color.hasGrade) return null
        val lutRef = color.lut?.takeIf { it.strengthPercent > 0 }
        val lut = lutRef?.let { loadTable(it.path) }
        if (lutRef != null && lut == null && color.curves.isNeutral && color.hsl.isNeutral) return null
        val key = "${color.curves.points}|${lutRef?.path}|${lutRef?.strengthPercent}|${lut != null}|${color.hsl.shifts}"
        synchronized(cache) {
            cache[key]?.let { return it }
            val cube = GradeCube.build(color.curves, lut, lutRef?.strengthPercent ?: 0, hsl = color.hsl)
            return SingleColorLut.createFromCube(cube).also { cache[key] = it }
        }
    }

    private fun loadTable(path: String): LutTable? = synchronized(tables) {
        tables.getOrPut(path) {
            runCatching { File(path).takeIf { it.isFile && it.length() < 8_000_000 }?.readText() }
                .getOrNull()?.let(LutTable::parseCube)
        }
    }
}
