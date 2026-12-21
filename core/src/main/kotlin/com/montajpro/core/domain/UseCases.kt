package com.montajpro.core.domain

import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.TimelineEditor
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType
import com.montajpro.core.quran.QuranRequest
import com.montajpro.core.quran.QuranText
import com.montajpro.core.quran.QuranVideoBuilder
import com.montajpro.core.quran.VerseFitter
import com.montajpro.core.subtitle.Srt
import com.montajpro.core.subtitle.SubtitleCue
import com.montajpro.core.templates.MontageTemplate
import com.montajpro.core.templates.TemplateBuilder
import com.montajpro.core.templates.TemplateChoice

/** Creates a project and places the chosen media on the right tracks. */
class CreateProjectWithMedia(
    private val repository: ProjectRepository,
    private val editor: TimelineEditor,
) {
    /** With [photoUs], each photo stays that long on the film, as a base to draw an analysis on. */
    suspend operator fun invoke(name: String, media: List<MediaRef>, photoUs: Long? = null): Project {
        val empty = repository.create(name, AspectRatio.ORIGINAL)
        var filled = AddMedia(editor)(empty, media, atUs = 0)
        if (photoUs != null) filled = LengthenPhotos(editor)(filled, photoUs)
        repository.save(filled)
        return filled
    }
}

/** Creates a project that is already cut, moved and titled as a template says. */
class CreateProjectFromTemplate(
    private val repository: ProjectRepository,
    private val editor: TimelineEditor,
) {
    suspend operator fun invoke(name: String, template: MontageTemplate, choice: TemplateChoice): Project {
        val empty = repository.create(name, template.aspect)
        val built = TemplateBuilder(editor).build(empty, template, choice)
        repository.save(built)
        return built
    }
}

/** Creates a project from a choice of ayat, a reciter and a look. */
class CreateQuranVideo(
    private val repository: ProjectRepository,
    private val editor: TimelineEditor,
    private val fitter: VerseFitter,
) {
    suspend operator fun invoke(name: String, text: QuranText, request: QuranRequest): Project {
        val empty = repository.create(name, request.aspect)
        val built = QuranVideoBuilder(editor, text, fitter).build(empty, request)
        repository.save(built)
        return built
    }
}

/** Makes every photo of the main track last [lengthUs], so a drawing on it has time to move. */
class LengthenPhotos(private val editor: TimelineEditor) {
    operator fun invoke(project: Project, lengthUs: Long): Project {
        var result = project
        val photos = project.mainTrack.clips.filter { it.media?.kind == com.montajpro.core.model.MediaKind.IMAGE }.map { it.id }
        for (id in photos) {
            val clip = result.mainTrack.clips.firstOrNull { it.id == id } ?: continue
            val more = lengthUs - clip.durationUs
            if (more == 0L) continue
            (editor.trimEnd(result, id, more) as? EditResult.Success)?.let { result = it.project }
        }
        return result
    }
}

/** Pictures go to the main track in selection order; sounds go to the music track. */
class AddMedia(private val editor: TimelineEditor) {
    operator fun invoke(project: Project, media: List<MediaRef>, atUs: Long): Project {
        var result = project
        val pictures = media.filter { it.kind != com.montajpro.core.model.MediaKind.AUDIO }
        if (pictures.isNotEmpty()) {
            (editor.appendToMain(result, pictures) as? EditResult.Success)?.let { result = it.project }
        }
        var cursor = atUs
        for (sound in media.filter { it.kind == com.montajpro.core.model.MediaKind.AUDIO }) {
            val added = editor.addAudio(result, sound, TrackType.MUSIC, cursor) as? EditResult.Success ?: continue
            result = added.project
            cursor += sound.durationUs
        }
        return result
    }
}

class SubtitleExchange(private val editor: TimelineEditor) {
    fun export(project: Project): String = Srt.write(
        project.tracks.filter { it.type == TrackType.TEXT }
            .flatMap { it.clips }
            .mapNotNull { clip -> clip.text?.let { SubtitleCue(clip.startUs, clip.endUs, it) } },
    )

    /** Returns the updated project and how many cues were added. */
    fun import(project: Project, srt: String): Pair<Project, Int> = addCues(project, Srt.parse(srt))

    /** Adds each cue as a caption on the text track; returns the project and how many were added. */
    fun addCues(project: Project, cues: List<SubtitleCue>): Pair<Project, Int> {
        var result = project
        var count = 0
        for (cue in cues) {
            val added = editor.addText(
                result,
                cue.text,
                cue.startUs,
                style = com.montajpro.core.model.TextStyleSpec(sizePermille = 55, posYPermille = 850),
                durationUs = cue.endUs - cue.startUs,
            ) as? EditResult.Success ?: continue
            result = added.project
            count++
        }
        return result to count
    }
}
