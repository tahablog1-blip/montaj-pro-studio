package com.montajpro.feature.editor

import com.montajpro.ai.SmartCameraEngine
import com.montajpro.core.audio.SoundAnalysis
import com.montajpro.core.camera.AutoCamera
import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.TimelineEditor
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.Clip
import com.montajpro.core.model.LoopMotion
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.Project
import com.montajpro.core.model.TransformValue
import com.montajpro.core.model.TransitionSpec
import com.montajpro.ui.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The tools of the automatic camera panel, in the order they are shown. */
enum class CameraTool { STEADY, VERTICAL, TALK_ZOOM, HIGHLIGHTS, MONTAGE }

data class CameraState(
    val running: CameraTool? = null,
    val progress: Float = 0f,
    /** What the last tool did, with [count] where the text has a number. */
    val done: Int? = null,
    val count: Int = 0,
    val problem: Int? = null,
)

/**
 * The automatic camera: steadies a shaky clip, turns a wide film into a tall one that follows the main
 * person, zooms in while someone talks, keeps the loudest moments of a match and dresses a montage.
 * Everything runs on the phone.
 */
class CameraController(
    private val scope: CoroutineScope,
    private val engine: SmartCameraEngine,
    private val editor: TimelineEditor,
    private val project: () -> Project?,
    private val selected: () -> Clip?,
    private val peaks: suspend (String) -> ByteArray?,
    private val apply: (Project) -> Unit,
) {
    private val mutable = MutableStateFlow(CameraState())
    val state: StateFlow<CameraState> = mutable.asStateFlow()
    private var job: Job? = null

    fun refresh() = mutable.update { if (it.running == null) CameraState() else it }

    fun cancel() {
        job?.cancel()
        mutable.update { it.copy(running = null, progress = 0f) }
    }

    fun run(tool: CameraTool) {
        if (job?.isActive == true) return
        mutable.value = CameraState(running = tool)
        job = scope.launch {
            try {
                when (tool) {
                    CameraTool.STEADY -> steady()
                    CameraTool.VERTICAL -> vertical()
                    CameraTool.TALK_ZOOM -> talkZoom()
                    CameraTool.HIGHLIGHTS -> highlights()
                    CameraTool.MONTAGE -> montage()
                }
            } catch (e: CancellationException) {
                mutable.update { it.copy(running = null, progress = 0f) }
                throw e
            } catch (e: Exception) {
                finish(problem = R.string.camera_failed)
            }
        }
    }

    private suspend fun steady() {
        val clip = videoClip() ?: return
        val looks = engine.shake(clip.media!!.uri, clip.sourceInUs, clip.sourceOutUs, ::progress)
        val steady = AutoCamera.steady(looks) ?: return finish(done = R.string.camera_already_steady)
        val latest = project() ?: return
        val now = latest.findClip(clip.id)?.second ?: return
        val keys = now.transformKeys - TransformValue.X - TransformValue.Y - TransformValue.SCALE + steady.keys
        val transform = now.transform + (TransformValue.SCALE to steady.scale)
        val result = editor.setTransform(latest, clip.id, now.copy(transform = transform, transformKeys = keys))
        if (result is EditResult.Success) apply(result.project)
        finish(done = R.string.camera_steady_done)
    }

    private suspend fun vertical() {
        val start = project() ?: return
        var current = (editor.setAspect(start, AspectRatio.R9_16) as? EditResult.Success)?.project ?: start
        val clips = current.mainTrack.clips.filter { it.media?.kind == MediaKind.VIDEO || it.media?.kind == MediaKind.IMAGE }
        if (clips.isEmpty()) return finish(problem = R.string.camera_no_clips)
        var moved = 0
        clips.forEachIndexed { index, clip ->
            val media = clip.media!!
            if (media.width <= 0 || media.height <= 0) return@forEachIndexed
            val turned = clip.rotationDegrees % 180 != 0
            val aspect = if (turned) media.height.toFloat() / media.width else media.width.toFloat() / media.height
            val cover = AutoCamera.cover(aspect, VERTICAL_ASPECT) ?: return@forEachIndexed
            val follow = if (media.kind == MediaKind.VIDEO) {
                val looks = engine.people(media.uri, clip.sourceInUs, clip.sourceOutUs) { part ->
                    progress((index + part) / clips.size)
                }
                AutoCamera.follow(looks, cover)
            } else {
                emptyList()
            }
            if (clip.fillFrame) current = (editor.setFill(current, clip.id, false) as? EditResult.Success)?.project ?: current
            val now = current.findClip(clip.id)?.second ?: return@forEachIndexed
            val keys = now.transformKeys - TransformValue.X - TransformValue.SCALE +
                (if (follow.isEmpty()) emptyMap() else mapOf(TransformValue.X to follow))
            val transform = now.transform - TransformValue.X + (TransformValue.SCALE to cover.scale)
            val result = editor.setTransform(current, clip.id, now.copy(transform = transform, transformKeys = keys))
            if (result is EditResult.Success) {
                current = result.project
                moved++
            }
            progress((index + 1f) / clips.size)
        }
        apply(current)
        finish(done = R.string.camera_vertical_done, count = moved)
    }

    private suspend fun talkZoom() {
        val clip = videoClip() ?: return
        val levels = peaks(clip.media!!.uri) ?: return finish(problem = R.string.camera_no_talk)
        val keys = AutoCamera.talkZoom(SoundAnalysis.speech(levels), clip.sourceInUs, clip.sourceOutUs)
        if (keys.isEmpty()) return finish(problem = R.string.camera_no_talk)
        val latest = project() ?: return
        val now = latest.findClip(clip.id)?.second ?: return
        val result = editor.setTransform(
            latest,
            clip.id,
            now.copy(transform = now.transform - TransformValue.SCALE, transformKeys = now.transformKeys + (TransformValue.SCALE to keys)),
        )
        if (result is EditResult.Success) apply(result.project)
        finish(done = R.string.camera_talk_done, count = keys.size / 2)
    }

    private suspend fun highlights() {
        val clip = videoClip() ?: return
        val uri = clip.media!!.uri
        val levels = peaks(uri) ?: return finish(problem = R.string.camera_too_short)
        val cuts = AutoCamera.highlights(levels, clip.sourceInUs, clip.sourceOutUs)
        if (cuts.isEmpty()) return finish(problem = R.string.camera_too_short)
        val latest = project() ?: return
        val result = editor.cutOutRanges(latest, clip.id, cuts)
        if (result !is EditResult.Success) return finish(problem = R.string.camera_failed)
        apply(result.project)
        val kept = result.project.mainTrack.clips.count { it.media?.uri == uri } -
            latest.mainTrack.clips.count { it.media?.uri == uri } + 1
        finish(done = R.string.camera_highlights_done, count = kept.coerceAtLeast(1))
    }

    private fun montage() {
        val current = project() ?: return
        val (dressed, count) = dressMontage(editor, current)
        if (count == 0) return finish(problem = R.string.camera_no_clips)
        apply(dressed)
        finish(done = R.string.camera_montage_done, count = count)
    }

    private fun videoClip(): Clip? {
        val clip = selected()
        val main = project()?.mainTrack?.clips?.any { it.id == clip?.id } == true
        if (clip == null || !main || clip.media?.kind != MediaKind.VIDEO) {
            finish(problem = R.string.camera_pick_clip)
            return null
        }
        return clip
    }

    private fun progress(part: Float) = mutable.update { it.copy(progress = part.coerceIn(0f, 1f)) }

    private fun finish(done: Int? = null, count: Int = 0, problem: Int? = null) =
        mutable.update { CameraState(done = done, count = count, problem = problem) }

    private companion object {
        const val VERTICAL_ASPECT = 9f / 16f
    }
}

/**
 * Gives every clip of the video track a soft moving look, and every cut but the first a short
 * transition, taking turns through a few that fit together. Returns the project and how many clips
 * were dressed.
 */
internal fun dressMontage(editor: TimelineEditor, project: Project): Pair<Project, Int> {
    var current = project
    var count = 0
    project.mainTrack.clips.forEachIndexed { index, clip ->
        if (clip.media == null) return@forEachIndexed
        if (clip.motion.loop == LoopMotion.NONE) {
            val motion = clip.motion.copy(
                loop = AutoCamera.MONTAGE_MOTIONS[index % AutoCamera.MONTAGE_MOTIONS.size],
                loopPercent = MONTAGE_LOOP_PERCENT,
            )
            (editor.setMotion(current, clip.id, motion) as? EditResult.Success)?.let { current = it.project }
        }
        if (index > 0) {
            val kind = AutoCamera.MONTAGE_TRANSITIONS[(index - 1) % AutoCamera.MONTAGE_TRANSITIONS.size]
            (editor.setTransition(current, clip.id, TransitionSpec(kind, MONTAGE_TRANSITION_US)) as? EditResult.Success)
                ?.let { current = it.project }
        }
        count++
    }
    return current to count
}

private const val MONTAGE_LOOP_PERCENT = 35
private const val MONTAGE_TRANSITION_US = 350_000L
