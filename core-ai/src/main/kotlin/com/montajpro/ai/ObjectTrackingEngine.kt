package com.montajpro.ai

import android.content.Context
import android.net.Uri
import com.montajpro.core.model.PinPoint
import com.montajpro.core.tracking.PinJob
import com.montajpro.core.tracking.PinPaths
import com.montajpro.core.tracking.followObject
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Follows a small thing through the video under a text or sticker, so that the text can move with
 * it. Everything stays on the phone.
 */
class ObjectTrackingEngine @Inject constructor(@ApplicationContext private val context: Context) {

    /** The overlay's path, or an empty list when the thing was lost at once. Throws when the video cannot be read. */
    suspend fun follow(job: PinJob, size: Float, onProgress: (Float) -> Unit = {}): List<PinPoint> =
        withContext(Dispatchers.Default) {
            val frames = VideoFrames(context, Uri.parse(job.segment.media.uri))
            val spots = followObject(
                frames,
                PinPaths.sourceUs(job, job.fromFilmUs),
                PinPaths.sourceUs(job, job.toFilmUs),
                PinPaths.lookX(job),
                job.startY,
                size,
                onProgress = onProgress,
            )
            if (spots.size < 2) emptyList() else PinPaths.path(job, spots)
        }
}
