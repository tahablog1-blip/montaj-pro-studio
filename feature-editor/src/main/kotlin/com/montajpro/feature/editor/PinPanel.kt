package com.montajpro.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.montajpro.ai.ObjectTrackingEngine
import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.TimelineEditor
import com.montajpro.core.graphics.GraphicCatalog
import com.montajpro.core.model.Clip
import com.montajpro.core.model.MaskShape
import com.montajpro.core.model.Project
import com.montajpro.core.render.RenderPlanner
import com.montajpro.core.tracking.PinPaths
import com.montajpro.ui.MpActionButton
import com.montajpro.ui.MpActionStyle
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

enum class PinSize(val fraction: Float, val label: Int) {
    SMALL(0.05f, R.string.pin_size_small),
    MEDIUM(0.08f, R.string.pin_size_medium),
    LARGE(0.13f, R.string.pin_size_large),
}

data class PinState(
    val size: PinSize = PinSize.MEDIUM,
    val running: Boolean = false,
    val progress: Float = 0f,
    /** Seconds followed in the last run. */
    val followedSeconds: Float? = null,
    val problem: Int? = null,
)

/**
 * Makes the selected text or sticker follow the thing that is under its centre at the playhead,
 * through the video below it.
 */
class PinController(
    private val scope: CoroutineScope,
    private val engine: ObjectTrackingEngine,
    private val editor: TimelineEditor,
    private val project: () -> Project?,
    private val selected: () -> String?,
    private val playhead: () -> Long,
    private val apply: (Project) -> Unit,
) {
    private val mutable = MutableStateFlow(PinState())
    val state: StateFlow<PinState> = mutable.asStateFlow()
    private var job: Job? = null

    fun refresh() = mutable.update { it.copy(followedSeconds = null, problem = null, progress = 0f) }

    fun size(size: PinSize) = mutable.update { it.copy(size = size) }

    fun run() {
        if (job?.isActive == true) return
        val current = project() ?: return
        val clip = selected()?.let { id -> current.findClip(id)?.second } ?: return
        val (x, y) = centre(clip) ?: return
        val plan = RenderPlanner.plan(current)
        val task = plan?.let { PinPaths.job(it, clip.startUs, clip.endUs, playhead(), x, y) }
        if (task == null) {
            mutable.update { it.copy(problem = R.string.pin_no_video, followedSeconds = null) }
            return
        }
        mutable.update { it.copy(running = true, progress = 0f, problem = null, followedSeconds = null) }
        job = scope.launch {
            try {
                val size = shapeSize(clip) ?: mutable.value.size.fraction
                val path = engine.follow(task, size) { p -> mutable.update { it.copy(progress = p) } }
                if (path.isEmpty()) {
                    mutable.update { it.copy(running = false, problem = R.string.pin_lost) }
                    return@launch
                }
                val latest = project() ?: current
                val result = editor.setPin(latest, clip.id, path)
                if (result is EditResult.Success) apply(result.project)
                val seconds = (path.last().localUs - path.first().localUs) / 1_000_000f
                mutable.update { it.copy(running = false, followedSeconds = seconds) }
            } catch (e: CancellationException) {
                mutable.update { it.copy(running = false) }
                throw e
            } catch (e: Exception) {
                mutable.update { it.copy(running = false, problem = R.string.pin_failed) }
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }

    fun remove() {
        val current = project() ?: return
        val id = selected() ?: return
        val result = editor.setPin(current, id, emptyList())
        if (result is EditResult.Success) apply(result.project)
        mutable.update { it.copy(followedSeconds = null, problem = null) }
    }

    /** How big a patch to follow under a matte's shape: about the shape itself, not too small or large. */
    private fun shapeSize(clip: Clip): Float? {
        val m = clip.matte
        if (clip.isText || clip.isGraphic || m.mask == MaskShape.NONE) return null
        if (m.mask == MaskShape.FREEHAND) return 0.1f
        return (minOf(m.maskWidth, m.maskHeight) / 100f * 0.7f).coerceIn(0.04f, 0.25f)
    }

    /** The overlay's centre on the frame, as fractions. */
    private fun centre(clip: Clip): Pair<Float, Float>? {
        clip.textStyle?.let { return it.posXPermille / 1000f to it.posYPermille / 1000f }
        val m = clip.matte
        if (!clip.isText && !clip.isGraphic && m.mask != MaskShape.NONE) {
            if (m.mask == MaskShape.FREEHAND && m.points.size >= 2) {
                val xs = m.points.filterIndexed { i, _ -> i % 2 == 0 }
                val ys = m.points.filterIndexed { i, _ -> i % 2 == 1 }
                return (xs.average() / 100).toFloat().coerceIn(0f, 1f) to (ys.average() / 100).toFloat().coerceIn(0f, 1f)
            }
            return (m.maskX / 100f).coerceIn(0f, 1f) to (m.maskY / 100f).coerceIn(0f, 1f)
        }
        if (clip.isText) return 0.5f to 0.5f
        val spec = clip.graphic ?: return null
        val template = GraphicCatalog.byId(spec.template)
        val ax = template?.anchorX ?: 0.5f
        val ay = template?.anchorY ?: 0.5f
        return (ax + spec.offsetX / 1000f).coerceIn(0f, 1f) to (ay + spec.offsetY / 1000f).coerceIn(0f, 1f)
    }
}

@Composable
fun PinPanel(state: PinState, pinned: Boolean, controller: PinController, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = MpDimens.SpaceL).padding(bottom = MpDimens.SpaceL).testTag("pin-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.pin_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            MpIconButton(MpIcons.Close, stringResource(R.string.common_close), onClose, Modifier.testTag("panel-close"))
        }
        Text(stringResource(R.string.pin_intro), color = MpColors.Muted, style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.pin_size))
        MpChoiceRow(
            options = PinSize.entries,
            selected = state.size,
            label = { stringResource(it.label) },
            onSelect = controller::size,
            tag = { "pin-size-${it.name.lowercase()}" },
        )
        if (state.running) {
            LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
            MpIconAction(MpIcons.Stop, stringResource(R.string.pin_stop), controller::cancel, Modifier.testTag("pin-stop"))
        } else {
            MpPrimaryButton(
                stringResource(R.string.pin_run),
                controller::run,
                Modifier.fillMaxWidth().testTag("pin-run"),
                icon = MpIcons.Locate,
            )
            if (pinned) {
                MpActionButton(MpIcons.Trash, stringResource(R.string.pin_remove), controller::remove, Modifier.testTag("pin-remove"), style = MpActionStyle.DANGER)
            }
        }
        state.followedSeconds?.let { Text(stringResource(R.string.pin_done, "%.1f".format(it))) }
        state.problem?.let { Text(stringResource(it), color = MpColors.Danger) }
    }
}
