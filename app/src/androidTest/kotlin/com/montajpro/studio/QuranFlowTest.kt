package com.montajpro.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.montajpro.core.engine.TimelineEditor
import com.montajpro.core.export.ExportSettings
import com.montajpro.core.export.FrameSize
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.Clip
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.US_PER_SECOND
import com.montajpro.core.quran.MAX_AYAT_PER_VIDEO
import com.montajpro.core.quran.QuranFonts
import com.montajpro.core.quran.QuranRequest
import com.montajpro.core.quran.QuranText
import com.montajpro.core.quran.QuranVideoBuilder
import com.montajpro.core.quran.RECITERS
import com.montajpro.core.quran.SURAHS
import com.montajpro.core.quran.TOTAL_AYAT
import com.montajpro.core.quran.audioNeeded
import com.montajpro.core.quran.ayahTail
import com.montajpro.core.quran.ayahNumber
import com.montajpro.core.quran.quranLook
import com.montajpro.core.render.AudioLane
import com.montajpro.core.render.AudioSegment
import com.montajpro.core.render.RenderPlan
import com.montajpro.core.render.VideoSegment
import com.montajpro.feature.quran.TextVerseFitter
import com.montajpro.media.quran.RecitationStore
import com.montajpro.media.stock.StockHttp
import com.montajpro.rendering.CompositionFactory
import com.montajpro.rendering.DrawnText
import com.montajpro.rendering.ExportEngine
import com.montajpro.rendering.TextRenderer
import com.montajpro.studio.support.DeviceSetup
import com.montajpro.studio.support.EditorRobot
import com.montajpro.studio.support.ExportedVideo
import com.montajpro.studio.support.captionPixels
import com.montajpro.studio.support.keepPicture
import com.montajpro.ui.R
import dagger.hilt.android.EntryPointAccessors
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val IKHLAS = 112
private const val KAWTHAR = 108

/** The surah's name typed without its hamza, which the search has to forgive. */
private const val IKHLAS_TYPED = "الاخلاص"

/** The part of the frame an ayah may take, as the app's own fitter has it. */
private const val ROOM = 0.55f

private const val LONGEST_AYAT = 30
private const val WINDOW_MS = 10

/** How far the sound of an ayah may sit from where its words are shown. */
private const val SYNC_MS = 150

/** How much that distance may differ from one ayah to another: it must not add up. */
private const val DRIFT_MS = 40

/** The long recitation: this many files one after another, listened for in finer steps. */
private const val PARTS = 30
private const val FINE_MS = 5

/**
 * The Quran templates: every ayah is written whole with the real fonts, a surah is taken from the
 * home screen to an exported film whose voice and words are on time, and recitations are fetched
 * ahead and deleted. The two flows talk to the real recitation server.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class QuranFlowTest {

    @get:Rule(order = 0)
    val device = DeviceSetup(importMedia = false)

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app by lazy { EditorRobot(compose) }
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val renderer: TextRenderer by lazy {
        EntryPointAccessors.fromApplication(context.applicationContext, InspectionEntryPoint::class.java).textRenderer()
    }

    // region every ayah

    @Test
    fun everyAyahIsWrittenWholeAndInsideTheFrame() {
        val problems = mutableListOf<String>()
        var checked = 0
        for (surah in SURAHS) {
            for (from in 1..surah.ayat step MAX_AYAT_PER_VIDEO) {
                val to = minOf(surah.ayat, from + MAX_AYAT_PER_VIDEO - 1)
                checked += check(film(surah.number, from, to), surah.number, from, to, problems)
            }
        }
        assertEquals("Not every ayah was written", TOTAL_AYAT, checked)

        val longest = SURAHS
            .flatMap { surah -> (1..surah.ayat).map { surah.number to it } }
            .sortedByDescending { (surah, ayah) -> QuranText.bundled.ayah(surah, ayah).length }
            .take(LONGEST_AYAT)
        val shapes = listOf(AspectRatio.R9_16, AspectRatio.R1_1, AspectRatio.R16_9)
        for (font in QuranFonts.all) {
            for (shape in shapes) {
                for ((surah, ayah) in longest) {
                    check(film(surah, ayah, ayah, font.id, shape), surah, ayah, ayah, problems)
                }
            }
        }
        sheets()
        problems.take(40).forEach { Log.w("Acceptance", "Quran layout: $it") }
        assertTrue("${problems.size} problems, the first:\n" + problems.take(10).joinToString("\n"), problems.isEmpty())
    }

    /** A film built as the app builds it, with stand-ins for the files it does not read. */
    private fun film(
        surah: Int,
        from: Int,
        to: Int,
        font: String = QuranFonts.DEFAULT,
        aspect: AspectRatio = AspectRatio.R9_16,
    ): Project {
        val audio = audioNeeded(surah, from, to, true).associateWith {
            MediaRef("file:///$it.mp3", "$it", MediaKind.AUDIO, 5 * US_PER_SECOND, hasAudio = true)
        }
        val picture = MediaRef("file:///sample.png", "sample", MediaKind.IMAGE, 0, 1080, 1920)
        val request = QuranRequest(
            surah = surah,
            from = from,
            to = to,
            reciter = RECITERS.first(),
            audio = audio,
            look = quranLook("night"),
            aspect = aspect,
            background = listOf(picture),
            font = font,
        )
        val editor = TimelineEditor { UUID.randomUUID().toString() }
        return QuranVideoBuilder(editor, QuranText.bundled, TextVerseFitter(renderer))
            .build(Project("quran", "quran"), request)
    }

    private fun verses(project: Project): List<Clip> =
        project.tracks.flatMap { it.clips }.filter { it.verse != null }.sortedBy { it.startUs }

    /** Returns how many ayat of the film were looked at; the basmala before them is not counted. */
    private fun check(project: Project, surah: Int, from: Int, to: Int, problems: MutableList<String>): Int {
        val shape = project.aspect
        val width = if (shape.w >= shape.h) 1080 * shape.w / shape.h else 1080
        val height = if (shape.w >= shape.h) 1080 else 1080 * shape.h / shape.w
        val byAyah = verses(project).groupBy { checkNotNull(it.verse).ayah }
        for ((ayah, pages) in byAyah) {
            val wanted = if (ayah == 0) {
                checkNotNull(QuranText.bundled.basmala(surah))
            } else {
                QuranText.bundled.ayah(surah, ayah) + ayahTail(ayah)
            }
            // The pages, put together again, have to be the ayah and nothing else.
            if (pages.joinToString(" ") { checkNotNull(it.text) } != wanted) problems += "$surah:$ayah is not whole"
            for (page in pages) {
                val style = checkNotNull(page.textStyle)
                val size = renderer.measure(checkNotNull(page.text), style, width, height)
                if (size.height > height * ROOM + 1 || size.width > width) {
                    problems += "$surah:$ayah in ${style.font} ${shape.w}:${shape.h} takes ${size.width}x${size.height}"
                }
            }
        }
        val ayat = byAyah.keys.filter { it > 0 }
        if (ayat.sorted() != (from..to).toList()) problems += "$surah:$from-$to has ayat $ayat"
        return ayat.size
    }

    /** The same passages in the six fonts side by side, to be looked at. */
    private fun sheets() {
        val longest = verses(film(2, 282, 282)).filter { checkNotNull(it.verse).ayah == 282 }.size
        Log.i("Acceptance", "Ayat al-Dayn is shown on $longest pages")
        val passages = listOf(1 to 7, 2 to 255, 2 to 282, IKHLAS to 1)
        val cellWidth = 360
        val cellHeight = 640
        passages.forEach { (surah, ayah) ->
            val sheet = Bitmap.createBitmap(cellWidth * 3, cellHeight * 2, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(sheet)
            canvas.drawColor(Color.rgb(16, 20, 40))
            QuranFonts.all.forEachIndexed { index, font ->
                val clips = verses(film(surah, ayah, ayah, font.id)).filter { checkNotNull(it.verse).ayah == ayah }
                // The last page carries the ayah's mark.
                val page = clips.last()
                val layer = Bitmap.createBitmap(cellWidth, cellHeight, Bitmap.Config.ARGB_8888)
                renderer.draw(layer, listOf(DrawnText(checkNotNull(page.text), checkNotNull(page.textStyle))))
                canvas.drawBitmap(layer, (index % 3) * cellWidth.toFloat(), (index / 3) * cellHeight.toFloat(), null)
                layer.recycle()
            }
            keepPicture("quran-fonts-$surah-$ayah", sheet)
            sheet.recycle()
        }
    }

    // endregion

    // region from the home screen to a film

    @Test
    fun aSurahBecomesAFilmWithItsWordsOnTime() {
        step("60-quran-maker") { maker() }
        var id = ""
        step("61-quran-project") { id = create() }
        step("62-quran-editor") { editor(id) }
        step("63-quran-export") { export() }
        step("64-quran-sync") { verifyOutput(app.load(id)) }
    }

    private fun step(name: String, body: () -> Unit) {
        try {
            body()
        } catch (e: Throwable) {
            Log.e("Acceptance", "FAIL $name", e)
            app.screenshot("failed-$name")
            throw AssertionError("Step $name failed: ${e.message}", e)
        }
        app.screenshot("step-$name")
        Log.i("Acceptance", "PASS $name")
    }

    private fun maker() {
        app.click("home-quran")
        app.awaitTag("quran-preview")
        settle(3_000)
        app.screenshot("quran-maker")
        compose.onNodeWithTag("quran-looks").performScrollTo()
        for (look in listOf("mushaf", "emerald", "dawn", "black")) {
            compose.onNodeWithTag("quran-looks").performScrollToNode(hasTestTag("quran-look-$look"))
            compose.onNodeWithTag("quran-look-$look").performClick()
            settle(2_500)
            app.screenshot("quran-look-$look")
        }
        compose.onNodeWithTag("quran-looks").performScrollToNode(hasTestTag("quran-look-night"))
        app.click("quran-look-night")
        compose.onNodeWithTag("quran-fonts").performScrollTo()
        settle(2_500)
        app.screenshot("quran-maker-fonts")
        compose.onNodeWithTag("quran-ayah-numbers").performScrollTo()
        settle(1_500)
        app.screenshot("quran-maker-end")

        compose.onNodeWithTag("quran-surah").performScrollTo().performClick()
        app.awaitTag("surah-search")
        app.screenshot("quran-surahs")
        compose.onNodeWithTag("surah-search").performTextReplacement(IKHLAS_TYPED)
        app.awaitTag("surah-$IKHLAS")
        app.click("surah-$IKHLAS")
        settle(3_000)
        app.screenshot("quran-maker-ikhlas")
    }

    private fun create(): String {
        val before = app.projectIds()
        val ready = hasTestTag("quran-create") and isEnabled()
        app.await("the button to be ready") { compose.onAllNodes(ready).fetchSemanticsNodes().isNotEmpty() }
        app.click("quran-create")
        app.await("the video to be built", 300_000) { app.exists("timeline") || app.exists("quran-problem") }
        assertFalse("The maker reported a problem (see screenshot)", app.exists("quran-problem"))
        val id = (app.projectIds() - before).single()

        val made = app.load(id)
        assertEquals(AspectRatio.R9_16, made.aspect)
        val voice = voice(made)
        assertEquals("The basmala and four ayat are expected", 5, voice.size)
        voice.zipWithNext().forEach { (one, next) -> assertEquals(one.endUs, next.startUs) }
        voice.forEach { clip ->
            val media = checkNotNull(clip.media)
            assertTrue("No file for ${media.name}", File(checkNotNull(Uri.parse(media.uri).path)).length() > 1_000)
            assertTrue("An ayah of ${clip.durationUs} us", clip.durationUs > US_PER_SECOND / 2)
        }
        val words = verses(made)
        assertEquals(listOf(0, 1, 2, 3, 4), words.map { checkNotNull(it.verse).ayah })
        assertEquals(voice.map { it.startUs }, words.map { it.startUs })
        assertEquals(voice.map { it.endUs }, words.map { it.endUs })
        assertEquals(QuranText.bundled.basmala(IKHLAS), words[0].text)
        for (ayah in 1..4) {
            assertEquals(QuranText.bundled.ayah(IKHLAS, ayah) + ayahTail(ayah), words[ayah].text)
        }
        val captions = made.tracks.filter { it.type == TrackType.TEXT }.flatMap { it.clips }.mapNotNull { it.text }
        assertTrue("No surah name in $captions", "سورة الإخلاص" in captions)
        assertTrue("No reciter in $captions", "القارئ: ${RECITERS.first().name.ar}" in captions)
        return id
    }

    private fun voice(project: Project): List<Clip> =
        project.tracks.filter { it.type == TrackType.VOICE }.flatMap { it.clips }.sortedBy { it.startUs }

    /** The words of an ayah can be restyled but not typed over. */
    private fun editor(id: String) {
        app.awaitPreview()
        settle(2_000)
        app.screenshot("quran-editor")
        val basmala = compose.activity.getString(R.string.quran_basmala_name)
        compose.onAllNodes(hasContentDescription(basmala, substring = true)).onFirst().performClick()
        app.tool("edit-text")
        app.awaitTag("text-verse")
        assertFalse("An ayah can be typed over", app.exists("text-input"))
        app.screenshot("quran-editor-words")
        app.click("text-tab-FONT")
        app.awaitTag("font-amiriquran")
        assertFalse("A font without the mushaf's marks is offered", app.exists("font-cairo"))
        settle(2_000)
        app.screenshot("quran-editor-fonts")
        compose.onNodeWithTag("font-grid").performScrollToNode(hasTestTag("font-scheherazadenew"))
        app.click("font-scheherazadenew")
        settle(1_500)
        app.screenshot("quran-editor-other-font")
        app.click("panel-close")
        val saved = app.awaitSaved(id, "the other font") { verses(it)[0].textStyle?.font == "scheherazadenew" }
        assertEquals(QuranText.bundled.basmala(IKHLAS), verses(saved)[0].text)
        app.tool("deselect", ifPresent = true)
    }

    private fun export() {
        app.click("editor-export")
        app.awaitTag("export-start")
        val small = hasText("480p", substring = true) and hasAnyAncestor(hasTestTag("export-resolution"))
        compose.onNode(small).performScrollTo().performClick()
        app.await("480p to be chosen") { compose.onAllNodes(small and isSelected()).fetchSemanticsNodes().isNotEmpty() }
        app.click("export-start")
        app.await("the export to finish", 360_000) { app.exists("export-done") || app.exists("export-error") }
        assertTrue("The export reported an error (see screenshot)", app.exists("export-done"))
    }

    private fun verifyOutput(project: Project) {
        val video = checkNotNull(ExportedVideo.newest(context)) { "Nothing in Movies/MontajPro" }
        val info = video.info()
        val wanted = project.durationUs / 1000
        Log.i("Acceptance", "Quran export: $info, project $wanted ms")
        assertTrue("Not upright: $info", info.height > info.width)
        assertTrue("No sound: $info", info.audioMime != null)
        assertTrue("Wrong length: $info", abs(info.durationMs - wanted) < 400)

        verses(project).forEach { clip ->
            val ayah = checkNotNull(clip.verse).ayah
            val frame = video.frame((clip.startUs + clip.durationUs / 2) / 1_000_000.0)
            keepPicture("quran-frame-$ayah", frame)
            assertTrue("No words on screen during ayah $ayah", frame.captionPixels() > 20)
        }

        // Each recitation file is looked for in the film's sound around the moment its words appear.
        val heard = video.sound().loudness(WINDOW_MS)
        val shifts = voice(project).mapIndexed { index, clip ->
            val file = Uri.parse(checkNotNull(clip.media).uri)
            val recited = ExportedVideo(context, file).sound().loudness(WINDOW_MS)
            val at = (clip.startUs / 1000 / WINDOW_MS).toInt()
            val (shift, likeness) = closest(recited, heard, at, 1_000 / WINDOW_MS)
            Log.i("Acceptance", "Quran sync: part $index is ${shift * WINDOW_MS} ms from its words, likeness $likeness")
            assertTrue("Part $index of the recitation is not heard ($likeness)", likeness > 0.8)
            assertTrue("Part $index is ${shift * WINDOW_MS} ms from its words", abs(shift * WINDOW_MS) <= SYNC_MS)
            shift * WINDOW_MS
        }
        // The parts follow one another, so an error in the length of each would add up: over a
        // hundred ayat even a few milliseconds apiece would be heard.
        val drift = shifts.maxOf { it } - shifts.minOf { it }
        assertTrue("The recitation drifts from its words: $shifts ms", drift <= DRIFT_MS)
    }

    /**
     * Where around [at] the stretch [part] of loudness is found in [whole]: the shift in windows and
     * how alike the two are there, from -1 to 1.
     */
    private fun closest(part: FloatArray, whole: FloatArray, at: Int, reach: Int): Pair<Int, Double> {
        var best = 0
        var bestLikeness = -2.0
        for (shift in -reach..reach) {
            val indices = part.indices.filter { at + shift + it in whole.indices }
            if (indices.size < part.size / 2) continue
            val a = indices.sumOf { part[it].toDouble() } / indices.size
            val b = indices.sumOf { whole[at + shift + it].toDouble() } / indices.size
            var together = 0.0
            var one = 0.0
            var other = 0.0
            for (index in indices) {
                val x = part[index] - a
                val y = whole[at + shift + index] - b
                together += x * y
                one += x * x
                other += y * y
            }
            val likeness = together / sqrt((one * other).coerceAtLeast(1e-12))
            if (likeness > bestLikeness) {
                best = shift
                bestLikeness = likeness
            }
        }
        return best to bestLikeness
    }

    // endregion

    // region a long recitation

    /**
     * Thirty ayah files one after another, exported by the app's own engine: the last has to be heard
     * where the timeline puts it as exactly as the first. The picture is tiny and slow, since only
     * the sound is looked at.
     */
    @Test
    fun aLongRecitationDoesNotDrift() = runBlocking<Unit> {
        val store = RecitationStore(context, StockHttp())
        val reciter = RECITERS.first()
        val numbers = listOf(1) + (1..4).map { ayahNumber(IKHLAS, it) }
        val files = numbers.map { number ->
            store.fetch(reciter, number)
            store.media(reciter, number, "$number")
        }
        val parts = List(PARTS) { files[it % files.size] }
        var length = 0L
        val starts = parts.map { media -> length.also { length += media.durationUs } }

        val picture = File(context.cacheDir, "drift.png")
        Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888).also { bitmap ->
            picture.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        val still = MediaRef(Uri.fromFile(picture).toString(), "still", MediaKind.IMAGE, 0, 320, 180)
        val voice = parts.mapIndexed { index, media ->
            AudioSegment("part-$index", media, 0, 0, media.durationUs, 100, 0, 0)
        }
        val plan = RenderPlan(
            durationUs = length,
            aspect = AspectRatio.R16_9,
            video = listOf(VideoSegment("still", still, 0, length, 100, 0, 0, 0, false)),
            audioLanes = listOf(AudioLane(TrackType.VOICE, voice)),
            texts = emptyList(),
        )
        val graphics = EntryPointAccessors
            .fromApplication(context.applicationContext, InspectionEntryPoint::class.java)
            .graphics()
        val output = File(context.cacheDir, "drift.mp4")
        output.delete()
        ExportEngine(context, CompositionFactory(renderer, graphics))
            .export(plan, FrameSize(320, 180), ExportSettings(frameRate = 5), output) {}

        val heard = ExportedVideo(context, Uri.fromFile(output)).sound().loudness(FINE_MS)
        val recited = files.map { ExportedVideo(context, Uri.parse(it.uri)).sound().loudness(FINE_MS) }
        val shifts = starts.mapIndexed { index, start ->
            val at = ((start + FINE_MS * 500L) / (FINE_MS * 1000L)).toInt()
            val (shift, likeness) = closest(recited[index % recited.size], heard, at, 1_000 / FINE_MS)
            assertTrue("Part $index is not heard ($likeness)", likeness > 0.8)
            shift * FINE_MS
        }
        Log.i("Acceptance", "Long recitation of ${length / 1000} ms: shifts $shifts ms")
        output.delete()
        val drift = shifts.maxOf { it } - shifts.minOf { it }
        assertTrue("The recitation drifts over $PARTS parts: $shifts ms", drift <= DRIFT_MS)
        assertTrue("The recitation is late or early: $shifts ms", shifts.all { abs(it) <= SYNC_MS })
    }

    // endregion

    // region recitations kept for later

    @Test
    fun aRecitationIsFetchedAheadAndDeleted() {
        val first = ayahNumber(KAWTHAR, 1)
        val files = (first until first + 3).map { File(context.filesDir, "recitations/${RECITERS.first().id}/$it.mp3") }
        app.click("home-quran")
        app.click("quran-recitations")
        app.awaitTag("recitations-list")
        settle(2_000)
        app.screenshot("quran-recitations")
        val row = hasTestTag("recitations-state-$KAWTHAR")
        compose.onNodeWithTag("recitations-list").performScrollToNode(row)
        app.click("recitations-download-$KAWTHAR")
        // The row offers deleting as soon as one file is in, so wait for all of them as well.
        app.await("the surah to arrive", 240_000) {
            files.all { it.length() > 1_000 } && app.exists("recitations-delete-$KAWTHAR") &&
                !app.exists("recitations-download-$KAWTHAR")
        }
        app.screenshot("quran-recitations-downloaded")

        app.click("recitations-delete-$KAWTHAR")
        compose.onNodeWithText(compose.activity.getString(R.string.tool_delete)).performClick()
        app.await("the files to be gone") { files.none { it.exists() } }
        app.await("the row to offer the download again") { app.exists("recitations-download-$KAWTHAR") }
    }

    // endregion

    /** Lets drawing happen before the screen is photographed; frames are only drawn while synced. */
    private fun settle(milliseconds: Long) {
        val until = SystemClock.uptimeMillis() + milliseconds
        while (SystemClock.uptimeMillis() < until) {
            Thread.sleep(100)
            compose.waitForIdle()
        }
    }
}
