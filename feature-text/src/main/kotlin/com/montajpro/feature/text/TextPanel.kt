package com.montajpro.feature.text

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.montajpro.core.model.TextAlignSpec
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.ui.CaptionFonts
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpLabeledSlider
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.R

private val TextColors = listOf<Long>(
    0xFFFFFFFF, 0xFF000000, 0xFFA78BFA, 0xFF3AA8FF, 0xFF3DD9A0, 0xFFFBBF24, 0xFFFF6B7A,
)
private val BackgroundColors = listOf<Long>(0x00000000, 0xB3000000, 0xE6FFFFFF, 0xE67C3AED, 0xE62F6FED)

/**
 * Adds or edits a caption. With [isNew] the caption is created only when the user confirms;
 * otherwise every change is applied to the selected caption at once.
 */
@Composable
fun TextPanel(
    clipId: String?,
    text: String,
    style: TextStyleSpec,
    onTextChange: (String) -> Unit,
    onStyleChange: (TextStyleSpec) -> Unit,
    onAdd: () -> Unit,
    onGestureEnd: () -> Unit,
    onClose: () -> Unit,
    onImportSubtitles: () -> Unit,
    onExportSubtitles: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isNew = clipId == null
    var value by remember(clipId) { mutableStateOf(text) }
    // Keeps the field in step with undo and redo.
    LaunchedEffect(text) { if (text != value && text.isNotBlank()) value = text }

    // A choice is a whole gesture, so that each one gets its own undo step.
    val choose: (TextStyleSpec) -> Unit = {
        onStyleChange(it)
        onGestureEnd()
    }

    // Removing a focused field does not always take the keyboard with it, so it is closed by hand.
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val dismissKeyboard = {
        keyboard?.hide()
        focus.clearFocus()
    }

    Column(modifier.fillMaxWidth().padding(horizontal = MpDimens.SpaceL)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (isNew) R.string.text_add_title else R.string.text_edit_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            MpIconButton(
                MpIcons.Close,
                stringResource(R.string.common_close),
                {
                    dismissKeyboard()
                    onClose()
                },
                Modifier.testTag("panel-close"),
            )
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(bottom = MpDimens.SpaceL),
            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = {
                    value = it.take(500)
                    onTextChange(value)
                },
                label = { Text(stringResource(R.string.text_field_label)) },
                maxLines = 4,
                modifier = Modifier.fillMaxWidth().testTag("text-input"),
            )
            if (isNew) {
                MpPrimaryButton(
                    text = stringResource(R.string.text_add_action),
                    onClick = {
                        dismissKeyboard()
                        onAdd()
                    },
                    enabled = value.isNotBlank(),
                    icon = MpIcons.Plus,
                    modifier = Modifier.fillMaxWidth().testTag("text-add"),
                )
            }

            Text(stringResource(R.string.text_font), style = MaterialTheme.typography.labelMedium)
            MpChoiceRow(
                options = CaptionFonts.all,
                selected = CaptionFonts.byId(style.font),
                label = { it.label },
                onSelect = { choose(style.copy(font = it.id)) },
            )
            MpChoiceRow(
                options = TextAlignSpec.entries,
                selected = style.align,
                label = {
                    stringResource(
                        when (it) {
                            TextAlignSpec.START -> R.string.text_align_start
                            TextAlignSpec.CENTER -> R.string.text_align_center
                            TextAlignSpec.END -> R.string.text_align_end
                        },
                    )
                },
                onSelect = { choose(style.copy(align = it)) },
            )
            SwitchRow(stringResource(R.string.text_bold), style.bold) { choose(style.copy(bold = it)) }
            SwitchRow(stringResource(R.string.text_shadow), style.shadow) { choose(style.copy(shadow = it)) }

            Text(stringResource(R.string.text_color), style = MaterialTheme.typography.labelMedium)
            Swatches(TextColors, style.colorArgb) { choose(style.copy(colorArgb = it)) }
            Text(stringResource(R.string.text_background), style = MaterialTheme.typography.labelMedium)
            Swatches(BackgroundColors, style.backgroundArgb) { choose(style.copy(backgroundArgb = it)) }

            MpLabeledSlider(
                label = stringResource(R.string.text_size),
                value = style.sizePermille,
                range = 20..200,
                onChange = { onStyleChange(style.copy(sizePermille = it)) },
                onChangeFinished = onGestureEnd,
            )
            MpLabeledSlider(
                label = stringResource(R.string.text_stroke),
                value = style.strokePermille,
                range = 0..150,
                onChange = { onStyleChange(style.copy(strokePermille = it)) },
                onChangeFinished = onGestureEnd,
            )
            if (style.strokePermille > 0) {
                Swatches(TextColors, style.strokeColorArgb) { choose(style.copy(strokeColorArgb = it)) }
            }
            MpLabeledSlider(
                label = stringResource(R.string.text_position_x),
                value = style.posXPermille,
                range = 0..1000,
                onChange = { onStyleChange(style.copy(posXPermille = it)) },
                onChangeFinished = onGestureEnd,
                valueText = "${style.posXPermille / 10}%",
                resetTo = 500,
            )
            MpLabeledSlider(
                label = stringResource(R.string.text_position_y),
                value = style.posYPermille,
                range = 0..1000,
                onChange = { onStyleChange(style.copy(posYPermille = it)) },
                onChangeFinished = onGestureEnd,
                valueText = "${style.posYPermille / 10}%",
                resetTo = 500,
            )
            MpLabeledSlider(
                label = stringResource(R.string.text_rotation),
                value = style.rotationDegrees,
                range = -180..180,
                onChange = { onStyleChange(style.copy(rotationDegrees = it)) },
                onChangeFinished = onGestureEnd,
                valueText = "${style.rotationDegrees}°",
                resetTo = 0,
            )
            MpLabeledSlider(
                label = stringResource(R.string.text_opacity),
                value = style.opacityPercent,
                range = 0..100,
                onChange = { onStyleChange(style.copy(opacityPercent = it)) },
                onChangeFinished = onGestureEnd,
                valueText = "${style.opacityPercent}%",
            )
            MpLabeledSlider(
                label = stringResource(R.string.text_letter_spacing),
                value = style.letterSpacingPermille,
                range = 0..300,
                onChange = { onStyleChange(style.copy(letterSpacingPermille = it)) },
                onChangeFinished = onGestureEnd,
                resetTo = 0,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                TextButton(onClick = onImportSubtitles) { Text(stringResource(R.string.text_import_srt)) }
                TextButton(onClick = onExportSubtitles) { Text(stringResource(R.string.text_export_srt)) }
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.semantics { contentDescription = label })
    }
}

@Composable
private fun Swatches(colors: List<Long>, current: Long, onPick: (Long) -> Unit) {
    val none = stringResource(R.string.text_none)
    val colorName = stringResource(R.string.text_color)
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        colors.forEach { color ->
            val isSelected = color == current
            val transparent = color ushr 24 == 0L
            val description = if (transparent) none else "$colorName #%06X".format(color and 0xFFFFFF)
            Box(
                Modifier
                    .size(MpDimens.Touch)
                    .clip(CircleShape)
                    .clickable { onPick(color) }
                    .semantics {
                        contentDescription = description
                        selected = isSelected
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (transparent) MpColors.SurfaceHigh else Color(color))
                        .border(
                            if (isSelected) 3.dp else 1.dp,
                            if (isSelected) MpColors.VioletLight else MpColors.Outline,
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (transparent) Text("—", color = MpColors.Muted)
                }
            }
        }
    }
}
