package com.montajpro.media.stock

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.LruCache
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** The small pictures of search results, kept in memory only. */
@Singleton
class RemoteImages @Inject constructor(private val http: StockHttp) {

    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** A few at a time, so that a page of results does not open twenty connections at once. */
    private val slots = Semaphore(4)

    /** Null when the picture cannot be fetched or decoded; the tile then keeps its placeholder. */
    suspend fun load(url: String, maxPx: Int): Bitmap? {
        val key = "$maxPx:$url"
        cache.get(key)?.let { return it }
        return slots.withPermit {
            withContext(Dispatchers.IO) {
                try {
                    val data = http.bytes(url, MAX_BYTES)
                    decode(data, maxPx)?.also { cache.put(key, it) }
                } catch (e: IOException) {
                    Log.i("RemoteImages", "No picture from $url: ${e.message}")
                    null
                }
            }
        }
    }

    private fun decode(data: ByteArray, maxPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(data, 0, data.size, options)
    }

    private companion object {
        const val MAX_BYTES = 12 * 1024 * 1024
    }
}
