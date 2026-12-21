package com.montajpro.core.engine

import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType

/** One way a saved version differs from the project now. Counts are of the version, then of now. */
sealed interface Difference {
    data class Length(val thenUs: Long, val nowUs: Long) : Difference
    data class Clips(val type: TrackType, val then: Int, val now: Int) : Difference
    data class Texts(val added: Int, val removed: Int, val changed: Int) : Difference
    data class Looks(val changedClips: Int) : Difference
    data class Shape(val then: String, val now: String) : Difference
}

object ProjectCompare {
    /** What changed from [then] to [now], the biggest things first; empty when they are the same edit. */
    fun differences(then: Project, now: Project): List<Difference> {
        val out = mutableListOf<Difference>()
        if (then.aspect != now.aspect) out += Difference.Shape(then.aspect.name, now.aspect.name)
        if (then.durationUs != now.durationUs) out += Difference.Length(then.durationUs, now.durationUs)
        for (type in TrackType.entries) {
            if (type == TrackType.TEXT) continue
            val a = then.tracks.filter { it.type == type }.sumOf { it.clips.size }
            val b = now.tracks.filter { it.type == type }.sumOf { it.clips.size }
            if (a != b) out += Difference.Clips(type, a, b)
        }
        val textsThen = then.tracks.filter { it.type == TrackType.TEXT }.flatMap { it.clips }.associateBy { it.id }
        val textsNow = now.tracks.filter { it.type == TrackType.TEXT }.flatMap { it.clips }.associateBy { it.id }
        val added = textsNow.keys.count { it !in textsThen }
        val removed = textsThen.keys.count { it !in textsNow }
        val changed = textsNow.count { (id, clip) ->
            val old = textsThen[id] ?: return@count false
            old.text != clip.text || old.textStyle != clip.textStyle || old.startUs != clip.startUs || old.durationUs != clip.durationUs
        }
        if (added + removed + changed > 0) out += Difference.Texts(added, removed, changed)
        val before = then.mainTrack.clips.associateBy { it.id }
        val looks = now.mainTrack.clips.count { clip ->
            val old = before[clip.id] ?: return@count false
            old.effects != clip.effects || old.color != clip.color || old.transition != clip.transition || old.matte != clip.matte
        }
        if (looks > 0) out += Difference.Looks(looks)
        return out
    }
}
