package com.montajpro.core

import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.model.PinPoint
import com.montajpro.core.model.Pins
import com.montajpro.core.tracking.ArrayPicture
import com.montajpro.core.tracking.FrameSource
import com.montajpro.core.tracking.ObjectTracker
import com.montajpro.core.tracking.followObject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ObjectTrackerTest {

    /** A noisy grey field with a bright, patterned block centred at ([cx], [cy]). */
    private fun frame(cx: Int, cy: Int, w: Int = 480, h: Int = 270, seed: Int = 7): ArrayPicture {
        val px = IntArray(w * h)
        var s = seed
        for (i in px.indices) {
            s = s * 1103515245 + 12345
            val g = 90 + ((s ushr 16) and 0x1F)
            px[i] = g shl 16 or (g shl 8) or g
        }
        for (y in cy - 12..cy + 12) for (x in cx - 12..cx + 12) {
            if (x !in 0 until w || y !in 0 until h) continue
            val g = if ((x - cx + 12) / 6 % 2 == (y - cy + 12) / 6 % 2) 240 else 30
            px[y * w + x] = g shl 16 or (g shl 8) or g
        }
        return ArrayPicture(w, h, px)
    }

    @Test
    fun followsABlockAcrossTheFrame() {
        val tracker = ObjectTracker(100 / 480f, 100 / 270f, 0.06f)
        var last = tracker.next(frame(100, 100))!!
        for (step in 1..30) {
            val cx = 100 + step * 8
            val cy = 100 + step * 2
            last = tracker.next(frame(cx, cy, seed = step))!!
            assertEquals("x at step $step", cx / 480f, last.x, 0.02f)
            assertEquals("y at step $step", cy / 270f, last.y, 0.03f)
        }
        assertTrue(last.sure > 0.5f)
    }

    @Test
    fun letsGoWhenTheThingIsGone() {
        val tracker = ObjectTracker(200 / 480f, 120 / 270f, 0.06f)
        tracker.next(frame(200, 120))
        // The block leaves the frame entirely.
        tracker.next(frame(-200, -200, seed = 3))
        assertTrue(tracker.isLost)
    }

    @Test
    fun followObjectReadsUntilLost() = runBlocking {
        val spots = mutableListOf<Int>()
        val source = FrameSource { from, to, step, onFrame ->
            var t = from
            var i = 0
            while (t <= to) {
                val cx = if (i < 10) 150 + i * 6 else -300
                spots += cx
                if (!onFrame(t, frame(cx, 130, seed = i))) break
                t += step
                i++
            }
        }
        val path = followObject(source, 0, 3_000_000, 150 / 480f, 130 / 270f, 0.06f, 100_000)
        assertEquals(10, path.size)
        assertTrue(abs(path.last().second.x - 204 / 480f) < 0.02f)
    }

    @Test
    fun pinsBlendAndRoundTrip() {
        val pins = listOf(PinPoint(0, 0, 0), PinPoint(1_000_000, 100, -50), PinPoint(2_000_000, 200, 0))
        assertEquals(50f, Pins.at(pins, 500_000).first, 0.01f)
        assertEquals(-25f, Pins.at(pins, 500_000).second, 0.01f)
        assertEquals(200f, Pins.at(pins, 9_000_000).first, 0.01f)
        assertEquals(0f to 0f, Pins.at(emptyList(), 1))
        val messy = listOf(PinPoint(5, 2000, 0), PinPoint(1, 1, 1), PinPoint(1, 9, 9), PinPoint(-3, 0, 0))
        assertEquals(listOf(PinPoint(1, 1, 1), PinPoint(5, 1000, 0)), Pins.clean(messy))
    }

    @Test
    fun aTextKeepsItsPathThroughTheCodec() {
        val e = editor()
        val base = threeClips(e)
        val withText = e.addText(base, "هدف", 0).ok()
        val text = withText.tracks.flatMap { it.clips }.first { it.isText }
        val path = listOf(PinPoint(0, 0, 0), PinPoint(500_000, 40, -12))
        val p = e.setPin(withText, text.id, path).ok()
        val back = ProjectCodec.decode(ProjectCodec.encode(p))
        assertEquals(path, back.tracks.flatMap { it.clips }.first { it.id == text.id }.pin)
        val video = base.mainTrack.clips[0]
        assertTrue(e.setPin(p, video.id, path) is com.montajpro.core.engine.EditResult.Rejected)
    }

    @Test
    fun aPathIsKeptInTheOverlaysOwnTime() {
        val e = editor()
        val base = threeClips(e)
        val plan = com.montajpro.core.render.RenderPlanner.plan(base)!!
        val second = plan.video[1]
        val job = com.montajpro.core.tracking.PinPaths.job(
            plan, second.startUs + 200_000, second.startUs + 2_000_000, 0, 0.5f, 0.5f,
        )!!
        assertEquals(second.startUs + 200_000, job.fromFilmUs)
        val src = com.montajpro.core.tracking.PinPaths.sourceUs(job, job.fromFilmUs)
        assertEquals(job.fromFilmUs, com.montajpro.core.tracking.PinPaths.filmUs(job, src))
        val path = com.montajpro.core.tracking.PinPaths.path(
            job,
            listOf(src to com.montajpro.core.tracking.Spot(0.5f, 0.5f, 1f), src + 500_000 to com.montajpro.core.tracking.Spot(0.6f, 0.45f, 0.9f)),
        )
        assertEquals(listOf(PinPoint(0, 0, 0), PinPoint(500_000, 100, -50)), path)
    }
}
