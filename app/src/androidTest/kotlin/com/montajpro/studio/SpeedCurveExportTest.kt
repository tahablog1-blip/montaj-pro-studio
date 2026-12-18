package com.montajpro.studio

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.montajpro.core.export.ExportSettings
import com.montajpro.core.export.FrameSize
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.ClipSpeed
import com.montajpro.core.model.SpeedCurve
import com.montajpro.core.render.RenderPlan
import com.montajpro.core.render.VideoSegment
import com.montajpro.media.MediaProbe
import com.montajpro.media.ProbeResult
import com.montajpro.rendering.CompositionFactory
import com.montajpro.rendering.ExportEngine
import com.montajpro.studio.support.ExportedVideo
import dagger.hilt.android.EntryPointAccessors
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A clip with a speed curve comes out of the export as long as the timeline says, also when its
 * start is trimmed, so the speed changes fall where the editor shows them.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class SpeedCurveExportTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val testAssets = InstrumentationRegistry.getInstrumentation().context.assets

    @Test
    fun aTrimmedClipWithACurveKeepsItsPlannedLength() = runBlocking<Unit> {
        val source = File(context.cacheDir, "curve-walk.mp4")
        testAssets.open("media/montaj_walk.mp4").use { input -> source.outputStream().use { input.copyTo(it) } }
        val probed = MediaProbe(context).probe(Uri.fromFile(source))
        if (probed !is ProbeResult.Ok) fail("The test video was refused: $probed")
        val media = (probed as ProbeResult.Ok).media
        val inUs = media.durationUs / 4
        val segment = VideoSegment(
            clipId = "curve", media = media, inUs = inUs, outUs = media.durationUs,
            volumePercent = 0, fadeInUs = 0, fadeOutUs = 0, rotationDegrees = 0, mirrored = false,
            speedPercent = ClipSpeed.NORMAL, speedCurve = SpeedCurve.RAMP_DOWN,
        )
        val plan = RenderPlan(
            durationUs = segment.durationUs,
            aspect = AspectRatio.R16_9,
            video = listOf(segment),
            audioLanes = emptyList(),
            texts = emptyList(),
        )
        val access = EntryPointAccessors.fromApplication(context.applicationContext, InspectionEntryPoint::class.java)
        val output = File(context.cacheDir, "curve.mp4").also { it.delete() }
        ExportEngine(context, CompositionFactory(access.textRenderer(), access.graphics()))
            .export(plan, FrameSize(320, 180), ExportSettings(frameRate = 15), output) {}

        val made = ExportedVideo(context, Uri.fromFile(output)).info().durationMs
        val planned = segment.durationUs / 1000
        // Had the speeds been read from the untrimmed start, the slow parts would last longer.
        assertTrue("Planned $planned ms, the film lasts $made ms", abs(made - planned) <= maxOf(200L, planned / 25))
    }
}
