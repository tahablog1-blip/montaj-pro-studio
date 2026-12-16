package com.montajpro.feature.tactics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.montajpro.ai.CoachStep
import com.montajpro.core.coach.CoachDraw
import com.montajpro.core.coach.CoachProblem
import com.montajpro.core.coach.CoachProvider
import com.montajpro.core.coach.CoachReading
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.R
import java.util.Locale

/** A written reading of the attacks, key moments and defending, by an online AI with the user's own key. */
@Composable
internal fun CoachPanel(viewModel: TacticStudioViewModel, coach: CoachUi) {
    // The title and its close button stay in view while the rest scrolls under them.
    Column(Modifier.fillMaxSize().testTag("tactics-coach")) {
        Row(
            Modifier.fillMaxWidth().padding(start = MpDimens.SpaceM, end = MpDimens.SpaceM, top = MpDimens.SpaceS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.coach_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            MpIconButton(MpIcons.Close, stringResource(R.string.common_close), viewModel::closeCoach, Modifier.testTag("coach-close"))
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(MpDimens.SpaceM),
            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
        ) {
            val reading = coach.reading
            when {
                coach.working -> Working(viewModel, coach)
                reading != null -> Reading(viewModel, reading)
                else -> Setup(viewModel, coach)
            }
        }
    }
}

@Composable
private fun Setup(viewModel: TacticStudioViewModel, coach: CoachUi) {
    Text(stringResource(R.string.coach_intro), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
    Text(stringResource(R.string.coach_service), style = MaterialTheme.typography.labelMedium)
    MpChoiceRow(
        options = CoachProvider.entries,
        selected = coach.provider,
        label = { stringResource(it.labelRes) },
        onSelect = viewModel::setCoachProvider,
        tag = { "coach-provider-$it" },
    )
    if (coach.hasKey) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.coach_key_saved),
                style = MaterialTheme.typography.bodySmall,
                color = MpColors.Muted,
                modifier = Modifier.weight(1f).testTag("coach-key-saved"),
            )
            TextButton(onClick = viewModel::removeCoachKey, modifier = Modifier.testTag("coach-key-remove")) {
                Text(stringResource(R.string.coach_key_remove))
            }
        }
    } else {
        Text(
            stringResource(
                when (coach.provider) {
                    CoachProvider.GEMINI -> R.string.coach_key_where_gemini
                    CoachProvider.CLAUDE -> R.string.coach_key_where_claude
                    CoachProvider.GROQ -> R.string.coach_key_where_groq
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MpColors.Muted,
        )
        var typed by rememberSaveable(coach.provider) { mutableStateOf("") }
        OutlinedTextField(
            value = typed,
            onValueChange = { typed = it.trim().take(300) },
            label = { Text(stringResource(R.string.coach_key_label)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth().testTag("coach-key"),
        )
        MpPrimaryButton(
            stringResource(R.string.coach_key_save),
            onClick = {
                viewModel.saveCoachKey(typed)
                typed = ""
            },
            enabled = typed.length >= 20,
            modifier = Modifier.fillMaxWidth().testTag("coach-key-save"),
        )
    }
    Text(stringResource(R.string.coach_length), style = MaterialTheme.typography.labelMedium)
    MpChoiceRow(
        options = CoachUi.LENGTHS,
        selected = coach.lengthSeconds,
        label = { stringResource(R.string.coach_seconds, it) },
        onSelect = viewModel::setCoachLength,
        tag = { "coach-length-$it" },
    )
    Text(
        stringResource(
            when (coach.provider) {
                CoachProvider.GEMINI -> R.string.coach_sent_gemini
                CoachProvider.CLAUDE -> R.string.coach_sent_claude
                CoachProvider.GROQ -> R.string.coach_sent_groq
            },
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MpColors.Muted,
        modifier = Modifier.testTag("coach-notice"),
    )
    coach.problem?.let {
        Text(
            stringResource(it.labelRes),
            style = MaterialTheme.typography.bodySmall,
            color = MpColors.Warning,
            modifier = Modifier.testTag("coach-problem"),
        )
        if (coach.problemDetail.isNotBlank()) {
            Text(
                stringResource(R.string.coach_problem_said, coach.problemDetail),
                style = MaterialTheme.typography.bodySmall,
                color = MpColors.Muted,
                modifier = Modifier.testTag("coach-problem-detail"),
            )
        }
    }
    MpPrimaryButton(
        stringResource(R.string.coach_run),
        onClick = viewModel::runCoach,
        icon = MpIcons.Sparkle,
        enabled = coach.hasKey,
        modifier = Modifier.fillMaxWidth().testTag("coach-run"),
    )
}

@Composable
private fun Working(viewModel: TacticStudioViewModel, coach: CoachUi) {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    Text(
        when (coach.step) {
            CoachStep.ASKING -> stringResource(R.string.coach_asking, stringResource(coach.provider.labelRes))
            else -> stringResource(R.string.coach_reading_video, (coach.progress * 100).toInt())
        },
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.testTag("coach-working"),
    )
    if (coach.step == CoachStep.READING_VIDEO) {
        LinearProgressIndicator(progress = { coach.progress }, modifier = Modifier.fillMaxWidth())
    } else {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = viewModel::cancelCoach, modifier = Modifier.testTag("coach-cancel")) {
            Text(stringResource(R.string.common_cancel))
        }
    }
}

@Composable
private fun Reading(viewModel: TacticStudioViewModel, reading: CoachReading) {
    if (reading.summary.isNotBlank()) {
        Text(reading.summary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("coach-summary"))
    }
    Text(stringResource(R.string.coach_tap_hint), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
    if (reading.attacks.isNotEmpty()) {
        Heading(R.string.coach_attacks)
        reading.attacks.forEach { a ->
            Item(a.from, a.team, a.title, a.explanation, "${clock(a.from)}–${clock(a.to)}", null, { viewModel.coachSeek(a.from) }, {})
        }
    }
    if (reading.moments.isNotEmpty()) {
        Heading(R.string.coach_moments)
        reading.moments.forEach { m ->
            Item(m.at, m.team, m.title, m.explanation, clock(m.at), m.draw.takeIf { it.plan != null },
                { viewModel.coachSeek(m.at) }, { viewModel.coachDraw(m.at, m.draw) })
        }
    }
    if (reading.defence.isNotEmpty()) {
        Heading(R.string.coach_defence)
        reading.defence.forEach { d ->
            Item(d.at, d.team, d.title, d.explanation, clock(d.at), null, { viewModel.coachSeek(d.at) }, {})
        }
    }
    if (reading.advice.isNotEmpty()) {
        Heading(R.string.coach_advice)
        reading.advice.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
    }
    Text(stringResource(R.string.coach_caution), style = MaterialTheme.typography.labelSmall, color = MpColors.Muted)
    TextButton(onClick = viewModel::coachAgain, modifier = Modifier.testTag("coach-again")) {
        Text(stringResource(R.string.coach_again))
    }
}

@Composable
private fun Heading(text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = MpDimens.SpaceS))
}

@Composable
private fun Item(
    at: Double,
    team: Int,
    title: String,
    explanation: String,
    time: String,
    draw: CoachDraw?,
    onSeek: () -> Unit,
    onDraw: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MpColors.SurfaceHigh, MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onSeek)
            .padding(MpDimens.SpaceS)
            .testTag("coach-item-$at"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title.ifBlank { stringResource(teamLabel(team)) },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text("$time · ${stringResource(teamLabel(team))}", style = MaterialTheme.typography.labelSmall, color = MpColors.VioletLight)
        }
        if (explanation.isNotBlank()) Text(explanation, style = MaterialTheme.typography.bodySmall)
        if (draw != null) {
            TextButton(onClick = onDraw, modifier = Modifier.testTag("coach-draw-$at")) {
                Text(stringResource(R.string.coach_draw, stringResource(draw.plan!!.labelRes)))
            }
        }
    }
}

private fun teamLabel(team: Int) = when (team) {
    0 -> R.string.coach_team_a
    1 -> R.string.coach_team_b
    else -> R.string.coach_team_both
}

private fun clock(seconds: Double): String {
    val s = seconds.toInt()
    return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
}

internal val CoachProvider.labelRes: Int
    get() = when (this) {
        CoachProvider.GEMINI -> R.string.coach_gemini
        CoachProvider.CLAUDE -> R.string.coach_claude
        CoachProvider.GROQ -> R.string.coach_groq
    }

internal val CoachProblem.labelRes: Int
    get() = when (this) {
        CoachProblem.KEY_REJECTED -> R.string.coach_problem_key
        CoachProblem.NO_CREDIT -> R.string.coach_problem_credit
        CoachProblem.TOO_MANY -> R.string.coach_problem_too_many
        CoachProblem.BUSY -> R.string.coach_problem_busy
        CoachProblem.REFUSED -> R.string.coach_problem_refused
        CoachProblem.NETWORK -> R.string.coach_problem_network
        CoachProblem.UNREADABLE -> R.string.coach_problem_unreadable
        CoachProblem.NO_VIDEO -> R.string.coach_problem_no_video
    }
