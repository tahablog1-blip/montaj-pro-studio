package com.montajpro.feature.text

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpLabeledSlider
import com.montajpro.ui.R

private val Presets = listOf<Long>(
    0xFFFFFFFF, 0xFF000000, 0xFFA78BFA, 0xFF7C3AED, 0xFF3AA8FF, 0xFF1D4ED8, 0xFF3DD9A0,
    0xFF16A34A, 0xFFFBBF24, 0xFFF97316, 0xFFFF6B7A, 0xFFDC2626, 0xFFEC4899, 0xFF8B5E3C,
)

private val Hues = List(7) { Color(AndroidColor.HSVToColor(floatArrayOf(it * 60f % 360f, 1f, 1f))) }

/**
 * Ready colours in a row, and any other colour by hue, saturation and lightness.
 *
 * @param current the ARGB colour in use; fully transparent means none.
 * @param onChoose a complete choice. [onDrag] reports a slider while it moves.
 */
@Composable
internal fun ColorChoice(
    tag: String,
    label: String,
    current: Long,
    allowNone: Boolean,
    onChoose: (Long) -> Unit,
    onDrag: (Long) -> Unit,
    onDragEnd: () -> Unit,
) {
    var custom by rememberSaveable(tag) { mutableStateOf(false) }
    Text(label, style = MaterialTheme.typography.labelMedium)
    Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
        // First, so that it is on screen without scrolling.
        Swatch(
            tag = "color-$tag-custom",
            description = stringResource(R.string.text_custom_color),
            isSelected = custom,
            onClick = { custom = !custom },
        ) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(Brush.sweepGradient(Hues)))
        }
        if (allowNone) {
            val none = stringResource(R.string.text_none)
            val selected = current ushr 24 == 0L
            Swatch("color-$tag-none", "$label $none", selected, { onChoose(0) }) {
                Dot(MpColors.SurfaceHigh, selected) { Text("—", color = MpColors.Muted) }
            }
        }
        Presets.forEach { color ->
            val selected = color == current
            val description = stringResource(R.string.text_color_swatch, label, "#%06X".format(color and 0xFFFFFF))
            Swatch("color-$tag-%06X".format(color and 0xFFFFFF), description, selected, { onChoose(color) }) {
                Dot(Color(color), selected)
            }
        }
    }
    if (custom) HsvSliders(current, onDrag, onDragEnd)
}

@Composable
private fun HsvSliders(current: Long, onDrag: (Long) -> Unit, onDragEnd: () -> Unit) {
    // Kept here, because a black or grey colour no longer remembers which hue it came from.
    var hsv by remember { mutableStateOf(hsvOf(current)) }
    var sent by remember { mutableStateOf(current) }
    if (current != sent) {
        // Changed from outside, by a preset or by undo.
        hsv = hsvOf(current)
        sent = current
    }
    fun move(index: Int, value: Float) {
        val next = hsv.copyOf().also { it[index] = value }
        val color = AndroidColor.HSVToColor(next).toLong() and 0xFFFFFFFF
        hsv = next
        sent = color
        onDrag(color)
    }

    val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        Modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(MaterialTheme.shapes.small)
            // The slider under it runs from the right in Arabic, and so do the hues.
            .background(Brush.horizontalGradient(if (rightToLeft) Hues.reversed() else Hues)),
    )
    MpLabeledSlider(
        label = stringResource(R.string.text_hue),
        value = hsv[0].toInt(),
        range = 0..359,
        onChange = { move(0, it.toFloat()) },
        onChangeFinished = onDragEnd,
        valueText = "${hsv[0].toInt()}°",
    )
    MpLabeledSlider(
        label = stringResource(R.string.text_color_saturation),
        value = (hsv[1] * 100).toInt(),
        range = 0..100,
        onChange = { move(1, it / 100f) },
        onChangeFinished = onDragEnd,
        valueText = "${(hsv[1] * 100).toInt()}%",
    )
    MpLabeledSlider(
        label = stringResource(R.string.text_color_value),
        value = (hsv[2] * 100).toInt(),
        range = 0..100,
        onChange = { move(2, it / 100f) },
        onChangeFinished = onDragEnd,
        valueText = "${(hsv[2] * 100).toInt()}%",
    )
}

private fun hsvOf(color: Long): FloatArray {
    // "None" starts the picker on a vivid colour rather than on black.
    val shown = if (color ushr 24 == 0L) 0xFFA78BFA else color
    return FloatArray(3).also { AndroidColor.colorToHSV(shown.toInt(), it) }
}

@Composable
private fun Swatch(
    tag: String,
    description: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .size(MpDimens.Touch)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(tag)
            .semantics {
                contentDescription = description
                selected = isSelected
            },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun Dot(color: Color, selected: Boolean, content: @Composable () -> Unit = {}) {
    Box(
        Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(color)
            .border(
                if (selected) 3.dp else 1.dp,
                if (selected) MpColors.VioletLight else MpColors.Outline,
                CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) { content() }
}
