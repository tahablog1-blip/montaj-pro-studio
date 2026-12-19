package com.montajpro.core

import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.graphics.QrCode
import com.montajpro.core.model.Project
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.model.US_PER_SECOND
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextAndQrTest {
    private val e = editor()

    @Test fun `curve and speaker name survive saving and opening`() {
        val style = TextStyleSpec(curvePercent = -45, speaker = "أحمد", speakerArgb = 0xFF1E88E5)
        val p = e.addText(Project("p", "t"), "مرحباً", US_PER_SECOND, style).ok()
        val back = ProjectCodec.decode(ProjectCodec.encode(p))
        val clip = back.tracks.flatMap { it.clips }.first { it.text == "مرحباً" }
        assertEquals(-45, clip.textStyle!!.curvePercent)
        assertEquals("أحمد", clip.textStyle!!.speaker)
        assertEquals(0xFF1E88E5, clip.textStyle!!.speakerArgb)
    }

    @Test fun `a long speaker name and a wild curve are kept in range`() {
        val style = TextStyleSpec(curvePercent = 500, speaker = "س".repeat(90))
        val p = e.addText(Project("p", "t"), "نص", 0, style).ok()
        val clip = ProjectCodec.decode(ProjectCodec.encode(p)).tracks.flatMap { it.clips }.first { it.text == "نص" }
        assertEquals(100, clip.textStyle!!.curvePercent)
        assertEquals(40, clip.textStyle!!.speaker.length)
    }

    @Test fun `qr codes have the right size and finder squares`() {
        for ((text, version) in listOf("HI" to 1, "https://wa.me/966500000000" to 3, "x".repeat(200) to 10)) {
            val grid = assertNotNullAndGet(QrCode.encode(text))
            assertTrue(text, grid.size >= 17 + 4 * version - 8)
            val n = grid.size
            for ((ox, oy) in listOf(0 to 0, n - 7 to 0, 0 to n - 7)) {
                for (i in 0 until 7) {
                    assertTrue(grid[oy][ox + i]); assertTrue(grid[oy + 6][ox + i])
                    assertTrue(grid[oy + i][ox]); assertTrue(grid[oy + i][ox + 6])
                }
                assertTrue(grid[oy + 3][ox + 3])
            }
        }
    }

    @Test fun `qr text that is too long is refused`() {
        assertNull(QrCode.encode("x".repeat(QrCode.MAX_BYTES + 1)))
        assertNotNull(QrCode.encode("رابط عربي ".repeat(10)))
    }

    private fun assertNotNullAndGet(grid: Array<BooleanArray>?): Array<BooleanArray> {
        assertNotNull(grid)
        return grid!!
    }
}
