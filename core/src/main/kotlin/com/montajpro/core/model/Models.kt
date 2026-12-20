package com.montajpro.core.model

import com.montajpro.core.graphics.GraphicSpec
import com.montajpro.core.graphics.MatchIdentity
import com.montajpro.core.tactics.TacticSpec

/** Every time value in the project is an integral number of microseconds. No floating point. */
const val US_PER_MS = 1_000L
const val US_PER_SECOND = 1_000_000L

/** Shortest clip the editor will create. */
const val MIN_CLIP_US = 100_000L
const val DEFAULT_IMAGE_US = 3_000_000L
const val DEFAULT_TEXT_US = 3_000_000L

/** Upper bound for stretchable clips (images and text). */
const val MAX_STILL_US = 600_000_000L
const val MAX_VOLUME_PERCENT = 200

const val MAIN_TRACK_ID = "main"

enum class MediaKind { VIDEO, IMAGE, AUDIO }

data class MediaRef(
    val uri: String,
    val name: String,
    val kind: MediaKind,
    /** Source duration; 0 for still images. */
    val durationUs: Long,
    val width: Int = 0,
    val height: Int = 0,
    val hasAudio: Boolean = false,
)

enum class TrackType {
    VIDEO, TEXT, MUSIC, SFX, VOICE,

    /** Match graphics, drawn over the video and under the captions. */
    GRAPHIC,

    /** Tactical drawing: one element to a track, so that each is a layer of its own. */
    TACTIC,

    /** A video or picture shown over the main video, such as a face in a corner or a split screen. */
    OVERLAY,

    /** An adjustment layer: its colour and effects change the main video under it, with no picture of its own. */
    ADJUST;

    val isAudio: Boolean get() = this == MUSIC || this == SFX || this == VOICE
}

enum class TextAlignSpec { START, CENTER, END }

/** Sizes are relative to the output frame so preview and export match at any resolution. */
data class TextStyleSpec(
    val font: String = "cairo",
    /** Font size as thousandths of the frame's short side. */
    val sizePermille: Int = 70,
    val colorArgb: Long = 0xFFFFFFFF,
    val bold: Boolean = true,
    val align: TextAlignSpec = TextAlignSpec.CENTER,
    val strokeColorArgb: Long = 0xFF000000,
    /** Outline width as thousandths of the font size. */
    val strokePermille: Int = 0,
    val shadow: Boolean = true,
    val backgroundArgb: Long = 0x00000000,
    val opacityPercent: Int = 100,
    /** Centre of the text block, thousandths of frame width / height. */
    val posXPermille: Int = 500,
    val posYPermille: Int = 500,
    val rotationDegrees: Int = 0,
    /** Ignored for Arabic text, whose letters must stay joined. */
    val letterSpacingPermille: Int = 0,
    /** Second colour of a gradient fill; fully transparent means a plain fill. */
    val gradientArgb: Long = 0x00000000,
    val gradientVertical: Boolean = true,
    val shadowArgb: Long = 0xFF000000,
    val shadowOpacityPercent: Int = 65,
    /** Shadow softness and distance as thousandths of the font size. */
    val shadowBlurPermille: Int = 100,
    val shadowDistancePermille: Int = 50,
    /** Direction the shadow falls, clockwise from the right; 90 is straight down. */
    val shadowAngleDegrees: Int = 90,
    /** Coloured halo; fully transparent means none. */
    val glowArgb: Long = 0x00000000,
    val glowPermille: Int = 300,
    /** Corner radius and padding of the background, as thousandths of the font size. */
    val backgroundRadiusPermille: Int = 250,
    val backgroundPaddingPermille: Int = 250,
    val lineSpacingPercent: Int = 100,
    /** Widest the text block may be before wrapping, as a percentage of the frame width. */
    val maxWidthPercent: Int = 92,
    /** Bends one line of text into an arch; positive bulges up, negative sags down, zero is straight. */
    val curvePercent: Int = 0,
    /** Who is speaking, shown as a small coloured tag above the caption; blank means none. */
    val speaker: String = "",
    val speakerArgb: Long = 0xFFE53935,
    /** Colour of the word being spoken, TikTok style; fully transparent means no highlight. */
    val karaokeArgb: Long = 0x00000000,
)

/** One camera of a [Multicam]: it started [lagUs] after the first camera (negative if before). */
data class MulticamAngle(val media: MediaRef, val lagUs: Long)

/** Cameras that filmed the same moment. The first one's sound plays under the whole edit. */
data class Multicam(val angles: List<MulticamAngle>) {
    fun angleOf(uri: String?): Int = angles.indexOfFirst { it.media.uri == uri }

    companion object {
        const val MOST = 4
    }
}

/** A text look the user kept under a name, to give other captions the same font, colours and place. */
data class SavedTextStyle(val name: String, val style: TextStyleSpec) {
    companion object {
        const val MOST = 30
        const val MAX_NAME = 30
    }
}

/** The ayah a caption shows. [ayah] is 0 for the basmala that opens a surah. */
data class VerseRef(val surah: Int, val ayah: Int)

data class Clip(
    val id: String,
    val startUs: Long,
    val sourceInUs: Long,
    val sourceOutUs: Long,
    val media: MediaRef? = null,
    val text: String? = null,
    val textStyle: TextStyleSpec? = null,
    val volumePercent: Int = 100,
    val fadeInUs: Long = 0,
    val fadeOutUs: Long = 0,
    val rotationDegrees: Int = 0,
    val mirrored: Boolean = false,
    /** A main-track clip cropped to cover the frame, instead of shown whole with bars beside it. */
    val fillFrame: Boolean = false,
    /** Visual effects and colour grading apply to clips on the main video track. */
    val effects: List<ClipEffect> = emptyList(),
    val color: ColorSpec = ColorSpec(),
    /** Animation of a main-track clip or of a caption. */
    val motion: MotionSpec = MotionSpec(),
    /** How a main-track clip takes over from the one before it. */
    val transition: TransitionSpec = TransitionSpec(),
    /** Fixed position, size, turn and opacity of a main-track clip; absent entries are at rest. */
    val transform: Map<TransformValue, Int> = emptyMap(),
    /** A value with keyframes follows them and ignores [transform]. */
    val transformKeys: Map<TransformValue, List<Keyframe>> = emptyMap(),
    /** A match graphic of a [TrackType.GRAPHIC] track. */
    val graphic: GraphicSpec? = null,
    /** Set on a caption that shows Quran text, whose words and letters the editor does not change. */
    val verse: VerseRef? = null,
    /** A tactical element of a [TrackType.TACTIC] track. */
    val tactic: TacticSpec? = null,
    /**
     * Percent of normal speed. Only a video on the video track plays at another speed; its place on
     * the timeline is then its source length divided by the speed.
     */
    val speedPercent: Int = 100,
    /** Whether the voice keeps its pitch when the speed changes. */
    val keepPitch: Boolean = true,
    /** A colour key, a cut-out person or a shape mask on a main-track clip. */
    val matte: Matte = Matte(),
    /** For a text or graphic: how it moves to follow something in the video. */
    val pin: List<PinPoint> = emptyList(),
    /** A colour mark on the timeline that only helps the person sort clips: 0 is none. */
    val label: Int = 0,
    /** Speeds up and slows down inside the clip, around [speedPercent]. */
    val speedCurve: SpeedCurve = SpeedCurve.NONE,
    /** Tone, voice effect, left and right, noise reduction and ducking of the clip's sound. */
    val audio: AudioFx = AudioFx(),
    /** Level points inside the clip, from its start on the timeline; the sound follows them between points. */
    val volumePoints: List<VolumePoint> = emptyList(),
    /**
     * Where the clip sat in each frame shape it was placed in, kept when the shape changes so that
     * going back puts it there again: x and y for a text, x, y and size for a picture over the film.
     */
    val aspectPlaces: Map<AspectRatio, List<Int>> = emptyMap(),
) {
    fun fixed(value: TransformValue): Int = transform[value] ?: value.rest

    /** The length of the source the clip plays. */
    val sourceSpanUs: Long get() = sourceOutUs - sourceInUs

    /** The length on the timeline. */
    val durationUs: Long get() = ClipSpeed.onTimeline(sourceSpanUs, speedPercent, speedCurve, sourceSpanUs)
    val endUs: Long get() = startUs + durationUs

    /** The source time shown [localUs] after the clip begins on the timeline. */
    fun sourceAt(localUs: Long): Long =
        sourceInUs + ClipSpeed.inSource(localUs, speedPercent, speedCurve, sourceSpanUs)

    /** How long after the clip begins on the timeline the source moment [sourceUs] shows. */
    fun offsetOf(sourceUs: Long): Long =
        ClipSpeed.onTimeline(sourceUs - sourceInUs, speedPercent, speedCurve, sourceSpanUs)

    /** Images and text have no source length, so they can be stretched freely. */
    val isStill: Boolean get() = media == null || media.kind == MediaKind.IMAGE
    val isText: Boolean get() = text != null
    val isGraphic: Boolean get() = graphic != null
    val isTactic: Boolean get() = tactic != null
}

data class Track(
    val id: String,
    val type: TrackType,
    val clips: List<Clip> = emptyList(),
    val muted: Boolean = false,
    val locked: Boolean = false,
    /** Level of everything on the track, as in a mixer: 100 leaves each clip as it is. */
    val volumePercent: Int = 100,
    /** Heard alone: while any track is solo, the sound of the others is silent. */
    val solo: Boolean = false,
)

/** One level point of a clip's sound: [percent] of the clip's own level, [atUs] after it begins. */
data class VolumePoint(val atUs: Long, val percent: Int)

/** Most level points one clip keeps. */
const val MAX_VOLUME_POINTS = 64

/**
 * The same points [deltaUs] later (earlier when negative). Points that fall before the start are
 * folded into one point at the start with the level there, so the sound does not jump.
 */
fun List<VolumePoint>.shiftedBy(deltaUs: Long): List<VolumePoint> {
    if (isEmpty() || deltaUs == 0L) return this
    val moved = map { it.copy(atUs = it.atUs + deltaUs) }
    if (moved.first().atUs >= 0) return moved
    val level = (com.montajpro.core.audio.Envelope.pointLevel(moved, 0) * 100).toInt()
    return listOf(VolumePoint(0, level)) + moved.filter { it.atUs > 0 }
}

enum class AspectRatio(val w: Int, val h: Int) {
    ORIGINAL(0, 0),
    R9_16(9, 16),
    R16_9(16, 9),
    R1_1(1, 1),
    R4_5(4, 5),
    R3_4(3, 4),
    R21_9(21, 9),
}

data class Project(
    val id: String,
    val name: String,
    val aspect: AspectRatio = AspectRatio.ORIGINAL,
    val tracks: List<Track> = listOf(Track(MAIN_TRACK_ID, TrackType.VIDEO)),
    val createdAtMs: Long = 0,
    val updatedAtMs: Long = 0,
    /** Teams, colours, players and numbers that every match graphic of this project reads. */
    val match: MatchIdentity = MatchIdentity(),
    /** Marks on the timeline, such as music beats, that clips snap to. Sorted, in microseconds. */
    val markers: List<Long> = emptyList(),
    /** The person's own notes about the project. */
    val notes: String = "",
    /** The planned shots, in order. */
    val storyboard: List<StoryShot> = emptyList(),
    /** Short notes pinned to moments of the timeline, sorted by time. */
    val timeNotes: List<TimeNote> = emptyList(),
    /** Two to four cameras of one moment, lined up by their sound, to switch between on the main track. */
    val multicam: Multicam? = null,
) {
    val mainTrack: Track get() = tracks.first { it.id == MAIN_TRACK_ID }

    /** The main video track defines the length of the finished film. */
    val durationUs: Long get() = mainTrack.clips.lastOrNull()?.endUs ?: 0L

    fun findClip(clipId: String): Pair<Track, Clip>? {
        for (track in tracks) {
            val clip = track.clips.firstOrNull { it.id == clipId }
            if (clip != null) return track to clip
        }
        return null
    }
}

/** Most markers, characters of notes and planned shots a project keeps. */
object ProjectLimits {
    const val MAX_MARKERS = 2_000
    const val MAX_NOTES = 20_000
    const val MAX_SHOTS = 200
    const val MAX_TIME_NOTES = 300
    const val MAX_TIME_NOTE = 300
}

/** A note at one moment of the timeline, such as "cut faster here". */
data class TimeNote(val atUs: Long, val text: String)

/** One planned shot of the storyboard. */
data class StoryShot(val text: String, val done: Boolean = false)

/** Clip speed: the timeline and the source run at different rates when it is not 100%. */
object ClipSpeed {
    const val MIN_PERCENT = 10
    const val MAX_PERCENT = 1000
    const val NORMAL = 100

    /** The ready-made speeds offered in the editor. */
    val PRESETS = listOf(10, 25, 50, 75, 100, 125, 150, 200, 300, 400, 600, 1000)

    fun clamp(percent: Int): Int = percent.coerceIn(MIN_PERCENT, MAX_PERCENT)

    /** Timeline length of [sourceUs] of source; rounded down, as the player does. */
    fun onTimeline(sourceUs: Long, percent: Int): Long =
        if (percent == NORMAL) sourceUs else sourceUs * NORMAL / clamp(percent)

    /** Source length played during [timelineUs] of the timeline. */
    fun inSource(timelineUs: Long, percent: Int): Long =
        if (percent == NORMAL) timelineUs else timelineUs * clamp(percent) / NORMAL

    /** The speed of each equal part of the source under [curve]; one part when there is no curve. */
    fun steps(percent: Int, curve: SpeedCurve): IntArray =
        curve.factors?.let { factors -> IntArray(factors.size) { clamp(Math.round(percent * factors[it])) } }
            ?: intArrayOf(clamp(percent))

    /** Timeline length of the first [sourceUs] of a clip whose source is [spanUs] long. */
    fun onTimeline(sourceUs: Long, percent: Int, curve: SpeedCurve, spanUs: Long): Long {
        if (curve == SpeedCurve.NONE || spanUs <= 0) return onTimeline(sourceUs, percent)
        val speeds = steps(percent, curve)
        val part = spanUs.toDouble() / speeds.size
        var left = sourceUs.coerceAtLeast(0).toDouble()
        var total = 0.0
        for (speed in speeds) {
            val take = minOf(left, part)
            total += take * NORMAL / speed
            left -= take
            if (left <= 0) break
        }
        if (left > 0) total += left * NORMAL / speeds.last()
        return total.toLong()
    }

    /** Source played during the first [timelineUs] of a clip whose source is [spanUs] long. */
    fun inSource(timelineUs: Long, percent: Int, curve: SpeedCurve, spanUs: Long): Long {
        if (curve == SpeedCurve.NONE || spanUs <= 0) return inSource(timelineUs, percent)
        val speeds = steps(percent, curve)
        val part = spanUs.toDouble() / speeds.size
        var left = timelineUs.coerceAtLeast(0).toDouble()
        var source = 0.0
        for (speed in speeds) {
            val partOnTimeline = part * NORMAL / speed
            if (left <= partOnTimeline) return (source + left * speed / NORMAL).toLong()
            source += part
            left -= partOnTimeline
        }
        return (source + left * speeds.last() / NORMAL).toLong()
    }
}

/**
 * A speed that changes inside the clip. The source is cut into equal parts, each played at the
 * clip's speed times its factor. Stored by name: entries may be added, never renamed.
 */
enum class SpeedCurve(val factors: FloatArray?) {
    NONE(null),
    RAMP_UP(floatArrayOf(0.5f, 0.6f, 0.75f, 0.9f, 1.1f, 1.35f, 1.6f, 2f)),
    RAMP_DOWN(floatArrayOf(2f, 1.6f, 1.35f, 1.1f, 0.9f, 0.75f, 0.6f, 0.5f)),
    BULLET(floatArrayOf(2f, 1.6f, 1f, 0.35f, 0.35f, 1f, 1.6f, 2f)),
    MONTAGE(floatArrayOf(0.5f, 0.8f, 1.5f, 2.5f, 2.5f, 1.5f, 0.8f, 0.5f)),
    HERO(floatArrayOf(1f, 1f, 1f, 0.3f, 0.3f, 1f, 1f, 1f)),
    FLASH_IN(floatArrayOf(3f, 2.5f, 2f, 1.5f, 1f, 1f, 1f, 1f)),
    FLASH_OUT(floatArrayOf(1f, 1f, 1f, 1f, 1.5f, 2f, 2.5f, 3f)),
}
