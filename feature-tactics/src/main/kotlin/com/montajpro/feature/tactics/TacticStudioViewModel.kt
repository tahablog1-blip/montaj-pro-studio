@file:androidx.annotation.OptIn(
    androidx.media3.common.util.UnstableApi::class,
    androidx.media3.common.util.ExperimentalApi::class,
)

package com.montajpro.feature.tactics

import android.content.Context
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.montajpro.ai.PlayerTrackingEngine
import com.montajpro.core.codec.ProjectFormatException
import com.montajpro.core.domain.ProjectRepository
import com.montajpro.core.domain.SettingsRepository
import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.History
import com.montajpro.core.engine.RejectReason
import com.montajpro.core.engine.TimelineEditor
import com.montajpro.core.export.ExportMath
import com.montajpro.core.export.FrameSize
import com.montajpro.core.model.Clip
import com.montajpro.core.model.MIN_CLIP_US
import com.montajpro.core.model.Project
import com.montajpro.core.model.Track
import com.montajpro.core.model.TrackType
import com.montajpro.core.render.RenderPlanner
import com.montajpro.core.render.TacticCue
import com.montajpro.core.tactics.Placement
import com.montajpro.core.tactics.TacticEditing
import com.montajpro.core.tactics.TacticEngine
import com.montajpro.core.tactics.TacticHandle
import com.montajpro.core.tactics.TacticSpec
import com.montajpro.core.tactics.TacticTool
import com.montajpro.core.tactics.between
import com.montajpro.core.tactics.placement
import com.montajpro.core.tactics.through
import com.montajpro.core.time.TimeFormat
import com.montajpro.core.tracking.FollowOutcome
import com.montajpro.core.tracking.FollowTarget
import com.montajpro.core.tracking.Place
import com.montajpro.core.tracking.TrackBinding
import com.montajpro.core.tracking.TrackEnd
import com.montajpro.feature.editor.PreviewController
import com.montajpro.feature.editor.ProjectSaver
import com.montajpro.rendering.CompositionFactory
import com.montajpro.rendering.GraphicRenderer
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlin.math.hypot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Navigation arguments: the project, and optionally where to start and what to select. */
const val TACTICS_PROJECT_ARG = "projectId"
const val TACTICS_AT_ARG = "at"
const val TACTICS_ELEMENT_ARG = "element"

/** How long a new element stays on screen, when the film has room for that. */
private const val NEW_ELEMENT_US = 4_000_000L
private const val SHORTEST_NEW_US = 1_000_000L
private const val AUTOSAVE_INTERVAL_MS = 10_000L
private const val PREVIEW_DEBOUNCE_MS = 120L
private const val FRAME_RATE = 30
private const val FRAME_US = 1_000_000L / FRAME_RATE

/** Fewer looks than this are no run worth keeping: he was lost as soon as he was found. */
private const val FEWEST_POINTS = 4

enum class StudioTab { SHAPE, MOTION, TIME }

enum class StudioMessage { LOCKED, SAVE_FAILED }

/** Following a player, from choosing him to the end of the run. */
sealed interface Following {
    /** Waiting for a touch on the player. Without an [elementId] a new ring is made for him. */
    data class Picking(val elementId: String?) : Following

    data class Working(val progress: Float = 0f, val stopping: Boolean = false) : Following
}

enum class FollowProblem { NO_VIDEO, NOBODY, UNREADABLE, LOST_AT_ONCE, FAILED }

/** What the last attempt at following came to, shown until put away. */
sealed interface FollowNote {
    data class Problem(val problem: FollowProblem) : FollowNote

    /** Times are the film's. [doubts] are stretches to look at before trusting them. */
    data class Done(val end: TrackEnd, val fromUs: Long, val untilUs: Long, val doubts: List<LongRange>) : FollowNote
}

/** One element and the layer it is on, as the list of elements shows it. */
data class StudioElement(val clip: Clip, val track: Track) {
    val spec: TacticSpec get() = checkNotNull(clip.tactic)
}

data class StudioUiState(
    val loading: Boolean = true,
    val failed: Boolean = false,
    val project: Project? = null,
    val frame: FrameSize = FrameSize(540, 960),
    /** Every element, the topmost last. */
    val elements: List<StudioElement> = emptyList(),
    /** What the finished film shows, bottom up: hidden layers and what lies past the end left out. */
    val cues: List<TacticCue> = emptyList(),
    val selectedId: String? = null,
    val armed: TacticTool? = null,
    /** Points touched so far for a tool made of several. */
    val points: List<Float> = emptyList(),
    /** What a stroke in progress would add. */
    val stroke: TacticSpec? = null,
    val tab: StudioTab = StudioTab.SHAPE,
    val listOpen: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val unsaved: Boolean = false,
    val message: StudioMessage? = null,
    val following: Following? = null,
    val followNote: FollowNote? = null,
) {
    val selected: StudioElement? get() = elements.firstOrNull { it.clip.id == selectedId }
}

/** What the finger that is down on the picture is doing. */
private sealed interface Touch {
    val x: Float
    val y: Float

    data class Draw(val tool: TacticTool, override val x: Float, override val y: Float) : Touch

    data class Place(override val x: Float, override val y: Float) : Touch

    data class Handle(val id: String, val handle: TacticHandle, val base: TacticSpec, val atUs: Long,
        override val x: Float, override val y: Float) : Touch

    /** Pointing at a player to follow. */
    data class Pick(override val x: Float, override val y: Float) : Touch

    /** [tapId] is what a touch without movement selects. */
    data class Move(val id: String?, val base: TacticSpec?, val atUs: Long, val tapId: String?,
        override val x: Float, override val y: Float) : Touch
}

@HiltViewModel
class TacticStudioViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val projects: ProjectRepository,
    private val settings: SettingsRepository,
    private val editor: TimelineEditor,
    private val saver: ProjectSaver,
    private val tracking: PlayerTrackingEngine,
    val renderer: GraphicRenderer,
    compositions: CompositionFactory,
    @ApplicationContext context: Context,
) : ViewModel() {

    private val projectId: String = checkNotNull(savedState[TACTICS_PROJECT_ARG])
    private var startAtUs: Long? = savedState.get<Long>(TACTICS_AT_ARG)?.takeIf { it > 0 }
    private val openElement: String? = savedState.get<String>(TACTICS_ELEMENT_ARG)?.takeIf { it.isNotBlank() }

    val preview = PreviewController(context, compositions, viewModelScope)

    private val mutableState = MutableStateFlow(StudioUiState())
    val state: StateFlow<StudioUiState> = mutableState.asStateFlow()

    private var history: History<Project>? = null
    private var savedProject: Project? = null
    private var previewShortSide = 540
    private var previewJob: Job? = null
    private var visible = true
    private var touch: Touch? = null
    private var followJob: Job? = null

    /** Read by the thread that follows. */
    @Volatile
    private var stopRequested = false

    private val working: Boolean get() = state.value.following is Following.Working

    /** The words a new element starts with, given by the screen in the language it shows. */
    private var newText = ""

    private val project: Project? get() = history?.present

    init {
        viewModelScope.launch {
            try {
                previewShortSide = settings.settings.first().previewQuality.shortSide
                val loaded = projects.load(projectId)
                if (loaded == null) {
                    mutableState.update { it.copy(loading = false, failed = true) }
                    return@launch
                }
                history = History(loaded)
                savedProject = loaded
                mutableState.update { it.copy(loading = false) }
                val element = openElement?.let { loaded.findClip(it)?.second }?.takeIf { it.isTactic }
                // The picture opens where the element can be seen.
                if (element != null && (startAtUs ?: 0) !in element.startUs until element.endUs) {
                    startAtUs = element.startUs
                }
                publish()
                element?.let { select(it.id) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProjectFormatException) {
                Log.e(TAG, "Project $projectId is damaged", e)
                mutableState.update { it.copy(loading = false, failed = true) }
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(AUTOSAVE_INTERVAL_MS)
                save()
            }
        }
    }

    // region saving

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
            mutableState.update { it.copy(message = StudioMessage.SAVE_FAILED) }
        }
    }

    fun onStart() {
        visible = true
        refreshPreview()
    }

    /** Saves, and frees the decoders for the editor, the export or another app. */
    fun onStop() {
        visible = false
        previewJob?.cancel()
        preview.release()
        val current = project ?: return
        if (current == savedProject) return
        val write = saver.save(current)
        viewModelScope.launch { onSaved(current, write.await()) }
    }

    override fun onCleared() = onStop()

    // endregion

    // region state and history

    private fun publish() {
        val current = history ?: return
        val present = current.present
        val elements = present.tracks
            .filter { it.type == TrackType.TACTIC }
            .flatMap { track -> track.clips.filter { it.tactic != null }.map { StudioElement(it, track) } }
        val plan = RenderPlanner.plan(present)
        mutableState.update { state ->
            state.copy(
                project = present,
                frame = ExportMath.frameSize(present, previewShortSide),
                elements = elements,
                cues = plan?.tactics.orEmpty(),
                selectedId = state.selectedId?.takeIf { id -> elements.any { it.clip.id == id } },
                canUndo = current.canUndo,
                canRedo = current.canRedo,
                unsaved = present != savedProject,
            )
        }
        refreshPreview()
    }

    /**
     * The player shows the film without the tactical drawing, which the screen draws on top as it
     * changes. Editing an element therefore never rebuilds the player.
     */
    private fun refreshPreview() {
        val current = project ?: return
        if (!visible) return
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            delay(PREVIEW_DEBOUNCE_MS)
            val size = ExportMath.frameSize(current, previewShortSide)
            preview.show(RenderPlanner.plan(current)?.copy(tactics = emptyList()), size)
            startAtUs?.let {
                startAtUs = null
                preview.seekTo(it)
            }
        }
    }

    private fun commit(result: EditResult, coalesceKey: String? = null): Boolean {
        val current = history ?: return false
        return when (result) {
            is EditResult.Success -> {
                history = current.push(result.project, coalesceKey)
                publish()
                true
            }

            is EditResult.Rejected -> {
                if (result.reason == RejectReason.TRACK_LOCKED) {
                    mutableState.update { it.copy(message = StudioMessage.LOCKED) }
                }
                false
            }
        }
    }

    /** Ends a slider drag or a finger movement, so that the next one is its own step to undo. */
    fun gestureEnd() {
        var current = history?.seal() ?: return
        if (current.past.lastOrNull() == current.present) current = current.copy(past = current.past.dropLast(1))
        history = current
        publish()
    }

    fun undo() {
        if (working) return
        preview.pause()
        history = history?.undo()
        publish()
    }

    fun redo() {
        if (working) return
        preview.pause()
        history = history?.redo()
        publish()
    }

    fun dismissMessage() = mutableState.update { it.copy(message = null) }

    // endregion

    // region playback

    fun togglePlay() {
        if (working) return
        if (preview.isPlaying.value) {
            preview.pause()
        } else {
            disarm()
            cancelFollowing()
            preview.play()
        }
    }

    fun seekTo(positionUs: Long) {
        preview.pause()
        preview.seekTo(positionUs)
    }

    fun stepFrame(forward: Boolean) = seekTo(TimeFormat.stepFrame(preview.positionUs.value, FRAME_RATE, forward))

    // endregion

    // region choosing and placing

    fun arm(tool: TacticTool, text: String) {
        preview.pause()
        newText = text
        mutableState.update {
            val armed = tool.takeUnless { chosen -> chosen == it.armed }
            it.copy(armed = armed, points = emptyList(), stroke = null, selectedId = null, listOpen = false,
                following = null, followNote = null)
        }
    }

    fun disarm() = mutableState.update { it.copy(armed = null, points = emptyList(), stroke = null) }

    fun removeLastPoint() = mutableState.update { it.copy(points = it.points.dropLast(2)) }

    fun finishPoints() {
        val current = state.value
        val tool = current.armed ?: return
        val spec = tool.through(current.points, current.frame.width, current.frame.height) ?: return
        add(spec)
    }

    private fun add(spec: TacticSpec) {
        val current = project ?: return
        val total = current.durationUs
        if (total <= 0) return
        val position = preview.positionUs.value
        val at = position.coerceIn(0, (total - SHORTEST_NEW_US).coerceAtLeast(0))
        val length = (total - at).coerceIn(SHORTEST_NEW_US, NEW_ELEMENT_US)
        val result = editor.addTactic(current, spec, at, length)
        if (commit(result) && result is EditResult.Success) {
            mutableState.update {
                it.copy(armed = null, points = emptyList(), stroke = null, selectedId = result.selectedClipId,
                    tab = StudioTab.SHAPE)
            }
            // At the very end of the film nothing is on screen; step back onto the new element.
            val end = minOf(at + length, total)
            if (position >= end) seekTo((end - FRAME_US).coerceAtLeast(at))
        }
    }

    /** Selects an element and, if it is not on screen now, goes to where it is. */
    fun select(id: String?) {
        if (working) return
        mutableState.update {
            it.copy(selectedId = id, armed = null, points = emptyList(), stroke = null, listOpen = false,
                following = null)
        }
        val clip = id?.let { project?.findClip(it)?.second } ?: return
        if (localUs(clip) == null) seekTo(clip.startUs)
    }

    fun openList(open: Boolean) {
        if (working) return
        mutableState.update { it.copy(listOpen = open, armed = null, points = emptyList(), following = null) }
    }

    fun setTab(tab: StudioTab) = mutableState.update { it.copy(tab = tab) }

    /** The playhead measured from the start of [clip], or null while the clip is not on screen. */
    fun localUs(clip: Clip, positionUs: Long = preview.positionUs.value): Long? =
        if (positionUs >= clip.startUs && positionUs < clip.endUs) positionUs - clip.startUs else null

    // endregion

    // region touching the picture

    /**
     * A finger went down at [x], [y] (parts of the frame). [reachX] and [reachY] are how far a
     * finger reaches in the same terms, and [slop] the same in design units.
     */
    fun touchStart(x: Float, y: Float, reachX: Float, reachY: Float, slop: Float) {
        if (working) {
            touch = null
            return
        }
        preview.pause()
        val current = state.value
        if (current.following is Following.Picking) {
            touch = Touch.Pick(x, y)
            return
        }
        val armed = current.armed
        if (armed != null) {
            touch = if (armed.placement == Placement.DRAG) Touch.Draw(armed, x, y) else Touch.Place(x, y)
            return
        }
        val position = preview.positionUs.value
        val frame = current.frame
        val picked = TacticEditing.pick(current.cues, position, x, y, frame.width, frame.height, slop)
        val selected = current.selected
        val local = selected?.let { localUs(it.clip, position) }
        if (selected != null && local != null && !selected.track.muted && !selected.track.locked) {
            val handle = TacticEditing.handles(selected.spec, local, frame.width, frame.height)
                .map { it to hypot((it.x - x) / reachX, (it.y - y) / reachY) }
                .filter { it.second <= 1f }
                .minByOrNull { it.second }?.first
            if (handle != null) {
                touch = Touch.Handle(selected.clip.id, handle, selected.spec, local, x, y)
                return
            }
            if (TacticEditing.hit(selected.spec, local, x, y, frame.width, frame.height, slop)) {
                touch = Touch.Move(selected.clip.id, selected.spec, local, picked, x, y)
                return
            }
        }
        val element = current.elements.firstOrNull { it.clip.id == picked }
        touch = if (element != null && !element.track.locked) {
            Touch.Move(element.clip.id, element.spec, localUs(element.clip, position) ?: 0, picked, x, y)
        } else {
            Touch.Move(null, null, 0, picked, x, y)
        }
    }

    fun touchDrag(x: Float, y: Float) {
        val frame = state.value.frame
        when (val now = touch) {
            is Touch.Draw -> mutableState.update {
                it.copy(stroke = now.tool.between(now.x, now.y, x, y, frame.width, frame.height)?.worded())
            }

            is Touch.Handle -> change(now.id, "touch-${now.id}") {
                TacticEditing.drag(now.base, now.handle, x, y, now.atUs, frame.width, frame.height)
            }

            is Touch.Move -> if (now.id != null && now.base != null) {
                mutableState.update { it.copy(selectedId = now.id, listOpen = false) }
                change(now.id, "touch-${now.id}") {
                    TacticEditing.moveBy(now.base, x - now.x, y - now.y, now.atUs)
                }
            }

            is Touch.Place, is Touch.Pick, null -> Unit
        }
    }

    /** The finger was lifted. [moved] is false for a touch that stayed in place. */
    fun touchEnd(moved: Boolean) {
        val now = touch ?: return
        touch = null
        val current = state.value
        val frame = current.frame
        when (now) {
            // A finger that slid a little still means the player it came down on.
            is Touch.Pick -> follow(now.x, now.y)

            is Touch.Draw -> {
                val spec = current.stroke
                    ?: now.tool.create(now.x, now.y, frame.width, frame.height).worded()
                add(spec)
            }

            is Touch.Place -> {
                val tool = current.armed ?: return
                if (tool.placement == Placement.TAP) {
                    add(tool.create(now.x, now.y, frame.width, frame.height).worded())
                } else if (current.points.size / 2 < tool.kind.maxPoints) {
                    mutableState.update { it.copy(points = it.points + listOf(now.x, now.y)) }
                }
            }

            is Touch.Handle -> gestureEnd()

            is Touch.Move -> if (moved) {
                gestureEnd()
            } else {
                mutableState.update { it.copy(selectedId = now.tapId, listOpen = false) }
            }
        }
    }

    /** A second finger or the system took the touch away. */
    fun touchCancel() {
        touch = null
        mutableState.update { it.copy(stroke = null) }
        gestureEnd()
    }

    private fun TacticSpec.worded(): TacticSpec =
        if (kind == com.montajpro.core.tactics.TacticKind.LABEL && text.isBlank()) copy(text = newText) else this

    // endregion

    // region following a player

    /** Asks for a touch on a player: the element [elementId] goes with him, or else a new ring. */
    fun startFollowing(elementId: String?) {
        if (working) return
        preview.pause()
        val current = project ?: return
        val element = state.value.elements.firstOrNull { it.clip.id == elementId }
        if (element?.track?.locked == true) {
            mutableState.update { it.copy(message = StudioMessage.LOCKED) }
            return
        }
        if (followTarget(current) == null) {
            mutableState.update { it.copy(followNote = FollowNote.Problem(FollowProblem.NO_VIDEO)) }
            return
        }
        mutableState.update {
            it.copy(following = Following.Picking(element?.clip?.id), followNote = null, armed = null,
                points = emptyList(), stroke = null, listOpen = false)
        }
    }

    /** Ends the run where it is, keeping what has been followed. */
    fun stopFollowing() {
        stopRequested = true
        mutableState.update { state ->
            val now = state.following as? Following.Working ?: return@update state
            state.copy(following = now.copy(stopping = true))
        }
    }

    /** Leaves following, throwing away a run that is under way. */
    fun cancelFollowing() {
        followJob?.cancel()
        followJob = null
        mutableState.update { it.copy(following = null) }
    }

    fun dismissFollowNote() = mutableState.update { it.copy(followNote = null) }

    private fun followTarget(current: Project): FollowTarget? {
        val plan = RenderPlanner.plan(current) ?: return null
        return FollowTarget.at(plan, ExportMath.frameSize(current, previewShortSide), preview.positionUs.value)
    }

    private fun follow(x: Float, y: Float) {
        val picking = state.value.following as? Following.Picking ?: return
        val current = project ?: return
        val target = followTarget(current)
        if (target == null) {
            mutableState.update { it.copy(following = null, followNote = FollowNote.Problem(FollowProblem.NO_VIDEO)) }
            return
        }
        preview.pause()
        stopRequested = false
        mutableState.update { it.copy(following = Following.Working(), followNote = null) }
        followJob = viewModelScope.launch {
            val outcome = try {
                tracking.follow(target, Place(x, y), { stopRequested }, ::followed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not follow the player", e)
                null
            } catch (e: LinkageError) {
                // The model's engine has no code for this kind of processor.
                Log.e(TAG, "Could not load the detector", e)
                null
            }
            when (outcome) {
                null -> notFollowed(FollowProblem.FAILED, null)
                FollowOutcome.Unreadable -> notFollowed(FollowProblem.UNREADABLE, null)
                FollowOutcome.NobodyThere -> notFollowed(FollowProblem.NOBODY, picking)
                is FollowOutcome.Followed -> if (outcome.points.size < FEWEST_POINTS && !stopRequested) {
                    notFollowed(FollowProblem.LOST_AT_ONCE, picking)
                } else {
                    hang(picking.elementId, outcome, x, y)
                }
            }
        }
    }

    private fun followed(progress: Float) = mutableState.update { state ->
        val now = state.following as? Following.Working ?: return@update state
        state.copy(following = now.copy(progress = progress))
    }

    /** [again] keeps waiting for a better touch. */
    private fun notFollowed(problem: FollowProblem, again: Following.Picking?) =
        mutableState.update { it.copy(following = again, followNote = FollowNote.Problem(problem)) }

    /** Puts what was followed into the project, as one step that one undo takes back. */
    private fun hang(elementId: String?, run: FollowOutcome.Followed, x: Float, y: Float) {
        val current = project ?: return
        val frame = state.value.frame
        var base = current
        var id = elementId
        var size: Int? = null
        if (id == null) {
            val ring = TacticTool.PLAYER_RING.create(x, y, frame.width, frame.height)
            val added = editor.addTactic(base, ring, run.points.first().filmUs, NEW_ELEMENT_US)
            if (added !is EditResult.Success) return notFollowed(FollowProblem.FAILED, null)
            base = added.project
            id = added.selectedClipId ?: return notFollowed(FollowProblem.FAILED, null)
            size = TrackBinding.ringSize(run.points, frame.width, frame.height)
        }
        val result = editor.followPlayer(base, id, run.points, run.stepUs, size)
        if (result !is EditResult.Success || !commit(result)) {
            return notFollowed(FollowProblem.FAILED, null)
        }
        val first = run.points.first().filmUs
        mutableState.update {
            it.copy(
                following = null,
                followNote = FollowNote.Done(run.end, first, run.points.last().filmUs, run.doubts),
                selectedId = result.selectedClipId,
                tab = StudioTab.SHAPE,
            )
        }
        // Back to where he was pointed at, ready to be played and checked.
        seekTo(first)
    }

    // endregion

    // region changing the selected element

    private fun change(id: String, coalesceKey: String?, transform: (TacticSpec) -> TacticSpec) {
        val current = project ?: return
        val spec = current.findClip(id)?.second?.tactic ?: return
        commit(editor.updateTactic(current, id, transform(spec)), coalesceKey)
    }

    /** Changes the selected element. Give a [key] for a value that is being slid, and end it after. */
    fun update(key: String? = null, transform: (TacticSpec) -> TacticSpec) {
        val id = state.value.selectedId ?: return
        preview.pause()
        change(id, key?.let { "$it-$id" }, transform)
    }

    private fun selectedClip(): Clip? = state.value.selected?.clip

    /** Where in the element a change at the playhead applies: the nearest of its own moments. */
    private fun momentIn(clip: Clip): Long =
        (preview.positionUs.value - clip.startUs).coerceIn(0, (clip.durationUs - 1).coerceAtLeast(0))

    fun addPoint() {
        val clip = selectedClip() ?: return
        val frame = state.value.frame
        update { TacticEditing.addPoint(it, momentIn(clip), frame.width, frame.height) }
    }

    fun removePoint() = update { TacticEditing.removePoint(it, it.pointCount - 1) }

    fun setStart(startUs: Long, sliding: Boolean) {
        val current = project ?: return
        val clip = selectedClip() ?: return
        val latest = (current.durationUs - MIN_CLIP_US).coerceAtLeast(0)
        commit(editor.moveClip(current, clip.id, startUs.coerceIn(0, latest)), if (sliding) "start-${clip.id}" else null)
    }

    fun setLength(lengthUs: Long, sliding: Boolean) {
        val current = project ?: return
        val clip = selectedClip() ?: return
        commit(
            editor.trimEnd(current, clip.id, lengthUs - clip.durationUs),
            if (sliding) "length-${clip.id}" else null,
        )
    }

    fun startHere() = setStart(preview.positionUs.value, sliding = false)

    fun endHere() {
        val clip = selectedClip() ?: return
        val length = preview.positionUs.value - clip.startUs
        if (length >= MIN_CLIP_US) setLength(length, sliding = false)
    }

    fun addKey() {
        val clip = selectedClip() ?: return
        update { TacticEditing.addKey(it, momentIn(clip)) }
    }

    fun removeKey() {
        val clip = selectedClip() ?: return
        update { TacticEditing.removeKey(it, momentIn(clip)) }
    }

    fun clearKeys() {
        val clip = selectedClip() ?: return
        update { TacticEditing.clearKeys(it, momentIn(clip)) }
    }

    fun goToKey(forward: Boolean) {
        val element = state.value.selected ?: return
        val here = preview.positionUs.value - element.clip.startUs
        val times = element.spec.keys.map { it.atUs }.filter { it >= 0 && it < element.clip.durationUs }
        val next = if (forward) {
            times.firstOrNull { it > here + FRAME_US / 2 }
        } else {
            times.lastOrNull { it < here - FRAME_US / 2 }
        } ?: return
        seekTo(element.clip.startUs + next)
    }

    // endregion

    // region layers

    fun toggleHidden(element: StudioElement) {
        val current = project ?: return
        commit(editor.setTrackMuted(current, element.track.id, !element.track.muted))
    }

    fun toggleLocked(element: StudioElement) {
        val current = project ?: return
        commit(editor.setTrackLocked(current, element.track.id, !element.track.locked))
    }

    fun moveLayer(element: StudioElement, up: Boolean) {
        val current = project ?: return
        commit(editor.moveTacticLayer(current, element.track.id, if (up) 1 else -1))
    }

    fun delete(element: StudioElement) {
        val current = project ?: return
        preview.pause()
        commit(editor.delete(current, element.clip.id))
    }

    fun duplicate(element: StudioElement) {
        val current = project ?: return
        preview.pause()
        val result = editor.duplicate(current, element.clip.id)
        if (commit(result) && result is EditResult.Success) {
            mutableState.update { it.copy(selectedId = result.selectedClipId) }
        }
    }

    // endregion

    /** How many design units a length of [pixels] is on a picture shown [shortSidePx] across. */
    fun designUnits(pixels: Float, shortSidePx: Float): Float {
        val frame = state.value.frame
        val (width, height) = TacticEngine.designSize(frame.width, frame.height)
        return if (shortSidePx > 0f) pixels * minOf(width, height) / shortSidePx else 0f
    }

    private companion object {
        const val TAG = "TacticStudio"
    }
}
