package com.montajpro.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.montajpro.ai.CoachKeys
import com.montajpro.core.captions.AutoCaptions
import com.montajpro.core.coach.CoachException
import com.montajpro.core.coach.CoachProblem
import com.montajpro.core.coach.CoachProvider
import com.montajpro.core.model.Project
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

data class CaptionsState(
    val provider: CoachProvider = CoachProvider.GROQ,
    val arabic: Boolean = true,
    val hasKey: Boolean = false,
    val running: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val problem: CoachProblem? = null,
    val detail: String = "",
    val added: Int? = null,
)

/** Reads the speech in the project and adds it as captions, with the user's own key. */
class CaptionsController(
    private val scope: CoroutineScope,
    private val keys: CoachKeys,
    private val maker: CaptionMaker,
    private val project: () -> Project?,
    private val apply: (Project) -> Unit,
    private val addCues: (Project, List<com.montajpro.core.subtitle.SubtitleCue>) -> Pair<Project, Int>,
) {
    private val mutable = MutableStateFlow(CaptionsState())
    val state: StateFlow<CaptionsState> = mutable.asStateFlow()
    private var job: Job? = null

    fun refresh() {
        val provider = keys.lastProvider.takeIf { it in AutoCaptions.supported } ?: mutable.value.provider
        mutable.update { it.copy(provider = provider, hasKey = keys.has(provider), problem = null, added = null) }
    }

    fun provider(provider: CoachProvider) {
        mutable.update { it.copy(provider = provider, hasKey = keys.has(provider), problem = null) }
    }

    fun arabic(on: Boolean) = mutable.update { it.copy(arabic = on) }

    fun saveKey(key: String) {
        if (key.isBlank()) return
        val provider = mutable.value.provider
        keys.save(provider, key.trim())
        keys.lastProvider = provider
        mutable.update { it.copy(hasKey = true, problem = null) }
    }

    fun removeKey() {
        keys.remove(mutable.value.provider)
        mutable.update { it.copy(hasKey = false) }
    }

    fun run() {
        val current = project() ?: return
        if (job?.isActive == true) return
        val s = mutable.value
        keys.lastProvider = s.provider
        mutable.update { it.copy(running = true, done = 0, total = 0, problem = null, added = null) }
        job = scope.launch {
            try {
                val cues = maker.make(current, s.provider, s.arabic) { done, total ->
                    mutable.update { it.copy(done = done, total = total) }
                }
                val latest = project() ?: current
                val (updated, count) = addCues(latest, cues)
                if (count > 0) apply(updated)
                mutable.update { it.copy(running = false, added = count) }
            } catch (e: CancellationException) {
                mutable.update { it.copy(running = false) }
                throw e
            } catch (e: CoachException) {
                mutable.update { it.copy(running = false, problem = e.problem, detail = e.detail) }
            } catch (e: Exception) {
                mutable.update { it.copy(running = false, problem = CoachProblem.NETWORK) }
            }
        }
    }

    fun cancel() {
        job?.cancel()
        mutable.update { it.copy(running = false) }
    }
}

@Composable
fun CaptionsPanel(state: CaptionsState, controller: CaptionsController, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = MpDimens.SpaceL).testTag("captions-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.auto_captions_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            MpIconButton(MpIcons.Close, stringResource(R.string.common_close), onClose, Modifier.testTag("panel-close"))
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(bottom = MpDimens.SpaceL),
            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
        ) {
            Text(stringResource(R.string.auto_captions_intro), color = MpColors.Muted, style = MaterialTheme.typography.bodySmall)
            MpChoiceRow(
                options = AutoCaptions.supported,
                selected = state.provider,
                label = { stringResource(if (it == CoachProvider.GROQ) R.string.coach_groq else R.string.coach_gemini) },
                onSelect = controller::provider,
                tag = { "captions-${it.name.lowercase()}" },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.auto_captions_arabic), modifier = Modifier.weight(1f))
                Switch(state.arabic, controller::arabic, Modifier.testTag("captions-arabic"))
            }
            if (!state.hasKey) {
                Text(
                    stringResource(if (state.provider == CoachProvider.GROQ) R.string.coach_key_where_groq else R.string.coach_key_where_gemini),
                    style = MaterialTheme.typography.bodySmall,
                )
                var typed by rememberSaveable(state.provider) { mutableStateOf("") }
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it.trim().take(300) },
                    label = { Text(stringResource(R.string.coach_key_label)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth().testTag("captions-key"),
                )
                MpPrimaryButton(stringResource(R.string.coach_key_save), { controller.saveKey(typed) }, enabled = typed.length >= 10, icon = MpIcons.Key)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.coach_key_saved), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    MpIconAction(MpIcons.KeyOff, stringResource(R.string.coach_key_remove), controller::removeKey, style = MpActionStyle.DANGER)
                }
                Text(
                    stringResource(if (state.provider == CoachProvider.GROQ) R.string.auto_captions_sent_groq else R.string.auto_captions_sent_gemini),
                    color = MpColors.Muted,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (state.running) {
                    val fraction = if (state.total == 0) 0f else state.done.toFloat() / state.total
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.auto_captions_working, state.done, state.total.coerceAtLeast(1)))
                    MpIconAction(MpIcons.Close, stringResource(R.string.common_cancel), controller::cancel)
                } else {
                    MpPrimaryButton(
                        stringResource(R.string.auto_captions_run),
                        controller::run,
                        Modifier.fillMaxWidth().testTag("captions-run"),
                        icon = MpIcons.Text,
                    )
                }
            }
            state.added?.let {
                Text(
                    if (it == 0) stringResource(R.string.auto_captions_none) else stringResource(R.string.auto_captions_added, it),
                    color = if (it == 0) MpColors.Muted else MpColors.OnSurface,
                )
            }
            state.problem?.let { problem ->
                Text(problemText(problem, state.detail), color = MpColors.Danger)
            }
            Text(stringResource(R.string.auto_captions_check), color = MpColors.Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun problemText(problem: CoachProblem, detail: String): String = when (problem) {
    CoachProblem.KEY_REJECTED -> stringResource(R.string.coach_problem_key)
    CoachProblem.NO_CREDIT -> stringResource(R.string.coach_problem_credit)
    CoachProblem.TOO_MANY -> stringResource(R.string.coach_problem_too_many)
    CoachProblem.BUSY -> stringResource(R.string.coach_problem_busy)
    CoachProblem.REFUSED -> stringResource(R.string.coach_problem_refused)
    CoachProblem.NETWORK -> stringResource(R.string.coach_problem_network)
    CoachProblem.UNREADABLE -> stringResource(R.string.coach_problem_unreadable)
    CoachProblem.NO_VIDEO -> stringResource(R.string.auto_captions_no_sound)
}
