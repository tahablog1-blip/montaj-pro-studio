package com.montajpro.feature.templates

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.montajpro.core.domain.SettingsRepository
import com.montajpro.core.domain.TemplateLibrary
import com.montajpro.core.templates.MontageTemplate
import com.montajpro.rendering.TextRenderer
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class TemplatesMessage { IMPORTED, SAVED_FILE, DELETED, BAD_FILE, FILE_ERROR }

/** Draws the pictures of the gallery's cards once and keeps them while the gallery is open. */
@HiltViewModel
class TemplatesViewModel @Inject constructor(
    private val renderer: TextRenderer,
    private val library: TemplateLibrary,
    private val settingsRepository: SettingsRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val stills = ConcurrentHashMap<String, ImageBitmap>()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val drawing = Dispatchers.Default.limitedParallelism(1)

    /** The user's own templates, newest first. */
    val mine: StateFlow<List<MontageTemplate>> = library.templates

    /** Starred templates, by id. */
    val favorites: StateFlow<Set<String>> = settingsRepository.settings
        .map { settings -> settings.favorites.filter { it.startsWith(FAVORITE_PREFIX) }.map { it.removePrefix(FAVORITE_PREFIX) }.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    fun toggleFavorite(id: String) {
        viewModelScope.launch { settingsRepository.update { it.toggleFavorite(FAVORITE_PREFIX + id) } }
    }

    private val mutableMessage = MutableStateFlow<TemplatesMessage?>(null)
    val message: StateFlow<TemplatesMessage?> = mutableMessage

    fun cached(template: MontageTemplate, arabic: Boolean): ImageBitmap? = stills[key(template, arabic)]

    suspend fun still(template: MontageTemplate, arabic: Boolean): ImageBitmap = withContext(drawing) {
        stills.getOrPut(key(template, arabic)) {
            TemplateScenes.still(template, arabic, renderer, STILL_SHORT_SIDE).asImageBitmap()
        }
    }

    fun importFrom(uri: Uri) {
        viewModelScope.launch {
            mutableMessage.value = try {
                val text = withContext(Dispatchers.IO) {
                    val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open $uri")
                    input.use { stream ->
                        val out = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = stream.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            if (out.size() > MOST_FILE_BYTES) throw IllegalArgumentException("The file is too large")
                        }
                        out.toString(Charsets.UTF_8.name())
                    }
                }
                library.import(text)
                TemplatesMessage.IMPORTED
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "Not a template file", e)
                TemplatesMessage.BAD_FILE
            } catch (e: IOException) {
                Log.w(TAG, "Could not read the file", e)
                TemplatesMessage.FILE_ERROR
            } catch (e: SecurityException) {
                Log.w(TAG, "Could not read the file", e)
                TemplatesMessage.FILE_ERROR
            }
        }
    }

    fun saveFile(id: String, uri: Uri) {
        viewModelScope.launch {
            mutableMessage.value = try {
                val text = library.fileText(id) ?: throw IOException("Template $id no longer exists")
                withContext(Dispatchers.IO) {
                    val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot open $uri")
                    output.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
                TemplatesMessage.SAVED_FILE
            } catch (e: IOException) {
                Log.w(TAG, "Could not write the file", e)
                TemplatesMessage.FILE_ERROR
            } catch (e: SecurityException) {
                Log.w(TAG, "Could not write the file", e)
                TemplatesMessage.FILE_ERROR
            }
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            library.delete(id)
            mutableMessage.value = TemplatesMessage.DELETED
        }
    }

    fun fileName(id: String): String =
        library.byId(id)?.let(com.montajpro.core.templates.UserTemplates::fileName) ?: "template.montajtemplate"

    fun clearMessage() {
        mutableMessage.value = null
    }

    private fun key(template: MontageTemplate, arabic: Boolean) = "${template.id}:$arabic"

    private companion object {
        const val STILL_SHORT_SIDE = 270
        const val FAVORITE_PREFIX = "template:"
        const val MOST_FILE_BYTES = 2_000_000
        const val TAG = "Templates"
    }
}
