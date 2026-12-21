@file:androidx.annotation.OptIn(
    androidx.media3.common.util.UnstableApi::class,
    androidx.media3.common.util.ExperimentalApi::class,
)
@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.montajpro.feature.editor

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.montajpro.core.engine.RejectReason
import com.montajpro.core.export.ExportMath
import com.montajpro.core.export.Resolution
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.Clip
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.Project
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.model.TrackType
import com.montajpro.core.time.TimeFormat
import com.montajpro.feature.audio.AudioPanel
import com.montajpro.feature.audio.SpeedPanel
import com.montajpro.feature.effects.LookPanel
import com.montajpro.feature.football.FootballStudio
import com.montajpro.feature.football.GraphicEdits
import com.montajpro.feature.football.GraphicPanel
import com.montajpro.feature.football.StudioContext
import com.montajpro.feature.football.StudioPage
import com.montajpro.feature.importer.MediaPickerScreen
import com.montajpro.feature.importer.PickerRequest
import com.montajpro.feature.text.TextPanel
import com.montajpro.feature.timeline.TimelineState
import com.montajpro.feature.timeline.TimelineView
import com.montajpro.feature.timeline.rememberTimelineState
import com.montajpro.ui.MpBanner
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpEmptyState
import com.montajpro.ui.MpIconAction
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.MpTextDialog
import com.montajpro.ui.R
import com.montajpro.ui.ltr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MESSAGE_MS = 4_000L
private const val TIMELINE_THUMB_PX = 160
private const val EFFECT_THUMB_PX = 200

@Composable
fun EditorScreen(
    onBack: () -> Unit,
    onExport: (projectId: String) -> Unit,
    /** Opens the tactics studio at [atUs], on one of its elements when an id is given. */
    onTactics: (projectId: String, atUs: Long, elementId: String?) -> Unit,
    viewModel: EditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    val previewView = remember { PreviewViewHolder() }
    val timeline = rememberTimelineState()

    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onStop() }

    val leave: () -> Unit = {
        scope.launch {
            viewModel.save()
            onBack()
        }
    }
    BackHandler {
        when {
            state.panel != EditorPanel.NONE -> viewModel.closePanel()
            fullscreen -> fullscreen = false
            else -> leave()
        }
    }

    val subtitleImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importSubtitles)
    }
    val subtitleExport = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/x-subrip"),
    ) { uri -> uri?.let(viewModel::exportSubtitles) }

    Surface(Modifier.fillMaxSize(), color = MpColors.Background) {
        val project = state.project
        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            project == null -> LoadFailure(state.loadError, viewModel::restoreBackup, onBack)
            // Orientation is judged without the keyboard: otherwise opening it on a short screen
            // would switch layouts and recreate the very text field that asked for it.
            else -> BoxWithConstraints(Modifier.systemBarsPadding()) {
                // Tablets get the side-by-side layout in both orientations.
                val wide = maxWidth > maxHeight || maxWidth >= 720.dp
                BoxWithConstraints(Modifier.imePadding()) {
                    val short = maxHeight < 640.dp
                    val writing = state.panel == EditorPanel.TEXT
                    val controlsHeight = when {
                        writing -> maxHeight * 0.55f
                        // With the keyboard up there is little left, and the box being typed in needs it.
                        state.panel == EditorPanel.GRAPHIC ->
                            if (maxHeight < 560.dp) maxHeight * 0.66f else (maxHeight * 0.46f).coerceAtMost(440.dp)
                        // The previews need two rows; the picture above keeps the larger share.
                        state.panel == EditorPanel.LOOK -> (maxHeight * 0.46f).coerceAtMost(400.dp)
                        // Any other panel gets about half the screen, so its list is not cut to one row.
                        // Every panel scrolls inside this height, so a small screen or large font still reaches the end.
                        state.panel != EditorPanel.NONE ->
                            (maxHeight * 0.5f).coerceIn(if (short) 228.dp else 280.dp, 460.dp)
                        short -> 228.dp
                        else -> 280.dp
                    }

                    val topBar: @Composable () -> Unit = {
                        TopBar(
                            project = project,
                            state = state,
                            viewModel = viewModel,
                            compact = writing,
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
                            Messages(state, viewModel)
                            state.busyPercent?.let { percent ->
                                androidx.compose.material3.LinearProgressIndicator(
                                    progress = { percent / 100f },
                                    modifier = Modifier.fillMaxWidth().testTag("editor-busy"),
                                )
                            }
                            PreviewArea(
                                project = project,
                                caption = captionOnStage(project, state),
                                previewShortSide = state.previewShortSide,
                                viewModel = viewModel,
                                fullscreen = fullscreen,
                                onToggleFullscreen = { fullscreen = !fullscreen },
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                previewView = previewView,
                            )
                            if (!writing) Transport(viewModel, timeline)
                        }
                    }
                    val controls: @Composable (Modifier) -> Unit = { modifier ->
                        Controls(
                            project = project,
                            state = state,
                            viewModel = viewModel,
                            timeline = timeline,
                            onTactics = { elementId ->
                                scope.launch {
                                    val atUs = viewModel.preview.positionUs.value
                                    if (viewModel.lend()) onTactics(project.id, atUs, elementId)
                                }
                            },
                            onImportSubtitles = { subtitleImport.launch(arrayOf("*/*")) },
                            onExportSubtitles = { subtitleExport.launch("${project.name}.srt") },
                            modifier = modifier,
                            previewView = previewView,
                        )
                    }

                    when {
                        fullscreen -> stage(Modifier.fillMaxSize())
                        wide -> Column {
                            topBar()
                            Row(Modifier.weight(1f)) {
                                stage(Modifier.weight(1f).fillMaxHeight())
                                controls(Modifier.weight(1.2f).fillMaxHeight())
                            }
                        }

                        else -> Column {
                            topBar()
                            stage(Modifier.weight(1f))
                            controls(Modifier.fillMaxWidth().height(controlsHeight))
                        }
                    }
                }
            }
        }
    }

    val studioPage = state.studio
    val studioProject = state.project
    if (studioPage != null && studioProject != null) {
        val (ratioWidth, ratioHeight) = ExportMath.ratioOf(studioProject)
        val playhead by viewModel.preview.positionUs.collectAsStateWithLifecycle()
        FootballStudio(
            page = studioPage,
            context = StudioContext(
                match = studioProject.match,
                aspect = ratioWidth.toFloat() / ratioHeight,
                hasVideo = studioProject.durationUs > 0,
                remainingUs = (studioProject.durationUs - playhead).coerceAtLeast(0),
            ),
            actions = viewModel,
            loadFrame = viewModel::frameUnderPlayhead,
        )
    }

    if (state.goToOpen) GoToDialog(viewModel::goTo, viewModel::closeGoTo)
    state.finalPreview?.let { path -> FinalPreviewDialog(path, viewModel::closeFinalPreview) }
    state.rangeSource?.let { source ->
        RangeDialog(
            source = source,
            loadThumbnail = { atUs -> viewModel.thumbnails.load(source.uri, false, atUs, TIMELINE_THUMB_PX * 2) },
            onInsert = viewModel::insertRange,
            onDismiss = viewModel::closeRange,
        )
    }
    if (state.cameraOpen) {
        val aiState by viewModel.ai.state.collectAsStateWithLifecycle()
        TeleprompterCamera(aiState.script, viewModel::addFilmed, viewModel::closeCamera)
    }
    ScreenRecording(state.screenRequest, viewModel::screenRequestHandled, viewModel::addFilmed)

    state.pickTarget?.let { target ->
        val request = when (target) {
            PickTarget.Main -> PickerRequest(setOf(MediaKind.VIDEO, MediaKind.IMAGE))
            PickTarget.Overlay -> PickerRequest(setOf(MediaKind.VIDEO, MediaKind.IMAGE), multiple = false)
            PickTarget.Range -> PickerRequest(setOf(MediaKind.VIDEO), multiple = false)
            is PickTarget.Fit -> PickerRequest(setOf(MediaKind.VIDEO, MediaKind.IMAGE), multiple = false)
            PickTarget.Multicam -> PickerRequest(setOf(MediaKind.VIDEO))
            is PickTarget.MicSync -> PickerRequest(setOf(MediaKind.AUDIO, MediaKind.VIDEO), multiple = false)
            is PickTarget.Audio -> PickerRequest(setOf(MediaKind.AUDIO))
            is PickTarget.Replace -> PickerRequest(
                if (target.audioOnly) setOf(MediaKind.AUDIO) else setOf(MediaKind.VIDEO, MediaKind.IMAGE),
                multiple = false,
            )
        }
        MediaPickerScreen(
            request = request,
            title = stringResource(R.string.picker_title),
            onConfirm = { media ->
                viewModel.closePicker()
                viewModel.addPicked(target, media)
            },
            onClose = viewModel::closePicker,
        )
    }
}

@Composable
private fun LoadFailure(error: LoadError?, onRestore: () -> Unit, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        MpEmptyState(
            icon = MpIcons.Warning,
            title = stringResource(
                if (error == LoadError.CORRUPT) R.string.editor_corrupt_title else R.string.editor_missing_title,
            ),
            body = stringResource(
                if (error == LoadError.CORRUPT) R.string.editor_corrupt_body else R.string.editor_missing_body,
            ),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (error == LoadError.CORRUPT) {
                    MpPrimaryButton(stringResource(R.string.editor_restore_backup), onRestore, icon = MpIcons.Restore)
                }
                MpIconAction(MpIcons.Back, stringResource(R.string.common_back), onBack)
            }
        }
    }
}

@Composable
private fun TopBar(
    project: Project,
    state: EditorUiState,
    viewModel: EditorViewModel,
    compact: Boolean,
    onBack: () -> Unit,
    onExport: () -> Unit,
) {
    var resolutionOpen by remember { mutableStateOf(false) }
    Column {
        Row(Modifier.fillMaxWidth().padding(end = MpDimens.SpaceS), verticalAlignment = Alignment.CenterVertically) {
            MpIconButton(MpIcons.Back, stringResource(R.string.common_back), onBack, Modifier.testTag("editor-back"))
            Column(Modifier.weight(1f)) {
                Text(
                    project.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(if (state.unsaved) R.string.editor_unsaved else R.string.editor_saved),
                    style = MaterialTheme.typography.labelSmall,
                    color = MpColors.Muted,
                )
            }
            Box {
                TextButton(onClick = { resolutionOpen = true }, modifier = Modifier.testTag("editor-resolution")) {
                    Text(ltr(state.exportResolution.label))
                }
                DropdownMenu(expanded = resolutionOpen, onDismissRequest = { resolutionOpen = false }) {
                    Resolution.entries.forEach { resolution ->
                        DropdownMenuItem(
                            text = { Text(ltr(resolution.label)) },
                            onClick = {
                                resolutionOpen = false
                                viewModel.setExportResolution(resolution)
                            },
                        )
                    }
                }
            }
            MpPrimaryButton(
                text = stringResource(R.string.editor_export),
                onClick = onExport,
                enabled = project.durationUs > 0,
                icon = MpIcons.Export,
                modifier = Modifier.testTag("editor-export"),
            )
        }
        if (!compact) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                MpIconButton(
                    MpIcons.Undo,
                    stringResource(R.string.editor_undo),
                    viewModel::undo,
                    Modifier.testTag("editor-undo"),
                    enabled = state.canUndo,
                )
                MpIconButton(
                    MpIcons.Redo,
                    stringResource(R.string.editor_redo),
                    viewModel::redo,
                    Modifier.testTag("editor-redo"),
                    enabled = state.canRedo,
                )
                Spacer(Modifier.weight(1f))
                MpIconButton(
                    MpIcons.Magnet,
                    stringResource(if (state.snapping) R.string.editor_snap_on else R.string.editor_snap_off),
                    viewModel::toggleSnapping,
                    tint = if (state.snapping) MpColors.VioletLight else MpColors.Muted,
                )
                MpIconButton(
                    MpIcons.Ripple,
                    stringResource(if (state.rippleEdit) R.string.editor_ripple_on else R.string.editor_ripple_off),
                    viewModel::toggleRipple,
                    tint = if (state.rippleEdit) MpColors.VioletLight else MpColors.Muted,
                )
                MpIconButton(
                    MpIcons.Settings,
                    stringResource(R.string.editor_project_settings),
                    { viewModel.openPanel(EditorPanel.PROJECT) },
                    Modifier.testTag("editor-project-settings"),
                )
            }
        }
    }
}

@Composable
private fun Messages(state: EditorUiState, viewModel: EditorViewModel) {
    val previewError by viewModel.preview.error.collectAsStateWithLifecycle()
    var missingDismissed by rememberSaveable(state.missingMedia.joinToString()) { mutableStateOf(false) }

    state.message?.let { message ->
        LaunchedEffect(message) {
            if (message != EditorMessage.SaveFailed) {
                delay(MESSAGE_MS)
                viewModel.dismissMessage()
            }
        }
        val success = message is EditorMessage.SubtitlesImported ||
            message == EditorMessage.SubtitlesExported ||
            message is EditorMessage.AppliedToAll ||
            message is EditorMessage.GraphicsAdded
        MpBanner(
            message = messageText(message),
            onDismiss = viewModel::dismissMessage,
            isError = !success,
            modifier = Modifier.padding(horizontal = MpDimens.SpaceS),
        )
    }
    if (state.missingMedia.isNotEmpty() && !missingDismissed) {
        MpBanner(
            message = stringResource(R.string.editor_missing_media, state.missingMedia.joinToString("، ")),
            onDismiss = { missingDismissed = true },
            isError = true,
            modifier = Modifier.padding(horizontal = MpDimens.SpaceS),
        )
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

@Composable
private fun messageText(message: EditorMessage): String = when (message) {
    is EditorMessage.Rejected -> stringResource(
        when (message.reason) {
            RejectReason.TRACK_LOCKED -> R.string.edit_locked
            RejectReason.TOO_SHORT -> R.string.edit_too_short
            RejectReason.NOT_FOUND -> R.string.edit_not_found
            RejectReason.WRONG_KIND -> R.string.edit_wrong_kind
            RejectReason.NO_CHANGE -> R.string.edit_no_change
            RejectReason.SCRIPTURE -> R.string.edit_scripture
        },
    )

    is EditorMessage.SubtitlesImported -> stringResource(R.string.srt_imported, message.count)
    EditorMessage.SubtitlesExported -> stringResource(R.string.srt_exported)
    EditorMessage.SubtitlesFailed -> stringResource(R.string.srt_failed)
    EditorMessage.NoCaptions -> stringResource(R.string.srt_none)
    is EditorMessage.Unsupported -> stringResource(R.string.error_file_type, message.names)
    EditorMessage.SaveFailed -> stringResource(R.string.editor_save_failed)
    EditorMessage.NothingToSplit -> stringResource(R.string.edit_nothing_to_split)
    EditorMessage.NoClipForLook -> stringResource(R.string.look_no_clip)
    is EditorMessage.AppliedToAll ->
        stringResource(if (message.captions) R.string.text_applied_all else R.string.look_applied_all)

    is EditorMessage.GraphicsAdded ->
        if (message.count == 1) stringResource(R.string.fb_added) else stringResource(R.string.fb_added_many, message.count)

    EditorMessage.GraphicsNeedVideo -> stringResource(R.string.fb_needs_video)
    is EditorMessage.Note -> stringResource(message.res, *message.args.toTypedArray())
}

@Composable
private fun PreviewArea(
    project: Project,
    caption: CaptionOnStage?,
    previewShortSide: Int,
    viewModel: EditorViewModel,
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier,
    previewView: PreviewViewHolder = PreviewViewHolder(),
) {
    val player by viewModel.preview.player.collectAsStateWithLifecycle()
    Box(modifier.background(Color.Black).testTag("preview"), contentAlignment = Alignment.Center) {
        if (project.durationUs <= 0) {
            MpEmptyState(
                icon = MpIcons.Video,
                title = stringResource(R.string.editor_empty_title),
                body = stringResource(R.string.editor_empty_body),
            ) {
                MpPrimaryButton(
                    text = stringResource(R.string.tool_add),
                    onClick = { viewModel.openPicker(PickTarget.Main) },
                    icon = MpIcons.Plus,
                )
            }
        } else {
            val (ratioWidth, ratioHeight) = ExportMath.ratioOf(project)
            PreviewSurface(
                player = player,
                size = ExportMath.frameSize(project, previewShortSide),
                modifier = Modifier.aspectRatio(ratioWidth.toFloat() / ratioHeight),
                onView = { previewView.view = it },
            )
            val gestures = viewModel.timelineTools.state.collectAsStateWithLifecycle().value.gestures
            Box(
                Modifier
                    .fillMaxSize()
                    .testTag("preview-touch")
                    .then(
                        if (gestures) {
                            // Two quick taps take back the last change; one tap still plays.
                            Modifier.combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClickLabel = stringResource(R.string.common_play),
                                onDoubleClick = viewModel::undo,
                                onClick = viewModel::togglePlay,
                            )
                        } else {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClickLabel = stringResource(R.string.common_play),
                                onClick = viewModel::togglePlay,
                            )
                        },
                    ),
            )
            if (viewModel.state.collectAsStateWithLifecycle().value.safeZones) {
                SafeZonesOverlay(Modifier.aspectRatio(ratioWidth.toFloat() / ratioHeight))
            }
            if (caption != null) {
                StageCaption(
                    project,
                    caption,
                    previewShortSide,
                    viewModel,
                    Modifier.aspectRatio(ratioWidth.toFloat() / ratioHeight),
                )
            }
            TimeLabel(project.durationUs, viewModel, Modifier.align(Alignment.BottomStart))
            MpIconButton(
                icon = if (fullscreen) MpIcons.ExitFullscreen else MpIcons.Fullscreen,
                description = stringResource(R.string.editor_fullscreen),
                onClick = onToggleFullscreen,
                tint = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd),
            )
        }
    }
}

/** The caption that can be dragged on the picture: the one in the panel, or the one selected. */
private fun captionOnStage(project: Project, state: EditorUiState): CaptionOnStage? {
    state.textDraft?.let { draft ->
        if (state.panel == EditorPanel.TEXT) return CaptionOnStage(draft.clipId, draft.text, draft.style)
    }
    if (state.panel != EditorPanel.NONE) return null
    val (track, clip) = state.selectedClipId?.let(project::findClip) ?: return null
    val text = clip.text ?: return null
    return if (track.locked) null else CaptionOnStage(clip.id, text, clip.textStyle ?: TextStyleSpec())
}

/** Shown only while the caption is on screen and still, so the outline is never in the way. */
@Composable
private fun StageCaption(
    project: Project,
    caption: CaptionOnStage,
    previewShortSide: Int,
    viewModel: EditorViewModel,
    modifier: Modifier,
) {
    val position by viewModel.preview.positionUs.collectAsStateWithLifecycle()
    val playing by viewModel.preview.isPlaying.collectAsStateWithLifecycle()
    val clip = caption.clipId?.let { project.findClip(it)?.second }
    if (playing || (clip != null && (position < clip.startUs || position >= clip.endUs))) return
    CaptionOverlay(
        caption = caption,
        frame = ExportMath.frameSize(project, previewShortSide),
        renderer = viewModel.textRenderer,
        onTransform = { base, dx, dy, zoom, turn ->
            viewModel.transformCaption(caption.clipId, base, dx, dy, zoom, turn)
        },
        onTransformEnd = viewModel::onGestureEnd,
        onTap = viewModel::togglePlay,
        modifier = modifier,
    )
}

@Composable
private fun TimeLabel(durationUs: Long, viewModel: EditorViewModel, modifier: Modifier) {
    val position by viewModel.preview.positionUs.collectAsStateWithLifecycle()
    Text(
        text = ltr("${TimeFormat.precise(position)} / ${TimeFormat.precise(durationUs)}"),
        style = MaterialTheme.typography.labelMedium,
        color = Color.White,
        modifier = modifier
            .padding(MpDimens.SpaceS)
            .background(Color(0x99000000), RoundedCornerShape(6.dp))
            .padding(horizontal = MpDimens.SpaceS, vertical = MpDimens.SpaceXs)
            .testTag("editor-time"),
    )
}

/** Playback controls keep their left-to-right order in Arabic, like every media player. */
@Composable
private fun Transport(viewModel: EditorViewModel, timeline: TimelineState) {
    val playing by viewModel.preview.isPlaying.collectAsStateWithLifecycle()
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            MpIconButton(MpIcons.ToStart, stringResource(R.string.editor_to_start), viewModel::goToStart)
            MpIconButton(
                MpIcons.PrevFrame,
                stringResource(R.string.editor_previous_frame),
                { viewModel.stepFrame(false) },
                Modifier.testTag("editor-prev-frame"),
            )
            MpIconButton(
                if (playing) MpIcons.Pause else MpIcons.Play,
                stringResource(if (playing) R.string.common_pause else R.string.common_play),
                viewModel::togglePlay,
                Modifier.testTag("editor-play"),
                tint = MpColors.VioletLight,
            )
            MpIconButton(
                MpIcons.NextFrame,
                stringResource(R.string.editor_next_frame),
                { viewModel.stepFrame(true) },
                Modifier.testTag("editor-next-frame"),
            )
            MpIconButton(MpIcons.ToEnd, stringResource(R.string.editor_to_end), viewModel::goToEnd)
            MpIconButton(
                MpIcons.ZoomOut,
                stringResource(R.string.editor_zoom_out),
                { timeline.zoomBy(0.66f) },
                Modifier.testTag("editor-zoom-out"),
            )
            MpIconButton(
                MpIcons.ZoomIn,
                stringResource(R.string.editor_zoom_in),
                { timeline.zoomBy(1.5f) },
                Modifier.testTag("editor-zoom-in"),
            )
        }
    }
}

/** The one-time hint shown the first time each tool opens. */
/** How long a panel's tip stays before it goes by itself. */
private const val TIP_SHOWN_MS = 7_000L

private fun tipFor(panel: EditorPanel): Int? = when (panel) {
    EditorPanel.NONE, EditorPanel.PROJECT -> null
    EditorPanel.TEXT -> R.string.tip_text
    EditorPanel.VOLUME -> R.string.tip_volume
    EditorPanel.SPEED -> R.string.tip_speed
    EditorPanel.LOOK -> R.string.tip_look
    EditorPanel.GRAPHIC -> R.string.tip_graphic
    EditorPanel.CAPTIONS -> R.string.tip_captions
    EditorPanel.RECORD -> R.string.tip_record
    EditorPanel.BEAT -> R.string.tip_beat
    EditorPanel.MATTE -> R.string.tip_matte
    EditorPanel.PIN -> R.string.tip_pin
    EditorPanel.HISTORY -> R.string.tip_history
    EditorPanel.LABEL -> R.string.tip_label
    EditorPanel.PASTE -> R.string.tip_paste
    EditorPanel.OVERLAY -> R.string.tip_overlay
    EditorPanel.BRAND -> R.string.tip_brand
    EditorPanel.COVER -> R.string.tip_cover
    EditorPanel.AI -> R.string.tip_ai
    EditorPanel.CAMERA -> R.string.tip_camera
    EditorPanel.NOTES -> R.string.tip_notes
    EditorPanel.SOUNDS -> R.string.tip_sounds
    EditorPanel.CHECKS -> R.string.tip_checks
    EditorPanel.LIBRARY -> R.string.tip_library
    EditorPanel.CROWD -> R.string.tip_crowd
    EditorPanel.TIMELINE_TOOLS -> R.string.tip_timeline_tools
    EditorPanel.CLIP_CUT -> R.string.tip_clip_cut
    EditorPanel.MIXER -> R.string.tip_mixer
    EditorPanel.LEVELS -> R.string.tip_levels
    EditorPanel.GRAPH -> R.string.tip_graph
    EditorPanel.SCOPES -> R.string.tip_scopes
    EditorPanel.MULTICAM -> R.string.tip_multicam
    EditorPanel.VERSIONS -> R.string.tip_versions
}

/** The preview's surface, kept for the scopes that copy what it shows. It is not kept past the screen. */
internal class PreviewViewHolder {
    var view: android.view.SurfaceView? = null
}

@Composable
private fun Controls(
    project: Project,
    state: EditorUiState,
    viewModel: EditorViewModel,
    timeline: TimelineState,
    onTactics: (elementId: String?) -> Unit,
    onImportSubtitles: () -> Unit,
    onExportSubtitles: () -> Unit,
    modifier: Modifier,
    previewView: PreviewViewHolder = PreviewViewHolder(),
) {
    val selection = state.selectedClipId?.let(project::findClip)
    Column(modifier.background(MpColors.Background)) {
        val tip = tipFor(state.panel)
        val seen = state.seenTips
        if (tip != null && seen != null && state.panel.name !in seen) {
            // A tip is read once: it goes by itself after a few seconds, leaving the room to the panel.
            val panelName = state.panel.name
            LaunchedEffect(panelName) {
                kotlinx.coroutines.delay(TIP_SHOWN_MS)
                viewModel.markTipSeen(panelName)
            }
            MpBanner(
                message = stringResource(tip),
                onDismiss = { viewModel.markTipSeen(state.panel.name) },
                modifier = Modifier.padding(horizontal = MpDimens.SpaceM).testTag("editor-tip"),
            )
        }
        when {
            state.panel == EditorPanel.TEXT && state.textDraft != null -> {
                val draft = state.textDraft
                TextPanel(
                    clipId = draft.clipId,
                    text = draft.text,
                    style = draft.style,
                    motion = draft.motion,
                    scripture = draft.scripture,
                    tab = state.textTab,
                    captionCount = project.tracks.filter { it.type == TrackType.TEXT }.sumOf { it.clips.size },
                    onTab = viewModel::setTextTab,
                    onTextChange = viewModel::setDraftText,
                    onStyleChange = viewModel::setDraftStyle,
                    onMotionChange = viewModel::setDraftMotion,
                    onApplyToAll = viewModel::applyCaptionStyleToAll,
                    onApplyFontColorToAll = viewModel::applyFontAndColorToAll,
                    onAdd = viewModel::addDraftText,
                    onGestureEnd = viewModel::onGestureEnd,
                    onClose = viewModel::closePanel,
                    onImportSubtitles = onImportSubtitles,
                    onExportSubtitles = onExportSubtitles,
                )
            }

            state.panel == EditorPanel.VOLUME && selection != null -> AudioPanel(
                clip = selection.second,
                onVolume = viewModel::setVolume,
                onFades = viewModel::setFades,
                onGestureEnd = viewModel::onGestureEnd,
                onClose = viewModel::closePanel,
                tools = com.montajpro.feature.audio.SoundTools(
                    onFx = viewModel::setAudioFx,
                    onRemoveSilence = viewModel::removeSilence,
                    onLevel = viewModel::levelSound,
                    onDuck = viewModel::duckMusic,
                    onFit = if (selection.first.type == com.montajpro.core.model.TrackType.MUSIC) viewModel::fitMusic else null,
                    onExtract = viewModel::extractAudio,
                    onSmoothCuts = viewModel::smoothSoundCuts,
                    onFavorite = selection.second.media?.uri?.let { { viewModel.toggleMusicFavorite() } },
                    favorite = selection.second.media?.uri
                        ?.let { com.montajpro.core.domain.AppSettings.musicKey(it) in state.favorites } == true,
                ),
            )

            state.panel == EditorPanel.SPEED && selection != null -> SpeedPanel(
                clip = selection.second,
                onSpeed = viewModel::setSpeed,
                onCurve = viewModel::setSpeedCurve,
                onGestureEnd = viewModel::onGestureEnd,
                onClose = viewModel::closePanel,
                onLength = viewModel.timelineTools::setLength,
            )

            state.panel == EditorPanel.TIMELINE_TOOLS -> {
                val tools by viewModel.timelineTools.state.collectAsStateWithLifecycle()
                val position by viewModel.preview.positionUs.collectAsStateWithLifecycle()
                TimelineToolsPanel(
                    project, tools, viewModel.timelineTools, position, viewModel::seekTo, viewModel::closePanel,
                    onFinalPreview = viewModel::previewRangeFinal,
                )
            }

            state.panel == EditorPanel.SCOPES -> {
                val position by viewModel.preview.positionUs.collectAsStateWithLifecycle()
                ScopesPanel(preview = { previewView.view }, playheadUs = position, onClose = viewModel::closePanel)
            }

            state.panel == EditorPanel.MULTICAM -> {
                val position by viewModel.preview.positionUs.collectAsStateWithLifecycle()
                val sync by viewModel.sync.collectAsStateWithLifecycle()
                MulticamPanel(
                    project = project,
                    playheadUs = position,
                    sync = sync,
                    onPick = { viewModel.openPicker(PickTarget.Multicam) },
                    onSwitch = viewModel::switchCamera,
                    onClose = viewModel::closePanel,
                )
            }

            state.panel == EditorPanel.VERSIONS -> {
                val versions by viewModel.versions.collectAsStateWithLifecycle()
                val compare by viewModel.compare.collectAsStateWithLifecycle()
                VersionsPanel(
                    versions = versions,
                    compare = compare,
                    onSave = viewModel::saveVersion,
                    onCompare = viewModel::compareVersion,
                    onCloseCompare = viewModel::closeCompare,
                    onRestore = viewModel::restoreVersion,
                    onDelete = viewModel::deleteVersion,
                    onClose = viewModel::closePanel,
                )
            }

            state.panel == EditorPanel.MIXER -> MixerPanel(
                project = project,
                onVolume = viewModel::setTrackVolume,
                onMute = viewModel::onToggleMute,
                onSolo = viewModel::setTrackSolo,
                onGestureEnd = viewModel::onGestureEnd,
                onClose = viewModel::closePanel,
            )

            state.panel == EditorPanel.LEVELS && selection != null -> {
                val waveforms by viewModel.waveforms.collectAsStateWithLifecycle()
                val position by viewModel.preview.positionUs.collectAsStateWithLifecycle()
                val clip = selection.second
                LevelsPanel(
                    clip = clip,
                    waveform = clip.media?.uri?.let(waveforms::get),
                    playheadLocalUs = position - clip.startUs,
                    onChange = viewModel::setVolumePoints,
                    onGestureEnd = viewModel::onGestureEnd,
                    onClose = viewModel::closePanel,
                )
            }

            state.panel == EditorPanel.GRAPH && selection != null -> {
                val position by viewModel.preview.positionUs.collectAsStateWithLifecycle()
                val clip = selection.second
                GraphEditorPanel(
                    clip = clip,
                    playheadSourceUs = clip.sourceAt((position - clip.startUs).coerceIn(0, clip.durationUs)),
                    onChange = viewModel::setTransformKeys,
                    onGestureEnd = viewModel::onGestureEnd,
                    onClose = viewModel::closePanel,
                )
            }

            state.panel == EditorPanel.CLIP_CUT && selection != null -> ClipCutPanel(
                clip = selection.second,
                isLast = project.mainTrack.clips.lastOrNull()?.id == selection.second.id,
                pro = viewModel.pro,
                tools = viewModel.timelineTools,
                onFitToFill = { viewModel.openPicker(PickTarget.Fit(selection.second.id)) },
                onClose = viewModel::closePanel,
                onSubclip = viewModel::saveSubclip,
                onMicSync = { viewModel.openPicker(PickTarget.MicSync(selection.second.id)) },
            )

            state.panel == EditorPanel.MATTE && selection != null -> {
                val follow by viewModel.pin.state.collectAsStateWithLifecycle()
                val onMain = selection.first.id == com.montajpro.core.model.MAIN_TRACK_ID
                MattePanel(
                    matte = selection.second.matte,
                    aspect = ExportMath.ratioOf(project).let { (w, h) -> w.toFloat() / h },
                    onChange = viewModel::setMatte,
                    onGestureEnd = viewModel::onGestureEnd,
                    onClose = viewModel::closePanel,
                    follow = if (onMain) follow else null,
                    followed = selection.second.pin.isNotEmpty(),
                    onFollow = viewModel.pin::run,
                    onStopFollow = viewModel.pin::cancel,
                    onUnfollow = viewModel.pin::remove,
                    layer = selection.first.type == TrackType.OVERLAY,
                    pictureAspect = selection.second.media
                        ?.let { m -> if (m.width > 0 && m.height > 0) m.width.toFloat() / m.height else null } ?: 1f,
                )
            }

            state.panel == EditorPanel.PROJECT -> ProjectPanel(project, viewModel)

            state.panel == EditorPanel.HISTORY -> {
                val (count, present) = viewModel.historySteps()
                HistoryPanel(count, present, viewModel::jumpToStep, viewModel::closePanel)
            }

            state.panel == EditorPanel.LABEL && selection != null ->
                LabelPanel(selection.second.label, viewModel::setLabel, viewModel::closePanel)

            state.panel == EditorPanel.PASTE -> PasteLookPanel(viewModel::pasteLook, viewModel::closePanel)

            state.panel == EditorPanel.BRAND -> BrandPanel(
                brand = state.brand,
                onLogo = viewModel::setBrandLogo,
                onRemoveLogo = viewModel::removeBrandLogo,
                onChange = viewModel::updateBrand,
                onApply = viewModel::applyBrand,
                onClose = viewModel::closePanel,
            )

            state.panel == EditorPanel.COVER -> {
                val frame by viewModel.coverFrame.collectAsStateWithLifecycle()
                CoverPanel(frame, state.brand, viewModel::saveCover, viewModel::closePanel)
            }

            state.panel == EditorPanel.RECORD -> RecordPanel(
                onBegin = viewModel::beginVoiceover,
                onEnd = viewModel::endVoiceover,
                onRecorded = viewModel::addRecordingAt,
                onClose = viewModel::closePanel,
            )

            state.panel == EditorPanel.BEAT -> {
                val beat by viewModel.beat.state.collectAsStateWithLifecycle()
                BeatPanel(beat, viewModel.beat, viewModel::closePanel)
            }

            state.panel == EditorPanel.PIN && selection != null -> {
                val pin by viewModel.pin.state.collectAsStateWithLifecycle()
                PinPanel(pin, selection.second.pin.isNotEmpty(), viewModel.pin, viewModel::closePanel)
            }

            state.panel == EditorPanel.CAPTIONS -> {
                val captions by viewModel.captions.state.collectAsStateWithLifecycle()
                CaptionsPanel(captions, viewModel.captions, viewModel::closePanel)
            }
            state.panel == EditorPanel.AI -> {
                val ai by viewModel.ai.state.collectAsStateWithLifecycle()
                AiPanel(ai, viewModel.ai, viewModel::closePanel)
            }
            state.panel == EditorPanel.CAMERA -> {
                val camera by viewModel.camera.state.collectAsStateWithLifecycle()
                CameraPanel(camera, viewModel.camera, viewModel::closePanel)
            }
            state.panel == EditorPanel.NOTES -> {
                NotesPanel(project, state.revision, viewModel::setNotes, viewModel::clearMarkers, viewModel::closePanel)
            }
            state.panel == EditorPanel.LIBRARY -> {
                val library by viewModel.library.collectAsStateWithLifecycle()
                LibraryPanel(library, viewModel::addFromLibrary, viewModel::removeFromLibrary, viewModel::updateLibraryItem, viewModel::closePanel)
            }
            state.panel == EditorPanel.CROWD -> {
                val crowd by viewModel.crowd.collectAsStateWithLifecycle()
                CrowdPanel(
                    crowd,
                    CrowdActions(
                        detect = viewModel::detectCrowdMoments,
                        addHere = viewModel::addCrowdMomentHere,
                        setKind = viewModel::setCrowdMoment,
                        remove = viewModel::removeCrowdMoment,
                        seek = viewModel::seekTo,
                        setBed = viewModel::setCrowdBed,
                        place = { viewModel.placeCrowd() },
                        placeAgain = { viewModel.placeCrowd(again = true) },
                        removeAll = viewModel::removeCrowd,
                        duck = viewModel::duckCrowd,
                        record = { viewModel.openPanel(EditorPanel.RECORD) },
                        listen = viewModel::toggleCrowdPreview,
                        add = viewModel::addCrowdSound,
                        close = viewModel::closePanel,
                    ),
                )
            }
            state.panel == EditorPanel.SOUNDS -> {
                SoundsPanel(viewModel::addMadeSound, viewModel::closePanel)
            }
            state.panel == EditorPanel.CHECKS -> {
                val checks by viewModel.checks.collectAsStateWithLifecycle()
                ChecksPanel(checks, viewModel::seekTo, viewModel::runChecks, viewModel::closePanel)
            }

            state.panel == EditorPanel.GRAPHIC && selection?.second?.graphic != null -> {
                val clip = selection.second
                GraphicPanel(
                    clipId = clip.id,
                    spec = checkNotNull(clip.graphic),
                    durationUs = clip.durationUs,
                    match = project.match,
                    revision = state.revision,
                    stillSize = ExportMath.frameSize(project, state.exportResolution.shortSide),
                    edits = GraphicEdits(
                        change = viewModel::changeGraphic,
                        duration = viewModel::setGraphicDuration,
                        done = viewModel::onGestureEnd,
                        play = viewModel::playGraphic,
                        editMatch = { viewModel.showStudio(StudioPage.MATCH) },
                        close = viewModel::closePanel,
                    ),
                )
            }

            state.panel == EditorPanel.LOOK && selection != null -> Look(state, selection.second, project, viewModel)

            state.panel == EditorPanel.OVERLAY && selection != null -> {
                val position = viewModel.preview.positionUs.collectAsStateWithLifecycle()
                com.montajpro.feature.effects.OverlayPanel(
                    clip = selection.second,
                    playhead = { position.value },
                    actions = viewModel.lookActions,
                    onSplit = viewModel::splitScreen,
                    onCorner = viewModel::overlayToCorner,
                    onClose = viewModel::closePanel,
                )
            }

            else -> {
                val waveforms by viewModel.waveforms.collectAsStateWithLifecycle()
                val position by viewModel.preview.positionUs.collectAsStateWithLifecycle()
                val tools by viewModel.timelineTools.state.collectAsStateWithLifecycle()
                TimelineView(
                    project = project,
                    positionUs = position,
                    selectedClipId = state.selectedClipId,
                    state = timeline,
                    waveforms = waveforms,
                    loadThumbnail = { uri, isImage, atUs ->
                        viewModel.thumbnails.load(uri, isImage, atUs, TIMELINE_THUMB_PX)
                    },
                    actions = viewModel,
                    modifier = Modifier.weight(1f),
                    markers = project.markers,
                    notes = project.timeNotes.map { it.atUs },
                    range = tools.range,
                    onTwoFingerSwipe = if (tools.gestures) viewModel.timelineTools::splitAll else null,
                )
                EditorToolbar(selection, viewModel, onTactics)
            }
        }
    }
}

@Composable
private fun Look(state: EditorUiState, clip: Clip, project: Project, viewModel: EditorViewModel) {
    val layer = project.findClip(clip.id)?.first?.type == TrackType.ADJUST
    // An adjustment layer has no picture: its previews show the main clip under its middle.
    val under = if (layer) {
        val middle = clip.startUs + clip.durationUs / 2
        project.mainTrack.clips.firstOrNull { middle >= it.startUs && middle < it.endUs }
            ?: project.mainTrack.clips.firstOrNull()
    } else {
        clip
    }
    val source = under ?: return
    val media = source.media ?: return
    val isImage = media.kind == MediaKind.IMAGE
    // A moment inside the clip, past any black first frame.
    val atUs = source.sourceAt(minOf(source.durationUs / 2, 1_000_000L))
    val frame by produceState<Bitmap?>(null, media.uri, atUs) {
        value = viewModel.thumbnails.load(media.uri, isImage, atUs, EFFECT_THUMB_PX)
    }
    // Not read here: the panel reads it only where something follows the playhead.
    val position = viewModel.preview.positionUs.collectAsStateWithLifecycle()
    val presets by viewModel.presets.collectAsStateWithLifecycle()
    LookPanel(
        tab = state.lookTab,
        clip = clip,
        isFirstClip = project.mainTrack.clips.firstOrNull()?.id == clip.id,
        frame = frame,
        thumbnailer = viewModel.effectThumbnails,
        playhead = { position.value },
        presets = presets,
        actions = viewModel.lookActions,
        onTab = viewModel::setLookTab,
        onClose = viewModel::closePanel,
        favorites = state.favorites,
        layer = layer,
    )
}

@Composable
private fun ProjectPanel(project: Project, viewModel: EditorViewModel) {
    var renaming by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    val templateSaved by viewModel.templateSaved.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = MpDimens.SpaceL),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.editor_project_settings),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            MpIconButton(MpIcons.Close, stringResource(R.string.common_close), viewModel::closePanel)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(project.name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            MpIconAction(MpIcons.Edit, stringResource(R.string.common_rename), { renaming = true })
        }
        Text(stringResource(R.string.editor_aspect), style = MaterialTheme.typography.labelMedium)
        MpChoiceRow(
            options = AspectRatio.entries,
            selected = project.aspect,
            label = {
                if (it == AspectRatio.ORIGINAL) stringResource(R.string.aspect_original) else ltr("${it.w}:${it.h}")
            },
            onSelect = viewModel::setAspect,
        )
        Text(
            stringResource(R.string.editor_aspect_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MpColors.Muted,
        )
        Text(stringResource(R.string.editor_template_section), style = MaterialTheme.typography.labelMedium)
        Text(
            stringResource(R.string.editor_template_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MpColors.Muted,
        )
        MpPrimaryButton(
            text = stringResource(R.string.editor_save_template),
            onClick = {
                viewModel.clearTemplateSaved()
                naming = true
            },
            icon = MpIcons.Templates,
            enabled = project.mainTrack.clips.isNotEmpty(),
            modifier = Modifier.testTag("save-template"),
        )
        templateSaved?.let { saved ->
            Text(
                stringResource(if (saved) R.string.editor_template_saved else R.string.editor_template_empty),
                style = MaterialTheme.typography.bodySmall,
                color = if (saved) MpColors.OnSurface else MpColors.Muted,
                modifier = Modifier.testTag("template-saved"),
            )
        }
        Spacer(Modifier.width(MpDimens.SpaceL))
    }
    if (naming) {
        MpTextDialog(
            title = stringResource(R.string.editor_template_name),
            initial = project.name,
            onConfirm = {
                naming = false
                viewModel.saveAsTemplate(it)
            },
            onDismiss = { naming = false },
        )
    }
    if (renaming) {
        MpTextDialog(
            title = stringResource(R.string.common_rename),
            initial = project.name,
            onConfirm = {
                renaming = false
                viewModel.rename(it)
            },
            onDismiss = { renaming = false },
        )
    }
}
