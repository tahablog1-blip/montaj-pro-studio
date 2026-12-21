package com.montajpro.feature.effects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextOverflow
import com.montajpro.core.model.Clip
import com.montajpro.core.model.ClipEffect
import com.montajpro.core.model.EFFECT_SPEED_RANGE
import com.montajpro.core.model.Easing
import com.montajpro.core.model.EffectOption
import com.montajpro.core.model.EffectPreset
import com.montajpro.core.model.EffectValue
import com.montajpro.core.model.US_PER_MS
import com.montajpro.core.model.VisualEffect
import com.montajpro.core.motion.Keyframes
import com.montajpro.core.motion.change
import com.montajpro.core.motion.ease
import com.montajpro.core.motion.sourceTime
import com.montajpro.core.motion.toggleKey
import com.montajpro.core.motion.valueAt
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpClipScrubber
import com.montajpro.ui.MpColorChoice
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconAction
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpKeyedSlider
import com.montajpro.ui.MpLabeledSlider
import com.montajpro.ui.MpTextDialog
import com.montajpro.ui.R
import com.montajpro.ui.labelRes
import java.util.Locale
import kotlin.math.roundToInt

/** The shortest time an effect can be set to show for. */
private const val MIN_WINDOW_US = 100_000L

private val EffectValue.labelRes: Int
    get() = when (this) {
        EffectValue.STRENGTH -> R.string.fx_strength
        EffectValue.OPACITY -> R.string.fx_opacity
        EffectValue.SCALE -> R.string.fx_scale
        EffectValue.ANGLE -> R.string.fx_angle
    }

private fun EffectValue.text(value: Int): String = if (this == EffectValue.ANGLE) "$value°" else "$value%"

/**
 * Every setting of the effects of one clip, their keyframes and order, and saved presets.
 *
 * @param playhead the playhead on the film.
 */
@Composable
internal fun EffectSettings(
    clip: Clip,
    playhead: () -> Long,
    selected: VisualEffect?,
    onSelect: (VisualEffect) -> Unit,
    presets: List<EffectPreset>,
    actions: LookActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val effect = clip.effects.firstOrNull { it.type == selected } ?: clip.effects.firstOrNull()

    Column(modifier.verticalScroll(rememberScrollState()).testTag("effect-settings-list")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MpIconButton(
                MpIcons.Back,
                stringResource(R.string.common_back),
                onBack,
                Modifier.testTag("effect-settings-back"),
            )
            Text(
                effect?.let { stringResource(it.type.labelRes) } ?: stringResource(R.string.preset_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (effect != null) {
                MpIconAction(
                    MpIcons.Reset,
                    stringResource(R.string.common_reset),
                    { actions.changeSettings(effect.type) { it, _ -> it.reset() } },
                    Modifier.testTag("effect-reset"),
                )
                MpIconButton(
                    MpIcons.Trash,
                    stringResource(R.string.fx_remove),
                    { actions.toggleEffect(effect.type) },
                    Modifier.testTag("effect-remove"),
                )
            }
        }
        if (effect != null) {
            if (clip.effects.size > 1) {
                MpChoiceRow(
                    options = clip.effects.map { it.type },
                    selected = effect.type,
                    label = { stringResource(it.labelRes) },
                    onSelect = onSelect,
                    tag = { "applied-${it.name}" },
                )
            }
            Controls(clip, effect, playhead, actions)
        }
        Presets(clip, presets, actions)
    }
}

@Composable
private fun Controls(clip: Clip, effect: ClipEffect, playhead: () -> Long, actions: LookActions) {
    val type = effect.type
    // The moment of the source under the playhead, where keyframes live.
    val sourceUs = clip.sourceTime(playhead())
    val offsetUs = clip.offsetOf(sourceUs)
    val keyTimes = effect.keys.values.flatten().map { clip.offsetOf(it.timeUs) }.distinct()
    MpClipScrubber(clip.durationUs, offsetUs, keyTimes, actions::seekInClip)
    if (keyTimes.isEmpty()) Note(stringResource(R.string.key_hint))

    EffectValue.entries.filter(effect::has).forEach { value ->
        val now = effect.valueAt(value, sourceUs).roundToInt()
        val keys = effect.keys[value].orEmpty()
        MpKeyedSlider(
            tag = value.name,
            label = stringResource(value.labelRes),
            value = now,
            range = value.range,
            valueText = value.text(now),
            animated = keys.isNotEmpty(),
            easing = Keyframes.at(keys, sourceUs)?.easing,
            onChange = { to -> actions.dragSettings(type) { it, at -> it.change(value, to, at) } },
            onChangeFinished = actions::gestureEnd,
            onToggleKey = { actions.changeSettings(type) { it, at -> it.toggleKey(value, at) } },
            onEasing = { easing -> actions.changeSettings(type) { it, at -> it.ease(value, at, easing) } },
            curve = Keyframes.at(keys, sourceUs)?.curve,
            onCurve = { curve -> actions.changeSettings(type) { it, at -> it.ease(value, at, Easing.CURVE, curve) } },
        )
    }

    if (EffectOption.SPEED in type.options) {
        MpLabeledSlider(
            label = stringResource(R.string.fx_speed),
            value = effect.speedPercent,
            range = EFFECT_SPEED_RANGE,
            onChange = { to -> actions.dragSettings(type) { it, _ -> it.copy(speedPercent = to) } },
            onChangeFinished = actions::gestureEnd,
            valueText = "${effect.speedPercent}%",
            modifier = Modifier.testTag("slider-SPEED"),
        )
    }
    if (EffectOption.COLOR in type.options) {
        MpColorChoice(
            tag = "effect",
            label = stringResource(R.string.fx_color),
            current = effect.colorArgb,
            allowNone = true,
            onChoose = { argb -> actions.changeSettings(type) { it, _ -> it.copy(colorArgb = argb) } },
            onDrag = { argb -> actions.dragSettings(type) { it, _ -> it.copy(colorArgb = argb) } },
            onDragEnd = actions::gestureEnd,
            noneName = stringResource(R.string.fx_color_own),
        )
    }
    Window(clip, effect, actions)

    if (clip.effects.size > 1) {
        val place = clip.effects.indexOfFirst { it.type == type }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.fx_order) + "  \u2068${place + 1}/${clip.effects.size}\u2069",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f),
            )
            MpIconAction(
                MpIcons.Earlier,
                stringResource(R.string.fx_order_earlier),
                { actions.moveEffect(type, -1) },
                Modifier.testTag("effect-earlier"),
                enabled = place > 0,
            )
            MpIconAction(
                MpIcons.Later,
                stringResource(R.string.fx_order_later),
                { actions.moveEffect(type, 1) },
                Modifier.testTag("effect-later"),
                enabled = place < clip.effects.lastIndex,
            )
        }
    }
}

/** From when to when, within the clip, the effect shows. */
@Composable
private fun Window(clip: Clip, effect: ClipEffect, actions: LookActions) {
    val duration = clip.durationUs
    val from = clip.offsetOf(effect.fromUs).coerceIn(0, duration)
    val to = if (effect.toUs == Long.MAX_VALUE) duration else clip.offsetOf(effect.toUs).coerceIn(0, duration)
    val range = 0..(duration / US_PER_MS).toInt()
    val shortest = MIN_WINDOW_US.coerceAtMost(duration)
    MpLabeledSlider(
        label = stringResource(R.string.fx_from),
        value = (from / US_PER_MS).toInt(),
        range = range,
        onChange = { ms ->
            val start = (ms * US_PER_MS).coerceIn(0, (to - shortest).coerceAtLeast(0))
            actions.dragSettings(effect.type) { it, _ ->
                it.copy(fromUs = if (start <= 0) 0 else clip.sourceAt(start))
            }
        },
        onChangeFinished = actions::gestureEnd,
        valueText = seconds(from),
        modifier = Modifier.testTag("slider-FROM"),
    )
    MpLabeledSlider(
        label = stringResource(R.string.fx_to),
        value = (to / US_PER_MS).toInt(),
        range = range,
        onChange = { ms ->
            val end = (ms * US_PER_MS).coerceIn((from + shortest).coerceAtMost(duration), duration)
            actions.dragSettings(effect.type) { it, _ ->
                it.copy(toUs = if (end >= duration) Long.MAX_VALUE else clip.sourceAt(end))
            }
        },
        onChangeFinished = actions::gestureEnd,
        valueText = seconds(to),
        modifier = Modifier.testTag("slider-TO"),
    )
}

@Composable
private fun seconds(us: Long): String =
    stringResource(R.string.seconds_value, "%.1f".format(Locale.US, us / 1_000_000.0))

@Composable
private fun Presets(clip: Clip, presets: List<EffectPreset>, actions: LookActions) {
    var naming by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = MpDimens.SpaceM)) {
        Text(stringResource(R.string.preset_title), style = MaterialTheme.typography.labelMedium)
        presets.forEach { preset ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
            ) {
                OutlinedButton(
                    onClick = { actions.applyPreset(preset) },
                    modifier = Modifier.weight(1f).testTag("preset-${preset.name}"),
                ) { Text(preset.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                MpIconButton(
                    MpIcons.Trash,
                    stringResource(R.string.preset_delete, preset.name),
                    { actions.deletePreset(preset) },
                    Modifier.testTag("preset-delete-${preset.name}"),
                    tint = MpColors.Muted,
                )
            }
        }
        MpIconAction(
            MpIcons.Bookmark,
            stringResource(R.string.preset_save),
            { naming = true },
            Modifier.testTag("preset-save"),
            enabled = clip.effects.isNotEmpty(),
        )
        Note(stringResource(R.string.preset_note))
    }
    if (naming) {
        MpTextDialog(
            title = stringResource(R.string.preset_name),
            initial = "",
            onConfirm = {
                naming = false
                actions.savePreset(it)
            },
            onDismiss = { naming = false },
        )
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MpColors.Muted,
        modifier = Modifier.padding(vertical = MpDimens.SpaceXs),
    )
}
