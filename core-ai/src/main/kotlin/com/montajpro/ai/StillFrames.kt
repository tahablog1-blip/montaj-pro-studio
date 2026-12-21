package com.montajpro.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.montajpro.core.tracking.ArrayPicture
import com.montajpro.core.tracking.FrameSource
import com.montajpro.core.tracking.Picture
import java.io.IOException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** How far apart the moments read from a photo are. */
private const val STILL_STEP_US = 500_000L

/** A photo read the way it is shown, turned as its camera noted, no longer than [longest] pixels. */
object UprightPicture {
    const val LONGEST = 1920

    fun decode(context: Context, uri: Uri, longest: Int = LONGEST): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= longest) sample *= 2
        val raw = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        val turn = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> turn.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> turn.postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> turn.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { turn.postRotate(90f); turn.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> turn.postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { turn.postRotate(-90f); turn.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> turn.postRotate(-90f)
        }
        if (turn.isIdentity) return raw
        val upright = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, turn, true)
        if (upright !== raw) raw.recycle()
        return upright
    }
}

/**
 * A photo given as frames, so that players can be found and followed on it as on a video: every
 * moment asked for shows the same picture.
 */
internal class StillFrames(private val context: Context, private val uri: Uri) : FrameSource {

    override suspend fun read(fromUs: Long, toUs: Long, stepUs: Long, onFrame: (Long, Picture) -> Boolean) {
        val picture = withContext(Dispatchers.IO) {
            val bitmap = UprightPicture.decode(context, uri) ?: throw IOException("Unreadable picture $uri")
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            ArrayPicture(bitmap.width, bitmap.height, pixels).also { bitmap.recycle() }
        }
        // Nothing moves on a photo, so a few looks are enough however often a video would be read.
        val step = maxOf(stepUs, STILL_STEP_US)
        val forward = toUs >= fromUs
        var timeUs = fromUs
        while (true) {
            coroutineContext.ensureActive()
            if (!onFrame(timeUs, picture)) return
            if (timeUs == toUs) return
            timeUs = if (forward) minOf(toUs, timeUs + step) else maxOf(toUs, timeUs - step)
        }
    }
}

/** The frames under a clip: a video's own, or a photo's one picture at every moment. */
internal fun framesOf(context: Context, media: com.montajpro.core.model.MediaRef): FrameSource =
    if (media.kind == com.montajpro.core.model.MediaKind.IMAGE) {
        StillFrames(context, Uri.parse(media.uri))
    } else {
        VideoFrames(context, Uri.parse(media.uri))
    }
