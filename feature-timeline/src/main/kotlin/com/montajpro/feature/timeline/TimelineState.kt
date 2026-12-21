package com.montajpro.feature.timeline

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/** Zoom level of the timeline, kept across configuration changes. */
class TimelineState(initialDpPerSecond: Float = DEFAULT) {
    var dpPerSecond by mutableFloatStateOf(initialDpPerSecond.coerceIn(MIN, MAX))
        private set

    fun zoomBy(factor: Float) {
        dpPerSecond = (dpPerSecond * factor).coerceIn(MIN, MAX)
    }

    companion object {
        const val MIN = 4f
        const val MAX = 480f
        const val DEFAULT = 56f
        val Saver: Saver<TimelineState, Float> = Saver(save = { it.dpPerSecond }, restore = { TimelineState(it) })
    }
}

@Composable
fun rememberTimelineState(): TimelineState = rememberSaveable(saver = TimelineState.Saver) { TimelineState() }

/** What the user did on the timeline. All times are microseconds. */
interface TimelineActions {
    fun onScrub(deltaUs: Long)

    fun onSelect(clipId: String?)

    /** The button between [clipId] and the clip before it was pressed. */
    fun onTransition(clipId: String)

    /** [totalDeltaUs] is measured from where the gesture began. */
    fun onTrim(clipId: String, startEdge: Boolean, totalDeltaUs: Long, snapThresholdUs: Long)

    fun onMoveFree(clipId: String, newStartUs: Long, snapThresholdUs: Long)

    fun onReorder(clipId: String, toIndex: Int)

    fun onGestureEnd()

    fun onToggleMute(trackId: String)

    fun onToggleLock(trackId: String)

    /** A fade handle of a sound clip was dragged; [fadeUs] is the new length of that fade. */
    fun onFade(clipId: String, startEdge: Boolean, fadeUs: Long) {}
}
