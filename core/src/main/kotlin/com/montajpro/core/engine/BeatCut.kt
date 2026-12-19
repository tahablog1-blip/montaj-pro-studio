package com.montajpro.core.engine

import com.montajpro.core.model.MIN_CLIP_US
import com.montajpro.core.model.Project

/**
 * Re-times the clips on the main track so each cut lands on a beat of the music.
 * Each clip keeps its start and ends on the beat that is [every] beats away (or the nearest
 * beat its media allows). Clips past the last beat stay as they are.
 */
class BeatCut(private val editor: TimelineEditor) {

    data class Outcome(val project: Project, val changed: Int)

    fun apply(project: Project, beatsOnTimelineUs: List<Long>, every: Int): Outcome {
        val beats = beatsOnTimelineUs.filter { it > 0 }.distinct().sorted()
        if (beats.size < 2 || every < 1) return Outcome(project, 0)
        var current = project
        var changed = 0
        val ids = project.mainTrack.clips.map { it.id }
        for (id in ids) {
            val clip = current.mainTrack.clips.firstOrNull { it.id == id } ?: continue
            val start = clip.startUs
            // The first beat after the clip's shortest length, then [every] beats on from there.
            val first = beats.indexOfFirst { it >= start + MIN_CLIP_US }
            if (first < 0) break
            val wanted = beats.getOrNull(first + every - 1) ?: beats.last()
            if (wanted <= start) continue
            val grown = editor.trimEnd(current, id, wanted - clip.endUs)
            val reached = (grown as? EditResult.Success)?.project?.mainTrack?.clips?.first { it.id == id }?.endUs
                ?: clip.endUs
            // The media may stop short of the wanted beat: end on the last beat it reaches.
            val target = if (reached >= wanted) wanted
            else beats.lastOrNull { it >= start + MIN_CLIP_US && it <= reached } ?: continue
            if (target == clip.endUs) continue
            val result = editor.trimEnd(current, id, target - clip.endUs)
            if (result is EditResult.Success) {
                current = result.project
                changed++
            }
        }
        return Outcome(current, changed)
    }
}
