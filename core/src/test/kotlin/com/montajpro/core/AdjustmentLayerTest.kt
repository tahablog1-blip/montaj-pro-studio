package com.montajpro.core

import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.engine.EditResult
import com.montajpro.core.model.ColorAdjustment
import com.montajpro.core.model.ColorSpec
import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.VisualEffect
import com.montajpro.core.render.RenderPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdjustmentLayerTest {
    private val editor = editor()
    private val S = 1_000_000L

    private fun base(): Project =
        editor.appendToMain(Project("p", "t"), listOf(video("a", 10, 1920, 1080), video("b", 10, 1920, 1080))).ok()

    @Test
    fun `an adjustment layer changes the film under it and nothing elsewhere`() {
        val added = editor.addAdjustment(base(), 8 * S) as EditResult.Success
        val id = added.selectedClipId!!
        assertEquals(TrackType.ADJUST, added.project.findClip(id)!!.first.type)
        var p = editor.setColor(added.project, id, ColorSpec().with(ColorAdjustment.SATURATION, -100)).ok()
        p = editor.setEffect(p, id, VisualEffect.VIGNETTE, 40).ok()

        val plan = RenderPlanner.plan(p)!!
        val layers = plan.adjustments
        // Untouched, then the layer across the cut between the two clips, then untouched again.
        assertEquals(listOf(0L, 8 * S, 13 * S), layers.map { it.startUs })
        assertEquals(listOf(8 * S, 5 * S, 7 * S), layers.map { it.durationUs })
        assertTrue(layers[0].color.isNeutral && layers[0].effects.isEmpty())
        assertEquals(-100, layers[1].color.value(ColorAdjustment.SATURATION))
        assertEquals(VisualEffect.VIGNETTE, layers[1].effects.single().type)
        // The clips themselves are not changed.
        assertTrue(plan.video.all { it.color.isNeutral && it.effects.isEmpty() })

        val back = ProjectCodec.decode(ProjectCodec.encode(p))
        assertEquals(p.tracks.map { it.type }, back.tracks.map { it.type })
    }

    @Test
    fun `an empty adjustment layer plans nothing`() {
        val added = editor.addAdjustment(base(), 0) as EditResult.Success
        assertTrue(RenderPlanner.plan(added.project)!!.adjustments.isEmpty())
    }
}
