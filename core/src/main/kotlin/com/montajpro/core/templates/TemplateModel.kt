package com.montajpro.core.templates

import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.TimelineEditor
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.ClipEffect
import com.montajpro.core.model.ColorFilter
import com.montajpro.core.model.ColorSpec
import com.montajpro.core.model.EdgeMotion
import com.montajpro.core.model.LoopMotion
import com.montajpro.core.model.MIN_CLIP_US
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.MotionSpec
import com.montajpro.core.model.Project
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.TransitionKind
import com.montajpro.core.model.TransitionSpec
import com.montajpro.core.model.US_PER_MS

/** Words in both languages of the app. */
data class Said(val ar: String, val en: String) {
    fun of(arabic: Boolean): String = if (arabic) ar else en
}

enum class TemplateCategory {
    SOCIAL, BUSINESS, VLOG, LEARN, OCCASION, CHANNEL,
    SPORTS, RELIGION, SHOP, FOOD, TRAVEL, PODCAST, KIDS, FUN,
    MINE,
}

/** How one of the user's pictures or videos is cut, moved and coloured. */
data class ShotStyle(
    /** A picture stays this long. A video is cut to it, or kept whole when it is shorter. */
    val durationMs: Int,
    /** The change into this shot; the first shot has none. */
    val transition: TransitionKind = TransitionKind.NONE,
    val transitionMs: Int = 500,
    val loop: LoopMotion = LoopMotion.NONE,
    val loopPercent: Int = 40,
    val filter: ColorFilter = ColorFilter.NONE,
    val filterPercent: Int = 100,
    val effects: List<ClipEffect> = emptyList(),
)

/** When a line of text is on screen. */
sealed interface Moment {
    data object Whole : Moment
    data object Opening : Moment
    data object Closing : Moment

    /** Counted from 0. The line is left out when there are not that many shots. */
    data class Shot(val index: Int) : Moment
}

/** One line the user can rewrite before the project is made. */
data class TextSlot(
    val id: String,
    /** What the line is for, shown above its box. */
    val label: Said,
    /** What stands there until the user writes something else. */
    val sample: Said,
    val moment: Moment,
    val style: TextStyleSpec,
    val enter: EdgeMotion = EdgeMotion.FADE,
    val exit: EdgeMotion = EdgeMotion.FADE,
    val loop: LoopMotion = LoopMotion.NONE,
    val delayMs: Int = 150,
)

data class MontageTemplate(
    val id: String,
    val category: TemplateCategory,
    val name: Said,
    val about: Said,
    val aspect: AspectRatio,
    val minShots: Int,
    val maxShots: Int,
    /** Taken in turn, and from the start again when there are more shots than styles. */
    val styles: List<ShotStyle>,
    val texts: List<TextSlot>,
    /** Two colours that stand for the template where there is no picture of the user's yet. */
    val topArgb: Long,
    val bottomArgb: Long,
) {
    fun style(index: Int): ShotStyle = styles[index % styles.size]

    /** The lines that appear in a film of [shots] shots. */
    fun textsFor(shots: Int): List<TextSlot> =
        texts.filter { slot -> (slot.moment as? Moment.Shot)?.let { it.index < shots } ?: true }

    /** The length of the film when every shot is a picture. */
    fun lengthUs(shots: Int): Long = (0 until shots).sumOf { style(it).durationMs * US_PER_MS }
}

/** What the user brought to a template. */
data class TemplateChoice(
    /** Pictures and videos, in the order they are to appear. */
    val media: List<MediaRef>,
    /** By [TextSlot.id]. An absent one keeps its sample; a blank one is left out. */
    val texts: Map<String, String> = emptyMap(),
    val arabic: Boolean = true,
    /** Crops each shot to the frame instead of leaving bars beside it. */
    val fill: Boolean = true,
    val music: MediaRef? = null,
)

/**
 * Turns a template and the user's media into an ordinary project, using the same editing
 * operations as the editor, so that everything it makes can be changed there afterwards.
 */
class TemplateBuilder(private val editor: TimelineEditor) {

    /** @param empty a new project with nothing on it. */
    fun build(empty: Project, template: MontageTemplate, choice: TemplateChoice): Project {
        val pictures = choice.media.filter { it.kind != MediaKind.AUDIO }.take(template.maxShots)
        var project = editor.appendToMain(empty.copy(aspect = template.aspect), pictures)
            .or(empty.copy(aspect = template.aspect))
        project.mainTrack.clips.map { it.id }.forEachIndexed { index, id ->
            project = dress(project, id, index, template.style(index), choice.fill)
        }
        val shots = project.mainTrack.clips.size
        if (shots == 0) return project
        for (slot in template.textsFor(shots)) {
            project = write(project, slot, (choice.texts[slot.id] ?: slot.sample.of(choice.arabic)).trim())
        }
        choice.music?.let { project = addMusic(project, it) }
        return project
    }

    private fun dress(project: Project, clipId: String, index: Int, style: ShotStyle, fill: Boolean): Project {
        val length = project.findClip(clipId)?.second?.durationUs ?: return project
        var result = editor.trimEnd(project, clipId, style.durationMs * US_PER_MS - length).or(project)
        if (style.loop != LoopMotion.NONE) {
            val motion = MotionSpec(loop = style.loop, loopPercent = style.loopPercent)
            result = editor.setMotion(result, clipId, motion).or(result)
        }
        if (style.filter != ColorFilter.NONE) {
            val color = ColorSpec(filter = style.filter, filterPercent = style.filterPercent)
            result = editor.setColor(result, clipId, color).or(result)
        }
        if (style.effects.isNotEmpty()) result = editor.replaceEffects(result, clipId, style.effects).or(result)
        if (index > 0 && style.transition != TransitionKind.NONE) {
            // A change never takes more than half of the shorter of the two shots it joins.
            val clips = result.mainTrack.clips
            val room = minOf(clips[index - 1].durationUs, clips[index].durationUs) / 2
            val transition = TransitionSpec(style.transition, minOf(style.transitionMs * US_PER_MS, room))
            result = editor.setTransition(result, clipId, transition).or(result)
        }
        if (fill) result = editor.setFill(result, clipId, true).or(result)
        return result
    }

    private fun write(project: Project, slot: TextSlot, words: String): Project {
        if (words.isEmpty()) return project
        val clips = project.mainTrack.clips
        val (from, until) = when (val moment = slot.moment) {
            Moment.Whole -> 0L to project.durationUs
            Moment.Opening -> clips.first().let { it.startUs to it.endUs }
            Moment.Closing -> clips.last().let { it.startUs to it.endUs }
            is Moment.Shot -> clips[moment.index].let { it.startUs to it.endUs }
        }
        // A late arrival never takes more than half of the time the line has.
        val start = from + minOf(slot.delayMs * US_PER_MS, (until - from) / 2)
        val added = editor.addText(project, words, start, slot.style, until - start) as? EditResult.Success
            ?: return project
        val id = added.selectedClipId ?: return added.project
        val motion = MotionSpec(enter = slot.enter, exit = slot.exit, loop = slot.loop)
        return editor.setMotion(added.project, id, motion).or(added.project)
    }

    /** Repeats a short piece until the film ends, cuts it there and fades it out. */
    private fun addMusic(project: Project, music: MediaRef): Project {
        var result = project
        val total = result.durationUs
        var cursor = 0L
        var last: String? = null
        var copies = 0
        while (total - cursor >= MIN_CLIP_US && copies < MAX_MUSIC_COPIES) {
            val added = editor.addAudio(result, music, TrackType.MUSIC, cursor) as? EditResult.Success ?: break
            val id = added.selectedClipId ?: break
            result = added.project
            val over = cursor + music.durationUs - total
            if (over > 0) result = editor.trimEnd(result, id, -over).or(result)
            // Quieter under clips that have their own sound, which may be someone speaking.
            if (result.mainTrack.clips.any { it.media?.kind == MediaKind.VIDEO && it.media.hasAudio }) {
                result = editor.setVolume(result, id, MUSIC_UNDER_SOUND_PERCENT).or(result)
            }
            last = id
            cursor += music.durationUs
            copies++
        }
        val end = last?.let { result.findClip(it)?.second } ?: return result
        return editor.setFades(result, end.id, 0, minOf(MUSIC_FADE_US, end.durationUs)).or(result)
    }

    private fun EditResult.or(fallback: Project): Project =
        (this as? EditResult.Success)?.project ?: fallback

    private companion object {
        const val MAX_MUSIC_COPIES = 40
        const val MUSIC_UNDER_SOUND_PERCENT = 35
        const val MUSIC_FADE_US = 1_000_000L
    }
}
