package com.montajpro.core.engine

import com.montajpro.core.audio.CrowdPlacement
import com.montajpro.core.audio.SoundAnalysis
import com.montajpro.core.graphics.GraphicSpec
import com.montajpro.core.graphics.MatchIdentity
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.AudioFx
import com.montajpro.core.model.Clip
import com.montajpro.core.model.ClipEffect
import com.montajpro.core.model.ClipSpeed
import com.montajpro.core.model.SpeedCurve
import com.montajpro.core.model.ColorSpec
import com.montajpro.core.model.DEFAULT_IMAGE_US
import com.montajpro.core.model.DEFAULT_TEXT_US
import com.montajpro.core.model.EFFECT_SPEED_RANGE
import com.montajpro.core.model.EdgeMotion
import com.montajpro.core.model.EffectValue
import com.montajpro.core.model.MAIN_TRACK_ID
import com.montajpro.core.model.KeyMode
import com.montajpro.core.model.MaskShape
import com.montajpro.core.model.MAX_MOTION_US
import com.montajpro.core.model.MAX_STILL_US
import com.montajpro.core.model.MAX_TRANSITION_US
import com.montajpro.core.model.MAX_VOLUME_PERCENT
import com.montajpro.core.model.MIN_CLIP_US
import com.montajpro.core.model.MIN_MOTION_US
import com.montajpro.core.model.MIN_TRANSITION_US
import com.montajpro.core.model.Matte
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.MotionSpec
import com.montajpro.core.model.PinPoint
import com.montajpro.core.model.Pins
import com.montajpro.core.model.Project
import com.montajpro.core.model.ProjectLimits
import com.montajpro.core.model.StoryShot
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.model.Track
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.TransformValue
import com.montajpro.core.model.TransitionSpec
import com.montajpro.core.model.VisualEffect
import com.montajpro.core.model.shiftedBy
import com.montajpro.core.motion.Keyframes
import com.montajpro.core.motion.TypedLetters
import com.montajpro.core.motion.shiftPinned
import com.montajpro.core.motion.shifted
import com.montajpro.core.quran.QuranFonts
import com.montajpro.core.tactics.TacticEditing
import com.montajpro.core.tactics.TacticEnter
import com.montajpro.core.tactics.TacticExit
import com.montajpro.core.tactics.TacticGeometry
import com.montajpro.core.tactics.TacticKind
import com.montajpro.core.tactics.TacticSpec
import com.montajpro.core.tactics.accepts
import com.montajpro.core.tactics.sanitised
import com.montajpro.core.tracking.FilmPoint
import com.montajpro.core.tracking.PathPoint
import com.montajpro.core.tracking.TrackBinding

enum class RejectReason {
    TRACK_LOCKED, TOO_SHORT, NOT_FOUND, WRONG_KIND, NO_CHANGE,

    /** A change that would alter Quran text, or set it in a font that cannot write all of it. */
    SCRIPTURE,
}

/** Colour marks a clip can carry on the timeline, 1 to this. */
const val CLIP_LABELS = 6

/** Length of the fade that hides the click at a cut. */
const val SMOOTH_CUT_US = 30_000L

/** How long the sound fades on each side of a cut that [TimelineEditor.smoothSoundCuts] smooths. */
const val CROSSFADE_CUT_US = 60_000L

/** Two clips this close or closer are taken as meeting at one cut. */
private const val CUT_TOUCH_US = 2_000L

/** The shortest stretch that [TimelineEditor.bleep] hides. */
private const val MIN_BLEEP_US = MIN_CLIP_US
private const val TYPING_TAIL_US = 100_000L

private val SOUND_TRACKS = setOf(TrackType.VIDEO, TrackType.MUSIC, TrackType.VOICE, TrackType.SFX)

/** The longest video shown over the main one. */
const val MAX_OVERLAY_US = 60_000_000L

/** The four places of a two by two grid, top left first, then top right, bottom left and bottom right. */
val GRID_CELLS: List<Map<TransformValue, Int>> = listOf(-25 to -25, 25 to -25, -25 to 25, 25 to 25).map { (x, y) ->
    mapOf(TransformValue.X to x, TransformValue.Y to y, TransformValue.SCALE to 50)
}

/** How long a new adjustment layer lasts. */
const val DEFAULT_ADJUST_US = 5_000_000L

/** Where a new overlay sits: a third of the frame, in the top corner. */
val OVERLAY_CORNER: Map<TransformValue, Int> = mapOf(
    TransformValue.SCALE to 38,
    TransformValue.X to 28,
    TransformValue.Y to -28,
)

/** The parts of a clip's look that can be copied to all clips. */
enum class LookPart { EFFECTS, COLOR, MOTION, TRANSITION }

sealed interface EditResult {
    data class Success(val project: Project, val selectedClipId: String? = null) : EditResult
    data class Rejected(val reason: RejectReason) : EditResult
}

/**
 * Pure, immutable timeline operations.
 *
 * Rules:
 *  - The main video track is magnetic: its clips are always contiguous from zero.
 *  - Other tracks are free: clips keep their own start time and never overlap on one track.
 *    When something would overlap, another track of the same type is used.
 */
class TimelineEditor(private val newId: () -> String) {

    // region adding

    fun appendToMain(project: Project, media: List<MediaRef>, atIndex: Int? = null): EditResult {
        val main = project.mainTrack
        if (main.locked) return reject(RejectReason.TRACK_LOCKED)
        val clips = media.mapNotNull { ref ->
            when {
                ref.kind == MediaKind.AUDIO -> null
                ref.kind == MediaKind.IMAGE -> Clip(newId(), 0, 0, DEFAULT_IMAGE_US, media = ref)
                ref.durationUs < MIN_CLIP_US -> null
                else -> Clip(newId(), 0, 0, ref.durationUs, media = ref)
            }
        }
        if (clips.isEmpty()) return reject(RejectReason.WRONG_KIND)
        val index = (atIndex ?: main.clips.size).coerceIn(0, main.clips.size)
        val updated = main.clips.toMutableList().apply { addAll(index, clips) }
        return success(project.withTrack(main.copy(clips = ripple(updated))), clips.first().id)
    }

    fun addAudio(project: Project, media: MediaRef, type: TrackType, atUs: Long): EditResult {
        if (!type.isAudio) return reject(RejectReason.WRONG_KIND)
        val usable = media.kind == MediaKind.AUDIO || (media.kind == MediaKind.VIDEO && media.hasAudio)
        if (!usable) return reject(RejectReason.WRONG_KIND)
        if (media.durationUs < MIN_CLIP_US) return reject(RejectReason.TOO_SHORT)
        val clip = Clip(newId(), atUs.coerceAtLeast(0), 0, media.durationUs, media = media)
        return placeOnFreeTrack(project, clip, type)
    }

    fun addText(
        project: Project,
        text: String,
        atUs: Long,
        style: TextStyleSpec = TextStyleSpec(),
        durationUs: Long = DEFAULT_TEXT_US,
    ): EditResult {
        if (text.isBlank()) return reject(RejectReason.NO_CHANGE)
        val clip = Clip(
            id = newId(),
            startUs = atUs.coerceAtLeast(0),
            sourceInUs = 0,
            sourceOutUs = durationUs.coerceIn(MIN_CLIP_US, MAX_STILL_US),
            text = text,
            textStyle = style,
        )
        return placeOnFreeTrack(project, clip, TrackType.TEXT)
    }

    /**
     * Puts a video or picture over the main video from [atUs], small in the top corner, on an
     * overlay track that is free there. A video is kept to [MAX_OVERLAY_US] so its pictures stay quick to read.
     */
    fun addOverlay(project: Project, media: MediaRef, atUs: Long): EditResult {
        val length = when (media.kind) {
            MediaKind.VIDEO -> minOf(media.durationUs, MAX_OVERLAY_US)
            MediaKind.IMAGE -> DEFAULT_IMAGE_US
            else -> return reject(RejectReason.WRONG_KIND)
        }
        if (length < MIN_CLIP_US) return reject(RejectReason.TOO_SHORT)
        val clip = Clip(
            id = newId(),
            startUs = atUs.coerceAtLeast(0),
            sourceInUs = 0,
            sourceOutUs = length,
            media = media,
            volumePercent = 0,
            transform = OVERLAY_CORNER,
        )
        return placeOnFreeTrack(project, clip, TrackType.OVERLAY)
    }

    /**
     * Adds an adjustment layer from [atUs]: a clip with no picture whose colour and effects change
     * the main video under it, on an adjustment track that is free there.
     */
    fun addAdjustment(project: Project, atUs: Long, lengthUs: Long = DEFAULT_ADJUST_US): EditResult {
        if (lengthUs < MIN_CLIP_US) return reject(RejectReason.TOO_SHORT)
        val clip = Clip(
            id = newId(),
            startUs = atUs.coerceAtLeast(0),
            sourceInUs = 0,
            sourceOutUs = lengthUs,
            volumePercent = 0,
        )
        return placeOnFreeTrack(project, clip, TrackType.ADJUST)
    }

    /**
     * Shows an overlay and the main video side by side: one half each, left and right in a wide
     * film and top and bottom in a tall one. The main clips under the overlay move with it.
     */
    fun splitScreen(project: Project, overlayId: String): EditResult {
        val (track, overlay) = project.findClip(overlayId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.type != TrackType.OVERLAY) return reject(RejectReason.WRONG_KIND)
        val first = project.mainTrack.clips.firstOrNull()?.media
        val tall = if (project.aspect == AspectRatio.ORIGINAL) {
            first != null && first.width < first.height
        } else {
            project.aspect.w < project.aspect.h
        }
        fun half(sign: Int): Map<TransformValue, Int> =
            if (tall) mapOf(TransformValue.Y to 25 * sign) else mapOf(TransformValue.X to 25 * sign, TransformValue.SCALE to 50)
        var result = project.withClipReplaced(track, overlay.copy(transform = half(1), transformKeys = emptyMap()))
        val main = result.mainTrack
        val under = main.clips.filter { it.startUs < overlay.endUs && it.endUs > overlay.startUs }
        if (under.isNotEmpty() && !main.locked) {
            val ids = under.map { it.id }.toSet()
            result = result.withTrack(main.copy(clips = main.clips.map {
                if (it.id in ids) it.copy(transform = half(-1), transformKeys = emptyMap()) else it
            }))
        }
        return success(result, overlayId)
    }

    /**
     * Shows up to four pictures at once in a two by two grid: the main video top left, then the
     * selected overlay and up to two other overlays that play at the same time.
     */
    fun gridScreen(project: Project, overlayId: String): EditResult {
        val (track, overlay) = project.findClip(overlayId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.type != TrackType.OVERLAY) return reject(RejectReason.WRONG_KIND)
        val others = project.tracks
            .filter { it.type == TrackType.OVERLAY && !it.locked }
            .flatMap { t -> t.clips.map { t to it } }
            .filter { (_, c) -> c.id != overlayId && c.startUs < overlay.endUs && c.endUs > overlay.startUs }
            .take(2)
        var result = project.withClipReplaced(track, overlay.copy(transform = GRID_CELLS[1], transformKeys = emptyMap()))
        others.forEachIndexed { index, (_, clip) ->
            val (t, c) = result.findClip(clip.id) ?: return@forEachIndexed
            result = result.withClipReplaced(t, c.copy(transform = GRID_CELLS[index + 2], transformKeys = emptyMap()))
        }
        val main = result.mainTrack
        if (!main.locked) {
            result = result.withTrack(main.copy(clips = main.clips.map {
                val under = it.startUs < overlay.endUs && it.endUs > overlay.startUs
                if (under) it.copy(transform = GRID_CELLS[0], transformKeys = emptyMap()) else it
            }))
        }
        return success(result, overlayId)
    }

    /** Puts an overlay back in the corner, and the main video under it back to full frame after a split screen. */
    fun overlayToCorner(project: Project, overlayId: String): EditResult {
        val (track, overlay) = project.findClip(overlayId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.type != TrackType.OVERLAY) return reject(RejectReason.WRONG_KIND)
        var result = project.withClipReplaced(track, overlay.copy(transform = OVERLAY_CORNER, transformKeys = emptyMap()))
        val main = result.mainTrack
        val halves = setOf(
            mapOf(TransformValue.Y to -25),
            mapOf(TransformValue.X to -25, TransformValue.SCALE to 50),
            GRID_CELLS[0],
        )
        if (!main.locked) {
            result = result.withTrack(main.copy(clips = main.clips.map {
                val under = it.startUs < overlay.endUs && it.endUs > overlay.startUs
                if (under && it.transform in halves) it.copy(transform = emptyMap()) else it
            }))
        }
        return if (result == project) reject(RejectReason.NO_CHANGE) else success(result, overlayId)
    }

    /** Puts a match graphic over the video from [atUs], on a graphics track that is free there. */
    fun addGraphic(
        project: Project,
        spec: GraphicSpec,
        atUs: Long,
        durationUs: Long,
    ): EditResult = placeOnFreeTrack(project, graphicClip(spec, atUs, durationUs), TrackType.GRAPHIC)

    /**
     * Adds graphics one after another from [atUs]. They share one track where there is room, so a
     * match summary reads as one line. The first of them is selected.
     */
    fun addGraphics(project: Project, items: List<Pair<GraphicSpec, Long>>, atUs: Long): EditResult {
        if (items.isEmpty()) return reject(RejectReason.NO_CHANGE)
        var cursor = atUs.coerceAtLeast(0)
        val clips = items.map { (spec, durationUs) ->
            graphicClip(spec, cursor, durationUs).also { cursor = it.endUs }
        }
        val existing = project.tracks.firstOrNull { track ->
            track.type == TrackType.GRAPHIC && !track.locked &&
                track.clips.none { other -> clips.any { overlaps(other, it) } }
        }
        val updated = if (existing != null) {
            project.withTrack(existing.copy(clips = (existing.clips + clips).sortedBy { it.startUs }))
        } else {
            project.copy(tracks = project.tracks + Track(newId(), TrackType.GRAPHIC, clips))
        }
        return success(updated, clips.first().id)
    }

    fun updateGraphic(project: Project, clipId: String, spec: GraphicSpec): EditResult {
        val (_, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (!clip.isGraphic) return reject(RejectReason.WRONG_KIND)
        return edit(project, clipId) { it.copy(graphic = spec) }
    }

    /**
     * Sets how long a graphic stays on screen. If that would run into the next graphic of its track,
     * it moves to a track where it fits instead of being cut short.
     */
    fun setGraphicDuration(project: Project, clipId: String, durationUs: Long): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (!clip.isGraphic) return reject(RejectReason.WRONG_KIND)
        if (track.locked) return reject(RejectReason.TRACK_LOCKED)
        val length = durationUs.coerceIn(MIN_CLIP_US, MAX_STILL_US)
        if (length == clip.durationUs) return reject(RejectReason.NO_CHANGE)
        val changed = clip.copy(sourceInUs = 0, sourceOutUs = length)
        val others = track.clips.filter { it.id != clipId }
        if (others.none { overlaps(it, changed) }) return success(project.withClipReplaced(track, changed), clipId)
        val without = project.withTrack(track.copy(clips = others))
        val placed = placeOnFreeTrack(without, changed, TrackType.GRAPHIC) as EditResult.Success
        return success(placed.project.withoutEmptyExtraTracks(), clipId)
    }

    // region tactical elements

    /** Puts a new element on a layer of its own above the others. */
    fun addTactic(project: Project, spec: TacticSpec, atUs: Long, durationUs: Long): EditResult {
        if (!spec.kind.accepts(spec.points)) return reject(RejectReason.WRONG_KIND)
        val clip = Clip(
            id = newId(),
            startUs = atUs.coerceAtLeast(0),
            sourceInUs = 0,
            sourceOutUs = durationUs.coerceIn(MIN_CLIP_US, MAX_STILL_US),
            tactic = spec.sanitised(),
        )
        val track = Track(newId(), TrackType.TACTIC, listOf(clip))
        return success(project.copy(tracks = project.tracks + track), clip.id)
    }

    fun updateTactic(project: Project, clipId: String, spec: TacticSpec): EditResult {
        val (_, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (!clip.isTactic || !spec.kind.accepts(spec.points)) return reject(RejectReason.WRONG_KIND)
        return edit(project, clipId) { it.copy(tactic = spec.sanitised()) }
    }

    /**
     * Hangs the element [clipId] on a followed player, and ends it where following ended.
     *
     * Followed from a moment inside it, what it did before is kept. From outside it, an element
     * that stood still moves there; one that already moves is left as it is and a copy of its look
     * goes with the player, so that nothing is drawn in between. A line, which holds several
     * players, is not made longer than it was by following one more of them.
     */
    fun followPlayer(
        project: Project,
        clipId: String,
        points: List<FilmPoint>,
        stepUs: Long,
        sizePermille: Int? = null,
    ): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        val spec = clip.tactic ?: return reject(RejectReason.WRONG_KIND)
        if (track.locked) return reject(RejectReason.TRACK_LOCKED)
        if (points.isEmpty()) return reject(RejectReason.NO_CHANGE)
        val first = points.first().filmUs
        val inside = first >= clip.startUs && first < clip.endUs
        if (!inside && spec.keys.isNotEmpty()) {
            val still = spec.copy(points = TacticGeometry.pointsAt(spec, clip.durationUs - 1), keys = emptyList())
            return when (val added = addTactic(project, still, first, MIN_CLIP_US)) {
                is EditResult.Success ->
                    followPlayer(added.project, checkNotNull(added.selectedClipId), points, stepUs, sizePermille)

                is EditResult.Rejected -> added
            }
        }
        val others = track.clips.filter { it.id != clipId }
        // A neighbour on the same layer sets the limits.
        val before = others.filter { it.startUs <= first }.maxOfOrNull { it.endUs } ?: 0L
        val after = others.filter { it.startUs > first }.minOfOrNull { it.startUs } ?: Long.MAX_VALUE
        val start = maxOf(if (inside) clip.startUs else first, before)
        val followedTo = maxOf(points.last().filmUs + stepUs, start + MIN_CLIP_US)
        // The other corners of a line are only known for as long as it already lasted.
        val known = if (spec.kind == TacticKind.LINE && spec.keys.isNotEmpty()) clip.endUs else Long.MAX_VALUE
        val end = minOf(followedTo, project.durationUs, after, known)
        if (end - start < MIN_CLIP_US) return reject(RejectReason.TOO_SHORT)

        val path = points.filter { it.filmUs >= start && it.filmUs < end }
            .map { PathPoint(it.filmUs - start, it.head, it.feet) }
        if (path.isEmpty()) return reject(RejectReason.TOO_SHORT)
        val sized = if (sizePermille == null) spec else spec.copy(sizePermille = sizePermille)
        val bound = TrackBinding.boundPoints(sized, path.first().localUs, path.first())
        val changed = clip.copy(
            startUs = start,
            sourceInUs = 0,
            sourceOutUs = end - start,
            tactic = TrackBinding.bind(sized, path, bound).sanitised(),
        ).clampFades()
        return success(project.withClipReplaced(track, changed), clipId)
    }

    /** Moves a layer of tactical drawing [steps] up (towards the viewer) or, when negative, down. */
    fun moveTacticLayer(project: Project, trackId: String, steps: Int): EditResult {
        val layers = project.tracks.filter { it.type == TrackType.TACTIC }.toMutableList()
        val from = layers.indexOfFirst { it.id == trackId }
        if (from < 0) return reject(RejectReason.NOT_FOUND)
        val to = (from + steps).coerceIn(0, layers.lastIndex)
        if (from == to) return reject(RejectReason.NO_CHANGE)
        layers.add(to, layers.removeAt(from))
        var next = 0
        val tracks = project.tracks.map { if (it.type == TrackType.TACTIC) layers[next++] else it }
        return success(project.copy(tracks = tracks), null)
    }

    private fun duplicateLayer(project: Project, source: Track, copy: Clip): EditResult {
        val spec = copy.tactic ?: return reject(RejectReason.WRONG_KIND)
        val moved = copy.copy(tactic = TacticEditing.nudge(spec, 0.03f, 0.03f))
        val tracks = project.tracks.toMutableList()
        tracks.add(tracks.indexOfFirst { it.id == source.id } + 1, Track(newId(), TrackType.TACTIC, listOf(moved)))
        return success(project.copy(tracks = tracks), moved.id)
    }

    // endregion

    fun setMatch(project: Project, match: MatchIdentity): EditResult =
        if (project.match == match) reject(RejectReason.NO_CHANGE) else success(project.copy(match = match), null)

    private fun graphicClip(spec: GraphicSpec, atUs: Long, durationUs: Long) = Clip(
        id = newId(),
        startUs = atUs.coerceAtLeast(0),
        sourceInUs = 0,
        sourceOutUs = durationUs.coerceIn(MIN_CLIP_US, MAX_STILL_US),
        graphic = spec,
    )

    /**
     * Puts the channel's look on the whole film: its logo over every second in the chosen corner, and
     * its font and colours on every caption that is not Quran text. Running it again replaces the old logo.
     */
    fun applyBrand(project: Project, kit: BrandKit): EditResult {
        if (project.mainTrack.clips.isEmpty()) return reject(RejectReason.NO_CHANGE)
        var result = project.copy(
            tracks = project.tracks.map { track ->
                if (track.type == TrackType.OVERLAY) track.copy(clips = track.clips.filterNot { it.id.startsWith(BRAND_LOGO_ID) }) else track
            },
        ).withoutEmptyExtraTracks()
        if (kit.restyleCaptions) {
            result = result.copy(
                tracks = result.tracks.map { track ->
                    if (track.type != TrackType.TEXT || track.locked) {
                        track
                    } else {
                        track.copy(
                            clips = track.clips.map { clip ->
                                val style = clip.textStyle
                                if (style == null || clip.verse != null) clip
                                else clip.copy(textStyle = style.copy(font = kit.font, colorArgb = kit.textArgb, speakerArgb = kit.accentArgb))
                            },
                        )
                    }
                },
            )
        }
        val logo = kit.logo ?: return success(result, null)
        if (logo.kind != MediaKind.IMAGE) return reject(RejectReason.WRONG_KIND)
        val length = result.durationUs.coerceIn(MIN_CLIP_US, MAX_STILL_US)
        val clip = Clip(
            id = BRAND_LOGO_ID + newId(),
            startUs = 0,
            sourceInUs = 0,
            sourceOutUs = length,
            media = logo,
            volumePercent = 0,
            transform = kit.corner.transform(kit.sizePercent, kit.opacityPercent),
        )
        return placeOnFreeTrack(result, clip, TrackType.OVERLAY)
    }

    private fun placeOnFreeTrack(project: Project, clip: Clip, type: TrackType): EditResult {
        val existing = project.tracks.firstOrNull { track ->
            track.type == type && !track.locked && track.clips.none { overlaps(it, clip) }
        }
        val updated = if (existing != null) {
            project.withTrack(existing.copy(clips = (existing.clips + clip).sortedBy { it.startUs }))
        } else {
            project.copy(tracks = project.tracks + Track(newId(), type, listOf(clip)))
        }
        return success(updated, clip.id)
    }

    // endregion

    // region moving

    fun moveMainClip(project: Project, clipId: String, toIndex: Int): EditResult {
        val main = project.mainTrack
        if (main.locked) return reject(RejectReason.TRACK_LOCKED)
        val from = main.clips.indexOfFirst { it.id == clipId }
        if (from < 0) return reject(RejectReason.NOT_FOUND)
        val to = toIndex.coerceIn(0, main.clips.lastIndex)
        if (from == to) return reject(RejectReason.NO_CHANGE)
        val clips = main.clips.toMutableList()
        clips.add(to, clips.removeAt(from))
        return success(project.withTrack(main.copy(clips = ripple(clips))), clipId)
    }

    /** Moves a clip on a free track to the legal position nearest to [newStartUs]. */
    fun moveClip(project: Project, clipId: String, newStartUs: Long): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.id == MAIN_TRACK_ID) return reject(RejectReason.WRONG_KIND)
        if (track.locked) return reject(RejectReason.TRACK_LOCKED)
        val others = track.clips.filter { it.id != clipId }
        val target = nearestFreeStart(others, newStartUs.coerceAtLeast(0), clip.durationUs)
        if (target == clip.startUs) return reject(RejectReason.NO_CHANGE)
        val clips = (others + clip.copy(startUs = target)).sortedBy { it.startUs }
        return success(project.withTrack(track.copy(clips = clips)), clipId)
    }

    private fun nearestFreeStart(others: List<Clip>, wanted: Long, duration: Long): Long {
        val sorted = others.sortedBy { it.startUs }
        var best: Long? = null
        var gapStart = 0L
        fun consider(from: Long, until: Long) {
            if (until - from < duration) return
            val candidate = wanted.coerceIn(from, until - duration)
            val current = best
            if (current == null || distance(candidate, wanted) < distance(current, wanted)) best = candidate
        }
        for (other in sorted) {
            consider(gapStart, other.startUs)
            gapStart = maxOf(gapStart, other.endUs)
        }
        consider(gapStart, Long.MAX_VALUE / 4)
        return best ?: gapStart
    }

    // endregion

    // region trimming

    /** Positive [deltaUs] removes material from the start; negative reveals more. */
    fun trimStart(project: Project, clipId: String, deltaUs: Long): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.locked) return reject(RejectReason.TRACK_LOCKED)
        val isMain = track.id == MAIN_TRACK_ID

        val maxShrink = clip.durationUs - MIN_CLIP_US
        var maxGrow = if (clip.isStill) {
            MAX_STILL_US - clip.durationUs
        } else {
            ClipSpeed.onTimeline(clip.sourceInUs, clip.speedPercent)
        }
        if (!isMain) {
            val previousEnd = track.clips.filter { it.id != clipId && it.endUs <= clip.startUs }
                .maxOfOrNull { it.endUs } ?: 0L
            maxGrow = minOf(maxGrow, clip.startUs - previousEnd)
        }
        val delta = deltaUs.coerceIn(-maxGrow.coerceAtLeast(0), maxShrink.coerceAtLeast(0))
        if (delta == 0L) return reject(RejectReason.NO_CHANGE)

        val trimmed = if (clip.isStill) {
            clip.copy(
                sourceOutUs = clip.sourceOutUs - delta,
                startUs = clip.startUs + delta,
                tactic = clip.tactic?.let { TacticEditing.shiftKeys(it, -delta) },
            )
        } else {
            // The end stays where it is on the timeline, whatever the speed rounds to.
            val newIn = if (delta > 0 && clip.speedCurve != SpeedCurve.NONE) {
                clip.sourceAt(delta)
            } else {
                (clip.sourceInUs + ClipSpeed.inSource(delta, clip.speedPercent)).coerceAtLeast(0)
            }
            val moved = clip.copy(sourceInUs = newIn)
            moved.copy(startUs = clip.endUs - moved.durationUs)
        }.let { it.copy(volumePoints = clip.volumePoints.shiftedBy(clip.startUs - it.startUs)) }.clampFades()
        return success(project.withClipReplaced(track, trimmed), clipId)
    }

    /** Positive [deltaUs] lengthens the clip at its end; negative shortens it. */
    fun trimEnd(project: Project, clipId: String, deltaUs: Long): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.locked) return reject(RejectReason.TRACK_LOCKED)

        val maxShrink = clip.durationUs - MIN_CLIP_US
        var maxGrow = if (clip.isStill) {
            MAX_STILL_US - clip.durationUs
        } else {
            ClipSpeed.onTimeline(clip.media!!.durationUs - clip.sourceOutUs, clip.speedPercent)
        }
        if (track.id != MAIN_TRACK_ID) {
            val nextStart = track.clips.filter { it.id != clipId && it.startUs >= clip.endUs }
                .minOfOrNull { it.startUs }
            if (nextStart != null) maxGrow = minOf(maxGrow, nextStart - clip.endUs)
        }
        val delta = deltaUs.coerceIn(-maxShrink.coerceAtLeast(0), maxGrow.coerceAtLeast(0))
        if (delta == 0L) return reject(RejectReason.NO_CHANGE)
        val source = when {
            clip.isStill -> delta
            delta < 0 && clip.speedCurve != SpeedCurve.NONE -> clip.sourceAt(clip.durationUs + delta) - clip.sourceOutUs
            else -> ClipSpeed.inSource(delta, clip.speedPercent)
        }
        val trimmed = clip.copy(sourceOutUs = clip.sourceOutUs + source).clampFades()
        return success(project.withClipReplaced(track, trimmed), clipId)
    }

    // endregion

    // region split, delete, duplicate, replace

    fun split(project: Project, clipId: String, atUs: Long): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.locked) return reject(RejectReason.TRACK_LOCKED)
        val offset = atUs - clip.startUs
        if (offset < MIN_CLIP_US || clip.durationUs - offset < MIN_CLIP_US) {
            return reject(RejectReason.TOO_SHORT)
        }
        var left: Clip
        var right: Clip
        if (clip.isStill) {
            left = clip.copy(sourceOutUs = clip.sourceInUs + offset, fadeOutUs = 0)
            right = clip.shiftPinned(-(clip.sourceInUs + offset)).copy(
                id = newId(), startUs = atUs,
                sourceInUs = 0, sourceOutUs = clip.durationUs - offset, fadeInUs = 0,
            )
        } else {
            val cut = clip.sourceAt(offset)
            left = clip.copy(sourceOutUs = cut, fadeOutUs = 0)
            right = clip.copy(id = newId(), startUs = atUs, sourceInUs = cut, fadeInUs = 0)
        }
        // The arrival stays with the first half and the departure with the second.
        left = left.copy(
            motion = left.motion.copy(exit = EdgeMotion.NONE),
            tactic = left.tactic?.let { it.copy(motion = it.motion.copy(exit = TacticExit.NONE)) },
        )
        right = right.copy(
            volumePoints = clip.volumePoints.shiftedBy(-offset),
            motion = right.motion.copy(enter = EdgeMotion.NONE),
            transition = TransitionSpec(),
            tactic = right.tactic?.let { it.copy(motion = it.motion.copy(enter = TacticEnter.NONE, delayUs = 0)) },
        )
        val clips = track.clips.toMutableList()
        val index = clips.indexOfFirst { it.id == clipId }
        clips[index] = left.clampFades()
        clips.add(index + 1, right.clampFades())
        return success(project.withTrack(track.copy(clips = arrange(track, clips))), right.id)
    }

    /** Splits one clip at every moment of [atUs] on the film; moments it cannot split at are skipped. */
    fun splitAll(project: Project, clipId: String, atUs: List<Long>): EditResult {
        var current = project
        var done = 0
        // From the last cut back, so the clip being split keeps its id and the earlier cuts stay inside it.
        for (at in atUs.distinct().sortedDescending()) {
            val result = split(current, clipId, at)
            if (result is EditResult.Success) {
                current = result.project
                done++
            }
        }
        return if (done == 0) reject(RejectReason.TOO_SHORT) else success(current, clipId)
    }

    /** The main track always closes the hole. On free tracks only when [rippleEnabled]. */
    fun delete(project: Project, clipId: String, rippleEnabled: Boolean = false): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.locked) return reject(RejectReason.TRACK_LOCKED)
        var clips = track.clips.filter { it.id != clipId }
        if (track.id != MAIN_TRACK_ID && rippleEnabled) {
            clips = clips.map {
                if (it.startUs >= clip.endUs) it.copy(startUs = it.startUs - clip.durationUs) else it
            }
        }
        val updated = project.withTrack(track.copy(clips = arrange(track, clips)))
        return success(updated.withoutEmptyExtraTracks(), null)
    }

    fun duplicate(project: Project, clipId: String): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.locked) return reject(RejectReason.TRACK_LOCKED)
        val copy = clip.copy(id = newId())
        if (track.type == TrackType.TACTIC) return duplicateLayer(project, track, copy)
        return if (track.id == MAIN_TRACK_ID) {
            val clips = track.clips.toMutableList()
            clips.add(clips.indexOfFirst { it.id == clipId } + 1, copy)
            success(project.withTrack(track.copy(clips = ripple(clips))), copy.id)
        } else {
            val start = nextFreeStart(track.clips, clip.endUs, clip.durationUs)
            val clips = (track.clips + copy.copy(startUs = start)).sortedBy { it.startUs }
            success(project.withTrack(track.copy(clips = clips)), copy.id)
        }
    }

    private fun nextFreeStart(clips: List<Clip>, from: Long, duration: Long): Long {
        var position = from
        for (clip in clips.sortedBy { it.startUs }) {
            if (clip.endUs <= position) continue
            if (clip.startUs - position >= duration) break
            position = clip.endUs
        }
        return position
    }

    /** Swaps the media of a clip, keeping its length when the new source is long enough. */
    fun replace(project: Project, clipId: String, media: MediaRef): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.locked) return reject(RejectReason.TRACK_LOCKED)
        if (clip.isText || clip.isGraphic) return reject(RejectReason.WRONG_KIND)
        val accepted = if (track.type == TrackType.VIDEO) {
            media.kind != MediaKind.AUDIO
        } else {
            media.kind == MediaKind.AUDIO || media.hasAudio
        }
        if (!accepted) return reject(RejectReason.WRONG_KIND)
        val still = media.kind == MediaKind.IMAGE
        if (!still && media.durationUs < MIN_CLIP_US) return reject(RejectReason.TOO_SHORT)
        // A picture has no speed; a video keeps the clip's speed and as much of its length as it can.
        val speed = if (still) ClipSpeed.NORMAL else clip.speedPercent
        val length = if (still) clip.durationUs else minOf(clip.sourceSpanUs, media.durationUs)
        val replaced = clip.shiftPinned(-clip.sourceInUs)
            .copy(media = media, sourceInUs = 0, sourceOutUs = length, speedPercent = speed)
            .clampFades()
        return success(project.withClipReplaced(track, replaced), clipId)
    }

    // endregion

    /**
     * Plays a video of the video track faster or slower. The clip keeps the same part of its source,
     * so its place on the timeline grows or shrinks, and the clips after it move.
     */
    fun setSpeed(project: Project, clipId: String, percent: Int, keepPitch: Boolean): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.locked) return reject(RejectReason.TRACK_LOCKED)
        if (track.id != MAIN_TRACK_ID || clip.isStill) return reject(RejectReason.WRONG_KIND)
        val speed = ClipSpeed.clamp(percent)
        if (speed == clip.speedPercent && keepPitch == clip.keepPitch) return reject(RejectReason.NO_CHANGE)
        if (ClipSpeed.onTimeline(clip.sourceSpanUs, speed) < MIN_CLIP_US) return reject(RejectReason.TOO_SHORT)
        val changed = clip.copy(speedPercent = speed, keepPitch = keepPitch).clampFades()
        return success(project.withClipReplaced(track, changed), clipId)
    }

    /** Speeds up and slows down inside a video of the video track, around its own speed. */
    fun setSpeedCurve(project: Project, clipId: String, curve: SpeedCurve): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.locked) return reject(RejectReason.TRACK_LOCKED)
        if (track.id != MAIN_TRACK_ID || clip.isStill) return reject(RejectReason.WRONG_KIND)
        if (curve == clip.speedCurve) return reject(RejectReason.NO_CHANGE)
        val changed = clip.copy(speedCurve = curve)
        if (changed.durationUs < MIN_CLIP_US) return reject(RejectReason.TOO_SHORT)
        return success(project.withClipReplaced(track, changed.clampFades()), clipId)
    }

    /**
     * Holds the picture under [atUs] still for [lengthUs]: the video clip is cut there and [still],
     * a picture of that moment, goes between the two halves with the clip's own look.
     */
    fun freezeFrame(project: Project, clipId: String, atUs: Long, still: MediaRef, lengthUs: Long): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.locked) return reject(RejectReason.TRACK_LOCKED)
        if (track.id != MAIN_TRACK_ID || clip.isStill || still.kind != MediaKind.IMAGE) return reject(RejectReason.WRONG_KIND)
        if (lengthUs < MIN_CLIP_US) return reject(RejectReason.TOO_SHORT)
        val offset = atUs - clip.startUs
        if (offset < 0 || offset > clip.durationUs) return reject(RejectReason.NOT_FOUND)
        // Near an edge the picture goes before or after the clip rather than cutting off a sliver.
        val cut = offset >= MIN_CLIP_US && clip.durationUs - offset >= MIN_CLIP_US
        val base = if (cut) (split(project, clipId, atUs) as? EditResult.Success)?.project ?: return reject(RejectReason.TOO_SHORT) else project
        val main = base.mainTrack
        val index = main.clips.indexOfFirst { it.id == clipId }
        val insertAt = if (cut || offset >= clip.durationUs / 2) index + 1 else index
        val frozen = Clip(
            id = newId(), startUs = 0, sourceInUs = 0, sourceOutUs = lengthUs, media = still,
            rotationDegrees = clip.rotationDegrees, mirrored = clip.mirrored, fillFrame = clip.fillFrame,
            effects = clip.effects, color = clip.color, transform = clip.transform, label = clip.label,
        )
        val clips = main.clips.toMutableList().apply { add(insertAt, frozen) }
        return success(base.withTrack(main.copy(clips = ripple(clips))), frozen.id)
    }

    /**
     * Holds the picture under [atUs] still, as [freezeFrame] does, and lays [line] (an offside line
     * the user can then drag) over the held picture for as long as it stays.
     */
    fun offsideOnFreeze(project: Project, clipId: String, atUs: Long, still: MediaRef, lengthUs: Long, line: TacticSpec): EditResult {
        val result = freezeFrame(project, clipId, atUs, still, lengthUs)
        val frozen = result as? EditResult.Success ?: return result
        val held = frozen.project.findClip(frozen.selectedClipId ?: return frozen)?.second ?: return frozen
        return addTactic(frozen.project, line, held.startUs, held.durationUs)
    }

    /**
     * Puts a backwards copy of the clip's part of its source in its place. The copy is a new file
     * that starts where the clip ended, so the clip keeps its look but plays from its new start.
     */
    fun useReversed(project: Project, clipId: String, reversed: MediaRef): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.locked) return reject(RejectReason.TRACK_LOCKED)
        if (track.id != MAIN_TRACK_ID || clip.isStill || reversed.kind != MediaKind.VIDEO) return reject(RejectReason.WRONG_KIND)
        if (reversed.durationUs < MIN_CLIP_US) return reject(RejectReason.TOO_SHORT)
        val changed = clip.copy(
            media = reversed, sourceInUs = 0, sourceOutUs = reversed.durationUs,
            pin = emptyList(), speedCurve = SpeedCurve.NONE,
        ).clampFades()
        return success(project.withClipReplaced(track, changed), clipId)
    }

    // region compound clips

    /**
     * The selected clip of the video track and the one after it, alone and from zero, ready to be
     * made into one video; null when there is no clip after it or the track is locked.
     */
    fun compoundSource(project: Project, clipId: String): CompoundSource? {
        val main = project.mainTrack
        if (main.locked) return null
        val index = main.clips.indexOfFirst { it.id == clipId }
        if (index < 0 || index + 1 >= main.clips.size) return null
        val pair = main.clips.subList(index, index + 2)
        val clips = ripple(listOf(pair[0].copy(transition = TransitionSpec()), pair[1]))
        return CompoundSource(project.copy(tracks = listOf(main.copy(clips = clips))), pair.map { it.id })
    }

    /** Puts the one video [made] from [clipIds] in their place on the video track. */
    fun useCompound(project: Project, clipIds: List<String>, made: MediaRef): EditResult {
        val main = project.mainTrack
        if (main.locked) return reject(RejectReason.TRACK_LOCKED)
        val index = main.clips.indexOfFirst { it.id == clipIds.firstOrNull() }
        if (index < 0 || main.clips.drop(index).take(clipIds.size).map { it.id } != clipIds) {
            return reject(RejectReason.NOT_FOUND)
        }
        if (made.kind != MediaKind.VIDEO) return reject(RejectReason.WRONG_KIND)
        if (made.durationUs < MIN_CLIP_US) return reject(RejectReason.TOO_SHORT)
        val first = main.clips[index]
        val clip = Clip(
            id = newId(), startUs = first.startUs, sourceInUs = 0, sourceOutUs = made.durationUs,
            media = made, transition = first.transition,
        )
        val clips = main.clips.toMutableList().apply {
            repeat(clipIds.size) { removeAt(index) }
            add(index, clip)
        }
        return success(project.withTrack(main.copy(clips = ripple(clips))), clip.id)
    }

    // endregion

    // region looks and movement

    /**
     * Adds an effect to a clip of the video track or changes its strength; a null [intensity]
     * removes it. A new one takes its natural place in the stack.
     */
    fun setEffect(project: Project, clipId: String, effect: VisualEffect, intensity: Int?): EditResult =
        editPicture(project, clipId) { clip ->
            val present = clip.effects.firstOrNull { it.type == effect }
            val effects = when {
                intensity == null -> clip.effects.filterNot { it.type == effect }
                present != null -> clip.effects.map {
                    if (it.type == effect) it.withFixed(EffectValue.STRENGTH, intensity) else it
                }

                else -> clip.effects.toMutableList().apply {
                    val before = indexOfFirst { it.type > effect }
                    add(
                        if (before < 0) size else before,
                        ClipEffect(effect).withFixed(EffectValue.STRENGTH, intensity),
                    )
                }
            }
            clip.copy(effects = effects)
        }

    /** Replaces the settings of an effect the clip already has. */
    fun updateEffect(project: Project, clipId: String, effect: ClipEffect): EditResult =
        editPicture(project, clipId) { clip ->
            clip.copy(effects = clip.effects.map { if (it.type == effect.type) effect.held() else it })
        }

    /** Moves an effect [by] places in the order of application. */
    fun moveEffect(project: Project, clipId: String, effect: VisualEffect, by: Int): EditResult =
        editPicture(project, clipId) { clip ->
            val from = clip.effects.indexOfFirst { it.type == effect }
            if (from < 0) return@editPicture clip
            val effects = clip.effects.toMutableList()
            effects.add((from + by).coerceIn(0, effects.lastIndex), effects.removeAt(from))
            clip.copy(effects = effects)
        }

    /** Gives a clip a saved stack in place of what it has. */
    fun replaceEffects(project: Project, clipId: String, effects: List<ClipEffect>): EditResult =
        editPicture(project, clipId) { clip ->
            clip.copy(effects = effects.distinctBy { it.type }.map { it.held() })
        }

    fun clearEffects(project: Project, clipId: String): EditResult =
        editPicture(project, clipId) { it.copy(effects = emptyList()) }

    /** Takes the position settings and their keyframes from [changed]. */
    fun setTransform(project: Project, clipId: String, changed: Clip): EditResult {
        val (track, _) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.id != MAIN_TRACK_ID && track.type != TrackType.OVERLAY) return reject(RejectReason.WRONG_KIND)
        return edit(project, clipId) { it.copy(transform = changed.transform, transformKeys = changed.transformKeys) }
    }

    private fun ClipEffect.held(): ClipEffect = copy(
        intensity = intensity.coerceIn(EffectValue.STRENGTH.range),
        speedPercent = speedPercent.coerceIn(EFFECT_SPEED_RANGE),
        scalePercent = scalePercent.coerceIn(EffectValue.SCALE.range),
        opacityPercent = opacityPercent.coerceIn(EffectValue.OPACITY.range),
        angleDegrees = angleDegrees.coerceIn(EffectValue.ANGLE.range),
    )

    fun setColor(project: Project, clipId: String, color: ColorSpec): EditResult =
        editPicture(project, clipId) { it.copy(color = color) }

    /** Green screen, background removal and a shape mask on a clip of the video track. */
    fun setMatte(project: Project, clipId: String, matte: Matte): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.type == TrackType.OVERLAY) {
            // A picture in picture is drawn on its own: it takes a colour key and a shape, and what
            // they remove shows the film under it, so there is nothing to fill and no person model.
            if (clip.media == null) return reject(RejectReason.WRONG_KIND)
            if (track.locked) return reject(RejectReason.TRACK_LOCKED)
            if (matte.key == KeyMode.PERSON) return reject(RejectReason.WRONG_KIND)
            return edit(project, clipId) { it.copy(matte = matte.clamped()) }
        }
        return editPicture(project, clipId) { it.copy(matte = matte.clamped()) }
    }

    /** The path a text or graphic follows to stay on something in the video; empty to stop following. */
    fun setPin(project: Project, clipId: String, pin: List<PinPoint>): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        // A clip of the film follows with its matte's shape, so a blur or a mask stays on a face.
        val mainShape = track.id == MAIN_TRACK_ID && clip.matte.mask != MaskShape.NONE
        if (!clip.isText && !clip.isGraphic && !mainShape) return reject(RejectReason.WRONG_KIND)
        return edit(project, clipId) { it.copy(pin = Pins.clean(pin)) }
    }

    /** Movement of a clip on the video track or of a caption. */
    fun setMotion(project: Project, clipId: String, motion: MotionSpec): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.id != MAIN_TRACK_ID && !clip.isText) return reject(RejectReason.WRONG_KIND)
        if (!clip.isText && (motion.enter.textOnly || motion.exit.textOnly)) return reject(RejectReason.WRONG_KIND)
        val clamped = motion.copy(
            enterUs = motion.enterUs.coerceIn(MIN_MOTION_US, MAX_MOTION_US),
            exitUs = motion.exitUs.coerceIn(MIN_MOTION_US, MAX_MOTION_US),
            loopPercent = motion.loopPercent.coerceIn(1, 100),
        )
        return edit(project, clipId) { it.copy(motion = clamped) }
    }

    /** The first clip has nothing to change from. */
    fun setTransition(project: Project, clipId: String, transition: TransitionSpec): EditResult {
        if (project.mainTrack.clips.indexOfFirst { it.id == clipId } == 0) return reject(RejectReason.WRONG_KIND)
        val clamped = transition.copy(
            durationUs = transition.durationUs.coerceIn(MIN_TRANSITION_US, MAX_TRANSITION_US),
        )
        return editPicture(project, clipId) { it.copy(transition = clamped) }
    }

    /** Gives every clip of the video track the chosen part of the look of [sourceClipId]. */
    fun applyToAll(project: Project, sourceClipId: String, part: LookPart): EditResult {
        val main = project.mainTrack
        if (main.locked) return reject(RejectReason.TRACK_LOCKED)
        val source = main.clips.firstOrNull { it.id == sourceClipId } ?: return reject(RejectReason.NOT_FOUND)
        val clips = main.clips.mapIndexed { index, clip ->
            // Moments are copied relative to the start of each clip.
            val offset = clip.sourceInUs - source.sourceInUs
            when (part) {
                LookPart.EFFECTS -> clip.copy(effects = source.effects.map { it.shifted(offset) })
                LookPart.COLOR -> clip.copy(color = source.color)
                LookPart.MOTION -> clip.copy(
                    motion = source.motion,
                    transform = source.transform,
                    transformKeys = source.transformKeys.mapValues { Keyframes.shift(it.value, offset) },
                )
                LookPart.TRANSITION -> if (index == 0) clip else clip.copy(transition = source.transition)
            }
        }
        if (clips == main.clips) return reject(RejectReason.NO_CHANGE)
        return success(project.withTrack(main.copy(clips = clips)), sourceClipId)
    }

    /** Gives every caption the style and movement of [sourceClipId]; their words stay their own. */
    fun applyCaptionStyleToAll(project: Project, sourceClipId: String): EditResult {
        val source = project.findClip(sourceClipId)?.second ?: return reject(RejectReason.NOT_FOUND)
        if (!source.isText) return reject(RejectReason.WRONG_KIND)
        val tracks = project.tracks.map { track ->
            if (track.type != TrackType.TEXT || track.locked) {
                track
            } else {
                track.copy(clips = track.clips.map { restyled(it, source) })
            }
        }
        if (tracks == project.tracks) return reject(RejectReason.NO_CHANGE)
        return success(project.copy(tracks = tracks), sourceClipId)
    }

    /**
     * Types [clipId]'s text in letter by letter, at a quick typist's pace, and puts the sound of the
     * keys, [typing], on a free sound track under it. Quran text keeps its own entrance.
     */
    fun typewriter(project: Project, clipId: String, typing: MediaRef?): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (!clip.isText || clip.text.isNullOrEmpty()) return reject(RejectReason.WRONG_KIND)
        if (clip.verse != null) return reject(RejectReason.SCRIPTURE)
        if (track.locked) return reject(RejectReason.TRACK_LOCKED)
        val typingUs = minOf(TypedLetters.durationUs(clip.text), maxOf(MIN_MOTION_US, clip.durationUs - MIN_MOTION_US))
        val typed = clip.copy(motion = clip.motion.copy(enter = EdgeMotion.TYPEWRITER, enterUs = typingUs))
        var next = project.withClipReplaced(track, typed)
        if (typing != null) {
            val length = minOf(typing.durationUs, typingUs + TYPING_TAIL_US)
            val sound = Clip(
                id = newId(),
                startUs = clip.startUs,
                sourceInUs = 0,
                sourceOutUs = length,
                media = typing,
                volumePercent = 60,
            )
            val placed = placeOnFreeTrack(next, sound, TrackType.SFX)
            if (placed is EditResult.Success) next = placed.project
        }
        return success(next, clipId)
    }

    /**
     * Gives every ordinary text the font and colours of [sourceClipId], and nothing else: each keeps
     * its own size, place, background and motion. Quran text is left as it is.
     */
    fun applyFontAndColorToAll(project: Project, sourceClipId: String): EditResult {
        val source = project.findClip(sourceClipId)?.second ?: return reject(RejectReason.NOT_FOUND)
        if (!source.isText) return reject(RejectReason.WRONG_KIND)
        val style = source.textStyle ?: return reject(RejectReason.NO_CHANGE)
        val tracks = project.tracks.map { track ->
            if (track.type != TrackType.TEXT || track.locked) {
                track
            } else {
                track.copy(
                    clips = track.clips.map { clip ->
                        val own = clip.textStyle
                        if (clip.verse != null || own == null) {
                            clip
                        } else {
                            clip.copy(
                                textStyle = own.copy(
                                    font = style.font,
                                    bold = style.bold,
                                    colorArgb = style.colorArgb,
                                    gradientArgb = style.gradientArgb,
                                    gradientVertical = style.gradientVertical,
                                    strokeColorArgb = style.strokeColorArgb,
                                    strokePermille = style.strokePermille,
                                ),
                            )
                        }
                    },
                )
            }
        }
        if (tracks == project.tracks) return reject(RejectReason.NO_CHANGE)
        return success(project.copy(tracks = tracks), sourceClipId)
    }

    /**
     * Gives [clip] the look of [source]. Ayat only take the look of an ayah, and each keeps its own
     * size, which was chosen so that it fits the frame; ordinary captions only take ordinary looks.
     */
    private fun restyled(clip: Clip, source: Clip): Clip {
        if ((clip.verse == null) != (source.verse == null)) return clip
        val style = source.textStyle
        val own = clip.textStyle
        val applied = if (clip.verse != null && style != null && own != null) {
            style.copy(sizePermille = own.sizePermille)
        } else {
            style
        }
        return clip.copy(textStyle = applied, motion = source.motion)
    }

    // endregion

    /**
     * Gives the clips in [targetIds] the chosen parts of the look of [source], a clip copied
     * earlier, maybe from another project. Only video-track clips take a look.
     */
    fun pasteLook(project: Project, source: Clip, targetIds: Collection<String>, parts: Set<LookPart>): EditResult {
        val main = project.mainTrack
        if (main.locked) return reject(RejectReason.TRACK_LOCKED)
        if (parts.isEmpty()) return reject(RejectReason.NO_CHANGE)
        val ids = targetIds.toSet()
        if (main.clips.none { it.id in ids }) return reject(RejectReason.NOT_FOUND)
        val clips = main.clips.mapIndexed { index, clip ->
            if (clip.id !in ids) return@mapIndexed clip
            val offset = clip.sourceInUs - source.sourceInUs
            var changed = clip
            if (LookPart.EFFECTS in parts) changed = changed.copy(effects = source.effects.map { it.shifted(offset) })
            if (LookPart.COLOR in parts) changed = changed.copy(color = source.color)
            if (LookPart.MOTION in parts) {
                changed = changed.copy(
                    motion = source.motion,
                    transform = source.transform,
                    transformKeys = source.transformKeys.mapValues { Keyframes.shift(it.value, offset) },
                )
            }
            if (LookPart.TRANSITION in parts && index > 0) changed = changed.copy(transition = source.transition)
            changed
        }
        if (clips == main.clips) return reject(RejectReason.NO_CHANGE)
        return success(project.withTrack(main.copy(clips = clips)), targetIds.firstOrNull())
    }

    /** Puts colour mark [label] (0 removes it) on every clip in [clipIds] on unlocked tracks. */
    fun setLabel(project: Project, clipIds: Collection<String>, label: Int): EditResult {
        val ids = clipIds.toSet()
        val value = label.coerceIn(0, CLIP_LABELS)
        val tracks = project.tracks.map { track ->
            if (track.locked) track else track.copy(clips = track.clips.map { if (it.id in ids) it.copy(label = value) else it })
        }
        if (tracks == project.tracks) return reject(RejectReason.NO_CHANGE)
        return success(project.copy(tracks = tracks), clipIds.firstOrNull())
    }

    /** Deletes every clip in [clipIds] at once; locked tracks keep theirs. */
    fun deleteMany(project: Project, clipIds: Collection<String>): EditResult {
        val ids = clipIds.toSet()
        val tracks = project.tracks.map { track ->
            if (track.locked) track else track.copy(clips = arrange(track, track.clips.filter { it.id !in ids }))
        }
        if (tracks == project.tracks) return reject(RejectReason.NO_CHANGE)
        return success(project.copy(tracks = tracks).withoutEmptyExtraTracks(), null)
    }

    /** Moves every clip in [clipIds] that sits on a free track by [deltaUs], keeping them apart. */
    fun moveMany(project: Project, clipIds: Collection<String>, deltaUs: Long): EditResult {
        if (deltaUs == 0L) return reject(RejectReason.NO_CHANGE)
        val ids = clipIds.toSet()
        var result = project
        val moving = project.tracks.filter { it.id != MAIN_TRACK_ID && !it.locked }.flatMap { t -> t.clips.filter { it.id in ids } }
        if (moving.isEmpty()) return reject(RejectReason.WRONG_KIND)
        val shift = if (deltaUs < 0) maxOf(deltaUs, -moving.minOf { it.startUs }) else deltaUs
        if (shift == 0L) return reject(RejectReason.NO_CHANGE)
        val tracks = result.tracks.map { track ->
            if (track.id == MAIN_TRACK_ID || track.locked) return@map track
            val moved = track.clips.map { if (it.id in ids) it.copy(startUs = it.startUs + shift) else it }.sortedBy { it.startUs }
            val clash = moved.zipWithNext().any { (a, b) -> overlaps(a, b) }
            if (clash) return reject(RejectReason.NO_CHANGE) else track.copy(clips = moved)
        }
        result = result.copy(tracks = tracks)
        return success(result, clipIds.firstOrNull())
    }

    /**
     * Gives the sound of a video-track clip its own clip on a voice track, at the same place,
     * and silences the video, so the two can be trimmed and moved apart.
     */
    fun detachAudio(project: Project, clipId: String): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.id != MAIN_TRACK_ID) return reject(RejectReason.WRONG_KIND)
        if (track.locked) return reject(RejectReason.TRACK_LOCKED)
        val media = clip.media ?: return reject(RejectReason.WRONG_KIND)
        if (media.kind != MediaKind.VIDEO || !media.hasAudio || clip.volumePercent == 0) return reject(RejectReason.WRONG_KIND)
        if (clip.speedPercent != ClipSpeed.NORMAL) return reject(RejectReason.WRONG_KIND)
        val sound = Clip(
            id = newId(),
            startUs = clip.startUs,
            sourceInUs = clip.sourceInUs,
            sourceOutUs = clip.sourceOutUs,
            media = media,
            volumePercent = clip.volumePercent,
            fadeInUs = clip.fadeInUs,
            fadeOutUs = clip.fadeOutUs,
        )
        val silent = project.withClipReplaced(track, clip.copy(volumePercent = 0, fadeInUs = 0, fadeOutUs = 0))
        return placeOnFreeTrack(silent, sound, TrackType.VOICE)
    }

    /**
     * Adds a very short fade in and out of the sound of every video-track clip that has none,
     * so that cuts do not click.
     */
    fun smoothAudioCuts(project: Project, fadeUs: Long = SMOOTH_CUT_US): EditResult {
        val main = project.mainTrack
        if (main.locked) return reject(RejectReason.TRACK_LOCKED)
        val clips = main.clips.map { clip ->
            if (clip.media?.hasAudio != true) return@map clip
            clip.copy(
                fadeInUs = if (clip.fadeInUs == 0L) fadeUs else clip.fadeInUs,
                fadeOutUs = if (clip.fadeOutUs == 0L) fadeUs else clip.fadeOutUs,
            ).clampFades()
        }
        if (clips == main.clips) return reject(RejectReason.NO_CHANGE)
        return success(project.withTrack(main.copy(clips = clips)), null)
    }

    // region properties

    fun setVolume(project: Project, clipId: String, percent: Int): EditResult =
        edit(project, clipId) { it.copy(volumePercent = percent.coerceIn(0, MAX_VOLUME_PERCENT)) }

    fun setFades(project: Project, clipId: String, fadeInUs: Long, fadeOutUs: Long): EditResult =
        edit(project, clipId) {
            it.copy(fadeInUs = fadeInUs.coerceAtLeast(0), fadeOutUs = fadeOutUs.coerceAtLeast(0)).clampFades()
        }

    /**
     * Fades the sound out and in again over a few hundredths of a second wherever two clips with sound
     * meet on one track, so that a cut does not click. Clips already fading longer keep their fade.
     */
    fun smoothSoundCuts(project: Project, fadeUs: Long = CROSSFADE_CUT_US): EditResult {
        var changed = 0
        val tracks = project.tracks.map { track ->
            if (track.locked || track.type !in SOUND_TRACKS) return@map track
            val clips = track.clips.sortedBy { it.startUs }.toMutableList()
            for (i in 0 until clips.size - 1) {
                val left = clips[i]
                val right = clips[i + 1]
                if (!left.hasSound || !right.hasSound) continue
                if (kotlin.math.abs(right.startUs - left.endUs) > CUT_TOUCH_US) continue
                if (left.fadeOutUs < fadeUs) {
                    clips[i] = left.copy(fadeOutUs = fadeUs).clampFades()
                    changed++
                }
                if (right.fadeInUs < fadeUs) {
                    clips[i + 1] = clips[i + 1].copy(fadeInUs = fadeUs).clampFades()
                    changed++
                }
            }
            track.copy(clips = clips)
        }
        if (changed == 0) return reject(RejectReason.NO_CHANGE)
        return success(project.copy(tracks = tracks), null)
    }

    private val Clip.hasSound: Boolean
        get() = media != null && !isStill && volumePercent > 0 && (media.kind == MediaKind.AUDIO || media.hasAudio)

    /** Tone, voice effect, left and right, noise reduction and ducking of a clip's sound. */
    fun setAudioFx(project: Project, clipId: String, audio: AudioFx): EditResult {
        val (_, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (clip.media == null || clip.isStill) return reject(RejectReason.WRONG_KIND)
        return edit(project, clipId) { it.copy(audio = audio.clamped()) }
    }

    /**
     * Takes the stretches [cuts] (in source time) out of a clip and closes the gaps, so the clip becomes
     * several clips one after another. Used to remove silences and filler words.
     */
    fun cutOutRanges(project: Project, clipId: String, cuts: List<Pair<Long, Long>>): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.locked) return reject(RejectReason.TRACK_LOCKED)
        if (clip.media == null || clip.isStill) return reject(RejectReason.WRONG_KIND)
        val parts = SoundAnalysis.keep(clip.sourceInUs, clip.sourceOutUs, cuts, MIN_CLIP_US)
        if (parts.isEmpty()) return reject(RejectReason.TOO_SHORT)
        if (parts.size == 1 && parts[0] == clip.sourceInUs to clip.sourceOutUs) return reject(RejectReason.NO_CHANGE)
        var start = clip.startUs
        val pieces = parts.mapIndexed { i, (a, b) ->
            val piece = clip.copy(
                id = if (i == 0) clip.id else newId(),
                startUs = start,
                sourceInUs = a,
                sourceOutUs = b,
                speedCurve = SpeedCurve.NONE,
                fadeInUs = if (i == 0) clip.fadeInUs else SMOOTH_CUT_US,
                fadeOutUs = if (i == parts.lastIndex) clip.fadeOutUs else SMOOTH_CUT_US,
                transition = if (i == 0) clip.transition else TransitionSpec(),
                motion = clip.motion.copy(
                    enter = if (i == 0) clip.motion.enter else EdgeMotion.NONE,
                    exit = if (i == parts.lastIndex) clip.motion.exit else EdgeMotion.NONE,
                ),
                audio = clip.audio.copy(ducks = emptyList()),
            ).clampFades()
            start += piece.durationUs
            piece
        }
        val clips = track.clips.toMutableList()
        val index = clips.indexOfFirst { it.id == clipId }
        clips.removeAt(index)
        clips.addAll(index, pieces)
        return success(project.withTrack(track.copy(clips = arrange(track, clips))), clip.id)
    }

    /**
     * Makes every music clip quieter by [percent] wherever someone talks. [speech] gives, for each clip
     * that carries speech, where in its source the talking is.
     */
    fun duckMusic(
        project: Project,
        speech: Map<String, List<Pair<Long, Long>>>,
        percent: Int,
        targets: Set<TrackType> = setOf(TrackType.MUSIC),
        only: (Clip) -> Boolean = { true },
    ): EditResult {
        val talk = mutableListOf<Pair<Long, Long>>()
        for ((clipId, ranges) in speech) {
            val (track, clip) = project.findClip(clipId) ?: continue
            if (track.muted || track.type in targets) continue
            for ((a, b) in ranges) {
                val s = a.coerceIn(clip.sourceInUs, clip.sourceOutUs)
                val e = b.coerceIn(clip.sourceInUs, clip.sourceOutUs)
                if (e <= s) continue
                talk += clip.startUs + ClipSpeed.onTimeline(s - clip.sourceInUs, clip.speedPercent) to
                    clip.startUs + ClipSpeed.onTimeline(e - clip.sourceInUs, clip.speedPercent)
            }
        }
        val merged = talk.sortedBy { it.first }.fold(mutableListOf<Pair<Long, Long>>()) { acc, r ->
            val last = acc.lastOrNull()
            if (last != null && r.first <= last.second + 300_000) acc[acc.size - 1] = last.first to maxOf(last.second, r.second)
            else acc += r
            acc
        }
        var changed = false
        val tracks = project.tracks.map { track ->
            if (track.type !in targets || track.locked) return@map track
            track.copy(
                clips = track.clips.map { clip ->
                    if (!only(clip)) return@map clip
                    val ducks = merged.mapNotNull { (a, b) ->
                        val s = (a - clip.startUs).coerceIn(0, clip.durationUs)
                        val e = (b - clip.startUs).coerceIn(0, clip.durationUs)
                        if (e > s) listOf(s, e) else null
                    }.flatten()
                    val audio = clip.audio.copy(ducks = ducks, duckPercent = if (ducks.isEmpty()) 0 else percent).clamped()
                    if (audio != clip.audio) changed = true
                    clip.copy(audio = audio)
                },
            )
        }
        if (!changed) return reject(RejectReason.NO_CHANGE)
        return success(project.copy(tracks = tracks), null)
    }

    /**
     * Puts the stands sounds on effect tracks: each [CrowdPlacement] with the file it plays, cut to
     * its length, at its level and with its fades.
     */
    fun addCrowd(project: Project, items: List<Pair<MediaRef, CrowdPlacement>>): EditResult {
        var current = project
        var first: String? = null
        for ((media, place) in items) {
            if (media.durationUs < MIN_CLIP_US) continue
            val length = place.lengthUs.coerceIn(MIN_CLIP_US, media.durationUs)
            val clip = Clip(
                id = newId(),
                startUs = place.atUs.coerceAtLeast(0),
                sourceInUs = 0,
                sourceOutUs = length,
                media = media,
                volumePercent = place.volumePercent.coerceIn(0, MAX_VOLUME_PERCENT),
                fadeInUs = place.fadeInUs.coerceIn(0, length / 2),
                fadeOutUs = place.fadeOutUs.coerceIn(0, length / 2),
            )
            current = (placeOnFreeTrack(current, clip, TrackType.SFX) as EditResult.Success).project
            if (first == null) first = clip.id
        }
        if (first == null) return reject(RejectReason.NO_CHANGE)
        return success(current, first)
    }

    /** Takes off every clip of an unlocked effect track that [test] picks, and the tracks left empty. */
    fun removeSfxWhere(project: Project, test: (Clip) -> Boolean): EditResult {
        var changed = false
        val tracks = project.tracks.mapNotNull { track ->
            if (track.type != TrackType.SFX || track.locked) return@mapNotNull track
            val kept = track.clips.filterNot(test)
            if (kept.size == track.clips.size) return@mapNotNull track
            changed = true
            if (kept.isEmpty()) null else track.copy(clips = kept)
        }
        if (!changed) return reject(RejectReason.NO_CHANGE)
        return success(project.copy(tracks = tracks), null)
    }

    /**
     * Makes a music clip end with the film: cut short with a fade when it is longer, repeated when it
     * is shorter, with the last copy cut and faded.
     */
    fun fitMusicToFilm(project: Project, clipId: String, fadeUs: Long = 2_000_000): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.locked) return reject(RejectReason.TRACK_LOCKED)
        if (!track.type.isAudio || clip.media == null) return reject(RejectReason.WRONG_KIND)
        val filmEnd = project.durationUs
        val need = filmEnd - clip.startUs
        if (need < MIN_CLIP_US) return reject(RejectReason.TOO_SHORT)
        val others = track.clips.filter { it.id != clipId && it.startUs >= clip.startUs && it.startUs < filmEnd }
        if (others.isNotEmpty()) return reject(RejectReason.NO_CHANGE)
        val copies = mutableListOf<Clip>()
        var start = clip.startUs
        var first = true
        while (start < filmEnd) {
            val left = filmEnd - start
            val full = clip.copy(id = if (first) clip.id else newId(), startUs = start, fadeOutUs = 0)
            val piece = if (full.durationUs <= left) full else {
                full.copy(sourceOutUs = full.sourceInUs + ClipSpeed.inSource(left, full.speedPercent))
            }
            if (piece.durationUs < MIN_CLIP_US) break
            copies += piece.copy(fadeInUs = if (first) clip.fadeInUs else SMOOTH_CUT_US)
            start += piece.durationUs
            first = false
            if (copies.size > 200) break
        }
        if (copies.isEmpty()) return reject(RejectReason.TOO_SHORT)
        copies[copies.lastIndex] = copies.last().copy(fadeOutUs = fadeUs).clampFades()
        val clips = track.clips.filter { it.id != clipId } + copies
        return success(project.withTrack(track.copy(clips = arrange(track, clips))), clip.id)
    }

    fun rotate(project: Project, clipId: String): EditResult =
        edit(project, clipId) { it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) }

    fun toggleMirror(project: Project, clipId: String): EditResult =
        edit(project, clipId) { it.copy(mirrored = !it.mirrored) }

    fun setFill(project: Project, clipId: String, fill: Boolean): EditResult =
        editPicture(project, clipId) { it.copy(fillFrame = fill) }

    fun updateText(project: Project, clipId: String, text: String, style: TextStyleSpec): EditResult {
        val (_, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (!clip.isText) return reject(RejectReason.WRONG_KIND)
        if (text.isBlank()) return reject(RejectReason.NO_CHANGE)
        if (clip.verse != null && (text != clip.text || style.font !in QuranFonts.ids)) {
            return reject(RejectReason.SCRIPTURE)
        }
        return edit(project, clipId) { it.copy(text = text, textStyle = style) }
    }

    fun setTrackMuted(project: Project, trackId: String, muted: Boolean): EditResult {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return reject(RejectReason.NOT_FOUND)
        if (track.muted == muted) return reject(RejectReason.NO_CHANGE)
        return success(project.withTrack(track.copy(muted = muted)), null)
    }

    fun setTrackLocked(project: Project, trackId: String, locked: Boolean): EditResult {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return reject(RejectReason.NOT_FOUND)
        if (track.locked == locked) return reject(RejectReason.NO_CHANGE)
        return success(project.withTrack(track.copy(locked = locked)), null)
    }

    // region markers, notes and three-point editing

    /** Puts a marker at [atUs], or takes away the one within [nearUs] of it. */
    fun toggleMarker(project: Project, atUs: Long, nearUs: Long): EditResult {
        val at = atUs.coerceAtLeast(0)
        val near = project.markers.firstOrNull { kotlin.math.abs(it - at) <= nearUs }
        val markers = if (near != null) project.markers - near else (project.markers + at).sorted()
        if (markers.size > ProjectLimits.MAX_MARKERS) return reject(RejectReason.NO_CHANGE)
        return success(project.copy(markers = markers), null)
    }

    /** Replaces the markers, for example with the beats of the music. */
    fun setMarkers(project: Project, markers: List<Long>): EditResult {
        val clean = markers.filter { it >= 0 }.distinct().sorted().take(ProjectLimits.MAX_MARKERS)
        if (clean == project.markers) return reject(RejectReason.NO_CHANGE)
        return success(project.copy(markers = clean), null)
    }

    fun setNotes(project: Project, notes: String, storyboard: List<StoryShot>): EditResult {
        val text = notes.take(ProjectLimits.MAX_NOTES)
        val shots = storyboard.map { it.copy(text = it.text.take(ProjectLimits.MAX_NOTES)) }
            .take(ProjectLimits.MAX_SHOTS)
        if (text == project.notes && shots == project.storyboard) return reject(RejectReason.NO_CHANGE)
        return success(project.copy(notes = text, storyboard = shots), null)
    }

    /**
     * Three-point edit: the part of [media] from [inUs] to [outUs] goes into the video track at
     * [atUs]. A clip under that moment is cut there, and everything after moves along.
     */
    fun insertRange(project: Project, media: MediaRef, inUs: Long, outUs: Long, atUs: Long): EditResult {
        val main = project.mainTrack
        if (main.locked) return reject(RejectReason.TRACK_LOCKED)
        if (media.kind != MediaKind.VIDEO) return reject(RejectReason.WRONG_KIND)
        val from = inUs.coerceIn(0, media.durationUs)
        val to = outUs.coerceIn(0, media.durationUs)
        if (to - from < MIN_CLIP_US) return reject(RejectReason.TOO_SHORT)
        var working = project
        val under = main.clips.firstOrNull { atUs > it.startUs && atUs < it.endUs }
        var index = main.clips.count { it.endUs <= atUs }
        if (under != null) {
            val cut = split(working, under.id, atUs)
            if (cut is EditResult.Success) {
                working = cut.project
                index = working.mainTrack.clips.indexOfFirst { it.id == cut.selectedClipId }
            } else {
                // Too close to an edge to cut: go before or after the clip, whichever is nearer.
                index = main.clips.indexOf(under) + if (atUs - under.startUs > under.endUs - atUs) 1 else 0
            }
        }
        val clip = Clip(newId(), 0, from, to, media = media)
        val clips = working.mainTrack.clips.toMutableList().apply { add(index.coerceIn(0, size), clip) }
        return success(working.withTrack(working.mainTrack.copy(clips = ripple(clips))), clip.id)
    }

    /**
     * A slow-motion replay of the moment at [atUs]: the stretch from [beforeUs] before it to
     * [afterUs] after it (inside the clip shown then) plays again at [percent] speed, straight after
     * that stretch. Everything on the other tracks from there on moves along by the replay's length,
     * so that drawings and sounds stay on the picture they were made for.
     */
    fun slowReplay(project: Project, atUs: Long, beforeUs: Long, afterUs: Long, percent: Int): EditResult {
        val main = project.mainTrack
        if (main.locked) return reject(RejectReason.TRACK_LOCKED)
        val clip = main.clips.firstOrNull { atUs >= it.startUs && atUs < it.endUs } ?: return reject(RejectReason.NOT_FOUND)
        val media = clip.media
        if (media == null || media.kind != MediaKind.VIDEO || clip.isStill) return reject(RejectReason.WRONG_KIND)
        if (percent >= 100) return reject(RejectReason.NO_CHANGE)
        // The clip's own steady speed; a speed curve inside it is not followed here.
        val rate = clip.speedPercent / 100.0
        fun source(timelineUs: Long): Long =
            (clip.sourceInUs + ((timelineUs - clip.startUs) * rate).toLong()).coerceIn(clip.sourceInUs, clip.sourceOutUs)
        val from = (atUs - beforeUs).coerceAtLeast(clip.startUs)
        val to = (atUs + afterUs).coerceAtMost(clip.endUs)
        if (to - from < MIN_CLIP_US) return reject(RejectReason.TOO_SHORT)
        val inserted = insertRange(project, media, source(from), source(to), to)
        if (inserted !is EditResult.Success) return inserted
        val id = inserted.selectedClipId ?: return reject(RejectReason.NOT_FOUND)
        val slowed = setSpeed(inserted.project, id, percent, keepPitch = false)
        if (slowed !is EditResult.Success) return slowed
        val added = slowed.project.mainTrack.clips.first { it.id == id }.durationUs
        val tracks = slowed.project.tracks.map { track ->
            if (track.id == MAIN_TRACK_ID) {
                track
            } else {
                track.copy(clips = track.clips.map { if (it.startUs >= to) it.copy(startUs = it.startUs + added) else it })
            }
        }
        return success(slowed.project.copy(tracks = tracks), id)
    }

    /**
     * Censors stretches of a clip's sound: [ranges] (in source time) are cut out as pieces of their
     * own with no sound, and [beep], when given, plays over each one on a sound-effects track.
     */
    fun bleep(project: Project, clipId: String, ranges: List<Pair<Long, Long>>, beep: MediaRef?): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.locked) return reject(RejectReason.TRACK_LOCKED)
        if (clip.media == null || clip.isStill) return reject(RejectReason.WRONG_KIND)
        // Edges close to the clip's ends, and gaps too short to keep, are joined so no sliver is left.
        fun snap(us: Long): Long = when {
            us - clip.sourceInUs < MIN_CLIP_US -> clip.sourceInUs
            clip.sourceOutUs - us < MIN_CLIP_US -> clip.sourceOutUs
            else -> us
        }
        val quiet = mergeRanges(
            ranges.map { (a, b) -> snap(a.coerceIn(clip.sourceInUs, clip.sourceOutUs)) to snap(b.coerceIn(clip.sourceInUs, clip.sourceOutUs)) }
                .filter { (a, b) -> b - a >= MIN_BLEEP_US },
        )
        if (quiet.isEmpty()) return reject(RejectReason.TOO_SHORT)
        val edges = (listOf(clip.sourceInUs, clip.sourceOutUs) + quiet.flatMap { listOf(it.first, it.second) })
            .distinct().sorted()
        val bounds = edges.zipWithNext().filter { (a, b) -> b > a }
        var start = clip.startUs
        val silent = mutableListOf<Clip>()
        val pieces = bounds.mapIndexed { i, (a, b) ->
            val hush = quiet.any { (qa, qb) -> a >= qa && b <= qb }
            val piece = clip.copy(
                id = if (i == 0) clip.id else newId(),
                startUs = start,
                sourceInUs = a,
                sourceOutUs = b,
                speedCurve = SpeedCurve.NONE,
                volumePercent = if (hush) 0 else clip.volumePercent,
                fadeInUs = if (i == 0) clip.fadeInUs else 0,
                fadeOutUs = if (i == bounds.lastIndex) clip.fadeOutUs else 0,
                transition = if (i == 0) clip.transition else TransitionSpec(),
                motion = clip.motion.copy(
                    enter = if (i == 0) clip.motion.enter else EdgeMotion.NONE,
                    exit = if (i == bounds.lastIndex) clip.motion.exit else EdgeMotion.NONE,
                ),
                audio = clip.audio.copy(ducks = emptyList()),
            ).clampFades()
            start += piece.durationUs
            if (hush) silent += piece
            piece
        }
        val clips = track.clips.toMutableList()
        val index = clips.indexOfFirst { it.id == clipId }
        clips.removeAt(index)
        clips.addAll(index, pieces)
        var working = project.withTrack(track.copy(clips = arrange(track, clips)))
        if (beep != null) {
            for (piece in silent) {
                val placedPiece = working.findClip(piece.id)?.second ?: continue
                val length = minOf(placedPiece.durationUs, beep.durationUs)
                if (length < MIN_BLEEP_US) continue
                val sound = Clip(newId(), placedPiece.startUs, 0, length, media = beep, volumePercent = 70)
                val placed = placeOnFreeTrack(working, sound, TrackType.SFX)
                if (placed is EditResult.Success) working = placed.project
            }
        }
        return success(working, clip.id)
    }

    private fun mergeRanges(ranges: List<Pair<Long, Long>>): List<Pair<Long, Long>> {
        val out = mutableListOf<Pair<Long, Long>>()
        for (r in ranges.sortedBy { it.first }) {
            val last = out.lastOrNull()
            if (last != null && r.first - last.second < MIN_CLIP_US) out[out.lastIndex] = last.first to maxOf(last.second, r.second)
            else out += r
        }
        return out
    }

    fun setAspect(project: Project, aspect: AspectRatio): EditResult {
        if (project.aspect == aspect) return reject(RejectReason.NO_CHANGE)
        val from = project.aspect
        // Each text and picture keeps its place for the old shape, and takes the one it had in the new.
        val tracks = project.tracks.map { track ->
            if (track.id == MAIN_TRACK_ID) return@map track
            track.copy(clips = track.clips.map { clip -> clip.placedFor(from, aspect, track.type == TrackType.OVERLAY) })
        }
        return success(project.copy(aspect = aspect, tracks = tracks), null)
    }

    private fun Clip.placedFor(from: AspectRatio, to: AspectRatio, picture: Boolean): Clip {
        val style = textStyle
        return when {
            style != null && text != null -> {
                val kept = aspectPlaces + (from to listOf(style.posXPermille, style.posYPermille))
                val back = kept[to]?.takeIf { it.size >= 2 }
                copy(
                    aspectPlaces = kept,
                    textStyle = if (back == null) style else style.copy(posXPermille = back[0], posYPermille = back[1]),
                )
            }
            picture && media != null -> {
                val now = listOf(fixed(TransformValue.X), fixed(TransformValue.Y), fixed(TransformValue.SCALE))
                val kept = aspectPlaces + (from to now)
                val back = kept[to]?.takeIf { it.size >= 3 }
                if (back == null) {
                    copy(aspectPlaces = kept)
                } else {
                    copy(
                        aspectPlaces = kept,
                        transform = transform + mapOf(
                            TransformValue.X to back[0], TransformValue.Y to back[1], TransformValue.SCALE to back[2],
                        ),
                    )
                }
            }
            else -> this
        }
    }

    // endregion

    private fun edit(project: Project, clipId: String, change: (Clip) -> Clip): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.locked) return reject(RejectReason.TRACK_LOCKED)
        val changed = change(clip)
        if (changed == clip) return reject(RejectReason.NO_CHANGE)
        return success(project.withClipReplaced(track, changed), clipId)
    }

    private fun editPicture(project: Project, clipId: String, change: (Clip) -> Clip): EditResult {
        val (track, _) = project.findClip(clipId) ?: return reject(RejectReason.NOT_FOUND)
        if (track.id != MAIN_TRACK_ID && track.type != TrackType.ADJUST) return reject(RejectReason.WRONG_KIND)
        return edit(project, clipId, change)
    }

    private fun success(project: Project, selected: String?) = EditResult.Success(project, selected)
    private fun reject(reason: RejectReason) = EditResult.Rejected(reason)

    private fun arrange(track: Track, clips: List<Clip>): List<Clip> =
        if (track.id == MAIN_TRACK_ID) ripple(clips) else clips.sortedBy { it.startUs }

    private fun Project.withClipReplaced(track: Track, clip: Clip): Project =
        withTrack(track.copy(clips = arrange(track, track.clips.map { if (it.id == clip.id) clip else it })))

    private fun Project.withTrack(track: Track): Project =
        copy(tracks = tracks.map { if (it.id == track.id) track else it })

    private fun Project.withoutEmptyExtraTracks(): Project =
        copy(tracks = tracks.filter { it.id == MAIN_TRACK_ID || it.clips.isNotEmpty() })

    private fun ripple(clips: List<Clip>): List<Clip> {
        var cursor = 0L
        return clips.map { clip ->
            val placed = if (clip.startUs == cursor) clip else clip.copy(startUs = cursor)
            cursor += clip.durationUs
            placed
        }
    }

    private fun Clip.clampFades(): Clip {
        val fadeIn = fadeInUs.coerceIn(0, durationUs)
        val fadeOut = fadeOutUs.coerceIn(0, durationUs - fadeIn)
        return if (fadeIn == fadeInUs && fadeOut == fadeOutUs) this else copy(fadeInUs = fadeIn, fadeOutUs = fadeOut)
    }

    private fun overlaps(a: Clip, b: Clip) = a.startUs < b.endUs && b.startUs < a.endUs

    private fun distance(a: Long, b: Long) = if (a > b) a - b else b - a
}

/** A short film of a few clips of the video track, and the clips it stands for. */
data class CompoundSource(val project: Project, val clipIds: List<String>)
