@file:androidx.annotation.OptIn(
    androidx.media3.common.util.UnstableApi::class,
    androidx.media3.common.util.ExperimentalApi::class,
)

package com.montajpro.feature.tactics

import com.montajpro.core.tactics.GridStep
import com.montajpro.core.tracking.TrackTrust
import com.montajpro.core.tracking.TrustLevel
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.montajpro.core.time.TimeFormat
import com.montajpro.ui.MpActionButton
import com.montajpro.ui.MpBanner
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpEmptyState
import com.montajpro.ui.MpIconAction
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.R
import com.montajpro.ui.ltr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MESSAGE_MS = 4_000L

/** Tall enough for the tool groups, a row of tools and the hint under them. */
private val ToolsHeight = 204.dp

/**
 * The tactical analysis studio: the video, the drawing over it, and below or beside them either the
 * tools, the settings of the selected element, or the list of all elements.
 */
@Composable
fun TacticStudioScreen(
    onBack: () -> Unit,
    onExport: (projectId: String) -> Unit,
    viewModel: TacticStudioViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onStop() }

    val leave: () -> Unit = {
        scope.launch {
            viewModel.save()
            onBack()
        }
    }
    LaunchedEffect(Unit) { viewModel.loadLibrary() }
    BackHandler {
        when {
            state.following != null -> viewModel.cancelFollowing()
            state.coach != null -> viewModel.closeCoach()
            state.listOpen -> viewModel.openList(false)
            state.multi -> viewModel.toggleMulti()
            state.armed != null -> viewModel.disarm()
            state.selectedId != null -> viewModel.select(null)
            else -> leave()
        }
    }

    Surface(Modifier.fillMaxSize().testTag("tactics-studio"), color = MpColors.Background) {
        val project = state.project
        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            project == null || state.failed -> Unavailable(
                R.string.editor_missing_title,
                R.string.editor_missing_body,
                onBack,
            )
            project.durationUs <= 0 -> Unavailable(R.string.editor_empty_title, R.string.editor_empty_body, leave)
            // Orientation is judged without the keyboard, as in the editor.
            else -> BoxWithConstraints(Modifier.systemBarsPadding()) {
                val wide = maxWidth > maxHeight
                val sideWidth = (maxWidth * 0.42f).coerceAtMost(360.dp)
                BoxWithConstraints(Modifier.imePadding()) {
                    val panelHeight = when {
                        state.following != null || state.armed != null ||
                            (state.selected == null && !state.listOpen && state.coach == null && !state.multi) -> ToolsHeight
                        // With the keyboard up there is little left, and the box being typed in needs it.
                        maxHeight < 560.dp -> maxHeight * 0.62f
                        else -> (maxHeight * 0.46f).coerceAtMost(420.dp)
                    }
                    val topBar: @Composable () -> Unit = {
                        TopBar(
                            state = state,
                            viewModel = viewModel,
                            onBack = leave,
                            onExport = {
                                scope.launch {
                                    viewModel.preview.pause()
                                    if (viewModel.save()) onExport(project.id)
                                }
                            },
                        )
                    }
                    val stage: @Composable (Modifier) -> Unit = { modifier ->
                        Column(modifier) {
                            Messages(viewModel, state)
                            Box(Modifier.weight(1f).fillMaxWidth()) {
                                TacticStage(viewModel, state, Modifier.fillMaxSize())
                                TimeLabel(viewModel, project.durationUs, Modifier.align(Alignment.TopStart))
                            }
                            Away(viewModel, state)
                            Transport(viewModel, project.durationUs)
                        }
                    }
                    val panel: @Composable (Modifier) -> Unit = { modifier ->
                        val shape = if (wide) RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp) else RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                        Panel(viewModel, state, wide, modifier.clip(shape).background(MpColors.Surface))
                    }

                    Column {
                        topBar()
                        if (wide) {
                            Row(Modifier.weight(1f)) {
                                stage(Modifier.weight(1f).fillMaxHeight())
                                panel(Modifier.width(sideWidth).fillMaxHeight())
                            }
                        } else {
                            stage(Modifier.weight(1f).fillMaxWidth())
                            panel(Modifier.fillMaxWidth().height(panelHeight))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Panel(viewModel: TacticStudioViewModel, state: StudioUiState, wide: Boolean, modifier: Modifier) {
    Box(modifier) {
        val armed = state.armed
        val selected = state.selected
        val following = state.following
        val linking = state.linking
        val coach = state.coach
        when {
            following != null -> FollowPanel(viewModel, following, state.followDirection, state.playerMark)

            coach != null -> CoachPanel(viewModel, coach)

            linking != null -> LinkingPanel(viewModel, linking)

            armed != null -> PlacingPanel(
                tool = armed,
                pointCount = state.points.size / 2,
                repeat = state.repeat,
                newColor = state.newColor,
                onRepeat = viewModel::toggleRepeat,
                onNewColor = viewModel::setNewColor,
                onDone = viewModel::finishPoints,
                onRemoveLast = viewModel::removeLastPoint,
                onCancel = viewModel::disarm,
            )

            state.listOpen -> ElementList(viewModel, state)
            state.multi -> GroupPanel(viewModel, state)
            selected != null -> PropertiesPanel(viewModel, state, selected)
            else -> ToolPanel(
                renderer = viewModel.renderer,
                recent = state.recent,
                tall = wide,
                onTool = viewModel::arm,
                onFollow = { viewModel.startFollowing(null) },
                onFollowTeam = { viewModel.startFollowing(null, wholeTeam = true) },
                onAuto = { viewModel.startAuto() },
                onCoach = viewModel::openCoach,
                onTemplate = viewModel::addTemplate,
                library = state.library,
                onLibrary = viewModel::addFromLibrary,
                onLibraryDelete = viewModel::deleteFromLibrary,
            )
        }
    }
}

@Composable
private fun TopBar(
    state: StudioUiState,
    viewModel: TacticStudioViewModel,
    onBack: () -> Unit,
    onExport: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(end = MpDimens.SpaceS), verticalAlignment = Alignment.CenterVertically) {
        MpIconButton(MpIcons.Back, stringResource(R.string.common_back), onBack, Modifier.testTag("tactics-back"))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.tactics_title),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(if (state.unsaved) R.string.editor_unsaved else R.string.editor_saved),
                style = MaterialTheme.typography.labelSmall,
                color = MpColors.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        MpIconButton(
            MpIcons.Layers,
            stringResource(R.string.tactics_elements, state.elements.size),
            { viewModel.openList(!state.listOpen) },
            Modifier.testTag("tactics-list"),
            tint = if (state.listOpen) MpColors.VioletLight else MpColors.OnSurface,
        )
        Box {
            var open by remember { mutableStateOf(false) }
            MpIconButton(
                MpIcons.Guides,
                stringResource(R.string.tactics_guides),
                { open = true },
                Modifier.testTag("tactics-guides-toggle"),
                tint = if (state.guides || state.grid != GridStep.OFF) MpColors.VioletLight else MpColors.OnSurface,
            )
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.tactics_guides)) },
                    onClick = {
                        viewModel.toggleGuides()
                        open = false
                    },
                    trailingIcon = if (state.guides) {
                        { Icon(MpIcons.Check, contentDescription = null) }
                    } else null,
                    modifier = Modifier.testTag("tactics-guides"),
                )
                GridStep.entries.forEach { step ->
                    DropdownMenuItem(
                        text = { Text(stringResource(gridName(step))) },
                        onClick = {
                            viewModel.setGrid(step)
                            open = false
                        },
                        leadingIcon = { Icon(MpIcons.Grid, contentDescription = null) },
                        trailingIcon = if (state.grid == step) {
                            { Icon(MpIcons.Check, contentDescription = null) }
                        } else null,
                        modifier = Modifier.testTag("tactics-grid-${step.name}"),
                    )
                }
                HorizontalDivider()
                val replayWords = stringResource(R.string.tactics_replay_words)
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.tactics_slow_replay)) },
                    onClick = {
                        viewModel.slowReplay(replayWords)
                        open = false
                    },
                    leadingIcon = { Icon(MpIcons.Restore, contentDescription = null) },
                    modifier = Modifier.testTag("tactics-slow-replay"),
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.tactics_png_picture)) },
                    onClick = {
                        viewModel.exportPng(withPicture = true)
                        open = false
                    },
                    leadingIcon = { Icon(MpIcons.Image, contentDescription = null) },
                    modifier = Modifier.testTag("tactics-png-picture"),
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.tactics_png_drawings)) },
                    onClick = {
                        viewModel.exportPng(withPicture = false)
                        open = false
                    },
                    leadingIcon = { Icon(MpIcons.Image, contentDescription = null) },
                    modifier = Modifier.testTag("tactics-png-drawings"),
                )
            }
        }
        MpIconButton(
            MpIcons.Undo,
            stringResource(R.string.editor_undo),
            viewModel::undo,
            Modifier.testTag("tactics-undo"),
            enabled = state.canUndo,
        )
        MpIconButton(
            MpIcons.Redo,
            stringResource(R.string.editor_redo),
            viewModel::redo,
            Modifier.testTag("tactics-redo"),
            enabled = state.canRedo,
        )
        MpPrimaryButton(
            text = stringResource(R.string.editor_export),
            onClick = onExport,
            icon = MpIcons.Export,
            modifier = Modifier.testTag("tactics-export"),
            enabled = state.following !is Following.Working,
        )
    }
}

@Composable
private fun Messages(viewModel: TacticStudioViewModel, state: StudioUiState) {
    val previewError by viewModel.preview.error.collectAsStateWithLifecycle()
    state.message?.let { message ->
        LaunchedEffect(message) {
            if (message != StudioMessage.SAVE_FAILED) {
                delay(MESSAGE_MS)
                viewModel.dismissMessage()
            }
        }
        MpBanner(
            message = stringResource(
                when (message) {
                    StudioMessage.LOCKED -> R.string.edit_locked
                    StudioMessage.SAVE_FAILED -> R.string.editor_save_failed
                    StudioMessage.NOT_TOGETHER -> R.string.tactics_link_not_together
                    StudioMessage.LIBRARY_SAVED -> R.string.tactics_library_saved
                    StudioMessage.LIBRARY_FAILED -> R.string.tactics_library_failed
                    StudioMessage.PNG_SAVED -> R.string.tactics_png_saved
                    StudioMessage.PNG_FAILED -> R.string.tactics_png_failed
                },
            ),
            onDismiss = viewModel::dismissMessage,
            isError = message != StudioMessage.LIBRARY_SAVED && message != StudioMessage.PNG_SAVED,
            modifier = Modifier.padding(horizontal = MpDimens.SpaceS),
        )
    }
    state.followNote?.let { note ->
        val poor = note is FollowNote.Done && note.trust?.let { TrackTrust.level(it) == TrustLevel.POOR } == true
        MpBanner(
            message = followNoteText(note),
            onDismiss = viewModel::dismissFollowNote,
            isError = note is FollowNote.Problem || poor,
            modifier = Modifier.padding(horizontal = MpDimens.SpaceS).testTag("tactics-follow-note"),
        )
        if (note is FollowNote.Done && note.doubts.isNotEmpty()) {
            MpActionButton(
                MpIcons.Search,
                stringResource(R.string.tactics_follow_review),
                viewModel::reviewDoubt,
                Modifier.padding(horizontal = MpDimens.SpaceS).testTag("tactics-follow-review"),
            )
        }
    }
    previewError?.let { error ->
        var hidden by remember(error) { mutableStateOf(false) }
        if (!hidden) {
            MpBanner(
                message = stringResource(R.string.editor_preview_error),
                onDismiss = { hidden = true },
                isError = true,
                modifier = Modifier.padding(horizontal = MpDimens.SpaceS),
            )
        }
    }
}

/** Says why the selected element cannot be seen, and takes the playhead to it. */
@Composable
private fun Away(viewModel: TacticStudioViewModel, state: StudioUiState) {
    val position by viewModel.preview.positionUs.collectAsStateWithLifecycle()
    val playing by viewModel.preview.isPlaying.collectAsStateWithLifecycle()
    val clip = state.selected?.clip ?: return
    if (playing || viewModel.localUs(clip, position) != null) return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = MpDimens.SpaceM),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            stringResource(R.string.tactics_not_now),
            style = MaterialTheme.typography.bodySmall,
            color = MpColors.Muted,
            modifier = Modifier.weight(1f),
        )
        MpIconButton(
            MpIcons.Locate, stringResource(R.string.tactics_go_to_it), { viewModel.seekTo(clip.startUs) },
            Modifier.testTag("tactics-go-to"), tint = MpColors.VioletLight,
        )
    }
}

@Composable
private fun TimeLabel(viewModel: TacticStudioViewModel, durationUs: Long, modifier: Modifier) {
    val position by viewModel.preview.positionUs.collectAsStateWithLifecycle()
    Text(
        text = ltr("${TimeFormat.precise(position)} / ${TimeFormat.precise(durationUs)}"),
        style = MaterialTheme.typography.labelSmall,
        color = Color.White,
        modifier = modifier
            .padding(MpDimens.SpaceXs)
            .background(Color(0x99000000), RoundedCornerShape(6.dp))
            .padding(horizontal = MpDimens.SpaceS, vertical = 2.dp)
            .testTag("tactics-time"),
    )
}

/** Playback controls keep their left-to-right order in Arabic, like every media player. */
@Composable
private fun Transport(viewModel: TacticStudioViewModel, durationUs: Long) {
    val playing by viewModel.preview.isPlaying.collectAsStateWithLifecycle()
    val position by viewModel.preview.positionUs.collectAsStateWithLifecycle()
    val seek = stringResource(R.string.tactics_seek)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(Modifier.fillMaxWidth().padding(end = MpDimens.SpaceM), verticalAlignment = Alignment.CenterVertically) {
            MpIconButton(
                MpIcons.PrevFrame,
                stringResource(R.string.editor_previous_frame),
                { viewModel.stepFrame(false) },
                Modifier.testTag("tactics-prev-frame"),
            )
            MpIconButton(
                if (playing) MpIcons.Pause else MpIcons.Play,
                stringResource(if (playing) R.string.common_pause else R.string.common_play),
                viewModel::togglePlay,
                Modifier.testTag("tactics-play"),
                tint = MpColors.VioletLight,
            )
            MpIconButton(
                MpIcons.NextFrame,
                stringResource(R.string.editor_next_frame),
                { viewModel.stepFrame(true) },
                Modifier.testTag("tactics-next-frame"),
            )
            Slider(
                value = (position.toFloat() / durationUs).coerceIn(0f, 1f),
                onValueChange = { viewModel.seekTo((it.toDouble() * durationUs).toLong()) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("tactics-seek")
                    .semantics { contentDescription = seek },
            )
        }
    }
}

@Composable
private fun Unavailable(title: Int, body: Int, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        MpEmptyState(icon = MpIcons.Warning, title = stringResource(title), body = stringResource(body)) {
            MpIconAction(MpIcons.Back, stringResource(R.string.common_back), onBack)
        }
    }
}

private fun gridName(step: GridStep) = when (step) {
    GridStep.OFF -> R.string.tactics_grid_off
    GridStep.FINE -> R.string.tactics_grid_fine
    GridStep.MEDIUM -> R.string.tactics_grid_medium
    GridStep.COARSE -> R.string.tactics_grid_coarse
}
