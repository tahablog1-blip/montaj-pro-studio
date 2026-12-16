package com.montajpro.core

import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.ClipEffect
import com.montajpro.core.model.ColorFilter
import com.montajpro.core.model.ColorSpec
import com.montajpro.core.model.LoopMotion
import com.montajpro.core.model.MotionSpec
import com.montajpro.core.model.Project
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.TransitionKind
import com.montajpro.core.model.TransitionSpec
import com.montajpro.core.model.VisualEffect
import com.montajpro.core.templates.Moment
import com.montajpro.core.templates.TemplateBuilder
import com.montajpro.core.templates.TemplateCategory
import com.montajpro.core.templates.TemplateChoice
import com.montajpro.core.templates.UserTemplates
import com.montajpro.core.engine.EditResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class UserTemplatesTest {
    private val editor = editor()

    private fun Project.ok(result: EditResult): Project = (result as EditResult.Success).project

    /** Three pictures: the second fades in and moves, the third is warm with an effect, and two lines of text. */
    private fun dressed(): Project {
        var p = Project("p", "test", aspect = AspectRatio.R9_16)
        p = p.ok(editor.appendToMain(p, listOf(image("a"), image("b"), image("c"))))
        val ids = p.mainTrack.clips.map { it.id }
        p = p.ok(editor.setTransition(p, ids[1], TransitionSpec(TransitionKind.entries.last(), 400_000)))
        p = p.ok(editor.setMotion(p, ids[1], MotionSpec(loop = LoopMotion.entries.last(), loopPercent = 70)))
        p = p.ok(editor.setColor(p, ids[2], ColorSpec(filter = ColorFilter.entries.last(), filterPercent = 60)))
        p = p.ok(editor.replaceEffects(p, ids[2], listOf(ClipEffect(VisualEffect.entries.first()))))
        val second = p.mainTrack.clips[1]
        p = p.ok(editor.addText(p, "عنوان", second.startUs + 200_000, TextStyleSpec(sizePermille = 90), 1_000_000))
        p = p.ok(editor.addText(p, "طوال الفيلم", 0, TextStyleSpec(), p.durationUs))
        return p
    }

    @Test
    fun aProjectBecomesATemplate() {
        val project = dressed()
        val t = UserTemplates.fromProject(project, "mine-1", " رحلتي ")!!
        assertEquals(TemplateCategory.MINE, t.category)
        assertEquals("رحلتي", t.name.ar)
        assertEquals(AspectRatio.R9_16, t.aspect)
        assertEquals(3, t.maxShots)
        assertEquals(TransitionKind.entries.last(), t.styles[1].transition)
        assertEquals(400, t.styles[1].transitionMs)
        assertEquals(LoopMotion.entries.last(), t.styles[1].loop)
        assertEquals(ColorFilter.entries.last(), t.styles[2].filter)
        assertEquals(1, t.styles[2].effects.size)
        val title = t.texts.first { it.sample.ar == "عنوان" }
        assertEquals(Moment.Shot(1), title.moment)
        assertEquals(200, title.delayMs)
        assertEquals(90, title.style.sizePermille)
        assertEquals(Moment.Whole, t.texts.first { it.sample.ar == "طوال الفيلم" }.moment)
        assertNull(UserTemplates.fromProject(Project("e", "empty"), "mine-2", "x"))
    }

    @Test
    fun theFileKeepsEverything() {
        val t = UserTemplates.fromProject(dressed(), "mine-1", "رحلتي")!!
        val back = UserTemplates.decode(UserTemplates.encode(t), "mine-9")
        assertEquals("mine-9", back.id)
        assertEquals(t.name, back.name)
        assertEquals(t.aspect, back.aspect)
        assertEquals(t.styles, back.styles)
        assertEquals(t.texts.map { it.sample to it.moment }, back.texts.map { it.sample to it.moment })
        assertEquals(t.texts.map { it.style }, back.texts.map { it.style })
        assertTrue(UserTemplates.fileName(t).endsWith(".montajtemplate"))
    }

    @Test
    fun anotherFileIsRefused() {
        for (text in listOf("", "{}", "[1,2]", "{\"format\":\"montaj-template\",\"shots\":[]}", "not json")) {
            try {
                UserTemplates.decode(text, "x")
                fail("Accepted: $text")
            } catch (expected: IllegalArgumentException) {
            }
        }
    }

    @Test
    fun aSavedTemplateBuildsAFilmLikeTheOriginal() {
        val original = dressed()
        val t = UserTemplates.decode(UserTemplates.encode(UserTemplates.fromProject(original, "mine-1", "x")!!), "mine-1")
        val made = TemplateBuilder(editor).build(
            Project("n", "new"),
            t,
            TemplateChoice(media = listOf(image("x"), image("y"), image("z")), fill = false),
        )
        assertEquals(original.mainTrack.clips.map { it.durationUs }, made.mainTrack.clips.map { it.durationUs })
        assertEquals(original.mainTrack.clips[1].transition.kind, made.mainTrack.clips[1].transition.kind)
        val words = made.tracks.filter { it.type == TrackType.TEXT }.flatMap { it.clips }.mapNotNull { it.text }.toSet()
        assertEquals(setOf("عنوان", "طوال الفيلم"), words)
    }
}
