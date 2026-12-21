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
import com.montajpro.core.tactics.TacticShot
import com.montajpro.core.tactics.TacticHandle
import com.montajpro.core.tactics.TacticSpec
import com.montajpro.core.tactics.TacticTool
import com.montajpro.core.tactics.between
import com.montajpro.core.tactics.placement
import com.montajpro.core.tactics.through
import com.montajpro.core.time.TimeFormat
import com.montajpro.core.graphics.Colors
import com.montajpro.core.tactics.TacticKind
import com.montajpro.core.tactics.TacticGeometry
import com.montajpro.core.tactics.TacticArrange
import com.montajpro.core.tactics.AlignEdge
import com.montajpro.core.tactics.GridStep
import com.montajpro.core.tactics.AutoPlan
import com.montajpro.core.tactics.AutoTactics
import com.montajpro.core.tactics.PlayerMark
import com.montajpro.core.tactics.PlayerMarks
import com.montajpro.core.tactics.LinkMember
import com.montajpro.core.tactics.LinkShape
import com.montajpro.core.tactics.RunMark
import com.montajpro.core.tactics.TacticLinking
import com.montajpro.core.tactics.TacticTemplate
import com.montajpro.core.tactics.drawn
import com.montajpro.ai.CoachEngine
import com.montajpro.ai.CoachKeys
import com.montajpro.ai.CoachStep
import com.montajpro.core.coach.CoachDraw
import com.montajpro.core.coach.CoachException
import com.montajpro.core.coach.CoachProblem
import com.montajpro.core.coach.CoachProvider
import com.montajpro.core.coach.CoachReading
import com.montajpro.core.tracking.FilmPoint
import com.montajpro.core.tracking.FollowKind
import com.montajpro.core.tracking.FollowOutcome
import com.montajpro.core.tracking.FollowRequest
import com.montajpro.core.tracking.FollowWay
import com.montajpro.core.tracking.LensPicture
import com.montajpro.core.tracking.LiveFollow
import com.montajpro.core.tracking.Spotted
import com.montajpro.core.tracking.TrackStats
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
import com.montajpro.core.tactics.SavedTactic
import com.montajpro.core.tactics.TacticLibrary
import java.util.UUID
import android.graphics.Bitmap
import android.graphics.Canvas
import com.montajpro.media.GalleryExporter
import com.montajpro.core.tracking.TrackSample
import com.montajpro.core.tracking.TrackTrust
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

/** Navigation arguments: the project, and optionally where to start and what to select. */
const val TACTICS_PROJECT_ARG = "projectId"
const val TACTICS_AT_ARG = "at"
const val TACTICS_ELEMENT_ARG = "element"

/** How long a new element stays on screen, when the film has room for that. */
private const val NEW_ELEMENT_US = 4_000_000L
private const val SHORTEST_NEW_US = 1_000_000L

/** A slow replay shows this much before the moment and after it, at this speed. */
private const val REPLAY_BEFORE_US = 3_000_000L
private const val REPLAY_AFTER_US = 1_000_000L
private const val REPLAY_PERCENT = 50

/** The short side of a saved still picture, in pixels. */
private const val PNG_SHORT_SIDE = 1080
private const val AUTOSAVE_INTERVAL_MS = 10_000L
private const val PREVIEW_DEBOUNCE_MS = 120L
private const val FRAME_RATE = 30
private const val FRAME_US = 1_000_000L / FRAME_RATE

/** Fewer looks than this are no run worth keeping: he was lost as soon as he was found. */
private const val FEWEST_POINTS = 4

/** A whole side is at most a team, and each player costs time on every frame. */
private const val MOST_FOLLOWED = 11

/** How near a touch must be to a spotted player, in parts of the frame's short side. */
/** Keys from both services are far longer; anything shorter is a slip of the finger. */
private const val MIN_KEY = 20
private const val SPOT_REACH = 0.07f
private const val BALL_REACH = 0.05f
private const val BALL_RING = 40

/** A finger path longer than this is thinned before it is kept. */
private const val MOST_STROKE_FLOATS = 4_000

/** Ring colours for the two sides when a whole team is followed. */
private val TEAM_COLOURS = intArrayOf(0xFF3A86FF.toInt(), Colors.RED, Colors.WHITE)

/** Which way through the clip to follow, from the moment pointed at. */
enum class FollowDirection { FORWARD, BACKWARD, BOTH }

enum class StudioTab { SHAPE, MOTION, TIME }

enum class StudioMessage { LOCKED, SAVE_FAILED, NOT_TOGETHER, LIBRARY_SAVED, LIBRARY_FAILED, PNG_SAVED, PNG_FAILED }

/** Following a player, from choosing him to the end of the run. */
sealed interface Following {
    /**
     * Waiting for a touch on the player. Without an [elementId] a new ring is made for him.
     * [spotted] are the players and the ball found on the frame, offered as places to touch;
     * [wholeTeam] follows everyone on the side of the player touched.
     */
    data class Picking(
        val elementId: String?,
        val spotted: List<Spotted> = emptyList(),
        val spotting: Boolean = false,
        val wholeTeam: Boolean = false,
        /** A ready-made analysis to draw by itself on the side touched, instead of only rings. */
        val auto: AutoPlan? = null,
        /** The frame being chosen on, for the lens above the finger; null until it is read. */
        val picture: LensPicture? = null,
    ) : Following

    /** [live] is where each followed one is on the film at the moment reached so far, shown as it goes. */
    data class Working(val progress: Float = 0f, val stopping: Boolean = false, val live: LiveFollow? = null) : Following
}

enum class FollowProblem { NO_VIDEO, NOBODY, UNREADABLE, LOST_AT_ONCE, FAILED }

/** What the last attempt at following came to, shown until put away. */
sealed interface FollowNote {
    data class Problem(val problem: FollowProblem) : FollowNote

    /** Times are the film's. [doubts] are stretches to look at before trusting them. */
    data class Done(
        val end: TrackEnd,
        val fromUs: Long,
        val untilUs: Long,
        val doubts: List<LongRange>,
        /** Estimated distance and speeds; null for the ball, a team, or too short a run. */
        val stats: TrackStats? = null,
        /** How many times he was lost from sight and found again. */
        val refound: Int = 0,
        /** How many were followed at once. */
        val players: Int = 1,
        val ball: Boolean = false,
        /** How many moving shapes a ready-made analysis drew, or null when none was asked for. */
        val drawn: Int? = null,
        /** From 0 to 100, how sure the following was; null when it cannot be told. */
        val trust: Int? = null,
    ) : FollowNote
}

/**
 * Choosing the followed players a moving [shape] joins, by touching them. [ids] are those chosen
 * so far, in the order touched.
 */
data class Linking(val shape: LinkShape, val ids: List<String>) {
    val ready: Boolean get() = ids.size >= shape.fewest
    val full: Boolean get() = ids.size >= shape.most
}

/** One element and the layer it is on, as the list of elements shows it. */
data class StudioElement(val clip: Clip, val track: Track) {
    val spec: TacticSpec get() = checkNotNull(clip.tactic)
}

/** The frame read for the lens while a tool waits for a touch, and the moment it shows. */
data class StillLens(val atUs: Long, val picture: LensPicture)

data class StudioUiState(
    /** The frame read for the lens while a tool waits for a touch; null until it is read. */
    val lens: StillLens? = null,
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
    val followDirection: FollowDirection = FollowDirection.FORWARD,
    val playerMark: PlayerMark = PlayerMark.PULSE,
    /** A style has been copied and can be pasted onto another element. */
    val styleCopied: Boolean = false,
    /** Thirds and centre lines over the picture, to place things by. */
    val guides: Boolean = false,
    /** Joining followed players into a shape that moves with them. */
    val linking: Linking? = null,
    /** The written reading by an online AI, while its panel is open. */
    val coach: CoachUi? = null,
    /** The chosen tool stays chosen after each element, to put down many in a row. */
    val repeat: Boolean = false,
    /** The colour new elements take, or null for each tool's own. */
    val newColor: Int? = null,
    /** The tools chosen last, newest first. */
    val recent: List<TacticTool> = RecentTools.list,
    /** Taps add elements to [group] and take them out, instead of choosing one. */
    val multi: Boolean = false,
    /** The elements chosen together, moved, lined up and changed as one. */
    val group: Set<String> = emptySet(),
    /** The grid moved elements snap to. */
    val grid: GridStep = GridStep.OFF,
    /** The user's own saved tactics, newest first. */
    val library: List<SavedTactic> = emptyList(),
) {
    val selected: StudioElement? get() = elements.firstOrNull { it.clip.id == selectedId }
    val grouped: List<StudioElement> get() = elements.filter { it.clip.id in group }
}

/** The panel for a written reading of the part that starts at the playhead. */
data class CoachUi(
    val provider: CoachProvider,
    val hasKey: Boolean,
    val lengthSeconds: Int = 30,
    /** Set while the reading is under way. */
    val step: CoachStep? = null,
    val progress: Float = 0f,
    val reading: CoachReading? = null,
    val problem: CoachProblem? = null,
    /** What the service itself said about [problem], shown as it came. */
    val problemDetail: String = "",
    /** Where on the film the part read starts. */
    val startUs: Long = 0,
) {
    val working: Boolean get() = step != null

    companion object {
        val LENGTHS = listOf(15, 30, 60)
    }
}

/** The ready-made drawing for a moment of the reading, or null when none fits. */
internal val CoachDraw.plan: AutoPlan?
    get() = when (this) {
        CoachDraw.BACK_LINE -> AutoPlan.BACK_LINE
        CoachDraw.SHAPE -> AutoPlan.SHAPE
        CoachDraw.UNITS -> AutoPlan.UNITS
        CoachDraw.PRESSING -> AutoPlan.PRESS
        CoachDraw.PASSING -> AutoPlan.BALL_OPTIONS
        CoachDraw.NONE -> null
    }

/** What the finger that is down on the picture is doing. */
private sealed interface Touch {
    val x: Float
    val y: Float

    data class Draw(val tool: TacticTool, override val x: Float, override val y: Float) : Touch

    data class Place(override val x: Float, override val y: Float) : Touch

    /** A hand-drawn line: the finger's path so far, x and y in turn. */
    data class Stroke(val tool: TacticTool, val path: List<Float>, override val x: Float, override val y: Float) : Touch

    data class Handle(val id: String, val handle: TacticHandle, val base: TacticSpec, val atUs: Long,
        override val x: Float, override val y: Float) : Touch

    /** Pointing at a player to follow. */
    data class Pick(override val x: Float, override val y: Float) : Touch

    /** Touching a followed player to join him to a moving shape. */
    data class Link(override val x: Float, override val y: Float, val slop: Float) : Touch

    /** One of the chosen group under the finger: the whole group moves with it. */
    data class Group(val bases: List<GroupBase>, val anchor: Pair<Float, Float>, val tapId: String?,
        override val x: Float, override val y: Float) : Touch

    /** [tapId] is what a touch without movement selects. */
    data class Move(val id: String?, val base: TacticSpec?, val atUs: Long, val tapId: String?,
        override val x: Float, override val y: Float) : Touch
}

/** An element of the group as it stood when the finger went down. */
private data class GroupBase(val id: String, val spec: TacticSpec, val atUs: Long)

@HiltViewModel
class TacticStudioViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val projects: ProjectRepository,
    private val settings: SettingsRepository,
    private val editor: TimelineEditor,
    private val saver: ProjectSaver,
    private val tracking: PlayerTrackingEngine,
    private val coachEngine: CoachEngine,
    private val coachKeys: CoachKeys,
    val renderer: GraphicRenderer,
    compositions: CompositionFactory,
    private val gallery: GalleryExporter,
    @ApplicationContext context: Context,
) : ViewModel() {

    private val appContext: Context = context

    private val projectId: String = checkNotNull(savedState[TACTICS_PROJECT_ARG])
    private var startAtUs: Long? = savedState.get<Long>(TACTICS_AT_ARG)?.takeIf { it > 0 }
    private val openElement: String? = savedState.get<String>(TACTICS_ELEMENT_ARG)?.takeIf { it.isNotBlank() }

    val preview = PreviewController(context, compositions, viewModelScope)
    private val library = TacticLibraryStore(context.filesDir)

    private val mutableState = MutableStateFlow(StudioUiState())
    val state: StateFlow<StudioUiState> = mutableState.asStateFlow()

    private var history: History<Project>? = null
    private var savedProject: Project? = null
    private var previewShortSide = 540
    private var previewJob: Job? = null
    private var visible = true
    private var touch: Touch? = null
    private var followJob: Job? = null
    private var spotJob: Job? = null
    private var coachJob: Job? = null
    private var lensJob: Job? = null
    /** Counts the looks at a frame, so that a late answer to an earlier one is not shown. */
    @Volatile private var spotRun = 0
    private var copiedStyle: TacticSpec? = null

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

    override fun onCleared() {
        coachJob?.cancel()
        onStop()
    }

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
                group = state.group.filterTo(mutableSetOf()) { id -> elements.any { it.clip.id == id } },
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
        RecentTools.use(tool)
        mutableState.update {
            val armed = tool.takeUnless { chosen -> chosen == it.armed }
            it.copy(armed = armed, points = emptyList(), stroke = null, selectedId = null, listOpen = false,
                following = null, followNote = null, recent = RecentTools.list)
        }
    }

    fun toggleRepeat() = mutableState.update { it.copy(repeat = !it.repeat) }

    fun setNewColor(color: Int?) = mutableState.update { it.copy(newColor = color) }

    /** One tap gives the selected element a colour. */
    fun quickColor(color: Int) = update { it.copy(style = it.style.copy(color = color)) }

    fun disarm() = mutableState.update { it.copy(armed = null, points = emptyList(), stroke = null) }

    fun removeLastPoint() = mutableState.update { it.copy(points = it.points.dropLast(2)) }

    fun finishPoints() {
        val current = state.value
        val tool = current.armed ?: return
        val spec = tool.through(current.points, current.frame.width, current.frame.height) ?: return
        add(spec)
    }

    private fun add(chosen: TacticSpec) {
        val current = project ?: return
        val now = state.value
        val spec = now.newColor?.let { chosen.copy(style = chosen.style.copy(color = it)) } ?: chosen
        val keep = now.repeat && now.armed != null
        val total = current.durationUs
        if (total <= 0) return
        val position = preview.positionUs.value
        val at = position.coerceIn(0, (total - SHORTEST_NEW_US).coerceAtLeast(0))
        val length = (total - at).coerceIn(SHORTEST_NEW_US, NEW_ELEMENT_US)
        val result = editor.addTactic(current, spec, at, length)
        if (commit(result) && result is EditResult.Success) {
            mutableState.update {
                if (keep) {
                    it.copy(points = emptyList(), stroke = null, selectedId = null)
                } else {
                    it.copy(armed = null, points = emptyList(), stroke = null, selectedId = result.selectedClipId,
                        tab = StudioTab.SHAPE)
                }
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
                following = null, linking = null)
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
        if (current.linking != null) {
            touch = Touch.Link(x, y, slop)
            return
        }
        val armed = current.armed
        if (armed != null) {
            touch = when (armed.placement) {
                Placement.DRAG -> Touch.Draw(armed, x, y)
                Placement.STROKE -> Touch.Stroke(armed, listOf(x, y), x, y)
                else -> Touch.Place(x, y)
            }
            return
        }
        val position = preview.positionUs.value
        val frame = current.frame
        val picked = TacticEditing.pick(current.cues, position, x, y, frame.width, frame.height, slop)
        if (current.multi) {
            // A drag on a chosen element moves the whole group; a tap adds or takes out.
            val bases = current.grouped.filterNot { it.track.locked }.mapNotNull { element ->
                localUs(element.clip, position)?.let { GroupBase(element.clip.id, element.spec, it) }
            }
            val lead = bases.firstOrNull { it.id == picked }
            touch = if (lead != null) {
                val first = TacticGeometry.pointsAt(lead.spec, lead.atUs)
                Touch.Group(bases, first[0] to first[1], picked, x, y)
            } else {
                Touch.Move(null, null, 0, picked, x, y)
            }
            return
        }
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
                val first = TacticGeometry.pointsAt(now.base, now.atUs)
                val (dx, dy) = TacticArrange.snapped(first[0] to first[1], x - now.x, y - now.y, gridCell())
                change(now.id, "touch-${now.id}") {
                    TacticEditing.moveBy(now.base, dx, dy, now.atUs)
                }
            }

            is Touch.Group -> {
                val (dx, dy) = TacticArrange.snapped(now.anchor, x - now.x, y - now.y, gridCell())
                moveGroup(now.bases.map { it to (dx to dy) }, "group-move")
            }

            is Touch.Stroke -> {
                val path = (now.path + listOf(x, y)).let { if (it.size > MOST_STROKE_FLOATS) thin(it) else it }
                touch = now.copy(path = path)
                mutableState.update { it.copy(stroke = now.tool.drawn(path, frame.width, frame.height)?.worded()) }
            }

            // The finger slides to put the lens on the player; he is chosen where it is lifted.
            is Touch.Pick -> touch = Touch.Pick(x, y)

            // Placed where the finger is lifted, so that the lens can be used to aim.
            is Touch.Place -> touch = Touch.Place(x, y)
            is Touch.Link, null -> Unit
        }
    }

    /** The finger was lifted. [moved] is false for a touch that stayed in place. */
    fun touchEnd(moved: Boolean) {
        val now = touch ?: return
        touch = null
        val current = state.value
        val frame = current.frame
        when (now) {
            // The player is the one under the finger when it is lifted, as the lens showed.
            is Touch.Pick -> follow(now.x, now.y)

            is Touch.Link -> linkAt(now.x, now.y, now.slop)

            is Touch.Draw -> {
                val spec = current.stroke
                    ?: now.tool.create(now.x, now.y, frame.width, frame.height).worded()
                add(spec)
            }

            is Touch.Stroke -> {
                val spec = now.tool.drawn(now.path, frame.width, frame.height)
                if (spec == null) mutableState.update { it.copy(stroke = null) } else add(spec.worded())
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
            } else if (current.multi) {
                now.tapId?.let(::toggleInGroup)
            } else {
                mutableState.update { it.copy(selectedId = now.tapId, listOpen = false) }
            }

            is Touch.Group -> if (moved) gestureEnd() else now.tapId?.let(::toggleInGroup)
        }
    }

    /** A second finger or the system took the touch away. */
    fun touchCancel() {
        touch = null
        mutableState.update { it.copy(stroke = null) }
        gestureEnd()
    }

    private fun TacticSpec.worded(): TacticSpec =
        if ((kind == TacticKind.LABEL || kind == TacticKind.CALLOUT) && text.isBlank() && newText.isNotBlank()) {
            copy(text = newText)
        } else if (kind == TacticKind.MEASURE && text == "#" && '#' in newText) {
            // The unit in the person's own language.
            copy(text = newText)
        } else {
            this
        }

    /** Every other point of a long finger path, keeping its ends. */
    private fun thin(path: List<Float>): List<Float> {
        val pairs = path.chunked(2)
        return (pairs.filterIndexed { i, _ -> i % 2 == 0 } + listOf(pairs.last())).flatten()
    }

    // endregion

    // region following a player

    /**
     * Asks for a touch on a player: the element [elementId] goes with him, or else a new ring.
     * Meanwhile everyone on the frame is looked for, so that a touch lands on a real player.
     */
    fun startFollowing(elementId: String?, wholeTeam: Boolean = false, auto: AutoPlan? = null) {
        if (working) return
        preview.pause()
        val current = project ?: return
        val element = state.value.elements.firstOrNull { it.clip.id == elementId }
        if (element?.track?.locked == true) {
            mutableState.update { it.copy(message = StudioMessage.LOCKED) }
            return
        }
        val target = followTarget(current)
        if (target == null) {
            mutableState.update { it.copy(followNote = FollowNote.Problem(FollowProblem.NO_VIDEO)) }
            return
        }
        mutableState.update {
            it.copy(
                following = Following.Picking(element?.clip?.id?.takeUnless { wholeTeam || auto != null }, spotting = true,
                    wholeTeam = wholeTeam || auto != null, auto = auto),
                followNote = null, armed = null, points = emptyList(), stroke = null, listOpen = false,
            )
        }
        spotJob?.cancel()
        val run = ++spotRun
        spotJob = viewModelScope.launch {
            val found = try {
                tracking.spot(target) { picture ->
                    mutableState.update { state ->
                        val picking = state.following as? Following.Picking
                        if (picking == null || run != spotRun) state else state.copy(following = picking.copy(picture = picture))
                    }
                }.orEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not look for the players", e)
                emptyList()
            } catch (e: LinkageError) {
                Log.e(TAG, "Could not load the detector", e)
                emptyList()
            }
            mutableState.update { state ->
                val picking = state.following as? Following.Picking ?: return@update state
                state.copy(following = picking.copy(spotted = found, spotting = false))
            }
        }
    }

    /** Follows everyone on the side of the player touched, or only him. */
    fun setWholeTeam(on: Boolean) = mutableState.update { state ->
        val picking = state.following as? Following.Picking ?: return@update state
        state.copy(following = picking.copy(wholeTeam = on, elementId = picking.elementId.takeUnless { on }))
    }

    /** Starts a ready-made analysis: one touch on any player of the side to analyse does the rest. */
    fun startAuto(plan: AutoPlan = AutoPlan.FULL) = startFollowing(null, auto = plan)

    // region written reading by an online AI

    fun openCoach() {
        if (working) return
        preview.pause()
        val provider = coachKeys.lastProvider
        mutableState.update {
            it.copy(
                coach = it.coach ?: CoachUi(provider, coachKeys.has(provider)),
                armed = null, points = emptyList(), stroke = null, listOpen = false, selectedId = null,
            )
        }
    }

    fun closeCoach() {
        coachJob?.cancel()
        coachJob = null
        mutableState.update { it.copy(coach = null) }
    }

    fun setCoachProvider(provider: CoachProvider) {
        coachKeys.lastProvider = provider
        mutableState.update { state ->
            val coach = state.coach ?: return@update state
            if (coach.working) state else state.copy(coach = coach.copy(provider = provider, hasKey = coachKeys.has(provider), problem = null, problemDetail = ""))
        }
    }

    fun setCoachLength(seconds: Int) = mutableState.update { state ->
        val coach = state.coach ?: return@update state
        if (coach.working) state else state.copy(coach = coach.copy(lengthSeconds = seconds))
    }

    /** Keeps the user's own key on the phone, locked. It is never shown again. */
    fun saveCoachKey(key: String) {
        val coach = state.value.coach ?: return
        val clean = key.trim()
        if (clean.length < MIN_KEY) return
        runCatching { coachKeys.save(coach.provider, clean) }.onFailure { Log.e(TAG, "Could not keep the key", it) }
        mutableState.update { state -> state.copy(coach = state.coach?.copy(hasKey = coachKeys.has(coach.provider), problem = null, problemDetail = "")) }
    }

    fun removeCoachKey() {
        val coach = state.value.coach ?: return
        coachKeys.remove(coach.provider)
        mutableState.update { state -> state.copy(coach = state.coach?.copy(hasKey = false)) }
    }

    /** Reads the part from the playhead and asks the chosen service to write about it. */
    fun runCoach() {
        val coach = state.value.coach ?: return
        if (coach.working || !coach.hasKey) return
        preview.pause()
        val current = project ?: return
        val target = followTarget(current)
        if (target == null) {
            mutableState.update { it.copy(coach = coach.copy(problem = CoachProblem.NO_VIDEO)) }
            return
        }
        val startUs = preview.positionUs.value
        mutableState.update {
            it.copy(coach = coach.copy(step = CoachStep.READING_VIDEO, progress = 0f, problem = null, problemDetail = "", reading = null, startUs = startUs))
        }
        coachJob?.cancel()
        coachJob = viewModelScope.launch {
            val result: Result<CoachReading> = try {
                Result.success(
                    coachEngine.read(target, coach.lengthSeconds * 1_000_000L, coach.provider) { step, progress ->
                        mutableState.update { state -> state.copy(coach = state.coach?.copy(step = step, progress = progress)) }
                    },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: CoachException) {
                Log.w(TAG, "No reading: ${e.problem} ${e.detail}")
                Result.failure(e)
            } catch (e: Exception) {
                Log.e(TAG, "No reading", e)
                Result.failure(CoachException(CoachProblem.NO_VIDEO, e.javaClass.simpleName))
            } catch (e: LinkageError) {
                Log.e(TAG, "Could not load the detector", e)
                Result.failure(CoachException(CoachProblem.NO_VIDEO, "detector"))
            }
            mutableState.update { state ->
                val now = state.coach ?: return@update state
                state.copy(
                    coach = now.copy(
                        step = null,
                        reading = result.getOrNull() ?: now.reading,
                        problem = (result.exceptionOrNull() as? CoachException)?.problem,
                        problemDetail = (result.exceptionOrNull() as? CoachException)?.detail.orEmpty(),
                    ),
                )
            }
        }
    }

    /** Back to the settings, to read another part. */
    fun coachAgain() = mutableState.update { state ->
        val coach = state.coach ?: return@update state
        if (coach.working) state else state.copy(coach = coach.copy(reading = null, problem = null, problemDetail = ""))
    }

    /** Stops a reading under way; nothing is kept. */
    fun cancelCoach() {
        coachJob?.cancel()
        coachJob = null
        mutableState.update { state -> state.copy(coach = state.coach?.copy(step = null, progress = 0f)) }
    }

    /** Shows the moment [seconds] after the start of the part read. */
    fun coachSeek(seconds: Double) {
        val coach = state.value.coach ?: return
        seekTo(coach.startUs + (seconds * 1_000_000).toLong())
    }

    /** Goes to a moment and starts the ready-made drawing that fits it. The reading stays for after. */
    fun coachDraw(seconds: Double, draw: CoachDraw) {
        val plan = draw.plan ?: return
        coachSeek(seconds)
        startAuto(plan)
    }

    // endregion

    fun setAutoPlan(plan: AutoPlan) = mutableState.update { state ->
        val picking = state.following as? Following.Picking ?: return@update state
        if (picking.auto == null) return@update state
        state.copy(following = picking.copy(auto = plan))
    }

    fun setFollowDirection(direction: FollowDirection) = mutableState.update { it.copy(followDirection = direction) }

    /** How the next followed players are marked. */
    fun setPlayerMark(mark: PlayerMark) = mutableState.update { it.copy(playerMark = mark) }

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
        spotJob?.cancel()
        spotJob = null
        followJob?.cancel()
        followJob = null
        mutableState.update { it.copy(following = null) }
    }

    fun dismissFollowNote() = mutableState.update { it.copy(followNote = null) }

    private var reviewed = -1

    /** Goes to the next stretch the following is not sure of, so that the element can be put right there. */
    fun reviewDoubt() {
        val note = state.value.followNote as? FollowNote.Done ?: return
        if (note.doubts.isEmpty()) return
        val doubts = note.doubts.sortedBy { it.first }
        reviewed = (reviewed + 1) % doubts.size
        seekTo(doubts[reviewed].first)
    }

    /** Reads the frame shown now for the lens, unless it is read already. */
    fun readLens() {
        val positionUs = preview.positionUs.value
        if (state.value.lens?.atUs == positionUs) return
        val target = project?.let(::followTarget) ?: return
        lensJob?.cancel()
        lensJob = viewModelScope.launch {
            val picture = try {
                tracking.picture(target)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not read the frame for the lens", e)
                null
            } ?: return@launch
            mutableState.update { it.copy(lens = StillLens(positionUs, picture)) }
        }
    }

    private fun followTarget(current: Project): FollowTarget? {
        val plan = RenderPlanner.plan(current) ?: return null
        return FollowTarget.at(plan, ExportMath.frameSize(current, previewShortSide), preview.positionUs.value)
    }

    /** How far [x], [y] is from [spotted], in parts of the frame's short side. */
    private fun distance(spotted: Spotted, x: Float, y: Float): Float {
        val frame = state.value.frame
        val short = minOf(frame.width, frame.height).toFloat().coerceAtLeast(1f)
        val sx = frame.width / short
        val sy = frame.height / short
        // The nearest point of the line from his head to his feet.
        val hx = spotted.head.x * sx
        val hy = spotted.head.y * sy
        val fx = spotted.feet.x * sx
        val fy = spotted.feet.y * sy
        val px = x * sx
        val py = y * sy
        val lx = fx - hx
        val ly = fy - hy
        val length = lx * lx + ly * ly
        val t = if (length > 0f) (((px - hx) * lx + (py - hy) * ly) / length).coerceIn(0f, 1f) else 0f
        return hypot(px - (hx + lx * t), py - (hy + ly * t))
    }

    private fun Spotted.middle() = Place((head.x + feet.x) / 2, (head.y + feet.y) / 2)

    /** What a touch at [x], [y] asks to follow: the spotted player or ball under it, or just the place. */
    private fun requestsFor(picking: Following.Picking, x: Float, y: Float): List<FollowRequest>? {
        val players = picking.spotted.filter { !it.ball }
        val player = players.minByOrNull { distance(it, x, y) }?.takeIf { distance(it, x, y) <= SPOT_REACH }
        val ball = picking.spotted.filter { it.ball }.minByOrNull { distance(it, x, y) }
            ?.takeIf { distance(it, x, y) <= BALL_REACH }
        if (picking.wholeTeam) {
            val team = player?.team?.takeIf { it >= 0 } ?: return null
            return players.filter { it.team == team }
                .sortedByDescending { it.score }
                .take(MOST_FOLLOWED)
                .map { FollowRequest(it.middle()) }
        }
        val ballFirst = ball != null && (player == null || distance(ball, x, y) < distance(player, x, y))
        return when {
            ballFirst && ball != null -> listOf(FollowRequest(ball.middle(), FollowKind.BALL))
            player != null -> listOf(FollowRequest(player.middle()))
            else -> listOf(FollowRequest(Place(x, y)))
        }
    }

    /** Who is asked to be followed for a ready-made analysis, and where each one is in the list. */
    private data class AutoAsk(
        val requests: List<FollowRequest>,
        val team: Int,
        val ball: Int?,
        val rival: Int?,
        val ownGoalRight: Boolean,
    )

    /**
     * The side of the player touched, the ball when it was spotted and, for a press, the opponent
     * nearest it. Which goal the side defends is guessed from where the two sides stand: the
     * defending side is nearer its own goal.
     */
    private fun autoAsk(picking: Following.Picking, plan: AutoPlan, x: Float, y: Float): AutoAsk? {
        val players = picking.spotted.filter { !it.ball }
        val touched = players.minByOrNull { distance(it, x, y) }?.takeIf { distance(it, x, y) <= SPOT_REACH } ?: return null
        val team = touched.team.takeIf { it >= 0 } ?: return null
        val frame = state.value.frame
        val side = players.filter { it.team == team }
        val mine = AutoTactics.together(side.map { it.feet.x to it.feet.y }, frame.width, frame.height)
            .map { side[it] }
            .sortedByDescending { it.score }
            .take(MOST_FOLLOWED)
            .ifEmpty { return null }
        val others = players.filter { it.team >= 0 && it.team != team }
        val ball = picking.spotted.filter { it.ball }.maxByOrNull { it.score }
        val mineX = mine.map { it.feet.x }.average().toFloat()
        val ownGoalRight = when {
            others.isNotEmpty() -> mineX > others.map { it.feet.x }.average().toFloat()
            ball != null -> mineX > ball.feet.x
            else -> mineX > 0.5f
        }
        val requests = mine.map { FollowRequest(it.middle()) }.toMutableList()
        var ballAt: Int? = null
        if (ball != null && AutoTactics.wantsBall(plan)) {
            ballAt = requests.size
            requests += FollowRequest(ball.middle(), FollowKind.BALL)
        }
        var rivalAt: Int? = null
        if (AutoTactics.needsRival(plan) && others.isNotEmpty()) {
            val near = ball?.middle() ?: Place(mineX, mine.map { it.feet.y }.average().toFloat())
            val rival = others.minBy { hypot(it.feet.x - near.x, it.feet.y - near.y) }
            rivalAt = requests.size
            requests += FollowRequest(rival.middle())
        }
        return AutoAsk(requests, team, ballAt, rivalAt, ownGoalRight)
    }

    private fun follow(x: Float, y: Float) {
        val picking = state.value.following as? Following.Picking ?: return
        val current = project ?: return
        val target = followTarget(current)
        if (target == null) {
            mutableState.update { it.copy(following = null, followNote = FollowNote.Problem(FollowProblem.NO_VIDEO)) }
            return
        }
        val plan = picking.auto
        val autoAsk = plan?.let { autoAsk(picking, it, x, y) ?: return notFollowed(FollowProblem.NOBODY, picking) }
        val requests = autoAsk?.requests ?: requestsFor(picking, x, y)
        if (requests.isNullOrEmpty()) return notFollowed(FollowProblem.NOBODY, picking)
        spotJob?.cancel()
        preview.pause()
        stopRequested = false
        val direction = state.value.followDirection
        mutableState.update { it.copy(following = Following.Working(), followNote = null) }
        val aspect = target.segment.media.let { media ->
            if (media.width > 0 && media.height > 0) media.width.toFloat() / media.height else null
        } ?: (state.value.frame.width.toFloat() / state.value.frame.height.coerceAtLeast(1))
        followJob = viewModelScope.launch {
            val outcomes = try {
                when (direction) {
                    FollowDirection.FORWARD -> run(target, requests, FollowWay.FORWARD, 0f, 1f)
                    FollowDirection.BACKWARD -> run(target, requests, FollowWay.BACKWARD, 0f, 1f)
                    FollowDirection.BOTH -> {
                        val back = run(target, requests, FollowWay.BACKWARD, 0f, 0.5f)
                        val ahead = if (stopRequested) null else run(target, requests, FollowWay.FORWARD, 0.5f, 0.5f)
                        back.mapIndexed { i, earlier -> joined(earlier, ahead?.getOrNull(i)) }
                    }
                }.map(::inOrder)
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
            if (outcomes == null) return@launch notFollowed(FollowProblem.FAILED, null)
            if (plan != null && autoAsk != null) return@launch hangAuto(plan, autoAsk, outcomes, picking)
            if (requests.size > 1) return@launch hangTeam(requests, outcomes, picking)
            when (val outcome = outcomes.first()) {
                FollowOutcome.Unreadable -> notFollowed(FollowProblem.UNREADABLE, null)
                FollowOutcome.NobodyThere -> notFollowed(FollowProblem.NOBODY, picking)
                is FollowOutcome.Followed -> if (outcome.points.size < FEWEST_POINTS && !stopRequested) {
                    notFollowed(FollowProblem.LOST_AT_ONCE, picking)
                } else {
                    val ball = requests.first().kind == FollowKind.BALL
                    val stats = if (ball) null else TrackStats.of(outcome.samples, aspect)
                    hang(picking.elementId, outcome, ball, stats)
                }
            }
        }
    }

    private suspend fun run(
        target: FollowTarget,
        requests: List<FollowRequest>,
        way: FollowWay,
        from: Float,
        span: Float,
    ): List<FollowOutcome> {
        liveShownAt = 0L
        return tracking.followMany(target, requests, way, { stopRequested }, { followed(from + it * span) }, ::live)
    }

    /** When the picture last moved on with the following, on the phone's clock. */
    @Volatile
    private var liveShownAt = 0L

    /**
     * Shows the following as it goes: the picture moves on to the moment reached, with a ring on
     * each one being followed, so that the attack plays out while it is followed.
     */
    private fun live(now: LiveFollow) {
        val clock = System.nanoTime() / 1_000_000L
        if (clock - liveShownAt < LIVE_EVERY_MS) return
        liveShownAt = clock
        mutableState.update { state ->
            val working = state.following as? Following.Working ?: return@update state
            state.copy(following = working.copy(live = now))
        }
        viewModelScope.launch { if (working) preview.seekTo(now.filmUs) }
    }

    /** A run backwards and one forwards from the same moment, as one. */
    private fun joined(earlier: FollowOutcome, later: FollowOutcome?): FollowOutcome = when {
        earlier is FollowOutcome.Followed && later is FollowOutcome.Followed -> FollowOutcome.Followed(
            points = earlier.points + later.points,
            end = later.end,
            doubts = earlier.doubts + later.doubts,
            stepUs = later.stepUs,
            refound = earlier.refound + later.refound,
            samples = earlier.samples + later.samples,
        )

        earlier is FollowOutcome.Followed -> earlier
        later is FollowOutcome.Followed -> later
        else -> later ?: earlier
    }

    /** Points earliest first, each moment once, as the timeline wants them. */
    private fun inOrder(outcome: FollowOutcome): FollowOutcome =
        if (outcome is FollowOutcome.Followed) {
            outcome.copy(points = outcome.points.sortedBy(FilmPoint::filmUs).distinctBy(FilmPoint::filmUs))
        } else {
            outcome
        }

    private fun followed(progress: Float) = mutableState.update { state ->
        val now = state.following as? Following.Working ?: return@update state
        state.copy(following = now.copy(progress = progress))
    }

    /** [again] keeps waiting for a better touch. */
    private fun notFollowed(problem: FollowProblem, again: Following.Picking?) =
        mutableState.update { it.copy(following = again, followNote = FollowNote.Problem(problem)) }

    /** Puts what was followed into the project, as one step that one undo takes back. */
    private fun hang(
        elementId: String?,
        run: FollowOutcome.Followed,
        ball: Boolean,
        stats: TrackStats?,
    ) {
        val current = project ?: return
        val frame = state.value.frame
        var base = current
        var id = elementId
        var size: Int? = null
        if (id == null) {
            val start = run.points.first()
            val mark = state.value.playerMark.let { if (ball && it == PlayerMark.SPOTLIGHT) PlayerMark.PULSE else it }
            val ring = PlayerMarks.apply(
                TacticTool.PLAYER_RING.create(start.feet.x, start.feet.y, frame.width, frame.height),
                mark,
            )
            val added = editor.addTactic(base, ring, start.filmUs, NEW_ELEMENT_US)
            if (added !is EditResult.Success) return notFollowed(FollowProblem.FAILED, null)
            base = added.project
            id = added.selectedClipId ?: return notFollowed(FollowProblem.FAILED, null)
            size = if (ball) BALL_RING else TrackBinding.ringSize(run.points, frame.width, frame.height)
        }
        val result = editor.followPlayer(base, id, run.points, run.stepUs, size)
        if (result !is EditResult.Success || !commit(result)) {
            return notFollowed(FollowProblem.FAILED, null)
        }
        val first = run.points.first().filmUs
        mutableState.update {
            it.copy(
                following = null,
                followNote = FollowNote.Done(run.end, first, run.points.last().filmUs, run.doubts, stats,
                    run.refound, 1, ball, trust = TrackTrust.percent(run.samples)),
                selectedId = result.selectedClipId,
                tab = StudioTab.SHAPE,
            )
        }
        // Back to where he was pointed at, and the attack plays with him in it.
        playFrom(first)
    }

    /** A ring for each player of a side that was followed, all as one step. */
    private fun hangTeam(requests: List<FollowRequest>, outcomes: List<FollowOutcome>, picking: Following.Picking) {
        val current = project ?: return
        val frame = state.value.frame
        val team = picking.spotted.firstOrNull { s -> !s.ball && requests.any { it.tap == s.middle() } }?.team ?: 0
        val colour = TEAM_COLOURS[team.coerceIn(0, TEAM_COLOURS.lastIndex)]
        var base = current
        var last: String? = null
        var count = 0
        var from = Long.MAX_VALUE
        var until = 0L
        val seen = ArrayList<TrackSample>()
        val doubts = ArrayList<LongRange>()
        var end: TrackEnd? = null
        var refound = 0
        for (outcome in outcomes) {
            if (outcome !is FollowOutcome.Followed) continue
            val points = TrackBinding.trusted(outcome.points, outcome.doubts, outcome.stepUs)
            if (points.size < FEWEST_POINTS) continue
            val start = points.first()
            val ring = TacticTool.PLAYER_RING.create(start.feet.x, start.feet.y, frame.width, frame.height)
                .let { it.copy(style = it.style.copy(color = colour)) }
                .let { PlayerMarks.apply(it, state.value.playerMark) }
            val added = editor.addTactic(base, ring, start.filmUs, NEW_ELEMENT_US) as? EditResult.Success ?: continue
            val id = added.selectedClipId ?: continue
            val size = TrackBinding.ringSize(points, frame.width, frame.height)
            val bound = editor.followPlayer(added.project, id, points, outcome.stepUs, size)
                as? EditResult.Success ?: continue
            base = bound.project
            last = bound.selectedClipId
            count++
            from = minOf(from, start.filmUs)
            until = maxOf(until, points.last().filmUs)
            doubts += outcome.doubts
            refound += outcome.refound
            seen += outcome.samples
            end = end ?: outcome.end
        }
        if (count == 0 || !commit(EditResult.Success(base, last))) {
            return notFollowed(if (count == 0) FollowProblem.LOST_AT_ONCE else FollowProblem.FAILED, picking)
        }
        mutableState.update {
            it.copy(
                following = null,
                followNote = FollowNote.Done(end ?: TrackEnd.REACHED, from, until, doubts, null, refound, count,
                    trust = TrackTrust.percent(seen)),
                selectedId = last,
                tab = StudioTab.SHAPE,
            )
        }
        playFrom(from)
    }

    /**
     * Puts a ring on everyone followed for a ready-made analysis, then draws the analysis on them,
     * all as one step that one undo takes back.
     */
    private fun hangAuto(plan: AutoPlan, ask: AutoAsk, outcomes: List<FollowOutcome>, picking: Following.Picking) {
        val current = project ?: return
        val frame = state.value.frame
        val side = ask.team.coerceIn(0, 1)
        val mark = state.value.playerMark
        var base = current
        var last: String? = null
        val team = ArrayList<LinkMember>()
        var ball: LinkMember? = null
        var rival: LinkMember? = null
        var from = Long.MAX_VALUE
        var until = 0L
        val doubts = ArrayList<LongRange>()
        var end: TrackEnd? = null
        var refound = 0
        outcomes.forEachIndexed { i, outcome ->
            if (outcome !is FollowOutcome.Followed) return@forEachIndexed
            val points = TrackBinding.trusted(outcome.points, outcome.doubts, outcome.stepUs)
            if (points.size < FEWEST_POINTS) return@forEachIndexed
            val isBall = i == ask.ball
            val isRival = i == ask.rival
            val start = points.first()
            val colour = when {
                isBall -> Colors.WHITE
                isRival -> TEAM_COLOURS[1 - side]
                else -> TEAM_COLOURS[side]
            }
            val ring = TacticTool.PLAYER_RING.create(start.feet.x, start.feet.y, frame.width, frame.height)
                .let { it.copy(style = it.style.copy(color = colour)) }
                .let { PlayerMarks.apply(it, if (isBall && mark == PlayerMark.SPOTLIGHT) PlayerMark.PULSE else mark) }
            val added = editor.addTactic(base, ring, start.filmUs, NEW_ELEMENT_US) as? EditResult.Success
                ?: return@forEachIndexed
            val id = added.selectedClipId ?: return@forEachIndexed
            val size = if (isBall) BALL_RING else TrackBinding.ringSize(points, frame.width, frame.height)
            val bound = editor.followPlayer(added.project, id, points, outcome.stepUs, size)
                as? EditResult.Success ?: return@forEachIndexed
            base = bound.project
            last = bound.selectedClipId
            val clip = bound.selectedClipId?.let { base.findClip(it)?.second }
            val member = clip?.let { c -> c.tactic?.let { LinkMember(c.startUs, c.endUs, it) } }
            if (member != null) {
                when {
                    isBall -> ball = member
                    isRival -> rival = member
                    else -> team += member
                }
            }
            if (!isBall && !isRival) {
                from = minOf(from, start.filmUs)
                until = maxOf(until, points.last().filmUs)
                doubts += outcome.doubts
                refound += outcome.refound
                end = end ?: outcome.end
            }
        }
        if (team.isEmpty()) return notFollowed(FollowProblem.LOST_AT_ONCE, picking)
        val made = AutoTactics.plan(plan, team, ball, rival, ask.ownGoalRight, frame.width, frame.height)
        var drawn = 0
        for (element in made) {
            val length = (element.endUs - element.startUs).coerceAtLeast(MIN_CLIP_US)
            val added = editor.addTactic(base, element.spec.worded(), element.startUs, length) as? EditResult.Success
                ?: continue
            base = added.project
            last = added.selectedClipId ?: last
            drawn++
        }
        if (!commit(EditResult.Success(base, last))) return notFollowed(FollowProblem.FAILED, picking)
        mutableState.update {
            it.copy(
                following = null,
                followNote = FollowNote.Done(end ?: TrackEnd.REACHED, from, until, doubts, null, refound, team.size,
                    drawn = drawn),
                selectedId = null,
                tab = StudioTab.SHAPE,
            )
        }
        playFrom(from)
    }

    /** Plays the film from [positionUs], so that what was just followed is seen moving. */
    fun playFrom(positionUs: Long) {
        if (working) return
        preview.pause()
        preview.seekTo(positionUs)
        preview.play()
    }

    /** Plays again the stretch that was last followed. */
    fun playFollowed() {
        val note = state.value.followNote as? FollowNote.Done ?: return
        playFrom(note.fromUs)
    }

    // endregion

    // region moving tactics

    private fun member(element: StudioElement) = LinkMember(element.clip.startUs, element.clip.endUs, element.spec)

    /** Whether [element] moves by itself, so that a moving shape or a run can be made from it. */
    fun canMove(element: StudioElement): Boolean = TacticLinking.moves(element.spec)

    /** Draws the run of the selected followed player: a growing trail, a short tail or a stretching arrow. */
    fun addRun(mark: RunMark) {
        val current = project ?: return
        if (working) return
        val element = state.value.selected ?: return
        val frame = state.value.frame
        val made = TacticLinking.run(mark, member(element), frame.width, frame.height) ?: return
        addMoving(current, made.spec, made.startUs, made.endUs)
    }

    /** Starts choosing the followed players a [shape] joins, beginning with the selected one. */
    fun startLinking(shape: LinkShape, text: String = "") {
        if (working) return
        preview.pause()
        newText = text
        val element = state.value.selected?.takeIf { canMove(it) } ?: return
        mutableState.update {
            it.copy(linking = Linking(shape, listOf(element.clip.id)), armed = null, points = emptyList(), following = null)
        }
    }

    fun cancelLinking() = mutableState.update { it.copy(linking = null) }

    /** Adds or takes out the followed player under a touch at [x], [y]. */
    private fun linkAt(x: Float, y: Float, slop: Float) {
        val current = state.value
        val linking = current.linking ?: return
        val frame = current.frame
        val position = preview.positionUs.value
        val id = TacticEditing.pick(current.cues, position, x, y, frame.width, frame.height, slop) ?: return
        val element = current.elements.firstOrNull { it.clip.id == id }?.takeIf { canMove(it) } ?: return
        val ids = if (id in linking.ids) linking.ids - id else if (linking.full) return else linking.ids + id
        val next = linking.copy(ids = ids)
        mutableState.update { it.copy(linking = next, selectedId = element.clip.id) }
        // A shape of two is complete as soon as both are touched.
        if (next.shape.most == 2 && next.full) finishLinking()
    }

    /** Adds every followed player on screen in the colour of the first one chosen, up to what the shape holds. */
    fun linkAllAlike() {
        val current = state.value
        val linking = current.linking ?: return
        val first = current.elements.firstOrNull { it.clip.id == linking.ids.firstOrNull() } ?: return
        val position = preview.positionUs.value
        val alike = current.elements.filter {
            it.clip.id !in linking.ids && canMove(it) && localUs(it.clip, position) != null &&
                it.spec.kind == first.spec.kind && it.spec.style.color == first.spec.style.color
        }
        val ids = (linking.ids + alike.map { it.clip.id }).take(linking.shape.most)
        mutableState.update { it.copy(linking = linking.copy(ids = ids)) }
    }

    /** Makes the shape from the players chosen and plays it. */
    fun finishLinking() {
        val current = project ?: return
        val state = state.value
        val linking = state.linking ?: return
        if (!linking.ready) return
        val members = linking.ids.mapNotNull { id -> state.elements.firstOrNull { it.clip.id == id } }.map(::member)
        val frame = state.frame
        val made = TacticLinking.join(linking.shape, members, frame.width, frame.height)
        if (made == null) {
            mutableState.update { it.copy(linking = null, message = StudioMessage.NOT_TOGETHER) }
            return
        }
        mutableState.update { it.copy(linking = null) }
        addMoving(current, made.spec, made.startUs, made.endUs)
    }

    private fun addMoving(current: Project, spec: TacticSpec, startUs: Long, endUs: Long) {
        val worded = spec.worded()
        val result = editor.addTactic(current, worded, startUs, (endUs - startUs).coerceAtLeast(MIN_CLIP_US))
        if (commit(result) && result is EditResult.Success) {
            mutableState.update { it.copy(selectedId = result.selectedClipId, tab = StudioTab.SHAPE, linking = null) }
            playFrom(startUs)
        }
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

    /** Flips the selected element side to side ([across]) or top to bottom. */
    fun mirror(across: Boolean) = update { TacticEditing.mirror(it, across) }

    /** Runs the selected arrow or line the other way. */
    fun reverse() = update { TacticEditing.reverse(it) }

    fun scale(factor: Float) {
        val frame = state.value.frame
        update { TacticEditing.scale(it, factor, frame.width, frame.height) }
    }

    /** Puts the selected element in the middle of the picture, side to side ([across]) or up and down. */
    fun centre(across: Boolean) = update { TacticEditing.centre(it, across) }

    /** Moves the selected element a little; [dx] and [dy] are parts of the frame. */
    fun nudge(dx: Float, dy: Float) = update { TacticEditing.nudge(it, dx, dy) }

    fun copyStyle() {
        copiedStyle = state.value.selected?.spec ?: return
        mutableState.update { it.copy(styleCopied = true) }
    }

    fun pasteStyle() {
        val from = copiedStyle ?: return
        update { TacticEditing.copyStyle(from, it) }
    }

    /** Selects the next element in the list, or the one before. */
    fun selectNext(forward: Boolean) {
        val elements = state.value.elements
        if (elements.isEmpty()) return
        val at = elements.indexOfFirst { it.clip.id == state.value.selectedId }
        val next = when {
            at < 0 -> if (forward) 0 else elements.lastIndex
            forward -> (at + 1) % elements.size
            else -> (at - 1 + elements.size) % elements.size
        }
        select(elements[next].clip.id)
    }

    // endregion

    // region the whole drawing

    fun toggleGuides() = mutableState.update { it.copy(guides = !it.guides) }

    /** Hides or shows every layer, as one step. */
    fun setAllHidden(hidden: Boolean) {
        val current = project ?: return
        var base = current
        for (track in state.value.elements.map { it.track }.distinctBy { it.id }) {
            if (track.muted == hidden) continue
            (editor.setTrackMuted(base, track.id, hidden) as? EditResult.Success)?.let { base = it.project }
        }
        if (base != current) commit(EditResult.Success(base, state.value.selectedId))
    }

    /** Removes every element that is not locked, as one step that one undo takes back. */
    fun clearAll() {
        val current = project ?: return
        preview.pause()
        var base = current
        for (element in state.value.elements) {
            if (element.track.locked) continue
            (editor.delete(base, element.clip.id) as? EditResult.Success)?.let { base = it.project }
        }
        if (base != current) commit(EditResult.Success(base, null))
    }

    /**
     * Adds a ready-made drawing at the playhead, as one step. Blank words are filled with [words],
     * given by the screen in the language it shows.
     */
    fun addTemplate(template: TacticTemplate, words: String) {
        val current = project ?: return
        val total = current.durationUs
        if (total <= 0 || working) return
        preview.pause()
        val frame = state.value.frame
        val position = preview.positionUs.value
        val at = position.coerceIn(0, (total - SHORTEST_NEW_US).coerceAtLeast(0))
        val length = (total - at).coerceIn(SHORTEST_NEW_US, template.lengthUs)
        var base = current
        var last: String? = null
        for (spec in template.create(0.5f, 0.5f, frame.width, frame.height)) {
            val filled = if ((spec.kind == TacticKind.LABEL || spec.kind == TacticKind.CALLOUT) && spec.text.isBlank()) {
                spec.copy(text = words)
            } else {
                spec
            }
            val added = editor.addTactic(base, filled, at, length) as? EditResult.Success ?: continue
            base = added.project
            last = added.selectedClipId
        }
        if (base != current && commit(EditResult.Success(base, last))) {
            mutableState.update {
                it.copy(armed = null, points = emptyList(), stroke = null, selectedId = last, tab = StudioTab.MOTION)
            }
            val end = minOf(at + length, total)
            if (template.moving) {
                // A play that moves is shown moving at once.
                playFrom(at)
            } else if (position >= end) {
                seekTo((end - FRAME_US).coerceAtLeast(at))
            }
        }
    }

    // endregion

    // region a still picture

    /**
     * Saves what is on screen now as a PNG in the gallery: the drawings over the picture, or the
     * drawings alone on a clear background ([withPicture] false) to lay over something else.
     */
    fun exportPng(withPicture: Boolean) {
        val current = project ?: return
        if (working) return
        preview.pause()
        // At the very end of the film nothing is on screen any more: the last frame is saved instead.
        val position = preview.positionUs.value.coerceAtMost(current.durationUs - FRAME_US).coerceAtLeast(0)
        val size = ExportMath.frameSize(current, PNG_SHORT_SIDE)
        val cues = state.value.cues
        viewModelScope.launch {
            val saved = runCatching {
                val bitmap = withContext(Dispatchers.Default) {
                    val bitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    if (withPicture) {
                        canvas.drawColor(android.graphics.Color.BLACK)
                        StillPicture.draw(appContext, current, position, canvas, size.width, size.height)
                    }
                    val scene = TacticEngine.scene(
                        cues.filter { position >= it.startUs && position < it.endUs }
                            .map { TacticShot(it.spec, position - it.startUs, it.endUs - it.startUs, settled = true) },
                        size.width, size.height,
                    )
                    renderer.draw(canvas, scene, size.width, size.height)
                    bitmap
                }
                gallery.savePng(bitmap, "montaj-pro-tactic-${System.currentTimeMillis()}")
            }.onFailure { Log.e(TAG, "Could not save the picture", it) }.isSuccess
            mutableState.update { it.copy(message = if (saved) StudioMessage.PNG_SAVED else StudioMessage.PNG_FAILED) }
        }
    }

    /**
     * Plays the moment at the playhead again in slow motion straight after it, with [words] (such as
     * "Replay") in a corner while it plays.
     */
    fun slowReplay(words: String) {
        val current = project ?: return
        if (working) return
        preview.pause()
        val at = preview.positionUs.value
        val result = editor.slowReplay(current, at, REPLAY_BEFORE_US, REPLAY_AFTER_US, REPLAY_PERCENT)
        if (result !is EditResult.Success) {
            commit(result)
            return
        }
        var next = result.project
        val replay = next.mainTrack.clips.first { it.id == result.selectedClipId }
        val frame = state.value.frame
        val label = TacticTool.TITLE_BANNER.create(0.18f, 0.1f, frame.width, frame.height).copy(text = words)
        (editor.addTactic(next, label, replay.startUs, replay.durationUs) as? EditResult.Success)?.let { next = it.project }
        if (commit(EditResult.Success(next, null))) playFrom(replay.startUs)
    }

    // endregion

    // region the user's own library

    fun loadLibrary() {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { library.list() }
            mutableState.update { it.copy(library = saved) }
        }
    }

    /** Keeps the elements chosen together, or all of them when none are, as one tactic under [name]. */
    fun saveToLibrary(name: String) {
        val now = state.value
        val elements = if (now.multi && now.group.isNotEmpty()) now.grouped else now.elements
        val tactic = TacticLibrary.of(
            "t" + UUID.randomUUID().toString().replace("-", "").take(12),
            name,
            System.currentTimeMillis(),
            elements.map { Triple(it.clip.startUs, it.clip.durationUs, it.spec) },
        ) ?: return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { library.save(tactic) }
            mutableState.update {
                it.copy(
                    message = if (ok) StudioMessage.LIBRARY_SAVED else StudioMessage.LIBRARY_FAILED,
                    library = if (ok) listOf(tactic) + it.library else it.library,
                )
            }
        }
    }

    fun deleteFromLibrary(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { library.delete(id) }
            mutableState.update { state -> state.copy(library = state.library.filterNot { it.id == id }) }
        }
    }

    /** Puts a saved tactic at the playhead, each element at its own time after it, as one step. */
    fun addFromLibrary(tactic: SavedTactic) {
        val current = project ?: return
        val total = current.durationUs
        if (total <= 0 || working) return
        preview.pause()
        val at = preview.positionUs.value.coerceIn(0, (total - SHORTEST_NEW_US).coerceAtLeast(0))
        var base = current
        var last: String? = null
        for (piece in tactic.pieces) {
            val start = at + piece.offsetUs
            if (start > total - SHORTEST_NEW_US) continue
            val length = piece.lengthUs.coerceAtMost(total - start).coerceAtLeast(SHORTEST_NEW_US)
            val added = editor.addTactic(base, piece.spec, start, length) as? EditResult.Success ?: continue
            base = added.project
            last = added.selectedClipId
        }
        if (base != current && commit(EditResult.Success(base, last))) {
            mutableState.update { it.copy(armed = null, points = emptyList(), stroke = null, selectedId = last) }
            playFrom(at)
        }
    }

    // endregion

    // region choosing several

    private fun gridCell(): Pair<Float, Float> {
        val now = state.value
        return TacticArrange.cell(now.grid, now.frame.width, now.frame.height)
    }

    fun setGrid(step: GridStep) = mutableState.update { it.copy(grid = step) }

    /** Turns choosing several on, starting from the element already chosen, or off. */
    fun toggleMulti() {
        if (working) return
        mutableState.update {
            if (it.multi) {
                it.copy(multi = false, group = emptySet())
            } else {
                it.copy(multi = true, group = setOfNotNull(it.selectedId), selectedId = null, armed = null,
                    points = emptyList(), stroke = null, listOpen = false)
            }
        }
    }

    fun toggleInGroup(id: String) = mutableState.update {
        it.copy(group = if (id in it.group) it.group - id else it.group + id)
    }

    fun chooseAll() = mutableState.update { state ->
        state.copy(group = state.elements.filterNot { it.track.locked }.mapTo(mutableSetOf()) { it.clip.id })
    }

    fun clearGroup() = mutableState.update { it.copy(group = emptySet()) }

    /** Moves each element by its own amount, as one change. */
    private fun moveGroup(moves: List<Pair<GroupBase, Pair<Float, Float>>>, coalesceKey: String?) {
        val current = project ?: return
        var base = current
        for ((element, by) in moves) {
            val moved = TacticEditing.moveBy(element.spec, by.first, by.second, element.atUs)
            (editor.updateTactic(base, element.id, moved) as? EditResult.Success)?.let { base = it.project }
        }
        if (base != current) commit(EditResult.Success(base, state.value.selectedId), coalesceKey)
    }

    private fun groupBases(): List<GroupBase> {
        val position = preview.positionUs.value
        return state.value.grouped.filterNot { it.track.locked }.mapNotNull { element ->
            localUs(element.clip, position)?.let { GroupBase(element.clip.id, element.spec, it) }
        }
    }

    fun alignGroup(edge: AlignEdge) {
        preview.pause()
        val bases = groupBases()
        val moves = TacticArrange.align(bases.map { TacticArrange.centre(it.spec, it.atUs) }, edge)
        moveGroup(bases.zip(moves), null)
    }

    fun distributeGroup(across: Boolean) {
        preview.pause()
        val bases = groupBases()
        val moves = TacticArrange.distribute(bases.map { TacticArrange.centre(it.spec, it.atUs) }, across)
        moveGroup(bases.zip(moves), null)
    }

    /** One step for everything chosen, so that one undo takes it back. */
    private fun forGroup(change: (Project, StudioElement) -> EditResult): Project? {
        val current = project ?: return null
        var base = current
        for (element in state.value.grouped) {
            (change(base, element) as? EditResult.Success)?.let { base = it.project }
        }
        return base.takeIf { it != current }
    }

    fun colourGroup(argb: Int) {
        val next = forGroup { base, element ->
            if (element.track.locked) EditResult.Rejected(RejectReason.TRACK_LOCKED)
            else editor.updateTactic(base, element.clip.id, element.spec.copy(style = element.spec.style.copy(color = argb)))
        } ?: return
        commit(EditResult.Success(next, state.value.selectedId))
    }

    fun setGroupHidden(hidden: Boolean) {
        val next = forGroup { base, element -> editor.setTrackMuted(base, element.track.id, hidden) } ?: return
        commit(EditResult.Success(next, state.value.selectedId))
    }

    fun setGroupLocked(locked: Boolean) {
        val next = forGroup { base, element -> editor.setTrackLocked(base, element.track.id, locked) } ?: return
        commit(EditResult.Success(next, state.value.selectedId))
    }

    fun deleteGroup() {
        preview.pause()
        val next = forGroup { base, element ->
            if (element.track.locked) EditResult.Rejected(RejectReason.TRACK_LOCKED) else editor.delete(base, element.clip.id)
        } ?: return
        if (commit(EditResult.Success(next, null))) mutableState.update { it.copy(group = emptySet()) }
    }

    /** Copies of everything chosen, a little to the side, which become the new group. */
    fun duplicateGroup() {
        val current = project ?: return
        preview.pause()
        val frame = state.value.frame
        val (cellX, cellY) = TacticArrange.cell(GridStep.MEDIUM, frame.width, frame.height)
        var base = current
        val copies = mutableSetOf<String>()
        for (element in state.value.grouped) {
            val copy = TacticEditing.nudge(element.spec, cellX, cellY)
            val added = editor.addTactic(base, copy, element.clip.startUs, element.clip.durationUs) as? EditResult.Success ?: continue
            base = added.project
            added.selectedClipId?.let(copies::add)
        }
        if (base != current && commit(EditResult.Success(base, null))) mutableState.update { it.copy(group = copies) }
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

        /** How often the picture moves on while following: often enough to look like it plays. */
        const val LIVE_EVERY_MS = 300L
    }
}

/** The tools chosen last, kept while the app runs so that each studio opens with them. */
internal object RecentTools {
    private const val MOST = 8

    @Volatile
    var list: List<TacticTool> = emptyList()
        private set

    fun use(tool: TacticTool) {
        list = (listOf(tool) + (list - tool)).take(MOST)
    }
}
