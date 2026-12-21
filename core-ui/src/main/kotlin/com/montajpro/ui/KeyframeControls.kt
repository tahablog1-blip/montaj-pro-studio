package com.montajpro.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.montajpro.core.model.Curve
import com.montajpro.core.model.Easing
import com.montajpro.core.model.US_PER_MS
import com.montajpro.core.motion.Keyframes
import java.util.Locale

val Easing.labelRes: Int
    get() = when (this) {
        Easing.LINEAR -> R.string.ease_linear
        Easing.EASE_IN -> R.string.ease_in
        Easing.EASE_OUT -> R.string.ease_out
        Easing.EASE_IN_OUT -> R.string.ease_in_out
        Easing.HOLD -> R.string.ease_hold
        Easing.SINE_IN_OUT -> R.string.ease_sine
        Easing.EXPO_IN_OUT -> R.string.ease_expo
        Easing.BACK_IN -> R.string.ease_back_in
        Easing.BACK_OUT -> R.string.ease_back_out
        Easing.ELASTIC_OUT -> R.string.ease_elastic
        Easing.BOUNCE_OUT -> R.string.ease_bounce
        Easing.CURVE -> R.string.ease_curve
    }

/**
 * A slider with a diamond beside it that fixes the value at the playhead.
 *
 * @param animated the value has keyframes.
 * @param easing of the keyframe at the playhead, or null when there is none there.
 * @param curve of that keyframe when its easing is [Easing.CURVE].
 * @param onCurve when given, the keyframe's own curve can be drawn by hand.
 */
@Composable
fun MpKeyedSlider(
    tag: String,
    label: String,
    value: Int,
    range: IntRange,
    valueText: String,
    animated: Boolean,
    easing: Easing?,
    onChange: (Int) -> Unit,
    onChangeFinished: () -> Unit,
    onToggleKey: () -> Unit,
    onEasing: (Easing) -> Unit,
    curve: Curve? = null,
    onCurve: ((Curve) -> Unit)? = null,
) {
    val onKey = easing != null
    val description = stringResource(R.string.key_toggle, label)
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MpLabeledSlider(
                label = label,
                value = value,
                range = range,
                onChange = onChange,
                modifier = Modifier.weight(1f).testTag("slider-$tag"),
                valueText = valueText,
                onChangeFinished = onChangeFinished,
            )
            MpIconButton(
                MpIcons.Keyframe,
                description,
                onToggleKey,
                Modifier
                    .testTag("key-$tag")
                    .semantics { selected = onKey },
                tint = when {
                    onKey -> MpColors.Warning
                    animated -> MpColors.VioletLight
                    else -> MpColors.Muted
                },
            )
        }
        if (easing != null) {
            val shapes = if (onCurve == null) Easing.entries - Easing.CURVE else Easing.entries
            MpEasingPicker(shapes, easing, curve, tag, onEasing)
            if (onCurve != null && easing == Easing.CURVE) {
                var editing by remember { mutableStateOf(false) }
                MpIconAction(
                    MpIcons.Curve,
                    stringResource(R.string.curve_edit),
                    onClick = { editing = true },
                    modifier = Modifier.testTag("curve-edit-$tag"),
                )
                if (editing) {
                    MpCurveDialog(
                        initial = curve ?: Curve.SMOOTH,
                        onConfirm = {
                            editing = false
                            onCurve(it)
                        },
                        onDismiss = { editing = false },
                    )
                }
            }
        }
    }
}

/**
 * The playhead within one clip, with a diamond at each keyframe. Time runs from the left, as on
 * the timeline.
 *
 * @param positionUs and [keysUs] are measured from the start of the clip.
 */
@Composable
fun MpClipScrubber(
    durationUs: Long,
    positionUs: Long,
    keysUs: List<Long>,
    onSeek: (Long) -> Unit,
) {
    val last = (durationUs - US_PER_MS).coerceAtLeast(0)
    val at = positionUs.coerceIn(0, last)
    val earlier = keysUs.filter { it < at - Keyframes.SNAP_US && it >= 0 }.maxOrNull()
    val later = keysUs.filter { it > at + Keyframes.SNAP_US && it <= last }.minOrNull()
    val name = stringResource(R.string.key_playhead)
    val mark = MpColors.Warning
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MpIconButton(
                MpIcons.PrevKey,
                stringResource(R.string.key_previous),
                { earlier?.let(onSeek) },
                Modifier.testTag("key-previous"),
                enabled = earlier != null,
            )
            Column(Modifier.weight(1f)) {
                // The slider's track stops short of its edges by half a thumb.
                Canvas(Modifier.fillMaxWidth().height(8.dp).padding(horizontal = 10.dp)) {
                    if (durationUs <= 0) return@Canvas
                    val half = size.height / 2
                    keysUs.filter { it in 0..durationUs }.forEach { key ->
                        val x = size.width * key / durationUs
                        val diamond = Path().apply {
                            moveTo(x, 0f)
                            lineTo(x + half, half)
                            lineTo(x, size.height)
                            lineTo(x - half, half)
                            close()
                        }
                        drawPath(diamond, mark)
                    }
                }
                Slider(
                    value = (at / US_PER_MS).toFloat(),
                    onValueChange = { onSeek(Math.round(it) * US_PER_MS) },
                    valueRange = 0f..(durationUs / US_PER_MS).toFloat().coerceAtLeast(1f),
                    modifier = Modifier.testTag("clip-scrubber").semantics { contentDescription = name },
                )
            }
            Text(
                "%.1f".format(Locale.US, at / 1_000_000f),
                style = MaterialTheme.typography.labelSmall,
                color = MpColors.Muted,
            )
            MpIconButton(
                MpIcons.NextKey,
                stringResource(R.string.key_next),
                { later?.let(onSeek) },
                Modifier.testTag("key-next"),
                enabled = later != null,
            )
        }
    }
}
