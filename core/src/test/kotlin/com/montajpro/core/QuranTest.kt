package com.montajpro.core

import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.RejectReason
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.Clip
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.US_PER_SECOND
import com.montajpro.core.model.VerseRef
import com.montajpro.core.quran.MAX_AYAT_PER_VIDEO
import com.montajpro.core.quran.QURAN_LOOKS
import com.montajpro.core.quran.OwnRecitation
import com.montajpro.core.quran.QuranFonts
import com.montajpro.core.quran.QuranStyles
import com.montajpro.core.quran.QuranRequest
import com.montajpro.core.quran.QuranText
import com.montajpro.core.quran.QuranVideoBuilder
import com.montajpro.core.quran.RECITERS
import com.montajpro.core.quran.RecitationSync
import com.montajpro.core.quran.SURAHS
import com.montajpro.core.quran.TOTAL_AYAT
import com.montajpro.core.quran.VerseFitter
import com.montajpro.core.quran.VersePages
import com.montajpro.core.quran.audioNeeded
import com.montajpro.core.quran.ayahMark
import com.montajpro.core.quran.ayahTail
import com.montajpro.core.quran.ayahNumber
import com.montajpro.core.quran.quranLook
import com.montajpro.core.render.RenderPlanner
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuranTest {

    private val text = QuranText.bundled

    /** Stands in for the device's text measuring: so many letters fit at the largest size. */
    private fun fitter(letters: Int) = VerseFitter { words, style, _ ->
        VersePages.weight(words) <= letters * 88 / style.sizePermille
    }

    private fun recitation(numbers: List<Int>, seconds: (Int) -> Long = { 4 }): Map<Int, MediaRef> =
        numbers.associateWith {
            MediaRef("file:///a/$it.mp3", "$it.mp3", MediaKind.AUDIO, seconds(it) * US_PER_SECOND, hasAudio = true)
        }

    private fun request(
        surah: Int,
        from: Int,
        to: Int,
        basmala: Boolean = true,
        seconds: (Int) -> Long = { 4 },
        background: List<MediaRef> = listOf(image("bg")),
        look: String = "night",
        font: String = "amiriquran",
    ) = QuranRequest(
        surah = surah,
        from = from,
        to = to,
        reciter = RECITERS.first(),
        audio = recitation(audioNeeded(surah, from, to, basmala), seconds),
        look = quranLook(look),
        aspect = AspectRatio.R9_16,
        background = background,
        font = font,
        basmala = basmala,
    )

    private fun build(request: QuranRequest, letters: Int = 120): Project =
        QuranVideoBuilder(editor(), text, fitter(letters)).build(Project("p", "test"), request)

    private fun Project.verses(): List<Clip> =
        tracks.flatMap { it.clips }.filter { it.verse != null }.sortedBy { it.startUs }

    private fun Project.voice(): List<Clip> =
        tracks.filter { it.type == TrackType.VOICE }.flatMap { it.clips }.sortedBy { it.startUs }

    @Test
    fun theTextIsTheFileTanzilPublishes() {
        val digest = MessageDigest.getInstance("SHA-256").digest(QuranText.open().use { it.readBytes() })
        assertEquals(
            "315c6a68c1f8b9f1a05b4ce6a955aef923085fe9859a97511a23cc266c1a341e",
            digest.joinToString("") { "%02x".format(it) },
        )
        val head = QuranText.open().use { it.readBytes() }.decodeToString(0, 1500)
        assertTrue(head.contains("Tanzil Quran Text (Uthmani, Version 1.1)"))
        assertTrue(head.contains("CHANGING IT IS NOT ALLOWED"))
    }

    @Test
    fun all114SurahsAndAll6236AyatAreThere() {
        assertEquals(114, SURAHS.size)
        assertEquals((1..114).toList(), SURAHS.map { it.number })
        SURAHS.forEach { surah ->
            assertEquals(surah.arabic, surah.ayat, text.surah(surah.number).size)
            assertTrue(text.surah(surah.number).all { it.isNotBlank() && "  " !in it })
        }
        assertEquals(TOTAL_AYAT, SURAHS.sumOf { it.ayat })
        assertEquals(1, ayahNumber(1, 1))
        assertEquals(8, ayahNumber(2, 1))
        assertEquals(262, ayahNumber(2, 255))
        assertEquals(TOTAL_AYAT, ayahNumber(114, 6))
    }

    @Test
    fun theBasmalaIsKeptApartFromTheFirstAyah() {
        assertNull(text.basmala(1))
        assertNull(text.basmala(9))
        assertEquals(112, (1..114).count { text.basmala(it) != null })
        assertEquals("الٓمٓ", text.ayah(2, 1))
        assertEquals(listOf(1, 6222, 6223), audioNeeded(112, 1, 2, basmala = true))
        assertEquals(listOf(6222, 6223), audioNeeded(112, 1, 2, basmala = false))
        assertEquals(listOf(6223), audioNeeded(112, 2, 2, basmala = true))
        assertEquals(listOf(1), audioNeeded(1, 1, 1, basmala = true))
        assertEquals(listOf(ayahNumber(9, 1)), audioNeeded(9, 1, 1, basmala = true))
    }

    @Test
    fun pagesOfEveryAyahJoinBackIntoItUnchanged() {
        for (surah in 1..114) {
            text.surah(surah).forEach { ayah ->
                for (room in listOf(25, 90)) {
                    val pages = VersePages.split(ayah) { VersePages.weight(it) <= room }
                    assertEquals(ayah, pages.joinToString(" "))
                    // No page starts with a mark that belongs to the word before it.
                    assertTrue(pages.all { page -> page.first().let { it.isLetter() || it == '۞' } })
                }
            }
        }
    }

    @Test
    fun aLongAyahIsSplitAtPauseMarks() {
        val ayah = text.ayah(2, 282)
        val pages = VersePages.split(ayah) { VersePages.weight(it) <= 110 }
        assertTrue(pages.size > 5)
        val stops = "ۖۗۘۚۛ"
        assertTrue(pages.dropLast(1).count { page -> page.last() in stops } >= pages.size / 2)
    }

    @Test
    fun timeIsSharedByLettersAndAddsUp() {
        val timings = VersePages.timings(listOf("اب", "ابتثجح", "ا"), 9_000_001L)
        assertEquals(9_000_001L, timings.sum())
        assertTrue(timings[1] > timings[0] && timings[0] > timings[2])
    }

    @Test
    fun eachAyahShowsExactlyWhileItIsRecited() {
        val seconds = mapOf(1 to 5L, 6222 to 3L, 6223 to 4L, 6224 to 2L, 6225 to 6L)
        val project = build(request(112, 1, 4, seconds = { seconds.getValue(it) }))

        val voice = project.voice()
        val verses = project.verses()
        assertEquals(5, voice.size)
        assertEquals(listOf(0, 1, 2, 3, 4), verses.map { it.verse!!.ayah })
        assertEquals(voice.map { it.startUs }, verses.map { it.startUs })
        assertEquals(voice.map { it.endUs }, verses.map { it.endUs })
        assertEquals(1, project.tracks.count { it.type == TrackType.VOICE })
        assertEquals(text.basmala(112), verses[0].text)
        assertEquals(text.ayah(112, 1) + "\u00A0۝١", verses[1].text)
        assertEquals("۝٢٨٦", ayahMark(286))
        assertEquals(20_600_000L, project.durationUs)

        val plain = project.tracks.flatMap { it.clips }.filter { it.isText && it.verse == null }
        assertEquals(setOf("سورة الإخلاص", "القارئ: مشاري العفاسي"), plain.map { it.text }.toSet())
        assertTrue(plain.all { it.startUs == 0L && it.endUs == project.durationUs })
        assertNotNull(RenderPlanner.plan(project))
    }

    @Test
    fun eachMeaningSitsUnderItsAyahForAsLongAsItIsRecited() {
        val meanings = mapOf(1 to "قل يا محمد هو الله الواحد", 2 to "الذي يقصده الخلق في حوائجهم")
        val seconds = mapOf(1 to 5L, 6222 to 3L, 6223 to 4L, 6224 to 2L, 6225 to 6L)
        val project = build(request(112, 1, 4, seconds = { seconds.getValue(it) }).copy(meanings = meanings))

        val verses = project.verses()
        val explained = project.tracks.flatMap { it.clips }
            .filter { it.isText && it.verse == null && it.text in meanings.values }
            .sortedBy { it.startUs }
        assertEquals(meanings.values.toList(), explained.map { it.text })
        assertEquals(verses[1].startUs, explained[0].startUs)
        assertEquals(verses[1].endUs, explained[0].endUs)
        assertEquals(verses[2].startUs, explained[1].startUs)
        assertEquals(verses[2].endUs, explained[1].endUs)
        assertTrue(explained.all { it.textStyle!!.posYPermille > verses[1].textStyle!!.posYPermille })
        assertTrue(verses.all { it.textStyle!!.posYPermille == 400 })
        assertNotNull(RenderPlanner.plan(project))
    }

    @Test
    fun aLongMeaningIsPagedAndKeepsEveryWord() {
        val long = List(80) { "كلمة$it" }.joinToString(" ")
        val project = build(request(112, 1, 1, basmala = false, seconds = { 20 }).copy(meanings = mapOf(1 to long)), letters = 60)
        val pages = project.tracks.flatMap { it.clips }
            .filter { it.isText && it.verse == null && it.text!!.startsWith("كلمة") }
            .sortedBy { it.startUs }
        assertTrue(pages.size > 1)
        assertEquals(long, pages.joinToString(" ") { it.text!! })
        pages.zipWithNext().forEach { (a, b) -> assertEquals(a.endUs, b.startUs) }
        assertEquals(20 * US_PER_SECOND, pages.last().endUs)
    }

    @Test
    fun anOwnRecordingIsCutAtThePausesNearestToTheWords() {
        // Four lines of sound with pauses after 3 s, 7 s and 9 s; 12 s in all.
        val peaks = ByteArray(12 * 25) { 50 }
        for (pause in listOf(3, 7, 9)) for (i in pause * 25 - 10 until pause * 25 + 5) peaks[i] = 1
        val starts = RecitationSync.starts(listOf(30, 40, 20, 30), 12 * US_PER_SECOND, peaks)
        assertEquals(4, starts.size)
        assertEquals(0L, starts[0])
        listOf(3, 7, 9).forEachIndexed { i, second ->
            assertTrue("start ${i + 1} at ${starts[i + 1]}", kotlin.math.abs(starts[i + 1] - second * US_PER_SECOND) < 400_000)
        }
        val blind = RecitationSync.starts(listOf(10, 10), 10 * US_PER_SECOND, null)
        assertEquals(listOf(0L, 5 * US_PER_SECOND), blind)
    }

    @Test
    fun anOwnRecordingPlaysOnceAndEachAyahShowsInItsPart() {
        val audio = MediaRef("file:///a/me.m4a", "me.m4a", MediaKind.AUDIO, 12 * US_PER_SECOND, hasAudio = true)
        val starts = listOf(0L, 2 * US_PER_SECOND, 5 * US_PER_SECOND, 8 * US_PER_SECOND, 10 * US_PER_SECOND)
        val project = build(request(112, 1, 4).copy(own = OwnRecitation(audio, starts)))
        assertEquals(1, project.voice().size)
        assertEquals(12 * US_PER_SECOND, project.voice().single().endUs)
        val verses = project.verses()
        assertEquals(starts, verses.map { it.startUs })
        assertEquals(starts.drop(1) + 12 * US_PER_SECOND, verses.map { it.endUs })
        val plain = project.tracks.flatMap { it.clips }.filter { it.isText && it.verse == null }
        assertEquals(setOf("سورة الإخلاص"), plain.map { it.text }.toSet())
    }

    @Test
    fun aLongAyahBecomesPagesWhoseWordsAreTheAyah() {
        val project = build(request(2, 282, 282, seconds = { 120 }), letters = 60)
        val verses = project.verses()
        assertTrue(verses.size > 5)
        assertTrue(verses.all { it.verse == VerseRef(2, 282) })
        val mark = ayahTail(282)
        assertEquals(text.ayah(2, 282) + mark, verses.joinToString(" ") { it.text!! })
        assertTrue(verses.last().text!!.endsWith(mark))
        assertEquals(0L, verses.first().startUs)
        assertEquals(120 * US_PER_SECOND, verses.last().endUs)
        verses.zipWithNext().forEach { (a, b) -> assertEquals(a.endUs, b.startUs) }
        assertEquals(1, verses.map { it.textStyle!!.sizePermille }.distinct().size)
    }

    @Test
    fun theBackgroundCoversTheRecitationWhateverItIsMadeOf() {
        val long = build(request(2, 1, 100, seconds = { 8 }))
        assertTrue(long.durationUs >= long.voice().last().endUs)
        assertTrue(long.mainTrack.clips.size >= 2)
        val headers = long.tracks.flatMap { it.clips }.filter { it.text == "سورة البقرة" }.sortedBy { it.startUs }
        assertEquals(long.durationUs, headers.sumOf { it.durationUs })

        val clip = video("v", seconds = 7)
        val mixed = build(request(112, 1, 4, background = listOf(clip, image("p")), look = "mine"))
        assertTrue(mixed.durationUs >= mixed.voice().last().endUs)
        assertTrue(mixed.durationUs - mixed.voice().last().endUs <= US_PER_SECOND)
        // The video's own sound is silenced under the recitation.
        assertTrue(mixed.mainTrack.clips.all { it.volumePercent == 0 || it.media!!.kind == MediaKind.IMAGE })
        assertTrue(mixed.mainTrack.clips.all { it.fillFrame && !it.color.isNeutral })

        val three = build(request(1, 1, 7, background = listOf(image("a"), image("b"), image("c"))))
        assertEquals(3, three.mainTrack.clips.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun tooManyAyatAreRefused() {
        build(request(2, 1, MAX_AYAT_PER_VIDEO + 1))
    }

    @Test
    fun anotherFontKeepsTheSizeSeenAndBringsItsOwnLineSpacing() {
        val style = QuranStyles.verse("amiriquran", quranLook("night"))
        val amiri = QuranFonts.restyle(style, "amiri")
        assertEquals(style.sizePermille, amiri.sizePermille)
        assertEquals(125, amiri.lineSpacingPercent)
        val lateef = QuranFonts.restyle(style, "lateef")
        assertEquals((style.sizePermille * 14 + 5) / 10, lateef.sizePermille)
        assertEquals(QuranStyles.verse("lateef", quranLook("night")).lineSpacingPercent, lateef.lineSpacingPercent)
        val back = QuranFonts.restyle(lateef, "amiriquran")
        assertEquals(style, back)
    }

    @Test
    fun quranTextCannotBeChangedAndKeepsToItsFonts() {
        val editor = editor()
        val project = build(request(112, 1, 4))
        val verse = project.verses()[1]
        val style = verse.textStyle!!

        val reworded = editor.updateText(project, verse.id, verse.text + " ا", style)
        assertEquals(EditResult.Rejected(RejectReason.SCRIPTURE), reworded)
        val wrongFont = editor.updateText(project, verse.id, verse.text!!, style.copy(font = "lalezar"))
        assertEquals(EditResult.Rejected(RejectReason.SCRIPTURE), wrongFont)
        val restyled = editor.updateText(project, verse.id, verse.text!!, style.copy(font = "scheherazadenew"))
        assertTrue(restyled is EditResult.Success)

        // The look of an ordinary caption does not reach the ayat.
        val header = project.tracks.flatMap { it.clips }.first { it.text == "سورة الإخلاص" }
        val changed = project.copy(
            tracks = project.tracks.map { track ->
                track.copy(
                    clips = track.clips.map {
                        if (it.id == header.id) it.copy(textStyle = it.textStyle!!.copy(font = "lalezar")) else it
                    },
                )
            },
        )
        val applied = editor.applyCaptionStyleToAll(changed, header.id) as EditResult.Success
        assertTrue(applied.project.verses().all { it.textStyle!!.font == "amiriquran" })
        // Nor does an ayah's look change each ayah's own size, or reach the captions.
        val bigger = editor.updateText(project, verse.id, verse.text!!, style.copy(font = "amiri")) as EditResult.Success
        val all = editor.applyCaptionStyleToAll(bigger.project, verse.id) as EditResult.Success
        assertTrue(all.project.verses().all { it.textStyle!!.font == "amiri" })
        assertEquals(project.verses().map { it.textStyle!!.sizePermille }, all.project.verses().map { it.textStyle!!.sizePermille })
        assertEquals("cairo", all.project.tracks.flatMap { it.clips }.first { it.id == header.id }.textStyle!!.font)
    }

    @Test
    fun versesSurviveSavingAndSplitting() {
        val project = build(request(103, 1, 3))
        val read = ProjectCodec.decode(ProjectCodec.encode(project))
        assertEquals(project, read)
        val verse = project.verses()[1]
        val split = editor().split(project, verse.id, verse.startUs + US_PER_SECOND) as EditResult.Success
        val halves = split.project.verses().filter { it.verse == verse.verse }
        assertEquals(2, halves.size)
        assertTrue(halves.all { it.text == verse.text })
    }

    @Test
    fun recitersAndLooksAreDistinct() {
        assertEquals(12, RECITERS.size)
        assertEquals(RECITERS.size, RECITERS.map { it.id }.distinct().size)
        assertEquals(RECITERS.size, RECITERS.map { it.name.ar }.distinct().size)
        assertTrue(RECITERS.all { it.url(1).startsWith("https://cdn.islamic.network/quran/audio/") })
        assertEquals(QURAN_LOOKS.size, QURAN_LOOKS.map { it.id }.distinct().size)
    }
}
