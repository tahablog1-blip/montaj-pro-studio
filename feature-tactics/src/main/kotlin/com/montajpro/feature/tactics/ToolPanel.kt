@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.montajpro.feature.tactics

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.montajpro.core.tactics.Placement
import com.montajpro.core.tactics.TacticEngine
import com.montajpro.core.tactics.TacticGroup
import com.montajpro.core.tactics.TacticShot
import com.montajpro.core.tactics.TacticKind
import com.montajpro.core.tactics.TacticTemplate
import com.montajpro.core.tactics.TacticTool
import com.montajpro.core.tactics.TacticSpec
import com.montajpro.core.tactics.TacticStyle
import com.montajpro.core.tactics.ArrowHead
import com.montajpro.core.tactics.sanitised
import com.montajpro.core.tactics.accepts
import com.montajpro.core.tactics.fewestPoints
import com.montajpro.core.tactics.placement
import com.montajpro.rendering.GraphicRenderer
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val CardWidth = 88.dp
private val PictureHeight = 52.dp

private const val THUMB_WIDTH = 220
private const val THUMB_HEIGHT = 130
private const val GRASS = 0xFF1E4A2B.toInt()

/** The tools, each shown by what it draws. [tall] has room for them in rows. */
@Composable
internal fun ToolPanel(
    renderer: GraphicRenderer,
    elementCount: Int,
    tall: Boolean,
    onTool: (TacticTool, String) -> Unit,
    onFollow: () -> Unit,
    onFollowTeam: () -> Unit,
    onTemplate: (TacticTemplate, String) -> Unit,
    onList: () -> Unit,
) {
    // No group stands for the ready-made drawings.
    var group by rememberSaveable { mutableStateOf<TacticGroup?>(TacticGroup.PLAYERS) }
    val labelText = stringResource(R.string.tactics_label_default)
    val metresText = stringResource(R.string.tactics_measure_metres)
    val templateWords = stringResource(R.string.tactics_template_words)
    Column(Modifier.fillMaxSize().testTag("tactics-tools")) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = MpDimens.SpaceS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MpChoiceRow(
                options = TacticGroup.entries + listOf<TacticGroup?>(null),
                selected = group,
                label = { stringResource(it?.labelRes ?: R.string.tactics_group_templates) },
                onSelect = { group = it },
                modifier = Modifier.weight(1f),
                tag = { "tactics-group-${it?.name ?: "TEMPLATES"}" },
            )
            TextButton(onClick = onList, modifier = Modifier.testTag("tactics-list")) {
                Icon(MpIcons.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(MpDimens.SpaceXs))
                Text(stringResource(R.string.tactics_elements, elementCount), maxLines = 1)
            }
        }
        val tools = TacticTool.entries.filter { it.group == group }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            val cards: @Composable () -> Unit = {
                if (group == TacticGroup.PLAYERS) {
                    FollowCard(R.string.tactics_follow_new, MpIcons.Tactics, "tactics-follow-new", onFollow)
                    FollowCard(R.string.tactics_follow_team_card, MpIcons.Team, "tactics-follow-team-card", onFollowTeam)
                }
                if (group == null) {
                    // The plays that move come first.
                    TacticTemplate.entries.sortedBy { !it.moving }.forEach { template ->
                        TemplateCard(renderer, template, templateWords) { onTemplate(template, templateWords) }
                    }
                }
                tools.forEach { tool ->
                    val words = if (tool.kind == TacticKind.MEASURE) metresText else labelText
                    ToolCard(renderer, tool, labelText, onClick = { onTool(tool, words) })
                }
            }
            if (tall) {
                FlowRow(
                    Modifier.fillMaxWidth().padding(MpDimens.SpaceS),
                    horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
                    verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
                ) { cards() }
            } else {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(MpDimens.SpaceS),
                    horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
                ) { cards() }
            }
            Text(
                stringResource(R.string.tactics_hint_select),
                style = MaterialTheme.typography.bodySmall,
                color = MpColors.Muted,
                modifier = Modifier.padding(horizontal = MpDimens.SpaceM),
            )
        }
    }
}

/** Starts following a player, or a whole team: the rings that result go where they go. */
@Composable
private fun FollowCard(title: Int, icon: androidx.compose.ui.graphics.vector.ImageVector, tag: String, onClick: () -> Unit) {
    Column(
        Modifier
            .width(CardWidth)
            .clip(MaterialTheme.shapes.medium)
            .background(MpColors.SurfaceHigh)
            .border(1.5.dp, MpColors.VioletLight, MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(PictureHeight), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = MpColors.VioletLight, modifier = Modifier.size(30.dp))
        }
        Text(
            stringResource(title),
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = MpDimens.SpaceXs, vertical = MpDimens.SpaceXs),
        )
    }
}

@Composable
private fun ToolCard(renderer: GraphicRenderer, tool: TacticTool, labelText: String, onClick: () -> Unit) {
    val picture by produceState<ImageBitmap?>(null, tool, labelText) {
        value = withContext(Dispatchers.Default) { thumbnail(renderer, tool, labelText).asImageBitmap() }
    }
    Column(
        Modifier
            .width(CardWidth)
            .clip(MaterialTheme.shapes.medium)
            .background(MpColors.Surface)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("tactics-tool-${tool.name}"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val modifier = Modifier.fillMaxWidth().height(PictureHeight).background(Color(GRASS))
        Box {
            picture.let { if (it != null) Image(it, contentDescription = null, modifier) else Spacer(modifier) }
            if (template.moving) {
                Row(
                    Modifier
                        .padding(MpDimens.SpaceXs)
                        .clip(MaterialTheme.shapes.small)
                        .background(Color(0xB3000000))
                        .padding(horizontal = MpDimens.SpaceXs)
                        .testTag("tactics-template-moving-${template.name}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(MpIcons.Play, contentDescription = null, modifier = Modifier.size(12.dp), tint = Color.White)
                    Text(
                        stringResource(R.string.tactics_templates_moving),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
            }
        }
        Text(
            stringResource(tool.labelRes),
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = MpDimens.SpaceXs, vertical = MpDimens.SpaceXs),
        )
    }
}

/** A ready-made drawing, shown as it will look. */
@Composable
private fun TemplateCard(renderer: GraphicRenderer, template: TacticTemplate, words: String, onClick: () -> Unit) {
    val picture by produceState<ImageBitmap?>(null, template, words) {
        value = withContext(Dispatchers.Default) { templateThumbnail(renderer, template, words).asImageBitmap() }
    }
    Column(
        Modifier
            .width(CardWidth)
            .clip(MaterialTheme.shapes.medium)
            .background(MpColors.Surface)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("tactics-template-${template.name}"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val modifier = Modifier.fillMaxWidth().height(PictureHeight).background(Color(GRASS))
        Box {
            picture.let { if (it != null) Image(it, contentDescription = null, modifier) else Spacer(modifier) }
            if (template.moving) {
                Row(
                    Modifier
                        .padding(MpDimens.SpaceXs)
                        .clip(MaterialTheme.shapes.small)
                        .background(Color(0xB3000000))
                        .padding(horizontal = MpDimens.SpaceXs)
                        .testTag("tactics-template-moving-${template.name}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(MpIcons.Play, contentDescription = null, modifier = Modifier.size(12.dp), tint = Color.White)
                    Text(
                        stringResource(R.string.tactics_templates_moving),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
            }
        }
        Text(
            stringResource(template.labelRes),
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = MpDimens.SpaceXs, vertical = MpDimens.SpaceXs),
        )
    }
}

private fun templateThumbnail(renderer: GraphicRenderer, template: TacticTemplate, words: String): Bitmap {
    val wide = 1000f * THUMB_WIDTH / THUMB_HEIGHT
    val specs = template.create(0.5f, 0.5f, wide.toInt(), 1000).map { spec ->
        val worded = if (spec.text.isBlank() && (spec.kind == TacticKind.LABEL || spec.kind == TacticKind.CALLOUT)) {
            spec.copy(text = words)
        } else {
            spec
        }
        TacticShot(worded.copy(style = worded.style.copy(widthPermille = worded.style.widthPermille + 4)),
            if (template.moving) template.lengthUs / 2 else 700_000, template.lengthUs, settled = true)
    } + if (template.moving) movingPaths(template, wide.toInt()) else emptyList()
    val scene = TacticEngine.scene(specs, wide.toInt(), 1000)
    val bitmap = Bitmap.createBitmap(THUMB_WIDTH, THUMB_HEIGHT, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(GRASS)
    val scale = THUMB_HEIGHT / 1000f
    canvas.scale(scale, scale)
    renderer.draw(canvas, scene, wide.toInt(), 1000)
    return bitmap
}

/** The way each moving player and the ball go in a moving play, as faint dotted paths. */
private fun movingPaths(template: TacticTemplate, wide: Int): List<TacticShot> =
    template.create(0.5f, 0.5f, wide, 1000)
        .filter { it.pointCount == 1 && it.keys.size >= 2 }
        .map { spec ->
            val path = spec.keys.flatMap { it.points }
            TacticShot(
                TacticSpec(
                    TacticKind.FREEHAND, path,
                    style = TacticStyle(color = spec.style.color, widthPermille = 6, opacityPercent = 70, glowPercent = 0, dashed = true),
                    head = ArrowHead.NONE,
                ).sanitised(),
                1_000_000, 2_000_000, settled = true,
            )
        }
        .filter { it.spec.kind.accepts(it.spec.points) }

/** The tool's own element drawn on a patch of grass, close enough to be made out. */
private fun thumbnail(renderer: GraphicRenderer, tool: TacticTool, labelText: String): Bitmap {
    // How wide a piece of a frame with a short side of 1000 the picture shows.
    val view = when (tool.placement) {
        Placement.POINTS -> 760f
        else -> if (tool == TacticTool.LINE_OFFSIDE) 900f else if (tool == TacticTool.ARROW_ATTACK) 520f else 460f
    }
    val feet = when (tool) {
        TacticTool.NAME_TAG -> 0.55f
        TacticTool.SPOTLIGHT -> 0.62f
        TacticTool.PLAYER_FRAME -> 0.57f
        else -> 0.5f
    }
    var spec = tool.create(0.5f, feet, 1000, 1000)
    spec = when (tool) {
        TacticTool.LABEL -> spec.copy(text = labelText, sizePermille = 150)
        TacticTool.NAME_TAG -> spec.copy(sizePermille = 230)
        TacticTool.PLAYER_RING, TacticTool.PULSE_RING, TacticTool.DIRECTION_RING -> spec.copy(sizePermille = 220)
        else -> spec
    }
    spec = spec.copy(style = spec.style.copy(widthPermille = spec.style.widthPermille + 4))
    val scene = TacticEngine.scene(listOf(TacticShot(spec, 700_000, 4_000_000, settled = true)), 1000, 1000)
    val bitmap = Bitmap.createBitmap(THUMB_WIDTH, THUMB_HEIGHT, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(GRASS)
    val scale = THUMB_WIDTH / view
    canvas.scale(scale, scale)
    canvas.translate(view / 2 - 500f, view * THUMB_HEIGHT / THUMB_WIDTH / 2 - 500f)
    renderer.draw(canvas, scene, 1000, 1000)
    return bitmap
}

/** Shown while a chosen tool waits to be put on the picture. */
@Composable
internal fun PlacingPanel(
    tool: TacticTool,
    pointCount: Int,
    onDone: () -> Unit,
    onRemoveLast: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(MpDimens.SpaceM).testTag("tactics-placing"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Text(stringResource(tool.labelRes), style = MaterialTheme.typography.titleSmall)
        Text(
            when (tool.placement) {
                Placement.TAP -> stringResource(R.string.tactics_hint_tap)
                Placement.DRAG -> stringResource(R.string.tactics_hint_drag)
                Placement.POINTS -> stringResource(R.string.tactics_hint_points, pointCount)
                Placement.STROKE -> stringResource(R.string.tactics_hint_stroke)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MpColors.Muted,
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (tool.placement == Placement.POINTS) {
                MpPrimaryButton(
                    stringResource(R.string.tactics_done),
                    onDone,
                    Modifier.testTag("tactics-points-done"),
                    enabled = pointCount >= tool.fewestPoints,
                )
                MpIconButton(
                    MpIcons.Undo, stringResource(R.string.tactics_remove_last), onRemoveLast,
                    Modifier.testTag("tactics-points-remove-last"), enabled = pointCount > 0,
                )
            }
            Spacer(Modifier.weight(1f))
            MpIconButton(
                MpIcons.Close, stringResource(R.string.common_cancel), onCancel,
                Modifier.testTag("tactics-placing-cancel"),
            )
        }
    }
}
