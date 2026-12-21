package com.montajpro.feature.editor

import android.content.Context
import android.net.Uri
import com.montajpro.ai.CoachKeys
import com.montajpro.audio.PcmDecoder
import com.montajpro.core.captions.AutoCaptions
import com.montajpro.core.captions.Fillers
import com.montajpro.core.captions.Karaoke
import com.montajpro.core.captions.KaraokeLook
import com.montajpro.core.captions.SpokenWord
import com.montajpro.core.captions.TranscriptCut
import com.montajpro.core.coach.AiImage
import com.montajpro.core.coach.AiLanguage
import com.montajpro.core.coach.AiTasks
import com.montajpro.core.coach.AiText
import com.montajpro.core.coach.CoachException
import com.montajpro.core.coach.CoachProblem
import com.montajpro.core.coach.CoachProvider
import com.montajpro.core.coach.HttpAnswer
import com.montajpro.core.coach.HttpPost
import com.montajpro.core.coach.ShortClip
import com.montajpro.core.coach.TimedLine
import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.TimelineEditor
import com.montajpro.core.model.Clip
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType
import com.montajpro.media.MediaProbe
import com.montajpro.media.ProbeResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** The tools of the smart tools panel, in the order they are shown. */
enum class AiTool { SCRIPT, VOICE, TRANSLATE, KARAOKE, FILLERS, TEXT_EDIT, YOUTUBE, SHORTS, DUB, IMAGE }

/** What a tool did, shown under it. */
enum class AiDone { TRANSLATED, KARAOKE_ON, KARAOKE_OFF, FILLERS_CUT, NO_FILLERS, WORDS_BLEEPED, VOICE_ADDED, DUB_ADDED, IMAGE_ADDED, NO_CAPTIONS, NO_CLIP, NO_VOICE, NO_SOUND, WORDS_READY, WORDS_CUT }

data class AiState(
    val tool: AiTool = AiTool.SCRIPT,
    val provider: CoachProvider = CoachProvider.GEMINI,
    val hasKey: Boolean = false,
    val language: AiLanguage = AiLanguage.ARABIC,
    val idea: String = "",
    val seconds: Int = 60,
    val script: String = "",
    val speech: String = "",
    val withWords: Boolean = false,
    val shape: AiImage.Shape = AiImage.Shape.TALL,
    val picture: File? = null,
    val running: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val problem: CoachProblem? = null,
    val detail: String = "",
    val youtube: String = "",
    val shorts: List<ShortClip> = emptyList(),
    val result: AiDone? = null,
    val count: Int = 0,
    /** The words heard in [wordsClipId], with their times in its source, for editing by text. */
    val words: List<SpokenWord> = emptyList(),
    val wordsClipId: String? = null,
    /** The words struck out, by their place in [words]. */
    val struck: Set<Int> = emptySet(),
) {
    /** Which services this tool can use; empty when it needs no key. */
    val providers: List<CoachProvider>
        get() = when (tool) {
            AiTool.VOICE, AiTool.KARAOKE -> emptyList()
            AiTool.FILLERS, AiTool.TEXT_EDIT -> AutoCaptions.supported
            AiTool.IMAGE -> listOf(CoachProvider.GEMINI)
            else -> listOf(CoachProvider.CLAUDE, CoachProvider.GEMINI, CoachProvider.GROQ)
        }
}

/**
 * Smart tools that use the user's own key: writing a script, voicing it on the phone, translating
 * and dubbing captions, word-by-word captions, cutting hesitations, YouTube details, short clips
 * and pictures from a description.
 */
class AiController(
    private val scope: CoroutineScope,
    private val context: Context,
    private val keys: CoachKeys,
    private val editor: TimelineEditor,
    private val probe: MediaProbe,
    private val project: () -> Project?,
    private val selected: () -> Clip?,
    private val playhead: () -> Long,
    private val apply: (Project) -> Unit,
    private val commit: (EditResult) -> Unit,
    private val addPicked: (PickTarget, List<MediaRef>) -> Unit,
    private val seek: (Long) -> Unit,
) {
    private val mutable = MutableStateFlow(AiState())
    val state: StateFlow<AiState> = mutable.asStateFlow()
    private var job: Job? = null
    private val speech = SpeechMaker(context)

    fun refresh() = choose(mutable.value.tool)

    fun choose(tool: AiTool) {
        mutable.update { s ->
            val withTool = s.copy(tool = tool, problem = null, result = null)
            val list = withTool.providers
            val provider = when {
                list.isEmpty() || s.provider in list -> s.provider
                keys.lastProvider in list -> keys.lastProvider
                else -> list.first()
            }
            withTool.copy(provider = provider, hasKey = keys.has(provider))
        }
    }

    fun provider(provider: CoachProvider) = mutable.update { it.copy(provider = provider, hasKey = keys.has(provider), problem = null) }
    fun language(language: AiLanguage) = mutable.update { it.copy(language = language) }
    fun idea(text: String) = mutable.update { it.copy(idea = text.take(2000)) }
    fun seconds(value: Int) = mutable.update { it.copy(seconds = value.coerceIn(15, 600)) }
    fun script(text: String) = mutable.update { it.copy(script = text.take(20_000)) }
    fun speech(text: String) = mutable.update { it.copy(speech = text.take(20_000)) }
    fun withWords(on: Boolean) = mutable.update { it.copy(withWords = on) }
    fun shape(shape: AiImage.Shape) = mutable.update { it.copy(shape = shape) }

    fun saveKey(key: String) {
        if (key.isBlank()) return
        val provider = mutable.value.provider
        keys.save(provider, key.trim())
        keys.lastProvider = provider
        mutable.update { it.copy(hasKey = true, problem = null) }
    }

    fun removeKey() {
        keys.remove(mutable.value.provider)
        mutable.update { it.copy(hasKey = false) }
    }

    fun cancel() {
        job?.cancel()
        mutable.update { it.copy(running = false) }
    }

    fun close() {
        cancel()
        speech.close()
    }

    /** Sends the written script to the voice tool. */
    fun voiceScript() {
        val text = mutable.value.script
        mutable.update { it.copy(speech = text) }
        choose(AiTool.VOICE)
    }

    fun jumpTo(clip: ShortClip) = seek((clip.startSec * 1_000_000).toLong())

    // region captions

    /** The captions the user wrote or made, without Quran verses or graphics. */
    private fun captionClips(p: Project): List<Clip> = p.tracks
        .filter { it.type == TrackType.TEXT }
        .flatMap { it.clips }
        .filter { !it.text.isNullOrBlank() && it.verse == null && it.graphic == null }
        .sortedBy { it.startUs }

    private fun replaceClips(p: Project, changed: Map<String, Clip>): Project =
        p.copy(tracks = p.tracks.map { t -> t.copy(clips = t.clips.map { changed[it.id] ?: it }) })

    fun karaoke(look: KaraokeLook?) {
        val p = project() ?: return
        val clips = captionClips(p)
        if (clips.isEmpty()) return finish(AiDone.NO_CAPTIONS)
        val changed = clips.associate { c ->
            val style = c.textStyle ?: return@associate c.id to c
            c.id to c.copy(textStyle = if (look == null) Karaoke.off(style) else Karaoke.apply(style, look))
        }
        apply(replaceClips(p, changed))
        finish(if (look == null) AiDone.KARAOKE_OFF else AiDone.KARAOKE_ON, clips.size)
    }

    // endregion

    fun run() {
        if (job?.isActive == true) return
        val s = mutable.value
        if (s.providers.isNotEmpty()) keys.lastProvider = s.provider
        mutable.update { it.copy(running = true, done = 0, total = 0, problem = null, result = null) }
        job = scope.launch {
            try {
                when (s.tool) {
                    AiTool.SCRIPT -> writeScript(s)
                    AiTool.VOICE -> voice(s)
                    AiTool.TRANSLATE -> translate(s, dub = false)
                    AiTool.DUB -> translate(s, dub = true)
                    AiTool.FILLERS -> fillers(s)
                    AiTool.TEXT_EDIT -> transcript(s)
                    AiTool.YOUTUBE -> youtube(s)
                    AiTool.SHORTS -> shorts(s)
                    AiTool.IMAGE -> picture(s)
                    AiTool.KARAOKE -> Unit
                }
                mutable.update { it.copy(running = false) }
            } catch (e: CancellationException) {
                mutable.update { it.copy(running = false) }
                throw e
            } catch (e: CoachException) {
                mutable.update { it.copy(running = false, problem = e.problem, detail = e.detail) }
            } catch (e: NoVoiceException) {
                finish(AiDone.NO_VOICE)
            } catch (e: Exception) {
                mutable.update { it.copy(running = false, problem = CoachProblem.NETWORK) }
            }
        }
    }

    private fun finish(done: AiDone, count: Int = 0) = mutable.update { it.copy(running = false, result = done, count = count) }

    private fun key(s: AiState): String = keys.get(s.provider) ?: throw CoachException(CoachProblem.KEY_REJECTED, "no key")

    private suspend fun ask(s: AiState, system: String, user: String, json: Boolean): String {
        val key = key(s)
        return runInterruptible(Dispatchers.IO) { AiText.ask(s.provider, key, system, user, UrlTextPost, json) }
    }

    private suspend fun writeScript(s: AiState) {
        if (s.idea.isBlank()) return
        val text = AiTasks.readScript(ask(s, AiTasks.scriptSystem(s.language, forVoice = true), AiTasks.scriptUser(s.idea, s.seconds), json = false))
        mutable.update { it.copy(script = text) }
    }

    private fun voicesDir(): File = File(context.filesDir, "voices").apply { mkdirs() }

    private suspend fun voiced(text: String, language: AiLanguage): MediaRef? {
        val file = File(voicesDir(), "voice-${System.currentTimeMillis()}-${(0..9999).random()}.wav")
        speech.speak(text, language, file)
        return when (val probed = probe.probe(Uri.fromFile(file))) {
            is ProbeResult.Ok -> probed.media
            else -> null
        }
    }

    private suspend fun voice(s: AiState) {
        val pieces = speech.pieces(s.speech)
        if (pieces.isEmpty()) return
        val made = ArrayList<MediaRef>()
        pieces.forEachIndexed { i, piece ->
            mutable.update { it.copy(done = i, total = pieces.size) }
            voiced(piece, s.language)?.let { made += it }
        }
        if (made.isEmpty()) return finish(AiDone.NO_VOICE)
        withContext(Dispatchers.Main) { addPicked(PickTarget.Audio(TrackType.VOICE), made) }
        finish(AiDone.VOICE_ADDED, made.size)
    }

    private suspend fun translate(s: AiState, dub: Boolean) {
        val start = project() ?: return
        val clips = captionClips(start)
        if (clips.isEmpty()) return finish(AiDone.NO_CAPTIONS)
        val texts = clips.map { it.text.orEmpty() }
        val out = ArrayList<String>()
        val batches = texts.chunked(AiTasks.TRANSLATE_BATCH)
        val steps = batches.size + if (dub) clips.size else 0
        batches.forEachIndexed { i, batch ->
            mutable.update { it.copy(done = i, total = steps) }
            out += AiTasks.readTranslation(ask(s, AiTasks.translateSystem(s.language), AiTasks.translateUser(batch), json = true), batch)
        }
        if (!dub) {
            val latest = project() ?: start
            val changed = clips.mapIndexed { i, c -> c.id to c.copy(text = out[i]) }.toMap()
            apply(replaceClips(latest, changed))
            return finish(AiDone.TRANSLATED, clips.size)
        }
        var working = project() ?: start
        var added = 0
        clips.forEachIndexed { i, c ->
            mutable.update { it.copy(done = batches.size + i, total = steps) }
            val media = voiced(out[i], s.language) ?: return@forEachIndexed
            val result = editor.addAudio(working, media, TrackType.VOICE, c.startUs)
            if (result is EditResult.Success) {
                working = result.project
                added++
            }
        }
        if (added == 0) return finish(AiDone.NO_VOICE)
        apply(working)
        finish(AiDone.DUB_ADDED, added)
    }

    private fun timedLines(p: Project): List<TimedLine> = captionClips(p).map {
        TimedLine(it.startUs / 1e6, it.endUs / 1e6, it.text.orEmpty().replace('\n', ' '))
    }

    private suspend fun youtube(s: AiState) {
        val p = project() ?: return
        val lines = timedLines(p)
        if (lines.isEmpty()) return finish(AiDone.NO_CAPTIONS)
        val length = (p.durationUs / 1_000_000).toInt()
        val info = AiTasks.readYouTube(ask(s, AiTasks.youtubeSystem(s.language), AiTasks.timed(lines), json = true), length)
        mutable.update { it.copy(youtube = info.text()) }
    }

    private suspend fun shorts(s: AiState) {
        val p = project() ?: return
        val lines = timedLines(p)
        if (lines.isEmpty()) return finish(AiDone.NO_CAPTIONS)
        val clips = AiTasks.readShorts(ask(s, AiTasks.shortsSystem(s.language), AiTasks.timed(lines), json = true), p.durationUs / 1e6)
        mutable.update { it.copy(shorts = clips) }
    }

    private suspend fun picture(s: AiState) {
        if (s.idea.isBlank()) return
        val key = key(s)
        val bytes = runInterruptible(Dispatchers.IO) { AiImage.draw(key, s.idea, s.shape, UrlTextPost) }
        val file = File(File(context.filesDir, "pictures").apply { mkdirs() }, "picture-${System.currentTimeMillis()}.png")
        withContext(Dispatchers.IO) { file.writeBytes(bytes) }
        mutable.update { it.copy(picture = file) }
    }

    /** Puts the drawn picture on the video, as a clip of its own or on top. */
    fun usePicture(onTop: Boolean) {
        val file = mutable.value.picture ?: return
        scope.launch {
            when (val probed = probe.probe(Uri.fromFile(file))) {
                is ProbeResult.Ok -> {
                    addPicked(if (onTop) PickTarget.Overlay else PickTarget.Main, listOf(probed.media))
                    finish(AiDone.IMAGE_ADDED, 1)
                }
                else -> mutable.update { it.copy(problem = CoachProblem.UNREADABLE) }
            }
        }
    }

    /** The clip whose speech is worked on: the selected one, otherwise the video under the playhead. */
    private fun spokenClip(p: Project): Clip? =
        selected()?.takeIf { (it.media?.kind == MediaKind.VIDEO || it.media?.kind == MediaKind.AUDIO) && !it.isStill }
            ?: p.mainTrack.clips.firstOrNull { playhead() >= it.startUs && playhead() < it.endUs && it.media?.kind == MediaKind.VIDEO }

    /** Every word spoken in [clip], with its time in the clip's source; null when nothing was heard. */
    private suspend fun hear(s: AiState, clip: Clip): List<SpokenWord>? {
        val media = clip.media ?: return null
        val key = key(s)
        val decoder = PcmDecoder(context)
        val words = ArrayList<SpokenWord>()
        val pieces = ArrayList<Pair<Long, Long>>()
        var from = clip.sourceInUs
        while (from < clip.sourceOutUs) {
            val to = minOf(clip.sourceOutUs, from + PIECE_US)
            if (to - from >= 300_000) pieces += from to to
            from = to
        }
        var heard = false
        pieces.forEachIndexed { i, (a, b) ->
            mutable.update { it.copy(done = i, total = pieces.size) }
            val samples = withContext(Dispatchers.IO) { decoder.mono(Uri.parse(media.uri), a, b, AutoCaptions.SAMPLE_RATE) }
            if (samples == null || samples.isEmpty() || AutoCaptions.isSilent(samples)) return@forEachIndexed
            heard = true
            val wav = AutoCaptions.wav(samples)
            val offset = a / 1e6
            val found = runInterruptible(Dispatchers.IO) {
                AutoCaptions.transcribeWords(s.provider, key, wav, s.language == AiLanguage.ARABIC, CaptionMaker.UrlBytePost)
            }
            words += found.map { it.copy(startSec = it.startSec + offset, endSec = it.endSec + offset) }
        }
        return if (heard) words.sortedBy { it.startSec } else null
    }

    private suspend fun fillers(s: AiState) {
        val p = project() ?: return
        val clip = spokenClip(p) ?: return finish(AiDone.NO_CLIP)
        val words = hear(s, clip) ?: return finish(AiDone.NO_SOUND)
        val cuts = Fillers.cuts(words, s.withWords)
            .map { (a, b) -> (a * 1_000_000).toLong() to (b * 1_000_000).toLong() }
            .filter { (a, b) -> b > a && a >= clip.sourceInUs && b <= clip.sourceOutUs }
        if (cuts.isEmpty()) return finish(AiDone.NO_FILLERS)
        val latest = project() ?: p
        withContext(Dispatchers.Main) { commit(editor.cutOutRanges(latest, clip.id, cuts)) }
        finish(AiDone.FILLERS_CUT, cuts.size)
    }

    // region editing by text

    private suspend fun transcript(s: AiState) {
        val p = project() ?: return
        val clip = spokenClip(p) ?: return finish(AiDone.NO_CLIP)
        val words = hear(s, clip)?.filter { it.endSec * 1e6 > clip.sourceInUs && it.startSec * 1e6 < clip.sourceOutUs }
        if (words.isNullOrEmpty()) return finish(AiDone.NO_SOUND)
        mutable.update { it.copy(words = words, wordsClipId = clip.id, struck = emptySet()) }
        finish(AiDone.WORDS_READY, words.size)
    }

    /** Strikes a word out of the transcript, or brings it back. */
    fun toggleWord(index: Int) = mutable.update {
        it.copy(struck = if (index in it.struck) it.struck - index else it.struck + index, result = null)
    }

    /** Plays the film from the moment a word is said. */
    fun hearWord(index: Int) {
        val s = mutable.value
        val word = s.words.getOrNull(index) ?: return
        val clip = s.wordsClipId?.let { id -> project()?.findClip(id)?.second } ?: return
        val at = (word.startSec * 1_000_000).toLong().coerceIn(clip.sourceInUs, clip.sourceOutUs)
        seek(clip.startUs + clip.offsetOf(at))
    }

    /** Cuts the struck words out of the clip; the words list is then heard afresh if needed. */
    fun cutStruck() {
        val s = mutable.value
        val p = project() ?: return
        val clip = s.wordsClipId?.let { p.findClip(it)?.second } ?: return finish(AiDone.NO_CLIP)
        val cuts = TranscriptCut.cuts(s.words, s.struck)
            .map { (a, b) -> a.coerceIn(clip.sourceInUs, clip.sourceOutUs) to b.coerceIn(clip.sourceInUs, clip.sourceOutUs) }
            .filter { (a, b) -> b > a }
        if (cuts.isEmpty()) return
        commit(editor.cutOutRanges(p, clip.id, cuts))
        // The clip was cut into pieces, so the old word times no longer point at one clip.
        mutable.update { it.copy(words = emptyList(), wordsClipId = null, struck = emptySet(), result = AiDone.WORDS_CUT, count = s.struck.size) }
    }

    /** Hides the struck words under a beep instead of cutting them out, so the film keeps its length. */
    fun bleepStruck() {
        val s = mutable.value
        val p = project() ?: return
        val clip = s.wordsClipId?.let { p.findClip(it)?.second } ?: return finish(AiDone.NO_CLIP)
        val ranges = TranscriptCut.cuts(s.words, s.struck, padSec = 0.02)
        if (ranges.isEmpty()) return
        scope.launch {
            val beep = MadeSounds.media(context, com.montajpro.core.audio.MadeSound.BLEEP, context.getString(com.montajpro.ui.R.string.sound_bleep))
            val now = project() ?: return@launch
            commit(editor.bleep(now, clip.id, ranges, beep))
            mutable.update { it.copy(words = emptyList(), wordsClipId = null, struck = emptySet(), result = AiDone.WORDS_BLEEPED, count = s.struck.size) }
        }
    }

    // endregion

    private object UrlTextPost : HttpPost {
        override fun post(url: String, headers: Map<String, String>, body: String): HttpAnswer {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 20_000
                connection.readTimeout = 300_000
                connection.doOutput = true
                headers.forEach { (k, v) -> connection.setRequestProperty(k, v) }
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                return HttpAnswer(code, stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: "")
            } finally {
                connection.disconnect()
            }
        }
    }

    private companion object {
        const val PIECE_US = 120_000_000L
    }
}
