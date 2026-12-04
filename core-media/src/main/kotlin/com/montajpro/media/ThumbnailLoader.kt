package com.montajpro.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Log
import android.util.LruCache
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Small, memory-bounded thumbnails for videos and images. */
@Singleton
class ThumbnailLoader @Inject constructor(@ApplicationContext private val context: Context) {

    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 1024 / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }
    private val gate = Semaphore(2)

    fun cached(uri: String, isImage: Boolean, atUs: Long, sizePx: Int): Bitmap? =
        cache.get(key(uri, isImage, atUs, sizePx))

    /** Returns null when the file cannot be read; callers draw a placeholder. */
    suspend fun load(uri: String, isImage: Boolean, atUs: Long, sizePx: Int): Bitmap? {
        val key = key(uri, isImage, atUs, sizePx)
        cache.get(key)?.let { return it }
        return gate.withPermit {
            cache.get(key) ?: withContext(Dispatchers.IO) {
                try {
                    val parsed = Uri.parse(uri)
                    if (isImage) decodeImage(parsed, sizePx) else decodeFrame(parsed, atUs, sizePx)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("Thumbnails", "No thumbnail for $uri", e)
                    null
                }
            }?.also { cache.put(key, it) }
        }
    }

    private fun key(uri: String, isImage: Boolean, atUs: Long, sizePx: Int) =
        "$uri|${if (isImage) 0 else atUs}|$sizePx"

    private fun decodeFrame(uri: Uri, atUs: Long, sizePx: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(atUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, sizePx, sizePx)
            } else {
                retriever.getFrameAtTime(atUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { shrink(it, sizePx) }
            }
        } finally {
            retriever.release()
        }
    }

    private fun shrink(source: Bitmap, sizePx: Int): Bitmap {
        val longest = maxOf(source.width, source.height)
        if (longest <= sizePx) return source
        return Bitmap.createScaledBitmap(
            source,
            maxOf(1, source.width * sizePx / longest),
            maxOf(1, source.height * sizePx / longest),
            true,
        )
    }

    private fun decodeImage(uri: Uri, sizePx: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > sizePx) {
                    decoder.setTargetSize(
                        maxOf(1, info.size.width * sizePx / longest),
                        maxOf(1, info.size.height * sizePx / longest),
                    )
                }
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val options = BitmapFactory.Options().apply {
            inSampleSize = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (inSampleSize * 2) >= sizePx) inSampleSize *= 2
        }
        val decoded = context.contentResolver.openInputStream(uri)
            ?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        val degrees = context.contentResolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        if (degrees == 0f) return decoded
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    }
}
