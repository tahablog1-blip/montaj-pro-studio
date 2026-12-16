package com.montajpro.feature.templates

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.montajpro.core.domain.CreateProjectFromTemplate
import com.montajpro.core.domain.TemplateLibrary
import com.montajpro.core.engine.TimelineEditor
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.Project
import com.montajpro.core.templates.MontageTemplate
import com.montajpro.core.templates.Moment
import com.montajpro.core.templates.TemplateBuilder
import com.montajpro.core.templates.TemplateCatalog
import com.montajpro.core.templates.TemplateChoice
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The navigation argument naming the template to show. */
const val TEMPLATE_ID_ARG = "templateId"

sealed interface TemplateStep {
    data object Editing : TemplateStep

    data object PickingMedia : TemplateStep

    data object PickingMusic : TemplateStep

    data object Creating : TemplateStep

    data class Created(val projectId: String) : TemplateStep
}

sealed interface TemplateMessage {
    data class TooFew(val needed: Int, val chosen: Int) : TemplateMessage

    data object Failed : TemplateMessage
}

private data class PreviewInput(
    val arabic: Boolean,
    val texts: Map<String, String>,
    val fill: Boolean,
    val music: MediaRef?,
)

/** What the user is setting up before a template becomes a project. */
@HiltViewModel
class TemplateDetailViewModel @Inject constructor(
    private val saved: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val editor: TimelineEditor,
    private val createProject: CreateProjectFromTemplate,
    library: TemplateLibrary,
) : ViewModel() {

    val template: MontageTemplate =
        saved.get<String>(TEMPLATE_ID_ARG)?.let { TemplateCatalog.byId(it) ?: library.byId(it) } ?: TemplateCatalog.all.first()

    /** Only the lines the user touched; the others keep the sample of the current language. */
    var texts by mutableStateOf(
        template.texts.mapNotNull { slot -> saved.get<String>(TEXT_KEY + slot.id)?.let { slot.id to it } }.toMap(),
    )
        private set

    var fill by mutableStateOf(saved.get<Boolean>(FILL_KEY) ?: true)
        private set

    var music by mutableStateOf<MediaRef?>(null)
        private set

    var step by mutableStateOf<TemplateStep>(TemplateStep.Editing)
        private set

    var message by mutableStateOf<TemplateMessage?>(null)
        private set

    /** The film as it stands, on sample art. Never saved. */
    var preview by mutableStateOf<Project?>(null)
        private set

    private var arabic by mutableStateOf<Boolean?>(null)
    private var samples: List<MediaRef> = emptyList()

    init {
        viewModelScope.launch {
            snapshotFlow { arabic?.let { PreviewInput(it, texts, fill, music) } }
                .filterNotNull()
                .distinctUntilChanged()
                .collectLatest { input ->
                    // Typing does not rebuild the film on every letter.
                    if (preview != null) delay(PREVIEW_DELAY_MS)
                    buildPreview(input)
                }
        }
    }

    fun setLanguage(inArabic: Boolean) {
        arabic = inArabic
    }

    fun setText(id: String, value: String) {
        val words = value.take(MAX_TEXT)
        saved[TEXT_KEY + id] = words
        texts = texts + (id to words)
    }

    fun changeFill(value: Boolean) {
        saved[FILL_KEY] = value
        fill = value
    }

    fun pickMedia() {
        message = null
        step = TemplateStep.PickingMedia
    }

    fun pickMusic() {
        step = TemplateStep.PickingMusic
    }

    fun closePicker() {
        step = TemplateStep.Editing
    }

    fun useMusic(media: List<MediaRef>) {
        music = media.firstOrNull { it.kind == MediaKind.AUDIO } ?: music
        step = TemplateStep.Editing
    }

    fun removeMusic() {
        music = null
    }

    fun dismissMessage() {
        message = null
    }

    fun create(name: String, media: List<MediaRef>) {
        if (step == TemplateStep.Creating) return
        val pictures = media.filter { it.kind != MediaKind.AUDIO }
        if (pictures.size < template.minShots) {
            message = TemplateMessage.TooFew(template.minShots, pictures.size)
            step = TemplateStep.Editing
            return
        }
        step = TemplateStep.Creating
        val choice = TemplateChoice(pictures, texts, arabic ?: true, fill, music)
        viewModelScope.launch {
            step = try {
                TemplateStep.Created(createProject(name, template, choice).id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not create the project from ${template.id}", e)
                message = TemplateMessage.Failed
                TemplateStep.Editing
            }
        }
    }

    private suspend fun buildPreview(input: PreviewInput) {
        try {
            if (samples.isEmpty()) samples = withContext(Dispatchers.IO) { drawSamples() }
            preview = withContext(Dispatchers.Default) {
                TemplateBuilder(editor).build(
                    Project(id = "preview", name = "preview"),
                    template,
                    TemplateChoice(samples, input.texts, input.arabic, input.fill, input.music),
                )
            }
        } catch (e: IOException) {
            Log.e(TAG, "Could not draw the sample art", e)
            message = TemplateMessage.Failed
        }
    }

    /** Enough shots to show every kind of change and every line that belongs to a shot. */
    private fun drawSamples(): List<MediaRef> {
        val lastNamed = template.texts.maxOfOrNull { (it.moment as? Moment.Shot)?.index ?: -1 } ?: -1
        val count = maxOf(SAMPLE_SHOTS, lastNamed + 1).coerceIn(template.minShots, template.maxShots)
        val size = TemplateScenes.frame(template.aspect, SAMPLE_SHORT_SIDE)
        val folder = File(context.cacheDir, "templates/${template.id}")
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Cannot create ${folder.path}")
        return (0 until count).map { index ->
            val file = File(folder, "$index.png")
            val bitmap = TemplateScenes.scene(template, index, size)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            MediaRef(
                uri = Uri.fromFile(file).toString(),
                name = "sample-${index + 1}.png",
                kind = MediaKind.IMAGE,
                durationUs = 0,
                width = size.width,
                height = size.height,
            )
        }
    }

    private companion object {
        const val TAG = "Templates"
        const val TEXT_KEY = "text:"
        const val FILL_KEY = "fill"
        const val MAX_TEXT = 120
        const val PREVIEW_DELAY_MS = 700L
        const val SAMPLE_SHOTS = 4
        const val SAMPLE_SHORT_SIDE = 540
    }
}
