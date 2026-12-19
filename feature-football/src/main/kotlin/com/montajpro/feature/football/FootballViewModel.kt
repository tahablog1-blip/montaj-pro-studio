package com.montajpro.feature.football

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.montajpro.core.domain.StudioRepository
import com.montajpro.core.export.FrameSize
import com.montajpro.core.graphics.EnterMotion
import com.montajpro.core.graphics.GraphicEngine
import com.montajpro.core.graphics.GraphicSpec
import com.montajpro.core.graphics.GraphicStyle
import com.montajpro.core.graphics.HighlightStep
import com.montajpro.core.graphics.Highlights
import com.montajpro.core.graphics.MatchEvent
import com.montajpro.core.graphics.MatchIdentity
import com.montajpro.core.graphics.SavedDesign
import com.montajpro.core.graphics.StudioLibrary
import com.montajpro.media.GalleryExporter
import com.montajpro.media.PictureStore
import com.montajpro.rendering.GraphicRenderer
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "Studio"

/** What the grid of designs is showing; kept while the editor is open. */
class BrowseState {
    var tab by mutableStateOf<StudioTab>(StudioTab.Featured)
    var query by mutableStateOf("")
    var style by mutableStateOf<GraphicStyle?>(null)
    var motion by mutableStateOf<EnterMotion?>(null)
    var filtersOpen by mutableStateOf(false)
    var event by mutableStateOf(MatchEvent.GOAL)
    val grid = LazyGridState()

    /** The design open large. */
    internal var detail by mutableStateOf<Design?>(null)

    /** The two designs being compared; the second is null while it is being picked. */
    internal var first by mutableStateOf<Design?>(null)
    internal var second by mutableStateOf<Design?>(null)
}

/** Everything of the football studio that is not part of the project itself. */
@HiltViewModel
class FootballViewModel @Inject constructor(
    private val repository: StudioRepository,
    private val pictures: PictureStore,
    private val gallery: GalleryExporter,
    val renderer: GraphicRenderer,
) : ViewModel() {

    val library: StateFlow<StudioLibrary> =
        repository.library.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StudioLibrary())

    val browse = BrowseState()

    /** The summary being put together. */
    var highlights by mutableStateOf<List<HighlightStep>>(Highlights.draft())

    fun toggleFavorite(template: String) = update {
        val favorites = if (template in it.favorites) it.favorites - template else listOf(template) + it.favorites
        it.copy(favorites = favorites)
    }

    fun saveDesign(name: String, spec: GraphicSpec, durationUs: Long) = update {
        val design = SavedDesign(UUID.randomUUID().toString(), name.trim(), spec, durationUs)
        it.copy(saved = listOf(design) + it.saved)
    }

    fun deleteDesign(id: String) = update { it.copy(saved = it.saved.filterNot { design -> design.id == id }) }

    private fun update(change: (StudioLibrary) -> StudioLibrary) {
        viewModelScope.launch {
            try {
                repository.update(change)
            } catch (e: IOException) {
                Log.e(TAG, "Could not write the studio library", e)
            }
        }
    }

    /** Copies a picked picture into the app; [onDone] gets null when it cannot be read. */
    fun importPicture(uri: Uri, onDone: (String?) -> Unit) {
        viewModelScope.launch { onDone(pictures.import(uri)) }
    }

    fun colorsOf(path: String, onDone: (Pair<Long, Long>?) -> Unit) {
        viewModelScope.launch { onDone(pictures.colors(path)) }
    }

    /** Saves one settled instant of a graphic, on a transparent ground, to the gallery. */
    fun savePng(
        spec: GraphicSpec,
        match: MatchIdentity,
        size: FrameSize,
        durationUs: Long,
        onDone: (Boolean) -> Unit,
    ) {
        viewModelScope.launch {
            val ok = try {
                val bitmap = withContext(Dispatchers.Default) {
                    val picture = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
                    val scene = GraphicEngine.scene(spec, match, size.width, size.height, durationUs * 3 / 5, durationUs)
                    renderer.draw(picture, listOf(scene))
                    picture
                }
                gallery.savePng(bitmap, "montaj_graphic_${System.currentTimeMillis()}.png")
                bitmap.recycle()
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The gallery reports problems in several unrelated ways.
                Log.e(TAG, "Could not save the picture", e)
                false
            } catch (e: OutOfMemoryError) {
                Log.e(TAG, "Not enough memory for the picture", e)
                false
            }
            onDone(ok)
        }
    }
}
