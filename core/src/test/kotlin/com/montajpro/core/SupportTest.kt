package com.montajpro.core

import com.montajpro.core.audio.Envelope
import com.montajpro.core.audio.PeakAccumulator
import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.codec.ProjectFormatException
import com.montajpro.core.domain.AddMedia
import com.montajpro.core.domain.LengthenPhotos
import com.montajpro.core.domain.SubtitleExchange
import com.montajpro.core.export.ExportMath
import com.montajpro.core.export.FrameSize
import com.montajpro.core.export.Quality
import com.montajpro.core.export.Resolution
import com.montajpro.core.export.VideoCodecChoice
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.Project
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.US_PER_SECOND
import com.montajpro.core.render.RenderPlanner
import com.montajpro.core.subtitle.Srt
import com.montajpro.core.subtitle.SubtitleCue
import com.montajpro.core.time.TimeFormat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private const val S = US_PER_SECOND

class RenderPlanTest {
    private val e = editor()

    @Test fun `plan matches the edited timeline`() {
        var p = threeClips(e)
        p = e.addText(p, "نص عربي", 2 * S).ok()
        p = e.addAudio(p, audio("music", 60), TrackType.MUSIC, 3 * S).ok()
        val plan = RenderPlanner.plan(p)!!
        assertEquals(15 * S, plan.durationUs)
        assertEquals(3, plan.video.size)
        val music = plan.audioLanes.single().segments.single()
        assertEquals(3 * S, music.gapBeforeUs)
        assertEquals("music is cut at the end of the film", 12 * S, music.outUs)
        assertEquals(2 * S, plan.texts.single().startUs)
        assertEquals(5 * S, plan.texts.single().endUs)
    }

    @Test fun `gaps between audio clips are relative to the previous clip`() {
        var p = threeClips(e)
        p = e.addAudio(p, audio("a", 2), TrackType.SFX, S).ok()
        p = e.addAudio(p, audio("b", 2), TrackType.SFX, 6 * S).ok()
        p = e.addAudio(p, audio("late", 2), TrackType.SFX, 40 * S).ok()
        val segments = RenderPlanner.plan(p)!!.audioLanes.single().segments
        assertEquals(listOf(S, 3 * S), segments.map { it.gapBeforeUs })
    }

    @Test fun `muting a track silences it`() {
        var p = threeClips(e)
        p = e.addAudio(p, audio("a", 2), TrackType.MUSIC, 0).ok()
        p = e.setTrackMuted(p, p.tracks.last().id, true).ok()
        p = e.setTrackMuted(p, "main", true).ok()
        val plan = RenderPlanner.plan(p)!!
        assertTrue(plan.audioLanes.isEmpty())
        assertTrue(plan.video.all { it.volumePercent == 0 })
    }

    @Test fun `empty project has no plan`() {
        assertNull(RenderPlanner.plan(Project("p", "empty")))
    }
}

class ProjectCodecTest {
    private val e = editor()

    @Test fun `round trip preserves everything`() {
        var p = threeClips(e).copy(name = "رحلة \"الصيف\"\n2026 \\ 🎬", aspect = AspectRatio.R9_16, createdAtMs = 5)
        p = e.addText(p, "السلام عليكم\nسطر ثانٍ", S, TextStyleSpec(colorArgb = 0xFF8B5CF6, posYPermille = 800)).ok()
        p = e.addAudio(p, audio("m", 9), TrackType.VOICE, 2 * S).ok()
        p = e.setVolume(p, p.mainTrack.clips[0].id, 40).ok()
        p = e.setFades(p, p.mainTrack.clips[1].id, S, S).ok()
        p = e.rotate(p, p.mainTrack.clips[2].id).ok()
        p = e.toggleMirror(p, p.mainTrack.clips[2].id).ok()
        p = e.setTrackLocked(p, p.tracks.last().id, true).ok()
        assertEquals(p, ProjectCodec.decode(ProjectCodec.encode(p)))
    }

    @Test fun `broken documents are rejected, not crashed on`() {
        val good = ProjectCodec.encode(threeClips(e))
        for (bad in listOf(
            "", "{", "[]", "null", "{\"schemaVersion\":1}", good.dropLast(5), good + "x",
            good.replace("\"schemaVersion\":${ProjectCodec.SCHEMA_VERSION}", "\"schemaVersion\":99"),
            good.replace("\"id\":\"main\"", "\"id\":\"other\""),
            "[".repeat(5000),
        )) {
            assertThrows(bad.take(40), ProjectFormatException::class.java) { ProjectCodec.decode(bad) }
        }
    }
}

class SrtTest {
    @Test fun `reads arabic subtitles with BOM and CRLF`() {
        val source = "﻿1\r\n00:00:01,500 --> 00:00:03,000\r\n<i>أهلاً</i>\r\nبكم\r\n\r\n" +
            "2\r\n00:00:04.000 --> 00:00:05.25\r\nHello\r\n"
        val cues = Srt.parse(source)
        assertEquals(SubtitleCue(1_500_000, 3_000_000, "أهلاً\nبكم"), cues[0])
        assertEquals(SubtitleCue(4_000_000, 5_250_000, "Hello"), cues[1])
    }

    @Test fun `writes what it can read back`() {
        val cues = listOf(SubtitleCue(0, S, "واحد"), SubtitleCue(3_661_001_000, 3_662_000_000, "two\n\nlines"))
        val text = Srt.write(cues)
        assertTrue(text.contains("01:01:01,001 --> 01:01:02,000"))
        assertEquals(listOf(cues[0], cues[1].copy(text = "two\nlines")), Srt.parse(text))
    }

    @Test fun `ignores junk`() {
        assertTrue(Srt.parse("not a subtitle\n\n00:00:05,000 --> 00:00:01,000\nbackwards").isEmpty())
    }

    @Test fun `import and export through the project`() {
        val e = editor()
        val exchange = SubtitleExchange(e)
        val (p, count) = exchange.import(threeClips(e), "1\n00:00:01,000 --> 00:00:02,000\nمرحبا\n")
        assertEquals(1, count)
        assertTrue(exchange.export(p).contains("00:00:01,000 --> 00:00:02,000\nمرحبا"))
    }
}

class MathTest {
    @Test fun `frame sizes are even and follow the aspect`() {
        val e = editor()
        val portrait = threeClips(e)
        assertEquals(FrameSize(1080, 1920), ExportMath.frameSize(portrait, Resolution.P1080))
        assertEquals(FrameSize(1280, 720), ExportMath.frameSize(portrait.copy(aspect = AspectRatio.R16_9), Resolution.P720))
        assertEquals(FrameSize(854, 480), ExportMath.frameSize(portrait.copy(aspect = AspectRatio.R16_9), Resolution.P480))
        assertEquals(FrameSize(2520, 1080), ExportMath.frameSize(portrait.copy(aspect = AspectRatio.R21_9), Resolution.P1080))
        val rotated = e.rotate(portrait, portrait.mainTrack.clips[0].id).ok()
        assertEquals(FrameSize(1920, 1080), ExportMath.frameSize(rotated, Resolution.P1080))
    }

    @Test fun `size estimate grows with duration and quality`() {
        val size = FrameSize(1080, 1920)
        val low = ExportMath.videoBitrate(size, 30, VideoCodecChoice.H264, Quality.LOW)
        val high = ExportMath.videoBitrate(size, 30, VideoCodecChoice.H264, Quality.HIGH)
        val hevc = ExportMath.videoBitrate(size, 30, VideoCodecChoice.H265, Quality.HIGH)
        assertTrue(low < high && hevc < high)
        // 8 Mbit/s video + 192 kbit/s audio for 10 s is about 10.4 MB including container.
        assertEquals(10_444_800L, ExportMath.estimateBytes(10 * S, 8_000_000, 192_000))
    }

    @Test fun `time labels and frame stepping`() {
        assertEquals("1:05", TimeFormat.short(65 * S))
        assertEquals("1:00:00", TimeFormat.short(3600 * S))
        assertEquals("01:05.4", TimeFormat.precise(65_450_000))
        assertEquals(33_333L, TimeFormat.stepFrame(0, 30, true))
        var position = 0L
        repeat(900) { position = TimeFormat.stepFrame(position, 30, true) }
        assertEquals("no drift after 900 frames", 30 * S, position)
        assertEquals(0L, TimeFormat.stepFrame(0, 30, false))
    }

    @Test fun `volume envelope`() {
        assertEquals(0f, Envelope.gainAt(0, 10 * S, 100, S, S), 1e-6f)
        assertEquals(0.5f, Envelope.gainAt(S / 2, 10 * S, 100, S, S), 1e-6f)
        assertEquals(2f, Envelope.gainAt(5 * S, 10 * S, 200, S, S), 1e-6f)
        assertEquals(0.25f, Envelope.gainAt(10 * S - S / 4, 10 * S, 100, S, S), 1e-6f)
    }

    @Test fun `waveform peaks`() {
        val peaks = PeakAccumulator(2)
        for (v in listOf(0, 16384, -32768, 1, 8192)) peaks.add(v.toShort())
        assertArrayEquals(byteArrayOf(50, 100, 25), peaks.finish())
    }

    @Test fun `adding media sorts pictures and sounds`() {
        val e = editor()
        val p = AddMedia(e)(Project("p", "n"), listOf(video("a", 3), audio("s", 9), image("i")), 0)
        assertEquals(2, p.mainTrack.clips.size)
        assertEquals(1, p.tracks.single { it.type == TrackType.MUSIC }.clips.size)
    }

    @Test fun `photos for an analysis stay ten seconds and videos keep their length`() {
        val e = editor()
        val added = AddMedia(e)(Project("p", "n"), listOf(image("i"), video("a", 3), image("j")), 0)
        val p = LengthenPhotos(e)(added, 10 * US_PER_SECOND)
        assertEquals(listOf(10 * US_PER_SECOND, 3 * US_PER_SECOND, 10 * US_PER_SECOND), p.mainTrack.clips.map { it.durationUs })
        assertEquals(23 * US_PER_SECOND, p.durationUs)
    }
}
