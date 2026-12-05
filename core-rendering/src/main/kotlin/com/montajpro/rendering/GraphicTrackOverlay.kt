@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.montajpro.rendering

import android.graphics.Bitmap
import androidx.media3.common.util.Size
import androidx.media3.effect.BitmapOverlay
import com.montajpro.core.graphics.GraphicEngine
import com.montajpro.core.graphics.MatchIdentity
import com.montajpro.core.graphics.Scene
import com.montajpro.core.render.GraphicCue
import com.montajpro.core.render.TacticCue
import com.montajpro.core.tactics.TacticEngine
import com.montajpro.core.tactics.TacticShot

/**
 * Burns the tactical drawing and the match graphics that are on screen at a composition time into
 * each frame, at the frame's own size, the graphics on top. One frame-sized bitmap is kept and only
 * redrawn when what it shows changes.
 */
internal class GraphicTrackOverlay(
    private val cues: List<GraphicCue>,
    private val match: MatchIdentity,
    private val renderer: GraphicRenderer,
    private val tactics: List<TacticCue> = emptyList(),
) : BitmapOverlay() {

    private var frameWidth = 1
    private var frameHeight = 1
    private val empty: Bitmap by lazy { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888) }
    private var shown: List<Scene> = emptyList()
    private var frame: Bitmap? = null

    override fun configure(videoSize: Size) {
        super.configure(videoSize)
        if (videoSize.width != frameWidth || videoSize.height != frameHeight) {
            frameWidth = videoSize.width
            frameHeight = videoSize.height
            frame = null
        }
    }

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val drawing = TacticEngine.scene(
            tactics
                .filter { presentationTimeUs >= it.startUs && presentationTimeUs < it.endUs }
                .map { TacticShot(it.spec, presentationTimeUs - it.startUs, it.endUs - it.startUs) },
            frameWidth, frameHeight,
        )
        val graphics = cues
            .filter { presentationTimeUs >= it.startUs && presentationTimeUs < it.endUs }
            .map {
                GraphicEngine.scene(
                    it.spec, match, frameWidth, frameHeight,
                    presentationTimeUs - it.startUs, it.endUs - it.startUs,
                )
            }
        val scenes = (listOf(drawing) + graphics).filterNot { it.isEmpty }
        if (scenes.isEmpty()) return empty
        val current = frame
        if (current != null && scenes == shown) return current
        // Redrawing changes the bitmap's generation, which makes Media3 upload it again.
        val bitmap = current ?: Bitmap.createBitmap(frameWidth, frameHeight, Bitmap.Config.ARGB_8888)
        renderer.draw(bitmap, scenes)
        frame = bitmap
        shown = scenes
        return bitmap
    }
}
