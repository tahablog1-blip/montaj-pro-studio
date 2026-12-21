package com.montajpro.core.export

import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.Project
import com.montajpro.core.model.US_PER_SECOND

enum class Resolution(val shortSide: Int, val label: String) {
    P480(480, "480p"),
    P720(720, "720p"),
    P1080(1080, "1080p"),
    P1440(1440, "1440p"),
    P2160(2160, "4K"),
}

enum class VideoCodecChoice(val mimeType: String, val label: String) {
    H264("video/avc", "H.264"),
    H265("video/hevc", "H.265"),
}

enum class Quality { LOW, MEDIUM, HIGH }

/** The kind of file an export ends as. GIF has no sound and is kept small and short. */
enum class FileFormat(val extension: String, val mimeType: String) {
    MP4("mp4", "video/mp4"),
    MOV("mov", "video/quicktime"),
    GIF("gif", "image/gif"),

    /** The film's sound only, compressed. */
    M4A("m4a", "audio/mp4"),

    /** The film's sound only, uncompressed. */
    WAV("wav", "audio/wav"),

    /** Numbered JPEG pictures of the film, packed in one ZIP file. */
    FRAMES("zip", "application/zip");

    /** A video file with picture and sound, that can be split and shared to video apps. */
    val isVideo: Boolean get() = this == MP4 || this == MOV

    val isSound: Boolean get() = this == M4A || this == WAV
}

/** Pictures each second offered for an export of numbered pictures. */
val FRAME_SEQUENCE_RATES = listOf(1, 5, 10, 15, 24, 30)

/** Limits that keep a GIF small enough to share. */
object GifLimits {
    const val LONGEST_SIDE = 480
    const val FRAMES_PER_SECOND = 12
    const val MOST_SECONDS = 30
}

val FRAME_RATES = listOf(24, 25, 30, 50, 60)
val AUDIO_BITRATES = listOf(128_000, 192_000, 256_000)
val SAMPLE_RATES = listOf(44_100, 48_000)

data class ExportSettings(
    val resolution: Resolution = Resolution.P1080,
    val frameRate: Int = 30,
    val codec: VideoCodecChoice = VideoCodecChoice.H264,
    val quality: Quality = Quality.MEDIUM,
    val audioBitrate: Int = 192_000,
    val sampleRate: Int = 48_000,
    val format: FileFormat = FileFormat.MP4,
    /** When above zero, the picture quality is set so the file comes out near this many megabytes. */
    val targetMegabytes: Int = 0,
    /** When above zero, the finished video is also saved in parts of at most this many seconds. */
    val partSeconds: Int = 0,
    /** Pictures each second when exporting numbered pictures. */
    val sequenceFps: Int = 10,
)

/** Sizes offered for "file size", in megabytes. */
val TARGET_SIZES_MB = listOf(0, 8, 16, 25, 50, 100)

/** Lengths offered for splitting, in seconds; 60 suits a WhatsApp status. */
val PART_LENGTHS_S = listOf(0, 15, 30, 60, 90)

data class FrameSize(val width: Int, val height: Int)

data class PlatformPreset(
    val id: String,
    val label: String,
    val aspect: AspectRatio,
    val resolution: Resolution,
    val frameRate: Int,
)

val PLATFORM_PRESETS = listOf(
    PlatformPreset("tiktok", "TikTok", AspectRatio.R9_16, Resolution.P1080, 30),
    PlatformPreset("youtube", "YouTube", AspectRatio.R16_9, Resolution.P1080, 30),
    PlatformPreset("shorts", "YouTube Shorts", AspectRatio.R9_16, Resolution.P1080, 30),
    PlatformPreset("reels", "Instagram Reels", AspectRatio.R9_16, Resolution.P1080, 30),
    PlatformPreset("stories", "Instagram Stories", AspectRatio.R9_16, Resolution.P1080, 30),
    PlatformPreset("feed", "Instagram Feed", AspectRatio.R4_5, Resolution.P1080, 30),
)

object ExportMath {

    /** Output dimensions. Both sides are even, as video encoders require. */
    fun frameSize(project: Project, resolution: Resolution): FrameSize =
        frameSize(project, resolution.shortSide)

    fun frameSize(project: Project, shortSide: Int): FrameSize {
        val (ratioW, ratioH) = ratioOf(project)
        return if (ratioW >= ratioH) {
            FrameSize(even(shortSide.toLong() * ratioW / ratioH), even(shortSide.toLong()))
        } else {
            FrameSize(even(shortSide.toLong()), even(shortSide.toLong() * ratioH / ratioW))
        }
    }

    /** The project's aspect, or that of the first clip when set to "original". */
    fun ratioOf(project: Project): Pair<Int, Int> {
        if (project.aspect != AspectRatio.ORIGINAL) return project.aspect.w to project.aspect.h
        val first = project.mainTrack.clips.firstOrNull()
        val media = first?.media
        if (media == null || media.width <= 0 || media.height <= 0) return 9 to 16
        val sideways = first.rotationDegrees % 180 != 0
        return if (sideways) media.height to media.width else media.width to media.height
    }

    private fun even(value: Long): Int = ((value + 1) / 2 * 2).toInt()

    /** Bits per second, scaled from bits-per-pixel targets that suit H.264 delivery. */
    fun videoBitrate(size: FrameSize, frameRate: Int, codec: VideoCodecChoice, quality: Quality): Int {
        // Thousandths of a bit per pixel per frame.
        val milliBpp = when (quality) {
            Quality.LOW -> 70L
            Quality.MEDIUM -> 130L
            Quality.HIGH -> 200L
        }
        var bitrate = size.width.toLong() * size.height * frameRate * milliBpp / 1000
        if (codec == VideoCodecChoice.H265) bitrate = bitrate * 65 / 100
        return bitrate.coerceIn(500_000, 100_000_000).toInt()
    }

    /**
     * The video bitrate for [settings]: the quality's own, or, with a target size, the one that
     * fills that size after the sound and the container, never more than the quality's own.
     */
    fun chosenBitrate(size: FrameSize, settings: ExportSettings, durationUs: Long): Int {
        val own = videoBitrate(size, settings.frameRate, settings.codec, settings.quality)
        if (settings.targetMegabytes <= 0 || durationUs <= 0) return own
        val seconds = durationUs.toDouble() / US_PER_SECOND
        val bits = settings.targetMegabytes * 1_000_000.0 * 8 * 0.96
        val video = (bits / seconds - settings.audioBitrate).toLong()
        return video.coerceIn(MIN_TARGET_BITRATE.toLong(), own.toLong()).toInt()
    }

    /** Where each part starts and ends, splitting [durationUs] into even parts of at most [partUs]. */
    fun parts(durationUs: Long, partUs: Long): List<LongRange> {
        if (partUs <= 0 || durationUs <= partUs) return listOf(0L until durationUs)
        val count = ((durationUs + partUs - 1) / partUs).toInt()
        val each = (durationUs + count - 1) / count
        return (0 until count).map { i -> (i * each) until minOf(durationUs, (i + 1) * each) }
    }

    private const val MIN_TARGET_BITRATE = 250_000

    fun estimateBytes(durationUs: Long, videoBitrate: Int, audioBitrate: Int): Long {
        val bitsPerSecond = videoBitrate.toLong() + audioBitrate
        val raw = bitsPerSecond * (durationUs / 1000) / (US_PER_SECOND / 1000) / 8
        // About 2% for the MP4 container.
        return raw + raw / 50
    }
}
