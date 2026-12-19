package com.montajpro.core.quran

import java.io.InputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/**
 * The text of the Quran as published by the Tanzil Project (https://tanzil.net), Uthmani script,
 * version 1.1, under CC BY 3.0. The file is carried exactly as distributed, copyright block
 * included, and its licence allows no change to the text: nothing here alters a letter or a mark.
 */
class QuranText private constructor(
    private val ayat: List<List<String>>,
    private val basmalas: List<String?>,
) {
    /** The text of one ayah; [surah] and [ayah] are counted from 1. */
    fun ayah(surah: Int, ayah: Int): String = ayat[surah - 1][ayah - 1]

    fun surah(surah: Int): List<String> = ayat[surah - 1]

    /** The basmala that opens a surah, kept apart from its first ayah; none for surahs 1 and 9. */
    fun basmala(surah: Int): String? = basmalas[surah - 1]

    companion object {
        const val RESOURCE = "/quran/quran-uthmani.xml"

        /** Read once, on first use; takes a moment, so first use belongs off the main thread. */
        val bundled: QuranText by lazy { open().use(::parse) }

        fun open(): InputStream =
            checkNotNull(QuranText::class.java.getResourceAsStream(RESOURCE)) { "The Quran text is missing" }

        fun parse(stream: InputStream): QuranText {
            val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(stream).documentElement
            val surahs = root.children("sura")
            val ayat = surahs.map { surah -> surah.children("aya").map { it.getAttribute("text") } }
            val basmalas = surahs.map { surah ->
                surah.children("aya").first().getAttribute("bismillah").takeIf { it.isNotEmpty() }
            }
            return QuranText(ayat, basmalas)
        }

        private fun Element.children(tag: String): List<Element> {
            val found = getElementsByTagName(tag)
            return (0 until found.length).map { found.item(it) as Element }
        }
    }
}

/** The place of an ayah among all 6236, counted from 1; the audio server names its files by it. */
fun ayahNumber(surah: Int, ayah: Int): Int = SURAHS.take(surah - 1).sumOf { it.ayat } + ayah

const val TOTAL_AYAT = 6236
