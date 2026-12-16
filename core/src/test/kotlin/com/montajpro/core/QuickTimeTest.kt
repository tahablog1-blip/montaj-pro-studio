package com.montajpro.core

import com.montajpro.core.export.FileFormat
import com.montajpro.core.export.QuickTime
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class QuickTimeTest {
    @Test
    fun onlyTheBrandChanges() {
        val box = byteArrayOf(0, 0, 0, 24) + "ftypisom".toByteArray() + byteArrayOf(0, 0, 2, 0) +
            "isommp41".toByteArray() + ByteArray(40) { it.toByte() }
        val file = File.createTempFile("clip", ".mp4")
        try {
            file.writeBytes(box)
            assertTrue(QuickTime.mark(file))
            assertEquals("qt  ", QuickTime.brand(file))
            val after = file.readBytes()
            assertEquals(box.size, after.size)
            assertArrayEquals(box.copyOfRange(12, box.size), after.copyOfRange(12, after.size))
        } finally {
            file.delete()
        }
    }

    @Test
    fun aFileWithoutATypeBoxIsLeftAlone() {
        val file = File.createTempFile("clip", ".bin")
        try {
            file.writeBytes(ByteArray(64) { 7 })
            assertFalse(QuickTime.mark(file))
            assertTrue(file.readBytes().all { it == 7.toByte() })
        } finally {
            file.delete()
        }
    }

    @Test
    fun formatsCarryTheirFileTypes() {
        assertEquals("video/quicktime", FileFormat.MOV.mimeType)
        assertEquals("gif", FileFormat.GIF.extension)
    }
}
