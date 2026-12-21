package com.montajpro.core

import com.montajpro.core.audio.AudioFxDsp
import com.montajpro.core.audio.SoundAnalysis
import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.engine.CROSSFADE_CUT_US
import com.montajpro.core.engine.EditResult
import com.montajpro.core.model.AudioFx
import com.montajpro.core.model.EqPreset
import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.VoiceFx
import com.montajpro.core.model.VisualizerStyle
import com.montajpro.core.render.RenderPlanner
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioFxTest {
    private val S = 1_000_000L
    private val editor = editor()

    @Test
    fun `ducking ramps in and out and stays full away from speech`() {
        val fx = AudioFx(ducks = listOf(2 * S, 4 * S), duckPercent = 80)
        assertEquals(1f, AudioFxDsp.duckGainAt(fx, 0), 0.001f)
        assertEquals(0.2f, AudioFxDsp.duckGainAt(fx, 3 * S), 0.001f)
        val mid = AudioFxDsp.duckGainAt(fx, 2 * S - 75_000)
        assertTrue(mid > 0.2f && mid < 1f)
        assertEquals(1f, AudioFxDsp.duckGainAt(fx, 5 * S), 0.001f)
    }

    @Test
    fun `every preset and voice effect keeps the sound finite and in range`() {
        for (eq in EqPreset.entries) for (voice in VoiceFx.entries) {
            val dsp = AudioFxDsp(AudioFx(eq = eq, voice = voice, pan = 40, denoise = 50), 44100, 2)
            val frame = FloatArray(2)
            for (i in 0 until 4410) {
                val v = (sin(2 * PI * 440 * i / 44100) * 0.8).toFloat()
                frame[0] = v; frame[1] = v * 0.5f
                dsp.processFrame(frame, i * S / 44100)
                assertTrue("$eq $voice", frame.all { it.isFinite() && abs(it) <= 1f })
            }
        }
    }

    @Test
    fun `no vocals cancels what sits in the middle`() {
        val dsp = AudioFxDsp(AudioFx(voice = VoiceFx.NO_VOCALS), 44100, 2)
        val frame = FloatArray(2)
        frame[0] = 0.6f; frame[1] = 0.6f
        dsp.processFrame(frame, 0)
        assertEquals(0f, frame[0], 1e-6f)
    }

    @Test
    fun `pan full left silences the right side`() {
        val dsp = AudioFxDsp(AudioFx(pan = -100), 44100, 2)
        val frame = floatArrayOf(0.5f, 0.5f)
        dsp.processFrame(frame, 0)
        assertEquals(0.5f, frame[0], 0.001f)
        assertEquals(0f, frame[1], 0.001f)
    }

    @Test
    fun `silences are found with padding and the rest is kept`() {
        // 1 s loud, 2 s quiet, 1 s loud.
        val peaks = ByteArray(100) { i -> if (i < 25 || i >= 75) 60 else 1 }
        val quiet = SoundAnalysis.silences(peaks, 0, 4 * S)
        assertEquals(1, quiet.size)
        assertEquals(S + 120_000, quiet[0].first)
        assertEquals(3 * S - 120_000, quiet[0].second)
        val keep = SoundAnalysis.keep(0, 4 * S, quiet)
        assertEquals(listOf(0L to S + 120_000, 3 * S - 120_000 to 4 * S), keep)
    }

    @Test
    fun `removing silence turns one clip into two that follow each other`() {
        val p = editor.appendToMain(Project("p", "t"), listOf(video("talk", 4))).ok()
        val id = p.mainTrack.clips.single().id
        val cut = editor.cutOutRanges(p, id, listOf(S to 3 * S)) as EditResult.Success
        val clips = cut.project.mainTrack.clips
        assertEquals(2, clips.size)
        assertEquals(2 * S, cut.project.durationUs)
        assertContiguous(cut.project)
    }

    @Test
    fun `smoothing the cuts fades the sound on both sides of each one and leaves the ends alone`() {
        var p = editor.appendToMain(Project("p", "t"), listOf(video("a", 3), video("b", 3), video("c", 3))).ok()
        p = editor.addAudio(p, audio("song", 30), TrackType.MUSIC, 0).ok()
        val smooth = (editor.smoothSoundCuts(p) as EditResult.Success).project
        val clips = smooth.mainTrack.clips
        assertEquals(listOf(0L, CROSSFADE_CUT_US, CROSSFADE_CUT_US), clips.map { it.fadeInUs })
        assertEquals(listOf(CROSSFADE_CUT_US, CROSSFADE_CUT_US, 0L), clips.map { it.fadeOutUs })
        val song = smooth.tracks.single { it.type == TrackType.MUSIC }.clips.single()
        assertEquals(0L, song.fadeInUs)
        assertEquals(0L, song.fadeOutUs)
        assertTrue(editor.smoothSoundCuts(smooth) is EditResult.Rejected)
    }

    @Test
    fun `music steps back where the video talks`() {
        var p = editor.appendToMain(Project("p", "t"), listOf(video("talk", 10))).ok()
        p = editor.addAudio(p, audio("song", 30), TrackType.MUSIC, 0).ok()
        val talkId = p.mainTrack.clips.single().id
        val ducked = editor.duckMusic(p, mapOf(talkId to listOf(2 * S to 5 * S)), 70) as EditResult.Success
        val music = ducked.project.tracks.single { it.type == TrackType.MUSIC }.clips.single()
        assertEquals(listOf(2 * S, 5 * S), music.audio.ducks)
        assertEquals(70, music.audio.duckPercent)
        val segment = RenderPlanner.plan(ducked.project)!!.audioLanes.flatMap { it.segments }.single()
        assertEquals(70, segment.audio.duckPercent)
    }

    @Test
    fun `music is cut or repeated to end with the film`() {
        var p = editor.appendToMain(Project("p", "t"), listOf(video("v", 25))).ok()
        p = editor.addAudio(p, audio("song", 10), TrackType.MUSIC, 0).ok()
        val id = p.tracks.single { it.type == TrackType.MUSIC }.clips.single().id
        val fit = editor.fitMusicToFilm(p, id).ok()
        val clips = fit.tracks.single { it.type == TrackType.MUSIC }.clips
        assertEquals(3, clips.size)
        assertEquals(25 * S, clips.last().endUs)
        assertEquals(2 * S, clips.last().fadeOutUs)
    }

    @Test
    fun `level volume brings loud parts to the target`() {
        val peaks = ByteArray(100) { 35 }
        assertEquals(200, SoundAnalysis.levelVolume(peaks, 0, 4 * S))
        val loud = ByteArray(100) { 100 }
        assertEquals(70, SoundAnalysis.levelVolume(loud, 0, 4 * S))
    }

    @Test
    fun `audio settings survive saving`() {
        val p = editor.appendToMain(Project("p", "t"), listOf(video("v", 5))).ok()
        val id = p.mainTrack.clips.single().id
        val fx = AudioFx(EqPreset.PODCAST, VoiceFx.HALL, pan = 20, denoise = 30, ducks = listOf(1, 2), duckPercent = 50)
        val set = editor.setAudioFx(p, id, fx).ok()
        val back = ProjectCodec.decode(ProjectCodec.encode(set))
        assertEquals(fx, back.mainTrack.clips.single().audio)
    }

    @Test
    fun `visualizer survives saving and reaches the render plan`() {
        val p = editor.appendToMain(Project("p", "t"), listOf(video("v", 5))).ok()
        val id = p.mainTrack.clips.single().id
        val fx = AudioFx(visualizer = VisualizerStyle.CIRCLE, visualizerArgb = 0xFFFFD54F, visualizerYPermille = 500)
        val set = editor.setAudioFx(p, id, fx).ok()
        val back = ProjectCodec.decode(ProjectCodec.encode(set))
        assertEquals(fx, back.mainTrack.clips.single().audio)
        val cues = RenderPlanner.plan(back)!!.visualizers
        assertEquals(1, cues.size)
        assertEquals(VisualizerStyle.CIRCLE, cues.single().style)
    }

    @Test
    fun `visualizer bars follow loudness`() {
        val peaks = ByteArray(50) { if (it < 25) 10 else 90 }
        val quiet = SoundAnalysis.barsAt(peaks, 200_000, 8)
        val loud = SoundAnalysis.barsAt(peaks, 1_600_000, 8)
        assertTrue(loud.average() > quiet.average())
        assertTrue(loud.all { it in 0f..1f })
    }
}
