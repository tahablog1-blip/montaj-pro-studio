package com.montajpro.core.export

import java.io.File
import java.io.RandomAccessFile

/**
 * MP4 and MOV share one file layout. A MOV is the same file with QuickTime named as its main
 * brand, which is what editors such as Final Cut and iMovie check.
 */
object QuickTime {
    private val FTYP = "ftyp".toByteArray(Charsets.US_ASCII)
    private val BRAND = "qt  ".toByteArray(Charsets.US_ASCII)

    /** Names QuickTime as the file's main brand. Returns false if the file has no type box first. */
    fun mark(file: File): Boolean = RandomAccessFile(file, "rw").use { raf ->
        if (raf.length() < 16) return@use false
        val head = ByteArray(8)
        raf.seek(4)
        raf.readFully(head)
        if (!head.copyOfRange(0, 4).contentEquals(FTYP)) return@use false
        raf.seek(8)
        raf.write(BRAND)
        true
    }

    fun brand(file: File): String = RandomAccessFile(file, "r").use { raf ->
        if (raf.length() < 12) return@use ""
        val bytes = ByteArray(4)
        raf.seek(8)
        raf.readFully(bytes)
        String(bytes, Charsets.US_ASCII)
    }
}
