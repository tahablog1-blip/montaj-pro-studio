package com.montajpro.core

import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.model.Curve
import com.montajpro.core.model.Easing
import com.montajpro.core.model.EffectValue
import com.montajpro.core.model.Keyframe
import com.montajpro.core.model.TransformValue
import com.montajpro.core.model.US_PER_SECOND
import com.montajpro.core.model.VisualEffect
import com.montajpro.core.motion.Keyframes
import com.montajpro.core.motion.change
import com.montajpro.core.motion.ease
import com.montajpro.core.motion.toggleKey
import com.montajpro.core.motion.valueAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val SEC = US_PER_SECOND

class MotionCurvesTest {
    private val shapes = Easing.entries.filter { it != Easing.HOLD }

    @Test fun everyShapeStartsAtTheFirstKeyAndEndsAtTheNext() {
        for (easing in shapes) {
            assertEquals("$easing start", 0f, Keyframes.ease(easing, 0f), 1e-3f)
            assertEquals("$easing end", 1f, Keyframes.ease(easing, 1f), 1e-3f)
        }
    }

    @Test fun shapesThatDoNotOvershootStayBetweenTheKeys() {
        for (easing in shapes.filter { !it.overshoots }) {
            var last = 0f
            for (i in 0..100) {
                val y = Keyframes.ease(easing, i / 100f)
                assertTrue("$easing at $i", y in -1e-4f..1.0001f)
                if (easing != Easing.BOUNCE_OUT) assertTrue("$easing goes back at $i", y >= last - 1e-4f)
                last = y
            }
        }
    }

    @Test fun backAndElasticGoPastTheKeys() {
        assertTrue((0..100).any { Keyframes.ease(Easing.BACK_IN, it / 100f) < 0f })
        assertTrue((0..100).any { Keyframes.ease(Easing.BACK_OUT, it / 100f) > 1f })
        assertTrue((0..100).any { Keyframes.ease(Easing.ELASTIC_OUT, it / 100f) > 1f })
    }

    @Test fun theOldShapesAreUnchanged() {
        assertEquals(0.125f, Keyframes.ease(Easing.EASE_IN, 0.5f), 1e-5f)
        assertEquals(0.5f, Keyframes.ease(Easing.EASE_IN_OUT, 0.5f), 1e-5f)
        assertEquals(0f, Keyframes.ease(Easing.HOLD, 0.9f), 0f)
        assertEquals(0.3f, Keyframes.ease(Easing.LINEAR, 0.3f), 0f)
    }

    @Test fun aCurveFollowsItsHandles() {
        val straight = Curve.LINEAR
        for (i in 0..10) assertEquals(i / 10f, straight.at(i / 10f), 1e-3f)
        // A curve with both handles on the left side rises fast.
        val fast = Curve(0f, 1f, 0f, 1f)
        assertTrue(fast.at(0.2f) > 0.6f)
        val smooth = Curve.SMOOTH
        assertEquals(0.5f, smooth.at(0.5f), 1e-3f)
        assertTrue(smooth.at(0.1f) < 0.1f && smooth.at(0.9f) > 0.9f)
        // A handle above the top makes the value go past and come back.
        val past = Curve.of(0.3f, 1.4f, 0.6f, 1.3f)
        assertTrue((1..99).any { past.at(it / 100f) > 1f })
        assertEquals(1f, past.at(1f), 0f)
    }

    @Test fun handlesAreKeptWhereTheyMakeSense() {
        val kept = Curve.of(-1f, 9f, 2f, -9f)
        assertEquals(Curve(0f, Curve.HIGHEST, 1f, Curve.LOWEST), kept)
    }

    @Test fun aValueThatGoesPastStaysInsideWhatTheSettingAllows() {
        val clip = threeClips(editor()).mainTrack.clips[0]
        val range = TransformValue.X.range
        var moved = clip.toggleKey(TransformValue.X, 0).change(TransformValue.X, range.last, 0)
        moved = moved.toggleKey(TransformValue.X, 2 * SEC).change(TransformValue.X, range.first, 2 * SEC)
        moved = moved.ease(TransformValue.X, 0, Easing.BACK_IN)
        for (i in 0..20) {
            val v = moved.valueAt(TransformValue.X, i * SEC / 10)
            assertTrue("$v", v in range.first.toFloat()..range.last.toFloat())
        }
    }

    @Test fun onlyAKeyOnACurveKeepsACurve() {
        val clip = threeClips(editor()).mainTrack.clips[0]
        val curve = Curve.of(0.2f, 0.8f, 0.4f, 1f)
        var moved = clip.toggleKey(TransformValue.X, 0).toggleKey(TransformValue.X, 2 * SEC)
        moved = moved.ease(TransformValue.X, 0, Easing.CURVE, curve)
        assertEquals(curve, moved.transformKeys.getValue(TransformValue.X).first().curve)
        moved = moved.ease(TransformValue.X, 0, Easing.BOUNCE_OUT)
        assertNull(moved.transformKeys.getValue(TransformValue.X).first().curve)
        // Choosing "curve" without handles starts from a smooth one.
        moved = moved.ease(TransformValue.X, 0, Easing.CURVE)
        assertEquals(Curve.SMOOTH, moved.transformKeys.getValue(TransformValue.X).first().curve)
    }

    @Test fun theProjectFileKeepsShapesAndCurves() {
        val e = editor()
        val base = threeClips(e)
        val id = base.mainTrack.clips[0].id
        val curve = Curve.of(0.1f, 1.2f, 0.5f, 0.9f)
        val withEffect = e.setEffect(base, id, VisualEffect.PARTICLES, 50).ok()
        val effect = withEffect.mainTrack.clips[0].effects.single()
            .toggleKey(EffectValue.STRENGTH, SEC).change(EffectValue.STRENGTH, 90, 3 * SEC)
            .ease(EffectValue.STRENGTH, SEC, Easing.CURVE, curve)
        var project = e.updateEffect(withEffect, id, effect).ok()
        val clip = project.mainTrack.clips[0]
        val moved = clip.toggleKey(TransformValue.Y, 0).toggleKey(TransformValue.Y, SEC)
            .ease(TransformValue.Y, 0, Easing.ELASTIC_OUT)
        project = project.copy(tracks = project.tracks.map { t ->
            t.copy(clips = t.clips.map { if (it.id == id) moved.copy(effects = clip.effects) else it })
        })
        val back = ProjectCodec.decode(ProjectCodec.encode(project)).mainTrack.clips[0]
        val keys = back.effects.single().keys.getValue(EffectValue.STRENGTH)
        assertEquals(Easing.CURVE, keys.first().easing)
        val got = keys.first().curve!!
        assertEquals(curve.x1, got.x1, 1e-4f)
        assertEquals(curve.y1, got.y1, 1e-4f)
        assertEquals(curve.x2, got.x2, 1e-4f)
        assertEquals(curve.y2, got.y2, 1e-4f)
        assertEquals(Easing.ELASTIC_OUT, back.transformKeys.getValue(TransformValue.Y).first().easing)
    }

    @Test fun aFileFromALaterVersionStillOpens() {
        val keys = listOf(Keyframe(0, 0, Easing.CURVE, null), Keyframe(SEC, 100))
        // A curve key that lost its handles moves smoothly.
        assertEquals(50f, Keyframes.valueAt(keys, SEC / 2), 0.5f)
    }
}
