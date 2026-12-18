package com.montajpro.feature.quran

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.montajpro.core.domain.CreateQuranVideo
import com.montajpro.core.domain.ProjectRepository
import com.montajpro.core.engine.TimelineEditor
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.quran.MAX_AYAT_PER_VIDEO
import com.montajpro.core.quran.MeaningBook
import com.montajpro.core.quran.QuranFonts
import com.montajpro.core.quran.QuranLook
import com.montajpro.core.quran.QuranRequest
import com.montajpro.core.quran.QuranStyles
import com.montajpro.core.quran.QuranText
import com.montajpro.core.quran.RECITERS
import com.montajpro.core.quran.Reciter
import com.montajpro.core.quran.SURAHS
import com.montajpro.core.quran.VersePages
import com.montajpro.core.quran.audioNeeded
import com.montajpro.core.quran.ayahTail
import com.montajpro.core.quran.ayahNumber
import com.montajpro.core.quran.meaningBook
import com.montajpro.core.quran.meaningsOf
import com.montajpro.core.quran.needsBasmala
import com.montajpro.core.quran.quranLook
import com.montajpro.core.quran.reciterById
import com.montajpro.core.quran.OwnRecitation
import com.montajpro.core.quran.QuranVideoBuilder
import com.montajpro.core.quran.RecitationSync
import com.montajpro.audio.WaveformExtractor
import com.montajpro.media.ThumbnailLoader
import com.montajpro.media.quran.MeaningStore
import com.montajpro.media.quran.RecitationStore
import com.montajpro.media.stock.StockException
import com.montajpro.media.stock.StockFailure
import com.montajpro.rendering.DrawnText
import com.montajpro.rendering.TextRenderer
import com.montajpro.ui.CaptionFonts
import com.montajpro.ui.CaptionTypefaces
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything the user chooses before a Quran video is built. */
data class QuranForm(
    val surah: Int = 1,
    val from: Int = 1,
    val to: Int = 7,
    val reciterId: String = RECITERS.first().id,
    val lookId: String = "night",
    val font: String = QuranFonts.DEFAULT,
    val aspect: AspectRatio = AspectRatio.R9_16,
    val basmala: Boolean = true,
    val surahName: Boolean = true,
    val reciterName: Boolean = true,
    val ayahNumbers: Boolean = true,
    /** The book whose meanings are written under each ayah; null for none. */
    val meaningId: String? = null,
) {
    val reciter: Reciter get() = reciterById(reciterId)
    val look: QuranLook get() = quranLook(lookId)
    val meaning: MeaningBook? get() = meaningBook(meaningId)
    val basmalaOffered: Boolean get() = needsBasmala(surah, from, true)
}

sealed interface QuranStep {
    data object Editing : QuranStep

    data object PickingMedia : QuranStep

    /** Choosing a recording of the user's own recitation. */
    data object PickingRecitation : QuranStep

    data class Downloading(val done: Int, val total: Int) : QuranStep

    data object Building : QuranStep

    data class Created(val projectId: String) : QuranStep
}

enum class QuranProblem { NO_MEDIA, OFFLINE, STORAGE, SERVER, MEANINGS, FAILED }

/** The meanings chosen for under the ayat could not be had; the recitation itself was fine. */
private class MeaningsUnavailable(cause: StockException) : Exception(cause)

@HiltViewModel
class QuranViewModel @Inject constructor(
    private val saved: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val store: RecitationStore,
    private val meanings: MeaningStore,
    private val repository: ProjectRepository,
    private val editor: TimelineEditor,
    private val renderer: TextRenderer,
    private val thumbnails: ThumbnailLoader,
) : ViewModel() {

    var form by mutableStateOf(restore())
        private set

    /** The user's own pictures and videos, for the look that stands on them. */
    var media by mutableStateOf<List<MediaRef>>(emptyList())
        private set

    /** The user's own recording of the ayat, recited in place of a reciter; null for a reciter. */
    var ownRecitation by mutableStateOf<MediaRef?>(null)
        private set

    var step by mutableStateOf<QuranStep>(QuranStep.Editing)
        private set

    var problem by mutableStateOf<QuranProblem?>(null)
        private set

    /** How many recitation files the choice needs that are not on the device; null while unknown. */
    var missing by mutableStateOf<Int?>(null)
        private set

    /** The text, read from the app's file once; null for the moment that takes. */
    var text by mutableStateOf<QuranText?>(null)
        private set

    private var work: Job? = null
    private var counting: Job? = null
    private val fontSamples = ConcurrentHashMap<String, Bitmap>()

    init {
        viewModelScope.launch {
            text = withContext(Dispatchers.Default) { QuranText.bundled }
        }
        count()
    }

    fun choose(surah: Int) {
        val ayat = SURAHS[surah - 1].ayat
        // A short surah whole; of a long one, the beginning.
        change(form.copy(surah = surah, from = 1, to = minOf(ayat, if (ayat <= SHORT_SURAH) ayat else FIRST_AYAT)))
    }

    /** Keeps the two ends in order, inside the surah and no further apart than one video holds. */
    fun from(value: Int) {
        val from = value.coerceIn(1, SURAHS[form.surah - 1].ayat)
        change(form.copy(from = from, to = form.to.coerceIn(ends(form.surah, from))))
    }

    fun to(value: Int) {
        change(form.copy(to = value.coerceIn(ends(form.surah, form.from))))
    }

    /** The ayat a video that starts at [from] may end at. */
    fun ends(surah: Int, from: Int): IntRange = from..minOf(SURAHS[surah - 1].ayat, from + MAX_AYAT_PER_VIDEO - 1)

    fun change(next: QuranForm) {
        val recitationChanged = next.reciterId != form.reciterId || next.surah != form.surah ||
            next.from != form.from || next.to != form.to || next.basmala != form.basmala
        form = next
        problem = null
        save(next)
        if (recitationChanged) count()
    }

    /** Looks again at what is on the device, as after visiting the downloads. */
    fun count() {
        val asked = form
        missing = null
        counting?.cancel()
        if (ownRecitation != null) {
            missing = 0
            return
        }
        counting = viewModelScope.launch {
            // A cancelled look drops its answer on the way back, so only the newest one is kept.
            missing = withContext(Dispatchers.IO) {
                audioNeeded(asked.surah, asked.from, asked.to, asked.basmala).toSet()
                    .count { !store.has(asked.reciter, it) }
            }
        }
    }

    fun pickMedia() {
        problem = null
        step = QuranStep.PickingMedia
    }

    fun closePicker() {
        step = QuranStep.Editing
    }

    fun pickRecitation() {
        problem = null
        step = QuranStep.PickingRecitation
    }

    fun useRecitation(chosen: List<MediaRef>) {
        chosen.firstOrNull { it.kind == MediaKind.AUDIO }?.let { ownRecitation = it }
        step = QuranStep.Editing
        count()
    }

    /** Back to a reciter's recitation. */
    fun dropRecitation() {
        ownRecitation = null
        count()
    }

    fun useMedia(chosen: List<MediaRef>) {
        val pictures = chosen.filter { it.kind != MediaKind.AUDIO }
        if (pictures.isNotEmpty()) media = pictures
        step = QuranStep.Editing
    }

    fun dismissProblem() {
        problem = null
    }

    fun cancel() {
        work?.cancel()
        step = QuranStep.Editing
        count()
    }

    /**
     * @param name what the new project is called.
     * @param arabic the language of the names written around the ayat.
     */
    fun create(name: String, arabic: Boolean) {
        if (work?.isActive == true) return
        val asked = form
        val own = media
        val recitation = ownRecitation
        problem = if (asked.look.ownMedia && own.isEmpty()) QuranProblem.NO_MEDIA else null
        if (problem != null) return
        step = QuranStep.Downloading(0, 0)
        work = viewModelScope.launch {
            step = try {
                QuranStep.Created(build(name, arabic, asked, own, recitation))
            } catch (e: CancellationException) {
                throw e
            } catch (e: MeaningsUnavailable) {
                Log.w(TAG, "The meanings could not be had", e)
                problem = QuranProblem.MEANINGS
                QuranStep.Editing
            } catch (e: StockException) {
                Log.w(TAG, "The recitation could not be had", e)
                problem = when (e.failure) {
                    StockFailure.OFFLINE -> QuranProblem.OFFLINE
                    StockFailure.STORAGE -> QuranProblem.STORAGE
                    else -> QuranProblem.SERVER
                }
                QuranStep.Editing
            } catch (e: Exception) {
                Log.e(TAG, "Could not build the video of ${asked.surah}:${asked.from}-${asked.to}", e)
                problem = QuranProblem.FAILED
                QuranStep.Editing
            }
            if (step == QuranStep.Editing) count()
        }
    }

    private suspend fun build(
        name: String,
        arabic: Boolean,
        asked: QuranForm,
        own: List<MediaRef>,
        recitation: MediaRef?,
    ): String {
        val reciter = asked.reciter
        val numbers = if (recitation == null) audioNeeded(asked.surah, asked.from, asked.to, asked.basmala) else emptyList()
        if (recitation == null) store.fetchAll(reciter, numbers) { done, total -> step = QuranStep.Downloading(done, total) }
        val explained = asked.meaning?.let { book ->
            val all = try {
                meanings.surah(book, asked.surah)
            } catch (e: StockException) {
                throw MeaningsUnavailable(e)
            }
            meaningsOf(all, asked.from, asked.to)
        }.orEmpty()
        step = QuranStep.Building

        val surah = SURAHS[asked.surah - 1]
        val first = ayahNumber(asked.surah, 1)
        val audio = numbers.associateWith { number ->
            // Number 1 is the basmala wherever the video is not of the first surah.
            val ayah = number - first + 1
            val what = if (ayah in 1..surah.ayat) "${surah.arabic} $ayah" else BASMALA_NAME
            store.media(reciter, number, "$what - ${reciter.name.of(arabic)}")
        }
        val peaks = recitation?.let { withContext(Dispatchers.IO) { WaveformExtractor(context).peaks(it.uri) } }
        return withContext(Dispatchers.Default) {
            val background = if (asked.look.ownMedia) own else listOf(QuranArt.file(context, asked.look, asked.aspect))
            val fitter = TextVerseFitter(renderer)
            val plain = QuranRequest(
                surah = asked.surah,
                from = asked.from,
                to = asked.to,
                reciter = reciter,
                audio = audio,
                look = asked.look,
                aspect = asked.aspect,
                background = background,
                font = asked.font,
                basmala = asked.basmala,
                surahName = asked.surahName,
                reciterName = asked.reciterName,
                ayahNumbers = asked.ayahNumbers,
                meanings = explained,
                arabic = arabic,
            )
            val request = recitation?.let { recording ->
                val weights = QuranVideoBuilder(editor, QuranText.bundled, fitter).weights(plain)
                val starts = RecitationSync.starts(weights, recording.durationUs, peaks)
                plain.copy(own = OwnRecitation(recording, starts))
            } ?: plain
            CreateQuranVideo(repository, editor, fitter)(name, QuranText.bundled, request).id
        }
    }

    /**
     * A still of what the choice will look like: the first ayah chosen, drawn by the same code that
     * draws the film.
     */
    suspend fun preview(asked: QuranForm, own: List<MediaRef>, arabic: Boolean): Bitmap = withContext(Dispatchers.Default) {
        val (width, height) = frameOf(asked.aspect, PREVIEW_SHORT_SIDE)
        val picture = if (asked.look.ownMedia) own.firstOrNull() else null
        val frame = QuranArt.draw(asked.look, width, height)
        if (picture != null) {
            thumbnails.load(picture.uri, picture.kind == MediaKind.IMAGE, 0, maxOf(width, height))
                ?.let { cover(frame, it) }
        }
        val quran = QuranText.bundled
        val verse = QuranStyles.verse(asked.font, asked.look, PREVIEW_VERSE_SIZE)
        val mark = if (asked.ayahNumbers) ayahTail(asked.from) else ""
        val fitter = TextVerseFitter(renderer)
        val words = quran.ayah(asked.surah, asked.from)
        val pages = VersePages.split(words) { fitter.fits(it + mark, verse, asked.aspect) }
        // Of a long ayah the first page, as the film will show it first.
        val shown = pages.first() + if (pages.size == 1) mark else ""
        val captions = buildList {
            add(DrawnText(shown, verse))
            val info = SURAHS[asked.surah - 1]
            if (asked.surahName) {
                val title = if (arabic) "سورة ${info.arabic}" else "Surah ${info.english}"
                add(DrawnText(title, QuranStyles.header(asked.look, asked.aspect)))
            }
            if (asked.reciterName) {
                val by = if (arabic) "القارئ: ${asked.reciter.name.ar}" else asked.reciter.name.en
                add(DrawnText(by, QuranStyles.reciter(asked.look, asked.aspect)))
            }
        }
        val layer = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        renderer.draw(layer, captions)
        Canvas(frame).drawBitmap(layer, 0f, 0f, null)
        layer.recycle()
        frame
    }

    /** The basmala in [font]: the way a font is chosen is by looking at it. */
    suspend fun fontSample(font: String): Bitmap? = withContext(Dispatchers.Default) {
        fontSamples[font] ?: run {
            val words = QuranText.bundled.ayah(1, 1)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                typeface = CaptionTypefaces.load(context, CaptionFonts.byId(font), false)
                color = 0xFFF4F3F8.toInt()
                textSize = SAMPLE_TEXT * QuranFonts.byId(font).scale.toFloat()
                textAlign = Paint.Align.CENTER
            }
            val bounds = Rect()
            paint.getTextBounds(words, 0, words.length, bounds)
            // Shrunk when needed so that the whole phrase is seen.
            val widest = SAMPLE_WIDTH * 0.94f
            val measured = paint.measureText(words)
            if (measured > widest) paint.textSize *= widest / measured
            paint.getTextBounds(words, 0, words.length, bounds)
            val bitmap = Bitmap.createBitmap(SAMPLE_WIDTH, SAMPLE_HEIGHT, Bitmap.Config.ARGB_8888)
            Canvas(bitmap).drawText(words, SAMPLE_WIDTH / 2f, SAMPLE_HEIGHT / 2f - bounds.exactCenterY(), paint)
            fontSamples.putIfAbsent(font, bitmap)
            fontSamples[font]
        }
    }

    /** Fills [frame] with [picture], cut at the sides it overflows, and dims it as the film will. */
    private fun cover(frame: Bitmap, picture: Bitmap) {
        val scale = maxOf(frame.width.toFloat() / picture.width, frame.height.toFloat() / picture.height)
        val width = (frame.width / scale).toInt()
        val height = (frame.height / scale).toInt()
        val left = (picture.width - width) / 2
        val top = (picture.height - height) / 2
        val canvas = Canvas(frame)
        canvas.drawBitmap(
            picture,
            Rect(left, top, left + width, top + height),
            Rect(0, 0, frame.width, frame.height),
            Paint(Paint.FILTER_BITMAP_FLAG),
        )
        canvas.drawColor(DIM_ARGB)
    }

    private fun restore(): QuranForm {
        val first = QuranForm()
        val surah = (saved.get<Int>(SURAH) ?: first.surah).coerceIn(1, SURAHS.size)
        val from = (saved.get<Int>(FROM) ?: first.from).coerceIn(1, SURAHS[surah - 1].ayat)
        return QuranForm(
            surah = surah,
            from = from,
            to = (saved.get<Int>(TO) ?: first.to).coerceIn(ends(surah, from)),
            reciterId = saved.get<String>(RECITER) ?: first.reciterId,
            lookId = saved.get<String>(LOOK) ?: first.lookId,
            font = saved.get<String>(FONT) ?: first.font,
            aspect = saved.get<String>(ASPECT)?.let(AspectRatio::valueOf) ?: first.aspect,
            basmala = saved.get<Boolean>(BASMALA) ?: first.basmala,
            surahName = saved.get<Boolean>(SURAH_NAME) ?: first.surahName,
            reciterName = saved.get<Boolean>(RECITER_NAME) ?: first.reciterName,
            ayahNumbers = saved.get<Boolean>(NUMBERS) ?: first.ayahNumbers,
            meaningId = saved.get<String>(MEANING)?.takeIf { meaningBook(it) != null },
        )
    }

    private fun save(form: QuranForm) {
        saved[SURAH] = form.surah
        saved[FROM] = form.from
        saved[TO] = form.to
        saved[RECITER] = form.reciterId
        saved[LOOK] = form.lookId
        saved[FONT] = form.font
        saved[ASPECT] = form.aspect.name
        saved[BASMALA] = form.basmala
        saved[SURAH_NAME] = form.surahName
        saved[RECITER_NAME] = form.reciterName
        saved[NUMBERS] = form.ayahNumbers
        saved[MEANING] = form.meaningId
    }

    private companion object {
        const val TAG = "Quran"
        const val SHORT_SURAH = 12
        const val FIRST_AYAT = 5
        const val PREVIEW_SHORT_SIDE = 360
        const val PREVIEW_VERSE_SIZE = 78
        const val SAMPLE_WIDTH = 520
        const val SAMPLE_HEIGHT = 150
        const val SAMPLE_TEXT = 58f
        const val DIM_ARGB = 0x66000000
        const val BASMALA_NAME = "البسملة"
        const val SURAH = "surah"
        const val FROM = "from"
        const val TO = "to"
        const val RECITER = "reciter"
        const val LOOK = "look"
        const val FONT = "font"
        const val ASPECT = "aspect"
        const val BASMALA = "basmala"
        const val SURAH_NAME = "surahName"
        const val RECITER_NAME = "reciterName"
        const val NUMBERS = "numbers"
        const val MEANING = "meaning"
    }
}
