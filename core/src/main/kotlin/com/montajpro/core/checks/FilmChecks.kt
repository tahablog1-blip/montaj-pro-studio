package com.montajpro.core.checks

import com.montajpro.core.audio.SoundAnalysis
import com.montajpro.core.model.Clip
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.US_PER_SECOND
import com.montajpro.core.motion.sourceTime
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class CheckKind {
    /** Nothing written on screen in the first seconds. */
    HOOK_NO_TEXT,

    /** The first shot runs past the hook with nothing new on top of it. */
    HOOK_SLOW_START,

    /** The film opens on a long fade from black. */
    HOOK_FADE_IN,

    /** The first moments have almost no sound. */
    HOOK_QUIET,

    /** A stretch where the picture shows one shot with nothing cut, added or moving. */
    LONG_SHOT,

    /** The picture is black here, read from frames of the film's videos. */
    BLACK_FRAMES,

    /** A short hole between two clips of a sound or picture track. */
    SMALL_GAP,

    /** A main clip of only a few frames, usually left over from a cut. */
    FLASH_FRAME,

    /** The same part of one video is used twice in the film. */
    REPEATED_SHOT,
}

/** Something worth a look, from [startUs] to [endUs] of the film. */
data class CheckItem(val kind: CheckKind, val startUs: Long, val endUs: Long)

/** Loudness that sites such as YouTube turn every video to. Values in LUFS. */
enum class LoudnessTarget(val label: String, val lufs: Int) {
    YOUTUBE("YouTube", -14),
    TIKTOK("TikTok", -14),
    INSTAGRAM("Instagram", -14),
    FACEBOOK("Facebook", -16),
}

/** A rough loudness of the mixed film, read from the stored waveforms. */
data class LoudnessEstimate(
    /** About this many LUFS: a guess from the waveforms, not a full measurement. */
    val lufs: Int,
    /** The loudest moment, in dB below full scale. */
    val peakDb: Int,
) {
    /** How far to turn the film up (positive) or down to meet [target]; zero when close enough. */
    fun changeFor(target: LoudnessTarget): Int {
        val diff = target.lufs - lufs
        return if (kotlin.math.abs(diff) <= LOUDNESS_SLACK_DB) 0 else diff
    }
}

const val HOOK_US = 3 * US_PER_SECOND
const val LONG_SHOT_US = 6 * US_PER_SECOND
private const val LOUDNESS_SLACK_DB = 2
private const val SLOW_FADE_US = 500_000L

/** The gap between a waveform's peak level and its loudness, found on typical speech and music. */
private const val CREST_DB = 5.0

private val PICTURE_LAYERS = setOf(TrackType.TEXT, TrackType.GRAPHIC, TrackType.TACTIC, TrackType.OVERLAY)

/**
 * Checks a film before it goes out: does it grab the eye in the first seconds, does it sit still
 * too long anywhere, and is it as loud as the sites expect.
 */
object FilmChecks {

    fun hook(project: Project, levels: FloatArray? = null): List<CheckItem> {
        val main = project.mainTrack.clips
        if (main.isEmpty()) return emptyList()
        val end = minOf(HOOK_US, project.durationUs)
        val out = mutableListOf<CheckItem>()
        val layers = visibleLayers(project)
        val text = layers.filter { (type, _) -> type == TrackType.TEXT || type == TrackType.GRAPHIC }
        if (text.none { (_, c) -> c.startUs < end && c.endUs > 0 }) out += CheckItem(CheckKind.HOOK_NO_TEXT, 0, end)
        val first = main.first()
        val somethingNew = layers.any { (_, c) -> c.startUs in 1 until end } || first.movesOnScreen()
        if (first.endUs > end && !somethingNew) out += CheckItem(CheckKind.HOOK_SLOW_START, 0, end)
        if (first.fadeInUs > SLOW_FADE_US) out += CheckItem(CheckKind.HOOK_FADE_IN, 0, first.fadeInUs)
        if (levels != null && levels.isNotEmpty()) {
            val frames = (end * SoundAnalysis.PEAKS_PER_SECOND / US_PER_SECOND).toInt().coerceIn(1, levels.size)
            val loud = (0 until frames).count { levels[it] >= QUIET_LEVEL }
            if (loud * 4 < frames) out += CheckItem(CheckKind.HOOK_QUIET, 0, end)
        }
        return out
    }

    /** Stretches of at least [limitUs] where nothing changes on screen. */
    fun longShots(project: Project, limitUs: Long = LONG_SHOT_US): List<CheckItem> {
        val total = project.durationUs
        if (total <= 0) return emptyList()
        val changes = sortedSetOf(0L, total)
        val still = mutableListOf<Pair<Long, Long>>()
        for (clip in project.mainTrack.clips) {
            changes += clip.startUs
            // A clip that moves, or a picture that drifts, keeps the eye busy for its whole length.
            if (clip.movesOnScreen()) still += clip.startUs to clip.endUs
        }
        for ((_, clip) in visibleLayers(project)) {
            changes += clip.startUs.coerceIn(0, total)
            changes += clip.endUs.coerceIn(0, total)
        }
        return changes.toList().zipWithNext()
            .filter { (a, b) -> b - a >= limitUs }
            .filter { (a, b) -> still.none { (s, e) -> s <= a && e >= b } }
            .map { (a, b) -> CheckItem(CheckKind.LONG_SHOT, a, b) }
    }

    /**
     * The level of the whole mix, [SoundAnalysis.PEAKS_PER_SECOND] values to a second of film, each
     * 0..1 of full scale. [peaks] holds each file's waveform by its address; a file not in it is
     * left out.
     */
    fun mixLevels(project: Project, peaks: Map<String, ByteArray>): FloatArray {
        val step = US_PER_SECOND / SoundAnalysis.PEAKS_PER_SECOND
        val frames = (project.durationUs / step).toInt().coerceAtLeast(0)
        val power = DoubleArray(frames)
        for (track in project.tracks) {
            if (track.muted) continue
            if (!(track.type.isAudio || track.type == TrackType.VIDEO || track.type == TrackType.OVERLAY)) continue
            for (clip in track.clips) {
                val media = clip.media ?: continue
                if (media.kind == MediaKind.IMAGE || !media.hasAudio || clip.volumePercent == 0) continue
                val wave = peaks[media.uri] ?: continue
                val gain = clip.volumePercent / 100.0
                val from = (clip.startUs / step).toInt().coerceAtLeast(0)
                val to = (clip.endUs / step).toInt().coerceAtMost(frames)
                for (f in from until to) {
                    val source = clip.sourceTime(f * step)
                    val index = (source * SoundAnalysis.PEAKS_PER_SECOND / US_PER_SECOND).toInt()
                    if (index !in wave.indices) continue
                    val level = wave[index].toInt().coerceIn(0, 100) / 100.0 * gain
                    power[f] += level * level
                }
            }
        }
        return FloatArray(frames) { sqrt(power[it]).toFloat() }
    }

    /** A rough loudness from [levels]; null when the film is silent. */
    fun loudness(levels: FloatArray): LoudnessEstimate? {
        val sounding = levels.filter { it >= QUIET_LEVEL }
        if (sounding.isEmpty()) return null
        val mean = sqrt(sounding.sumOf { (it * it).toDouble() } / sounding.size)
        val peak = levels.maxOrNull() ?: return null
        return LoudnessEstimate(
            lufs = (db(mean) - CREST_DB).roundToInt(),
            peakDb = db(peak.toDouble()).roundToInt(),
        )
    }

    /**
     * Mistakes worth a look before export: holes between clips, clips of a few frames, the same
     * shot used twice and, from [darkness] (moments of the film and how bright they are, 0..1),
     * stretches where the picture is black.
     */
    fun errors(project: Project, darkness: List<Pair<Long, Float>> = emptyList()): List<CheckItem> {
        val out = mutableListOf<CheckItem>()
        val main = project.mainTrack.clips
        for (clip in main) {
            if (clip.durationUs < FLASH_US && main.size > 1) out += CheckItem(CheckKind.FLASH_FRAME, clip.startUs, clip.endUs)
        }
        for (i in main.indices) for (j in i + 1 until main.size) {
            val a = main[i]
            val b = main[j]
            val media = a.media ?: continue
            if (media.kind != MediaKind.VIDEO || b.media?.uri != media.uri) continue
            val overlap = minOf(a.sourceOutUs, b.sourceOutUs) - maxOf(a.sourceInUs, b.sourceInUs)
            if (overlap >= REPEAT_US) out += CheckItem(CheckKind.REPEATED_SHOT, b.startUs, b.endUs)
        }
        for (track in project.tracks) {
            if (track.id == project.mainTrack.id || track.type !in GAP_TRACKS) continue
            val clips = track.clips.sortedBy { it.startUs }
            for ((a, b) in clips.zipWithNext()) {
                val gap = b.startUs - a.endUs
                if (gap in MIN_GAP_US until SMALL_GAP_US) out += CheckItem(CheckKind.SMALL_GAP, a.endUs, b.startUs)
            }
        }
        // Moments darker than this, one after another, make one stretch.
        var from: Long? = null
        var last = 0L
        val sorted = darkness.sortedBy { it.first }
        for ((at, level) in sorted) {
            if (level < BLACK_LEVEL) {
                if (from == null) from = at
                last = at
            } else if (from != null) {
                out += CheckItem(CheckKind.BLACK_FRAMES, from, maxOf(last, from + 1))
                from = null
            }
        }
        from?.let { out += CheckItem(CheckKind.BLACK_FRAMES, it, maxOf(last, it + 1)) }
        return out.sortedBy { it.startUs }
    }

    /** Moments to read the brightness of: evenly over the film, at most [most] of them. */
    fun samplePoints(project: Project, stepUs: Long = 250_000, most: Int = 480): List<Long> {
        val total = project.durationUs
        if (total <= 0) return emptyList()
        val step = maxOf(stepUs, total / most)
        return (0 until total step step).toList()
    }

    private fun db(level: Double): Double = 20 * log10(level.coerceAtLeast(1e-4))

    private fun visibleLayers(project: Project): List<Pair<TrackType, Clip>> =
        project.tracks.filter { it.type in PICTURE_LAYERS && !it.muted }.flatMap { t -> t.clips.map { t.type to it } }

    private fun Clip.movesOnScreen(): Boolean = transformKeys.values.any { it.size > 1 } || !motion.isStill
}

/** Below this share of full scale a moment counts as quiet. */
private const val QUIET_LEVEL = 0.06f

private const val FLASH_US = 200_000L
private const val REPEAT_US = 500_000L
private const val MIN_GAP_US = 1_000L
private const val SMALL_GAP_US = 400_000L
private const val BLACK_LEVEL = 0.05f
private val GAP_TRACKS = setOf(TrackType.MUSIC, TrackType.VOICE, TrackType.OVERLAY, TrackType.GRAPHIC)
