package com.montajpro.core.tracking

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Finds every player in a whole frame. A broadcast frame holds players a few dozen pixels tall, too
 * small for the detector once the whole frame is shrunk to its square, so the frame is also read in
 * overlapping tiles about as tall as the frame, and the answers are merged.
 */
object PlayerScan {
    /** Smallest player kept, as a share of the frame's height. */
    const val SMALLEST = 0.03f
    private const val WIDE_SHOT_GRASS = 0.35f
    private const val ON_GRASS = 0.45f

    /** The squares a frame of [width] by [height] is read in: whole frame first, then tiles. */
    fun tiles(width: Int, height: Int, across: Int = tilesAcross(width, height)): List<Region> {
        val out = ArrayList<Region>()
        out.add(Region(0f, 0f, width.toFloat(), height.toFloat()))
        if (across <= 1) return out
        val side = min(height.toFloat(), width.toFloat())
        val rows = max(1, ceil(height / (side * 0.75f)).toInt())
        val tile = max(side * 0.62f, min(width, height) / 2f)
        for (r in 0 until rows + 1) for (c in 0 until across) {
            val left = if (across == 1) 0f else (width - tile) * c / (across - 1)
            val top = if (rows == 0) 0f else (height - tile) * r / rows
            out.add(Region(left.coerceAtLeast(0f), top.coerceAtLeast(0f), min(tile, width.toFloat()), min(tile, height.toFloat())))
        }
        return out
    }

    /** How many tiles across: wide frames need more. */
    fun tilesAcross(width: Int, height: Int): Int = max(2, ceil(width.toFloat() / height * 1.8f).toInt())

    /** Every person in the frame, surest first, with their kit colours read. */
    fun scan(
        detector: PlayerDetector,
        picture: Picture,
        across: Int = tilesAcross(picture.width, picture.height),
        onPitchOnly: Boolean = true,
    ): List<Detection> {
        val all = ArrayList<Detection>()
        for (region in tiles(picture.width, picture.height, across)) {
            for (d in detector.detect(picture, region)) {
                // A box cut by a tile's edge is half a player: keep it only if the tile touches the frame there.
                if (cutByTile(d.box, region, picture)) continue
                all.add(d)
            }
        }
        val smallest = picture.height * SMALLEST
        val wide = onPitchOnly && Pitch.grassShare(picture) > WIDE_SHOT_GRASS
        return Yolox.distinct(all.filter { it.box.height >= smallest }, overlap = 0.45f, inside = 0.7f)
            // In a wide shot, people whose feet are not on grass are the crowd, staff or photographers.
            .filter { !wide || it.box.height > picture.height * 0.4f || Pitch.grassAtFeet(picture, it.box) >= ON_GRASS }
            .map { if (it.look != null) it else it.copy(look = Appearance.of(picture, it.box)) }
    }

    private fun cutByTile(box: TrackBox, region: Region, picture: Picture): Boolean {
        val edge = 2f
        val right = region.left + region.width
        val bottom = region.top + region.height
        return (box.left <= region.left + edge && region.left > edge) ||
            (box.top <= region.top + edge && region.top > edge) ||
            (box.right >= right - edge && right < picture.width - edge) ||
            (box.bottom >= bottom - edge && bottom < picture.height - edge)
    }
}
