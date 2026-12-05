@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.montajpro.rendering

import android.graphics.Bitmap
import androidx.media3.common.util.Size
import androidx.media3.effect.BitmapOverlay
import com.montajpro.core.graphics.Scene
import com.montajpro.core.render.TacticCue
import com.montajpro.core.tactics.TacticEngine
import com.montajpro.core.tactics.TacticShot

/**
 * Burns the tactical drawing that is on screen at a composition time into each frame, at the
 * frame's own size, so that see-through zones and glows come out as the studio showed them.
 *
 * Android's canvas draws into bitmaps whose colours are already scaled by their alpha, while
 * Media3's overlay shader scales them by alpha itself. Handed such a bitmap, it would make
 * everything see-through come out darker, so what it is handed here keeps colour and alpha apart.
 */
internal class TacticTrackOverlay(
    private val cues: List<TacticCue>,
    private val renderer: GraphicRenderer,
) : BitmapOverlay() {

    private var frameWidth = 1
    private var frameHeight = 1
    private val empty: Bitmap by lazy { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888) }
    private var shown: Scene? = null
    private var buffers: Buffers? = null

    /** What the canvas draws into, what Media3 is handed, and the pixels between them. */
    private class Buffers(width: Int, height: Int) {
        val drawn: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val upload: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            .apply { isPremultiplied = false }
        val pixels = IntArray(width * height)
    }

    override fun configure(videoSize: Size) {
        super.configure(videoSize)
        if (videoSize.width != frameWidth || videoSize.height != frameHeight) {
            frameWidth = videoSize.width
            frameHeight = videoSize.height
            buffers = null
        }
    }

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val scene = TacticEngine.scene(
            cues
                .filter { presentationTimeUs >= it.startUs && presentationTimeUs < it.endUs }
                .map { TacticShot(it.spec, presentationTimeUs - it.startUs, it.endUs - it.startUs) },
            frameWidth, frameHeight,
        )
        if (scene.isEmpty) return empty
        val ready = buffers
        if (ready != null && scene == shown) return ready.upload
        val next = ready ?: Buffers(frameWidth, frameHeight).also { buffers = it }
        renderer.draw(next.drawn, listOf(scene))
        // Reading pixels gives colours not scaled by alpha, which the other bitmap keeps as they
        // are. Writing them changes its generation, which makes Media3 upload it again.
        next.drawn.getPixels(next.pixels, 0, frameWidth, 0, 0, frameWidth, frameHeight)
        next.upload.setPixels(next.pixels, 0, frameWidth, 0, 0, frameWidth, frameHeight)
        shown = scene
        return next.upload
    }
}
