package com.montajpro.core.render

import com.montajpro.core.model.Matte
import com.montajpro.core.model.PinPoint
import com.montajpro.core.model.Pins
import kotlin.math.roundToInt

/** Moves a matte's shape along the path of the thing it follows. */
object MaskPaths {
    /** [matte] with its shape moved where [path] says it is [localUs] after the clip begins. */
    fun moved(matte: Matte, path: List<PinPoint>, localUs: Long): Matte {
        if (path.isEmpty()) return matte
        val (dx, dy) = Pins.at(path, localUs)
        // The path is in thousandths of the frame; the matte is in percent.
        val x = (dx / 10f).roundToInt()
        val y = (dy / 10f).roundToInt()
        if (x == 0 && y == 0) return matte
        return matte.copy(
            maskX = matte.maskX + x,
            maskY = matte.maskY + y,
            points = matte.points.mapIndexed { i, v -> v + if (i % 2 == 0) x else y },
        ).clamped()
    }
}
