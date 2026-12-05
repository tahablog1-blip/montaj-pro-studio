package com.montajpro.feature.importer

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.montajpro.core.library.StockCredit
import com.montajpro.core.library.StockItem
import com.montajpro.core.library.StockProvider
import com.montajpro.core.library.StockType
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.media.stock.CreditStore
import com.montajpro.media.stock.RemoteImages
import com.montajpro.media.stock.StockCatalog
import com.montajpro.media.stock.StockDownloader
import com.montajpro.media.stock.StockException
import com.montajpro.media.stock.StockFailure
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

data class StockUiState(
    /** False until the user has agreed that the library talks to the internet. */
    val allowed: Boolean = false,
    val types: List<StockType> = StockType.entries,
    val type: StockType = StockType.VIDEO,
    val provider: StockProvider = StockProvider.NASA,
    val query: String = "",
    /** The words the shown results answer; empty before the first search. */
    val searched: String = "",
    val commercialOnly: Boolean = true,
    val items: List<StockItem> = emptyList(),
    val page: Int = 0,
    val hasMore: Boolean = false,
    val loading: Boolean = false,
    val failure: StockFailure? = null,
    /** Downloads under way: work key to progress, null while the size is unknown. */
    val downloading: Map<String, Float?> = emptyMap(),
    val downloadFailure: StockFailure? = null,
    val credits: List<StockCredit> = emptyList(),
)

/** The free library tab: searching, previewing and downloading. Nothing is ever uploaded. */
@HiltViewModel
class StockViewModel @Inject constructor(
    private val catalog: StockCatalog,
    private val downloader: StockDownloader,
    private val creditStore: CreditStore,
    val images: RemoteImages,
    @ApplicationContext context: Context,
) : ViewModel() {

    private val preferences = context.getSharedPreferences("library", Context.MODE_PRIVATE)

    private val mutableState = MutableStateFlow(StockUiState(allowed = preferences.getBoolean(ALLOWED, false)))
    val state: StateFlow<StockUiState> = mutableState.asStateFlow()

    private var searchJob: Job? = null
    private val downloads = mutableMapOf<String, Job>()

    /** Shows only the shelves that hold something the caller can use. */
    fun configure(kinds: Set<MediaKind>) {
        val types = StockType.entries.filter { it.kind in kinds }
        val current = state.value
        if (current.types != types) {
            val type = if (current.type in types) current.type else types.first()
            mutableState.update { it.copy(types = types) }
            if (type != current.type || current.provider !in providers(type)) show(type, providers(type).first())
        }
        viewModelScope.launch { refreshCredits() }
    }

    fun allow() {
        preferences.edit().putBoolean(ALLOWED, true).apply()
        mutableState.update { it.copy(allowed = true) }
    }

    fun selectType(type: StockType) {
        val current = state.value
        if (type == current.type) return
        val provider = current.provider.takeIf { type in it.types } ?: providers(type).first()
        show(type, provider)
    }

    fun selectProvider(provider: StockProvider) {
        if (provider != state.value.provider) show(state.value.type, provider)
    }

    /** Changing the shelf or the service repeats the last search there. */
    private fun show(type: StockType, provider: StockProvider) {
        searchJob?.cancel()
        val words = state.value.searched
        mutableState.update {
            it.copy(
                type = type, provider = provider, items = emptyList(), page = 0,
                hasMore = false, loading = false, failure = null,
            )
        }
        if (words.isNotEmpty() && state.value.allowed) search(words)
    }

    fun setQuery(query: String) = mutableState.update { it.copy(query = query) }

    fun setCommercialOnly(only: Boolean) {
        mutableState.update { it.copy(commercialOnly = only) }
        if (state.value.searched.isNotEmpty()) search(state.value.searched)
    }

    fun search(words: String = state.value.query) {
        val clean = words.trim()
        if (clean.isEmpty() || !state.value.allowed) return
        mutableState.update { it.copy(query = clean, searched = clean, items = emptyList(), page = 0, hasMore = false) }
        fetch(1)
    }

    fun more() {
        if (!state.value.loading && state.value.hasMore) fetch(state.value.page + 1)
    }

    fun retry() = fetch(state.value.page + 1)

    private fun fetch(page: Int) {
        searchJob?.cancel()
        val asked = state.value
        searchJob = viewModelScope.launch {
            mutableState.update { it.copy(loading = true, failure = null) }
            try {
                val result = catalog.search(asked.provider, asked.type, asked.searched, page, asked.commercialOnly)
                mutableState.update {
                    val known = it.items.mapTo(mutableSetOf()) { item -> item.key }
                    it.copy(
                        items = it.items + result.items.filter { item -> known.add(item.key) },
                        page = page,
                        hasMore = result.hasMore,
                        loading = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Search failed", e)
                mutableState.update { it.copy(loading = false, failure = failureOf(e)) }
            }
        }
    }

    suspend fun previewUrl(item: StockItem): String? = try {
        catalog.previewUrl(item)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "No preview for ${item.key}", e)
        null
    }

    /** Shown before downloading, because videos can be large; null when it cannot be known. */
    suspend fun fileSize(item: StockItem): Long? = try {
        catalog.fileSize(item)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "No size for ${item.key}", e)
        null
    }

    fun cancel(item: StockItem) {
        downloads[item.key]?.cancel()
    }

    /**
     * Downloads a work, or finds the copy downloaded before, and hands it to [onReady] to be
     * selected like any other file.
     */
    fun download(item: StockItem, onReady: (MediaRef) -> Unit) {
        if (item.key in downloads) return
        mutableState.update { it.copy(downloading = it.downloading + (item.key to null), downloadFailure = null) }
        downloads[item.key] = viewModelScope.launch {
            try {
                var shown = -1
                val media = downloader.existing(item) ?: downloader.download(item) { progress ->
                    // One update for each per cent is enough.
                    val percent = progress?.let { (it * 100).toInt() } ?: -1
                    if (percent != shown) {
                        shown = percent
                        mutableState.update { it.copy(downloading = it.downloading + (item.key to progress)) }
                    }
                }
                refreshCredits()
                onReady(media)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Download of ${item.key} failed", e)
                mutableState.update { it.copy(downloadFailure = failureOf(e, StockFailure.STORAGE)) }
            } finally {
                downloads.remove(item.key)
                mutableState.update { it.copy(downloading = it.downloading - item.key) }
            }
        }
    }

    /** The picker is closing: nothing is left half done behind it. */
    fun cancelDownloads() {
        downloads.values.toList().forEach { it.cancel() }
    }

    fun dismissDownloadFailure() = mutableState.update { it.copy(downloadFailure = null) }

    private suspend fun refreshCredits() {
        val all = creditStore.all()
        mutableState.update { it.copy(credits = all) }
    }

    private fun failureOf(error: Exception, other: StockFailure = StockFailure.SERVICE) =
        (error as? StockException)?.failure ?: other

    companion object {
        private const val TAG = "StockViewModel"
        private const val ALLOWED = "online_allowed"

        fun providers(type: StockType) = StockProvider.entries.filter { type in it.types }
    }
}
