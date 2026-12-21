package com.montajpro.core.engine

import com.montajpro.core.model.Clip
import com.montajpro.core.model.ClipSpeed
import com.montajpro.core.model.MAIN_TRACK_ID
import com.montajpro.core.model.MIN_CLIP_US
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.Project
import com.montajpro.core.model.ProjectLimits
import com.montajpro.core.model.SpeedCurve
import com.montajpro.core.model.TimeNote
import com.montajpro.core.model.Track
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.TransformValue
import com.montajpro.core.model.TransitionSpec
import kotlin.math.abs
import kotlin.math.roundToInt

/** Which way the sound runs over a cut: J starts the next sound early, L carries this sound on. */
enum class SoundCut { J, L }

/** How a picked video goes into the film at the playhead. */
enum class PlaceMode {
    /** After the clip under the playhead, as before. */
    AFTER_CLIP,

    /** Exactly at the playhead: the clip there is cut and everything after moves along. */
    INSERT,

    /** From the playhead on, over what is there; nothing moves. */
    OVERWRITE,
}

/**
 * Editing desk operations built on [TimelineEditor]: cutting every track at once, slipping,
 * J and L cuts, insert and overwrite, taking a stretch out of the whole film, speed by length,
 * fit to fill, duplicating a track and notes on the timeline. All are pure, like the editor.
 */
/** How much closer the second clip of a jump cut is shown, in percent. */
const val JUMP_ZOOM_PERCENT = 112

class ProEditor(private val editor: TimelineEditor, private val newId: () -> String) {

    /** Cuts every clip under [atUs], on every unlocked track, at that moment. */
    fun splitAllAt(project: Project, atUs: Long): EditResult {
        var working = project
        var done = 0
        var selected: String? = null
        val under = project.tracks.filter { !it.locked }.flatMap { track ->
            track.clips.filter { atUs > it.startUs && atUs < it.endUs }.map { it.id }
        }
        for (id in under) {
            val result = editor.split(working, id, atUs)
            if (result is EditResult.Success) {
                working = result.project
                done++
                if (working.mainTrack.clips.any { it.id == result.selectedClipId }) selected = result.selectedClipId
            }
        }
        if (done == 0) return EditResult.Rejected(if (under.isEmpty()) RejectReason.NOT_FOUND else RejectReason.TOO_SHORT)
        return EditResult.Success(working, selected)
    }

    /**
     * Slips a clip: the picture inside it moves by [deltaUs] of source, while the clip keeps its place
     * and length on the timeline. Stops at the ends of the source.
     */
    fun slip(project: Project, clipId: String, deltaUs: Long): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return EditResult.Rejected(RejectReason.NOT_FOUND)
        if (track.locked) return EditResult.Rejected(RejectReason.TRACK_LOCKED)
        val media = clip.media ?: return EditResult.Rejected(RejectReason.WRONG_KIND)
        if (clip.isStill || media.durationUs <= 0) return EditResult.Rejected(RejectReason.WRONG_KIND)
        val delta = deltaUs.coerceIn(-clip.sourceInUs, media.durationUs - clip.sourceOutUs)
        if (delta == 0L) return EditResult.Rejected(RejectReason.NO_CHANGE)
        val slipped = clip.copy(sourceInUs = clip.sourceInUs + delta, sourceOutUs = clip.sourceOutUs + delta)
        return EditResult.Success(project.replacing(track, slipped), clipId)
    }

    /** How far a clip can slip back (negative) and forward, in source time. */
    fun slipRange(clip: Clip): LongRange {
        val media = clip.media ?: return 0L..0L
        if (clip.isStill) return 0L..0L
        return -clip.sourceInUs..(media.durationUs - clip.sourceOutUs).coerceAtLeast(0)
    }

    /**
     * A J or L cut at the cut after the main-track clip [clipId].
     * L: the sound of this clip goes on for [amountUs] under the next picture, and the next sound fades in.
     * J: the sound of the next clip starts [amountUs] early under this picture, and this sound fades out.
     * The sound that crosses the cut gets a clip of its own on a voice track.
     */
    fun soundCut(project: Project, clipId: String, kind: SoundCut, amountUs: Long): EditResult {
        val main = project.mainTrack
        if (main.locked) return EditResult.Rejected(RejectReason.TRACK_LOCKED)
        val index = main.clips.indexOfFirst { it.id == clipId }
        if (index < 0) return EditResult.Rejected(RejectReason.NOT_FOUND)
        if (index == main.clips.lastIndex) return EditResult.Rejected(RejectReason.WRONG_KIND)
        val before = main.clips[index]
        val after = main.clips[index + 1]
        val moving = if (kind == SoundCut.L) before else after
        if (amountUs < MIN_CLIP_US / 2) return EditResult.Rejected(RejectReason.TOO_SHORT)
        val detached = editor.detachAudio(project, moving.id)
        if (detached !is EditResult.Success) return detached
        val soundId = detached.selectedClipId ?: return EditResult.Rejected(RejectReason.NOT_FOUND)
        var working = detached.project
        val stretched = if (kind == SoundCut.L) {
            editor.trimEnd(working, soundId, amountUs)
        } else {
            editor.trimStart(working, soundId, -amountUs)
        }
        if (stretched !is EditResult.Success) return EditResult.Rejected(RejectReason.TOO_SHORT)
        working = stretched.project
        val sound = working.findClip(soundId)?.second ?: return EditResult.Rejected(RejectReason.NOT_FOUND)
        val crossing = if (kind == SoundCut.L) sound.endUs - before.endUs else after.startUs - sound.startUs
        // The other side's own sound fades under the one that crosses, instead of the two fighting.
        val other = if (kind == SoundCut.L) after else before
        val otherNow = working.mainTrack.clips.first { it.id == other.id }
        if (otherNow.media?.hasAudio == true && otherNow.volumePercent > 0) {
            val fade = crossing.coerceAtMost(otherNow.durationUs / 2)
            val faded = if (kind == SoundCut.L) {
                editor.setFades(working, other.id, maxOf(otherNow.fadeInUs, fade), otherNow.fadeOutUs)
            } else {
                editor.setFades(working, other.id, otherNow.fadeInUs, maxOf(otherNow.fadeOutUs, fade))
            }
            if (faded is EditResult.Success) working = faded.project
        }
        // The crossing sound fades on its far end too, so the join is soft.
        val soundNow = working.findClip(soundId)!!.second
        val soft = if (kind == SoundCut.L) {
            editor.setFades(working, soundId, soundNow.fadeInUs, maxOf(soundNow.fadeOutUs, crossing / 2))
        } else {
            editor.setFades(working, soundId, maxOf(soundNow.fadeInUs, crossing / 2), soundNow.fadeOutUs)
        }
        if (soft is EditResult.Success) working = soft.project
        return EditResult.Success(working, clipId)
    }

    /**
     * Puts [media] into the film at [atUs]. [PlaceMode.INSERT] cuts the clip there and moves
     * everything after it on every track; [PlaceMode.OVERWRITE] covers what is there for as long as
     * the new clips last, and nothing else moves.
     */
    fun place(project: Project, media: List<MediaRef>, atUs: Long, mode: PlaceMode): EditResult {
        val main = project.mainTrack
        if (main.locked) return EditResult.Rejected(RejectReason.TRACK_LOCKED)
        val pictures = media.filter { it.kind != MediaKind.AUDIO }
        if (pictures.isEmpty()) return EditResult.Rejected(RejectReason.WRONG_KIND)
        val at = atUs.coerceIn(0, project.durationUs)
        if (mode == PlaceMode.AFTER_CLIP) {
            val under = main.clips.indexOfFirst { at >= it.startUs && at < it.endUs }
            return editor.appendToMain(project, pictures, if (under >= 0 && at > 0) under + 1 else null)
        }
        // Cut the main track at the playhead, so the new clips go exactly there.
        var working = project
        val under = main.clips.firstOrNull { at > it.startUs && at < it.endUs }
        if (under != null) {
            val cut = editor.split(working, under.id, at)
            if (cut is EditResult.Success) working = cut.project
        }
        val boundary = working.mainTrack.clips.minByOrNull { abs(it.startUs - at) }
        val index = when {
            working.mainTrack.clips.isEmpty() -> 0
            at >= working.durationUs -> working.mainTrack.clips.size
            else -> working.mainTrack.clips.indexOf(boundary)
        }
        val added = editor.appendToMain(working, pictures, index)
        if (added !is EditResult.Success) return added
        working = added.project
        val firstId = added.selectedClipId
        val startIndex = working.mainTrack.clips.indexOfFirst { it.id == firstId }
        val newClips = working.mainTrack.clips.subList(startIndex, startIndex + pictures.size.coerceAtMost(working.mainTrack.clips.size - startIndex))
        val start = newClips.first().startUs
        val length = newClips.sumOf { it.durationUs }
        return if (mode == PlaceMode.INSERT) {
            val tracks = working.tracks.map { track ->
                if (track.id == MAIN_TRACK_ID) track else track.copy(clips = track.clips.map { c ->
                    if (c.startUs >= start) c.copy(startUs = c.startUs + length) else c
                })
            }
            EditResult.Success(working.copy(tracks = tracks), firstId)
        } else {
            // Overwrite: what used to play from here for the same length goes away.
            val removed = removeMainSpan(working, start + length, start + length + length)
            EditResult.Success(removed, firstId)
        }
    }

    /**
     * Takes the stretch from [fromUs] to [toUs] out of every track and closes the gap, so the film
     * stays in step. Clips that cross an edge are cut there.
     */
    fun deleteRange(project: Project, fromUs: Long, toUs: Long): EditResult {
        val from = minOf(fromUs, toUs).coerceAtLeast(0)
        val to = maxOf(fromUs, toUs).coerceAtMost(maxOf(project.durationUs, maxEnd(project)))
        if (to - from < MIN_CLIP_US) return EditResult.Rejected(RejectReason.TOO_SHORT)
        if (project.tracks.any { it.locked && it.clips.any { c -> c.endUs > from } }) {
            return EditResult.Rejected(RejectReason.TRACK_LOCKED)
        }
        // First the free tracks, in the old timing.
        var working = project
        for (track in project.tracks.filter { it.id != MAIN_TRACK_ID }) {
            working = cutFreeTrack(working, track.id, from, to)
        }
        // Then the main track; it closes its own gap.
        val beforeLength = working.durationUs
        working = removeMainSpan(working, from, to)
        val removedMain = beforeLength - working.durationUs
        val shift = if (project.mainTrack.clips.isEmpty()) to - from else removedMain
        val tracks = working.tracks.map { track ->
            if (track.id == MAIN_TRACK_ID) track else track.copy(clips = track.clips.map { c ->
                if (c.startUs >= to) c.copy(startUs = c.startUs - shift) else c
            }.sortedBy { it.startUs })
        }.filter { it.id == MAIN_TRACK_ID || it.clips.isNotEmpty() }
        val notes = project.timeNotes.mapNotNull { n ->
            when {
                n.atUs < from -> n
                n.atUs >= to -> n.copy(atUs = n.atUs - shift)
                else -> null
            }
        }
        val markers = project.markers.mapNotNull { m ->
            when {
                m < from -> m
                m >= to -> m - shift
                else -> null
            }
        }
        val result = working.copy(tracks = tracks, timeNotes = notes, markers = markers)
        if (result == project) return EditResult.Rejected(RejectReason.NO_CHANGE)
        return EditResult.Success(result, null)
    }

    /** Only the stretch from [fromUs] to [toUs] of the film, on every track, for a preview of it. */
    fun excerpt(project: Project, fromUs: Long, toUs: Long): Project? {
        val from = minOf(fromUs, toUs).coerceAtLeast(0)
        val to = maxOf(fromUs, toUs).coerceAtMost(project.durationUs)
        if (to - from < MIN_CLIP_US) return null
        // Locks do not matter for a copy that is never saved.
        var working = project.copy(tracks = project.tracks.map { it.copy(locked = false) })
        val end = maxOf(project.durationUs, maxEnd(project))
        if (end - to >= MIN_CLIP_US) {
            working = (deleteRange(working, to, end) as? EditResult.Success)?.project ?: working
        }
        if (from >= MIN_CLIP_US) {
            working = (deleteRange(working, 0, from) as? EditResult.Success)?.project ?: working
        }
        return working.takeIf { it.durationUs > 0 }
    }

    /** The speed that makes a video of the video track last [targetUs] on the timeline. */
/**
     * Jump cuts made less jarring: where two clips one after the other come from the same video, the
     * second is shown a little closer, then the next one back at the first size, and so on, as a
     * camera operator would punch in. Clips the user already enlarged or moved are left as they are.
     */
    fun smoothJumpCuts(project: Project): EditResult {
        val main = project.mainTrack
        if (main.locked) return EditResult.Rejected(RejectReason.TRACK_LOCKED)
        var closer = false
        val clips = main.clips.mapIndexed { i, clip ->
            val before = main.clips.getOrNull(i - 1)
            val jump = before != null && clip.media != null && before.media?.uri == clip.media.uri &&
                !clip.isStill && clip.transformKeys.isEmpty()
            closer = if (jump) !closer else false
            val untouched = clip.transform[TransformValue.SCALE] == null ||
                clip.transform[TransformValue.SCALE] == JUMP_ZOOM_PERCENT
            when {
                !untouched || clip.transformKeys.isNotEmpty() -> clip
                closer -> clip.copy(transform = clip.transform + (TransformValue.SCALE to JUMP_ZOOM_PERCENT))
                clip.transform[TransformValue.SCALE] == JUMP_ZOOM_PERCENT && jump ->
                    clip.copy(transform = clip.transform - TransformValue.SCALE)
                else -> clip
            }
        }
        if (clips == main.clips) return EditResult.Rejected(RejectReason.NO_CHANGE)
        return EditResult.Success(project.copy(tracks = project.tracks.map { if (it.id == main.id) it.copy(clips = clips) else it }), null)
    }

        fun speedForLength(clip: Clip, targetUs: Long): Int {
        if (targetUs <= 0 || clip.isStill) return clip.speedPercent
        return ClipSpeed.clamp((clip.sourceSpanUs * 100.0 / targetUs).roundToInt())
    }

    /** Sets a video's speed so that it lasts [targetUs]; the nearest speed allowed when out of range. */
    fun setLength(project: Project, clipId: String, targetUs: Long): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return EditResult.Rejected(RejectReason.NOT_FOUND)
        if (track.id != MAIN_TRACK_ID) return EditResult.Rejected(RejectReason.WRONG_KIND)
        if (clip.isStill) {
            return if (targetUs > clip.durationUs) editor.trimEnd(project, clipId, targetUs - clip.durationUs)
            else editor.trimEnd(project, clipId, targetUs - clip.durationUs)
        }
        if (targetUs < MIN_CLIP_US) return EditResult.Rejected(RejectReason.TOO_SHORT)
        val speed = speedForLength(clip, targetUs)
        val curved = if (clip.speedCurve != SpeedCurve.NONE) editor.setSpeedCurve(project, clipId, SpeedCurve.NONE) else null
        val base = (curved as? EditResult.Success)?.project ?: project
        return editor.setSpeed(base, clipId, speed, clip.keepPitch)
    }

    /**
     * Fit to fill: [media] takes the place of the main-track clip [clipId] and is sped up or slowed
     * down so that it lasts exactly as long, so nothing after it moves. When the needed speed is past
     * the limits, as much of the new video as fits is used.
     */
    fun fitToFill(project: Project, clipId: String, media: MediaRef): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return EditResult.Rejected(RejectReason.NOT_FOUND)
        if (track.id != MAIN_TRACK_ID) return EditResult.Rejected(RejectReason.WRONG_KIND)
        if (track.locked) return EditResult.Rejected(RejectReason.TRACK_LOCKED)
        if (media.kind == MediaKind.AUDIO) return EditResult.Rejected(RejectReason.WRONG_KIND)
        val length = clip.durationUs
        if (media.kind == MediaKind.IMAGE) {
            val replaced = clip.copy(media = media, sourceInUs = 0, sourceOutUs = length, speedPercent = 100, speedCurve = SpeedCurve.NONE)
            return EditResult.Success(project.replacing(track, replaced), clipId)
        }
        if (media.durationUs < MIN_CLIP_US) return EditResult.Rejected(RejectReason.TOO_SHORT)
        val wanted = media.durationUs * 100.0 / length
        val speed = ClipSpeed.clamp(wanted.roundToInt())
        // At the allowed speed, how much source fills the same length.
        val source = minOf(media.durationUs, (length * speed / 100.0).toLong())
        var replaced = clip.copy(
            media = media,
            sourceInUs = 0,
            sourceOutUs = source,
            speedPercent = speed,
            speedCurve = SpeedCurve.NONE,
        )
        // Rounding can leave the new clip a hair longer or shorter; trim the source so it matches.
        if (replaced.durationUs > length) {
            replaced = replaced.copy(sourceOutUs = ClipSpeed.inSource(length, speed).coerceAtMost(media.durationUs))
        }
        return EditResult.Success(project.replacing(track, replaced), clipId)
    }

    /**
     * A copy of a whole track with everything on it. A copy of the main video goes over it as a
     * picture-in-picture track, since the film has only one main track.
     */
    fun duplicateTrack(project: Project, trackId: String): EditResult {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return EditResult.Rejected(RejectReason.NOT_FOUND)
        if (track.clips.isEmpty()) return EditResult.Rejected(RejectReason.NO_CHANGE)
        val type = if (track.id == MAIN_TRACK_ID) TrackType.OVERLAY else track.type
        val clips = track.clips.mapNotNull { c ->
            if (type == TrackType.OVERLAY && track.id == MAIN_TRACK_ID) {
                // Only pictures go on a picture-in-picture track, kept silent there like any overlay.
                val media = c.media ?: return@mapNotNull null
                val span = if (c.isStill) c.sourceSpanUs else minOf(c.sourceSpanUs, MAX_OVERLAY_US)
                c.copy(
                    id = newId(),
                    media = media,
                    sourceOutUs = c.sourceInUs + span,
                    speedPercent = ClipSpeed.NORMAL,
                    speedCurve = SpeedCurve.NONE,
                    transition = TransitionSpec(),
                    transform = OVERLAY_CORNER,
                    transformKeys = emptyMap(),
                    volumePercent = 0,
                )
            } else {
                c.copy(id = newId())
            }
        }
        if (clips.isEmpty()) return EditResult.Rejected(RejectReason.WRONG_KIND)
        val copy = Track(newId(), type, clips, muted = track.muted)
        val at = project.tracks.indexOf(track) + 1
        val tracks = project.tracks.toMutableList().apply { add(at, copy) }
        return EditResult.Success(project.copy(tracks = tracks), clips.first().id)
    }

    // region mixer and level points

    /** The mixer level of a whole track, 0 to 200 percent. */
    fun setTrackVolume(project: Project, trackId: String, percent: Int): EditResult {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return EditResult.Rejected(RejectReason.NOT_FOUND)
        val level = percent.coerceIn(0, com.montajpro.core.model.MAX_VOLUME_PERCENT)
        if (level == track.volumePercent) return EditResult.Rejected(RejectReason.NO_CHANGE)
        return EditResult.Success(project.copy(tracks = project.tracks.map { if (it.id == trackId) it.copy(volumePercent = level) else it }), null)
    }

    /** Hears one track alone, or stops doing so. Several tracks can be solo together. */
    fun setTrackSolo(project: Project, trackId: String, solo: Boolean): EditResult {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return EditResult.Rejected(RejectReason.NOT_FOUND)
        if (track.solo == solo) return EditResult.Rejected(RejectReason.NO_CHANGE)
        return EditResult.Success(project.copy(tracks = project.tracks.map { if (it.id == trackId) it.copy(solo = solo) else it }), null)
    }

    /** Replaces a clip's level points; they are sorted, kept inside the clip and limited in number. */
    fun setVolumePoints(project: Project, clipId: String, points: List<com.montajpro.core.model.VolumePoint>): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return EditResult.Rejected(RejectReason.NOT_FOUND)
        if (track.locked) return EditResult.Rejected(RejectReason.TRACK_LOCKED)
        if (clip.media == null || clip.isStill) return EditResult.Rejected(RejectReason.WRONG_KIND)
        val clean = points
            .map { it.copy(atUs = it.atUs.coerceIn(0, clip.durationUs), percent = it.percent.coerceIn(0, com.montajpro.core.model.MAX_VOLUME_PERCENT)) }
            .sortedBy { it.atUs }
            .distinctBy { it.atUs }
            .take(com.montajpro.core.model.MAX_VOLUME_POINTS)
        if (clean == clip.volumePoints) return EditResult.Rejected(RejectReason.NO_CHANGE)
        return EditResult.Success(project.replacing(track, clip.copy(volumePoints = clean)), clipId)
    }

    // endregion

    // region notes on the timeline

    fun addTimeNote(project: Project, atUs: Long, text: String): EditResult {
        val clean = text.trim().take(ProjectLimits.MAX_TIME_NOTE)
        if (clean.isEmpty()) return EditResult.Rejected(RejectReason.NO_CHANGE)
        if (project.timeNotes.size >= ProjectLimits.MAX_TIME_NOTES) return EditResult.Rejected(RejectReason.NO_CHANGE)
        val notes = (project.timeNotes + TimeNote(atUs.coerceAtLeast(0), clean)).sortedBy { it.atUs }
        return EditResult.Success(project.copy(timeNotes = notes), null)
    }

    fun updateTimeNote(project: Project, index: Int, text: String): EditResult {
        val note = project.timeNotes.getOrNull(index) ?: return EditResult.Rejected(RejectReason.NOT_FOUND)
        val clean = text.trim().take(ProjectLimits.MAX_TIME_NOTE)
        if (clean.isEmpty()) return removeTimeNote(project, index)
        if (clean == note.text) return EditResult.Rejected(RejectReason.NO_CHANGE)
        val notes = project.timeNotes.toMutableList().apply { set(index, note.copy(text = clean)) }
        return EditResult.Success(project.copy(timeNotes = notes), null)
    }

    fun removeTimeNote(project: Project, index: Int): EditResult {
        if (index !in project.timeNotes.indices) return EditResult.Rejected(RejectReason.NOT_FOUND)
        return EditResult.Success(project.copy(timeNotes = project.timeNotes.filterIndexed { i, _ -> i != index }), null)
    }

    // endregion

    // region helpers

    private fun maxEnd(project: Project): Long = project.tracks.flatMap { it.clips }.maxOfOrNull { it.endUs } ?: 0L

    /** Takes [from]..[to] out of the magnetic main track, cutting clips at the edges. */
    private fun removeMainSpan(project: Project, from: Long, to: Long): Project {
        var working = project
        for (edge in listOf(to, from)) {
            val under = working.mainTrack.clips.firstOrNull { edge > it.startUs && edge < it.endUs } ?: continue
            val cut = editor.split(working, under.id, edge)
            if (cut is EditResult.Success) working = cut.project
        }
        val doomed = working.mainTrack.clips.filter { c ->
            val middle = c.startUs + c.durationUs / 2
            middle >= from && middle < to
        }.map { it.id }.toSet()
        if (doomed.isEmpty()) return working
        val kept = working.mainTrack.clips.filter { it.id !in doomed }
        var cursor = 0L
        val rippled = kept.map { c ->
            val placed = c.copy(startUs = cursor)
            cursor += c.durationUs
            placed
        }
        return working.copy(tracks = working.tracks.map { if (it.id == MAIN_TRACK_ID) it.copy(clips = rippled) else it })
    }

    /** Cuts the clips of one free track at [from] and [to] and drops what lies between. */
    private fun cutFreeTrack(project: Project, trackId: String, from: Long, to: Long): Project {
        var working = project
        for (edge in listOf(from, to)) {
            val track = working.tracks.first { it.id == trackId }
            for (c in track.clips.filter { edge > it.startUs && edge < it.endUs }) {
                val cut = editor.split(working, c.id, edge)
                if (cut is EditResult.Success) {
                    working = cut.project
                } else if (edge == from) {
                    // Too close to an edge to cut: the sliver goes with the side it mostly lies on.
                    continue
                }
            }
        }
        val track = working.tracks.first { it.id == trackId }
        val kept = track.clips.filterNot { c ->
            val middle = c.startUs + c.durationUs / 2
            middle >= from && middle < to
        }
        return working.copy(tracks = working.tracks.map { if (it.id == trackId) it.copy(clips = kept) else it })
    }

    private fun Project.replacing(track: Track, clip: Clip): Project {
        val clips = track.clips.map { if (it.id == clip.id) clip else it }
        val placed = if (track.id == MAIN_TRACK_ID) {
            var cursor = 0L
            clips.map { c -> c.copy(startUs = cursor).also { cursor += c.durationUs } }
        } else {
            clips
        }
        return copy(tracks = tracks.map { if (it.id == track.id) it.copy(clips = placed) else it })
    }

    // endregion
}
