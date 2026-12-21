package com.montajpro.feature.tactics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.montajpro.core.time.TimeFormat
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpConfirmDialog
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpTextDialog
import com.montajpro.ui.R
import com.montajpro.ui.ltr

/** Every element, the one drawn on top first. */
@Composable
internal fun ElementList(viewModel: TacticStudioViewModel, state: StudioUiState) {
    Column(Modifier.fillMaxSize().testTag("tactics-elements")) {
        Row(Modifier.fillMaxWidth().padding(start = MpDimens.SpaceM), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.tactics_elements_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            if (state.elements.isNotEmpty()) {
                var confirming by rememberSaveable { mutableStateOf(false) }
                var naming by rememberSaveable { mutableStateOf(false) }
                MpIconButton(
                    MpIcons.SaveTactic, stringResource(R.string.tactics_library_save), { naming = true },
                    Modifier.testTag("tactics-library-save"),
                )
                if (naming) {
                    MpTextDialog(
                        title = stringResource(R.string.tactics_library_name),
                        initial = stringResource(R.string.tactics_library_default_name),
                        onConfirm = { name ->
                            viewModel.saveToLibrary(name)
                            naming = false
                        },
                        onDismiss = { naming = false },
                    )
                }
                MpIconButton(
                    MpIcons.SelectMany, stringResource(R.string.tactics_multi), viewModel::toggleMulti,
                    Modifier.testTag("tactics-multi"),
                )
                MpIconButton(
                    MpIcons.EyeOff, stringResource(R.string.tactics_hide_all), { viewModel.setAllHidden(true) },
                    Modifier.testTag("tactics-hide-all"),
                )
                MpIconButton(
                    MpIcons.Eye, stringResource(R.string.tactics_show_all), { viewModel.setAllHidden(false) },
                    Modifier.testTag("tactics-show-all"),
                )
                MpIconButton(
                    MpIcons.Trash, stringResource(R.string.tactics_clear_all), { confirming = true },
                    Modifier.testTag("tactics-clear-all"), tint = MpColors.Danger,
                )
                if (confirming) {
                    MpConfirmDialog(
                        title = stringResource(R.string.tactics_clear_all_title),
                        body = stringResource(R.string.tactics_clear_all_body),
                        confirmLabel = stringResource(R.string.tactics_clear_all),
                        onConfirm = {
                            confirming = false
                            viewModel.clearAll()
                        },
                        onDismiss = { confirming = false },
                    )
                }
            }
            MpIconButton(
                MpIcons.Close,
                stringResource(R.string.common_close),
                { viewModel.openList(false) },
                Modifier.testTag("tactics-list-close"),
            )
        }
        if (state.elements.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.tactics_elements_empty),
                    color = MpColors.Muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(MpDimens.SpaceL),
                )
            }
            return@Column
        }
        val ordered = state.elements.asReversed()
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
        ) {
            ordered.forEachIndexed { index, element ->
                key(element.clip.id) {
                    ElementRow(
                        viewModel,
                        element,
                        selected = element.clip.id == state.selectedId,
                        isTop = index == 0,
                        isBottom = index == ordered.lastIndex,
                    )
                }
            }
        }
    }
}

@Composable
private fun ElementRow(
    viewModel: TacticStudioViewModel,
    element: StudioElement,
    selected: Boolean,
    isTop: Boolean,
    isBottom: Boolean,
) {
    val track = element.track
    Column(
        Modifier
            .fillMaxWidth()
            .background(if (selected) MpColors.SurfaceHigh else MpColors.Surface)
            .clickable { viewModel.select(element.clip.id) }
            .testTag("tactics-element")
            .padding(start = MpDimens.SpaceM),
    ) {
        Row(Modifier.padding(top = MpDimens.SpaceS), verticalAlignment = Alignment.CenterVertically) {
            Spacer(
                Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(Color(element.spec.style.color)),
            )
            Spacer(Modifier.width(MpDimens.SpaceS))
            Text(
                elementName(element.spec),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                ltr(
                    TimeFormat.precise(element.clip.startUs) + " – " + TimeFormat.precise(element.clip.endUs),
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MpColors.Muted,
                modifier = Modifier.padding(horizontal = MpDimens.SpaceS),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            MpIconButton(
                if (track.muted) MpIcons.EyeOff else MpIcons.Eye,
                stringResource(if (track.muted) R.string.tactics_show else R.string.tactics_hide),
                { viewModel.toggleHidden(element) },
                Modifier.testTag("tactics-element-eye"),
                tint = if (track.muted) MpColors.Muted else MpColors.OnSurface,
            )
            MpIconButton(
                if (track.locked) MpIcons.Lock else MpIcons.Unlock,
                stringResource(if (track.locked) R.string.track_unlock else R.string.track_lock),
                { viewModel.toggleLocked(element) },
                Modifier.testTag("tactics-element-lock"),
                tint = if (track.locked) MpColors.Warning else MpColors.OnSurface,
            )
            MpIconButton(
                MpIcons.Up,
                stringResource(R.string.tactics_layer_up),
                { viewModel.moveLayer(element, up = true) },
                Modifier.testTag("tactics-element-up"),
                enabled = !isTop,
            )
            MpIconButton(
                MpIcons.Down,
                stringResource(R.string.tactics_layer_down),
                { viewModel.moveLayer(element, up = false) },
                Modifier.testTag("tactics-element-down"),
                enabled = !isBottom,
            )
            Spacer(Modifier.weight(1f))
            MpIconButton(
                MpIcons.Trash,
                stringResource(R.string.tool_delete),
                { viewModel.delete(element) },
                Modifier.testTag("tactics-element-delete"),
                enabled = !track.locked,
            )
        }
    }
}
