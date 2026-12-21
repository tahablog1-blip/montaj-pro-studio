package com.montajpro.feature.templates

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.montajpro.core.model.Project
import com.montajpro.ui.MpBanner
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.R

/**
 * One template before it is used: what it looks like in motion, its words, and the way on to the
 * user's own pictures.
 *
 * @param preview plays a project; supplied by the app, which has the editor's player.
 * @param scroll kept by the caller, so that the place is not lost while the picker is open.
 */
@Composable
fun TemplateDetailScreen(
    viewModel: TemplateDetailViewModel,
    preview: @Composable (Project, Modifier) -> Unit,
    scroll: ScrollState,
    onBack: () -> Unit,
) {
    val template = viewModel.template
    val arabic = inArabic()
    LaunchedEffect(arabic) { viewModel.setLanguage(arabic) }

    Surface(Modifier.fillMaxSize(), color = MpColors.Background) {
        Box(Modifier.systemBarsPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MpIconButton(MpIcons.Back, stringResource(R.string.common_back), onBack)
                    Text(
                        template.name.of(arabic),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BoxWithConstraints(Modifier.weight(1f)) {
                    // A share of what is left, so that the picture gives way to the keyboard.
                    val previewHeight = maxHeight * 0.5f
                    Column(Modifier.fillMaxSize()) {
                        val stage = Modifier.fillMaxWidth().height(previewHeight)
                        val film = viewModel.preview
                        if (film != null) {
                            preview(film, stage)
                        } else {
                            Box(stage.background(Color.Black), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(scroll)
                                .padding(MpDimens.SpaceL),
                            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceM),
                        ) {
                            About(viewModel, arabic)
                            Texts(viewModel, arabic)
                            FillSwitch(viewModel)
                            Music(viewModel)
                        }
                    }
                }
                viewModel.message?.let { message ->
                    MpBanner(
                        message = when (message) {
                            is TemplateMessage.TooFew ->
                                stringResource(R.string.template_too_few, message.needed, message.chosen)
                            TemplateMessage.Failed -> stringResource(R.string.template_failed)
                        },
                        onDismiss = viewModel::dismissMessage,
                        isError = true,
                        modifier = Modifier.padding(horizontal = MpDimens.SpaceL),
                    )
                }
                MpPrimaryButton(
                    text = stringResource(R.string.template_use),
                    onClick = viewModel::pickMedia,
                    icon = MpIcons.Plus,
                    modifier = Modifier.fillMaxWidth().padding(MpDimens.SpaceM).testTag("template-use"),
                )
            }
        }
    }
}

@Composable
private fun About(viewModel: TemplateDetailViewModel, arabic: Boolean) {
    val template = viewModel.template
    Column {
        Text(template.about.of(arabic), style = MaterialTheme.typography.bodyMedium)
        Text(
            "${ratioText(template.aspect)}  ·  ${shotsText(template)}",
            style = MaterialTheme.typography.labelMedium,
            color = MpColors.VioletLight,
        )
        Text(
            stringResource(R.string.template_preview_note),
            style = MaterialTheme.typography.bodySmall,
            color = MpColors.Muted,
        )
    }
}

@Composable
private fun Texts(viewModel: TemplateDetailViewModel, arabic: Boolean) {
    val slots = viewModel.template.texts
    if (slots.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
        Text(stringResource(R.string.template_texts), style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(R.string.template_texts_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MpColors.Muted,
        )
        slots.forEach { slot ->
            OutlinedTextField(
                value = viewModel.texts[slot.id] ?: slot.sample.of(arabic),
                onValueChange = { viewModel.setText(slot.id, it) },
                label = { Text(slot.label.of(arabic)) },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth().testTag("template-text-${slot.id}"),
            )
        }
    }
}

@Composable
private fun FillSwitch(viewModel: TemplateDetailViewModel) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = viewModel.fill, role = Role.Switch, onValueChange = viewModel::changeFill)
            .padding(vertical = MpDimens.SpaceXs)
            .testTag("template-fill"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.template_fill), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(R.string.template_fill_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MpColors.Muted,
            )
        }
        Spacer(Modifier.width(MpDimens.SpaceM))
        Switch(checked = viewModel.fill, onCheckedChange = null)
    }
}

@Composable
private fun Music(viewModel: TemplateDetailViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs)) {
        Text(stringResource(R.string.template_music), style = MaterialTheme.typography.titleSmall)
        val music = viewModel.music
        if (music == null) {
            OutlinedButton(onClick = viewModel::pickMusic, modifier = Modifier.testTag("template-music")) {
                Icon(MpIcons.Music, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(MpDimens.SpaceS))
                Text(stringResource(R.string.template_music_pick))
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(MpIcons.Music, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(MpDimens.SpaceS))
                Text(
                    music.name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                MpIconButton(MpIcons.Close, stringResource(R.string.template_music_remove), viewModel::removeMusic)
            }
        }
    }
}
