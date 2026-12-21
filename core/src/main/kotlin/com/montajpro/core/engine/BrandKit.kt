package com.montajpro.core.engine

import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.TransformValue

/** Clips that carry the channel logo start with this, so a new logo replaces the old one. */
const val BRAND_LOGO_ID = "brand-logo-"

/** Where the channel logo sits. */
enum class BrandCorner(private val x: Int, private val y: Int) {
    TOP_START(-1, -1), TOP_END(1, -1), BOTTOM_START(-1, 1), BOTTOM_END(1, 1);

    /** The overlay transform that puts a logo of [sizePercent] of the frame width in this corner. */
    fun transform(sizePercent: Int, opacityPercent: Int): Map<TransformValue, Int> {
        val size = sizePercent.coerceIn(BRAND_SIZE_RANGE)
        // The centre sits half a logo plus a small margin in from the edge.
        val offset = (100 - size - BRAND_MARGIN_PERCENT * 2) / 2
        return mapOf(
            TransformValue.SCALE to size,
            TransformValue.X to x * offset,
            TransformValue.Y to y * offset,
            TransformValue.OPACITY to opacityPercent.coerceIn(BRAND_OPACITY_RANGE),
        )
    }
}

val BRAND_SIZE_RANGE = 8..35
val BRAND_OPACITY_RANGE = 20..100
private const val BRAND_MARGIN_PERCENT = 3

/** A channel's look, saved once and put on any film. */
data class BrandKit(
    val logo: MediaRef? = null,
    val corner: BrandCorner = BrandCorner.TOP_END,
    val sizePercent: Int = 16,
    val opacityPercent: Int = 90,
    val font: String = "cairo",
    val textArgb: Long = 0xFFFFFFFF,
    val accentArgb: Long = 0xFFFFC107,
    /** Whether captions take the brand font and colours too, not only the logo. */
    val restyleCaptions: Boolean = true,
)
