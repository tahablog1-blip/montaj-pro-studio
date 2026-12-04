package com.montajpro.feature.home

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.montajpro.core.codec.ProjectFormatException
import com.montajpro.core.domain.ProjectRepository
import com.montajpro.core.domain.ProjectSummary
import com.montajpro.media.ThumbnailLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A project document is a few kilobytes; anything this large is some other file. */
private const val MAX_DOCUMENT_BYTES = 5 * 1024 * 1024

enum class HomeMessage { IMPORTED, EXPORTED, BAD_FILE, FILE_ERROR, DAMAGED }

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val projects: ProjectRepository,
    val thumbnails: ThumbnailLoader,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    /** Null while the database is being read for the first time. */
    val items: StateFlow<List<ProjectSummary>?> =
        projects.observeProjects().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val mutableMessage = MutableStateFlow<HomeMessage?>(null)
    val message: StateFlow<HomeMessage?> = mutableMessage.asStateFlow()

    fun rename(id: String, name: String) {
        readingStored { projects.rename(id, name) }
    }

    fun duplicate(id: String, newName: String) {
        readingStored { projects.duplicate(id, newName) }
    }

    fun delete(id: String) {
        viewModelScope.launch { projects.delete(id) }
    }

    fun exportTo(id: String, uri: Uri) {
        viewModelScope.launch {
            mutableMessage.value = try {
                val document = projects.exportDocument(id) ?: throw IOException("Project $id no longer exists")
                withContext(Dispatchers.IO) {
                    val output = context.contentResolver.openOutputStream(uri, "wt")
                        ?: throw IOException("Cannot open $uri")
                    output.use { it.write(document.toByteArray(Charsets.UTF_8)) }
                }
                HomeMessage.EXPORTED
            } catch (e: IOException) {
                fileError(e)
            } catch (e: SecurityException) {
                fileError(e)
            }
        }
    }

    fun importFrom(uri: Uri) {
        viewModelScope.launch {
            mutableMessage.value = try {
                val document = withContext(Dispatchers.IO) {
                    val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open $uri")
                    input.use { readLimited(it) }
                }
                projects.importDocument(document)
                HomeMessage.IMPORTED
            } catch (e: ProjectFormatException) {
                Log.w(TAG, "Not a project file", e)
                HomeMessage.BAD_FILE
            } catch (e: IOException) {
                fileError(e)
            } catch (e: SecurityException) {
                fileError(e)
            }
        }
    }

    /** Runs a change that has to read the stored project first, which may be damaged. */
    private fun readingStored(change: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                change()
            } catch (e: ProjectFormatException) {
                Log.e(TAG, "Stored project is damaged", e)
                mutableMessage.value = HomeMessage.DAMAGED
            }
        }
    }

    fun dismissMessage() {
        mutableMessage.value = null
    }

    private fun fileError(cause: Exception): HomeMessage {
        Log.e(TAG, "Project file operation failed", cause)
        return HomeMessage.FILE_ERROR
    }

    private fun readLimited(input: InputStream): String {
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (bytes.size() + count > MAX_DOCUMENT_BYTES) throw ProjectFormatException("File is too large")
            bytes.write(buffer, 0, count)
        }
        return bytes.toString(Charsets.UTF_8.name())
    }

    private companion object {
        const val TAG = "MontajHome"
    }
}
