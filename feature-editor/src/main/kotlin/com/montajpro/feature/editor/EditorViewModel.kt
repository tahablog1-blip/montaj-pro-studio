package com.montajpro.feature.editor

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.montajpro.audio.WaveformExtractor
import com.montajpro.core.codec.ProjectFormatException
import com.montajpro.core.domain.AddMedia
import com.montajpro.core.domain.AppSettings
import com.montajpro.core.domain.ProjectRepository
import com.montajpro.core.domain.SettingsRepository
import com.montajpro.core.domain.SubtitleExchange
import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.History
import com.montajpro.core.engine.RejectReason
import com.montajpro.core.engine.Snapping
import com.montajpro.core.engine.TimelineEditor
import com.montajpro.core.export.ExportMath
import com.montajpro.core.export.Resolution
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.Clip
import com.montajpro.core.model.MAIN_TRACK_ID
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.Project
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.render.RenderPlanner
import com.montajpro.core.time.TimeFormat
import com.montajpro.feature.timeline.TimelineActions
import com.montajpro.media.MediaProbe
import com.montajpro.media.ThumbnailLoader
import com.montajpro.rendering.CompositionFactory
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val AUTOSAVE_INTERVAL_MS = 10_000L
private const val PREVIEW_DEBOUNCE_MS = 120L
private const val STEP_FRAME_RATE = 30

/** Navigation argument holding the project id. */
const val PROJECT_ID_ARG = "projectId"

@HiltViewModel
class EditorViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val projects: ProjectRepository,
    private val settingsRepository: SettingsRepository,
    private val editor: TimelineEditor,
    private val addMedia: AddMedia,
    private val subtitles: SubtitleExchange,
    private val saver: ProjectSaver,
    private val probe: MediaProbe,
    val thumbnails: ThumbnailLoader,
    compositions: CompositionFactory,
    @ApplicationContext private val context: Context,
) : ViewModel(), TimelineActions {

    private val projectId: String = checkNotNull(savedState[PROJECT_ID_ARG])

    private val mutableState = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = mutableState.asStateFlow()

    private val mutableWaveforms = MutableStateFlow<Map<String, ByteArray>>(emptyMap())
    val waveforms: StateFlow<Map<String, ByteArray>> = mutableWaveforms.asStateFlow()

    val preview = PreviewController(context, compositions, viewModelScope)

    private val waveformExtractor = WaveformExtractor(context)
    private val requestedWaveforms = mutableSetOf<String>()

    private var history: History<Project>? = null
    private var savedProject: Project? = null
    private var settings = AppSettings()
    private var previewJob: Job? = null
    private var visible = true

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

    fun onStart() {
        visible = true
        refreshPreview()
    }

    /** Saves, and frees the decoders so that an export or another app can use them. */
    fun onStop() {
        visible = false
        previewJob?.cancel()
        preview.release()
        val current = project ?: return
        if (current == savedProject) return
        // The write runs in the saver's own scope, so it finishes even if this screen is destroyed.
        val write = saver.save(current)
        viewModelScope.launch { onSaved(current, write.await()) }
    }

    override fun onCleared() = onStop()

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
                draft.copy(text = clip.text.orEmpty(), style = clip.textStyle ?: TextStyleSpec())
            }
            val panel = when {
                state.panel == EditorPanel.TEXT && draft == null -> EditorPanel.NONE
                state.panel == EditorPanel.VOLUME && selected == null -> EditorPanel.NONE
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
            }

            is EditResult.Rejected -> if (result.reason != RejectReason.NO_CHANGE) {
                mutableState.update { it.copy(message = EditorMessage.Rejected(result.reason)) }
            }
        }
    }

    fun undo() {
        preview.pause()
        history = history?.undo()
        publish()
    }

    fun redo() {
        preview.pause()
        history = history?.redo()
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
    }

    override fun onToggleMute(trackId: String) {
        val current = project ?: return
        val track = current.tracks.firstOrNull { it.id == trackId } ?: return
        commit(editor.setTrackMuted(current, trackId, !track.muted), select = false)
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

    fun setFades(fadeInUs: Long, fadeOutUs: Long) {
        val current = project ?: return
        val id = state.value.selectedClipId ?: return
        commit(editor.setFades(current, id, fadeInUs, fadeOutUs), "fades-$id")
    }

    fun addPicked(target: PickTarget, media: List<MediaRef>) {
        val current = project ?: return
        if (media.isEmpty()) return
        preview.pause()
        val position = preview.positionUs.value
        when (target) {
            PickTarget.Main -> {
                // Insert after the clip under the playhead, otherwise at the end.
                val under = current.mainTrack.clips.indexOfFirst { position >= it.startUs && position < it.endUs }
                val index = if (under >= 0 && position > 0) under + 1 else null
                val pictures = media.filter { it.kind != MediaKind.AUDIO }
                if (pictures.isNotEmpty()) commit(editor.appendToMain(current, pictures, index))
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
        }
        viewModelScope.launch { project?.let { checkMedia(it) } }
    }

    fun setAspect(aspect: AspectRatio) {
        val current = project ?: return
        commit(editor.setAspect(current, aspect), select = false)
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
        mutableState.update { it.copy(panel = panel) }
    }

    fun closePanel() {
        onGestureEnd()
        mutableState.update { it.copy(panel = EditorPanel.NONE, textDraft = null) }
    }

    fun newText() {
        preview.pause()
        mutableState.update {
            it.copy(panel = EditorPanel.TEXT, selectedClipId = null, textDraft = TextDraft(null, "", TextStyleSpec()))
        }
    }

    fun editSelectedText() {
        val clip = state.value.selectedClipId?.let { project?.findClip(it)?.second } ?: return
        val text = clip.text ?: return
        preview.pause()
        mutableState.update {
            it.copy(panel = EditorPanel.TEXT, textDraft = TextDraft(clip.id, text, clip.textStyle ?: TextStyleSpec()))
        }
    }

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

    fun addDraftText() {
        val draft = state.value.textDraft ?: return
        val current = project ?: return
        // A caption added at the very end would never be seen.
        val latest = (current.durationUs - 1_000_000L).coerceAtLeast(0)
        val at = preview.positionUs.value.coerceAtMost(latest)
        val result = editor.addText(current, draft.text, at, draft.style)
        mutableState.update { it.copy(panel = EditorPanel.NONE, textDraft = null) }
        commit(result)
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
    }
}
