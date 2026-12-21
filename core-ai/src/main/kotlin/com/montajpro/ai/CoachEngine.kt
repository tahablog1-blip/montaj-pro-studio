package com.montajpro.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.montajpro.core.coach.CoachClient
import com.montajpro.core.coach.CoachException
import com.montajpro.core.coach.CoachFrame
import com.montajpro.core.coach.CoachProblem
import com.montajpro.core.coach.CoachProvider
import com.montajpro.core.coach.CoachReading
import com.montajpro.core.coach.CoachScan
import com.montajpro.core.coach.CoachScene
import com.montajpro.core.coach.HttpAnswer
import com.montajpro.core.coach.HttpPost
import com.montajpro.core.tracking.ArrayPicture
import com.montajpro.core.tracking.FollowTarget
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

private const val TAG = "Coach"

/** How far the reading has got, for the panel. */
enum class CoachStep { READING_VIDEO, ASKING }

/**
 * A written reading of part of a clip. A few frames are read and the players on them found on the
 * phone; then those frames and positions, and nothing else, go to the service the user chose,
 * with the user's own key.
 */
class CoachEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tracking: PlayerTrackingEngine,
    private val keys: CoachKeys,
) {
    /** Throws [CoachException] for every failure. */
    suspend fun read(
        target: FollowTarget,
        lengthUs: Long,
        provider: CoachProvider,
        onStep: (CoachStep, Float) -> Unit,
    ): CoachReading = withContext(Dispatchers.Default) {
        val key = keys.get(provider) ?: throw CoachException(CoachProblem.KEY_REJECTED, "no key")
        // A photo has one picture to read, however long it stays on the film.
        val still = target.segment.media.kind == com.montajpro.core.model.MediaKind.IMAGE
        val endUs = if (still) target.fromUs else minOf(target.toUs, target.fromUs + lengthUs)
        val span = max(1L, endUs - target.fromUs)
        val stepUs = max(500_000L, span / PICTURES)
        val frames = ArrayList<CoachFrame>()
        val pictures = ArrayList<ByteArray>()
        onStep(CoachStep.READING_VIDEO, 0f)
        tracking.withDetector { detector ->
            framesOf(context, target.segment.media).read(target.fromUs, endUs, stepUs) { us, picture ->
                if (frames.size >= PICTURES) return@read false
                val small = ArrayPicture.copyOf(picture, widest(picture.width, picture.height))
                frames += CoachScan.frame(detector, small, (us - target.fromUs) / 1e6)
                // Groq reads text only, so its pictures would never be sent.
                if (provider != CoachProvider.GROQ) pictures += jpeg(small)
                onStep(CoachStep.READING_VIDEO, frames.size / PICTURES.toFloat())
                frames.size < PICTURES
            }
        }
        if (frames.isEmpty()) throw CoachException(CoachProblem.NO_VIDEO, "no frames")
        ensureActive()
        val scene = CoachScene(span / 1e6, CoachScan.align(frames))
        onStep(CoachStep.ASKING, 0f)
        Log.i(TAG, "Asking $provider about ${frames.size} pictures, ${pictures.sumOf { it.size } / 1024} KB")
        runInterruptible(Dispatchers.IO) { CoachClient.ask(provider, key, scene, pictures, UrlPost) }
    }

    /** Longest side no more than [LONGEST] pixels, as both services read pictures well at that size. */
    private fun widest(width: Int, height: Int): Int =
        if (width >= height) minOf(width, LONGEST) else minOf(width, LONGEST * width / max(1, height))

    private fun jpeg(picture: ArrayPicture): ByteArray {
        val w = picture.width
        val h = picture.height
        val pixels = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) pixels[y * w + x] = picture.rgb(x, y) or 0xFF000000.toInt()
        val bitmap = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
        return ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
            bitmap.recycle()
            out.toByteArray()
        }
    }

    private object UrlPost : HttpPost {
        override fun post(url: String, headers: Map<String, String>, body: String): HttpAnswer {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 20_000
                // Thinking about eight pictures can take a few minutes.
                connection.readTimeout = 300_000
                connection.doOutput = true
                headers.forEach { (k, v) -> connection.setRequestProperty(k, v) }
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                return HttpAnswer(code, text)
            } finally {
                connection.disconnect()
            }
        }
    }

    private companion object {
        const val PICTURES = 8
        const val LONGEST = 1024
        const val QUALITY = 80
    }
}
