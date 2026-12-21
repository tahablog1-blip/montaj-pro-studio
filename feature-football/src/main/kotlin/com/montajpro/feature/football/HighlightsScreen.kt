@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.montajpro.feature.football

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.montajpro.core.graphics.GraphicCatalog
import com.montajpro.core.graphics.HighlightKind
import com.montajpro.core.graphics.HighlightStep
import com.montajpro.core.graphics.Highlights
import com.montajpro.core.graphics.TeamSide
import com.montajpro.core.graphics.Uses
import com.montajpro.core.time.TimeFormat
import com.montajpro.ui.MpActionButton
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpLabeledSlider
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.R

private const val STEP_PIXELS = 360

/** Builds a match summary from ready steps, which can be reordered, removed and added to. */
@Composable
internal fun HighlightsScreen(
    context: StudioContext,
    actions: StudioActions,
    viewModel: FootballViewModel,
    frame: ImageBitmap?,
    onClose: () -> Unit,
) {
    val steps = viewModel.highlights
    var adding by remember { mutableStateOf(false) }

    fun change(index: Int, next: HighlightStep) {
        viewModel.highlights = steps.mapIndexed { i, step -> if (i == index) next else step }
    }

    fun move(from: Int, to: Int) {
        val list = steps.toMutableList()
        list.add(to, list.removeAt(from))
        viewModel.highlights = list
    }

    Column(Modifier.fillMaxSize().testTag("fb-highlights")) {
        PageBar(stringResource(R.string.fb_highlights), onClose)
        LazyColumn(
            Modifier.weight(1f).testTag("fb-highlights-list"),
            contentPadding = PaddingValues(MpDimens.SpaceM),
            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceM),
        ) {
            item { Hint(stringResource(R.string.fb_highlights_hint)) }
            itemsIndexed(steps) { index, step ->
                StepCard(
                    index = index,
                    step = step,
                    count = steps.size,
                    context = context,
                    viewModel = viewModel,
                    frame = frame,
                    onChange = { change(index, it) },
                    onUp = { move(index, index - 1) },
                    onDown = { move(index, index + 1) },
                    onRemove = { viewModel.highlights = steps.filterIndexed { i, _ -> i != index } },
                )
            }
            item {
                Box {
                    MpActionButton(
                        MpIcons.Plus,
                        stringResource(R.string.fb_step_add),
                        { adding = true },
                        Modifier.testTag("fb-step-add"),
                    )
                    DropdownMenu(expanded = adding, onDismissRequest = { adding = false }) {
                        HighlightKind.entries.forEach { kind ->
                            DropdownMenuItem(
                                text = { Text(stringResource(stepName(kind))) },
                                onClick = {
                                    adding = false
                                    viewModel.highlights = steps + Highlights.step(kind)
                                },
                            )
                        }
                    }
                }
            }
        }
        Column(Modifier.padding(MpDimens.SpaceS)) {
            val total = steps.sumOf { it.durationUs }
            Text(
                stringResource(R.string.fb_highlights_total, "\u2066${TimeFormat.precise(total)}\u2069"),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.testTag("fb-highlights-total"),
            )
            if (!context.hasVideo) {
                Hint(stringResource(R.string.fb_needs_video))
            } else if (total > context.remainingUs) {
                Text(
                    stringResource(R.string.fb_highlights_long),
                    style = MaterialTheme.typography.bodySmall,
                    color = MpColors.Warning,
                )
            }
            MpPrimaryButton(
                text = stringResource(R.string.fb_highlights_add),
                onClick = { actions.addHighlights(steps) },
                enabled = context.hasVideo && steps.isNotEmpty(),
                icon = MpIcons.Plus,
                modifier = Modifier.fillMaxWidth().testTag("fb-highlights-add"),
            )
        }
    }
}

@Composable
private fun StepCard(
    index: Int,
    step: HighlightStep,
    count: Int,
    context: StudioContext,
    viewModel: FootballViewModel,
    frame: ImageBitmap?,
    onChange: (HighlightStep) -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val template = GraphicCatalog.byId(step.spec.template) ?: return
    val name = stringResource(stepName(step.kind))
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MpColors.Surface)
            .padding(MpDimens.SpaceS)
            .testTag("fb-step-$index"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("\u2066${index + 1}\u2069. $name", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            MpIconButton(
                MpIcons.Up,
                stringResource(R.string.fb_step_up),
                onUp,
                Modifier.testTag("fb-step-$index-up"),
                enabled = index > 0,
            )
            MpIconButton(MpIcons.Down, stringResource(R.string.fb_step_down), onDown, enabled = index < count - 1)
            MpIconButton(
                MpIcons.Trash,
                stringResource(R.string.fb_step_remove),
                onRemove,
                Modifier.testTag("fb-step-$index-remove"),
            )
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            // Upright video would make each step taller than the screen.
            val width = if (context.aspect >= 1f) Modifier.fillMaxWidth() else Modifier.width(160.dp)
            GraphicPreview(
                spec = step.spec,
                match = context.match,
                durationUs = step.durationUs,
                size = previewSize(context.aspect, STEP_PIXELS),
                renderer = viewModel.renderer,
                background = frame,
                description = stringResource(R.string.fb_preview_of, name),
                modifier = width.aspectRatio(context.aspect).clip(MaterialTheme.shapes.small),
            )
        }
        Hint(stringResource(R.string.fb_step_design))
        MpChoiceRow(
            options = Highlights.choices(step.kind).map { it.id },
            selected = step.spec.template,
            label = { stringResource(templateName(it)) },
            onSelect = { onChange(step.copy(spec = step.spec.copy(template = it))) },
        )
        if (Uses.EVENT in template.uses) {
            EventChoice(step.spec.event) { onChange(step.copy(spec = step.spec.copy(event = it))) }
        }
        if (Uses.TEAM in template.uses) {
            TeamChoice(context, step.spec.team) { onChange(step.copy(spec = step.spec.copy(team = it))) }
        }
        if (Uses.PLAYER in template.uses) {
            PlayerChoice(context, step.spec.team, step.spec.player) {
                onChange(step.copy(spec = step.spec.copy(player = it)))
            }
        }
        val tenths = (step.durationUs / 100_000).toInt()
        MpLabeledSlider(
            label = stringResource(R.string.fb_duration),
            value = tenths,
            range = 10..150,
            onChange = { onChange(step.copy(durationUs = it * 100_000L)) },
            valueText = seconds(tenths),
        )
    }
}

/** The two sides, by the names the user gave them. */
@Composable
internal fun TeamChoice(context: StudioContext, selected: TeamSide, onSelect: (TeamSide) -> Unit) {
    MpChoiceRow(
        options = TeamSide.entries,
        selected = selected,
        label = { side ->
            context.match.team(side).name.ifBlank {
                stringResource(if (side == TeamSide.HOME) R.string.fb_home_team else R.string.fb_away_team)
            }
        },
        onSelect = onSelect,
        tag = { "fb-team-${it.name}" },
    )
}

/** The team's players by name; nothing is shown until some have been entered. */
@Composable
internal fun PlayerChoice(context: StudioContext, side: TeamSide, selected: Int, onSelect: (Int) -> Unit) {
    val players = context.match.team(side).players
    if (players.isEmpty()) {
        Hint(stringResource(R.string.fb_players_hint))
        return
    }
    MpChoiceRow(
        options = players.indices.toList(),
        selected = selected,
        label = { index ->
            val player = players[index]
            player.name.ifBlank { "\u2066#${if (player.number > 0) player.number else index + 1}\u2069" }
        },
        onSelect = onSelect,
        tag = { "fb-player-$it" },
    )
}
