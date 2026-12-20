package com.montajpro.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.montajpro.core.model.KeyMode
import com.montajpro.core.model.MaskShape
import com.montajpro.core.model.Matte
import com.montajpro.core.model.MatteFill
import com.montajpro.ui.MpActionButton
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconAction
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpLabeledSlider
import com.montajpro.ui.MpSection
import com.montajpro.ui.MpTextDialog
import com.montajpro.ui.R

/** The ways a background is removed: by its colour, or the person found by the model. */
private enum class KeyChoice(val label: Int) {
    NONE(R.string.matte_key_none),
    GREEN(R.string.matte_key_green),
    BLUE(R.string.matte_key_blue),
    PERSON(R.string.matte_key_person),
}

private enum class FillChoice(val label: Int) {
    BLACK(R.string.matte_fill_black),
    WHITE(R.string.matte_fill_white),
    GREEN(R.string.matte_fill_green),
    BLUR(R.string.matte_fill_blur),
    PATCH(R.string.matte_fill_patch),
}

private fun Matte.keyChoice(): KeyChoice = when (key) {
    KeyMode.NONE -> KeyChoice.NONE
    KeyMode.PERSON -> KeyChoice.PERSON
    KeyMode.COLOR -> if (keyColorArgb == Matte.BLUE) KeyChoice.BLUE else KeyChoice.GREEN
}

private fun Matte.fillChoice(): FillChoice = when {
    fill == MatteFill.BLUR -> FillChoice.BLUR
    fill == MatteFill.PATCH -> FillChoice.PATCH
    fillColorArgb == WHITE -> FillChoice.WHITE
    fillColorArgb == Matte.GREEN -> FillChoice.GREEN
    else -> FillChoice.BLACK
}

private const val WHITE = 0xFFFFFFFF

/** The colours offered for the glowing line around a cut-out person. */
private enum class OutlineColor(val argb: Long, val label: Int) {
    WHITE_LINE(0xFFFFFFFF, R.string.matte_fill_white),
    YELLOW(0xFFFFD60A, R.string.matte_outline_yellow),
    VIOLET(0xFFA78BFA, R.string.matte_outline_violet),
    CYAN(0xFF22D3EE, R.string.matte_outline_cyan),
}

private val OutlineColors = OutlineColor.entries

/** Green or blue screen, cutting out the person, and a shape that keeps part of the picture. */
@Composable
fun MattePanel(
    matte: Matte,
    aspect: Float,
    onChange: (Matte) -> Unit,
    onGestureEnd: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    follow: PinState? = null,
    followed: Boolean = false,
    onFollow: () -> Unit = {},
    onStopFollow: () -> Unit = {},
    onUnfollow: () -> Unit = {},
    /** A picture in picture: no person, no fill, and the shapes sit on the picture itself. */
    layer: Boolean = false,
    /** Width over height of that picture, so a circle comes out round. */
    pictureAspect: Float = 1f,
) {
    fun pick(m: Matte) {
        onChange(m)
        onGestureEnd()
    }
    Column(
        modifier.fillMaxWidth().padding(horizontal = MpDimens.SpaceL).testTag("matte-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (layer) R.string.matte_layer_title else R.string.matte_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            MpIconButton(MpIcons.Close, stringResource(R.string.common_close), onClose, Modifier.testTag("panel-close"))
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(bottom = MpDimens.SpaceL),
            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
        ) {
            if (layer) {
                Text(stringResource(R.string.matte_layer_hint), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
                Text(stringResource(R.string.matte_layer_shapes), style = MaterialTheme.typography.labelLarge)
                // A square box on the picture, as big as it can be, so a circle is round.
                val (w, h) = if (pictureAspect >= 1f) (100 / pictureAspect).toInt() to 100 else 100 to (100 * pictureAspect).toInt()
                Row(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                    listOf(
                        Triple(MaskShape.ELLIPSE, MpIcons.Pip, R.string.matte_mask_ellipse),
                        Triple(MaskShape.HEART, MpIcons.HeartFull, R.string.matte_mask_heart),
                        Triple(MaskShape.STAR, MpIcons.StarFull, R.string.matte_mask_star),
                    ).forEach { (shape, icon, label) ->
                        MpIconAction(
                            icon,
                            stringResource(label),
                            {
                                pick(
                                    matte.copy(
                                        mask = shape, maskX = 50, maskY = 50, maskWidth = w, maskHeight = h,
                                        maskAngle = 0, feather = 2, invert = false,
                                    ),
                                )
                            },
                            Modifier.testTag("matte-shape-${shape.name.lowercase()}"),
                        )
                    }
                }                }
                LayerLook(matte, onChange, onGestureEnd, ::pick)
            }
            if (!layer) Text(stringResource(R.string.matte_quick), style = MaterialTheme.typography.labelLarge)
            if (!layer) Row(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                MpIconAction(
                    MpIcons.Eye,
                    stringResource(R.string.matte_quick_face),
                    {
                        pick(
                            matte.copy(
                                mask = MaskShape.ELLIPSE, maskWidth = 18, maskHeight = 24, maskAngle = 0,
                                feather = 12, invert = true, fill = MatteFill.BLUR,
                            ),
                        )
                    },
                    Modifier.testTag("matte-quick-face"),
                )
                MpIconAction(
                    MpIcons.Clean,
                    stringResource(R.string.matte_quick_remove),
                    {
                        pick(
                            matte.copy(
                                mask = MaskShape.RECTANGLE, maskX = 85, maskY = 12, maskWidth = 18, maskHeight = 10,
                                maskAngle = 0, feather = 6, invert = true, fill = MatteFill.PATCH,
                            ),
                        )
                    },
                    Modifier.testTag("matte-quick-remove"),
                )
                MpIconAction(
                    MpIcons.Person,
                    stringResource(R.string.matte_quick_blur_back),
                    // The person stays sharp and what is behind them is blurred, like a portrait photo.
                    { pick(matte.copy(key = KeyMode.PERSON, fill = MatteFill.BLUR, outline = 0)) },
                    Modifier.testTag("matte-quick-blur-back"),
                )
            }
            if (follow != null && matte.mask != MaskShape.NONE) {
                Text(stringResource(R.string.matte_follow_hint), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
                if (follow.running) {
                    LinearProgressIndicator(progress = { follow.progress }, modifier = Modifier.fillMaxWidth())
                    MpIconAction(MpIcons.Stop, stringResource(R.string.pin_stop), onStopFollow, Modifier.testTag("matte-follow-stop"))
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                        MpIconAction(MpIcons.Locate, stringResource(R.string.matte_follow), onFollow, Modifier.testTag("matte-follow"))
                        if (followed) {
                            MpIconAction(MpIcons.Trash, stringResource(R.string.pin_remove), onUnfollow, Modifier.testTag("matte-unfollow"))
                        }
                    }
                }
                follow.followedSeconds?.let { Text(stringResource(R.string.pin_done, "%.1f".format(it))) }
                follow.problem?.let { Text(stringResource(it), color = MpColors.Danger) }
            }

            Text(stringResource(R.string.matte_key), style = MaterialTheme.typography.labelLarge)
            MpChoiceRow(
                options = if (layer) KeyChoice.entries - KeyChoice.PERSON else KeyChoice.entries,
                selected = matte.keyChoice(),
                label = { stringResource(it.label) },
                onSelect = {
                    pick(
                        when (it) {
                            KeyChoice.NONE -> matte.copy(key = KeyMode.NONE)
                            KeyChoice.GREEN -> matte.copy(key = KeyMode.COLOR, keyColorArgb = Matte.GREEN)
                            KeyChoice.BLUE -> matte.copy(key = KeyMode.COLOR, keyColorArgb = Matte.BLUE)
                            KeyChoice.PERSON -> matte.copy(key = KeyMode.PERSON)
                        },
                    )
                },
                tag = { "matte-key-${it.name.lowercase()}" },
            )
            if (matte.key == KeyMode.COLOR) {
                MpLabeledSlider(
                    label = stringResource(R.string.matte_tolerance),
                    value = matte.tolerance,
                    range = 0..100,
                    onChange = { onChange(matte.copy(tolerance = it)) },
                    onChangeFinished = onGestureEnd,
                    resetTo = Matte().tolerance,
                )
                MpLabeledSlider(
                    label = stringResource(R.string.matte_softness),
                    value = matte.softness,
                    range = 0..100,
                    onChange = { onChange(matte.copy(softness = it)) },
                    onChangeFinished = onGestureEnd,
                    resetTo = Matte().softness,
                )
                MpLabeledSlider(
                    label = stringResource(R.string.matte_spill),
                    value = matte.spill,
                    range = 0..100,
                    onChange = { onChange(matte.copy(spill = it)) },
                    onChangeFinished = onGestureEnd,
                    resetTo = Matte().spill,
                )
            }
            if (matte.key == KeyMode.PERSON) {
                Text(
                    stringResource(R.string.matte_person_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MpColors.Muted,
                )
                MpLabeledSlider(
                    label = stringResource(R.string.matte_outline),
                    value = matte.outline,
                    range = 0..30,
                    onChange = { onChange(matte.copy(outline = it)) },
                    onChangeFinished = onGestureEnd,
                    resetTo = 0,
                )
                if (matte.outline > 0) {
                    MpChoiceRow(
                        options = OutlineColors,
                        selected = OutlineColors.firstOrNull { it.argb == matte.outlineColorArgb } ?: OutlineColors[0],
                        label = { stringResource(it.label) },
                        onSelect = { pick(matte.copy(outlineColorArgb = it.argb)) },
                        tag = { "matte-outline-${it.name.lowercase()}" },
                    )
                }
            }

            Text(stringResource(R.string.matte_mask), style = MaterialTheme.typography.labelLarge)
            MpChoiceRow(
                options = MaskShape.entries,
                selected = matte.mask,
                label = {
                    stringResource(
                        when (it) {
                            MaskShape.NONE -> R.string.matte_mask_none
                            MaskShape.RECTANGLE -> R.string.matte_mask_rect
                            MaskShape.ELLIPSE -> R.string.matte_mask_ellipse
                            MaskShape.LINE -> R.string.matte_mask_line
                            MaskShape.FREEHAND -> R.string.matte_mask_freehand
                            MaskShape.HEART -> R.string.matte_mask_heart
                            MaskShape.STAR -> R.string.matte_mask_star
                        },
                    )
                },
                onSelect = { pick(matte.copy(mask = it)) },
                tag = { "matte-mask-${it.name.lowercase()}" },
            )
            if (matte.mask == MaskShape.FREEHAND) {
                FreehandPad(
                    points = matte.points,
                    aspect = aspect,
                    onDrawn = { pick(matte.copy(points = it)) },
                )
            }
            if (matte.mask != MaskShape.NONE && matte.mask != MaskShape.FREEHAND) {
                MaskSlider(R.string.matte_x, matte.maskX, -50..150, 50, { onChange(matte.copy(maskX = it)) }, onGestureEnd)
                MaskSlider(R.string.matte_y, matte.maskY, -50..150, 50, { onChange(matte.copy(maskY = it)) }, onGestureEnd)
                if (matte.mask != MaskShape.LINE) {
                    MaskSlider(R.string.matte_w, matte.maskWidth, 1..200, 60, { onChange(matte.copy(maskWidth = it)) }, onGestureEnd)
                    MaskSlider(R.string.matte_h, matte.maskHeight, 1..200, 60, { onChange(matte.copy(maskHeight = it)) }, onGestureEnd)
                }
                MaskSlider(R.string.matte_angle, matte.maskAngle, 0..359, 0, { onChange(matte.copy(maskAngle = it)) }, onGestureEnd, "°")
            }
            if (matte.mask != MaskShape.NONE) {
                MaskSlider(R.string.matte_feather, matte.feather, 0..100, 10, { onChange(matte.copy(feather = it)) }, onGestureEnd)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.matte_invert), modifier = Modifier.weight(1f))
                    Switch(
                        checked = matte.invert,
                        onCheckedChange = { pick(matte.copy(invert = it)) },
                        modifier = Modifier.testTag("matte-invert"),
                    )
                }
            }

            if (matte.isActive && !layer) {
                Text(stringResource(R.string.matte_fill), style = MaterialTheme.typography.labelLarge)
                MpChoiceRow(
                    options = FillChoice.entries,
                    selected = matte.fillChoice(),
                    label = { stringResource(it.label) },
                    onSelect = {
                        pick(
                            when (it) {
                                FillChoice.BLACK -> matte.copy(fill = MatteFill.COLOR, fillColorArgb = 0xFF000000)
                                FillChoice.WHITE -> matte.copy(fill = MatteFill.COLOR, fillColorArgb = WHITE)
                                FillChoice.GREEN -> matte.copy(fill = MatteFill.COLOR, fillColorArgb = Matte.GREEN)
                                FillChoice.BLUR -> matte.copy(fill = MatteFill.BLUR)
                                FillChoice.PATCH -> matte.copy(fill = MatteFill.PATCH)
                            },
                        )
                    },
                    tag = { "matte-fill-${it.name.lowercase()}" },
                )
            }
        }
    }
}

@Composable
private fun MaskSlider(
    label: Int,
    value: Int,
    range: IntRange,
    reset: Int,
    onChange: (Int) -> Unit,
    onGestureEnd: () -> Unit,
    unit: String = "%",
) {
    MpLabeledSlider(
        label = stringResource(label),
        value = value,
        range = range,
        onChange = onChange,
        onChangeFinished = onGestureEnd,
        valueText = "$value$unit",
        resetTo = reset,
    )
}


/** A picture in picture with a frame, rounded corners and a shadow, or shown only inside words. */
@Composable
private fun LayerLook(matte: Matte, onChange: (Matte) -> Unit, onGestureEnd: () -> Unit, pick: (Matte) -> Unit) {
    var writing by remember { mutableStateOf(false) }
    MpSection(stringResource(R.string.layer_frame_title), icon = MpIcons.Pip, startOpen = matte.framed, tag = "layer-frame") {
        Column(verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
            MpLabeledSlider(
                stringResource(R.string.layer_corner), matte.cornerPercent, 0..50,
                { onChange(matte.copy(cornerPercent = it)) }, Modifier.testTag("layer-corner"),
                onChangeFinished = onGestureEnd, resetTo = 0,
            )
            MpLabeledSlider(
                stringResource(R.string.layer_border), matte.borderPermille, 0..80,
                { onChange(matte.copy(borderPermille = it)) }, Modifier.testTag("layer-border"),
                onChangeFinished = onGestureEnd, resetTo = 0,
            )
            if (matte.borderPermille > 0) {
                MpChoiceRow(
                    options = OutlineColors,
                    selected = OutlineColors.firstOrNull { it.argb == matte.borderArgb } ?: OutlineColors[0],
                    label = { stringResource(it.label) },
                    onSelect = { pick(matte.copy(borderArgb = it.argb)) },
                )
            }
            MpLabeledSlider(
                stringResource(R.string.layer_shadow), matte.shadow, 0..100,
                { onChange(matte.copy(shadow = it)) }, Modifier.testTag("layer-shadow"),
                onChangeFinished = onGestureEnd, resetTo = 0,
            )
            Text(stringResource(R.string.layer_frame_hint), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
        }
    }
    MpSection(
        stringResource(R.string.layer_text_title), icon = MpIcons.Text, startOpen = matte.text.isNotBlank(),
        summary = matte.text.ifBlank { null }, tag = "layer-text",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
            Text(stringResource(R.string.layer_text_hint), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                MpActionButton(
                    MpIcons.Text, stringResource(R.string.layer_text_write), { writing = true },
                    Modifier.testTag("layer-text-write"),
                )
                if (matte.text.isNotBlank()) {
                    MpActionButton(
                        MpIcons.Trash, stringResource(R.string.layer_text_remove), { pick(matte.copy(text = "")) },
                        Modifier.testTag("layer-text-remove"),
                    )
                }
            }
        }
    }
    if (writing) {
        MpTextDialog(
            title = stringResource(R.string.layer_text_write),
            initial = matte.text,
            onConfirm = {
                writing = false
                pick(matte.copy(text = it.trim().take(Matte.MAX_MATTE_TEXT)).clamped())
            },
            onDismiss = { writing = false },
        )
    }
}
