package com.montajpro.core.render

import com.montajpro.core.graphics.GraphicSpec
import com.montajpro.core.graphics.MatchIdentity
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.AudioFx
import com.montajpro.core.model.Clip
import com.montajpro.core.model.ClipEffect
import com.montajpro.core.model.ClipSpeed
import com.montajpro.core.model.SpeedCurve
import com.montajpro.core.model.ColorSpec
import com.montajpro.core.model.Keyframe
import com.montajpro.core.model.Matte
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.MotionSpec
import com.montajpro.core.model.PinPoint
import com.montajpro.core.model.Project
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.TransformValue
import com.montajpro.core.model.TransitionSpec
import com.montajpro.core.model.US_PER_MS
import com.montajpro.core.tactics.TacticSpec

/**
 * A flat, engine-independent description of what must be rendered. Preview and export are both
 * built from this, so they cannot disagree.
 */
data class RenderPlan(
    val durationUs: Long,
    val aspect: AspectRatio,
    val video: List<VideoSegment>,
    val audioLanes: List<AudioLane>,
    val texts: List<TextCue>,
    /** Drawn over the video and under the captions, in this order. */
    val graphics: List<GraphicCue> = emptyList(),
    val match: MatchIdentity = MatchIdentity(),
    /** Tactical drawing: over the video, under the graphics; the later ones on top. */
    val tactics: List<TacticCue> = emptyList(),
    /** Videos and pictures over the main video, under everything drawn; the later ones on top. */
    val overlays: List<OverlayCue> = emptyList(),
    /**
     * Adjustment layers as one run of segments from the start of the film, gaps filled with
     * segments that change nothing; empty when the film has none.
     */
    val adjustments: List<VideoSegment> = emptyList(),
    /** Sound pictures drawn over everything but the captions. */
    val visualizers: List<VisualizerCue> = emptyList(),
)

/** Sound bars for the stretch [startUs]..[endUs], read from [uri]'s sound starting at [inUs]. */
data class VisualizerCue(
    val uri: String,
    val startUs: Long,
    val endUs: Long,
    val inUs: Long,
    val speedPercent: Int,
    val style: com.montajpro.core.model.VisualizerStyle,
    val argb: Long,
    val yPermille: Int,
)

/** A video or picture shown over the main video, placed by its transform. */
data class OverlayCue(
    val clipId: String,
    val media: MediaRef,
    val startUs: Long,
    val endUs: Long,
    /** The source time shown when the overlay begins. */
    val inUs: Long,
    val transform: Map<TransformValue, Int>,
    val transformKeys: Map<TransformValue, List<Keyframe>> = emptyMap(),
    val mirrored: Boolean = false,
    val rotationDegrees: Int = 0,
    val fadeInUs: Long = 0,
    val fadeOutUs: Long = 0,
    /** A colour key and a shape, in percent of the overlay's own picture. */
    val matte: com.montajpro.core.model.Matte = com.montajpro.core.model.Matte(),
)

data class VideoSegment(
    val clipId: String,
    val media: MediaRef,
    val inUs: Long,
    val outUs: Long,
    val volumePercent: Int,
    val fadeInUs: Long,
    val fadeOutUs: Long,
    val rotationDegrees: Int,
    val mirrored: Boolean,
    /** Where the clip begins in the finished film. */
    val startUs: Long = 0,
    val effects: List<ClipEffect> = emptyList(),
    val color: ColorSpec = ColorSpec(),
    val motion: MotionSpec = MotionSpec(),
    /** Ignored on the first segment, which has nothing before it. */
    val transition: TransitionSpec = TransitionSpec(),
    val transform: Map<TransformValue, Int> = emptyMap(),
    val transformKeys: Map<TransformValue, List<Keyframe>> = emptyMap(),
    val fillFrame: Boolean = false,
    val speedPercent: Int = ClipSpeed.NORMAL,
    val keepPitch: Boolean = true,
    val matte: Matte = Matte(),
    val speedCurve: SpeedCurve = SpeedCurve.NONE,
    val audio: AudioFx = AudioFx(),
    /** How the matte's shape moves to follow something in the picture, from the clip's start. */
    val maskPath: List<PinPoint> = emptyList(),
    /** Level points of the clip's sound, from its start on the timeline. */
    val volumePoints: List<com.montajpro.core.model.VolumePoint> = emptyList(),
) {
    /** The length the segment takes in the film, after its speed. */
    val durationUs: Long get() = ClipSpeed.onTimeline(outUs - inUs, speedPercent, speedCurve, outUs - inUs)

    /** The source time shown [localUs] after the segment begins in the film. */
    fun sourceAt(localUs: Long): Long = inUs + ClipSpeed.inSource(localUs, speedPercent, speedCurve, outUs - inUs)
}

data class AudioSegment(
    val clipId: String,
    val media: MediaRef,
    val gapBeforeUs: Long,
    val inUs: Long,
    val outUs: Long,
    val volumePercent: Int,
    val fadeInUs: Long,
    val fadeOutUs: Long,
    val audio: AudioFx = AudioFx(),
    val volumePoints: List<com.montajpro.core.model.VolumePoint> = emptyList(),
)

data class AudioLane(val type: TrackType, val segments: List<AudioSegment>)

data class TextCue(
    val clipId: String,
    val text: String,
    val style: TextStyleSpec,
    val startUs: Long,
    val endUs: Long,
    val motion: MotionSpec = MotionSpec(),
    /** How the text moves to follow something in the video. */
    val pin: List<PinPoint> = emptyList(),
)

/** One match graphic, with the times it is on screen. */
data class GraphicCue(
    val clipId: String,
    val spec: GraphicSpec,
    val startUs: Long,
    val endUs: Long,
    /** How the graphic moves to follow something in the video. */
    val pin: List<PinPoint> = emptyList(),
)

/** One tactical element, with the times it is on screen. */
data class TacticCue(
    val clipId: String,
    val spec: TacticSpec,
    val startUs: Long,
    val endUs: Long,
)

object RenderPlanner {
    /** Gaps shorter than this are rounding noise and are dropped. */
    private const val MIN_GAP_US = US_PER_MS

    /** Returns null when there is nothing on the main video track. */
    fun plan(project: Project): RenderPlan? {
        val main = project.mainTrack
        val duration = project.durationUs
        if (main.clips.isEmpty() || duration <= 0) return null
        // A track heard alone silences every other track of sound, as on a mixer.
        val anySolo = project.tracks.any { it.solo && (it.type.isAudio || it.id == main.id) }
        val mainHeard = !main.muted && (!anySolo || main.solo)

        val video = main.clips.map { clip ->
            val media = requireNotNull(clip.media) { "Video track clip without media: ${clip.id}" }
            VideoSegment(
                clipId = clip.id,
                media = media,
                inUs = clip.sourceInUs,
                outUs = clip.sourceOutUs,
                volumePercent = if (!mainHeard || media.kind == MediaKind.IMAGE) 0 else trackLevel(clip.volumePercent, main.volumePercent),
                fadeInUs = clip.fadeInUs,
                fadeOutUs = clip.fadeOutUs,
                rotationDegrees = clip.rotationDegrees,
                mirrored = clip.mirrored,
                startUs = clip.startUs,
                // One of each kind, applied in the order the user keeps them.
                effects = clip.effects.distinctBy { it.type },
                color = clip.color,
                motion = clip.motion,
                transition = clip.transition,
                transform = clip.transform,
                transformKeys = clip.transformKeys,
                fillFrame = clip.fillFrame,
                speedPercent = if (media.kind == MediaKind.IMAGE) ClipSpeed.NORMAL else clip.speedPercent,
                keepPitch = clip.keepPitch,
                speedCurve = if (media.kind == MediaKind.IMAGE) SpeedCurve.NONE else clip.speedCurve,
                matte = clip.matte,
                audio = clip.audio,
                maskPath = if (clip.matte.mask == com.montajpro.core.model.MaskShape.NONE) emptyList() else clip.pin,
                volumePoints = clip.volumePoints,
            )
        }

        val audioLanes = project.tracks
            .filter { it.type.isAudio && !it.muted && (!anySolo || it.solo) }
            .mapNotNull { track ->
                val segments = audioSegments(track.clips, duration, track.volumePercent)
                if (segments.isEmpty()) null else AudioLane(track.type, segments)
            }

        // Lower tracks in the list are drawn on top of earlier ones.
        val texts = project.tracks
            .filter { it.type == TrackType.TEXT && !it.muted }
            .flatMap { it.clips }
            .filter { it.startUs < duration && it.text != null }
            .map {
                val end = minOf(it.endUs, duration)
                TextCue(it.id, it.text!!, it.textStyle ?: TextStyleSpec(), it.startUs, end, it.motion, it.pin)
            }

        // Cut to the film's end, so that a graphic running past it still plays its way out.
        val graphics = project.tracks
            .filter { it.type == TrackType.GRAPHIC && !it.muted }
            .flatMap { it.clips }
            .filter { it.startUs < duration && it.graphic != null }
            .map { GraphicCue(it.id, it.graphic!!, it.startUs, minOf(it.endUs, duration), it.pin) }

        val tactics = project.tracks
            .filter { it.type == TrackType.TACTIC && !it.muted }
            .flatMap { it.clips }
            .filter { it.startUs < duration && it.tactic != null }
            .map { TacticCue(it.id, it.tactic!!, it.startUs, minOf(it.endUs, duration)) }

        val overlays = project.tracks
            .filter { it.type == TrackType.OVERLAY && !it.muted }
            .flatMap { it.clips }
            .filter { it.startUs < duration && it.media != null }
            .map {
                OverlayCue(
                    it.id, it.media!!, it.startUs, minOf(it.endUs, duration), it.sourceInUs,
                    it.transform, it.transformKeys, it.mirrored, it.rotationDegrees, it.fadeInUs, it.fadeOutUs,
                    it.matte,
                )
            }

        val visualizers = project.tracks
            .filter { (it.type.isAudio || it.type == TrackType.VIDEO) && !it.muted }
            .flatMap { it.clips }
            .filter {
                it.startUs < duration && it.media != null &&
                    it.audio.visualizer != com.montajpro.core.model.VisualizerStyle.NONE
            }
            .map {
                VisualizerCue(
                    it.media!!.uri, it.startUs, minOf(it.endUs, duration), it.sourceInUs, it.speedPercent,
                    it.audio.visualizer, it.audio.visualizerArgb, it.audio.visualizerYPermille,
                )
            }

        return RenderPlan(
            duration, project.aspect, video, audioLanes, texts,
            visualizers = visualizers,
            tactics = tactics,
            overlays = overlays,
            adjustments = adjustmentSegments(project, video, duration),
            graphics = graphics,
            // The match matters only when something reads it; changing it alone must not rebuild a preview.
            match = if (graphics.isEmpty()) MatchIdentity() else project.match,
        )
    }

    /**
     * Flattens the adjustment layers into segments that follow one another from 0 to the end of the
     * film. Where two layers meet, the one on the later track wins. The segments borrow the first
     * clip's media only because a segment needs one; their picture is never read.
     */
    private fun adjustmentSegments(project: Project, video: List<VideoSegment>, duration: Long): List<VideoSegment> {
        val carrier = video.firstOrNull()?.media ?: return emptyList()
        val layers = project.tracks
            .filter { it.type == TrackType.ADJUST && !it.muted }
            .flatMap { it.clips }
            .filter { it.startUs < duration && it.endUs > 0 }
        if (layers.isEmpty()) return emptyList()
        val cuts = (layers.flatMap { listOf(it.startUs, minOf(it.endUs, duration)) } + 0L + duration)
            .map { it.coerceIn(0, duration) }
            .distinct()
            .sorted()
        val result = mutableListOf<VideoSegment>()
        for (i in 0 until cuts.size - 1) {
            val from = cuts[i]
            val to = cuts[i + 1]
            if (to <= from) continue
            val layer = layers.lastOrNull { it.startUs <= from && it.endUs >= to }
            val last = result.lastOrNull()
            if (last != null && last.clipId == (layer?.id ?: "") && layer != null) {
                result[result.lastIndex] = last.copy(outUs = last.outUs + (to - from))
                continue
            }
            if (last != null && layer == null && last.clipId == "") {
                result[result.lastIndex] = last.copy(outUs = last.outUs + (to - from))
                continue
            }
            result += VideoSegment(
                clipId = layer?.id ?: "",
                media = carrier,
                inUs = if (layer == null) 0 else from - layer.startUs,
                outUs = if (layer == null) to - from else to - layer.startUs,
                volumePercent = 0,
                fadeInUs = 0,
                fadeOutUs = 0,
                rotationDegrees = 0,
                mirrored = false,
                startUs = from,
                effects = layer?.effects?.distinctBy { it.type } ?: emptyList(),
                color = layer?.color ?: ColorSpec(),
            )
        }
        return if (result.all { it.clipId == "" || (it.effects.isEmpty() && it.color.isNeutral) }) emptyList() else result
    }

    /** A clip's level after its track's mixer level, kept within what the gain stage takes. */
    private fun trackLevel(clipPercent: Int, trackPercent: Int): Int =
        if (trackPercent == 100) clipPercent else (clipPercent * trackPercent / 100).coerceIn(0, MAX_MIXED_PERCENT)

    private const val MAX_MIXED_PERCENT = 400

    private fun audioSegments(clips: List<Clip>, totalUs: Long, trackPercent: Int = 100): List<AudioSegment> {
        val result = mutableListOf<AudioSegment>()
        var cursor = 0L
        for (clip in clips.sortedBy { it.startUs }) {
            val media = clip.media ?: continue
            if (clip.startUs >= totalUs) break
            val audible = minOf(clip.endUs, totalUs) - clip.startUs
            if (audible < MIN_GAP_US) continue
            var gap = clip.startUs - cursor
            if (gap < MIN_GAP_US) gap = 0
            result += AudioSegment(
                clipId = clip.id,
                media = media,
                gapBeforeUs = gap,
                inUs = clip.sourceInUs,
                outUs = clip.sourceInUs + audible,
                volumePercent = trackLevel(clip.volumePercent, trackPercent),
                fadeInUs = clip.fadeInUs,
                // A fade-out cut off by the end of the film still has to reach silence.
                fadeOutUs = minOf(clip.fadeOutUs, audible),
                audio = clip.audio,
                volumePoints = clip.volumePoints,
            )
            cursor = clip.startUs + audible
        }
        return result
    }
}
