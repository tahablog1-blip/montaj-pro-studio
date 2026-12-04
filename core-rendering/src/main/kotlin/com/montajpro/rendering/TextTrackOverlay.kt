@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.montajpro.rendering

import android.graphics.Bitmap
import androidx.media3.common.util.Size
import androidx.media3.effect.BitmapOverlay
import com.montajpro.core.render.TextCue

/**
 * Burns the captions that are active at a composition time into each frame. The bitmap is only
 * redrawn when the set of visible captions changes.
 */
internal class TextTrackOverlay(
    private val cues: List<TextCue>,
    private val renderer: TextRenderer,
) : BitmapOverlay() {

    private var frameWidth = 1
    private var frameHeight = 1
    private val empty: Bitmap by lazy { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888) }
    private var shownIds: List<String> = emptyList()
    private var shown: Bitmap? = null

    override fun configure(videoSize: Size) {
        super.configure(videoSize)
        if (videoSize.width != frameWidth || videoSize.height != frameHeight) {
            frameWidth = videoSize.width
            frameHeight = videoSize.height
            shown = null
        }
    }

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val active = cues.filter { presentationTimeUs >= it.startUs && presentationTimeUs < it.endUs }
        if (active.isEmpty()) return empty
        val ids = active.map { it.clipId }
        val current = shown
        if (current != null && ids == shownIds) return current
        return renderer.render(active, frameWidth, frameHeight).also {
            shown = it
            shownIds = ids
        }
    }
}
