package com.montajpro.feature.importer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.media.LibraryItem
import com.montajpro.media.LibrarySort
import com.montajpro.media.MediaLibrary
import com.montajpro.media.MediaProbe
import com.montajpro.media.ProbeError
import com.montajpro.media.ProbeResult
import com.montajpro.media.ThumbnailLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the caller needs from the picker. */
data class PickerRequest(val kinds: Set<MediaKind>, val multiple: Boolean = true)

enum class PickerTab(val kind: MediaKind?) {
    VIDEO(MediaKind.VIDEO),
    IMAGE(MediaKind.IMAGE),
    AUDIO(MediaKind.AUDIO),
    FILES(null),

    /** The free online library; the only tab that uses the network. */
    LIBRARY(null),
}

sealed interface PickerMessage {
    data class Unsupported(val name: String, val error: ProbeError) : PickerMessage
    data class KindNotAllowed(val name: String) : PickerMessage
    data object LoadFailed : PickerMessage
}

data class Album(val id: String, val name: String, val count: Int)

data class PickerUiState(
    val request: PickerRequest = PickerRequest(setOf(MediaKind.VIDEO, MediaKind.IMAGE, MediaKind.AUDIO)),
    val tab: PickerTab = PickerTab.VIDEO,
    val loading: Boolean = false,
    val items: List<LibraryItem> = emptyList(),
    val totalCount: Int = 0,
    val albums: List<Album> = emptyList(),
    val albumId: String? = null,
    val query: String = "",
    val sort: LibrarySort = LibrarySort.NEWEST,
    /** In the order the user picked them. */
    val selection: List<MediaRef> = emptyList(),
    /** Files chosen through the system file browser. */
    val documents: List<MediaRef> = emptyList(),
    val checking: Set<String> = emptySet(),
    val message: PickerMessage? = null,
    /** Sound files the user starred, by uri. */
    val starred: Set<String> = emptySet(),
) {
    val tabs: List<PickerTab>
        get() = PickerTab.entries.filter { it.kind == null || it.kind in request.kinds }
}

@HiltViewModel
class MediaPickerViewModel @Inject constructor(
    private val library: MediaLibrary,
    private val probe: MediaProbe,
    val thumbnails: ThumbnailLoader,
    private val settings: com.montajpro.core.domain.SettingsRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    /** Stars or unstars a sound file. */
    fun toggleStar(uri: String) {
        viewModelScope.launch {
            settings.update { it.toggleFavorite(com.montajpro.core.domain.AppSettings.musicKey(uri)) }
        }
    }

    private val mutableState = MutableStateFlow(PickerUiState())
    val state: StateFlow<PickerUiState> = mutableState.asStateFlow()

    private var all: List<LibraryItem> = emptyList()
    private var loadJob: Job? = null

    /** Checks run one after another so that the numbers follow the order of the taps. */
    private val probing = Mutex()

    init {
        viewModelScope.launch {
            settings.settings.collect { latest ->
                val starred = latest.favorites.filter { it.startsWith(MUSIC_PREFIX) }.map { it.removePrefix(MUSIC_PREFIX) }.toSet()
                if (starred != state.value.starred) {
                    mutableState.update { it.copy(starred = starred) }
                    applyFilters()
                }
            }
        }
    }

    fun start(request: PickerRequest) {
        all = emptyList()
        val initial = PickerUiState(request = request)
        mutableState.value = initial.copy(tab = initial.tabs.first(), starred = state.value.starred)
    }

    fun selectTab(tab: PickerTab) {
        // A tab reports a click even when it is already selected; nothing would reload the list.
        if (tab == state.value.tab) return
        all = emptyList()
        mutableState.update {
            it.copy(tab = tab, items = emptyList(), albums = emptyList(), albumId = null, totalCount = 0)
        }
    }

    /** Call once the permission for the current tab is granted. */
    fun load() {
        val kind = state.value.tab.kind ?: return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            mutableState.update { it.copy(loading = true) }
            try {
                all = library.items(kind)
                val albums = all.filter { it.albumId != null }
                    .groupBy { it.albumId!! }
                    .map { (id, group) -> Album(id, group.first().albumName ?: id, group.size) }
                    .sortedBy { it.name.lowercase() }
                mutableState.update { it.copy(loading = false, albums = albums, totalCount = all.size) }
                applyFilters()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MediaPicker", "Could not list media", e)
                mutableState.update { it.copy(loading = false, message = PickerMessage.LoadFailed) }
            }
        }
    }

    fun setQuery(query: String) {
        mutableState.update { it.copy(query = query) }
        applyFilters()
    }

    fun setAlbum(albumId: String?) {
        mutableState.update { it.copy(albumId = albumId) }
        applyFilters()
    }

    fun setSort(sort: LibrarySort) {
        mutableState.update { it.copy(sort = sort) }
        applyFilters()
    }

    private fun applyFilters() {
        mutableState.update { current ->
            val filtered = all.filter {
                (current.albumId == null || it.albumId == current.albumId) &&
                    (current.query.isBlank() || it.name.contains(current.query.trim(), ignoreCase = true))
            }
            val sorted = when (current.sort) {
                LibrarySort.NEWEST -> filtered.sortedByDescending { it.dateAddedSec }
                LibrarySort.OLDEST -> filtered.sortedBy { it.dateAddedSec }
                LibrarySort.NAME -> filtered.sortedBy { it.name.lowercase() }
                LibrarySort.LONGEST -> filtered.sortedByDescending { it.durationUs }
                LibrarySort.LARGEST -> filtered.sortedByDescending { it.sizeBytes }
            }
            val ordered = if (current.tab == PickerTab.AUDIO && current.starred.isNotEmpty()) {
                val (starred, rest) = sorted.partition { it.uri in current.starred }
                starred + rest
            } else {
                sorted
            }
            current.copy(items = ordered)
        }
    }

    /** Selects or deselects. A file is only selected after the device proves it can decode it. */
    fun toggle(uri: String) {
        val current = state.value
        if (current.selection.any { it.uri == uri }) {
            mutableState.update { it.copy(selection = it.selection.filterNot { ref -> ref.uri == uri }) }
            return
        }
        if (uri in current.checking) return
        mutableState.update { it.copy(checking = it.checking + uri) }
        viewModelScope.launch {
            probing.withLock {
                val known = state.value.documents.firstOrNull { it.uri == uri }
                val result = known?.let { ProbeResult.Ok(it) } ?: probe.probe(Uri.parse(uri))
                mutableState.update { it.copy(checking = it.checking - uri) }
                accept(result)
            }
        }
    }

    /** Selects a file that was already checked on this device, such as a finished download. */
    fun addChecked(media: MediaRef) {
        if (state.value.selection.none { it.uri == media.uri }) accept(ProbeResult.Ok(media))
    }

    fun addDocuments(uris: List<Uri>) {
        viewModelScope.launch {
            for (uri in uris) {
                try {
                    // Without this the file could not be reopened after the app restarts.
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (e: SecurityException) {
                    Log.w("MediaPicker", "No lasting permission for $uri", e)
                }
                val result = probe.probe(uri)
                if (result is ProbeResult.Ok && result.media.kind in state.value.request.kinds) {
                    mutableState.update {
                        it.copy(documents = it.documents.filterNot { d -> d.uri == result.media.uri } + result.media)
                    }
                }
                if (state.value.selection.none { it.uri == uri.toString() }) accept(result)
                if (!state.value.request.multiple) break
            }
        }
    }

    private fun accept(result: ProbeResult) {
        mutableState.update { current ->
            when (result) {
                is ProbeResult.Unsupported ->
                    current.copy(message = PickerMessage.Unsupported(result.name, result.error))

                is ProbeResult.Ok -> when {
                    result.media.kind !in current.request.kinds ->
                        current.copy(message = PickerMessage.KindNotAllowed(result.media.name))

                    current.request.multiple -> current.copy(selection = current.selection + result.media)
                    else -> current.copy(selection = listOf(result.media))
                }
            }
        }
    }

    fun dismissMessage() = mutableState.update { it.copy(message = null) }
}

private const val MUSIC_PREFIX = "music:"
