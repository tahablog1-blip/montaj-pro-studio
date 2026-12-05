package com.montajpro.core.quran

import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.TimelineEditor
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.ColorAdjustment
import com.montajpro.core.model.ColorSpec
import com.montajpro.core.model.EdgeMotion
import com.montajpro.core.model.MAX_STILL_US
import com.montajpro.core.model.MIN_CLIP_US
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.MotionSpec
import com.montajpro.core.model.Project
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.US_PER_SECOND
import com.montajpro.core.model.VerseRef

/** The most ayat one video holds, which keeps it small enough to edit and export on a phone. */
const val MAX_AYAT_PER_VIDEO = 100

/** Whether the basmala is recited and written before the first ayah chosen. */
fun needsBasmala(surah: Int, from: Int, wanted: Boolean): Boolean = wanted && from == 1 && surah != 1 && surah != 9

/** The audio files a video needs, as places among all ayat. The basmala is al-Fatiha's first. */
fun audioNeeded(surah: Int, from: Int, to: Int, basmala: Boolean): List<Int> {
    val first = if (needsBasmala(surah, from, basmala)) listOf(1) else emptyList()
    return first + (from..to).map { ayahNumber(surah, it) }
}

/** Whether a piece of Quran text set in [style] fits the room an ayah has in a frame of [aspect]. */
fun interface VerseFitter {
    fun fits(text: String, style: TextStyleSpec, aspect: AspectRatio): Boolean
}

data class QuranRequest(
    val surah: Int,
    val from: Int,
    val to: Int,
    val reciter: Reciter,
    /** Each ayah's recitation, by its place among all ayat; see [audioNeeded]. */
    val audio: Map<Int, MediaRef>,
    val look: QuranLook,
    val aspect: AspectRatio,
    /** The drawn background, or the user's pictures and videos, which are taken in turn. */
    val background: List<MediaRef>,
    val font: String = QuranFonts.DEFAULT,
    val basmala: Boolean = true,
    val surahName: Boolean = true,
    val reciterName: Boolean = true,
    val ayahNumbers: Boolean = true,
    /** The language of the two names written around the ayat; the ayat are always Arabic. */
    val arabic: Boolean = true,
)

/**
 * Builds an ordinary project from a choice of ayat: the recitation on the voice track, each ayah on
 * screen while it is recited, and a background under them as long as the recitation. All of it can
 * be moved and restyled in the editor afterwards, except the words of the ayat.
 */
class QuranVideoBuilder(
    private val editor: TimelineEditor,
    private val text: QuranText,
    private val fitter: VerseFitter,
) {
    private data class Line(val ref: VerseRef, val words: String, val audio: MediaRef)

    fun build(empty: Project, request: QuranRequest): Project {
        val info = SURAHS[request.surah - 1]
        require(request.from in 1..request.to && request.to <= info.ayat) { "No such ayat" }
        require(request.to - request.from < MAX_AYAT_PER_VIDEO) { "Too many ayat for one video" }
        require(request.background.isNotEmpty()) { "No background" }

        val lines = lines(request)
        val spoken = lines.sumOf { it.audio.durationUs }
        var project = background(empty.copy(aspect = request.aspect), request, spoken + TAIL_US)
        var cursor = 0L
        for (line in lines) {
            val voiced = editor.addAudio(project, line.audio, TrackType.VOICE, cursor)
            project = (voiced as? EditResult.Success)?.project ?: error("The recitation cannot be placed: $voiced")
            project = write(project, request, line, cursor)
            cursor += line.audio.durationUs
        }
        if (request.surahName) {
            val name = if (request.arabic) "سورة ${info.arabic}" else "Surah ${info.english}"
            project = caption(project, name, QuranStyles.header(request.look, request.aspect), project.durationUs)
        }
        if (request.reciterName) {
            val name = if (request.arabic) "القارئ: ${request.reciter.name.ar}" else request.reciter.name.en
            project = caption(project, name, QuranStyles.reciter(request.look, request.aspect), project.durationUs)
        }
        return project
    }

    private fun lines(request: QuranRequest): List<Line> {
        fun audio(number: Int) = requireNotNull(request.audio[number]) { "Ayah $number has no recitation" }
        val opening = if (needsBasmala(request.surah, request.from, request.basmala)) {
            val words = checkNotNull(text.basmala(request.surah))
            listOf(Line(VerseRef(request.surah, 0), words, audio(1)))
        } else {
            emptyList()
        }
        return opening + (request.from..request.to).map {
            Line(VerseRef(request.surah, it), text.ayah(request.surah, it), audio(ayahNumber(request.surah, it)))
        }
    }

    /** Puts the pages of one ayah on screen for as long as it is recited. */
    private fun write(project: Project, request: QuranRequest, line: Line, startUs: Long): Project {
        // The basmala has no number of its own.
        val mark = if (request.ayahNumbers && line.ref.ayah > 0) ayahTail(line.ref.ayah) else ""
        val (pages, style) = pages(line.words, mark, request)
        var result = project
        var cursor = startUs
        for ((index, length) in VersePages.timings(pages, line.audio.durationUs).withIndex()) {
            val words = pages[index] + if (index == pages.lastIndex) mark else ""
            val added = editor.addText(result, words, cursor, style, length) as? EditResult.Success
                ?: error("An ayah cannot be placed")
            val id = checkNotNull(added.selectedClipId)
            val fade = minOf(FADE_US, length / 3)
            val motion = MotionSpec(enter = EdgeMotion.FADE, enterUs = fade, exit = EdgeMotion.FADE, exitUs = fade)
            val moved = (editor.setMotion(added.project, id, motion) as? EditResult.Success)?.project ?: added.project
            result = mark(moved, id, line.ref)
            cursor += length
        }
        return result
    }

    private fun mark(project: Project, clipId: String, ref: VerseRef): Project = project.copy(
        tracks = project.tracks.map { track ->
            track.copy(clips = track.clips.map { if (it.id == clipId) it.copy(verse = ref) else it })
        },
    )

    /** The whole ayah at the largest size that fits, or else pages of it at one comfortable size. */
    private fun pages(words: String, mark: String, request: QuranRequest): Pair<List<String>, TextStyleSpec> {
        for (size in SIZES) {
            val style = QuranStyles.verse(request.font, request.look, size)
            if (fitter.fits(words + mark, style, request.aspect)) return listOf(words) to style
        }
        val style = QuranStyles.verse(request.font, request.look, PAGE_SIZE)
        return VersePages.split(words) { fitter.fits(it + mark, style, request.aspect) } to style
    }

    /** A line that stays for the whole video; a very long video gets it in several clips. */
    private fun caption(project: Project, words: String, style: TextStyleSpec, lengthUs: Long): Project {
        var result = project
        var cursor = 0L
        while (lengthUs - cursor >= MIN_CLIP_US) {
            val length = minOf(lengthUs - cursor, MAX_STILL_US)
            result = (editor.addText(result, words, cursor, style, length) as? EditResult.Success)?.project ?: break
            cursor += length
        }
        return result
    }

    /** Lays [media] end to end until [lengthUs] is covered, taking them again from the start. */
    private fun background(empty: Project, request: QuranRequest, lengthUs: Long): Project {
        val media = request.background.filter { it.kind != MediaKind.AUDIO }
        val onlyPictures = media.all { it.kind == MediaKind.IMAGE }
        // Pictures share the time between them; one picture simply stays.
        val share = if (onlyPictures) maxOf(lengthUs / media.size, SHORTEST_SHARE_US) else PICTURE_US
        var project = empty
        var covered = 0L
        var index = 0
        while (lengthUs - covered >= MIN_CLIP_US) {
            val item = media[index % media.size]
            val whole = if (item.kind == MediaKind.IMAGE) share else item.durationUs
            var wanted = minOf(whole, lengthUs - covered, MAX_STILL_US)
            // A remainder too short to be a clip of its own goes to this one where it can.
            val left = lengthUs - covered - wanted
            if (item.kind == MediaKind.IMAGE && left in 1 until SHORTEST_SHARE_US) wanted += left
            val added = editor.appendToMain(project, listOf(item)) as? EditResult.Success ?: break
            val id = added.project.mainTrack.clips.last().id
            val current = added.project.mainTrack.clips.last().durationUs
            project = (editor.trimEnd(added.project, id, wanted - current) as? EditResult.Success)?.project ?: added.project
            project = dress(project, id, request.look)
            covered = project.durationUs
            index++
            check(index <= MAX_BACKGROUND_CLIPS) { "The background is too short to repeat" }
        }
        return project
    }

    private fun dress(project: Project, clipId: String, look: QuranLook): Project {
        var result = project
        fun apply(edit: EditResult) {
            if (edit is EditResult.Success) result = edit.project
        }
        apply(editor.setFill(result, clipId, true))
        if (look.ownMedia) {
            // Only the recitation is heard, and the picture is dimmed so the words stand out.
            apply(editor.setVolume(result, clipId, 0))
            apply(editor.setColor(result, clipId, ColorSpec(adjustments = mapOf(ColorAdjustment.BRIGHTNESS to DIM))))
        }
        return result
    }

    private companion object {
        val SIZES = listOf(88, 78, 70, 62)
        const val PAGE_SIZE = 66
        const val DIM = -40
        const val FADE_US = 300_000L
        const val TAIL_US = US_PER_SECOND * 6 / 10
        const val PICTURE_US = 4 * US_PER_SECOND
        const val SHORTEST_SHARE_US = 2 * US_PER_SECOND
        const val MAX_BACKGROUND_CLIPS = 400
    }
}

/** The sign that closes an ayah in the mushaf, holding its number. */
fun ayahMark(ayah: Int): String = "۝" + ayah.toString().map { '٠' + (it - '0') }.joinToString("")

/** What follows the last word of an ayah: its mark, which stays on the same line as that word. */
fun ayahTail(ayah: Int): String = "\u00A0" + ayahMark(ayah)

/** How the words of a Quran video look; the maker's preview uses the same. */
object QuranStyles {
    /** The size of an ayah short enough to stand whole. */
    const val VERSE_SIZE = 88
    private const val VERSE_WIDTH_PERCENT = 86

    fun verse(font: String, look: QuranLook, size: Int = VERSE_SIZE): TextStyleSpec = TextStyleSpec(
        font = QuranFonts.byId(font).id,
        sizePermille = (size * QuranFonts.byId(font).scale).toInt(),
        colorArgb = look.textArgb,
        bold = false,
        shadow = look.shadow,
        shadowBlurPermille = 160,
        lineSpacingPercent = QuranFonts.byId(font).lineSpacingPercent,
        maxWidthPercent = VERSE_WIDTH_PERCENT,
        posYPermille = 500,
    )

    fun header(look: QuranLook, aspect: AspectRatio): TextStyleSpec = TextStyleSpec(
        font = "cairo",
        sizePermille = 52,
        colorArgb = look.accentArgb,
        shadow = look.shadow,
        posYPermille = if (aspect.w >= aspect.h) 110 else 140,
    )

    fun reciter(look: QuranLook, aspect: AspectRatio): TextStyleSpec = TextStyleSpec(
        font = "cairo",
        sizePermille = 34,
        colorArgb = look.mutedArgb,
        bold = false,
        shadow = look.shadow,
        posYPermille = if (aspect.w >= aspect.h) 910 else 870,
    )
}
