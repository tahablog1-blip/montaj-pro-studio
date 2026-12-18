package com.montajpro.core.engine

import com.montajpro.core.model.Project

/** Magnetic snapping to clip edges, the playhead, the timeline origin and the project's markers. */
object Snapping {

    fun targets(project: Project, excludeClipId: String?, playheadUs: Long?): List<Long> {
        val result = sortedSetOf(0L)
        for (track in project.tracks) {
            for (clip in track.clips) {
                if (clip.id == excludeClipId) continue
                result.add(clip.startUs)
                result.add(clip.endUs)
            }
        }
        if (playheadUs != null) result.add(playheadUs)
        result.addAll(project.markers)
        return result.toList()
    }

    /** Returns the closest target within [thresholdUs], otherwise [valueUs] unchanged. */
    fun snap(valueUs: Long, targets: List<Long>, thresholdUs: Long): Long {
        var best = valueUs
        var bestDistance = thresholdUs + 1
        for (target in targets) {
            val distance = kotlin.math.abs(target - valueUs)
            if (distance < bestDistance) {
                best = target
                bestDistance = distance
            }
        }
        return best
    }

    /** Snaps a moving block by whichever of its two edges is closer to a target. */
    fun snapBlock(startUs: Long, durationUs: Long, targets: List<Long>, thresholdUs: Long): Long {
        val byStart = snap(startUs, targets, thresholdUs)
        val end = startUs + durationUs
        val byEnd = snap(end, targets, thresholdUs)
        val startShift = byStart - startUs
        val endShift = byEnd - end
        return when {
            startShift == 0L -> startUs + endShift
            endShift == 0L -> byStart
            kotlin.math.abs(startShift) <= kotlin.math.abs(endShift) -> byStart
            else -> startUs + endShift
        }.coerceAtLeast(0)
    }
}
