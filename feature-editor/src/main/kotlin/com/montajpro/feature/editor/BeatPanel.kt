package com.montajpro.feature.editor

import android.content.Context
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.montajpro.audio.PcmDecoder
import com.montajpro.core.audio.BeatDetector
import com.montajpro.core.engine.BeatCut
import com.montajpro.core.engine.TimelineEditor
import com.montajpro.core.model.Clip
import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.US_PER_SECOND
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconAction
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BeatState(
    val every: Int = 2,
    val running: Boolean = false,
    val bpm: Int? = null,
    val changed: Int? = null,
    val problem: Int? = null,
    /** How many beats were marked on the timeline by the last run. */
    val marked: Int? = null,
)

/** Finds the beat of the project's music and moves the cuts of the main track onto it. */
class BeatController(
    private val scope: CoroutineScope,
    private val context: Context,
    private val editor: TimelineEditor,
    private val project: () -> Project?,
    private val apply: (Project) -> Unit,
) {
    private val mutable = MutableStateFlow(BeatState())
    val state: StateFlow<BeatState> = mutable.asStateFlow()
    private var job: Job? = null

    fun refresh() = mutable.update { it.copy(changed = null, problem = null, marked = null) }

    fun every(n: Int) = mutable.update { it.copy(every = n) }

    fun run() = cut(dress = false)

    /** Cuts to the beat, then gives every clip a moving look and a transition. */
    fun montage() = cut(dress = true)

    /** Puts a marker on every chosen beat, without moving any cut; clips then snap to them. */
    fun mark() = cut(dress = false, markOnly = true)

    private fun cut(dress: Boolean, markOnly: Boolean = false) {
        val current = project() ?: return
        if (job?.isActive == true) return
        val music = musicClip(current)
        if (music == null) {
            mutable.update { it.copy(problem = R.string.beat_no_music, changed = null) }
            return
        }
        if (!markOnly && current.mainTrack.clips.isEmpty()) {
            mutable.update { it.copy(problem = R.string.beat_no_clips, changed = null) }
            return
        }
        mutable.update { it.copy(running = true, problem = null, changed = null, marked = null) }
        job = scope.launch {
            try {
                val media = music.media!!
                val from = music.sourceInUs
                val to = minOf(music.sourceOutUs, from + MAX_SECONDS * US_PER_SECOND)
                val samples = PcmDecoder(context).mono(Uri.parse(media.uri), from, to, BeatDetector.SAMPLE_RATE)
                val grid = samples?.let { BeatDetector.grid(it) }
                if (grid == null) {
                    mutable.update { it.copy(running = false, problem = R.string.beat_not_found) }
                    return@launch
                }
                val beats = grid.beatsUs.map { music.startUs + music.offsetOf(from + it) }
                val latest = project() ?: current
                if (markOnly) {
                    val every = mutable.value.every
                    val chosen = beats.filterIndexed { i, _ -> i % every == 0 }
                    val marked = editor.setMarkers(latest, chosen)
                    if (marked is com.montajpro.core.engine.EditResult.Success) apply(marked.project)
                    mutable.update { it.copy(running = false, bpm = grid.bpm.toInt(), marked = chosen.size) }
                    return@launch
                }
                val out = BeatCut(editor).apply(latest, beats, mutable.value.every)
                val done = if (dress) dressMontage(editor, out.project).first else out.project
                if (out.changed > 0 || dress) apply(done)
                mutable.update { it.copy(running = false, bpm = grid.bpm.toInt(), changed = out.changed) }
            } catch (e: CancellationException) {
                mutable.update { it.copy(running = false) }
                throw e
            } catch (e: Exception) {
                mutable.update { it.copy(running = false, problem = R.string.beat_not_found) }
            }
        }
    }

    private fun musicClip(project: Project): Clip? =
        project.tracks.filter { it.type == TrackType.MUSIC && !it.muted }
            .flatMap { it.clips }
            .filter { it.media != null }
            .minByOrNull { it.startUs }

    private companion object {
        const val MAX_SECONDS = 600L
    }
}

@Composable
fun BeatPanel(state: BeatState, controller: BeatController, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = MpDimens.SpaceL).padding(bottom = MpDimens.SpaceL).testTag("beat-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.beat_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            MpIconButton(MpIcons.Close, stringResource(R.string.common_close), onClose, Modifier.testTag("panel-close"))
        }
        Text(stringResource(R.string.beat_intro), color = MpColors.Muted, style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.beat_every))
        MpChoiceRow(
            options = listOf(1, 2, 4, 8),
            menu = false,
            selected = state.every,
            label = { stringResource(R.string.beat_every_n, it) },
            onSelect = controller::every,
            tag = { "beat-every-$it" },
        )
        if (state.running) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.beat_working))
        } else {
            MpPrimaryButton(
                stringResource(R.string.beat_run),
                controller::run,
                Modifier.fillMaxWidth().testTag("beat-run"),
                icon = MpIcons.Music,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                MpIconAction(
                    MpIcons.Sparkle,
                    stringResource(R.string.beat_montage),
                    controller::montage,
                    Modifier.testTag("beat-montage"),
                )
                MpIconAction(
                    MpIcons.Bookmark,
                    stringResource(R.string.beat_mark),
                    controller::mark,
                    Modifier.testTag("beat-mark"),
                )
            }
        }
        state.changed?.let { changed ->
            Text(
                if (changed == 0) stringResource(R.string.beat_nothing) else stringResource(R.string.beat_done, changed, state.bpm ?: 0),
                color = if (changed == 0) MpColors.Muted else MpColors.OnSurface,
            )
        }
        state.marked?.let { Text(stringResource(R.string.beat_marked, it, state.bpm ?: 0)) }
        state.problem?.let { Text(stringResource(it), color = MpColors.Danger) }
    }
}
