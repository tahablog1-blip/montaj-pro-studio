package com.montajpro.feature.effects

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.montajpro.core.grade.HslBand
import com.montajpro.core.model.ColorSpec
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpLabeledSlider
import com.montajpro.ui.R

/** Changes one colour at a time: pick its dot, then turn its hue, saturation and lightness. */
@Composable
internal fun HslSection(color: ColorSpec, actions: LookActions) {
    var bandIndex by rememberSaveable { mutableIntStateOf(0) }
    val band = HslBand.entries[bandIndex]
    val shift = color.hsl.shift(band)
    Text(
        stringResource(R.string.hsl_title),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = MpDimens.SpaceM, bottom = MpDimens.SpaceS),
    )
    Row(
        Modifier.fillMaxWidth().testTag("hsl-bands"),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        HslBand.entries.forEachIndexed { index, b ->
            val name = stringResource(bandLabel(b))
            val changed = !color.hsl.shift(b).isNeutral
            Box(
                Modifier
                    .size(MpDimens.Touch)
                    .clip(CircleShape)
                    .clickable { bandIndex = index }
                    .semantics { contentDescription = name; selected = index == bandIndex }
                    .testTag("hsl-band-${b.name}"),
            ) {
                Box(
                    Modifier
                        .size(if (index == bandIndex) 30.dp else 24.dp)
                        .align(androidx.compose.ui.Alignment.Center)
                        .clip(CircleShape)
                        .background(swatch(b))
                        .then(
                            if (index == bandIndex || changed) {
                                Modifier.border(2.dp, if (index == bandIndex) MpColors.OnSurface else MpColors.VioletLight, CircleShape)
                            } else {
                                Modifier
                            },
                        ),
                )
            }
        }
    }
    MpLabeledSlider(
        label = stringResource(R.string.hsl_hue),
        value = shift.hue,
        range = -100..100,
        onChange = { actions.dragColor(color.copy(hsl = color.hsl.with(band, shift.copy(hue = it)))) },
        onChangeFinished = actions::gestureEnd,
        resetTo = 0,
    )
    MpLabeledSlider(
        label = stringResource(R.string.hsl_saturation),
        value = shift.saturation,
        range = -100..100,
        onChange = { actions.dragColor(color.copy(hsl = color.hsl.with(band, shift.copy(saturation = it)))) },
        onChangeFinished = actions::gestureEnd,
        resetTo = 0,
    )
    MpLabeledSlider(
        label = stringResource(R.string.hsl_lightness),
        value = shift.lightness,
        range = -100..100,
        onChange = { actions.dragColor(color.copy(hsl = color.hsl.with(band, shift.copy(lightness = it)))) },
        onChangeFinished = actions::gestureEnd,
        resetTo = 0,
    )
}

private fun swatch(band: HslBand): Color = Color.hsv(band.hueDegrees, 0.8f, 0.9f)

private fun bandLabel(band: HslBand): Int = when (band) {
    HslBand.RED -> R.string.hsl_red
    HslBand.ORANGE -> R.string.hsl_orange
    HslBand.YELLOW -> R.string.hsl_yellow
    HslBand.GREEN -> R.string.hsl_green
    HslBand.AQUA -> R.string.hsl_aqua
    HslBand.BLUE -> R.string.hsl_blue
    HslBand.PURPLE -> R.string.hsl_purple
    HslBand.MAGENTA -> R.string.hsl_magenta
}
