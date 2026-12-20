package com.montajpro.feature.editor

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.montajpro.audio.WaveformExtractor
import com.montajpro.core.codec.ProjectFormatException
import com.montajpro.core.domain.AddMedia
import com.montajpro.core.domain.AppSettings
import com.montajpro.core.domain.PresetRepository
import com.montajpro.core.domain.ProjectRepository
import com.montajpro.core.domain.SettingsRepository
import com.montajpro.core.domain.SubtitleExchange
import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.History
import com.montajpro.core.engine.LookPart
import com.montajpro.core.engine.RejectReason
import com.montajpro.core.engine.Snapping
import com.montajpro.core.engine.TimelineEditor
import com.montajpro.core.export.ExportMath
import com.montajpro.core.export.Resolution
import com.montajpro.core.graphics.GraphicSpec
import com.montajpro.core.graphics.HighlightStep
import com.montajpro.core.graphics.MatchIdentity
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.Clip
import com.montajpro.core.model.ClipEffect
import com.montajpro.core.effects.AutoColor
import com.montajpro.core.effects.FrameStats
import com.montajpro.core.model.ColorAdjustment
import com.montajpro.core.model.ColorFilter
import com.montajpro.core.model.ColorSpec
import com.montajpro.core.model.DEFAULT_EFFECT_INTENSITY
import com.montajpro.core.model.EdgeMotion
import com.montajpro.core.model.EffectPreset
import com.montajpro.core.model.EffectValue
import com.montajpro.core.model.LoopMotion
import com.montajpro.core.model.MAIN_TRACK_ID
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.MotionSpec
import com.montajpro.core.model.Project
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.TransitionKind
import com.montajpro.core.model.TransitionSpec
import com.montajpro.core.model.VisualEffect
import com.montajpro.core.model.portable
import com.montajpro.core.motion.change
import com.montajpro.core.motion.sourceTime
import com.montajpro.core.render.RenderPlanner
import com.montajpro.core.time.TimeFormat
import com.montajpro.feature.effects.LookActions
import com.montajpro.feature.effects.LookTab
import com.montajpro.feature.football.StudioActions
import com.montajpro.feature.football.StudioPage
import com.montajpro.feature.text.TextTab
import com.montajpro.feature.timeline.TimelineActions
import com.montajpro.media.MediaProbe
import com.montajpro.media.ProbeResult
import com.montajpro.media.ThumbnailLoader
import com.montajpro.rendering.CompositionFactory
import com.montajpro.rendering.ShaderThumbnailer
import com.montajpro.rendering.TextRenderer
import com.montajpro.ui.R
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val AUTOSAVE_INTERVAL_MS = 10_000L
private const val PREVIEW_DEBOUNCE_MS = 120L
private const val STEP_FRAME_RATE = 30
private const val FREEZE_US = 2_000_000L
private const val OFFSIDE_HOLD_US = 3_000_000L
private const val OFFSIDE_FRAME_SIDE = 1080

/** How much is played around a movement so that it can be judged. */
private const val PLAY_PAD_US = 700_000L
private const val PLAY_LOOP_US = 3_000_000L
/** Playback stops just short of a clip's end, so that the clip is still on screen. */
private const val STOP_SHORT_US = 40_000L

private const val STUDIO_FRAME_PX = 720
private const val BRIGHTNESS_PX = 96
private const val FINAL_PREVIEW_US = 5_000_000L
private const val SAVE_SOON_MS = 1_500L
private const val MAX_VERSION_NAME = 40

/** Navigation argument holding the project id. */
const val PROJECT_ID_ARG = "projectId"

@HiltViewModel
class EditorViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val projects: ProjectRepository,
    private val settingsRepository: SettingsRepository,
    private val presetRepository: PresetRepository,
    private val editor: TimelineEditor,
    private val addMedia: AddMedia,
    private val subtitles: SubtitleExchange,
    private val saver: ProjectSaver,
    private val probe: MediaProbe,
    val thumbnails: ThumbnailLoader,
    val effectThumbnails: ShaderThumbnailer,
    val textRenderer: TextRenderer,
    compositions: CompositionFactory,
    coachKeys: com.montajpro.ai.CoachKeys,
    objectTracking: com.montajpro.ai.ObjectTrackingEngine,
    smartCamera: com.montajpro.ai.SmartCameraEngine,
    private val templates: com.montajpro.core.domain.TemplateLibrary,
    private val gallery: com.montajpro.media.GalleryExporter,
    private val reverser: com.montajpro.media.ReverseVideo,
    private val scenes: com.montajpro.media.SceneDetector,
    private val overlayFrames: com.montajpro.rendering.OverlayFrames,
    private val audioExtractor: com.montajpro.media.AudioExtractor,
    @ApplicationContext private val context: Context,
) : ViewModel(), TimelineActions, StudioActions {

    private val projectId: String = checkNotNull(savedState[PROJECT_ID_ARG])

    private val mutableState = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = mutableState.asStateFlow()

    private val mutableWaveforms = MutableStateFlow<Map<String, ByteArray>>(emptyMap())
    val waveforms: StateFlow<Map<String, ByteArray>> = mutableWaveforms.asStateFlow()

    val preview = PreviewController(context, compositions, viewModelScope)
    private val compoundEngine = com.montajpro.rendering.ExportEngine(context, compositions)

    val presets: StateFlow<List<EffectPreset>> =
        presetRepository.presets.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val waveformExtractor = WaveformExtractor(context)

    val captions = CaptionsController(
        viewModelScope,
        coachKeys,
        CaptionMaker(context, coachKeys),
        project = { project },
        apply = ::applyProject,
        addCues = subtitles::addCues,
    )
    val beat = BeatController(viewModelScope, context, editor, project = { project }, apply = ::applyProject)
    val pin = PinController(
        viewModelScope,
        objectTracking,
        editor,
        project = { project },
        selected = { state.value.selectedClipId },
        playhead = { preview.positionUs.value },
        apply = ::applyProject,
    )
    val ai = AiController(
        viewModelScope,
        context,
        coachKeys,
        editor,
        probe,
        project = { project },
        selected = { selectedClipOrNull() },
        playhead = { preview.positionUs.value },
        apply = ::applyProject,
        commit = { commit(it) },
        addPicked = ::addPicked,
        seek = { preview.seekTo(it) },
    )
    val camera = CameraController(
        viewModelScope,
        smartCamera,
        editor,
        project = { project },
        selected = { selectedClipOrNull() },
        peaks = ::peaksOf,
        apply = ::applyProject,
    )
    val pro = com.montajpro.core.engine.ProEditor(editor) { java.util.UUID.randomUUID().toString() }
    val timelineTools = TimelineToolsController(
        viewModelScope,
        context,
        pro,
        project = { project },
        selected = { selectedClipOrNull() },
        playhead = { preview.positionUs.value },
        commit = { commit(it) },
        pause = { preview.pause() },
        play = { preview.play() },
        isPlaying = { preview.isPlaying.value },
    )
    private val requestedWaveforms = mutableSetOf<String>()

    private var history: History<Project>? = null
    private var savedProject: Project? = null

    /**
     * Set while the tactics studio is changing this project, so that this screen neither writes
     * over its work nor keeps showing the old copy.
     */
    private var lent = false
    private var settings = AppSettings()
    private var previewJob: Job? = null
    private var visible = true

    /** A movement being adjusted with a slider, to be played when the finger lifts. */
    private var playAfterGesture: LongRange? = null

    /** The project as it was when the current trim gesture began. */
    private var gestureBase: Project? = null

    private val project: Project? get() = history?.present

    init {
        load()
        viewModelScope.launch {
            settingsRepository.settings.collect { latest ->
                settings = latest
                mutableState.update {
                    it.copy(
                        rippleEdit = latest.rippleEdit,
                        snapping = latest.snapping,
                        exportResolution = latest.export.resolution,
                        previewShortSide = latest.previewQuality.shortSide,
                        safeZones = latest.safeZones,
                        favorites = latest.favorites,
                        brand = latest.brand,
                        seenTips = latest.seenTips,
                        hasCopiedLook = LookClipboard.clip != null,
                    )
                }
                refreshPreview()
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(AUTOSAVE_INTERVAL_MS)
                save()
            }
        }
    }

    // region loading and saving

    private fun load() {
        viewModelScope.launch {
            mutableState.update { it.copy(loading = true, loadError = null) }
            try {
                settings = settingsRepository.settings.first()
                val loaded = projects.load(projectId)
                if (loaded == null) {
                    mutableState.update { it.copy(loading = false, loadError = LoadError.NOT_FOUND) }
                    return@launch
                }
                open(loaded)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProjectFormatException) {
                Log.e(TAG, "Project $projectId is damaged", e)
                mutableState.update { it.copy(loading = false, loadError = LoadError.CORRUPT) }
            }
        }
    }

    fun restoreBackup() {
        viewModelScope.launch {
            try {
                val restored = projects.restoreLatestBackup(projectId)
                if (restored != null) open(restored)
            } catch (e: ProjectFormatException) {
                Log.e(TAG, "Backup of $projectId is damaged too", e)
            }
        }
    }

    private suspend fun open(loaded: Project) {
        com.montajpro.media.SessionGuard.opened(context, loaded.id, loaded.name)
        history = History(loaded)
        savedProject = loaded
        mutableState.update { it.copy(loading = false, loadError = null) }
        publish()
        checkMedia(loaded)
    }

    private suspend fun checkMedia(target: Project) {
        val media = target.tracks.flatMap { it.clips }.mapNotNull { it.media }.distinctBy { it.uri }
        val missing = media.filterNot { probe.isAvailable(it.uri) }.map { it.name }
        mutableState.update { it.copy(missingMedia = missing) }
    }

    /** Writes the project if it changed since the last successful write. */
    suspend fun save(): Boolean {
        if (lent) return true
        val current = project ?: return true
        if (current == savedProject) return true
        val ok = saver.save(current).await()
        onSaved(current, ok)
        return ok
    }

    private fun onSaved(written: Project, ok: Boolean) {
        if (ok) {
            savedProject = written
            mutableState.update { it.copy(unsaved = project != written) }
        } else {
            mutableState.update { it.copy(message = EditorMessage.SaveFailed) }
        }
    }

    /** Saves and steps aside for the tactics studio. False when the project could not be written. */
    suspend fun lend(): Boolean {
        preview.pause()
        if (!save()) return false
        lent = true
        return true
    }

    /** Reads what the studio left. Everything done there is one step to undo here. */
    private fun takeBack() {
        viewModelScope.launch {
            val loaded = try {
                projects.load(projectId)
            } catch (e: ProjectFormatException) {
                Log.e(TAG, "Project $projectId cannot be read back", e)
                null
            }
            val current = history
            if (loaded != null && current != null &&
                loaded.copy(updatedAtMs = current.present.updatedAtMs) != current.present
            ) {
                history = current.push(loaded)
                savedProject = loaded
            }
            lent = false
            publish()
        }
    }

    fun onStart() {
        visible = true
        if (lent) takeBack() else refreshPreview()
    }

    /** Saves, and frees the decoders so that an export or another app can use them. */
    fun onStop() {
        visible = false
        previewJob?.cancel()
        preview.release()
        if (lent) return
        val current = project ?: return
        if (current == savedProject) return
        // The write runs in the saver's own scope, so it finishes even if this screen is destroyed.
        val write = saver.save(current)
        viewModelScope.launch { onSaved(current, write.await()) }
    }

    override fun onCleared() {
        com.montajpro.media.SessionGuard.closed(context)
        crowdPreview.stop()
        onStop()
        ai.close()
    }

    // endregion

    // region history

    private fun publish() {
        val current = history ?: return
        val present = current.present
        mutableState.update { state ->
            val selected = state.selectedClipId?.takeIf { present.findClip(it) != null }
            val draft = state.textDraft?.let<TextDraft, TextDraft?> { draft ->
                val id = draft.clipId ?: return@let draft
                val clip = present.findClip(id)?.second ?: return@let null
                draft.copy(
                    text = clip.text.orEmpty(),
                    style = clip.textStyle ?: TextStyleSpec(),
                    motion = clip.motion,
                    scripture = clip.verse != null,
                )
            }
            val panel = when {
                state.panel == EditorPanel.TEXT && draft == null -> EditorPanel.NONE
                state.panel == EditorPanel.VOLUME && selected == null -> EditorPanel.NONE
                state.panel == EditorPanel.LOOK && present.mainTrack.clips.none { it.id == selected } -> EditorPanel.NONE
                state.panel == EditorPanel.GRAPHIC &&
                    selected?.let { present.findClip(it)?.second?.isGraphic } != true -> EditorPanel.NONE
                else -> state.panel
            }
            state.copy(
                project = present,
                selectedClipId = selected,
                textDraft = draft,
                panel = panel,
                canUndo = current.canUndo,
                canRedo = current.canRedo,
                unsaved = present != savedProject,
            )
        }
        refreshPreview()
        loadWaveforms(present)
    }

    private fun commit(result: EditResult, coalesceKey: String? = null, select: Boolean = true) {
        val current = history ?: return
        when (result) {
            is EditResult.Success -> {
                history = current.push(result.project, coalesceKey)
                if (select) mutableState.update { it.copy(selectedClipId = result.selectedClipId) }
                publish()
                saveSoon()
            }

            is EditResult.Rejected -> if (result.reason != RejectReason.NO_CHANGE) {
                mutableState.update { it.copy(message = EditorMessage.Rejected(result.reason)) }
            }
        }
    }

    private var soonJob: Job? = null

    /** Saves a moment after a change, so a sudden close loses almost nothing. */
    private fun saveSoon() {
        soonJob?.cancel()
        soonJob = viewModelScope.launch {
            delay(SAVE_SOON_MS)
            save()
        }
    }

    fun undo() {
        preview.pause()
        history = history?.undo()
        mutableState.update { it.copy(revision = it.revision + 1) }
        publish()
    }

    fun redo() {
        preview.pause()
        history = history?.redo()
        mutableState.update { it.copy(revision = it.revision + 1) }
        publish()
    }

    // endregion

    // region preview

    private fun refreshPreview() {
        val current = project ?: return
        if (!visible) return
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            // Gestures change the project many times a second; rebuild once they pause.
            delay(PREVIEW_DEBOUNCE_MS)
            val size = ExportMath.frameSize(current, settings.previewQuality.shortSide)
            preview.show(RenderPlanner.plan(current), size)
        }
    }

    fun togglePlay() {
        if (preview.isPlaying.value) preview.pause() else preview.play()
    }

    fun seekTo(positionUs: Long) {
        preview.pause()
        preview.seekTo(positionUs)
    }

    fun stepFrame(forward: Boolean) =
        seekTo(TimeFormat.stepFrame(preview.positionUs.value, STEP_FRAME_RATE, forward))

    fun goToStart() = seekTo(0)

    fun goToEnd() = seekTo(project?.durationUs ?: 0)

    // endregion

    // region timeline gestures

    override fun onScrub(deltaUs: Long) {
        val duration = project?.durationUs ?: return
        seekTo((preview.positionUs.value + deltaUs).coerceIn(0, duration))
        timelineTools.onScrubbed()
    }

    override fun onSelect(clipId: String?) {
        mutableState.update {
            it.copy(
                selectedClipId = clipId,
                panel = if (clipId == it.selectedClipId) it.panel else EditorPanel.NONE,
                textDraft = if (clipId == it.selectedClipId) it.textDraft else null,
            )
        }
    }

    override fun onTransition(clipId: String) {
        onSelect(clipId)
        openLook(LookTab.TRANSITION)
    }

    override fun onTrim(clipId: String, startEdge: Boolean, totalDeltaUs: Long, snapThresholdUs: Long) {
        preview.pause()
        val base = gestureBase ?: project?.also { gestureBase = it } ?: return
        val clip = base.findClip(clipId)?.second ?: return
        var delta = totalDeltaUs
        if (settings.snapping) {
            val edge = (if (startEdge) clip.startUs else clip.endUs) + delta
            val targets = Snapping.targets(base, clipId, preview.positionUs.value)
            delta += Snapping.snap(edge, targets, snapThresholdUs) - edge
        }
        val result = if (startEdge) editor.trimStart(base, clipId, delta) else editor.trimEnd(base, clipId, delta)
        val key = "trim-$clipId"
        when {
            result is EditResult.Success -> commit(result, key)
            // The finger is back where it started.
            result is EditResult.Rejected && result.reason == RejectReason.NO_CHANGE ->
                commit(EditResult.Success(base, clipId), key)

            else -> commit(result)
        }
    }

    override fun onMoveFree(clipId: String, newStartUs: Long, snapThresholdUs: Long) {
        val current = project ?: return
        val clip = current.findClip(clipId)?.second ?: return
        val target = if (settings.snapping) {
            val targets = Snapping.targets(current, clipId, preview.positionUs.value)
            Snapping.snapBlock(newStartUs, clip.durationUs, targets, snapThresholdUs)
        } else {
            newStartUs
        }
        commit(editor.moveClip(current, clipId, target))
    }

    override fun onReorder(clipId: String, toIndex: Int) {
        val current = project ?: return
        commit(editor.moveMainClip(current, clipId, toIndex))
    }

    override fun onGestureEnd() {
        gestureBase = null
        var current = history?.seal() ?: return
        // A gesture that ended where it began should not leave an empty undo step.
        if (current.past.lastOrNull() == current.present) current = current.copy(past = current.past.dropLast(1))
        history = current
        publish()
        playAfterGesture?.let(preview::playWhenShown)
        playAfterGesture = null
    }

    override fun onToggleMute(trackId: String) {
        val current = project ?: return
        val track = current.tracks.firstOrNull { it.id == trackId } ?: return
        commit(editor.setTrackMuted(current, trackId, !track.muted), select = false)
    }

    override fun onFade(clipId: String, startEdge: Boolean, fadeUs: Long) {
        val current = project ?: return
        val clip = current.findClip(clipId)?.second ?: return
        preview.pause()
        val result = if (startEdge) editor.setFades(current, clipId, fadeUs, clip.fadeOutUs) else editor.setFades(current, clipId, clip.fadeInUs, fadeUs)
        commit(result, "fade-$clipId", select = false)
    }

    fun setTrackVolume(trackId: String, percent: Int) {
        val current = project ?: return
        commit(pro.setTrackVolume(current, trackId, percent), "mix-$trackId", select = false)
    }

    fun setTrackSolo(trackId: String, solo: Boolean) {
        val current = project ?: return
        commit(pro.setTrackSolo(current, trackId, solo), select = false)
    }

    fun setTransformKeys(keys: Map<com.montajpro.core.model.TransformValue, List<com.montajpro.core.model.Keyframe>>) {
        val current = project ?: return
        val clip = selectedClipOrNull() ?: return
        preview.pause()
        commit(editor.setTransform(current, clip.id, clip.copy(transformKeys = keys)), "graph-${clip.id}")
    }

    fun setVolumePoints(points: List<com.montajpro.core.model.VolumePoint>) {
        val current = project ?: return
        val clip = selectedClipOrNull() ?: return
        preview.pause()
        commit(pro.setVolumePoints(current, clip.id, points), "levels-${clip.id}")
    }

    override fun onToggleLock(trackId: String) {
        val current = project ?: return
        val track = current.tracks.firstOrNull { it.id == trackId } ?: return
        commit(editor.setTrackLocked(current, trackId, !track.locked), select = false)
    }

    // endregion

    // region clip tools

    /** The selected clip, or the main clip under the playhead. */
    private fun targetClip(current: Project): Clip? {
        val selected = state.value.selectedClipId?.let { current.findClip(it)?.second }
        if (selected != null) return selected
        val position = preview.positionUs.value
        return current.mainTrack.clips.firstOrNull { position >= it.startUs && position < it.endUs }
    }

    private fun onTarget(change: (Project, Clip) -> EditResult) {
        val current = project ?: return
        val clip = targetClip(current) ?: return
        preview.pause()
        commit(change(current, clip))
    }

    fun split() {
        val current = project ?: return
        val clip = targetClip(current)
        if (clip == null) {
            mutableState.update { it.copy(message = EditorMessage.NothingToSplit) }
            return
        }
        onTarget { p, c -> editor.split(p, c.id, preview.positionUs.value) }
    }

    fun trimStartToPlayhead() {
        val current = project ?: return
        val clip = targetClip(current) ?: return
        val delta = preview.positionUs.value - clip.startUs
        if (delta <= 0 || delta >= clip.durationUs) {
            mutableState.update { it.copy(message = EditorMessage.Rejected(RejectReason.TOO_SHORT)) }
            return
        }
        onTarget { p, c -> editor.trimStart(p, c.id, delta) }
        // On the magnetic track the clip slides back, so follow its new start.
        if (current.mainTrack.clips.any { it.id == clip.id }) preview.seekTo(clip.startUs)
    }

    fun trimEndToPlayhead() {
        val current = project ?: return
        val clip = targetClip(current) ?: return
        val delta = preview.positionUs.value - clip.endUs
        if (preview.positionUs.value <= clip.startUs || delta >= 0) {
            mutableState.update { it.copy(message = EditorMessage.Rejected(RejectReason.TOO_SHORT)) }
            return
        }
        onTarget { p, c -> editor.trimEnd(p, c.id, delta) }
    }

    fun delete() = onTarget { p, c -> editor.delete(p, c.id, settings.rippleEdit) }

    fun duplicate() = onTarget { p, c -> editor.duplicate(p, c.id) }

    fun rotate() = onTarget { p, c -> editor.rotate(p, c.id) }

    fun mirror() = onTarget { p, c -> editor.toggleMirror(p, c.id) }

    /** Crops the clip to the film's shape, or shows all of it with bars beside it. */
    fun toggleFill() = onTarget { p, c -> editor.setFill(p, c.id, !c.fillFrame) }

    // region editor tools

    /** Keeps the selected clip's look, to be put on other clips, even in another project. */
    fun copyLook() {
        val current = project ?: return
        val clip = targetClip(current) ?: return
        if (current.mainTrack.clips.none { it.id == clip.id }) {
            mutableState.update { it.copy(message = EditorMessage.NoClipForLook) }
            return
        }
        LookClipboard.clip = clip
        mutableState.update { it.copy(hasCopiedLook = true) }
        note(R.string.editor_look_copied)
    }

    /** Puts the copied look's chosen [parts] on the selected clip, or on every clip when [all]. */
    fun pasteLook(parts: Set<LookPart>, all: Boolean) {
        val current = project ?: return
        val source = LookClipboard.clip ?: return
        val targets = if (all) {
            current.mainTrack.clips.map { it.id }
        } else {
            listOfNotNull(targetClip(current)?.id)
        }
        preview.pause()
        commit(editor.pasteLook(current, source, targets, parts), select = false)
        closePanel()
    }

    /** Colour mark [label] on the selected clip; 0 removes it. */
    fun setLabel(label: Int) {
        onTarget { p, c -> editor.setLabel(p, listOf(c.id), label) }
        closePanel()
    }

    fun detachAudio() {
        onTarget { p, c -> editor.detachAudio(p, c.id) }
    }

    fun smoothCuts() {
        val current = project ?: return
        preview.pause()
        val result = editor.smoothAudioCuts(current)
        commit(result, select = false)
        if (result is EditResult.Success) note(R.string.editor_cuts_smoothed)
    }

    /** Number of steps kept and where the project stands among them. */
    fun historySteps(): Pair<Int, Int> {
        val current = history ?: return 0 to 0
        return current.steps.size to current.presentIndex
    }

    fun jumpToStep(index: Int) {
        preview.pause()
        history = history?.jumpTo(index)
        mutableState.update { it.copy(revision = it.revision + 1) }
        publish()
    }

    /** Moves the playhead to a time typed by the person; false when it cannot be read. */
    fun goTo(text: String): Boolean {
        val current = project ?: return false
        val us = TimeFormat.parse(text) ?: return false
        preview.pause()
        preview.seekTo(us.coerceIn(0L, current.durationUs))
        return true
    }

    fun openGoTo() {
        preview.pause()
        mutableState.update { it.copy(goToOpen = true) }
    }

    fun closeGoTo() = mutableState.update { it.copy(goToOpen = false) }

    fun openCamera() {
        preview.pause()
        mutableState.update { it.copy(cameraOpen = true, panel = EditorPanel.NONE) }
    }

    fun closeCamera() = mutableState.update { it.copy(cameraOpen = false) }

    fun requestScreenRecording() {
        preview.pause()
        mutableState.update { it.copy(screenRequest = true, panel = EditorPanel.NONE) }
    }

    fun screenRequestHandled() = mutableState.update { it.copy(screenRequest = false) }

    /** A film made in the app, with the camera or of the screen, goes on the main track at the playhead. */
    fun addFilmed(file: java.io.File) {
        mutableState.update { it.copy(cameraOpen = false) }
        viewModelScope.launch {
            when (val result = probe.probe(Uri.fromFile(file))) {
                is ProbeResult.Ok -> {
                    addPicked(PickTarget.Main, listOf(result.media))
                    note(R.string.film_added)
                }
                is ProbeResult.Unsupported -> note(R.string.film_failed)
            }
        }
    }

    fun toggleSafeZones() {
        viewModelScope.launch { settingsRepository.update { it.copy(safeZones = !it.safeZones) } }
    }

    /** Saves the frame under the playhead to the gallery, at the size of its source. */
    fun saveFrame() {
        val current = project ?: return
        val position = preview.positionUs.value
        val clip = current.mainTrack.clips.firstOrNull { position >= it.startUs && position < it.endUs }
        val media = clip?.media
        if (clip == null || media == null) {
            note(R.string.editor_frame_none)
            return
        }
        preview.pause()
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val bitmap = FrameGrabber.grab(context, media, clip.sourceAt(position - clip.startUs))
                        ?: return@runCatching false
                    gallery.savePng(bitmap, "montaj-frame-${System.currentTimeMillis()}.png")
                    bitmap.recycle()
                    true
                }.getOrDefault(false)
            }
            note(if (saved) R.string.editor_frame_saved else R.string.editor_frame_failed)
        }
    }

    private val coverFrameState = MutableStateFlow<Bitmap?>(null)

    /** The frame under the playhead when the cover maker was opened. */
    val coverFrame: kotlinx.coroutines.flow.StateFlow<Bitmap?> = coverFrameState

    fun openCover() {
        val current = project ?: return
        val position = preview.positionUs.value
        val clip = current.mainTrack.clips.firstOrNull { position >= it.startUs && position < it.endUs }
            ?: current.mainTrack.clips.firstOrNull()
        val media = clip?.media ?: return note(R.string.editor_frame_none)
        openPanel(EditorPanel.COVER)
        viewModelScope.launch {
            val grabbed = withContext(Dispatchers.IO) {
                runCatching {
                    val at = (position - clip.startUs).coerceIn(0L, clip.durationUs - 1)
                    FrameGrabber.grab(context, media, clip.sourceAt(at))
                }.getOrNull()
            }
            coverFrameState.value?.takeIf { it != grabbed }?.recycle()
            coverFrameState.value = grabbed
        }
    }

    /** Draws the cover at full size and saves it to the gallery. */
    fun saveCover(spec: CoverSpec) {
        val frame = coverFrameState.value ?: return note(R.string.editor_frame_none)
        val brand = state.value.brand
        viewModelScope.launch {
            val saved = withContext(Dispatchers.Default) {
                runCatching {
                    val cover = CoverMaker.render(context, frame, spec, brand)
                    gallery.savePng(cover, "montaj-cover-${System.currentTimeMillis()}.png")
                    cover.recycle()
                    true
                }.getOrDefault(false)
            }
            note(if (saved) R.string.cover_saved else R.string.cover_failed)
        }
    }

    /** Keeps a copy of the chosen logo in the app's own storage, so it outlives the gallery's permission. */
    fun setBrandLogo(uri: Uri) {
        viewModelScope.launch {
            val copied = withContext(Dispatchers.IO) {
                runCatching {
                    val folder = java.io.File(context.filesDir, "brand").apply { mkdirs() }
                    val mime = context.contentResolver.getType(uri).orEmpty()
                    val ext = if (mime.endsWith("png") || mime.endsWith("webp")) "png" else "jpg"
                    val file = java.io.File(folder, "logo-${System.currentTimeMillis()}.$ext")
                    val input = checkNotNull(context.contentResolver.openInputStream(uri))
                    input.use { stream -> file.outputStream().use { stream.copyTo(it) } }
                    folder.listFiles()?.filter { it != file }?.forEach { it.delete() }
                    file
                }.getOrNull()
            }
            val probed = copied?.let { probe.probe(Uri.fromFile(it)) }
            val media = (probed as? ProbeResult.Ok)?.media
            if (media == null || media.kind != MediaKind.IMAGE) {
                copied?.delete()
                return@launch note(R.string.brand_logo_failed)
            }
            settingsRepository.update { it.copy(brand = it.brand.copy(logo = media)) }
        }
    }

    fun removeBrandLogo() {
        viewModelScope.launch {
            settingsRepository.update { it.copy(brand = it.brand.copy(logo = null)) }
            withContext(Dispatchers.IO) {
                java.io.File(context.filesDir, "brand").listFiles()?.forEach { it.delete() }
            }
        }
    }

    fun updateBrand(kit: com.montajpro.core.engine.BrandKit) {
        viewModelScope.launch { settingsRepository.update { it.copy(brand = kit.copy(logo = it.brand.logo)) } }
    }

    /** Puts the saved logo on the whole film and, if chosen, the brand font and colours on its captions. */
    fun applyBrand() {
        val current = project ?: return
        val brand = state.value.brand
        if (brand.logo == null && !brand.restyleCaptions) return note(R.string.brand_nothing)
        val result = editor.applyBrand(current, brand)
        commit(result, select = false)
        when {
            result is EditResult.Success -> note(R.string.brand_applied)
            result is EditResult.Rejected && result.reason == RejectReason.NO_CHANGE -> note(R.string.brand_nothing)
        }
    }

    /** Holds the picture under the playhead for two seconds, between the two halves of the clip. */
    fun freezeFrame() = holdFrame(null) { latest, clip, at, still ->
        editor.freezeFrame(latest, clip.id, at, still, FREEZE_US)
    }

    /** Holds the frame under the cursor still and lays a yellow offside line over it to drag into place. */
    fun offsideOnFreeze(onPlaced: (elementId: String) -> Unit) = holdFrame(onPlaced) { latest, clip, at, still ->
        val frame = com.montajpro.core.export.ExportMath.frameSize(latest, OFFSIDE_FRAME_SIDE)
        val line = com.montajpro.core.tactics.TacticTool.LINE_OFFSIDE.create(0.5f, 0.5f, frame.width, frame.height)
        editor.offsideOnFreeze(latest, clip.id, at, still, OFFSIDE_HOLD_US, line)
    }

    private fun holdFrame(onPlaced: ((String) -> Unit)?, apply: (Project, Clip, Long, MediaRef) -> EditResult) {
        val current = project ?: return
        val position = preview.positionUs.value
        val clip = targetVideoClip(current, position) ?: return note(R.string.editor_frame_none)
        preview.pause()
        viewModelScope.launch {
            val still = withContext(Dispatchers.IO) {
                runCatching {
                    val bitmap = FrameGrabber.grab(context, checkNotNull(clip.media), clip.sourceAt(position - clip.startUs))
                        ?: return@runCatching null
                    val folder = java.io.File(context.filesDir, "frames").apply { mkdirs() }
                    val file = java.io.File(folder, "freeze-${System.currentTimeMillis()}.png")
                    file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                    bitmap.recycle()
                    file
                }.getOrNull()
            }
            val probed = still?.let { probe.probe(Uri.fromFile(it)) }
            val latest = project
            if (probed !is ProbeResult.Ok || latest == null) return@launch note(R.string.editor_freeze_failed)
            val result = apply(latest, clip, position.coerceIn(clip.startUs, clip.endUs), probed.media)
            commit(result)
            (result as? EditResult.Success)?.selectedClipId?.let { onPlaced?.invoke(it) }
        }
    }

    /** Splits the selected video clip wherever its shot changes. */
    fun splitScenes() {
        val current = project ?: return
        if (state.value.busyPercent != null) return
        val clip = targetVideoClip(current, preview.positionUs.value) ?: return note(R.string.editor_frame_none)
        val media = checkNotNull(clip.media)
        preview.pause()
        mutableState.update { it.copy(busyPercent = 0) }
        viewModelScope.launch {
            val cuts = runCatching {
                scenes.cuts(media, clip.durationUs, clip::sourceAt) { percent ->
                    mutableState.update { it.copy(busyPercent = percent) }
                }
            }.getOrDefault(emptyList())
            mutableState.update { it.copy(busyPercent = null) }
            val latest = project ?: return@launch
            if (cuts.isEmpty()) return@launch note(R.string.editor_scenes_none)
            val result = editor.splitAll(latest, clip.id, cuts.map { clip.startUs + it })
            commit(result)
            if (result is EditResult.Success) {
                val made = result.project.mainTrack.clips.size - latest.mainTrack.clips.size
                note(R.string.editor_scenes_split, made + 1)
            }
        }
    }

    /** Puts a video or picture over the main video, small in a corner, and readies its frames for the preview. */
    private fun addOverlay(current: Project, media: MediaRef, atUs: Long) {
        val result = editor.addOverlay(current, media, atUs)
        commit(result)
        if (result !is EditResult.Success || media.kind != MediaKind.VIDEO) return
        val clip = result.selectedClipId?.let { result.project.findClip(it)?.second } ?: return
        mutableState.update { it.copy(busyPercent = 0) }
        viewModelScope.launch {
            val ready = runCatching {
                overlayFrames.prepare(media, clip.sourceInUs, clip.sourceOutUs) { percent ->
                    mutableState.update { it.copy(busyPercent = percent) }
                }
            }.isSuccess
            mutableState.update { it.copy(busyPercent = null) }
            note(if (ready) R.string.overlay_added else R.string.overlay_slow)
        }
    }

    /** Adds an adjustment layer at the playhead and opens its effects, which change everything under it. */
    fun addAdjustment() {
        val current = project ?: return
        preview.pause()
        val result = editor.addAdjustment(current, preview.positionUs.value)
        commit(result)
        if (result is EditResult.Success) {
            mutableState.update { it.copy(panel = EditorPanel.LOOK, lookTab = LookTab.EFFECTS, textDraft = null) }
        }
    }

    /** Shows the selected overlay and the main video side by side, or one above the other on a tall screen. */
    fun splitScreen() {
        val current = project ?: return
        val id = state.value.selectedClipId ?: return
        preview.pause()
        commit(editor.splitScreen(current, id))
    }

    /** Shows the main video and up to three overlays in a two by two grid. */
    fun gridScreen() {
        val current = project ?: return
        val id = state.value.selectedClipId ?: return
        preview.pause()
        commit(editor.gridScreen(current, id))
    }

    /** Puts the selected overlay back in its corner. */
    fun overlayToCorner() {
        val current = project ?: return
        val id = state.value.selectedClipId ?: return
        preview.pause()
        commit(editor.overlayToCorner(current, id))
    }

    /** Turns the selected video clip backwards, or forwards then backwards for a boomerang. */
    fun reverse(boomerang: Boolean) {
        val current = project ?: return
        if (state.value.busyPercent != null) return
        val clip = targetVideoClip(current, preview.positionUs.value) ?: return note(R.string.editor_frame_none)
        val media = checkNotNull(clip.media)
        preview.pause()
        mutableState.update { it.copy(busyPercent = 0) }
        viewModelScope.launch {
            val made = runCatching {
                reverser.make(media, clip.sourceInUs, clip.sourceOutUs, boomerang) { percent ->
                    mutableState.update { it.copy(busyPercent = percent) }
                }
            }.getOrNull()
            val probed = made?.let { probe.probe(Uri.fromFile(it)) }
            mutableState.update { it.copy(busyPercent = null) }
            val latest = project
            if (probed !is ProbeResult.Ok || latest == null) return@launch note(R.string.editor_reverse_failed)
            commit(editor.useReversed(latest, clip.id, probed.media))
            val trimmed = clip.sourceOutUs - clip.sourceInUs > com.montajpro.media.ReverseVideo.MOST_US
            note(if (trimmed) R.string.editor_reverse_trimmed else R.string.editor_reverse_done)
        }
    }

    /**
     * Makes the marked stretch, or the five seconds from the playhead, at the export's own size and
     * quality, and shows it, so the finished look can be checked before the whole film is made.
     */
    fun previewRangeFinal() {
        val current = project ?: return
        if (state.value.busyPercent != null) return
        val range = timelineTools.state.value.range
        val from = range?.first ?: preview.positionUs.value
        val to = range?.last ?: (from + FINAL_PREVIEW_US).coerceAtMost(current.durationUs)
        val excerpt = pro.excerpt(current, from, to) ?: return note(R.string.tt_final_none)
        val plan = RenderPlanner.plan(excerpt) ?: return note(R.string.tt_final_none)
        preview.pause()
        mutableState.update { it.copy(busyPercent = 0) }
        viewModelScope.launch {
            val folder = java.io.File(context.cacheDir, "final-preview").apply { mkdirs() }
            folder.listFiles()?.forEach { it.delete() }
            val output = java.io.File(folder, "${java.util.UUID.randomUUID()}.mp4")
            val made = runCatching {
                val chosen = settings.export
                compoundEngine.export(plan, ExportMath.frameSize(excerpt, chosen.resolution), chosen.copy(targetMegabytes = 0, partSeconds = 0), output) { percent ->
                    mutableState.update { it.copy(busyPercent = percent) }
                }
                output
            }.getOrNull()
            mutableState.update { it.copy(busyPercent = null, finalPreview = made?.absolutePath) }
            if (made == null) note(R.string.tt_final_failed)
        }
    }

    fun closeFinalPreview() {
        state.value.finalPreview?.let { java.io.File(it).delete() }
        mutableState.update { it.copy(finalPreview = null) }
    }

    /** Makes the selected clip of the video track and the one after it into one video clip. */
    fun compoundWithNext() {
        val current = project ?: return
        if (state.value.busyPercent != null) return
        val id = state.value.selectedClipId ?: return
        val source = editor.compoundSource(current, id) ?: return note(R.string.editor_compound_none)
        val plan = RenderPlanner.plan(source.project) ?: return note(R.string.editor_compound_failed)
        preview.pause()
        mutableState.update { it.copy(busyPercent = 0) }
        viewModelScope.launch {
            val folder = java.io.File(context.filesDir, "compound").apply { mkdirs() }
            val output = java.io.File(folder, "${java.util.UUID.randomUUID()}.mp4")
            val made = runCatching {
                val settings = com.montajpro.core.export.ExportSettings(resolution = state.value.exportResolution)
                compoundEngine.export(plan, ExportMath.frameSize(source.project, settings.resolution), settings, output) { percent ->
                    mutableState.update { it.copy(busyPercent = percent) }
                }
                output
            }.getOrNull()
            val probed = made?.let { probe.probe(Uri.fromFile(it)) }
            mutableState.update { it.copy(busyPercent = null) }
            val latest = project
            if (probed !is ProbeResult.Ok || latest == null) {
                output.delete()
                return@launch note(R.string.editor_compound_failed)
            }
            val named = probed.media.copy(name = context.getString(R.string.editor_compound_name))
            commit(editor.useCompound(latest, source.clipIds, named))
            note(R.string.editor_compound_done)
        }
    }

    /** The selected clip of the video track, or the one under the playhead; never a still. */
    private fun targetVideoClip(current: Project, position: Long): Clip? {
        val selected = state.value.selectedClipId?.let { id -> current.mainTrack.clips.firstOrNull { it.id == id } }
        val clip = selected ?: current.mainTrack.clips.firstOrNull { position >= it.startUs && position < it.endUs }
        return clip?.takeIf { it.media != null && !it.isStill }
    }

    // endregion

    /** Moves the selected main clip one place; the accessible alternative to dragging. */
    fun shift(by: Int) = onTarget { p, c ->
        val index = p.mainTrack.clips.indexOfFirst { it.id == c.id }
        if (p.findClip(c.id)?.first?.id != MAIN_TRACK_ID) {
            EditResult.Rejected(RejectReason.WRONG_KIND)
        } else {
            editor.moveMainClip(p, c.id, index + by)
        }
    }

    fun setVolume(percent: Int) {
        val current = project ?: return
        val id = state.value.selectedClipId ?: return
        commit(editor.setVolume(current, id, percent), "volume-$id")
    }

    fun setSpeed(percent: Int, keepPitch: Boolean) {
        val current = project ?: return
        val id = state.value.selectedClipId ?: return
        commit(editor.setSpeed(current, id, percent, keepPitch), "speed-$id")
    }

    fun setSpeedCurve(curve: com.montajpro.core.model.SpeedCurve) {
        val current = project ?: return
        val id = state.value.selectedClipId ?: return
        commit(editor.setSpeedCurve(current, id, curve), "speed-curve-$id")
    }

    fun setMatte(matte: com.montajpro.core.model.Matte) {
        val current = project ?: return
        val id = state.value.selectedClipId ?: return
        commit(editor.setMatte(current, id, matte), "matte-$id")
    }

    fun setFades(fadeInUs: Long, fadeOutUs: Long) {
        val current = project ?: return
        val id = state.value.selectedClipId ?: return
        commit(editor.setFades(current, id, fadeInUs, fadeOutUs), "fades-$id")
    }

    // region Sound tools

    fun setAudioFx(fx: com.montajpro.core.model.AudioFx) {
        val current = project ?: return
        val id = state.value.selectedClipId ?: return
        commit(editor.setAudioFx(current, id, fx), "audiofx-$id")
    }

    /** The loudness of a file, read once and kept; null when the file has no sound. */
    private suspend fun peaksOf(uri: String): ByteArray? {
        waveforms.value[uri]?.let { return it }
        note(R.string.sound_wait_waveform)
        val peaks = waveformExtractor.peaks(uri) ?: return null
        mutableWaveforms.update { it + (uri to peaks) }
        return peaks
    }

    /** Cuts the quiet stretches out of the selected clip. */
    fun removeSilence() {
        val clip = selectedClipOrNull() ?: return
        val uri = clip.media?.uri ?: return
        viewModelScope.launch {
            val peaks = peaksOf(uri) ?: return@launch note(R.string.sound_silence_none)
            val cuts = com.montajpro.core.audio.SoundAnalysis.silences(peaks, clip.sourceInUs, clip.sourceOutUs)
            val current = project ?: return@launch
            if (cuts.isEmpty()) return@launch note(R.string.sound_silence_none)
            val result = editor.cutOutRanges(current, clip.id, cuts)
            commit(result)
            if (result is EditResult.Success) note(R.string.sound_silence_done, cuts.size)
        }
    }

    /** Fades the sound briefly on both sides of every cut in the project, so no cut clicks. */
    fun smoothSoundCuts() {
        val current = project ?: return
        val result = editor.smoothSoundCuts(current)
        if (result is EditResult.Success) {
            commit(result)
            note(R.string.sound_smooth_cuts_done)
        } else {
            note(R.string.sound_smooth_cuts_none)
        }
    }

    /** Sets the selected clip's volume so its loud parts sit at the same level as the others. */
    fun levelSound() {
        val clip = selectedClipOrNull() ?: return
        val uri = clip.media?.uri ?: return
        viewModelScope.launch {
            val peaks = peaksOf(uri) ?: return@launch
            val volume = com.montajpro.core.audio.SoundAnalysis.levelVolume(peaks, clip.sourceInUs, clip.sourceOutUs)
                ?: return@launch note(R.string.sound_silence_none)
            val current = project ?: return@launch
            val result = editor.setVolume(current, clip.id, volume)
            commit(result, "volume-${clip.id}")
            note(R.string.sound_level_done, volume)
        }
    }

    /** Lowers every music clip while someone speaks on the other tracks. */
    fun duckMusic() {
        val start = project ?: return
        viewModelScope.launch {
            val speech = mutableMapOf<String, List<Pair<Long, Long>>>()
            for (track in start.tracks) {
                if (track.muted || track.type == TrackType.MUSIC) continue
                for (clip in track.clips) {
                    val media = clip.media ?: continue
                    if (media.kind == com.montajpro.core.model.MediaKind.IMAGE || clip.volumePercent == 0) continue
                    val peaks = peaksOf(media.uri) ?: continue
                    val talk = com.montajpro.core.audio.SoundAnalysis.speech(peaks)
                    if (talk.isNotEmpty()) speech[clip.id] = talk
                }
            }
            val current = project ?: return@launch
            if (speech.isEmpty() || current.tracks.none { it.type == TrackType.MUSIC && it.clips.isNotEmpty() }) {
                return@launch note(R.string.sound_duck_none)
            }
            val result = editor.duckMusic(current, speech, DUCK_PERCENT)
            commit(result, select = false)
            note(if (result is EditResult.Success) R.string.sound_duck_done else R.string.sound_duck_none)
        }
    }

    /** Makes the selected music clip end with the film. */
    fun fitMusic() {
        val current = project ?: return
        val id = state.value.selectedClipId ?: return
        val result = editor.fitMusicToFilm(current, id)
        commit(result)
        if (result is EditResult.Success) note(R.string.sound_fit_done)
    }

    /** Saves the sound of the selected clip, as cut, to the Music folder. */
    fun extractAudio() {
        val clip = selectedClipOrNull() ?: return
        val uri = clip.media?.uri ?: return
        viewModelScope.launch {
            val file = java.io.File(context.cacheDir, "sound-${clip.id}.m4a")
            val ok = audioExtractor.extract(Uri.parse(uri), clip.sourceInUs, clip.sourceOutUs, file)
            if (!ok) return@launch note(R.string.sound_extract_failed)
            try {
                val name = "MontajPro_${System.currentTimeMillis()}.m4a"
                gallery.saveAudio(file, name)
                note(R.string.sound_extract_done)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Could not save the sound", e)
                note(R.string.sound_extract_failed)
            } finally {
                file.delete()
            }
        }
    }

    /** Stars or unstars the selected clip's sound file. */
    fun toggleMusicFavorite() {
        val uri = selectedClipOrNull()?.media?.uri ?: return
        viewModelScope.launch {
            settingsRepository.update { it.toggleFavorite(com.montajpro.core.domain.AppSettings.musicKey(uri)) }
        }
    }

    private fun selectedClipOrNull(): Clip? =
        state.value.selectedClipId?.let { project?.findClip(it)?.second }

    // endregion

    /** Recording has begun: plays the film under the voice when asked, and gives where it began. */
    fun beginVoiceover(playFilm: Boolean): Long {
        val at = preview.positionUs.value
        if (playFilm) preview.play()
        return at
    }

    fun endVoiceover() = preview.pause()

    /** A voice recording goes on the voice track at [atUs], where it was started. */
    fun addRecordingAt(file: java.io.File, atUs: Long) {
        viewModelScope.launch {
            when (val result = probe.probe(Uri.fromFile(file))) {
                is ProbeResult.Ok -> {
                    val current = project ?: return@launch
                    val added = editor.addAudio(current, result.media, TrackType.VOICE, atUs)
                    commit(added)
                    if (added is EditResult.Success) note(R.string.record_added)
                    checkMedia(project ?: current)
                }
                is ProbeResult.Unsupported -> note(R.string.record_failed)
            }
        }
    }

    /** Adds a sound the app makes itself at the playhead, on a sound-effects track. */
    fun addMadeSound(sound: com.montajpro.core.audio.MadeSound) {
        viewModelScope.launch {
            val media = MadeSounds.media(context, sound, context.getString(madeSoundName(sound)))
            val current = project ?: return@launch
            val added = editor.addAudio(current, media, TrackType.SFX, preview.positionUs.value)
            commit(added)
            if (added is EditResult.Success) note(R.string.sounds_added)
        }
    }

    /** Types the selected text in letter by letter, with the sound of the keys under it. */
    fun typewriter() {
        val current = project ?: return
        val id = state.value.selectedClipId ?: return
        val clip = current.findClip(id)?.second ?: return
        val text = clip.text?.takeIf { clip.isText && clip.verse == null } ?: return
        viewModelScope.launch {
            val typingUs = minOf(
                com.montajpro.core.motion.TypedLetters.durationUs(text),
                maxOf(com.montajpro.core.model.MIN_MOTION_US, clip.durationUs - com.montajpro.core.model.MIN_MOTION_US),
            )
            val sound = MadeSounds.typing(context, text, typingUs, context.getString(R.string.sound_typing))
            val now = project ?: return@launch
            val done = editor.typewriter(now, id, sound)
            commit(done)
            if (done is EditResult.Success) {
                note(R.string.typewriter_added)
                preview.playWhenShown(clip.startUs..clip.startUs + typingUs + 300_000L)
            }
        }
    }

    // region My clips

    private val clipLibrary = ClipLibrary(context)
    private val mutableLibrary = MutableStateFlow<List<LibraryItem>>(emptyList())
    val library: StateFlow<List<LibraryItem>> = mutableLibrary.asStateFlow()

    private fun loadLibrary() {
        viewModelScope.launch { mutableLibrary.value = clipLibrary.all() }
    }

    /** Keeps the selected clip's file in the library shared by every project. */
    fun saveToLibrary() {
        val media = selectedClipOrNull()?.media ?: return
        viewModelScope.launch {
            mutableLibrary.value = clipLibrary.add(LibraryItem(media))
            note(R.string.library_saved)
        }
    }

    /** Keeps the part of the video the selected clip plays, under [name], to use again in any project. */
    fun saveSubclip(name: String) {
        val clip = selectedClipOrNull() ?: return
        val media = clip.media?.takeIf { it.kind == MediaKind.VIDEO } ?: return
        val title = name.trim().take(LibraryItem.MAX_NAME).ifEmpty { media.name }
        viewModelScope.launch {
            mutableLibrary.value = clipLibrary.add(LibraryItem(media, title, clip.sourceInUs, clip.sourceOutUs))
            note(R.string.library_part_saved)
        }
    }

    fun removeFromLibrary(item: LibraryItem) {
        viewModelScope.launch { mutableLibrary.value = clipLibrary.remove(item.key) }
    }

    fun updateLibraryItem(item: LibraryItem) {
        viewModelScope.launch { mutableLibrary.value = clipLibrary.update(item) }
    }

    /**
     * A kept picture or video joins the film at the playhead; a kept part of a video goes in at the
     * playhead as just that part; a kept sound goes on the music track.
     */
    fun addFromLibrary(item: LibraryItem) {
        val media = item.media
        if (item.isPart && media.kind == MediaKind.VIDEO) {
            val current = project ?: return
            commit(editor.insertRange(current, media, item.inUs, item.outUs, preview.positionUs.value))
            return
        }
        val target = if (media.kind == MediaKind.AUDIO) PickTarget.Audio(TrackType.MUSIC) else PickTarget.Main
        addPicked(target, listOf(media))
    }

    // endregion

    // region Cameras and microphones lined up by sound

    val cams = com.montajpro.core.engine.MulticamEditor(editor)
    private val mutableSync = MutableStateFlow(SyncState())
    val sync: StateFlow<SyncState> = mutableSync.asStateFlow()

    /** Reads each camera's sound, finds how far apart they started, and puts the shared stretch in. */
    private fun startMulticam(videos: List<MediaRef>) {
        if (videos.size < 2 || videos.size > com.montajpro.core.model.Multicam.MOST) {
            mutableSync.value = SyncState(problem = R.string.cam_pick_count)
            return
        }
        mutableSync.value = SyncState(working = true)
        viewModelScope.launch {
            val first = waveformExtractor.peaks(videos.first().uri)
            if (first == null) {
                mutableSync.value = SyncState(problem = R.string.cam_no_sound)
                return@launch
            }
            val angles = mutableListOf(com.montajpro.core.model.MulticamAngle(videos.first(), 0))
            val sure = mutableListOf(1f)
            for (video in videos.drop(1)) {
                val peaks = waveformExtractor.peaks(video.uri)
                val found = peaks?.let { withContext(Dispatchers.Default) { com.montajpro.core.audio.AudioSync.find(first, it) } }
                if (found == null) {
                    mutableSync.value = SyncState(problem = R.string.cam_no_sound)
                    return@launch
                }
                angles += com.montajpro.core.model.MulticamAngle(video, found.lagUs)
                sure += found.confidence
            }
            val current = project ?: return@launch
            val result = cams.start(current, angles)
            commit(result)
            mutableSync.value = if (result is EditResult.Success) {
                SyncState(lined = sure)
            } else {
                SyncState(problem = R.string.cam_no_overlap)
            }
        }
    }

    /** From the playhead on, the film shows camera [angle] at the same moment. */
    fun switchCamera(angle: Int) {
        val current = project ?: return
        preview.pause()
        commit(cams.switchTo(current, preview.positionUs.value, angle))
    }

    /** Puts [sound] on a voice track in step with the video [clipId], found from the two recordings. */
    private fun syncMicrophone(clipId: String, sound: MediaRef) {
        val clip = project?.findClip(clipId)?.second ?: return
        val video = clip.media ?: return
        mutableSync.value = SyncState(working = true)
        viewModelScope.launch {
            val camera = waveformExtractor.peaks(video.uri)
            val mic = waveformExtractor.peaks(sound.uri)
            val found = if (camera != null && mic != null) {
                withContext(Dispatchers.Default) { com.montajpro.core.audio.AudioSync.find(camera, mic) }
            } else {
                null
            }
            if (found == null) {
                mutableSync.value = SyncState(problem = R.string.cam_no_sound)
                return@launch
            }
            val current = project ?: return@launch
            val result = cams.placeInStep(current, clipId, sound, found.lagUs, muteCamera = true)
            commit(result)
            mutableSync.value = if (result is EditResult.Success) SyncState(lined = listOf(found.confidence)) else SyncState(problem = R.string.cam_no_overlap)
        }
    }

    // endregion

    // region Named versions

    private val versionStore = ProjectVersions(context)
    private val mutableVersions = MutableStateFlow<List<ProjectVersion>>(emptyList())
    val versions: StateFlow<List<ProjectVersion>> = mutableVersions.asStateFlow()
    private val mutableCompare = MutableStateFlow<Pair<ProjectVersion, List<com.montajpro.core.engine.Difference>>?>(null)

    /** The version being compared with the project now, and how they differ. */
    val compare: StateFlow<Pair<ProjectVersion, List<com.montajpro.core.engine.Difference>>?> = mutableCompare.asStateFlow()

    private fun loadVersions() {
        val id = project?.id ?: return
        viewModelScope.launch { mutableVersions.value = versionStore.list(id) }
    }

    fun saveVersion(name: String) {
        val current = project ?: return
        val title = name.trim().take(MAX_VERSION_NAME).ifEmpty { current.name }
        viewModelScope.launch {
            mutableVersions.value = versionStore.save(current, title, System.currentTimeMillis())
            note(R.string.version_saved)
        }
    }

    fun compareVersion(version: ProjectVersion) {
        val current = project ?: return
        viewModelScope.launch {
            val then = versionStore.load(current.id, version) ?: return@launch note(R.string.version_unreadable)
            mutableCompare.value = version to com.montajpro.core.engine.ProjectCompare.differences(then, current)
        }
    }

    fun closeCompare() {
        mutableCompare.value = null
    }

    /** Puts the saved version back as the project, as one step that undo can take back. */
    fun restoreVersion(version: ProjectVersion) {
        val current = project ?: return
        viewModelScope.launch {
            val then = versionStore.load(current.id, version) ?: return@launch note(R.string.version_unreadable)
            mutableCompare.value = null
            commit(EditResult.Success(then.copy(id = current.id, name = current.name, createdAtMs = current.createdAtMs), null))
            note(R.string.version_restored)
        }
    }

    fun deleteVersion(version: ProjectVersion) {
        val id = project?.id ?: return
        viewModelScope.launch { mutableVersions.value = versionStore.delete(id, version) }
    }

    // endregion

    // region Checks before export

    private val mutableChecks = MutableStateFlow(ChecksState())
    val checks: StateFlow<ChecksState> = mutableChecks.asStateFlow()

    /** Looks over the film for a weak start, shots that sit too long and the wrong loudness. */
    fun runChecks() {
        val current = project ?: return
        val picture = com.montajpro.core.checks.FilmChecks.hook(current) +
            com.montajpro.core.checks.FilmChecks.longShots(current) +
            com.montajpro.core.checks.FilmChecks.errors(current)
        mutableChecks.value = ChecksState(items = picture, measuring = true)
        viewModelScope.launch {
            val peaks = mutableMapOf<String, ByteArray>()
            for (track in current.tracks) {
                if (track.muted) continue
                for (clip in track.clips) {
                    val media = clip.media ?: continue
                    if (media.kind == MediaKind.IMAGE || !media.hasAudio || media.uri in peaks) continue
                    peaksOf(media.uri)?.let { peaks[media.uri] = it }
                }
            }
            val levels = com.montajpro.core.checks.FilmChecks.mixLevels(current, peaks)
            val darkness = brightnessSamples(current)
            val items = com.montajpro.core.checks.FilmChecks.hook(current, levels) +
                com.montajpro.core.checks.FilmChecks.longShots(current) +
                com.montajpro.core.checks.FilmChecks.errors(current, darkness)
            mutableChecks.value = ChecksState(
                items = items,
                loudness = com.montajpro.core.checks.FilmChecks.loudness(levels),
                measured = true,
            )
        }
    }

    // endregion

    /** How bright the film's own pictures are at evenly spread moments, from small cached frames. */
    private suspend fun brightnessSamples(current: Project): List<Pair<Long, Float>> = withContext(Dispatchers.Default) {
        val out = mutableListOf<Pair<Long, Float>>()
        for (at in com.montajpro.core.checks.FilmChecks.samplePoints(current)) {
            val clip = current.mainTrack.clips.firstOrNull { at >= it.startUs && at < it.endUs } ?: continue
            val media = clip.media ?: continue
            // Pictures are what the person chose to show; only videos are read for black stretches.
            if (media.kind != MediaKind.VIDEO) continue
            val frame = runCatching { thumbnails.load(media.uri, false, clip.sourceAt(at - clip.startUs), BRIGHTNESS_PX) }.getOrNull() ?: continue
            if (frame.config == android.graphics.Bitmap.Config.HARDWARE) continue
            var sum = 0f
            var count = 0
            val stepX = (frame.width / 16).coerceAtLeast(1)
            val stepY = (frame.height / 16).coerceAtLeast(1)
            for (y in 0 until frame.height step stepY) for (x in 0 until frame.width step stepX) {
                val c = frame.getPixel(x, y)
                sum += (0.299f * ((c shr 16) and 0xFF) + 0.587f * ((c shr 8) and 0xFF) + 0.114f * (c and 0xFF)) / 255f
                count++
            }
            if (count > 0) out += at to sum / count
        }
        out
    }

    // region stands reactions

    private val mutableCrowd = MutableStateFlow(CrowdState())
    val crowd: StateFlow<CrowdState> = mutableCrowd.asStateFlow()
    private val crowdPreview = CrowdPreview()
    private var crowdSeed = 0

    /** Reads the film's own sound and picture for the moments the stands should answer. */
    fun detectCrowdMoments() {
        val current = project ?: return
        val main = current.mainTrack.clips.filter { it.media?.kind == MediaKind.VIDEO }
        if (main.isEmpty()) return note(R.string.crowd_no_video)
        mutableCrowd.update { it.copy(detectingPercent = 0) }
        viewModelScope.launch {
            val peaks = mutableMapOf<String, ByteArray>()
            for (clip in main) {
                val media = clip.media ?: continue
                if (!media.hasAudio || media.uri in peaks) continue
                peaksOf(media.uri)?.let { peaks[media.uri] = it }
            }
            val ownSound = current.copy(tracks = current.tracks.filter { it.type == TrackType.VIDEO })
            val levels = com.montajpro.core.checks.FilmChecks.mixLevels(ownSound, peaks)
            val motion = mutableListOf<Pair<Long, Float>>()
            for ((index, clip) in main.withIndex()) {
                val media = clip.media ?: continue
                val part = runCatching {
                    scenes.motion(media, clip.durationUs, clip::sourceAt) { percent ->
                        mutableCrowd.update { it.copy(detectingPercent = (index * 100 + percent) / main.size) }
                    }
                }.getOrDefault(emptyList())
                motion += part.map { (t, c) -> clip.startUs + t to c }
            }
            val found = com.montajpro.core.audio.CrowdReactions.detect(levels, motion, current.durationUs)
            mutableCrowd.update { it.copy(moments = found, detectingPercent = null) }
            if (found.isEmpty()) note(R.string.crowd_found_none) else note(R.string.crowd_found, found.size)
        }
    }

    fun addCrowdMomentHere(moment: com.montajpro.core.audio.CrowdMoment) {
        val current = project ?: return
        val at = preview.positionUs.value.coerceIn(0, current.durationUs)
        mutableCrowd.update { state ->
            state.copy(moments = (state.moments + com.montajpro.core.audio.MarkedMoment(at, moment)).sortedBy { it.atUs })
        }
    }

    fun setCrowdMoment(index: Int, moment: com.montajpro.core.audio.CrowdMoment) {
        mutableCrowd.update { state ->
            if (index !in state.moments.indices) state
            else state.copy(moments = state.moments.toMutableList().also { it[index] = it[index].copy(moment = moment) })
        }
    }

    fun removeCrowdMoment(index: Int) {
        mutableCrowd.update { state ->
            if (index !in state.moments.indices) state else state.copy(moments = state.moments.filterIndexed { i, _ -> i != index })
        }
    }

    fun setCrowdBed(on: Boolean) = mutableCrowd.update { it.copy(withBed = on) }

    /**
     * Puts a stands sound on each moment, and the soft roar under the film when asked. Stands sounds
     * placed before are taken off first, so placing again swaps them for other recordings.
     */
    fun placeCrowd(again: Boolean = false) {
        val start = project ?: return
        val state = mutableCrowd.value
        if (again) crowdSeed++
        val plan = com.montajpro.core.audio.CrowdReactions.plan(state.moments, start.durationUs, state.withBed, crowdSeed)
        if (plan.isEmpty()) return note(R.string.crowd_empty)
        viewModelScope.launch {
            val items = plan.mapNotNull { place ->
                val sound = com.montajpro.core.audio.CrowdReactions.sound(place.soundId) ?: return@mapNotNull null
                CrowdSounds.media(context, sound, context.getString(crowdSoundName(sound.id))) to place
            }
            val current = project ?: return@launch
            val cleared = (editor.removeSfxWhere(current) { CrowdSounds.isCrowd(it.media) } as? EditResult.Success)?.project ?: current
            val result = editor.addCrowd(cleared, items)
            commit(result, select = false)
            if (result is EditResult.Success) note(R.string.crowd_placed, items.size)
        }
    }

    fun removeCrowd() {
        val current = project ?: return
        val result = editor.removeSfxWhere(current) { CrowdSounds.isCrowd(it.media) }
        commit(result, select = false)
        note(if (result is EditResult.Success) R.string.crowd_removed else R.string.crowd_none_to_remove)
    }

    /** Lowers the stands sounds wherever the recorded commentary speaks. */
    fun duckCrowd() {
        val start = project ?: return
        viewModelScope.launch {
            val speech = mutableMapOf<String, List<Pair<Long, Long>>>()
            for (track in start.tracks) {
                if (track.muted || track.type != TrackType.VOICE) continue
                for (clip in track.clips) {
                    val media = clip.media ?: continue
                    val peaks = peaksOf(media.uri) ?: continue
                    val talk = com.montajpro.core.audio.SoundAnalysis.speech(peaks)
                    if (talk.isNotEmpty()) speech[clip.id] = talk
                }
            }
            val current = project ?: return@launch
            if (speech.isEmpty()) return@launch note(R.string.crowd_duck_none)
            val result = editor.duckMusic(current, speech, DUCK_PERCENT, setOf(TrackType.SFX)) { CrowdSounds.isCrowd(it.media) }
            commit(result, select = false)
            note(if (result is EditResult.Success) R.string.crowd_ducked else R.string.crowd_none_to_remove)
        }
    }

    fun addCrowdSound(id: String) {
        val sound = com.montajpro.core.audio.CrowdReactions.sound(id) ?: return
        viewModelScope.launch {
            val media = CrowdSounds.media(context, sound, context.getString(crowdSoundName(id)))
            val current = project ?: return@launch
            val added = editor.addAudio(current, media, TrackType.SFX, preview.positionUs.value)
            commit(added)
            if (added is EditResult.Success) note(R.string.crowd_added)
        }
    }

    fun toggleCrowdPreview(id: String) {
        if (crowdPreview.playingId == id) {
            crowdPreview.stop()
            mutableCrowd.update { it.copy(playingId = null) }
            return
        }
        val sound = com.montajpro.core.audio.CrowdReactions.sound(id) ?: return
        preview.pause()
        viewModelScope.launch {
            val file = CrowdSounds.file(context, sound)
            crowdPreview.play(file, id) { mutableCrowd.update { it.copy(playingId = null) } }
            mutableCrowd.update { it.copy(playingId = crowdPreview.playingId) }
        }
    }

    fun stopCrowdPreview() {
        crowdPreview.stop()
        mutableCrowd.update { it.copy(playingId = null) }
    }

    // endregion

    /** A voice recording just made in the app goes on the voice track at the playhead. */
    fun addRecording(file: java.io.File) {
        viewModelScope.launch {
            when (val result = probe.probe(Uri.fromFile(file))) {
                is ProbeResult.Ok -> {
                    addPicked(PickTarget.Audio(TrackType.VOICE), listOf(result.media))
                    note(R.string.record_added)
                }
                is ProbeResult.Unsupported -> note(R.string.record_failed)
            }
        }
    }

    fun addPicked(target: PickTarget, media: List<MediaRef>) {
        val current = project ?: return
        if (media.isEmpty()) return
        preview.pause()
        val position = preview.positionUs.value
        when (target) {
            PickTarget.Main -> {
                // Insert after the clip under the playhead, otherwise at the end; or exactly at the
                // playhead, pushing or covering, as chosen in the timeline tools.
                val under = current.mainTrack.clips.indexOfFirst { position >= it.startUs && position < it.endUs }
                val index = if (under >= 0 && position > 0) under + 1 else null
                val pictures = media.filter { it.kind != MediaKind.AUDIO }
                val mode = timelineTools.state.value.placeMode
                if (pictures.isNotEmpty()) {
                    if (mode == com.montajpro.core.engine.PlaceMode.AFTER_CLIP || current.mainTrack.clips.isEmpty()) {
                        commit(editor.appendToMain(current, pictures, index))
                    } else {
                        commit(pro.place(current, pictures, position, mode))
                    }
                }
                val sounds = media - pictures.toSet()
                val afterPictures = project ?: return
                if (sounds.isNotEmpty()) {
                    history = history?.push(addMedia(afterPictures, sounds, position))
                    publish()
                }
            }

            is PickTarget.Audio -> {
                var cursor = position
                var working = current
                var selected: String? = null
                for (sound in media) {
                    val added = editor.addAudio(working, sound, target.type, cursor)
                    if (added is EditResult.Success) {
                        working = added.project
                        selected = added.selectedClipId
                        cursor += sound.durationUs
                    } else if (added is EditResult.Rejected) {
                        mutableState.update { it.copy(message = EditorMessage.Rejected(added.reason)) }
                    }
                }
                // All files chosen together are one undo step.
                if (working != current) commit(EditResult.Success(working, selected))
            }

            is PickTarget.Replace -> commit(editor.replace(current, target.clipId, media.first()))

            PickTarget.Overlay -> addOverlay(current, media.first(), position)

            is PickTarget.Fit -> commit(pro.fitToFill(current, target.clipId, media.first()))

            PickTarget.Multicam -> startMulticam(media.filter { it.kind == MediaKind.VIDEO })

            is PickTarget.MicSync -> media.firstOrNull()?.let { syncMicrophone(target.clipId, it) }

            PickTarget.Range -> {
                val video = media.firstOrNull { it.kind == MediaKind.VIDEO }
                if (video == null) note(R.string.range_needs_video) else mutableState.update { it.copy(rangeSource = video) }
            }
        }
        viewModelScope.launch { project?.let { checkMedia(it) } }
    }

    /** Puts the part from [inUs] to [outUs] of the picked video into the film at the playhead. */
    fun insertRange(inUs: Long, outUs: Long) {
        val current = project ?: return
        val source = state.value.rangeSource ?: return
        mutableState.update { it.copy(rangeSource = null) }
        commit(editor.insertRange(current, source, inUs, outUs, preview.positionUs.value))
    }

    fun closeRange() = mutableState.update { it.copy(rangeSource = null) }

    /** Puts a marker at the playhead, or takes away the one there. */
    fun toggleMarker() {
        val current = project ?: return
        commit(editor.toggleMarker(current, preview.positionUs.value, MARKER_REACH_US), select = false)
    }

    fun clearMarkers() {
        val current = project ?: return
        commit(editor.setMarkers(current, emptyList()), select = false)
    }

    fun setNotes(notes: String, storyboard: List<com.montajpro.core.model.StoryShot>) {
        val current = project ?: return
        commit(editor.setNotes(current, notes, storyboard), "notes", select = false)
    }

    fun setAspect(aspect: AspectRatio) {
        val current = project ?: return
        commit(editor.setAspect(current, aspect), select = false)
    }

    /** True once the project was kept as a template, false when it had no shots to keep. */
    private val mutableTemplateSaved = MutableStateFlow<Boolean?>(null)
    val templateSaved: StateFlow<Boolean?> = mutableTemplateSaved.asStateFlow()

    fun saveAsTemplate(name: String) {
        val current = project ?: return
        viewModelScope.launch {
            mutableTemplateSaved.value = templates.saveFrom(current, name.ifBlank { current.name }) != null
        }
    }

    fun clearTemplateSaved() {
        mutableTemplateSaved.value = null
    }

    fun rename(name: String) {
        val current = history ?: return
        if (name.isBlank()) return
        history = current.push(current.present.copy(name = name.trim()))
        publish()
    }

    fun setExportResolution(resolution: Resolution) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(export = it.export.copy(resolution = resolution)) }
        }
    }

    fun toggleRipple() {
        viewModelScope.launch { settingsRepository.update { it.copy(rippleEdit = !it.rippleEdit) } }
    }

    fun toggleSnapping() {
        viewModelScope.launch { settingsRepository.update { it.copy(snapping = !it.snapping) } }
    }

    // endregion

    // region panels and text

    fun openPicker(target: PickTarget) {
        preview.pause()
        mutableState.update { it.copy(pickTarget = target) }
    }

    fun closePicker() = mutableState.update { it.copy(pickTarget = null) }

    fun openPanel(panel: EditorPanel) {
        preview.pause()
        if (panel == EditorPanel.CAPTIONS) captions.refresh()
        if (panel == EditorPanel.BEAT) beat.refresh()
        if (panel == EditorPanel.PIN || panel == EditorPanel.MATTE) pin.refresh()
        if (panel == EditorPanel.AI) ai.refresh()
        if (panel == EditorPanel.CAMERA) camera.refresh()
        if (panel == EditorPanel.CHECKS) runChecks()
        if (panel == EditorPanel.LIBRARY) loadLibrary()
        if (panel == EditorPanel.VERSIONS) loadVersions()
        mutableState.update { it.copy(panel = panel) }
    }

    fun closePanel() {
        onGestureEnd()
        stopCrowdPreview()
        mutableState.update { it.copy(panel = EditorPanel.NONE, textDraft = null) }
    }

    fun newText() {
        preview.pause()
        mutableState.update {
            it.copy(
                panel = EditorPanel.TEXT,
                selectedClipId = null,
                textDraft = TextDraft(null, "", TextStyleSpec()),
                textTab = TextTab.TEXT,
            )
        }
    }

    fun editSelectedText(tab: TextTab = TextTab.TEXT) {
        val clip = state.value.selectedClipId?.let { project?.findClip(it)?.second } ?: return
        val text = clip.text ?: return
        preview.pause()
        // The caption has to be on screen to be judged.
        val position = preview.positionUs.value
        if (position < clip.startUs || position >= clip.endUs) preview.seekTo(clip.startUs + clip.durationUs / 2)
        mutableState.update {
            it.copy(
                panel = EditorPanel.TEXT,
                textDraft = TextDraft(clip.id, text, clip.textStyle ?: TextStyleSpec(), clip.motion, clip.verse != null),
                textTab = tab,
            )
        }
    }

    fun setTextTab(tab: TextTab) = mutableState.update { it.copy(textTab = tab) }

    fun setDraftText(text: String) {
        val draft = state.value.textDraft ?: return
        mutableState.update { it.copy(textDraft = draft.copy(text = text)) }
        val current = project ?: return
        val id = draft.clipId ?: return
        if (text.isNotBlank()) commit(editor.updateText(current, id, text, draft.style), "text-$id")
    }

    fun setDraftStyle(style: TextStyleSpec) {
        val draft = state.value.textDraft ?: return
        mutableState.update { it.copy(textDraft = draft.copy(style = style)) }
        val current = project ?: return
        val id = draft.clipId ?: return
        val text = current.findClip(id)?.second?.text ?: return
        commit(editor.updateText(current, id, text, style), "style-$id")
    }

    fun setDraftMotion(motion: MotionSpec) {
        val draft = state.value.textDraft ?: return
        mutableState.update { it.copy(textDraft = draft.copy(motion = motion)) }
        val current = project ?: return
        val id = draft.clipId ?: return
        val clip = current.findClip(id)?.second ?: return
        playAfterGesture = motionRange(clip.motion, motion, clip) ?: playAfterGesture
        commit(editor.setMotion(current, id, motion), "motion-$id")
    }

    fun addDraftText() {
        val draft = state.value.textDraft ?: return
        val current = project ?: return
        // A caption added at the very end would never be seen.
        val latest = (current.durationUs - 1_000_000L).coerceAtLeast(0)
        val at = preview.positionUs.value.coerceAtMost(latest)
        var result = editor.addText(current, draft.text, at, draft.style)
        if (result is EditResult.Success && !draft.motion.isStill) {
            val id = checkNotNull(result.selectedClipId)
            val moved = editor.setMotion(result.project, id, draft.motion)
            if (moved is EditResult.Success) result = EditResult.Success(moved.project, id)
        }
        // The panel stays, now editing the caption just added.
        if (result is EditResult.Success) {
            mutableState.update { it.copy(textDraft = draft.copy(clipId = result.selectedClipId)) }
        }
        commit(result)
        if (result is EditResult.Success) {
            val added = result.project.findClip(checkNotNull(result.selectedClipId))?.second ?: return
            val range = motionRange(MotionSpec(), added.motion, added)
            if (range != null) preview.playWhenShown(range) else preview.seekTo(added.startUs)
        }
    }

    fun applyCaptionStyleToAll() {
        val current = project ?: return
        val id = state.value.textDraft?.clipId ?: return
        finishApplyToAll(editor.applyCaptionStyleToAll(current, id), captions = true)
    }

    fun applyFontAndColorToAll() {
        val current = project ?: return
        val id = state.value.textDraft?.clipId ?: return
        finishApplyToAll(editor.applyFontAndColorToAll(current, id), captions = true)
    }

    /**
     * Moves, resizes and turns the caption being shown, from where it was when the fingers touched
     * it. [dx] and [dy] are fractions of the frame.
     */
    fun transformCaption(clipId: String?, base: TextStyleSpec, dx: Float, dy: Float, zoom: Float, turnDegrees: Float) {
        var x = (base.posXPermille + dx * 1000).roundToInt().coerceIn(0, 1000)
        var y = (base.posYPermille + dy * 1000).roundToInt().coerceIn(0, 1000)
        // The middle, the thirds, the safe edges and the upright angle are easy to hit.
        x = snapToGuide(x, SNAP_POSITION)
        y = snapToGuide(y, SNAP_POSITION)
        var turn = (base.rotationDegrees + turnDegrees).roundToInt().mod(360)
        if (turn > 180) turn -= 360
        if (abs(turn) <= SNAP_DEGREES) turn = 0
        val style = base.copy(
            posXPermille = x,
            posYPermille = y,
            sizePermille = (base.sizePermille * zoom).roundToInt().coerceIn(20, 250),
            rotationDegrees = turn,
        )
        if (state.value.textDraft != null) {
            setDraftStyle(style)
        } else {
            val current = project ?: return
            val text = clipId?.let { current.findClip(it)?.second?.text } ?: return
            commit(editor.updateText(current, clipId, text, style), "style-$clipId")
        }
    }

    // endregion

    // region match graphics

    override fun showStudio(page: StudioPage?) {
        preview.pause()
        if (page != null) onGestureEnd()
        mutableState.update { it.copy(studio = page) }
    }

    /** Where a new graphic starts: the playhead, but never so late that it would not be seen. */
    private fun graphicStart(current: Project): Long =
        preview.positionUs.value.coerceAtMost((current.durationUs - 1_000_000L).coerceAtLeast(0))

    override fun addGraphic(spec: GraphicSpec, durationUs: Long, edit: Boolean) {
        val current = project ?: return
        if (current.durationUs <= 0) {
            mutableState.update { it.copy(studio = null, message = EditorMessage.GraphicsNeedVideo) }
            return
        }
        preview.pause()
        val at = graphicStart(current)
        val result = editor.addGraphic(current, spec, at, durationUs)
        if (result is EditResult.Success) {
            mutableState.update {
                it.copy(
                    studio = null,
                    panel = if (edit) EditorPanel.GRAPHIC else EditorPanel.NONE,
                    textDraft = null,
                    message = EditorMessage.GraphicsAdded(1),
                )
            }
        }
        commit(result)
        if (result is EditResult.Success) {
            val end = minOf(at + durationUs, current.durationUs)
            // Its editor opens on a settled instant; otherwise it is played once, so it is seen moving.
            if (edit) preview.seekTo(at + (end - at) / 2) else preview.playWhenShown(at..end)
        }
    }

    override fun addHighlights(steps: List<HighlightStep>) {
        val current = project ?: return
        if (current.durationUs <= 0) {
            mutableState.update { it.copy(studio = null, message = EditorMessage.GraphicsNeedVideo) }
            return
        }
        if (steps.isEmpty()) return
        preview.pause()
        val at = graphicStart(current)
        val result = editor.addGraphics(current, steps.map { it.spec to it.durationUs }, at)
        if (result is EditResult.Success) {
            mutableState.update {
                it.copy(
                    studio = null,
                    panel = EditorPanel.NONE,
                    textDraft = null,
                    message = EditorMessage.GraphicsAdded(steps.size),
                )
            }
        }
        commit(result)
        if (result is EditResult.Success) preview.seekTo(at)
    }

    override fun setMatch(match: MatchIdentity) {
        val current = project ?: return
        commit(editor.setMatch(current, match), "match", select = false)
    }

    fun editSelectedGraphic() {
        val clip = state.value.selectedClipId?.let { project?.findClip(it)?.second } ?: return
        if (!clip.isGraphic) return
        preview.pause()
        // The graphic has to be on screen to be judged.
        val position = preview.positionUs.value
        if (position < clip.startUs || position >= clip.endUs) preview.seekTo(clip.startUs + clip.durationUs / 2)
        mutableState.update { it.copy(panel = EditorPanel.GRAPHIC, textDraft = null) }
    }

    private fun selectedGraphic(): Clip? =
        state.value.selectedClipId?.let { project?.findClip(it)?.second }?.takeIf { it.isGraphic }

    fun changeGraphic(spec: GraphicSpec, key: String) {
        val current = project ?: return
        val clip = selectedGraphic() ?: return
        val before = clip.graphic ?: return
        val moved = before.enter != spec.enter || before.exit != spec.exit || before.hold != spec.hold ||
            before.from != spec.from || before.speedPercent != spec.speedPercent || before.template != spec.template
        // A movement just chosen is shown once, when the finger lifts.
        if (moved) playAfterGesture = clip.startUs..minOf(clip.endUs, current.durationUs)
        commit(editor.updateGraphic(current, clip.id, spec), "$key-${clip.id}")
    }

    fun setGraphicDuration(durationUs: Long) {
        val current = project ?: return
        val clip = selectedGraphic() ?: return
        commit(editor.setGraphicDuration(current, clip.id, durationUs), "graphic-duration-${clip.id}")
    }

    fun playGraphic() {
        val current = project ?: return
        val clip = selectedGraphic() ?: return
        preview.pause()
        preview.playWhenShown(clip.startUs..minOf(clip.endUs, current.durationUs))
        refreshPreview()
    }

    /** The picture under the playhead, which the studio shows designs against. */
    suspend fun frameUnderPlayhead(): Bitmap? {
        val current = project ?: return null
        val position = preview.positionUs.value
        val clip = current.mainTrack.clips.firstOrNull { position >= it.startUs && position < it.endUs }
            ?: current.mainTrack.clips.lastOrNull()
            ?: return null
        val media = clip.media ?: return null
        val atUs = clip.sourceAt((position - clip.startUs).coerceIn(0, (clip.durationUs - 1).coerceAtLeast(0)))
        return thumbnails.load(media.uri, media.kind == MediaKind.IMAGE, atUs, STUDIO_FRAME_PX)
    }

    // endregion

    // region effects, colour, movement and transitions

    fun openLook(tab: LookTab) {
        val current = project ?: return
        val position = preview.positionUs.value
        val clips = current.mainTrack.clips
        // A selected adjustment layer is edited like a clip, though it is not on the main track.
        val layer = state.value.selectedClipId?.let(current::findClip)
            ?.takeIf { it.first.type == TrackType.ADJUST }?.second
        val clip = layer
            ?: clips.firstOrNull { it.id == state.value.selectedClipId }
            ?: clips.firstOrNull { position >= it.startUs && position < it.endUs }
            // The playhead resting at the very end still means the last clip.
            ?: clips.lastOrNull()?.takeIf { position >= it.startUs }
        if (clip == null) {
            mutableState.update { it.copy(message = EditorMessage.NoClipForLook) }
            return
        }
        preview.pause()
        if (position < clip.startUs || position >= clip.endUs) preview.seekTo(clip.startUs + clip.durationUs / 2)
        mutableState.update {
            it.copy(selectedClipId = clip.id, panel = EditorPanel.LOOK, lookTab = tab, textDraft = null)
        }
    }

    fun setLookTab(tab: LookTab) = mutableState.update { it.copy(lookTab = tab) }

    /** What the look panel does to the selected clip. */
    /** Records that a tool's first-use hint was read, so it is not shown again. */
    fun markTipSeen(name: String) {
        mutableState.update { it.copy(seenTips = (it.seenTips ?: emptySet()) + name) }
        viewModelScope.launch { settingsRepository.update { it.copy(seenTips = it.seenTips + name) } }
    }

    val lookActions: LookActions = object : LookActions {
        override fun toggleFavorite(key: String) {
            viewModelScope.launch { settingsRepository.update { it.toggleFavorite(key) } }
        }

        override fun toggleEffect(effect: VisualEffect) = onLook { project, clip ->
            val present = clip.effects.any { it.type == effect }
            editor.setEffect(project, clip.id, effect, if (present) null else DEFAULT_EFFECT_INTENSITY)
        }

        override fun dragEffect(effect: VisualEffect, intensity: Int) = onLook("effect-$effect") { project, clip ->
            val present = clip.effects.firstOrNull { it.type == effect }
            if (present == null) {
                editor.setEffect(project, clip.id, effect, intensity)
            } else {
                val changed = present.change(EffectValue.STRENGTH, intensity, playheadIn(clip))
                editor.updateEffect(project, clip.id, changed)
            }
        }

        override fun dragSettings(effect: VisualEffect, change: (ClipEffect, Long) -> ClipEffect) =
            editEffect(effect, "settings-$effect", change)

        override fun changeSettings(effect: VisualEffect, change: (ClipEffect, Long) -> ClipEffect) =
            editEffect(effect, null, change)

        override fun moveEffect(effect: VisualEffect, by: Int) =
            onLook { project, clip -> editor.moveEffect(project, clip.id, effect, by) }

        override fun savePreset(name: String) {
            val effects = selectedClip()?.effects.orEmpty().map { it.portable() }
            if (effects.isEmpty() || name.isBlank()) return
            val preset = EffectPreset(UUID.randomUUID().toString(), name.trim(), effects)
            // Saving under a name already used replaces what that name held.
            updatePresets { saved -> saved.filterNot { it.name == preset.name } + preset }
        }

        override fun applyPreset(preset: EffectPreset) =
            onLook { project, clip -> editor.replaceEffects(project, clip.id, preset.effects) }

        override fun deletePreset(preset: EffectPreset) =
            updatePresets { saved -> saved.filterNot { it.id == preset.id } }

        override fun dragTransform(change: (Clip, Long) -> Clip) = onLook("transform") { project, clip ->
            editor.setTransform(project, clip.id, change(clip, playheadIn(clip)))
        }

        override fun changeTransform(change: (Clip, Long) -> Clip) = onLook { project, clip ->
            editor.setTransform(project, clip.id, change(clip, playheadIn(clip)))
        }

        override fun seekInClip(offsetUs: Long) {
            val clip = selectedClip() ?: return
            seekTo(clip.startUs + offsetUs.coerceIn(0, clip.durationUs))
        }

        override fun clearEffects() = onLook { project, clip -> editor.clearEffects(project, clip.id) }

        override fun chooseFilter(filter: ColorFilter) = onLook { project, clip ->
            editor.setColor(project, clip.id, clip.color.copy(filter = filter, filterPercent = 100))
        }

        override fun dragColor(color: ColorSpec) =
            onLook("color") { project, clip -> editor.setColor(project, clip.id, color) }

        override fun resetColor() = onLook { project, clip ->
            editor.setColor(project, clip.id, clip.color.copy(adjustments = emptyMap(), hsl = com.montajpro.core.grade.HslMix()))
        }

        override fun autoColor() {
            val clip = selectedClip()?.takeIf { it.media != null } ?: return note(R.string.editor_frame_none)
            viewModelScope.launch {
                val stats = frameStats(clip) ?: return@launch note(R.string.look_color_failed)
                setAdjustments(clip.id, AutoColor.correct(stats))
            }
        }

        override fun matchColor() {
            val current = project ?: return
            val clip = selectedClip()?.takeIf { it.media != null } ?: return note(R.string.editor_frame_none)
            val main = current.mainTrack.clips.filter { it.media != null }
            val index = main.indexOfFirst { it.id == clip.id }
            val reference = (if (index > 0) main[index - 1] else main.getOrNull(index + 1))
                ?.takeIf { it.id != clip.id } ?: return note(R.string.look_match_none)
            viewModelScope.launch {
                val mine = frameStats(clip)
                val theirs = frameStats(reference)
                if (mine == null || theirs == null) return@launch note(R.string.look_color_failed)
                setAdjustments(clip.id, AutoColor.match(mine, theirs))
            }
        }

        override fun importLut(uri: Uri) {
            viewModelScope.launch {
                val ref = withContext(Dispatchers.IO) { LutImport.copy(context, uri) }
                if (ref == null) {
                    note(R.string.lut_bad_file)
                    return@launch
                }
                onLook { project, clip -> editor.setColor(project, clip.id, clip.color.copy(lut = ref)) }
            }
        }

        override fun chooseMotion(motion: MotionSpec) = onLook { project, clip ->
            editor.setMotion(project, clip.id, motion)
                .playingIfDone(motionRange(clip.motion, motion, clip))
        }

        override fun dragMotion(motion: MotionSpec) = onLook("motion") { project, clip ->
            playAfterGesture = motionRange(clip.motion, motion, clip) ?: playAfterGesture
            editor.setMotion(project, clip.id, motion)
        }

        override fun chooseTransition(kind: TransitionKind) = onLook { project, clip ->
            val transition = clip.transition.copy(kind = kind)
            editor.setTransition(project, clip.id, transition)
                .playingIfDone(transitionRange(transition, clip))
        }

        override fun dragTransition(transition: TransitionSpec) = onLook("transition") { project, clip ->
            playAfterGesture = transitionRange(transition, clip)
            editor.setTransition(project, clip.id, transition)
        }

        override fun applyToAll(tab: LookTab) {
            val current = project ?: return
            val id = state.value.selectedClipId ?: return
            val part = when (tab) {
                LookTab.EFFECTS -> LookPart.EFFECTS
                LookTab.FILTERS, LookTab.COLOR -> LookPart.COLOR
                LookTab.MOTION -> LookPart.MOTION
                LookTab.TRANSITION -> LookPart.TRANSITION
            }
            finishApplyToAll(editor.applyToAll(current, id, part), captions = false)
        }

        override fun gestureEnd() = onGestureEnd()
    }

    /** What the middle of [clip] looks like, read from a small copy of one frame. */
    private suspend fun frameStats(clip: Clip): FrameStats? = withContext(Dispatchers.IO) {
        runCatching {
            val media = checkNotNull(clip.media)
            val bitmap = FrameGrabber.grab(context, media, clip.sourceAt(clip.durationUs / 2)) ?: return@runCatching null
            val width = 96
            val height = (bitmap.height * width / bitmap.width.coerceAtLeast(1)).coerceAtLeast(1)
            val small = android.graphics.Bitmap.createScaledBitmap(bitmap, width, height, true)
            val pixels = IntArray(width * height)
            small.getPixels(pixels, 0, width, 0, 0, width, height)
            if (small !== bitmap) small.recycle()
            bitmap.recycle()
            AutoColor.stats(pixels, step = 1)
        }.getOrNull()
    }

    private fun setAdjustments(clipId: String, adjustments: Map<ColorAdjustment, Int>) {
        val latest = project ?: return
        val clip = latest.findClip(clipId)?.second ?: return
        preview.pause()
        commit(editor.setColor(latest, clipId, clip.color.copy(adjustments = adjustments)), select = false)
        note(R.string.look_color_done)
    }

    private fun selectedClip(): Clip? {
        val id = state.value.selectedClipId ?: return null
        return project?.findClip(id)?.second
    }

    /** The moment of [clip]'s source that the playhead is on, where its keyframes are placed. */
    private fun playheadIn(clip: Clip): Long = clip.sourceTime(preview.positionUs.value)

    private fun editEffect(effect: VisualEffect, key: String?, change: (ClipEffect, Long) -> ClipEffect) =
        onLook(key) { project, clip ->
            val present = clip.effects.firstOrNull { it.type == effect }
            if (present == null) {
                EditResult.Rejected(RejectReason.NOT_FOUND)
            } else {
                editor.updateEffect(project, clip.id, change(present, playheadIn(clip)))
            }
        }

    private fun updatePresets(change: (List<EffectPreset>) -> List<EffectPreset>) {
        viewModelScope.launch {
            try {
                presetRepository.update(change)
            } catch (e: IOException) {
                Log.e(TAG, "Could not write the presets", e)
                mutableState.update { it.copy(message = EditorMessage.SaveFailed) }
            }
        }
    }

    /** A change to the selected clip; a [key] makes a slider movement a single undo step. */
    /** Puts a whole new version of the project on the undo history and shows it. */
    private fun applyProject(updated: Project) {
        history = history?.push(updated)
        publish()
    }

    private fun note(res: Int, vararg args: Any) {
        mutableState.update { it.copy(message = EditorMessage.Note(res, args.toList())) }
    }

    private fun onLook(key: String? = null, change: (Project, Clip) -> EditResult) {
        val current = project ?: return
        val clip = state.value.selectedClipId?.let { current.findClip(it)?.second } ?: return
        preview.pause()
        commit(change(current, clip), key?.let { "$it-${clip.id}" }, select = false)
    }

    private fun EditResult.playingIfDone(range: LongRange?): EditResult {
        if (this is EditResult.Success) range?.let(preview::playWhenShown)
        return this
    }

    private fun finishApplyToAll(result: EditResult, captions: Boolean) {
        commit(result, select = false)
        // "No change" means every one already had it, which is what was asked for.
        val done = result is EditResult.Success ||
            (result as? EditResult.Rejected)?.reason == RejectReason.NO_CHANGE
        if (done) mutableState.update { it.copy(message = EditorMessage.AppliedToAll(captions)) }
    }

    /** The stretch of the film that shows what differs between [old] and [new], if anything moves. */
    private fun motionRange(old: MotionSpec, new: MotionSpec, clip: Clip): LongRange? {
        val last = clip.endUs - STOP_SHORT_US
        return when {
            new.exit != old.exit || new.exitUs != old.exitUs ->
                if (new.exit == EdgeMotion.NONE) {
                    null
                } else {
                    (clip.endUs - new.exitUs - PLAY_PAD_US).coerceAtLeast(clip.startUs)..last
                }

            new.enter != old.enter || new.enterUs != old.enterUs ->
                if (new.enter == EdgeMotion.NONE) {
                    null
                } else {
                    clip.startUs..minOf(last, clip.startUs + new.enterUs + PLAY_PAD_US)
                }

            new.loop != old.loop || new.loopPercent != old.loopPercent ->
                if (new.loop == LoopMotion.NONE) null else clip.startUs..minOf(last, clip.startUs + PLAY_LOOP_US)

            else -> null
        }
    }

    private fun transitionRange(transition: TransitionSpec, clip: Clip): LongRange? {
        if (transition.kind == TransitionKind.NONE) return null
        // A mixing change plays on the start of the clip, after the last moments of the one before,
        // which must be seen for their picture to be held. The others straddle the cut.
        val half = transition.durationUs / 2
        val before = if (transition.kind.mixes) PLAY_PAD_US else half + PLAY_PAD_US
        val after = if (transition.kind.mixes) transition.durationUs + PLAY_PAD_US else half + PLAY_PAD_US
        return (clip.startUs - before).coerceAtLeast(0)..minOf(clip.endUs - STOP_SHORT_US, clip.startUs + after)
    }

    // endregion

    // region subtitles

    fun importSubtitles(uri: Uri) {
        viewModelScope.launch {
            try {
                val content = withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openInputStream(uri) ?: error("Cannot open $uri")
                    stream.use { input ->
                        input.bufferedReader().use { reader ->
                            val buffer = CharArray(MAX_SRT_CHARS)
                            var total = 0
                            while (total < buffer.size) {
                                val read = reader.read(buffer, total, buffer.size - total)
                                if (read < 0) break
                                total += read
                            }
                            String(buffer, 0, total)
                        }
                    }
                }
                val current = project ?: return@launch
                val (updated, count) = subtitles.import(current, content)
                if (count == 0) {
                    mutableState.update { it.copy(message = EditorMessage.SubtitlesFailed) }
                } else {
                    history = history?.push(updated)
                    publish()
                    mutableState.update { it.copy(message = EditorMessage.SubtitlesImported(count)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Subtitle import failed", e)
                mutableState.update { it.copy(message = EditorMessage.SubtitlesFailed) }
            }
        }
    }

    fun exportSubtitles(uri: Uri) {
        viewModelScope.launch {
            val current = project ?: return@launch
            val content = subtitles.export(current)
            val message = if (content.isBlank()) {
                EditorMessage.NoCaptions
            } else {
                try {
                    withContext(Dispatchers.IO) {
                        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: error("Cannot open $uri")
                        stream.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                    }
                    EditorMessage.SubtitlesExported
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Subtitle export failed", e)
                    EditorMessage.SubtitlesFailed
                }
            }
            mutableState.update { it.copy(message = message) }
        }
    }

    fun dismissMessage() = mutableState.update { it.copy(message = null) }

    // endregion

    private fun loadWaveforms(target: Project) {
        val wanted = target.tracks.filter { it.type.isAudio }.flatMap { it.clips }.mapNotNull { it.media?.uri }
        for (uri in wanted) {
            if (!requestedWaveforms.add(uri)) continue
            viewModelScope.launch {
                val peaks = waveformExtractor.peaks(uri) ?: return@launch
                mutableWaveforms.update { it + (uri to peaks) }
            }
        }
    }

    private companion object {
        const val TAG = "Editor"
        const val MAX_SRT_CHARS = 512 * 1024
        const val SNAP_POSITION = 12
        const val MARKER_REACH_US = 150_000L
        const val SNAP_DEGREES = 4
        const val DUCK_PERCENT = 70
    }
}
