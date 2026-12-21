package com.montajpro.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Log
import com.montajpro.core.graphics.LogoColors
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Keeps the app's own copy of a crest or a player's photo, so that a project keeps working when the
 * original is moved, and nothing has to ask for permission again.
 */
@Singleton
class PictureStore @Inject constructor(@ApplicationContext private val context: Context) {

    /** Returns the path of the copy, or null when the picture cannot be read. */
    suspend fun import(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val bitmap = decode(uri) ?: return@withContext null
            val folder = File(context.filesDir, FOLDER)
            if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Cannot create ${folder.path}")
            val target = File(folder, "${UUID.randomUUID()}.png")
            // PNG keeps the transparency around a crest.
            target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            target.absolutePath
        } catch (e: IOException) {
            Log.w(TAG, "Could not copy the picture", e)
            null
        } catch (e: SecurityException) {
            Log.w(TAG, "Not allowed to read the picture", e)
            null
        }
    }

    /** The two colours of a crest, or null when it has none to offer. */
    suspend fun colors(path: String): Pair<Long, Long>? = withContext(Dispatchers.IO) {
        val full = BitmapFactory.decodeFile(path) ?: return@withContext null
        val small = Bitmap.createScaledBitmap(full, SAMPLE, SAMPLE, true)
        val pixels = IntArray(SAMPLE * SAMPLE)
        small.getPixels(pixels, 0, SAMPLE, 0, 0, SAMPLE, SAMPLE)
        LogoColors.pick(pixels)
    }

    private fun decode(uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // Turns a photo the way its camera says it was held.
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > MAX_SIDE) {
                    val scale = MAX_SIDE.toFloat() / longest
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1),
                    )
                }
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = open(uri).use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        val degrees = open(uri).use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }
        if (degrees == 0f) return decoded
        val turn = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, turn, true)
    }

    private fun open(uri: Uri) = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open $uri")

    private companion object {
        const val TAG = "Pictures"
        const val FOLDER = "graphics"
        const val MAX_SIDE = 1280
        const val SAMPLE = 64
    }
}
