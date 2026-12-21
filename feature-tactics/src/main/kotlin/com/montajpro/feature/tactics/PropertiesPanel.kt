package com.montajpro.feature.tactics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.montajpro.core.model.Easing
import com.montajpro.core.model.MIN_CLIP_US
import com.montajpro.core.tactics.LinkShape
import com.montajpro.core.tactics.RunMark
import com.montajpro.core.tactics.ArrowHead
import com.montajpro.core.tactics.ArrowPath
import com.montajpro.core.tactics.LabelLook
import com.montajpro.core.tactics.MarkerGlyph
import com.montajpro.core.tactics.PlayerMark
import com.montajpro.core.tactics.PlayerMarks
import com.montajpro.core.tactics.RingStyle
import com.montajpro.core.tactics.TacticEditing
import com.montajpro.core.tactics.TacticEnter
import com.montajpro.core.tactics.TacticExit
import com.montajpro.core.tactics.TacticKind
import com.montajpro.core.tactics.TacticLoop
import com.montajpro.core.tactics.TacticMotion
import com.montajpro.core.tactics.TacticRanges
import com.montajpro.core.tactics.TacticSpec
import com.montajpro.core.tactics.TacticStyle
import com.montajpro.core.tactics.ZoneForm
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColorChoice
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpDurationSlider
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpTextTabs
import com.montajpro.ui.MpLabeledSlider
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.R
import com.montajpro.ui.labelRes as easeLabelRes
import com.montajpro.ui.ltr

private val Eases = listOf(
    Easing.LINEAR, Easing.EASE_IN, Easing.EASE_OUT, Easing.EASE_IN_OUT,
    Easing.SINE_IN_OUT, Easing.BACK_OUT, Easing.ELASTIC_OUT, Easing.BOUNCE_OUT,
)
private const val MAX_ANIMATION_US = 3_000_000L

/** Everything about the selected element: how it looks, how it moves and when it is shown. */
@Composable
internal fun PropertiesPanel(viewModel: TacticStudioViewModel, state: StudioUiState, element: StudioElement) {
    Column(Modifier.fillMaxSize().testTag("tactics-properties")) {
        Row(
            Modifier.fillMaxWidth().padding(start = MpDimens.SpaceM),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                elementName(element.spec),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            MpIconButton(
                MpIcons.PrevItem,
                stringResource(R.string.tactics_select_previous),
                { viewModel.selectNext(false) },
                Modifier.testTag("tactics-select-previous"),
                enabled = state.elements.size > 1,
            )
            MpIconButton(
                MpIcons.NextItem,
                stringResource(R.string.tactics_select_next),
                { viewModel.selectNext(true) },
                Modifier.testTag("tactics-select-next"),
                enabled = state.elements.size > 1,
            )
            MpIconButton(
                MpIcons.Duplicate,
                stringResource(R.string.tool_duplicate),
                { viewModel.duplicate(element) },
                Modifier.testTag("tactics-duplicate"),
            )
            MpIconButton(
                MpIcons.Trash,
                stringResource(R.string.tool_delete),
                { viewModel.delete(element) },
                Modifier.testTag("tactics-delete"),
                enabled = !element.track.locked,
            )
            MpIconButton(
                MpIcons.Check,
                stringResource(R.string.tactics_done),
                { viewModel.select(null) },
                Modifier.testTag("tactics-deselect"),
                tint = MpColors.Success,
            )
        }
        QuickColors(element.spec.style.color, "tactics-quick-color", allowNone = false, onChoose = { color ->
            if (color != null) viewModel.quickColor(color)
        })
        MpTextTabs(
            options = StudioTab.entries,
            selected = state.tab,
            label = {
                stringResource(
                    when (it) {
                        StudioTab.SHAPE -> R.string.tactics_tab_shape
                        StudioTab.MOTION -> R.string.tactics_tab_motion
                        StudioTab.TIME -> R.string.tactics_tab_time
                    },
                )
            },
            onSelect = viewModel::setTab,
            modifier = Modifier.padding(horizontal = MpDimens.SpaceM),
            tag = { "tactics-tab-${it.name}" },
        )
        // A new element or tab starts at the top.
        key(element.clip.id, state.tab) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = MpDimens.SpaceM, vertical = MpDimens.SpaceS)
                    .testTag("tactics-settings"),
                verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
            ) {
                when (state.tab) {
                    StudioTab.SHAPE -> {
                        MpPrimaryButton(
                            stringResource(
                                if (element.spec.keys.isEmpty()) {
                                    R.string.tactics_follow_attach
                                } else {
                                    R.string.tactics_follow_again
                                },
                            ),
                            { viewModel.startFollowing(element.clip.id) },
                            Modifier.fillMaxWidth().testTag("tactics-follow-element"),
                            icon = MpIcons.Tactics,
                            enabled = !element.track.locked,
                        )
                        if (viewModel.canMove(element)) Moving(viewModel, element)
                        ShapeSettings(viewModel, element)
                        Arrange(viewModel, state, element)
                    }
                    StudioTab.MOTION -> MotionSettings(viewModel, element.spec)
                    StudioTab.TIME -> TimeSettings(viewModel, state, element)
                }
            }
        }
    }
}

@Composable
private fun ShapeSettings(viewModel: TacticStudioViewModel, element: StudioElement) {
    val spec = element.spec
    val kind = spec.kind
    val style = spec.style

    fun set(transform: (TacticSpec) -> TacticSpec) = viewModel.update(null, transform)
    fun slide(key: String, transform: (TacticSpec) -> TacticSpec) = viewModel.update(key, transform)
    fun styled(change: (TacticStyle) -> TacticStyle): (TacticSpec) -> TacticSpec = { it.copy(style = change(it.style)) }

    if (kind == TacticKind.TAG) {
        Words(element.clip.id, "tactics-number", R.string.tactics_number, spec.number, TacticRanges.MAX_NUMBER, true,
            { value -> slide("number") { it.copy(number = value) } }, viewModel::gestureEnd)
        Words(element.clip.id, "tactics-name", R.string.tactics_name, spec.text, TacticRanges.MAX_TEXT, false,
            { value -> slide("name") { it.copy(text = value) } }, viewModel::gestureEnd)
    }
    if (kind == TacticKind.LABEL || kind == TacticKind.CALLOUT) {
        Words(element.clip.id, "tactics-text", R.string.tactics_text, spec.text, TacticRanges.MAX_TEXT, false,
            { value -> slide("text") { it.copy(text = value) } }, viewModel::gestureEnd)
        Choice(R.string.tactics_look, LabelLook.entries, spec.look, { it.labelRes }, "tactics-look") { look ->
            set { it.copy(look = look) }
        }
    }
    if (kind == TacticKind.MEASURE || kind == TacticKind.ANGLE) {
        Words(element.clip.id, "tactics-measure-text", R.string.tactics_measure_text, spec.text, TacticRanges.MAX_TEXT,
            false, { value -> slide("text") { it.copy(text = value) } }, viewModel::gestureEnd)
    }
    if (kind == TacticKind.MEASURE && (spec.spanTenths > 0 || spec.text.contains('~'))) {
        val seconds = "%.1f".format(java.util.Locale.ROOT, spec.spanTenths / 10f)
        Value(viewModel, R.string.tactics_span_seconds, spec.spanTenths, TacticRanges.SPAN_TENTHS, seconds) { value ->
            slide("span") { it.copy(spanTenths = value) }
        }
        Text(stringResource(R.string.tactics_speed_hint), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
    }
    if (kind == TacticKind.ZONE && spec.zone != ZoneForm.FRAME) {
        Words(element.clip.id, "tactics-zone-text", R.string.tactics_zone_text, spec.text, TacticRanges.MAX_TEXT, false,
            { value -> slide("text") { it.copy(text = value) } }, viewModel::gestureEnd)
    }
    if (kind == TacticKind.MARKER) {
        Choice(R.string.tactics_glyph, MarkerGlyph.entries, spec.glyph, { it.labelRes }, "tactics-glyph") { glyph ->
            set { it.copy(glyph = glyph) }
        }
        if (spec.glyph == MarkerGlyph.STEP) {
            Words(element.clip.id, "tactics-step", R.string.tactics_step_number, spec.number, TacticRanges.MAX_NUMBER,
                true, { value -> slide("number") { it.copy(number = value) } }, viewModel::gestureEnd)
            // A numbered disc is also a player of a board, whose name shows under it.
            Words(element.clip.id, "tactics-player-name", R.string.tactics_name, spec.text, TacticRanges.MAX_TEXT, false,
                { value -> slide("name") { it.copy(text = value) } }, viewModel::gestureEnd)
        }
    }

    ColorRow(
        "tactic", R.string.tactics_color, style.color,
        onChoose = { argb -> set(styled { it.copy(color = argb) }) },
        onDrag = { argb -> slide("colour", styled { it.copy(color = argb) }) },
        onDragEnd = viewModel::gestureEnd,
    )

    if (kind == TacticKind.ZONE) {
        Choice(R.string.tactics_zone_form, ZoneForm.entries, spec.zone, { it.labelRes }, "tactics-zone") { form ->
            set { TacticEditing.reform(it, form) }
        }
    }
    if (kind == TacticKind.CIRCLE) {
        Choice<PlayerMark?>(R.string.tactics_mark, PlayerMark.entries, PlayerMarks.of(spec), { it?.labelRes ?: 0 }, "tactics-mark") { mark ->
            if (mark != null) set { PlayerMarks.apply(it, mark) }
        }
        Choice(R.string.tactics_ring, RingStyle.entries, spec.ring, { it.labelRes }, "tactics-ring") { ring ->
            set { it.copy(ring = ring) }
        }
        Toggle(R.string.tactics_direction, spec.directionDegrees != null, "tactics-direction") { on ->
            set { it.copy(directionDegrees = if (on) 0 else null) }
        }
        spec.directionDegrees?.let { degrees ->
            Value(viewModel, R.string.tactics_direction_angle, degrees, 0..359, "$degrees°") { value ->
                slide("direction") { it.copy(directionDegrees = value) }
            }
        }
    }
    if (kind == TacticKind.ARROW) {
        Choice(R.string.tactics_head, ArrowHead.entries, spec.head, { it.labelRes }, "tactics-head") { head ->
            set { it.copy(head = head) }
        }
        Choice(R.string.tactics_tail, ArrowHead.entries, spec.tail, { it.labelRes }, "tactics-tail") { tail ->
            set { it.copy(tail = tail) }
        }
        Value(viewModel, R.string.tactics_bend, spec.bendPercent, TacticRanges.BEND, "${spec.bendPercent}%") { value ->
            slide("bend") { it.copy(bendPercent = value) }
        }
        Value(viewModel, R.string.tactics_head_size, spec.headPercent, TacticRanges.HEAD, "${spec.headPercent}%") { value ->
            slide("head") { it.copy(headPercent = value) }
        }
        Choice(R.string.tactics_path, ArrowPath.entries, spec.path, { it.labelRes }, "tactics-path") { path ->
            set { it.copy(path = path) }
        }
        Toggle(R.string.tactics_twin, spec.twin, "tactics-twin") { on -> set { it.copy(twin = on) } }
        Toggle(R.string.tactics_taper, spec.taper, "tactics-taper") { on -> set { it.copy(taper = on) } }
    }
    if (spec.keys.isNotEmpty()) {
        Toggle(R.string.tactics_trail, spec.trail, "tactics-trail") { on -> set { it.copy(trail = on) } }
        Toggle(R.string.tactics_ends, spec.ends, "tactics-ends") { on -> set { it.copy(ends = on) } }
    }
    if (kind == TacticKind.LINE) {
        Toggle(R.string.tactics_smooth, spec.smooth, "tactics-smooth") { on -> set { it.copy(smooth = on) } }
        Toggle(R.string.tactics_dots, spec.dots, "tactics-dots") { on -> set { it.copy(dots = on) } }
        Toggle(R.string.tactics_line_head, spec.lineHead, "tactics-line-head") { on -> set { it.copy(lineHead = on) } }
    }
    if (kind == TacticKind.LINE || kind == TacticKind.ZONE) {
        val add = TacticEditing.canAddPoint(spec)
        val remove = TacticEditing.canRemovePoint(spec)
        if (add || remove) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MpIconButton(
                    MpIcons.Plus, stringResource(R.string.tactics_add_point), viewModel::addPoint,
                    Modifier.testTag("tactics-add-point"), enabled = add,
                )
                MpIconButton(
                    MpIcons.Minus, stringResource(R.string.tactics_remove_point), viewModel::removePoint,
                    Modifier.testTag("tactics-remove-point"), enabled = remove,
                )
            }
        }
    }

    if (kind == TacticKind.CONE) {
        Value(viewModel, R.string.tactics_spread, spec.spreadDegrees, TacticRanges.SPREAD, "${spec.spreadDegrees}°") { value ->
            slide("spread") { it.copy(spreadDegrees = value) }
        }
    }
    if (kind == TacticKind.MEASURE) {
        Value(viewModel, R.string.tactics_scale_metres, spec.scaleMetres, TacticRanges.SCALE_METRES, "${spec.scaleMetres}") {
            value ->
            slide("scale") { it.copy(scaleMetres = value) }
        }
        Text(stringResource(R.string.tactics_scale_hint), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
    }
    if (kind == TacticKind.GRID) {
        Value(viewModel, R.string.tactics_columns, spec.columns, TacticRanges.COLUMNS, "${spec.columns}") { value ->
            slide("columns") { it.copy(columns = value) }
        }
        Value(viewModel, R.string.tactics_rows, spec.rows, TacticRanges.ROWS, "${spec.rows}") { value ->
            slide("rows") { it.copy(rows = value) }
        }
    }
    if (kind in SIZED) {
        Value(viewModel, R.string.tactics_size, spec.sizePermille, TacticRanges.SIZE, "${spec.sizePermille}") { value ->
            slide("size") { it.copy(sizePermille = value) }
        }
    }
    if (kind == TacticKind.CIRCLE || (kind == TacticKind.LINE && spec.dots)) {
        Value(viewModel, R.string.tactics_flatten, spec.flattenPercent, TacticRanges.FLATTEN, "${spec.flattenPercent}%") {
            value ->
            slide("flatten") { it.copy(flattenPercent = value) }
        }
    }
    Value(viewModel, R.string.tactics_width, style.widthPermille, TacticRanges.WIDTH, "${style.widthPermille}") { value ->
        slide("width", styled { it.copy(widthPermille = value) })
    }
    Value(viewModel, R.string.tactics_opacity, style.opacityPercent, TacticRanges.PERCENT, "${style.opacityPercent}%") {
        value ->
        slide("opacity", styled { it.copy(opacityPercent = value) })
    }
    if (kind == TacticKind.CIRCLE || kind == TacticKind.SPOTLIGHT ||
        (kind == TacticKind.ZONE && spec.zone != ZoneForm.FRAME)
    ) {
        Value(viewModel, R.string.tactics_fill, style.fillPercent, TacticRanges.PERCENT, "${style.fillPercent}%") { value ->
            slide("fill", styled { it.copy(fillPercent = value) })
        }
    }
    Value(viewModel, R.string.tactics_glow, style.glowPercent, TacticRanges.PERCENT, "${style.glowPercent}%") { value ->
        slide("glow", styled { it.copy(glowPercent = value) })
    }
    if (kind in WORDED) {
        Value(viewModel, R.string.tactics_text_size, spec.textPercent, TacticRanges.TEXT_SIZE, "${spec.textPercent}%") {
            value ->
            slide("text-size") { it.copy(textPercent = value) }
        }
    }
    Value(viewModel, R.string.tactics_rotation, spec.rotationDegrees, TacticRanges.ROTATION, "${spec.rotationDegrees}°") {
        value ->
        slide("rotation") { it.copy(rotationDegrees = value) }
    }
    Toggle(R.string.tactics_outline, spec.outline, "tactics-outline") { on -> set { it.copy(outline = on) } }
    if (kind == TacticKind.SPOTLIGHT) {
        Value(viewModel, R.string.tactics_dim, spec.dimPercent, TacticRanges.PERCENT, "${spec.dimPercent}%") { value ->
            slide("dim") { it.copy(dimPercent = value) }
        }
    }
    val lined = kind == TacticKind.ARROW || kind == TacticKind.LINE || kind == TacticKind.FREEHAND ||
        kind == TacticKind.CONE || kind == TacticKind.MEASURE || kind == TacticKind.GRID ||
        (kind == TacticKind.ZONE && spec.zone != ZoneForm.FRAME)
    if (lined || kind == TacticKind.CIRCLE) {
        Toggle(R.string.tactics_dashed, style.dashed, "tactics-dashed") { on -> set(styled { it.copy(dashed = on) }) }
    }
    if (kind == TacticKind.ARROW || (kind == TacticKind.ZONE && spec.zone != ZoneForm.FRAME)) {
        Toggle(R.string.tactics_gradient, style.gradient, "tactics-gradient") { on ->
            set(styled { it.copy(gradient = on) })
        }
        if (style.gradient) {
            ColorRow(
                "tactic-from", R.string.tactics_color_from, style.color2,
                onChoose = { argb -> set(styled { it.copy(color2 = argb) }) },
                onDrag = { argb -> slide("colour2", styled { it.copy(color2 = argb) }) },
                onDragEnd = viewModel::gestureEnd,
            )
        }
    }
}

@Composable
private fun MotionSettings(viewModel: TacticStudioViewModel, spec: TacticSpec) {
    val motion = spec.motion
    fun moved(change: (TacticMotion) -> TacticMotion): (TacticSpec) -> TacticSpec = { it.copy(motion = change(it.motion)) }
    fun set(change: (TacticMotion) -> TacticMotion) = viewModel.update(null, moved(change))
    fun slide(key: String, change: (TacticMotion) -> TacticMotion) = viewModel.update(key, moved(change))

    Choice(R.string.tactics_enter, TacticEnter.entries, motion.enter, { it.labelRes }, "tactics-enter") { enter ->
        set { it.copy(enter = enter) }
    }
    if (motion.enter != TacticEnter.NONE) {
        MpDurationSlider(
            stringResource(R.string.tactics_enter_length), motion.enterUs, 100_000L..MAX_ANIMATION_US,
            { value -> slide("enter") { it.copy(enterUs = value) } }, viewModel::gestureEnd,
        )
    }
    Choice(R.string.tactics_exit, TacticExit.entries, motion.exit, { it.labelRes }, "tactics-exit") { exit ->
        set { it.copy(exit = exit) }
    }
    if (motion.exit != TacticExit.NONE) {
        MpDurationSlider(
            stringResource(R.string.tactics_exit_length), motion.exitUs, 100_000L..MAX_ANIMATION_US,
            { value -> slide("exit") { it.copy(exitUs = value) } }, viewModel::gestureEnd,
        )
    }
    MpDurationSlider(
        stringResource(R.string.tactics_delay), motion.delayUs, 0L..MAX_ANIMATION_US,
        { value -> slide("delay") { it.copy(delayUs = value) } }, viewModel::gestureEnd,
    )
    Choice(R.string.tactics_loop, TacticLoop.entries, motion.loop, { it.labelRes }, "tactics-loop") { loop ->
        set { it.copy(loop = loop) }
    }
    if (motion.loop != TacticLoop.NONE) {
        Value(viewModel, R.string.tactics_speed, motion.speedPercent, TacticRanges.SPEED, "${motion.speedPercent}%") {
            value ->
            slide("speed") { it.copy(speedPercent = value) }
        }
    }
    Choice(R.string.tactics_easing, Eases, motion.easing, { it.easeLabelRes }, "tactics-easing") { easing ->
        set { it.copy(easing = easing) }
    }
}

@Composable
private fun TimeSettings(viewModel: TacticStudioViewModel, state: StudioUiState, element: StudioElement) {
    val clip = element.clip
    val spec = element.spec
    val total = state.project?.durationUs ?: 0L
    val position by viewModel.preview.positionUs.collectAsStateWithLifecycle()
    val local = position - clip.startUs
    val here = if (local >= 0 && local < clip.durationUs) TacticEditing.keyAt(spec, local) else null

    MpDurationSlider(
        stringResource(R.string.tactics_start), clip.startUs, 0L..maxOf(0L, total - MIN_CLIP_US),
        { viewModel.setStart(it, sliding = true) }, viewModel::gestureEnd,
    )
    MpDurationSlider(
        stringResource(R.string.tactics_length), clip.durationUs,
        MIN_CLIP_US..maxOf(MIN_CLIP_US, total - clip.startUs, clip.durationUs),
        { viewModel.setLength(it, sliding = true) }, viewModel::gestureEnd,
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        MpIconButton(
            MpIcons.TrimStart, stringResource(R.string.tactics_start_here), viewModel::startHere,
            Modifier.testTag("tactics-start-here"),
        )
        MpIconButton(
            MpIcons.TrimEnd, stringResource(R.string.tactics_end_here), viewModel::endHere,
            Modifier.testTag("tactics-end-here"),
        )
    }

    Text(stringResource(R.string.tactics_keys), style = MaterialTheme.typography.titleSmall)
    Text(stringResource(R.string.tactics_keys_hint), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
    Text(stringResource(R.string.tactics_keys_count, spec.keys.size), style = MaterialTheme.typography.labelMedium)
    Row(verticalAlignment = Alignment.CenterVertically) {
        MpIconButton(
            MpIcons.PrevKey, stringResource(R.string.key_previous), { viewModel.goToKey(false) },
            enabled = spec.keys.isNotEmpty(),
        )
        if (here == null) {
            MpIconButton(
                MpIcons.Keyframe, stringResource(R.string.tactics_key_add), viewModel::addKey,
                Modifier.testTag("tactics-key-add"),
                enabled = local >= 0 && local < clip.durationUs && !element.track.locked,
                tint = MpColors.VioletLight,
            )
        } else {
            MpIconButton(
                MpIcons.KeyRemove, stringResource(R.string.tactics_key_remove), viewModel::removeKey,
                Modifier.testTag("tactics-key-remove"),
            )
        }
        MpIconButton(
            MpIcons.NextKey, stringResource(R.string.key_next), { viewModel.goToKey(true) },
            enabled = spec.keys.isNotEmpty(),
        )
        if (spec.keys.isNotEmpty()) {
            MpIconButton(
                MpIcons.KeysClear, stringResource(R.string.tactics_keys_clear), viewModel::clearKeys,
                Modifier.testTag("tactics-keys-clear"),
            )
        }
    }
    if (here != null && spec.keys.size > 1) {
        Choice(R.string.tactics_easing, Eases, here.easing, { it.easeLabelRes }, "tactics-key-easing") { easing ->
            viewModel.update(null) { TacticEditing.easeKey(it, local, easing) }
        }
    }
}

private val SIZED = setOf(
    TacticKind.CIRCLE, TacticKind.SPOTLIGHT, TacticKind.TAG, TacticKind.LABEL, TacticKind.MARKER, TacticKind.CALLOUT,
    TacticKind.MEASURE, TacticKind.ANGLE,
)
private val WORDED = setOf(
    TacticKind.TAG, TacticKind.LABEL, TacticKind.CALLOUT, TacticKind.MEASURE, TacticKind.ANGLE, TacticKind.MARKER,
)
private val TURNED_BACK = setOf(TacticKind.ARROW, TacticKind.LINE, TacticKind.FREEHAND, TacticKind.MEASURE)

/** One small step, in parts of the frame. */
private const val NUDGE = 0.01f

/** Quick changes to the selected element: flip, turn round, resize, centre, nudge and borrow a style. */
@OptIn(ExperimentalLayoutApi::class)
/** Marks of the followed player's run, and shapes that join him to other followed players. */
@Composable
private fun Moving(viewModel: TacticStudioViewModel, element: StudioElement) {
    val locked = element.track.locked
    val metres = stringResource(R.string.tactics_measure_metres)
    Text(stringResource(R.string.tactics_moving), style = MaterialTheme.typography.titleSmall)
    Text(
        stringResource(R.string.tactics_moving_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MpColors.Muted,
    )
    FlowRow(Modifier.fillMaxWidth().testTag("tactics-moving")) {
        Act(MpIcons.Play, R.string.tactics_play_followed, "tactics-play-element", true) {
            viewModel.playFrom(element.clip.startUs)
        }
        Act(MpIcons.Trail, R.string.tactics_run_trail, "tactics-run-trail", !locked) { viewModel.addRun(RunMark.TRAIL) }
        Act(MpIcons.Tail, R.string.tactics_run_tail, "tactics-run-tail", !locked) { viewModel.addRun(RunMark.TAIL) }
        Act(MpIcons.RunArrow, R.string.tactics_run_arrow, "tactics-run-arrow", !locked) { viewModel.addRun(RunMark.ARROW) }
        Act(MpIcons.LinkLine, R.string.tactics_link_line, "tactics-link-line", !locked) { viewModel.startLinking(LinkShape.LINE) }
        Act(MpIcons.LinkZone, R.string.tactics_link_zone, "tactics-link-zone", !locked) { viewModel.startLinking(LinkShape.ZONE) }
        Act(MpIcons.LinkArrow, R.string.tactics_link_arrow, "tactics-link-arrow", !locked) { viewModel.startLinking(LinkShape.ARROW) }
        Act(MpIcons.LinkMeasure, R.string.tactics_link_measure, "tactics-link-measure", !locked) {
            viewModel.startLinking(LinkShape.MEASURE, metres)
        }
    }
}

@Composable
private fun Arrange(viewModel: TacticStudioViewModel, state: StudioUiState, element: StudioElement) {
    val locked = element.track.locked
    Text(stringResource(R.string.tactics_arrange), style = MaterialTheme.typography.titleSmall)
    FlowRow(Modifier.fillMaxWidth().testTag("tactics-arrange")) {
        Act(MpIcons.Mirror, R.string.tactics_mirror_across, "tactics-mirror-across", !locked) { viewModel.mirror(true) }
        Act(MpIcons.FlipDown, R.string.tactics_mirror_down, "tactics-mirror-down", !locked) { viewModel.mirror(false) }
        if (element.spec.kind in TURNED_BACK) {
            Act(MpIcons.Reverse, R.string.tactics_reverse, "tactics-reverse", !locked) { viewModel.reverse() }
        }
        Act(MpIcons.Bigger, R.string.tactics_bigger, "tactics-bigger", !locked) { viewModel.scale(1.15f) }
        Act(MpIcons.Smaller, R.string.tactics_smaller, "tactics-smaller", !locked) { viewModel.scale(1f / 1.15f) }
        Act(MpIcons.CentreAcross, R.string.tactics_centre_across, "tactics-centre-across", !locked) { viewModel.centre(true) }
        Act(MpIcons.CentreDown, R.string.tactics_centre_down, "tactics-centre-down", !locked) { viewModel.centre(false) }
        Act(MpIcons.Earlier, R.string.tactics_nudge_left, "tactics-nudge-left", !locked) { viewModel.nudge(-NUDGE, 0f) }
        Act(MpIcons.Later, R.string.tactics_nudge_right, "tactics-nudge-right", !locked) { viewModel.nudge(NUDGE, 0f) }
        Act(MpIcons.Up, R.string.tactics_nudge_up, "tactics-nudge-up", !locked) { viewModel.nudge(0f, -NUDGE) }
        Act(MpIcons.Down, R.string.tactics_nudge_down, "tactics-nudge-down", !locked) { viewModel.nudge(0f, NUDGE) }
        Act(MpIcons.CopyStyle, R.string.tactics_copy_style, "tactics-copy-style", true) { viewModel.copyStyle() }
        Act(MpIcons.PasteStyle, R.string.tactics_paste_style, "tactics-paste-style", !locked && state.styleCopied) {
            viewModel.pasteStyle()
        }
    }
}

@Composable
private fun Act(icon: ImageVector, label: Int, tag: String, enabled: Boolean, onClick: () -> Unit) {
    MpIconButton(icon, stringResource(label), onClick, Modifier.testTag(tag), enabled = enabled)
}

// region small controls

@Composable
private fun <T> Choice(
    title: Int,
    options: List<T>,
    selected: T,
    label: (T) -> Int,
    tag: String,
    onSelect: (T) -> Unit,
) {
    Column {
        Text(stringResource(title), style = MaterialTheme.typography.labelMedium)
        MpChoiceRow(
            options = options,
            selected = selected,
            label = { stringResource(label(it)) },
            onSelect = onSelect,
            tag = { "$tag-$it" },
        )
    }
}

@Composable
private fun Toggle(title: Int, on: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(title), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = on, onCheckedChange = onChange, modifier = Modifier.testTag(tag))
    }
}

@Composable
private fun Value(
    viewModel: TacticStudioViewModel,
    title: Int,
    value: Int,
    range: IntRange,
    text: String,
    onChange: (Int) -> Unit,
) {
    MpLabeledSlider(
        label = stringResource(title),
        value = value,
        range = range,
        onChange = onChange,
        valueText = ltr(text),
        onChangeFinished = viewModel::gestureEnd,
    )
}

@Composable
private fun ColorRow(
    tag: String,
    title: Int,
    argb: Int,
    onChoose: (Int) -> Unit,
    onDrag: (Int) -> Unit,
    onDragEnd: () -> Unit,
) {
    Column {
        MpColorChoice(
            tag = tag,
            label = stringResource(title),
            current = argb.toLong() and 0xFFFFFFFFL,
            allowNone = false,
            onChoose = { onChoose(it.toInt()) },
            onDrag = { onDrag(it.toInt()) },
            onDragEnd = onDragEnd,
        )
    }
}

/** A short field that keeps its own text while it is typed in, so that the cursor never jumps. */
@Composable
private fun Words(
    owner: String,
    tag: String,
    title: Int,
    value: String,
    limit: Int,
    numbers: Boolean,
    onChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    var typed by remember(owner) { mutableStateOf(value) }
    // Undo and redo change the element behind the field's back.
    var known by remember(owner) { mutableStateOf(value) }
    var focused by remember(owner) { mutableStateOf(false) }
    if (value != known) {
        known = value
        typed = value
    }
    OutlinedTextField(
        value = typed,
        onValueChange = {
            typed = it.take(limit)
            known = typed
            onChange(typed)
        },
        label = { Text(stringResource(title)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (numbers) KeyboardType.Number else KeyboardType.Text),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
            .onFocusChanged {
                // Leaving the field ends the step that undo takes back.
                if (focused && !it.isFocused) onDone()
                focused = it.isFocused
            },
    )
}

// endregion
