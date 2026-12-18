package com.montajpro.core

import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.effects.ColorGrade
import com.montajpro.core.effects.ColorUniforms
import com.montajpro.core.effects.Shaders
import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.LookPart
import com.montajpro.core.engine.RejectReason
import com.montajpro.core.model.ClipEffect
import com.montajpro.core.model.ColorAdjustment
import com.montajpro.core.model.ColorFilter
import com.montajpro.core.model.ColorSpec
import com.montajpro.core.model.EdgeMotion
import com.montajpro.core.model.LoopMotion
import com.montajpro.core.model.MotionSpec
import com.montajpro.core.model.Project
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.TransitionKind
import com.montajpro.core.model.TransitionSpec
import com.montajpro.core.model.US_PER_SECOND
import com.montajpro.core.model.VisualEffect
import com.montajpro.core.model.hasArabic
import com.montajpro.core.motion.MotionMath
import com.montajpro.core.motion.MotionTarget
import com.montajpro.core.motion.Pose
import com.montajpro.core.render.RenderPlanner
import com.montajpro.core.render.StageTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val S = US_PER_SECOND

private fun EditResult.reason(): RejectReason = (this as EditResult.Rejected).reason

private fun Project.id(index: Int) = mainTrack.clips[index].id

class LookEditingTest {
    private val e = editor()
    private val base = threeClips(e)

    @Test fun `effects are added, changed and removed one at a time`() {
        var p = e.setEffect(base, base.id(0), VisualEffect.VIGNETTE, 30).ok()
        p = e.setEffect(p, p.id(0), VisualEffect.BLUR, 500).ok()
        // Kept in the order they are applied, with the strength held in range.
        assertEquals(
            listOf(ClipEffect(VisualEffect.BLUR, 100), ClipEffect(VisualEffect.VIGNETTE, 30)),
            p.mainTrack.clips[0].effects,
        )
        p = e.setEffect(p, p.id(0), VisualEffect.BLUR, null).ok()
        assertEquals(listOf(VisualEffect.VIGNETTE), p.mainTrack.clips[0].effects.map { it.type })
        assertEquals(RejectReason.NO_CHANGE, e.setEffect(p, p.id(0), VisualEffect.BLUR, null).reason())
        assertTrue(e.clearEffects(p, p.id(0)).ok().mainTrack.clips[0].effects.isEmpty())
    }

    @Test fun `looks belong to the video track only`() {
        val p = e.addAudio(base, audio("m", 5), TrackType.MUSIC, 0).ok()
        val sound = p.tracks.last().clips.single().id
        assertEquals(RejectReason.WRONG_KIND, e.setEffect(p, sound, VisualEffect.BLUR, 50).reason())
        assertEquals(RejectReason.WRONG_KIND, e.setColor(p, sound, ColorSpec(ColorFilter.MONO)).reason())
        assertEquals(RejectReason.WRONG_KIND, e.setMotion(p, sound, MotionSpec(enter = EdgeMotion.FADE)).reason())
        assertEquals(
            "words cannot appear one by one in a picture",
            RejectReason.WRONG_KIND,
            e.setMotion(p, p.id(0), MotionSpec(enter = EdgeMotion.WORDS)).reason(),
        )
        assertEquals(
            "the first clip has nothing to change from",
            RejectReason.WRONG_KIND,
            e.setTransition(p, p.id(0), TransitionSpec(TransitionKind.SLIDE)).reason(),
        )
    }

    @Test fun `a locked track refuses looks`() {
        val p = e.setTrackLocked(base, "main", true).ok()
        assertEquals(RejectReason.TRACK_LOCKED, e.setEffect(p, p.id(0), VisualEffect.BLUR, 50).reason())
        assertEquals(RejectReason.TRACK_LOCKED, e.applyToAll(p, p.id(0), LookPart.COLOR).reason())
    }

    @Test fun `splitting keeps the look and shares out the movement`() {
        var p = e.setEffect(base, base.id(1), VisualEffect.GLITCH, 40).ok()
        p = e.setColor(p, p.id(1), ColorSpec(ColorFilter.WARM)).ok()
        val motion = MotionSpec(enter = EdgeMotion.FADE, exit = EdgeMotion.ZOOM_OUT, loop = LoopMotion.PULSE)
        p = e.setMotion(p, p.id(1), motion).ok()
        p = e.setTransition(p, p.id(1), TransitionSpec(TransitionKind.ZOOM)).ok()
        p = e.split(p, p.id(1), 6 * S).ok()
        val (left, right) = p.mainTrack.clips.subList(1, 3)
        assertEquals(left.effects, right.effects)
        assertEquals(left.color, right.color)
        assertEquals(motion.copy(exit = EdgeMotion.NONE), left.motion)
        assertEquals(motion.copy(enter = EdgeMotion.NONE), right.motion)
        assertEquals(TransitionKind.ZOOM, left.transition.kind)
        assertEquals(TransitionKind.NONE, right.transition.kind)
    }

    @Test fun `one look can be given to every clip`() {
        var p = e.setEffect(base, base.id(1), VisualEffect.VHS, 70).ok()
        p = e.setTransition(p, p.id(1), TransitionSpec(TransitionKind.FLASH, 5 * S)).ok()
        assertEquals("held to the longest allowed", 2 * S, p.mainTrack.clips[1].transition.durationUs)
        p = e.applyToAll(p, p.id(1), LookPart.EFFECTS).ok()
        p = e.applyToAll(p, p.id(1), LookPart.TRANSITION).ok()
        assertTrue(p.mainTrack.clips.all { it.effects == listOf(ClipEffect(VisualEffect.VHS, 70)) })
        assertEquals(
            listOf(TransitionKind.NONE, TransitionKind.FLASH, TransitionKind.FLASH),
            p.mainTrack.clips.map { it.transition.kind },
        )
        assertEquals(RejectReason.NO_CHANGE, e.applyToAll(p, p.id(1), LookPart.EFFECTS).reason())
    }

    @Test fun `a caption style and movement can be given to every caption`() {
        var p = e.addText(base, "أولى", 0).ok()
        p = e.addText(p, "ثانية", 5 * S).ok()
        val captions = p.tracks.last().clips
        val style = TextStyleSpec(font = "amiri", colorArgb = 0xFFFF0000)
        p = e.updateText(p, captions[0].id, captions[0].text!!, style).ok()
        p = e.setMotion(p, captions[0].id, MotionSpec(enter = EdgeMotion.WORDS)).ok()
        p = e.applyCaptionStyleToAll(p, captions[0].id).ok()
        val after = p.tracks.last().clips
        assertEquals(listOf("أولى", "ثانية"), after.map { it.text })
        assertTrue(after.all { it.textStyle == style && it.motion.enter == EdgeMotion.WORDS })
    }

    @Test fun `looks survive saving`() {
        var p = e.setEffect(base, base.id(0), VisualEffect.NEON, 25).ok()
        p = e.setColor(p, p.id(0), ColorSpec(ColorFilter.NOIR, 40).with(ColorAdjustment.TINT, -30)).ok()
        p = e.setMotion(p, p.id(1), MotionSpec(EdgeMotion.SPIN, S, EdgeMotion.POP, 2 * S, LoopMotion.SWING, 80)).ok()
        p = e.setTransition(p, p.id(2), TransitionSpec(TransitionKind.CIRCLE, S)).ok()
        val style = TextStyleSpec(
            gradientArgb = 0xFF00FF00, gradientVertical = false, shadowArgb = 0xFF112233,
            shadowOpacityPercent = 10, shadowBlurPermille = 20, shadowDistancePermille = 30, shadowAngleDegrees = 200,
            glowArgb = 0xFF445566, glowPermille = 40, backgroundRadiusPermille = 50, backgroundPaddingPermille = 60,
            lineSpacingPercent = 130, maxWidthPercent = 55,
        )
        p = e.addText(p, "نص", S, style).ok()
        assertEquals(p, ProjectCodec.decode(ProjectCodec.encode(p)))
    }

    @Test fun `a project saved by the first version opens untouched`() {
        val old = """{"schemaVersion":1,"id":"p","name":"n","aspect":"ORIGINAL","createdAtMs":1,"updatedAtMs":2,
            "tracks":[{"id":"main","type":"VIDEO","muted":false,"locked":false,"clips":[
              {"id":"a","startUs":0,"inUs":0,"outUs":1000000,"volume":100,"fadeInUs":0,"fadeOutUs":0,
               "rotation":0,"mirrored":false,
               "media":{"uri":"content://v/a","name":"a","kind":"VIDEO","durationUs":1000000}}]},
            {"id":"t","type":"TEXT","clips":[{"id":"c","startUs":0,"inUs":0,"outUs":1000000,"text":"x",
               "style":{"font":"tajawal","size":90,"shadow":true}}]}]}"""
        val p = ProjectCodec.decode(old)
        val clip = p.mainTrack.clips.single()
        assertTrue(clip.effects.isEmpty() && clip.color.isNeutral && clip.motion.isStill)
        assertEquals(TransitionKind.NONE, clip.transition.kind)
        assertEquals(TextStyleSpec(font = "tajawal", sizePermille = 90), p.tracks[1].clips.single().textStyle)
    }

    @Test fun `an effect from the future is dropped, not fatal`() {
        val p = e.setEffect(base, base.id(0), VisualEffect.BLUR, 50).ok()
        val changed = ProjectCodec.encode(p).replace("\"BLUR\"", "\"FROM_THE_FUTURE\"")
        assertTrue(ProjectCodec.decode(changed).mainTrack.clips[0].effects.isEmpty())
    }
}

class MotionMathTest {
    private fun at(spec: MotionSpec, us: Long, target: MotionTarget = MotionTarget.PICTURE) =
        MotionMath.pose(spec, us, 4 * S, target)

    @Test fun `no movement is the resting pose`() {
        assertEquals(Pose.REST, at(MotionSpec(), 0))
    }

    @Test fun `every entrance ends at rest and every exit starts there`() {
        for (motion in EdgeMotion.entries) {
            val spec = MotionSpec(enter = motion, enterUs = S, exit = motion, exitUs = S)
            assertEquals("$motion between its two ends", Pose.REST, at(spec, 2 * S))
            if (motion != EdgeMotion.NONE) {
                assertFalse("$motion does nothing on the way in", at(spec, S / 5).isRest)
                assertFalse("$motion does nothing on the way out", at(spec, 4 * S - S / 5).isRest)
            }
        }
    }

    @Test fun `fade goes from nothing to whole and back`() {
        val spec = MotionSpec(enter = EdgeMotion.FADE, enterUs = S, exit = EdgeMotion.FADE, exitUs = S)
        assertEquals(0f, at(spec, 0).alpha, 0.001f)
        assertEquals(0.5f, at(spec, S / 2).alpha, 0.001f)
        assertEquals(0.5f, at(spec, 3 * S + S / 2).alpha, 0.001f)
        assertEquals(0f, at(spec, 4 * S).alpha, 0.001f)
    }

    @Test fun `sliding left comes from the right and leaves to the left`() {
        val spec = MotionSpec(enter = EdgeMotion.SLIDE_LEFT, enterUs = S, exit = EdgeMotion.SLIDE_LEFT, exitUs = S)
        assertEquals(1f, at(spec, 0).dx, 0.001f)
        assertEquals(-1f, at(spec, 4 * S).dx, 0.001f)
        // A caption travels less and fades while it does.
        assertEquals(0.35f, at(spec, 0, MotionTarget.CAPTION).dx, 0.001f)
        assertEquals(0f, at(spec, 0, MotionTarget.CAPTION).alpha, 0.001f)
    }

    @Test fun `words and wipe reveal steadily`() {
        assertEquals(0.5f, at(MotionSpec(enter = EdgeMotion.WORDS, enterUs = S), S / 2).words, 0.001f)
        assertEquals(0.25f, at(MotionSpec(enter = EdgeMotion.WIPE, enterUs = S), S / 4).wipe, 0.001f)
    }

    @Test fun `panning never shows an edge`() {
        for (loop in listOf(LoopMotion.PAN_LEFT, LoopMotion.PAN_RIGHT)) {
            for (step in 0..40) {
                val pose = at(MotionSpec(loop = loop, loopPercent = 100), step * S / 10)
                assertTrue("$loop at $step", kotlin.math.abs(pose.dx) <= (pose.scale - 1f) / 2f + 0.001f)
            }
        }
    }

    @Test fun `every loop moves something`() {
        for (loop in LoopMotion.entries - LoopMotion.NONE) {
            val spec = MotionSpec(loop = loop, loopPercent = 100)
            assertTrue("$loop never moves", (1..39).any { !at(spec, it * S / 10).isRest })
        }
    }
}

class StageTimelineTest {
    private val e = editor()

    private fun stage(change: (Project) -> Project): StageTimeline =
        StageTimeline(RenderPlanner.plan(change(threeClips(e)))!!.video)

    @Test fun `effects and colour follow their clip`() {
        val stage = stage {
            val p = e.setEffect(it, it.id(1), VisualEffect.GRAIN, 80).ok()
            e.setColor(p, p.id(2), ColorSpec(ColorFilter.MONO)).ok()
        }
        assertEquals(1, stage.effectSlots)
        assertEquals(setOf(VisualEffect.GRAIN), stage.effectsInSlot(0))
        assertNull(stage.effect(0, 4 * S - 1))
        assertEquals(0.8f, stage.effect(0, 4 * S)!!.strength, 0f)
        assertNull(stage.effect(0, 10 * S))
        assertEquals(1.5f, stage.localSeconds(5 * S + S / 2), 0.001f)
        assertEquals(ColorUniforms.NEUTRAL, stage.color(9 * S))
        assertEquals(0f, stage.color(11 * S).saturation, 0f)
        assertTrue(stage.hasColor)
        assertFalse(stage.hasMotion || stage.hasTransitions)
    }

    @Test fun `a film names the changes it needs and no more`() {
        val stage = stage { e.setTransition(it, it.id(1), TransitionSpec(TransitionKind.STAR, S)).ok() }
        assertEquals(setOf(TransitionKind.STAR), stage.transitionKinds)
    }

    @Test fun `a transition spans the cut, half on each side`() {
        val stage = stage { e.setTransition(it, it.id(1), TransitionSpec(TransitionKind.SLIDE, S)).ok() }
        val cut = 4 * S
        assertNull(stage.transition(cut - S / 2 - 1))
        val before = stage.transition(cut - S / 4)!!
        assertEquals(1, before.side)
        assertEquals(0.5f, before.progress, 0.001f)
        val after = stage.transition(cut)!!
        assertEquals(-1, after.side)
        assertEquals(1f, after.progress, 0.001f)
        assertEquals(0.5f, stage.transition(cut + S / 4)!!.progress, 0.001f)
        assertNull(stage.transition(cut + S / 2))
        assertNull("no change was asked for at the second cut", stage.transition(10 * S))
    }

    @Test fun `a transition never takes more than half of a short clip`() {
        var p = e.appendToMain(Project("p", "t"), listOf(video("a", 4), video("b", 1))).ok()
        p = e.setTransition(p, p.id(1), TransitionSpec(TransitionKind.FADE_BLACK, 2 * S)).ok()
        val stage = StageTimeline(RenderPlanner.plan(p)!!.video)
        assertNull(stage.transition(4 * S - S / 2 - 1))
        assertTrue(stage.transition(4 * S - S / 2) != null)
        assertNull(stage.transition(4 * S + S / 2))
    }

    @Test fun `a transition on what became the first clip is ignored`() {
        val p = threeClips(e)
        val withChange = e.setTransition(p, p.id(1), TransitionSpec(TransitionKind.SPIN, S)).ok()
        val moved = e.moveMainClip(withChange, withChange.id(1), 0).ok()
        val stage = StageTimeline(RenderPlanner.plan(moved)!!.video)
        assertNull(stage.transition(0))
        assertFalse(stage.hasTransitions)
    }

    private fun dissolve(): StageTimeline =
        stage { e.setTransition(it, it.id(1), TransitionSpec(TransitionKind.MIX_DISSOLVE, S)).ok() }

    @Test fun `a mixing change plays on the start of the incoming clip`() {
        val stage = dissolve()
        val cut = 4 * S
        assertEquals(setOf(TransitionKind.MIX_DISSOLVE), stage.mixKinds)
        assertTrue(stage.dipKinds.isEmpty())
        assertTrue(stage.hasTransitions)
        assertNull("neither side is darkened", stage.transition(cut))
        assertNull(stage.mix(cut - S / 10))
        val first = stage.mix(cut)!!
        assertEquals(0f, first.progress, 0f)
        assertEquals(0, first.from)
        assertEquals(0.5f, stage.mix(cut + S / 2)!!.progress, 0.001f)
        assertNull(stage.mix(cut + S))
        assertNull("no change was asked for at the second cut", stage.mix(10 * S))
    }

    @Test fun `the picture before a mixing change is held in its last moments only`() {
        val stage = dissolve()
        val cut = 4 * S
        assertNull(stage.held(cut - S / 2))
        assertEquals(0, stage.held(cut - S / 10))
        // A frame a hair early already belongs to the incoming clip and must not be held.
        assertNull(stage.held(cut - 500))
        assertEquals(0f, stage.mix(cut - 500)!!.progress, 0f)
        assertNull("nothing is held where no mixing follows", stage.held(10 * S - S / 10))
    }

    @Test fun `each of two mixing changes takes the picture just before it`() {
        val stage = stage {
            val p = e.setTransition(it, it.id(1), TransitionSpec(TransitionKind.MIX_WIPE, S)).ok()
            e.setTransition(p, p.id(2), TransitionSpec(TransitionKind.MIX_ZOOM, S)).ok()
        }
        assertEquals(setOf(TransitionKind.MIX_WIPE, TransitionKind.MIX_ZOOM), stage.mixKinds)
        assertEquals(1, stage.held(10 * S - S / 10))
        val second = stage.mix(10 * S)!!
        assertEquals(TransitionKind.MIX_ZOOM, second.kind)
        assertEquals(1, second.from)
    }

    @Test fun `a mixing change never takes more than half of the incoming clip`() {
        var p = e.appendToMain(Project("p", "t"), listOf(video("a", 4), video("b", 1))).ok()
        p = e.setTransition(p, p.id(1), TransitionSpec(TransitionKind.MIX_CIRCLE, 2 * S)).ok()
        val stage = StageTimeline(RenderPlanner.plan(p)!!.video)
        assertEquals(0.5f, stage.mix(4 * S + S / 4)!!.progress, 0.001f)
        assertNull(stage.mix(4 * S + S / 2))
    }

    @Test fun `clip movement is measured from the start of the clip`() {
        val stage = stage { e.setMotion(it, it.id(1), MotionSpec(enter = EdgeMotion.FADE, enterUs = S)).ok() }
        assertEquals(Pose.REST, stage.pose(S))
        assertEquals(0f, stage.pose(4 * S).alpha, 0.001f)
        assertEquals(0.5f, stage.pose(4 * S + S / 2).alpha, 0.001f)
    }
}

class LookMathTest {
    @Test fun `untouched colour is exactly neutral`() {
        assertEquals(ColorUniforms.NEUTRAL, ColorGrade.uniforms(ColorSpec()))
        assertEquals(ColorUniforms.NEUTRAL, ColorGrade.uniforms(ColorSpec(ColorFilter.NOIR, filterPercent = 0)))
        assertEquals(ColorSpec(), ColorSpec().with(ColorAdjustment.EXPOSURE, 40).with(ColorAdjustment.EXPOSURE, 0))
    }

    @Test fun `every filter and adjustment changes something`() {
        for (filter in ColorFilter.entries - ColorFilter.NONE) {
            assertTrue("$filter", ColorGrade.uniforms(ColorSpec(filter)) != ColorUniforms.NEUTRAL)
        }
        for (adjustment in ColorAdjustment.entries) {
            val changed = ColorSpec().with(adjustment, 50)
            assertTrue("$adjustment", ColorGrade.uniforms(changed) != ColorUniforms.NEUTRAL)
        }
    }

    @Test fun `every effect and transition has a shader of its own`() {
        val sources = VisualEffect.entries.map(Shaders::effect)
        assertEquals(VisualEffect.entries.size, sources.toSet().size)
        val changes = TransitionKind.entries.map(Shaders::transition)
        assertEquals(TransitionKind.entries.size, changes.toSet().size)
    }

    @Test fun `no shader names anything with a word the phone keeps for itself`() {
        // Words reserved in the shading language of phones; a shader using one does not compile there.
        val reserved = Regex("\\b(half|input|output|sample|filter|fixed|long|short|double|unsigned|common|partition|active|cast|union|enum|class|template|inline|volatile|interface|namespace|using|superp|external|static|public|goto|this|packed|hvec2|hvec3|hvec4|fvec2|fvec3|fvec4|sizeof|asm|noinline|typedef|switch|default|case)\\b")
        val sources = VisualEffect.entries.associateWith(Shaders::effect) +
            TransitionKind.entries.associateWith(Shaders::transition)
        for ((change, source) in sources) {
            val code = source.lines().map { it.substringBefore("//") }.joinToString("\n")
            val found = reserved.find(code)
            assertTrue("$change uses '${found?.value}'", found == null)
        }
    }

    @Test fun `every change but none has a category`() {
        assertEquals(listOf(TransitionKind.NONE), TransitionKind.entries.filter { it.category == null })
    }

    @Test fun `arabic is recognised among other letters`() {
        assertTrue(hasArabic("Z8 فرع"))
        assertFalse(hasArabic("Montaj 2026 ؟".dropLast(1)))
    }
}
