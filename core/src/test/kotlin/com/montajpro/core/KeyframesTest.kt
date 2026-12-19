package com.montajpro.core

import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.engine.LookPart
import com.montajpro.core.model.Clip
import com.montajpro.core.model.ClipEffect
import com.montajpro.core.model.Easing
import com.montajpro.core.model.EffectPreset
import com.montajpro.core.model.EffectValue
import com.montajpro.core.model.Keyframe
import com.montajpro.core.model.Project
import com.montajpro.core.model.TransformValue
import com.montajpro.core.model.US_PER_SECOND
import com.montajpro.core.model.VisualEffect
import com.montajpro.core.model.portable
import com.montajpro.core.motion.Keyframes
import com.montajpro.core.motion.change
import com.montajpro.core.motion.ease
import com.montajpro.core.motion.sourceTime
import com.montajpro.core.motion.toggleKey
import com.montajpro.core.motion.valueAt
import com.montajpro.core.render.RenderPlanner
import com.montajpro.core.render.StageTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val S = US_PER_SECOND

private fun Project.first(): Clip = mainTrack.clips[0]

private fun stageOf(project: Project) = StageTimeline(RenderPlanner.plan(project)!!.video)

class KeyframeMathTest {
    private val keys = listOf(Keyframe(S, 0), Keyframe(3 * S, 100))

    @Test fun `the ends hold and the middle travels`() {
        assertEquals(0f, Keyframes.valueAt(keys, 0), 0f)
        assertEquals(50f, Keyframes.valueAt(keys, 2 * S), 0.001f)
        assertEquals(100f, Keyframes.valueAt(keys, 9 * S), 0f)
    }

    @Test fun `every easing starts and ends in place`() {
        for (easing in Easing.entries - Easing.HOLD) {
            assertEquals("$easing", 0f, Keyframes.ease(easing, 0f), 0.001f)
            assertEquals("$easing", 1f, Keyframes.ease(easing, 1f), 0.001f)
        }
        val held = listOf(Keyframe(0, 10, Easing.HOLD), Keyframe(S, 90))
        assertEquals(10f, Keyframes.valueAt(held, S - 1), 0f)
        assertEquals(90f, Keyframes.valueAt(held, S), 0f)
        assertTrue(Keyframes.ease(Easing.EASE_IN, 0.5f) < 0.5f)
        assertTrue(Keyframes.ease(Easing.EASE_OUT, 0.5f) > 0.5f)
    }

    @Test fun `a slider changes the whole value until there is a keyframe`() {
        var effect = ClipEffect(VisualEffect.BLUR).change(EffectValue.STRENGTH, 30, S)
        assertEquals(30, effect.intensity)
        assertTrue(effect.keys.isEmpty())

        effect = effect.toggleKey(EffectValue.STRENGTH, S)
        effect = effect.change(EffectValue.STRENGTH, 90, 3 * S)
        assertEquals(listOf(Keyframe(S, 30), Keyframe(3 * S, 90)), effect.keys[EffectValue.STRENGTH])
        assertEquals(60f, effect.valueAt(EffectValue.STRENGTH, 2 * S), 0.001f)

        // A frame or so away is the same keyframe, not a second one.
        effect = effect.change(EffectValue.STRENGTH, 80, 3 * S + 20_000)
        assertEquals(2, effect.keys.getValue(EffectValue.STRENGTH).size)
        effect = effect.ease(EffectValue.STRENGTH, S, Easing.HOLD)
        assertEquals(30f, effect.valueAt(EffectValue.STRENGTH, 2 * S), 0f)

        // Removing the last keyframe leaves the value where it stood.
        effect = effect.toggleKey(EffectValue.STRENGTH, S).toggleKey(EffectValue.STRENGTH, 3 * S)
        assertTrue(effect.keys.isEmpty())
        assertEquals(80, effect.intensity)
    }

    @Test fun `the position of a clip works the same way`() {
        val clip = threeClips(editor()).first()
        var moved = clip.change(TransformValue.X, 250, 0)
        assertEquals(100, moved.fixed(TransformValue.X))
        assertTrue(moved.change(TransformValue.X, 0, 0).transform.isEmpty())
        moved = moved.toggleKey(TransformValue.X, 0).change(TransformValue.X, 0, 2 * S)
        assertEquals(50f, moved.valueAt(TransformValue.X, S), 0.001f)
        moved = moved.toggleKey(TransformValue.X, 0).toggleKey(TransformValue.X, 2 * S)
        assertTrue(moved.transformKeys.isEmpty() && moved.transform.isEmpty())
    }

    @Test fun `the playhead is placed in the source and stays inside the clip`() {
        val clip = threeClips(editor()).mainTrack.clips[1].copy(sourceInUs = 2 * S, sourceOutUs = 8 * S)
        assertEquals(2 * S, clip.sourceTime(0))
        assertEquals(3 * S, clip.sourceTime(clip.startUs + S))
        assertEquals(8 * S - 1_000, clip.sourceTime(clip.endUs))
    }
}

class KeyframeEditingTest {
    private val e = editor()
    private val base = threeClips(e)
    private val id = base.first().id

    private fun withKeys(project: Project): Project {
        val added = e.setEffect(project, project.first().id, VisualEffect.PARTICLES, 50).ok()
        val effect = added.first().effects.single()
            .toggleKey(EffectValue.STRENGTH, S)
            .change(EffectValue.STRENGTH, 100, 3 * S)
        return e.updateEffect(added, added.first().id, effect).ok()
    }

    @Test fun `changing strength keeps the other settings`() {
        var p = e.setEffect(base, id, VisualEffect.NEON, 50).ok()
        p = e.updateEffect(p, id, p.first().effects.single().copy(speedPercent = 9_000, colorArgb = 0xFFFF0000)).ok()
        p = e.setEffect(p, id, VisualEffect.NEON, 70).ok()
        val effect = p.first().effects.single()
        assertEquals(70, effect.intensity)
        assertEquals(400, effect.speedPercent)
        assertEquals(0xFFFF0000, effect.colorArgb)
    }

    @Test fun `the order of effects is the user's`() {
        var p = e.setEffect(base, id, VisualEffect.BLUR, 50).ok()
        p = e.setEffect(p, id, VisualEffect.VIGNETTE, 50).ok()
        p = e.moveEffect(p, id, VisualEffect.VIGNETTE, -5).ok()
        val order = listOf(VisualEffect.VIGNETTE, VisualEffect.BLUR)
        assertEquals(order, p.first().effects.map { it.type })
        assertEquals(order, RenderPlanner.plan(p)!!.video[0].effects.map { it.type })
        assertEquals(p.first().effects, ProjectCodec.decode(ProjectCodec.encode(p)).first().effects)
    }

    @Test fun `what is keyed follows the clock of the source`() {
        val stage = stageOf(withKeys(base))
        assertEquals(0.5f, stage.effect(0, 0)!!.strength, 0.001f)
        assertEquals(0.75f, stage.effect(0, 2 * S)!!.strength, 0.001f)
        assertEquals(1f, stage.effect(0, 3 * S + S / 2)!!.strength, 0.001f)
    }

    @Test fun `an effect shows only inside its time, from its own beginning`() {
        var p = e.setEffect(base, id, VisualEffect.SHAKE, 50).ok()
        val timed = p.first().effects.single().copy(fromUs = S, toUs = 3 * S, speedPercent = 200)
        p = e.updateEffect(p, id, timed).ok()
        val stage = stageOf(p)
        assertNull(stage.effect(0, S - 1))
        assertEquals(1f, stage.effect(0, S + S / 2)!!.seconds, 0.001f)
        assertNull(stage.effect(0, 3 * S))
        val hidden = e.updateEffect(p, id, timed.copy(opacityPercent = 0)).ok()
        assertNull(stageOf(hidden).effect(0, 2 * S))
    }

    @Test fun `a keyed position moves the picture`() {
        val clip = base.first().toggleKey(TransformValue.SCALE, 0).change(TransformValue.SCALE, 300, 2 * S)
        val p = e.setTransform(base, id, clip).ok()
        val stage = stageOf(p)
        assertTrue(stage.hasMotion)
        assertEquals(2f, stage.pose(S).scale, 0.001f)
        assertEquals(1f, stage.pose(4 * S).scale, 0.001f)
    }

    @Test fun `splitting a video leaves keyframes on their pictures`() {
        val p = e.split(withKeys(base), id, 2 * S).ok()
        val stage = stageOf(p)
        assertEquals(0.75f, stage.effect(0, 2 * S)!!.strength, 0.001f)
        assertEquals(1f, stage.effect(0, 3 * S)!!.strength, 0.001f)
    }

    @Test fun `splitting a still renumbers the keyframes of the second half`() {
        var p = e.appendToMain(Project("p", "t"), listOf(image("i"))).ok()
        p = e.trimEnd(p, p.first().id, 4 * S - p.first().durationUs).ok()
        p = withKeys(p)
        val cut = e.split(p, p.first().id, 2 * S).ok()
        val second = cut.mainTrack.clips[1]
        assertEquals(listOf(-S, S), second.effects.single().keys.getValue(EffectValue.STRENGTH).map { it.timeUs })
        assertEquals(0.75f, stageOf(cut).effect(0, 2 * S)!!.strength, 0.001f)
    }

    @Test fun `copying to every clip keeps times relative to each start`() {
        var p = withKeys(base)
        // The second clip starts two seconds into its own source.
        val tracks = p.tracks.map { track ->
            track.copy(clips = track.clips.mapIndexed { i, c -> if (i == 1) c.copy(sourceInUs = 2 * S) else c })
        }
        p = p.copy(tracks = tracks)
        val all = e.applyToAll(p, id, LookPart.EFFECTS).ok()
        val keys = all.mainTrack.clips[1].effects.single().keys.getValue(EffectValue.STRENGTH)
        assertEquals(listOf(3 * S, 5 * S), keys.map { it.timeUs })
    }
}

class KeyframeStorageTest {
    private val e = editor()
    private val base = threeClips(e)
    private val id = base.first().id

    private val rich = ClipEffect(
        VisualEffect.PARTICLES, intensity = 40, speedPercent = 250, scalePercent = 180, opacityPercent = 70,
        colorArgb = 0xFF22CC88, angleDegrees = 45, fromUs = S, toUs = 3 * S,
        keys = mapOf(
            EffectValue.STRENGTH to listOf(Keyframe(S, 10, Easing.EASE_IN_OUT), Keyframe(2 * S, 90)),
            EffectValue.ANGLE to listOf(Keyframe(0, 300, Easing.HOLD)),
        ),
    )

    @Test fun `every setting and keyframe is saved`() {
        var p = e.replaceEffects(base, id, listOf(rich)).ok()
        val moved = p.first()
            .change(TransformValue.X, -30, 0)
            .toggleKey(TransformValue.ROTATION, 0)
            .change(TransformValue.ROTATION, 90, S)
        p = e.setTransform(p, id, moved).ok()
        val read = ProjectCodec.decode(ProjectCodec.encode(p))
        assertEquals(p, read)
    }

    @Test fun `presets keep the settings and leave keyframes and times behind`() {
        val preset = EffectPreset("1", "ليلي", listOf(rich.portable(), ClipEffect(VisualEffect.VIGNETTE, 30)))
        assertTrue(preset.effects[0].keys.isEmpty())
        assertEquals(0, preset.effects[0].fromUs)
        assertEquals(Long.MAX_VALUE, preset.effects[0].toUs)
        assertEquals(250, preset.effects[0].speedPercent)
        assertEquals(listOf(preset), ProjectCodec.decodePresets(ProjectCodec.encodePresets(listOf(preset))))
    }

    @Test fun `a damaged preset document is not fatal`() {
        for (bad in listOf("", "{", "null", "{}", "[1]")) assertTrue(bad, ProjectCodec.decodePresets(bad).isEmpty())
    }

    @Test fun `a project from the second version opens with its effects`() {
        val old = """{"schemaVersion":2,"id":"p","name":"n","aspect":"ORIGINAL","createdAtMs":1,"updatedAtMs":2,
            "tracks":[{"id":"main","type":"VIDEO","muted":false,"locked":false,"clips":[
              {"id":"a","startUs":0,"inUs":0,"outUs":1000000,"volume":100,"fadeInUs":0,"fadeOutUs":0,
               "rotation":0,"mirrored":false,"effects":[{"type":"BLUR","intensity":40}],
               "media":{"uri":"content://v/a","name":"a","kind":"VIDEO","durationUs":1000000}}]}]}"""
        val clip = ProjectCodec.decode(old).first()
        assertEquals(listOf(ClipEffect(VisualEffect.BLUR, 40)), clip.effects)
        assertTrue(clip.transform.isEmpty() && clip.transformKeys.isEmpty())
    }
}
