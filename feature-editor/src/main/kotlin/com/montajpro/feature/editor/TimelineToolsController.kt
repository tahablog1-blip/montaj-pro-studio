package com.montajpro.feature.editor

import android.content.Context
import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.PlaceMode
import com.montajpro.core.engine.ProEditor
import com.montajpro.core.engine.SoundCut
import com.montajpro.core.model.Clip
import com.montajpro.core.model.Project
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the timeline tools remember: the marked stretch and the person's own choices. */
data class TimelineToolsState(
    val rangeInUs: Long? = null,
    val rangeOutUs: Long? = null,
    val placeMode: PlaceMode = PlaceMode.AFTER_CLIP,
    val scrubSound: Boolean = false,
    val gestures: Boolean = true,
) {
    val range: LongRange? get() {
        val a = rangeInUs ?: return null
        val b = rangeOutUs ?: return null
        return minOf(a, b)..maxOf(a, b)
    }
}

/**
 * The editing-desk tools of the timeline: cutting all tracks, taking out a stretch, insert and
 * overwrite, slipping, J and L cuts, fit to fill, speed by length, copying a track, notes on the
 * timeline, hearing the sound while scrubbing and the two finger gestures.
 */
class TimelineToolsController(
    private val scope: CoroutineScope,
    context: Context,
    private val pro: ProEditor,
    private val project: () -> Project?,
    private val selected: () -> Clip?,
    private val playhead: () -> Long,
    private val commit: (EditResult) -> Unit,
    private val pause: () -> Unit,
    private val play: () -> Unit,
    private val isPlaying: () -> Boolean,
) {
    private val prefs = context.getSharedPreferences("timeline_tools", Context.MODE_PRIVATE)
    private val mutableState = MutableStateFlow(
        TimelineToolsState(
            placeMode = runCatching { PlaceMode.valueOf(prefs.getString("place", PlaceMode.AFTER_CLIP.name)!!) }
                .getOrDefault(PlaceMode.AFTER_CLIP),
            scrubSound = prefs.getBoolean("scrub", false),
            gestures = prefs.getBoolean("gestures", true),
        ),
    )
    val state: StateFlow<TimelineToolsState> = mutableState.asStateFlow()
    private var burst: Job? = null

    fun splitAll() {
        val current = project() ?: return
        pause()
        commit(pro.splitAllAt(current, playhead()))
    }

    fun smoothJumpCuts() {
        val current = project() ?: return
        commit(pro.smoothJumpCuts(current))
    }

    fun markIn() {
        android.util.Log.i("TimelineTools", "markIn at ${playhead()} before ${mutableState.value}")
        mutableState.update { it.copy(rangeInUs = playhead()) }
        android.util.Log.i("TimelineTools", "markIn after ${mutableState.value} in ${System.identityHashCode(this)}")
    }

    fun markOut() = mutableState.update { it.copy(rangeOutUs = playhead()) }

    fun clearRange() = mutableState.update { it.copy(rangeInUs = null, rangeOutUs = null) }

    fun deleteRange() {
        val current = project() ?: return
        val range = state.value.range ?: return
        pause()
        val result = pro.deleteRange(current, range.first, range.last)
        commit(result)
        if (result is EditResult.Success) clearRange()
    }

    fun setPlaceMode(mode: PlaceMode) {
        prefs.edit().putString("place", mode.name).apply()
        mutableState.update { it.copy(placeMode = mode) }
    }

    fun setScrubSound(on: Boolean) {
        prefs.edit().putBoolean("scrub", on).apply()
        mutableState.update { it.copy(scrubSound = on) }
    }

    fun setGestures(on: Boolean) {
        prefs.edit().putBoolean("gestures", on).apply()
        mutableState.update { it.copy(gestures = on) }
    }

    /** A few hundredths of a second of sound at each step of a drag over the timeline. */
    fun onScrubbed() {
        if (!state.value.scrubSound) return
        burst?.cancel()
        burst = scope.launch {
            play()
            delay(SCRUB_BURST_MS)
            pause()
        }
    }

    fun duplicateTrack(trackId: String) {
        val current = project() ?: return
        commit(pro.duplicateTrack(current, trackId))
    }

    fun slip(deltaUs: Long) {
        val current = project() ?: return
        val clip = selected() ?: return
        pause()
        commit(pro.slip(current, clip.id, deltaUs))
    }

    fun soundCut(kind: SoundCut, amountUs: Long) {
        val current = project() ?: return
        val clip = selected() ?: return
        pause()
        commit(pro.soundCut(current, clip.id, kind, amountUs))
    }

    fun setLength(lengthUs: Long) {
        val current = project() ?: return
        val clip = selected() ?: return
        pause()
        commit(pro.setLength(current, clip.id, lengthUs))
    }

    fun addNote(text: String) {
        val current = project() ?: return
        commit(pro.addTimeNote(current, playhead(), text))
    }

    fun editNote(index: Int, text: String) {
        val current = project() ?: return
        commit(pro.updateTimeNote(current, index, text))
    }

    fun removeNote(index: Int) {
        val current = project() ?: return
        commit(pro.removeTimeNote(current, index))
    }

    private companion object {
        const val SCRUB_BURST_MS = 90L
    }
}
