package com.montajpro.core

import com.montajpro.core.engine.EditResult
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.TransformValue
import com.montajpro.core.render.OverlayLayout
import com.montajpro.core.render.RenderPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayTest {
    private val editor = editor()
    private val S = 1_000_000L

    private fun base(aspect: AspectRatio = AspectRatio.R16_9): Project =
        editor.appendToMain(Project("p", "t", aspect = aspect), listOf(video("main", 20, 1920, 1080))).ok()

    @Test
    fun `an overlay sits small in the corner and is planned over the video`() {
        val added = editor.addOverlay(base(), video("face", 90, 1920, 1080), 2 * S) as EditResult.Success
        val track = added.project.tracks.single { it.type == TrackType.OVERLAY }
        val clip = track.clips.single()
        assertEquals(60 * S, clip.durationUs)
        assertEquals(0, clip.volumePercent)
        val plan = RenderPlanner.plan(added.project)!!
        val cue = plan.overlays.single()
        assertEquals(2 * S, cue.startUs)
        assertEquals(20 * S, cue.endUs)
        val place = OverlayLayout.place(cue, 0, 1920, 1080, 1920, 1080)
        assertTrue(place.width < 1920 * 0.5f && place.centerX > 960 && place.centerY < 540)
    }

    @Test
    fun `split screen puts the overlay and the main video side by side`() {
        val added = editor.addOverlay(base(), video("other", 10, 1920, 1080), 0) as EditResult.Success
        val split = editor.splitScreen(added.project, added.selectedClipId!!) as EditResult.Success
        val overlay = split.project.tracks.single { it.type == TrackType.OVERLAY }.clips.single()
        val main = split.project.mainTrack.clips.single()
        assertEquals(25, overlay.transform[TransformValue.X])
        assertEquals(-25, main.transform[TransformValue.X])
        assertEquals(50, main.transform[TransformValue.SCALE])
        val cue = RenderPlanner.plan(split.project)!!.overlays.single()
        val place = OverlayLayout.place(cue, 0, 1920, 1080, 1920, 1080)
        assertEquals(1440f, place.centerX, 0.5f)
        assertEquals(960f, place.width, 0.5f)
    }

    @Test
    fun `a tall film splits top and bottom`() {
        val added = editor.addOverlay(base(AspectRatio.R9_16), video("other", 10, 1920, 1080), 0) as EditResult.Success
        val split = editor.splitScreen(added.project, added.selectedClipId!!) as EditResult.Success
        val overlay = split.project.tracks.single { it.type == TrackType.OVERLAY }.clips.single()
        assertEquals(25, overlay.transform[TransformValue.Y])
        assertEquals(-25, split.project.mainTrack.clips.single().transform[TransformValue.Y])
    }

    @Test
    fun `an overlay fades in`() {
        val added = editor.addOverlay(base(), video("face", 10, 1920, 1080), 0) as EditResult.Success
        val cue = RenderPlanner.plan(added.project)!!.overlays.single().copy(fadeInUs = S)
        assertEquals(0.5f, OverlayLayout.place(cue, S / 2, 100, 100, 100, 100).alpha, 0.01f)
    }

    @Test
    fun `the corner button undoes a split screen`() {
        val added = editor.addOverlay(base(), video("other", 10, 1920, 1080), 0) as EditResult.Success
        val id = added.selectedClipId!!
        val split = (editor.splitScreen(added.project, id) as EditResult.Success).project
        val back = editor.overlayToCorner(split, id).ok()
        assertEquals(com.montajpro.core.engine.OVERLAY_CORNER, back.findClip(id)!!.second.transform)
        assertTrue(back.mainTrack.clips.single().transform.isEmpty())
    }

    @Test
    fun `the grid puts the main video and three overlays in four places`() {
        var p = base()
        val ids = (1..3).map { n ->
            val added = editor.addOverlay(p, video("o$n", 10, 1920, 1080), 0) as EditResult.Success
            p = added.project
            added.selectedClipId!!
        }
        val grid = editor.gridScreen(p, ids[0]) as EditResult.Success
        val places = (listOf(grid.project.mainTrack.clips.single()) + ids.map { grid.project.findClip(it)!!.second })
            .map { it.transform }
        assertEquals(com.montajpro.core.engine.GRID_CELLS, places)
        val corner = editor.overlayToCorner(grid.project, ids[0]) as EditResult.Success
        assertTrue(corner.project.mainTrack.clips.single().transform.isEmpty())
    }
}
