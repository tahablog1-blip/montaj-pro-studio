package com.montajpro.core.model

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
    VIDEO, TEXT, MUSIC, SFX, VOICE;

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
    val letterSpacingPermille: Int = 0,
)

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
) {
    val durationUs: Long get() = sourceOutUs - sourceInUs
    val endUs: Long get() = startUs + durationUs

    /** Images and text have no source length, so they can be stretched freely. */
    val isStill: Boolean get() = media == null || media.kind == MediaKind.IMAGE
    val isText: Boolean get() = text != null
}

data class Track(
    val id: String,
    val type: TrackType,
    val clips: List<Clip> = emptyList(),
    val muted: Boolean = false,
    val locked: Boolean = false,
)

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
