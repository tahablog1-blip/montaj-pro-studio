package com.montajpro.core.tracking

import kotlin.math.max
import kotlin.math.min

/**
 * Lets several followers looking at the same frame share the detector's work. Players near each
 * other look at much the same part of the picture, so one look at a slightly larger part answers
 * all of them. [newFrame] must be called before each frame's first look.
 */
class FrameShare(private val inner: PlayerDetector) : PlayerDetector {
    private val people = ArrayList<Pair<Region, List<Detection>>>()
    private val balls = ArrayList<Pair<Region, List<Detection>>>()

    /** Looks at the detector made, for measuring. */
    var looks = 0
        private set

    fun newFrame() {
        people.clear()
        balls.clear()
    }

    override fun detect(picture: Picture, region: Region): List<Detection> = shared(people, picture, region) { r ->
        inner.detect(picture, r)
    }

    override fun balls(picture: Picture, region: Region): List<Detection> = shared(balls, picture, region) { r ->
        inner.balls(picture, r)
    }

    private inline fun shared(
        kept: MutableList<Pair<Region, List<Detection>>>,
        picture: Picture,
        region: Region,
        look: (Region) -> List<Detection>,
    ): List<Detection> {
        kept.firstOrNull { (wide, _) -> covers(wide, region) }?.let { (_, found) -> return within(found, region) }
        val wide = grown(region, picture)
        val found = look(wide)
        looks++
        kept += wide to found
        return within(found, region)
    }

    companion object {
        /** How much larger than asked each look is, so that neighbours fall inside it. */
        const val GROW = 2.0f

        /** A look serves a smaller ask only while the ask is not seen much smaller than its own look. */
        const val MOST_LARGER = 2.1f

        fun covers(wide: Region, ask: Region): Boolean =
            wide.left <= ask.left + 0.5f && wide.top <= ask.top + 0.5f &&
                wide.left + wide.width >= ask.left + ask.width - 0.5f &&
                wide.top + wide.height >= ask.top + ask.height - 0.5f &&
                max(wide.width, wide.height) <= max(ask.width, ask.height) * MOST_LARGER

        fun grown(region: Region, picture: Picture): Region {
            val side = max(region.width, region.height) * GROW
            val w = min(side, picture.width.toFloat())
            val h = min(side, picture.height.toFloat())
            val cx = region.left + region.width / 2
            val cy = region.top + region.height / 2
            val left = (cx - w / 2).coerceIn(0f, picture.width - w)
            val top = (cy - h / 2).coerceIn(0f, picture.height - h)
            return Region(left, top, w, h)
        }

        /** What was found with its middle inside [region], as a look at [region] alone would find it. */
        fun within(found: List<Detection>, region: Region): List<Detection> = found.filter {
            it.box.cx >= region.left && it.box.cx <= region.left + region.width &&
                it.box.cy >= region.top && it.box.cy <= region.top + region.height
        }
    }
}
