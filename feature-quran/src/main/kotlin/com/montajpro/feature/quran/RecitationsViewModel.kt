package com.montajpro.feature.quran

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.montajpro.core.quran.RECITERS
import com.montajpro.core.quran.Reciter
import com.montajpro.core.quran.SURAHS
import com.montajpro.core.quran.TOTAL_AYAT
import com.montajpro.core.quran.ayahNumber
import com.montajpro.core.quran.reciterById
import com.montajpro.media.quran.RecitationStore
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What of one reciter is on the device and what is on its way. */
data class RecitationsState(
    val reciter: Reciter,
    val have: Set<Int>,
    val bytes: Long,
    val free: Long,
    val jobs: List<RecitationJob>,
) {
    fun job(from: Int, to: Int): RecitationJob? = jobs.firstOrNull { it.from == from && it.to == to }
}

/** The places among all ayat that a surah covers, and whether the basmala goes with it. */
data class SurahFiles(val surah: Int, val from: Int, val to: Int) {
    /** The basmala is a file of its own, al-Fatiha's first, wanted by every surah but two. */
    val basmala: Boolean get() = surah != 1 && surah != 9

    fun onDevice(have: Set<Int>): Int = (from..to).count { it in have }

    fun complete(have: Set<Int>): Boolean = onDevice(have) == to - from + 1 && (!basmala || 1 in have)

    companion object {
        val all: List<SurahFiles> = SURAHS.map {
            val first = ayahNumber(it.number, 1)
            SurahFiles(it.number, first, first + it.ayat - 1)
        }
    }
}

@HiltViewModel
class RecitationsViewModel @Inject constructor(
    private val saved: SavedStateHandle,
    private val store: RecitationStore,
    private val downloads: RecitationDownloads,
) : ViewModel() {

    private val chosen = MutableStateFlow(
        saved.get<String>(RECITER)?.let(::reciterById) ?: RECITERS.first(),
    )

    /** Bumped when files were removed, which no download reports. */
    private val removed = MutableStateFlow(0)

    val state: StateFlow<RecitationsState?> =
        combine(chosen, downloads.jobs, removed) { reciter, jobs, _ -> reciter to jobs.filter { it.reciterId == reciter.id } }
            // Listing thousands of files is not done for every tick of progress that arrives meanwhile.
            .conflate()
            .map { (reciter, jobs) ->
                RecitationsState(reciter, store.downloaded(reciter), store.size(reciter), store.freeBytes(), jobs)
            }
            .flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MS), null)

    /** Opens on the reciter chosen on the maker's screen, the first time. */
    fun start(reciterId: String) {
        if (saved.get<String>(RECITER) == null) choose(reciterById(reciterId))
    }

    fun choose(reciter: Reciter) {
        saved[RECITER] = reciter.id
        chosen.value = reciter
    }

    fun download(files: SurahFiles) {
        downloads.start(chosen.value, files.from, files.to, files.basmala)
    }

    fun downloadAll() {
        downloads.start(chosen.value, 1, TOTAL_AYAT, false)
    }

    fun stop(from: Int, to: Int) {
        downloads.cancel(chosen.value.id, from, to)
    }

    /** The basmala stays: the other surahs share it. */
    fun delete(files: SurahFiles) {
        val reciter = chosen.value
        downloads.cancel(reciter.id, files.from, files.to)
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.delete(reciter, files.from..files.to) }
            removed.update { it + 1 }
        }
    }

    fun deleteAll() {
        val reciter = chosen.value
        downloads.cancelAll(reciter.id)
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.deleteAll(reciter) }
            removed.update { it + 1 }
        }
    }

    private companion object {
        const val RECITER = "reciter"
        const val STOP_AFTER_MS = 5_000L
    }
}
