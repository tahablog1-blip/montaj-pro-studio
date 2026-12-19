package com.montajpro.media

import android.content.Context
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.MimeTypeMap
import com.montajpro.core.gif.GifDecoder
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ProbeError { UNREADABLE, UNKNOWN_TYPE, NO_DECODER, HDR_NOT_SUPPORTED }

sealed interface ProbeResult {
    data class Ok(val media: MediaRef) : ProbeResult
    data class Unsupported(val name: String, val error: ProbeError) : ProbeResult
}

/** Reads the real properties of a file and checks that this device can decode it. */
@Singleton
class MediaProbe @Inject constructor(@ApplicationContext private val context: Context) {

    suspend fun probe(uri: Uri): ProbeResult = withContext(Dispatchers.IO) {
        val name = displayName(uri)
        try {
            val mime = mimeOf(uri, name)
            when {
                mime == null -> ProbeResult.Unsupported(name, ProbeError.UNKNOWN_TYPE)
                mime == MIME_GIF -> probeGif(uri, name)
                mime.startsWith("image/") ->
                    if (isSupportedImage(mime)) probeImage(uri, name)
                    else ProbeResult.Unsupported(name, ProbeError.UNKNOWN_TYPE)
                mime.startsWith("video/") || mime.startsWith("audio/") || mime == "application/ogg" ->
                    probeStreams(uri, name)
                else -> ProbeResult.Unsupported(name, ProbeError.UNKNOWN_TYPE)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not read $uri", e)
            ProbeResult.Unsupported(name, ProbeError.UNREADABLE)
        }
    }

    /** True when the stored uri can still be opened (the file may have been deleted or revoked). */
    suspend fun isAvailable(uri: String): Boolean = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openAssetFileDescriptor(Uri.parse(uri), "r")?.use { true } ?: false
        } catch (e: Exception) {
            Log.i(TAG, "Media is no longer available: $uri", e)
            false
        }
    }

    fun displayName(uri: Uri): String {
        if (uri.scheme == "content") {
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            }.getOrNull()?.let { return it }
        }
        return uri.lastPathSegment ?: uri.toString()
    }

    private fun mimeOf(uri: Uri, name: String): String? {
        val declared = context.contentResolver.getType(uri)
        if (declared != null && declared != "application/octet-stream") return declared
        val extension = name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
    }

    /**
     * A moving GIF becomes a silent video clip, made once and kept in the app's own files. A GIF with
     * one picture is a still image.
     */
    private fun probeGif(uri: Uri, name: String): ProbeResult {
        val bytes = context.contentResolver.openInputStream(uri)?.use { readAtMost(it, MOST_GIF_BYTES) }
            ?: return ProbeResult.Unsupported(name, ProbeError.UNREADABLE)
        if (!GifDecoder.isGif(bytes)) return ProbeResult.Unsupported(name, ProbeError.UNREADABLE)
        if (GifDecoder.frameCount(bytes) <= 1) return probeImage(uri, name)
        val folder = File(context.filesDir, "gifs").apply { mkdirs() }
        val video = File(folder, "${sha1(bytes)}.mp4")
        if (!video.exists()) GifVideo.convert(bytes, video)
        return when (val result = probeStreams(Uri.fromFile(video), name)) {
            is ProbeResult.Ok -> result
            is ProbeResult.Unsupported -> {
                video.delete()
                result
            }
        }
    }

    private fun readAtMost(input: InputStream, limit: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
            if (out.size() > limit) return null
        }
        return out.toByteArray()
    }

    private fun sha1(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun probeImage(uri: Uri, name: String): ProbeResult {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return ProbeResult.Unsupported(name, ProbeError.UNREADABLE)
        }
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        val sideways = orientation in setOf(
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_ROTATE_270,
            ExifInterface.ORIENTATION_TRANSPOSE,
            ExifInterface.ORIENTATION_TRANSVERSE,
        )
        return ProbeResult.Ok(
            MediaRef(
                uri = uri.toString(),
                name = name,
                kind = MediaKind.IMAGE,
                durationUs = 0,
                width = if (sideways) bounds.outHeight else bounds.outWidth,
                height = if (sideways) bounds.outWidth else bounds.outHeight,
            ),
        )
    }

    private fun probeStreams(uri: Uri, name: String): ProbeResult {
        val extractor = MediaExtractor()
        val retriever = MediaMetadataRetriever()
        try {
            extractor.setDataSource(context, uri, null)
            retriever.setDataSource(context, uri)
            var video: MediaFormat? = null
            var audio: MediaFormat? = null
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") && video == null) video = format
                if (mime.startsWith("audio/") && audio == null) audio = format
            }
            if (video == null && audio == null) return ProbeResult.Unsupported(name, ProbeError.UNKNOWN_TYPE)

            // HDR is tone mapped to SDR with OpenGL, which Media3 offers from Android 10.
            if (video != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && isHdr(video)) {
                return ProbeResult.Unsupported(name, ProbeError.HDR_NOT_SUPPORTED)
            }

            val audioPlayable = audio != null && canDecode(audio)
            if (video != null && !canDecode(video)) return ProbeResult.Unsupported(name, ProbeError.NO_DECODER)
            if (video == null && !audioPlayable) return ProbeResult.Unsupported(name, ProbeError.NO_DECODER)

            val main = video ?: audio!!
            val durationUs = if (main.containsKey(MediaFormat.KEY_DURATION)) {
                main.getLong(MediaFormat.KEY_DURATION)
            } else {
                (retriever.metadataLong(MediaMetadataRetriever.METADATA_KEY_DURATION) ?: 0L) * 1000
            }
            if (durationUs <= 0) return ProbeResult.Unsupported(name, ProbeError.UNREADABLE)

            var width = 0
            var height = 0
            if (video != null) {
                width = video.getInteger(MediaFormat.KEY_WIDTH)
                height = video.getInteger(MediaFormat.KEY_HEIGHT)
                val rotation = retriever.metadataLong(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) ?: 0L
                if (rotation % 180L != 0L) width = height.also { height = width }
            }
            return ProbeResult.Ok(
                MediaRef(
                    uri = uri.toString(),
                    name = name,
                    kind = if (video != null) MediaKind.VIDEO else MediaKind.AUDIO,
                    durationUs = durationUs,
                    width = width,
                    height = height,
                    hasAudio = audioPlayable,
                ),
            )
        } finally {
            extractor.release()
            retriever.release()
        }
    }

    /** The same list as Media3's image loader: anything else (GIF, for one) fails to render. */
    private fun isSupportedImage(mime: String): Boolean = when (mime) {
        "image/jpeg", "image/png", "image/webp", "image/bmp", "image/heif", "image/heic" -> true
        "image/avif" -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        else -> false
    }

    private fun isHdr(video: MediaFormat): Boolean {
        if (!video.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) return false
        val transfer = video.getInteger(MediaFormat.KEY_COLOR_TRANSFER)
        return transfer == MediaFormat.COLOR_TRANSFER_ST2084 || transfer == MediaFormat.COLOR_TRANSFER_HLG
    }

    private fun canDecode(format: MediaFormat): Boolean {
        val mime = format.getString(MediaFormat.KEY_MIME) ?: return false
        if (mime == MediaFormat.MIMETYPE_AUDIO_RAW) return true
        // Only mime and size: profile/level keys make findDecoderForFormat reject playable files.
        val query = if (mime.startsWith("video/")) {
            MediaFormat.createVideoFormat(
                mime,
                format.getInteger(MediaFormat.KEY_WIDTH),
                format.getInteger(MediaFormat.KEY_HEIGHT),
            )
        } else {
            MediaFormat.createAudioFormat(
                mime,
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT),
            )
        }
        return MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(query) != null
    }

    private fun MediaMetadataRetriever.metadataLong(key: Int): Long? = extractMetadata(key)?.toLongOrNull()

    private companion object {
        const val TAG = "MediaProbe"
        const val MIME_GIF = "image/gif"
        const val MOST_GIF_BYTES = 40 * 1024 * 1024
    }
}
