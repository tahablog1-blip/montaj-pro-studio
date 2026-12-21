@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.montajpro.feature.football

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.montajpro.core.export.FrameSize
import com.montajpro.core.graphics.Backdrop
import com.montajpro.core.graphics.ColorRole
import com.montajpro.core.graphics.EnterMotion
import com.montajpro.core.graphics.ExitMotion
import com.montajpro.core.graphics.FromSide
import com.montajpro.core.graphics.GraphicCatalog
import com.montajpro.core.graphics.GraphicCategory
import com.montajpro.core.graphics.GraphicRanges
import com.montajpro.core.graphics.GraphicSpec
import com.montajpro.core.graphics.GraphicTemplate
import com.montajpro.core.graphics.HoldMotion
import com.montajpro.core.graphics.MatchIdentity
import com.montajpro.core.graphics.PartTweak
import com.montajpro.core.graphics.PictureSlot
import com.montajpro.core.graphics.PlayerAward
import com.montajpro.core.graphics.ScoreStatus
import com.montajpro.core.graphics.StatKind
import com.montajpro.core.graphics.StatPeriod
import com.montajpro.core.graphics.TITLE_CHOICES
import com.montajpro.core.graphics.TextField
import com.montajpro.core.graphics.Uses
import com.montajpro.core.graphics.word
import com.montajpro.ui.MpActionButton
import com.montajpro.ui.MpBanner
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColorChoice
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpTextTabs
import com.montajpro.ui.MpLabeledSlider
import com.montajpro.ui.MpTextDialog
import com.montajpro.ui.R

private enum class PanelTab { CONTENT, LOOK, LAYOUT, MOTION }

/** What the editor of one graphic asks of its host. Changes with the same key make one undo step. */
class GraphicEdits(
    val change: (spec: GraphicSpec, key: String) -> Unit,
    val duration: (us: Long) -> Unit,
    /** The finger lifted: what follows is a new undo step. */
    val done: () -> Unit,
    val play: () -> Unit,
    val editMatch: () -> Unit,
    val close: () -> Unit,
)

private enum class Notice { SAVED, PNG_SAVED, PNG_FAILED, PICTURE_FAILED }

/**
 * Everything of one graphic on the timeline that can be changed.
 *
 * @param revision rises on undo and redo, so that the text boxes take the restored words.
 * @param stillSize the frame a transparent picture of the graphic is saved at.
 */
@Composable
fun GraphicPanel(
    clipId: String,
    spec: GraphicSpec,
    durationUs: Long,
    match: MatchIdentity,
    revision: Int,
    stillSize: FrameSize,
    edits: GraphicEdits,
    viewModel: FootballViewModel = hiltViewModel(),
) {
    val template = GraphicCatalog.byId(spec.template) ?: return
    var tab by rememberSaveable(clipId) { mutableStateOf(PanelTab.CONTENT) }
    var notice by remember(clipId) { mutableStateOf<Notice?>(null) }
    var naming by remember { mutableStateOf(false) }
    var resets by remember(clipId) { mutableStateOf(0) }
    val context = LocalContext.current

    /** A choice that is complete as soon as it is made. */
    val choose = { next: GraphicSpec, key: String ->
        edits.change(next, key)
        edits.done()
    }
    val savePng = {
        viewModel.savePng(spec, match, stillSize, durationUs) { ok ->
            notice = if (ok) Notice.PNG_SAVED else Notice.PNG_FAILED
        }
    }
    val storage = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) savePng() else notice = Notice.PNG_FAILED
    }

    Column(Modifier.fillMaxWidth().testTag("graphic-panel")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(templateName(template.id)),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = MpDimens.SpaceM),
            )
            MpIconButton(MpIcons.Play, stringResource(R.string.common_play), edits.play, Modifier.testTag("graphic-play"))
            MpIconButton(
                MpIcons.Bookmark,
                stringResource(R.string.fb_save_mine),
                { naming = true },
                Modifier.testTag("graphic-save"),
            )
            MpIconButton(
                MpIcons.Image,
                stringResource(R.string.fb_save_png),
                {
                    val needsAsking = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                        context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                        PackageManager.PERMISSION_GRANTED
                    if (needsAsking) storage.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) else savePng()
                },
                Modifier.testTag("graphic-png"),
            )
            MpIconButton(
                MpIcons.Undo,
                stringResource(R.string.fb_reset_design),
                {
                    // Everything chosen in the studio stays; every change to the design goes.
                    choose(
                        GraphicSpec(
                            spec.template,
                            team = spec.team,
                            player = spec.player,
                            secondPlayer = spec.secondPlayer,
                            event = spec.event,
                            status = spec.status,
                            stat = spec.stat,
                            period = spec.period,
                            award = spec.award,
                        ),
                        "graphic-reset",
                    )
                    resets++
                },
                Modifier.testTag("graphic-reset"),
            )
            MpIconButton(
                MpIcons.Check,
                stringResource(R.string.fb_done),
                edits.close,
                Modifier.testTag("graphic-close"),
                tint = MpColors.VioletLight,
            )
        }
        MpTextTabs(
            options = PanelTab.entries,
            selected = tab,
            label = {
                stringResource(
                    when (it) {
                        PanelTab.CONTENT -> R.string.fb_tab_content
                        PanelTab.LOOK -> R.string.fb_tab_look
                        PanelTab.LAYOUT -> R.string.fb_tab_layout
                        PanelTab.MOTION -> R.string.fb_tab_motion
                    },
                )
            },
            onSelect = { tab = it },
            modifier = Modifier.padding(horizontal = MpDimens.SpaceS),
            tag = { "graphic-tab-${it.name}" },
        )
        notice?.let { shown ->
            MpBanner(
                message = stringResource(
                    when (shown) {
                        Notice.SAVED -> R.string.fb_saved_mine
                        Notice.PNG_SAVED -> R.string.fb_png_saved
                        Notice.PNG_FAILED -> R.string.fb_png_failed
                        Notice.PICTURE_FAILED -> R.string.fb_picture_failed
                    },
                ),
                onDismiss = { notice = null },
                isError = shown == Notice.PNG_FAILED || shown == Notice.PICTURE_FAILED,
                modifier = Modifier.padding(horizontal = MpDimens.SpaceS).testTag("graphic-notice"),
            )
        }
        // A new scroll position for each tab.
        key(tab) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = MpDimens.SpaceM, vertical = MpDimens.SpaceS)
                    .testTag("graphic-content"),
                verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
            ) {
                when (tab) {
                    PanelTab.CONTENT -> Content(
                        clipId,
                        spec,
                        match,
                        template,
                        "$revision/$resets",
                        edits,
                        choose,
                        viewModel,
                    ) { notice = Notice.PICTURE_FAILED }

                    PanelTab.LOOK -> Look(spec, edits, choose)
                    PanelTab.LAYOUT -> Layout(spec, template, edits, choose)
                    PanelTab.MOTION -> Movement(spec, durationUs, edits, choose)
                }
            }
        }
    }

    if (naming) {
        val initial = stringResource(templateName(template.id))
        MpTextDialog(
            title = stringResource(R.string.fb_name_design),
            initial = initial,
            onConfirm = { name ->
                viewModel.saveDesign(name, spec, durationUs)
                naming = false
                notice = Notice.SAVED
            },
            onDismiss = { naming = false },
        )
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun Content(
    clipId: String,
    spec: GraphicSpec,
    match: MatchIdentity,
    template: GraphicTemplate,
    revision: String,
    edits: GraphicEdits,
    choose: (GraphicSpec, String) -> Unit,
    viewModel: FootballViewModel,
    onPictureFailed: () -> Unit,
) {
    val studio = StudioContext(match, 1f, true, 0)
    // Words drawn on the video are in the match's language; the screens are in the phone's.
    val pick = rememberPicturePicker(viewModel, onFailed = onPictureFailed) { key, path ->
        val slot = PictureSlot.entries.firstOrNull { it.name == key } ?: return@rememberPicturePicker
        choose(spec.copy(pictures = spec.pictures + (slot to path)), "graphic-picture-$key")
    }

    Label(stringResource(R.string.fb_design))
    MpChoiceRow(
        options = GraphicCatalog.of(template.category).map { it.id },
        selected = spec.template,
        label = { stringResource(templateName(it)) },
        onSelect = { choose(spec.copy(template = it), "graphic-design") },
        tag = { "graphic-design-$it" },
    )
    if (Uses.TEAM in template.uses) {
        Label(stringResource(R.string.fb_team))
        TeamChoice(studio, spec.team) { choose(spec.copy(team = it), "graphic-team") }
    }
    if (Uses.EVENT in template.uses) {
        Label(stringResource(R.string.fb_event))
        EventChoice(spec.event) { choose(spec.copy(event = it), "graphic-event") }
    }
    if (Uses.STATUS in template.uses) {
        Label(stringResource(R.string.fb_status))
        MpChoiceRow(
            options = ScoreStatus.entries,
            selected = spec.status,
            label = { stringResource(statusName(it)) },
            onSelect = { choose(spec.copy(status = it), "graphic-status") },
            tag = { "graphic-status-${it.name}" },
        )
    }
    if (Uses.AWARD in template.uses) {
        Label(stringResource(R.string.fb_award))
        val language = uiLanguage()
        MpChoiceRow(
            options = PlayerAward.entries,
            selected = spec.award,
            label = { it.word.of(language) },
            onSelect = { choose(spec.copy(award = it), "graphic-award") },
        )
    }
    if (Uses.STAT in template.uses) {
        Label(stringResource(R.string.fb_stat))
        val language = uiLanguage()
        MpChoiceRow(
            options = StatKind.entries,
            selected = spec.stat,
            label = { it.word.of(language) },
            onSelect = { choose(spec.copy(stat = it), "graphic-stat") },
        )
    }
    if (Uses.PERIOD in template.uses) {
        Label(stringResource(R.string.fb_period))
        MpChoiceRow(
            options = StatPeriod.entries,
            selected = spec.period,
            label = { stringResource(periodName(it)) },
            onSelect = { choose(spec.copy(period = it), "graphic-period") },
        )
    }
    if (Uses.PLAYER in template.uses) {
        Label(stringResource(R.string.fb_player))
        PlayerChoice(studio, spec.team, spec.player) { choose(spec.copy(player = it), "graphic-player") }
    }
    if (Uses.SECOND_PLAYER in template.uses) {
        Label(stringResource(R.string.fb_second_player))
        PlayerChoice(studio, spec.team, spec.secondPlayer) { choose(spec.copy(secondPlayer = it), "graphic-second") }
    }
    if (template.texts.isNotEmpty()) {
        Hint(stringResource(R.string.fb_text_hint))
    }
    template.texts.forEach { field ->
        // The box is the source of what it shows, so typing never lags; it is renewed on undo.
        var typed by remember(clipId, field, revision) { mutableStateOf(spec.texts[field].orEmpty()) }
        val write = { text: String ->
            typed = text
            val texts = if (text.isEmpty()) spec.texts - field else spec.texts + (field to text)
            edits.change(spec.copy(texts = texts), "graphic-text-${field.name}")
        }
        Field(
            stringResource(textFieldName(field)),
            typed,
            write,
            Modifier.fillMaxWidth().testTag("graphic-text-${field.name}"),
        )
        if (field == TextField.TITLE && template.category == GraphicCategory.TITLE) {
            Label(stringResource(R.string.fb_ready_titles))
            MpChoiceRow(
                options = TITLE_CHOICES,
                selected = TITLE_CHOICES.firstOrNull { it.of(match.language) == typed },
                label = { it.of(match.language) },
                onSelect = {
                    write(it.of(match.language))
                    edits.done()
                },
            )
        }
    }
    if (Uses.COUNTER in template.uses) {
        SwitchLine(
            stringResource(R.string.fb_count_up),
            spec.countUp,
            { choose(spec.copy(countUp = it), "graphic-count") },
        )
    }
    template.pictures.forEach { slot ->
        val own = spec.pictures[slot]
        val fromMatch = when (slot) {
            PictureSlot.HOME_LOGO -> match.home.logo
            PictureSlot.AWAY_LOGO -> match.away.logo
            PictureSlot.PHOTO -> match.team(spec.team).players.getOrNull(spec.player)?.photo.orEmpty()
            PictureSlot.SECOND_PHOTO -> match.team(spec.team).players.getOrNull(spec.secondPlayer)?.photo.orEmpty()
            PictureSlot.LOGO -> ""
        }
        PictureLine(
            label = stringResource(pictureName(slot)),
            path = own ?: fromMatch,
            chooseLabel = stringResource(
                if (slot == PictureSlot.HOME_LOGO || slot == PictureSlot.AWAY_LOGO || slot == PictureSlot.LOGO) {
                    R.string.fb_choose_logo
                } else {
                    R.string.fb_choose_photo
                },
            ),
            onChoose = { pick(slot.name) },
            onRemove = { choose(spec.copy(pictures = spec.pictures - slot), "graphic-picture-${slot.name}") },
            tag = "graphic-picture-${slot.name}",
        )
        if (own == null && fromMatch.isNotBlank()) Hint(stringResource(R.string.fb_own))
    }
    MpActionButton(
        MpIcons.Edit,
        stringResource(R.string.fb_match),
        edits.editMatch,
        Modifier.testTag("graphic-edit-match"),
    )
}

@Composable
private fun Look(spec: GraphicSpec, edits: GraphicEdits, choose: (GraphicSpec, String) -> Unit) {
    ColorRole.entries.forEach { role ->
        val key = "graphic-color-${role.name}"
        val apply = { color: Long ->
            val colors = if (color ushr 24 == 0L) spec.colors - role else spec.colors + (role to color)
            spec.copy(colors = colors)
        }
        MpColorChoice(
            tag = key,
            label = stringResource(colorRoleName(role)),
            current = spec.colors[role] ?: 0,
            allowNone = true,
            onChoose = { choose(apply(it), key) },
            onDrag = { edits.change(apply(it), key) },
            onDragEnd = edits.done,
            noneName = stringResource(R.string.fb_color_auto),
        )
    }
    Label(stringResource(R.string.fb_font))
    FontStrip(
        spec.font,
        { choose(spec.copy(font = it), "graphic-font") },
        followLabel = stringResource(R.string.fb_font_match),
    )
    Amount(R.string.fb_text_size, spec.textScalePercent, GraphicRanges.textScale, 100, edits) {
        spec.copy(textScalePercent = it)
    }
    Amount(R.string.fb_logo_size, spec.logoScalePercent, GraphicRanges.logoScale, 100, edits) {
        spec.copy(logoScalePercent = it)
    }
    Amount(R.string.fb_panel_opacity, spec.panelOpacityPercent, GraphicRanges.percent, 100, edits) {
        spec.copy(panelOpacityPercent = it)
    }
    Amount(R.string.fb_opacity, spec.opacityPercent, GraphicRanges.percent, 100, edits) {
        spec.copy(opacityPercent = it)
    }
    Amount(R.string.fb_shadow, spec.shadowPercent, GraphicRanges.percent, 60, edits) { spec.copy(shadowPercent = it) }
    Amount(R.string.fb_glow, spec.glowPercent, GraphicRanges.percent, 60, edits) { spec.copy(glowPercent = it) }
    Amount(R.string.fb_border, spec.borderPercent, GraphicRanges.percent, 50, edits) { spec.copy(borderPercent = it) }
    Label(stringResource(R.string.fb_backdrop))
    OwnOr(Backdrop.entries, spec.backdrop, { backdropName(it) }, "graphic-backdrop") {
        choose(spec.copy(backdrop = it), "graphic-backdrop")
    }
}

@Composable
private fun Amount(
    label: Int,
    value: Int,
    range: IntRange,
    resetTo: Int,
    edits: GraphicEdits,
    apply: (Int) -> GraphicSpec,
) {
    MpLabeledSlider(
        label = stringResource(label),
        value = value,
        range = range,
        onChange = { edits.change(apply(it), "graphic-amount-$label") },
        onChangeFinished = edits.done,
        resetTo = resetTo,
        valueText = "$value%",
    )
}

@Composable
private fun Layout(
    spec: GraphicSpec,
    template: GraphicTemplate,
    edits: GraphicEdits,
    choose: (GraphicSpec, String) -> Unit,
) {
    Position(R.string.fb_move_x, spec.offsetX, edits, "x") { spec.copy(offsetX = it) }
    Position(R.string.fb_move_y, spec.offsetY, edits, "y") { spec.copy(offsetY = it) }
    Amount(R.string.fb_size, spec.scalePercent, GraphicRanges.scale, 100, edits) { spec.copy(scalePercent = it) }

    Label(stringResource(R.string.fb_parts))
    var open by rememberSaveable { mutableStateOf("") }
    template.parts.forEach { part ->
        val tweak = spec.parts[part] ?: PartTweak()
        val set = { next: PartTweak ->
            spec.copy(parts = if (next == PartTweak()) spec.parts - part else spec.parts + (part to next))
        }
        val name = partName(part)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(MpColors.Surface)
                .padding(horizontal = MpDimens.SpaceS),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = MpDimens.Touch)
                    .clickable(role = Role.Button) { open = if (open == part) "" else part }
                    .testTag("graphic-part-$part"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    name,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (tweak.hidden) MpColors.Muted else MpColors.OnSurface,
                    modifier = Modifier.weight(1f),
                )
                Icon(if (open == part) MpIcons.Up else MpIcons.Down, contentDescription = null)
            }
            if (open == part) {
                SwitchLine(
                    stringResource(R.string.fb_show_part),
                    !tweak.hidden,
                    { choose(set(tweak.copy(hidden = !it)), "graphic-part-$part") },
                    Modifier.testTag("graphic-part-$part-show"),
                )
                Position(R.string.fb_move_x, tweak.dx, edits, "$part-x") { set(tweak.copy(dx = it)) }
                Position(R.string.fb_move_y, tweak.dy, edits, "$part-y") { set(tweak.copy(dy = it)) }
                MpLabeledSlider(
                    label = stringResource(R.string.fb_size),
                    value = tweak.scalePercent,
                    range = GraphicRanges.partScale,
                    onChange = { edits.change(set(tweak.copy(scalePercent = it)), "graphic-part-$part-size") },
                    onChangeFinished = edits.done,
                    resetTo = 100,
                    valueText = "${tweak.scalePercent}%",
                )
            }
        }
    }
}

/** A move in thousandths of the frame; half a frame each way is enough to reach any edge. */
@Composable
private fun Position(label: Int, value: Int, edits: GraphicEdits, key: String, apply: (Int) -> GraphicSpec) {
    MpLabeledSlider(
        label = stringResource(label),
        value = value,
        range = -600..600,
        onChange = { edits.change(apply(it), "graphic-move-$key") },
        onChangeFinished = edits.done,
        resetTo = 0,
        valueText = "\u2066${value / 10}%\u2069",
    )
}

/** The design's own way, or one of [options]. */
@Composable
private fun <T : Enum<T>> OwnOr(
    options: List<T>,
    selected: T?,
    name: (T) -> Int,
    tag: String,
    onSelect: (T?) -> Unit,
) {
    MpChoiceRow(
        options = listOf<T?>(null) + options,
        selected = selected,
        label = { stringResource(if (it == null) R.string.fb_motion_own else name(it)) },
        onSelect = onSelect,
        tag = { "$tag-${it?.name ?: "own"}" },
    )
}

@Composable
private fun Movement(spec: GraphicSpec, durationUs: Long, edits: GraphicEdits, choose: (GraphicSpec, String) -> Unit) {
    Label(stringResource(R.string.fb_enter))
    OwnOr(EnterMotion.entries, spec.enter, { enterName(it) }, "graphic-enter") {
        choose(spec.copy(enter = it), "graphic-enter")
    }
    Label(stringResource(R.string.fb_hold))
    OwnOr(HoldMotion.entries, spec.hold, { holdName(it) }, "graphic-hold") {
        choose(spec.copy(hold = it), "graphic-hold")
    }
    Label(stringResource(R.string.fb_exit))
    OwnOr(ExitMotion.entries, spec.exit, { exitName(it) }, "graphic-exit") {
        choose(spec.copy(exit = it), "graphic-exit")
    }
    Label(stringResource(R.string.fb_from))
    OwnOr(FromSide.entries, spec.from, { fromName(it) }, "graphic-from") {
        choose(spec.copy(from = it), "graphic-from")
    }
    Amount(R.string.fb_speed, spec.speedPercent, GraphicRanges.speed, 100, edits) { spec.copy(speedPercent = it) }
    val tenths = (durationUs / 100_000).toInt()
    MpLabeledSlider(
        label = stringResource(R.string.fb_duration),
        value = tenths,
        range = 10..300,
        onChange = { edits.duration(it * 100_000L) },
        onChangeFinished = edits.done,
        valueText = seconds(tenths),
        modifier = Modifier.testTag("graphic-duration"),
    )
}
