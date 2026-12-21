package com.montajpro.feature.effects

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.montajpro.core.model.Clip
import com.montajpro.core.model.Easing
import com.montajpro.core.model.TransformValue
import com.montajpro.core.motion.Keyframes
import com.montajpro.core.motion.change
import com.montajpro.core.motion.ease
import com.montajpro.core.motion.sourceTime
import com.montajpro.core.motion.toggleKey
import com.montajpro.core.motion.valueAt
import com.montajpro.ui.MpClipScrubber
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconAction
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpKeyedSlider
import com.montajpro.ui.R
import kotlin.math.roundToInt

private val TransformValue.labelRes: Int
    get() = when (this) {
        TransformValue.X -> R.string.tf_x
        TransformValue.Y -> R.string.tf_y
        TransformValue.SCALE -> R.string.fx_scale
        TransformValue.ROTATION -> R.string.tf_rotation
        TransformValue.OPACITY -> R.string.fx_opacity
    }

private fun TransformValue.text(value: Int): String =
    if (this == TransformValue.ROTATION) "$value°" else "$value%"

/** Where the clip is drawn, set by hand and animated with keyframes. */
@Composable
internal fun TransformControls(clip: Clip, playhead: () -> Long, actions: LookActions) {
    // The moment of the source under the playhead, where keyframes live.
    val sourceUs = clip.sourceTime(playhead())
    val offsetUs = clip.offsetOf(sourceUs)
    val keyTimes = clip.transformKeys.values.flatten().map { clip.offsetOf(it.timeUs) }.distinct()
    Column(Modifier.fillMaxWidth()) {
        MpClipScrubber(clip.durationUs, offsetUs, keyTimes, actions::seekInClip)
        if (keyTimes.isEmpty()) {
            Text(
                stringResource(R.string.key_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MpColors.Muted,
                modifier = Modifier.padding(vertical = MpDimens.SpaceXs),
            )
        }
        TransformValue.entries.forEach { value ->
            val now = clip.valueAt(value, sourceUs).roundToInt()
            val keys = clip.transformKeys[value].orEmpty()
            MpKeyedSlider(
                tag = "tf-${value.name}",
                label = stringResource(value.labelRes),
                value = now,
                range = value.range,
                valueText = value.text(now),
                animated = keys.isNotEmpty(),
                easing = Keyframes.at(keys, sourceUs)?.easing,
                onChange = { to -> actions.dragTransform { it, at -> it.change(value, to, at) } },
                onChangeFinished = actions::gestureEnd,
                onToggleKey = { actions.changeTransform { it, at -> it.toggleKey(value, at) } },
                onEasing = { easing -> actions.changeTransform { it, at -> it.ease(value, at, easing) } },
                curve = Keyframes.at(keys, sourceUs)?.curve,
                onCurve = { curve -> actions.changeTransform { it, at -> it.ease(value, at, Easing.CURVE, curve) } },
            )
        }
        MpIconAction(
            MpIcons.Reset,
            stringResource(R.string.tf_reset),
            {
                actions.changeTransform { it, _ -> it.copy(transform = emptyMap(), transformKeys = emptyMap()) }
            },
            Modifier.testTag("transform-reset"),
            enabled = clip.transform.isNotEmpty() || clip.transformKeys.isNotEmpty(),
        )
    }
}
