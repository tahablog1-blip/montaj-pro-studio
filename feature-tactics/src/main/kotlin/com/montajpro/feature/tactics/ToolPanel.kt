@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.montajpro.feature.tactics

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
import com.montajpro.core.tactics.ArrowHead
import com.montajpro.core.tactics.SavedTactic
import com.montajpro.core.tactics.Placement
import com.montajpro.core.tactics.TacticEngine
import com.montajpro.core.tactics.TacticGroup
import com.montajpro.core.tactics.TacticKind
import com.montajpro.core.tactics.TacticShot
import com.montajpro.core.tactics.TacticSpec
import com.montajpro.core.tactics.TacticStyle
import com.montajpro.core.tactics.TacticTemplate
import com.montajpro.core.tactics.TacticTool
import com.montajpro.core.tactics.accepts
import com.montajpro.core.tactics.fewestPoints
import com.montajpro.core.tactics.placement
import com.montajpro.core.tactics.sanitised
import com.montajpro.rendering.GraphicRenderer
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpConfirmDialog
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

private const val RECENT = "RECENT"
private const val TEMPLATES = "TEMPLATES"
private const val LIBRARY = "LIBRARY"

/** The icon that stands for each group of tools on the dock. */
private val TacticGroup.icon: ImageVector
    get() = when (this) {
        TacticGroup.PLAYERS -> MpIcons.Locate
        TacticGroup.ARROWS -> MpIcons.RunArrow
        TacticGroup.PASSING -> MpIcons.PassArrow
        TacticGroup.DEFENCE -> MpIcons.Shield
        TacticGroup.ATTACK -> MpIcons.Attack
        TacticGroup.EXPLAIN -> MpIcons.Explain
        TacticGroup.LINES -> MpIcons.Lines
        TacticGroup.ZONES -> MpIcons.LinkZone
        TacticGroup.TEXT -> MpIcons.Text
        TacticGroup.MARKS -> MpIcons.Bookmark
        TacticGroup.MEASURE -> MpIcons.LinkMeasure
        TacticGroup.DRAW -> MpIcons.Pen
    }

/**
 * The tools. A dock at the top holds the smart actions (following, the automatic analysis and the
 * coach) and then one icon for each shelf of tools; under it, the shelf's tools, each shown by what it
 * draws. [tall] has room for them in rows.
 */
@Composable
internal fun ToolPanel(
    renderer: GraphicRenderer,
    recent: List<TacticTool>,
    tall: Boolean,
    onTool: (TacticTool, String) -> Unit,
    onFollow: () -> Unit,
    onFollowTeam: () -> Unit,
    onAuto: () -> Unit,
    onCoach: () -> Unit,
    onTemplate: (TacticTemplate, String) -> Unit,
    library: List<SavedTactic>,
    onLibrary: (SavedTactic) -> Unit,
    onLibraryDelete: (String) -> Unit,
) {
    var shelf by rememberSaveable { mutableStateOf(TacticGroup.PLAYERS.name) }
    val labelText = stringResource(R.string.tactics_label_default)
    val metresText = stringResource(R.string.tactics_measure_metres)
    val templateWords = stringResource(R.string.tactics_template_words)
    // Every picture is drawn once, off the main thread, so that changing shelf shows them at once.
    LaunchedEffect(labelText, templateWords) {
        withContext(Dispatchers.Default) {
            TacticTool.entries.forEach { toolPicture(renderer, it, labelText) }
            TacticTemplate.entries.forEach { templatePicture(renderer, it, templateWords) }
        }
    }
    Column(Modifier.fillMaxSize().testTag("tactics-tools")) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = MpDimens.SpaceS, vertical = MpDimens.SpaceXs),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DockItem(MpIcons.PersonAdd, stringResource(R.string.tactics_follow_new), "tactics-follow-new", smart = true, onClick = onFollow)
            DockItem(MpIcons.Team, stringResource(R.string.tactics_follow_team_card), "tactics-follow-team-card", smart = true, onClick = onFollowTeam)
            DockItem(MpIcons.Ball, stringResource(R.string.tactics_auto_card), "tactics-auto-card", smart = true, onClick = onAuto)
            DockItem(MpIcons.Sparkle, stringResource(R.string.coach_card), "coach-card", smart = true, onClick = onCoach)
            Box(Modifier.padding(horizontal = MpDimens.SpaceXs).width(1.dp).height(40.dp).background(MpColors.Muted.copy(alpha = 0.35f)))
            DockItem(MpIcons.Restore, stringResource(R.string.tactics_group_recent), "tactics-group-$RECENT", selected = shelf == RECENT) { shelf = RECENT }
            TacticGroup.entries.forEach { group ->
                DockItem(group.icon, stringResource(group.labelRes), "tactics-group-${group.name}", selected = shelf == group.name) {
                    shelf = group.name
                }
            }
            DockItem(MpIcons.Templates, stringResource(R.string.tactics_group_templates), "tactics-group-$TEMPLATES", selected = shelf == TEMPLATES) {
                shelf = TEMPLATES
            }
            DockItem(MpIcons.Folder, stringResource(R.string.tactics_group_library), "tactics-group-$LIBRARY", selected = shelf == LIBRARY) {
                shelf = LIBRARY
            }
        }
        if (shelf == LIBRARY) {
            LibraryShelf(library, onLibrary, onLibraryDelete, Modifier.weight(1f))
            return@Column
        }
        val tools = when (shelf) {
            RECENT -> recent
            TEMPLATES -> emptyList()
            else -> TacticTool.entries.filter { it.group.name == shelf }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            val cards: @Composable () -> Unit = {
                if (shelf == TEMPLATES) {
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
            if (shelf == RECENT && recent.isEmpty()) {
                Text(
                    stringResource(R.string.tactics_recent_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MpColors.Muted,
                    modifier = Modifier.padding(MpDimens.SpaceM).testTag("tactics-recent-empty"),
                )
            } else if (tall) {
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

/** One place on the dock: an icon in a circle with its name under it. Smart actions wear the brand colour. */
@Composable
private fun DockItem(
    icon: ImageVector,
    label: String,
    tag: String,
    selected: Boolean = false,
    smart: Boolean = false,
    onClick: () -> Unit,
) {
    val back = when {
        selected -> MpColors.Violet
        smart -> MpColors.VioletLight.copy(alpha = 0.16f)
        else -> MpColors.SurfaceHigh
    }
    val fore = when {
        selected -> Color.White
        smart -> MpColors.VioletLight
        else -> MpColors.OnSurface
    }
    Column(
        Modifier
            .width(60.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .testTag(tag)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(back),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = fore, modifier = Modifier.size(22.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MpColors.VioletLight else MpColors.OnSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/** The pictures of the tools and plays, kept while the app runs. */
private object Pictures {
    private val cache = LruCache<String, ImageBitmap>(96)

    fun get(key: String): ImageBitmap? = cache.get(key)

    fun put(key: String, picture: ImageBitmap): ImageBitmap {
        cache.put(key, picture)
        return picture
    }
}

private fun toolPicture(renderer: GraphicRenderer, tool: TacticTool, labelText: String): ImageBitmap {
    val key = "tool:${tool.name}:$labelText"
    return Pictures.get(key) ?: Pictures.put(key, thumbnail(renderer, tool, labelText).asImageBitmap())
}

private fun templatePicture(renderer: GraphicRenderer, template: TacticTemplate, words: String): ImageBitmap {
    val key = "play:${template.name}:$words"
    return Pictures.get(key) ?: Pictures.put(key, templateThumbnail(renderer, template, words).asImageBitmap())
}

@Composable
private fun ToolCard(renderer: GraphicRenderer, tool: TacticTool, labelText: String, onClick: () -> Unit) {
    val picture by produceState(Pictures.get("tool:${tool.name}:$labelText"), tool, labelText) {
        if (value == null) value = withContext(Dispatchers.Default) { toolPicture(renderer, tool, labelText) }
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
        picture.let { if (it != null) Image(it, contentDescription = null, modifier) else Spacer(modifier) }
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
    val picture by produceState(Pictures.get("play:${template.name}:$words"), template, words) {
        if (value == null) value = withContext(Dispatchers.Default) { templatePicture(renderer, template, words) }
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
    repeat: Boolean,
    newColor: Int?,
    onRepeat: () -> Unit,
    onNewColor: (Int?) -> Unit,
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
                    icon = MpIcons.Check,
                )
                MpIconButton(
                    MpIcons.Undo, stringResource(R.string.tactics_remove_last), onRemoveLast,
                    Modifier.testTag("tactics-points-remove-last"), enabled = pointCount > 0,
                )
            }
            Spacer(Modifier.weight(1f))
            MpIconButton(
                MpIcons.Retry,
                stringResource(if (repeat) R.string.tactics_repeat_on else R.string.tactics_repeat_off),
                onRepeat,
                Modifier.testTag("tactics-repeat"),
                tint = if (repeat) MpColors.VioletLight else MpColors.OnSurface,
            )
            MpIconButton(
                MpIcons.Close, stringResource(R.string.common_cancel), onCancel,
                Modifier.testTag("tactics-placing-cancel"),
            )
        }
        Text(stringResource(R.string.tactics_new_color), style = MaterialTheme.typography.labelMedium, color = MpColors.Muted)
        QuickColors(newColor, "tactics-new-color", allowNone = true, onChoose = onNewColor)
    }
}

/** The user's own tactics: each put at the playhead with a touch, or removed. */
@Composable
private fun LibraryShelf(
    library: List<SavedTactic>,
    onAdd: (SavedTactic) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier,
) {
    var deleting by remember { mutableStateOf<SavedTactic?>(null) }
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(MpDimens.SpaceM).testTag("tactics-library"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        if (library.isEmpty()) {
            Text(
                stringResource(R.string.tactics_library_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MpColors.Muted,
                modifier = Modifier.testTag("tactics-library-empty"),
            )
        }
        library.forEach { tactic ->
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MpColors.SurfaceHigh)
                    .clickable { onAdd(tactic) }.padding(start = MpDimens.SpaceM).testTag("tactics-library-${tactic.id}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(vertical = MpDimens.SpaceS)) {
                    Text(tactic.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    Text(
                        stringResource(R.string.tactics_library_count, tactic.pieces.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MpColors.Muted,
                    )
                }
                MpIconButton(MpIcons.Plus, stringResource(R.string.tactics_library_add), { onAdd(tactic) }, Modifier.testTag("tactics-library-add-${tactic.id}"))
                MpIconButton(MpIcons.Trash, stringResource(R.string.tactics_library_delete), { deleting = tactic }, Modifier.testTag("tactics-library-delete-${tactic.id}"))
            }
        }
    }
    deleting?.let { tactic ->
        MpConfirmDialog(
            title = stringResource(R.string.tactics_library_delete),
            body = tactic.name,
            confirmLabel = stringResource(R.string.tactics_library_delete),
            onConfirm = {
                onDelete(tactic.id)
                deleting = null
            },
            onDismiss = { deleting = null },
        )
    }
}
