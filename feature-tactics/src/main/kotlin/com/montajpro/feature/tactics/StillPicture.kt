package com.montajpro.feature.tactics

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.montajpro.ai.UprightPicture
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.Project

/** The picture of the main track at a moment, drawn to fill a canvas as the film shows it. */
internal object StillPicture {

    /** Draws nothing when there is no picture there or it cannot be read. */
    fun draw(context: Context, project: Project, positionUs: Long, canvas: Canvas, width: Int, height: Int) {
        val clip = project.mainTrack.clips.firstOrNull { positionUs >= it.startUs && positionUs < it.endUs } ?: return
        val media = clip.media ?: return
        val uri = Uri.parse(media.uri)
        val picture: Bitmap = when (media.kind) {
            // Turned as the camera noted, as the film shows it.
            MediaKind.IMAGE -> UprightPicture.decode(context, uri, longest = maxOf(width, height) * 2)
            MediaKind.VIDEO -> {
                // Close enough for a still: the clip's own speed, without its speed curve.
                val sourceUs = clip.sourceInUs + (positionUs - clip.startUs) * clip.speedPercent / 100
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    retriever.getFrameAtTime(sourceUs, MediaMetadataRetriever.OPTION_CLOSEST)
                } finally {
                    retriever.release()
                }
            }
            MediaKind.AUDIO -> null
        } ?: return
        val scale = if (clip.fillFrame) {
            maxOf(width.toFloat() / picture.width, height.toFloat() / picture.height)
        } else {
            minOf(width.toFloat() / picture.width, height.toFloat() / picture.height)
        }
        val w = picture.width * scale
        val h = picture.height * scale
        val left = (width - w) / 2
        val top = (height - h) / 2
        canvas.drawBitmap(picture, null, RectF(left, top, left + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG))
        picture.recycle()
    }
}
