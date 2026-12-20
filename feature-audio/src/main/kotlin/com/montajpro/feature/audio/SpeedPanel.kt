package com.montajpro.feature.audio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.montajpro.core.model.Clip
import com.montajpro.core.model.ClipSpeed
import com.montajpro.core.model.SpeedCurve
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpLabeledSlider
import com.montajpro.ui.R
import com.montajpro.ui.ltr

/** How fast a video of the video track plays, and whether its voice keeps its pitch. */
@Composable
fun SpeedPanel(
    clip: Clip,
    onSpeed: (percent: Int, keepPitch: Boolean) -> Unit,
    onCurve: (SpeedCurve) -> Unit,
    onGestureEnd: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    /** Sets the speed that makes the clip last this long. */
    onLength: ((Long) -> Unit)? = null,
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = MpDimens.SpaceL).testTag("speed-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.speed_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            MpIconButton(MpIcons.Close, stringResource(R.string.common_close), onClose, Modifier.testTag("panel-close"))
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(bottom = MpDimens.SpaceL),
            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
        ) {
            MpChoiceRow(
                options = ClipSpeed.PRESETS,
                selected = clip.speedPercent.takeIf { it in ClipSpeed.PRESETS },
                label = { ltr(speedText(it)) },
                onSelect = {
                    onSpeed(it, clip.keepPitch)
                    onGestureEnd()
                },
                tag = { "speed-$it" },
            )
            if (onLength != null) {
                Text(stringResource(R.string.cc_length_title), style = MaterialTheme.typography.labelLarge)
                LengthField(clip.durationUs, onLength)
            }
            Text(stringResource(R.string.speed_curve_title), style = MaterialTheme.typography.labelLarge)
            MpChoiceRow(
                options = SpeedCurve.entries,
                selected = clip.speedCurve,
                label = { stringResource(curveName(it)) },
                onSelect = {
                    onCurve(it)
                    onGestureEnd()
                },
                tag = { "speed-curve-${it.name.lowercase()}" },
            )
            MpLabeledSlider(
                label = stringResource(R.string.speed_exact),
                value = clip.speedPercent,
                range = ClipSpeed.MIN_PERCENT..ClipSpeed.MAX_PERCENT,
                onChange = { onSpeed(it, clip.keepPitch) },
                onChangeFinished = onGestureEnd,
                valueText = speedText(clip.speedPercent),
                resetTo = ClipSpeed.NORMAL,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.speed_keep_pitch), modifier = Modifier.weight(1f))
                Switch(
                    checked = clip.keepPitch,
                    onCheckedChange = {
                        onSpeed(clip.speedPercent, it)
                        onGestureEnd()
                    },
                    modifier = Modifier.testTag("speed-keep-pitch"),
                )
            }
            Text(
                stringResource(R.string.speed_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MpColors.Muted,
            )
        }
    }
}

private fun curveName(curve: SpeedCurve): Int = when (curve) {
    SpeedCurve.NONE -> R.string.speed_curve_none
    SpeedCurve.RAMP_UP -> R.string.speed_curve_ramp_up
    SpeedCurve.RAMP_DOWN -> R.string.speed_curve_ramp_down
    SpeedCurve.BULLET -> R.string.speed_curve_bullet
    SpeedCurve.MONTAGE -> R.string.speed_curve_montage
    SpeedCurve.HERO -> R.string.speed_curve_hero
    SpeedCurve.FLASH_IN -> R.string.speed_curve_flash_in
    SpeedCurve.FLASH_OUT -> R.string.speed_curve_flash_out
}

private fun speedText(percent: Int): String {
    val whole = percent / 100
    val part = percent % 100
    return if (part == 0) "${whole}x" else "$whole.${part.toString().padStart(2, '0').trimEnd('0')}x"
}

/** A box for the length a video should last, used by the speed panel. */
@Composable
internal fun LengthField(currentUs: Long, onLength: (Long) -> Unit) {
    var text by androidx.compose.runtime.remember(currentUs) { androidx.compose.runtime.mutableStateOf(String.format(java.util.Locale.US, "%.1f", currentUs / 1_000_000.0)) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
        androidx.compose.material3.OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(7) },
            singleLine = true,
            label = { Text(stringResource(R.string.cc_length_label)) },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
            ),
            modifier = Modifier.weight(1f).testTag("speed-length"),
        )
        com.montajpro.ui.MpActionButton(
            MpIcons.Check,
            stringResource(R.string.cc_length_apply),
            {
                text.replace(',', '.').replace('٫', '.').toDoubleOrNull()?.let { onLength((it * 1_000_000).toLong()) }
            },
            Modifier.testTag("speed-length-apply"),
            style = com.montajpro.ui.MpActionStyle.PRIMARY,
        )
    }
}
