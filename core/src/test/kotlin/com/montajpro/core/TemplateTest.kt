package com.montajpro.core

import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.domain.CreateProjectFromTemplate
import com.montajpro.core.domain.ProjectRepository
import com.montajpro.core.domain.ProjectSummary
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.Clip
import com.montajpro.core.model.MIN_CLIP_US
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.TransitionKind
import com.montajpro.core.model.US_PER_SECOND
import com.montajpro.core.render.RenderPlanner
import com.montajpro.core.templates.Moment
import com.montajpro.core.templates.MontageTemplate
import com.montajpro.core.templates.TemplateBuilder
import com.montajpro.core.templates.TemplateCatalog
import com.montajpro.core.templates.TemplateCategory
import com.montajpro.core.templates.TemplateChoice
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateTest {

    private val all = TemplateCatalog.all

    private fun build(template: MontageTemplate, choice: TemplateChoice): Project =
        TemplateBuilder(editor()).build(Project("p", "test"), template, choice)

    private fun pictures(count: Int) = (1..count).map { image("p$it") }

    private fun Project.captions(): List<Clip> = tracks.filter { it.type == TrackType.TEXT }.flatMap { it.clips }

    private fun Project.music(): List<Clip> =
        tracks.filter { it.type == TrackType.MUSIC }.flatMap { it.clips }.sortedBy { it.startUs }

    private fun template(id: String) = requireNotNull(TemplateCatalog.byId(id))

    @Test
    fun catalogIsWellFormed() {
        assertEquals(24, all.size)
        assertEquals(all.size, all.map { it.id }.distinct().size)
        assertEquals(all.size, all.map { it.name.ar }.distinct().size)
        TemplateCategory.entries.filter { it != TemplateCategory.MINE }.forEach { category ->
            assertTrue("$category", all.count { it.category == category } >= 3)
        }
        all.forEach { t ->
            assertTrue(t.id, t.minShots in 1..t.maxShots)
            assertTrue(t.id, t.styles.isNotEmpty())
            assertTrue(t.id, t.aspect != AspectRatio.ORIGINAL)
            assertEquals(t.id, t.texts.size, t.texts.map { it.id }.distinct().size)
            t.texts.forEach { slot ->
                val moment = slot.moment
                if (moment is Moment.Shot) assertTrue("${t.id}.${slot.id}", moment.index in 0 until t.maxShots)
                assertTrue(slot.sample.ar.isNotBlank() && slot.sample.en.isNotBlank())
                assertTrue(slot.label.ar.isNotBlank() && slot.label.en.isNotBlank())
                assertEquals("Cairo is the house font", "cairo", slot.style.font)
            }
        }
    }

    @Test
    fun noTwoTemplatesCutAndWriteTheSameWay() {
        val shapes = all.map { t -> listOf(t.aspect, t.styles, t.texts.map { it.style to it.moment }) }
        assertEquals(all.size, shapes.distinct().size)
    }

    @Test
    fun everyTemplateBuildsAtEveryLength() {
        for (t in all) for (shots in t.minShots..t.maxShots) {
            val label = "${t.id} x $shots"
            val project = build(t, TemplateChoice(pictures(shots)))
            val main = project.mainTrack.clips
            assertEquals(label, shots, main.size)
            assertEquals(label, t.aspect, project.aspect)
            assertEquals(label, t.lengthUs(shots), project.durationUs)
            assertTrue(label, main.all { it.fillFrame })
            assertEquals(label, TransitionKind.NONE, main.first().transition.kind)
            main.forEachIndexed { i, clip ->
                if (i > 0) assertEquals(label, t.style(i).transition, clip.transition.kind)
                assertEquals(label, t.style(i).filter, clip.color.filter)
                assertEquals(label, t.style(i).loop, clip.motion.loop)
                assertEquals(label, t.style(i).effects.map { it.type }, clip.effects.map { it.type })
            }
            val captions = project.captions()
            assertEquals(label, t.textsFor(shots).size, captions.size)
            captions.forEach {
                assertTrue(label, it.startUs >= 0 && it.endUs <= project.durationUs && it.durationUs >= MIN_CLIP_US)
            }
            project.tracks.forEach { track ->
                val sorted = track.clips.sortedBy { it.startUs }
                sorted.zipWithNext().forEach { (a, b) -> assertTrue(label, a.endUs <= b.startUs) }
            }
            val ids = project.tracks.flatMap { it.clips }.map { it.id }
            assertEquals(label, ids.size, ids.distinct().size)
            assertEquals(label, project, ProjectCodec.decode(ProjectCodec.encode(project)))
        }
    }

    /** A rough measure of a caption's block, generous enough for Cairo, in the frame's own units. */
    private fun block(clip: Clip, aspect: AspectRatio): Pair<Double, Double> {
        val style = clip.textStyle!!
        val short = minOf(aspect.w, aspect.h).toDouble()
        val size = short * style.sizePermille / 1000
        val padding = if (style.backgroundArgb != 0L) size * style.backgroundPaddingPermille / 1000 else 0.0
        val room = aspect.w * style.maxWidthPercent / 100.0 - padding * 2
        val lines = ceil(clip.text!!.length * size * 0.5 / room).coerceAtLeast(1.0)
        val height = lines * size * 1.45 + padding
        return aspect.h * style.posYPermille / 1000.0 to height
    }

    @Test
    fun captionsStayInsideTheFrameAndNeverCoverEachOther() {
        for (t in all) for (shots in t.minShots..t.maxShots) for (arabic in listOf(true, false)) {
            val captions = build(t, TemplateChoice(pictures(shots), arabic = arabic)).captions()
            captions.forEach {
                val (centre, height) = block(it, t.aspect)
                assertTrue("${t.id}: '${it.text}' leaves the frame", centre - height / 2 >= 0 && centre + height / 2 <= t.aspect.h)
            }
            for (i in captions.indices) for (j in i + 1 until captions.size) {
                val a = captions[i]
                val b = captions[j]
                if (a.startUs >= b.endUs || b.startUs >= a.endUs) continue
                val (ca, ha) = block(a, t.aspect)
                val (cb, hb) = block(b, t.aspect)
                assertTrue("${t.id} x $shots: '${a.text}' covers '${b.text}'", abs(ca - cb) >= (ha + hb) / 2)
            }
        }
    }

    @Test
    fun videosAreCutToTheShotAndShortOnesKeptWhole() {
        val offer = template("biz.offer")
        val project = build(offer, TemplateChoice(listOf(video("long", 20), video("short", 1))))
        val (long, short) = project.mainTrack.clips
        assertEquals(2_400_000L, long.durationUs)
        assertEquals(0L, long.sourceInUs)
        assertEquals(US_PER_SECOND, short.durationUs)
        assertEquals(long.endUs, short.startUs)
        // The change into a one-second clip takes at most half of it.
        assertTrue(short.transition.durationUs <= US_PER_SECOND / 2)
    }

    @Test
    fun theUsersWordsReplaceTheSamplesAndBlankLinesAreLeftOut() {
        val offer = template("biz.offer")
        val texts = mapOf("deal" to "  خصم النصف  ", "terms" to "   ")
        val words = build(offer, TemplateChoice(pictures(2), texts)).captions().map { it.text }
        assertTrue("خصم النصف" in words)
        assertFalse(words.any { it == "لفترة محدودة" || it!!.isBlank() })
        assertTrue("عرض خاص" in words)
        val english = build(offer, TemplateChoice(pictures(2), arabic = false)).captions().map { it.text }
        assertTrue("Special offer" in english)
    }

    @Test
    fun linesForShotsThatDoNotExistAreLeftOut() {
        val top = template("social.top")
        val words = build(top, TemplateChoice(pictures(3))).captions().map { it.text }
        assertTrue("٣. الثالث" in words)
        assertFalse("٤. الرابع" in words)
    }

    @Test
    fun extraMediaAndSoundsAreNotUsedAsShots() {
        val compare = template("learn.compare")
        val media = listOf(audio("m", 10)) + pictures(5)
        val project = build(compare, TemplateChoice(media))
        assertEquals(2, project.mainTrack.clips.size)
        assertTrue(project.mainTrack.clips.all { it.media!!.kind == MediaKind.IMAGE })
    }

    @Test
    fun fillCanBeTurnedOff() {
        val project = build(template("biz.offer"), TemplateChoice(pictures(2), fill = false))
        assertTrue(project.mainTrack.clips.none { it.fillFrame })
        assertTrue(RenderPlanner.plan(project)!!.video.none { it.fillFrame })
        val filled = build(template("biz.offer"), TemplateChoice(pictures(2)))
        assertTrue(RenderPlanner.plan(filled)!!.video.all { it.fillFrame })
    }

    @Test
    fun aShortPieceOfMusicIsRepeatedToTheEndAndFadedOut() {
        val offer = template("biz.offer")
        val project = build(offer, TemplateChoice(pictures(4), music = audio("m", 4)))
        val music = project.music()
        assertEquals(3, music.size)
        assertEquals(project.durationUs, music.last().endUs)
        music.zipWithNext().forEach { (a, b) -> assertEquals(a.endUs, b.startUs) }
        assertEquals(US_PER_SECOND, music.last().fadeOutUs)
        assertTrue(music.dropLast(1).all { it.fadeOutUs == 0L })
        assertTrue(music.all { it.volumePercent == 100 })
    }

    @Test
    fun longMusicIsCutAndStaysUnderSpeech() {
        val offer = template("biz.offer")
        val project = build(offer, TemplateChoice(listOf(video("v", 5), image("i")), music = audio("m", 200)))
        val music = project.music().single()
        assertEquals(project.durationUs, music.endUs)
        assertEquals(35, music.volumePercent)
    }

    @Test
    fun creatingFromATemplateSavesTheFinishedProject() {
        val saved = mutableListOf<Project>()
        val repository = object : ProjectRepository {
            override fun observeProjects(): Flow<List<ProjectSummary>> = emptyFlow()
            override suspend fun create(name: String, aspect: AspectRatio) = Project("new", name, aspect)
            override suspend fun load(id: String): Project? = null
            override suspend fun save(project: Project) { saved.add(project) }
            override suspend fun rename(id: String, name: String) = Unit
            override suspend fun duplicate(id: String, newName: String): String? = null
            override suspend fun delete(id: String) = Unit
            override suspend fun exportDocument(id: String): String? = null
            override suspend fun importDocument(document: String): String = ""
            override suspend fun restoreLatestBackup(id: String): Project? = null
        }
        val offer = template("biz.offer")
        var created: Project? = null
        suspend {
            CreateProjectFromTemplate(repository, editor())("عرضي", offer, TemplateChoice(pictures(offer.minShots)))
        }.startCoroutine(Continuation(EmptyCoroutineContext) { created = it.getOrThrow() })
        assertEquals(listOf(created), saved)
        assertEquals("عرضي", created!!.name)
        assertEquals(offer.aspect, created!!.aspect)
        assertEquals(offer.minShots, created!!.mainTrack.clips.size)
    }
}
