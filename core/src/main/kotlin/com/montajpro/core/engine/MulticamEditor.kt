package com.montajpro.core.engine

import com.montajpro.core.model.ClipSpeed
import com.montajpro.core.model.MIN_CLIP_US
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.Multicam
import com.montajpro.core.model.MulticamAngle
import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType

/**
 * Cameras of one moment edited as one: they are lined up by sound, the stretch they all filmed is
 * placed once on the main track with the first camera's sound under it, and at any moment the
 * picture can switch to another camera while the sound carries on.
 */
class MulticamEditor(private val editor: TimelineEditor) {

    /** The stretch of the first camera's time that every camera filmed, or null if there is none. */
    fun sharedSpan(angles: List<MulticamAngle>): LongRange? {
        val from = angles.maxOf { it.lagUs }.coerceAtLeast(0)
        val to = angles.minOf { it.lagUs + it.media.durationUs }.coerceAtMost(angles.first().media.durationUs)
        return if (to - from >= MIN_CLIP_US) from until to else null
    }

    /** [angles]' first camera sets the time; each one's lag says how much later it started. */
    fun start(project: Project, angles: List<MulticamAngle>): EditResult {
        if (angles.size < 2 || angles.size > Multicam.MOST) return EditResult.Rejected(RejectReason.WRONG_KIND)
        if (angles.any { it.media.kind != MediaKind.VIDEO }) return EditResult.Rejected(RejectReason.WRONG_KIND)
        val span = sharedSpan(angles) ?: return EditResult.Rejected(RejectReason.TOO_SHORT)
        val first = angles.first().media
        val placed = editor.insertRange(project, first, span.first, span.last + 1, project.durationUs)
        if (placed !is EditResult.Success) return placed
        val clipId = placed.selectedClipId ?: return EditResult.Rejected(RejectReason.NOT_FOUND)
        var working = placed.project
        // The first camera's sound plays on its own track, so it carries on when the picture switches.
        if (first.hasAudio) {
            val sound = editor.detachAudio(working, clipId)
            if (sound is EditResult.Success) working = sound.project
        }
        return EditResult.Success(working.copy(multicam = Multicam(angles)), clipId)
    }

    /**
     * From [atUs] on, the main-track clip under it shows camera [angle] instead, at the same moment.
     * The clip is cut there first unless [atUs] is at its start.
     */
    fun switchTo(project: Project, atUs: Long, angle: Int): EditResult {
        val cams = project.multicam ?: return EditResult.Rejected(RejectReason.NOT_FOUND)
        val target = cams.angles.getOrNull(angle) ?: return EditResult.Rejected(RejectReason.NOT_FOUND)
        val main = project.mainTrack
        if (main.locked) return EditResult.Rejected(RejectReason.TRACK_LOCKED)
        val under = main.clips.firstOrNull { atUs >= it.startUs && atUs < it.endUs }
            ?: return EditResult.Rejected(RejectReason.NOT_FOUND)
        val from = cams.angleOf(under.media?.uri)
        if (from < 0 || under.speedPercent != ClipSpeed.NORMAL) return EditResult.Rejected(RejectReason.WRONG_KIND)
        if (from == angle) return EditResult.Rejected(RejectReason.NO_CHANGE)
        var working = project
        var clipId = under.id
        if (atUs - under.startUs >= MIN_CLIP_US) {
            val cut = editor.split(working, under.id, atUs)
            if (cut !is EditResult.Success) return cut
            working = cut.project
            clipId = cut.selectedClipId ?: return EditResult.Rejected(RejectReason.NOT_FOUND)
        }
        val (track, clip) = working.findClip(clipId) ?: return EditResult.Rejected(RejectReason.NOT_FOUND)
        val moment = clip.sourceInUs + cams.angles[from].lagUs
        val inUs = moment - target.lagUs
        val outUs = inUs + clip.sourceSpanUs
        if (inUs < 0 || outUs > target.media.durationUs) return EditResult.Rejected(RejectReason.TOO_SHORT)
        val switched = clip.copy(media = target.media, sourceInUs = inUs, sourceOutUs = outUs)
        val tracks = working.tracks.map { t ->
            if (t.id != track.id) t else t.copy(clips = t.clips.map { if (it.id == clipId) switched else it })
        }
        return EditResult.Success(working.copy(tracks = tracks), clipId)
    }

    /**
     * A sound recorded at the same time as the video clip [clipId], such as an external microphone,
     * placed on a voice track in step with it. [lagUs] is how much later the sound started than the
     * camera. With [muteCamera] the camera's own sound is silenced.
     */
    fun placeInStep(project: Project, clipId: String, sound: MediaRef, lagUs: Long, muteCamera: Boolean): EditResult {
        val (track, clip) = project.findClip(clipId) ?: return EditResult.Rejected(RejectReason.NOT_FOUND)
        if (clip.media?.kind != MediaKind.VIDEO || clip.speedPercent != ClipSpeed.NORMAL) {
            return EditResult.Rejected(RejectReason.WRONG_KIND)
        }
        val atClipStart = clip.sourceInUs - lagUs
        val startUs = if (atClipStart >= 0) clip.startUs else clip.startUs - atClipStart
        val inUs = atClipStart.coerceAtLeast(0)
        val outUs = minOf(sound.durationUs, inUs + (clip.endUs - startUs))
        if (outUs - inUs < MIN_CLIP_US) return EditResult.Rejected(RejectReason.TOO_SHORT)
        val added = editor.addAudio(project, sound, TrackType.VOICE, startUs)
        if (added !is EditResult.Success) return added
        val soundId = added.selectedClipId ?: return EditResult.Rejected(RejectReason.NOT_FOUND)
        var working = added.project
        working = working.copy(
            tracks = working.tracks.map { t ->
                t.copy(clips = t.clips.map { if (it.id == soundId) it.copy(sourceInUs = inUs, sourceOutUs = outUs) else it })
            },
        )
        if (muteCamera) {
            working = working.copy(
                tracks = working.tracks.map { t ->
                    if (t.id != track.id) t else t.copy(clips = t.clips.map { if (it.id == clipId) it.copy(volumePercent = 0) else it })
                },
            )
        }
        return EditResult.Success(working, soundId)
    }
}
