package com.montajpro.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.montajpro.core.domain.AppSettings
import com.montajpro.core.domain.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class StorageInfo(val cacheBytes: Long, val freeBytes: Long)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    val settings: StateFlow<AppSettings?> =
        repository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val mutableStorage = MutableStateFlow<StorageInfo?>(null)
    val storage: StateFlow<StorageInfo?> = mutableStorage.asStateFlow()

    init {
        viewModelScope.launch { measure() }
    }

    fun update(change: (AppSettings) -> AppSettings) {
        viewModelScope.launch { repository.update(change) }
    }

    fun clearCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { clearable().forEach { it.deleteRecursively() } }
            measure()
        }
    }

    private suspend fun measure() {
        mutableStorage.value = withContext(Dispatchers.IO) {
            StorageInfo(
                cacheBytes = clearable().sumOf { entry -> entry.walkBottomUp().filter { it.isFile }.sumOf { it.length() } },
                freeBytes = context.filesDir.usableSpace,
            )
        }
    }

    /** Everything in the cache except the working file of an export that may be running. */
    private fun clearable(): List<File> =
        context.cacheDir.listFiles()?.filter { it.name != EXPORT_FOLDER }.orEmpty()

    private companion object {
        const val EXPORT_FOLDER = "exports"
    }
}
