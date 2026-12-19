package com.montajpro.studio

import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.montajpro.ai.GifMaker
import com.montajpro.core.export.GifLimits
import com.montajpro.core.gif.GifDecoder
import com.montajpro.core.gif.GifEncoder
import com.montajpro.core.model.MediaKind
import com.montajpro.media.MediaProbe
import com.montajpro.media.ProbeResult
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

/** A moving GIF comes in as a video clip, and a video goes out as a moving GIF. */
@RunWith(AndroidJUnit4::class)
class GifMediaTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val testAssets = InstrumentationRegistry.getInstrumentation().context.assets

    @Test
    fun aMovingGifBecomesAVideoClip() = runBlocking {
        val gif = File(context.cacheDir, "moving.gif")
        gif.outputStream().use { out ->
            val encoder = GifEncoder(out, 90, 60)
            repeat(10) { step ->
                val picture = IntArray(90 * 60) { at ->
                    val x = at % 90
                    if (x in step * 8 until step * 8 + 12) 0xFFFF2020.toInt() else 0xFF2040A0.toInt()
                }
                encoder.addFrame(picture, 100)
            }
            encoder.finish()
        }
        val result = MediaProbe(context).probe(Uri.fromFile(gif))
        if (result !is ProbeResult.Ok) fail("The GIF was refused: $result")
        val media = (result as ProbeResult.Ok).media
        assertEquals(MediaKind.VIDEO, media.kind)
        assertTrue("Small GIFs grow so the picture keeps its detail: ${media.width}", media.width >= 128)
        assertEquals(0, media.width % 2)
        val seconds = media.durationUs / 1_000_000.0
        assertTrue("Ten pictures of 0.1 s last about a second, not $seconds", seconds in 0.8..1.3)

        // A second import of the same GIF reuses the clip made the first time.
        val clips = File(context.filesDir, "gifs").listFiles().orEmpty().size
        MediaProbe(context).probe(Uri.fromFile(gif))
        assertEquals(clips, File(context.filesDir, "gifs").listFiles().orEmpty().size)
    }

    @Test
    fun aVideoBecomesAMovingGif() = runBlocking {
        val video = File(context.cacheDir, "walk.mp4")
        testAssets.open("media/montaj_walk.mp4").use { input -> video.outputStream().use { input.copyTo(it) } }
        val gif = File(context.cacheDir, "walk.gif")
        var lastProgress = 0
        val made = GifMaker(context).make(video, gif) { lastProgress = it }
        assertEquals(100, lastProgress)
        assertTrue(maxOf(made.width, made.height) <= GifLimits.LONGEST_SIDE)
        assertTrue("The GIF holds ${made.frames} pictures", made.frames > 5)

        val bytes = gif.readBytes()
        assertTrue(GifDecoder.isGif(bytes))
        val image = GifDecoder.decode(bytes)
        assertEquals(made.frames, image.frames.size)
        val length = MediaMetadataRetriever().run {
            setDataSource(video.absolutePath)
            val ms = extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
            release()
            ms
        }
        val expected = minOf(length, GifLimits.MOST_SECONDS * 1000L)
        assertTrue("The GIF lasts ${image.durationMs} ms for a $expected ms video", kotlin.math.abs(image.durationMs - expected) < 400)
    }
}
