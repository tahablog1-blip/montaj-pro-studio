package com.montajpro.feature.home

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.montajpro.core.codec.ProjectFormatException
import com.montajpro.core.domain.AppSettings
import com.montajpro.core.domain.ProjectFilter
import com.montajpro.core.domain.ProjectRepository
import com.montajpro.core.domain.ProjectShelf
import com.montajpro.core.domain.ProjectSummary
import com.montajpro.core.domain.SettingsRepository
import com.montajpro.media.ThumbnailLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A project document is a few kilobytes; anything this large is some other file. */
private const val MAX_DOCUMENT_BYTES = 5 * 1024 * 1024

/** Most projects a backup file may hold, so a wrong file cannot fill the phone. */
private const val MAX_BACKUP_PROJECTS = 2_000

enum class HomeMessage { IMPORTED, EXPORTED, BAD_FILE, FILE_ERROR, DAMAGED, BACKED_UP, RESTORED }

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val projects: ProjectRepository,
    private val settingsRepository: SettingsRepository,
    val thumbnails: ThumbnailLoader,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    /** Null while the database is being read for the first time. */
    val items: StateFlow<List<ProjectSummary>?> =
        projects.observeProjects().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The project that was open when the app last closed suddenly, with its name. */
    private val mutableInterrupted = MutableStateFlow(com.montajpro.media.SessionGuard.interrupted(context))
    val interrupted: StateFlow<Pair<String, String>?> = mutableInterrupted.asStateFlow()

    fun dismissInterrupted() {
        com.montajpro.media.SessionGuard.closed(context)
        mutableInterrupted.value = null
    }

    private val mutableMessage = MutableStateFlow<HomeMessage?>(null)
    val message: StateFlow<HomeMessage?> = mutableMessage.asStateFlow()

    /** How many projects the last backup or restore handled. */
    var messageCount = 0
        private set

    val settings: StateFlow<AppSettings> =
        settingsRepository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val mutableShelf = MutableStateFlow<ProjectShelf>(ProjectShelf.All)
    val shelf: StateFlow<ProjectShelf> = mutableShelf.asStateFlow()

    private val mutableQuery = MutableStateFlow("")
    val query: StateFlow<String> = mutableQuery.asStateFlow()

    /** The projects to list: null while loading. */
    val shown: StateFlow<List<ProjectSummary>?> = combine(items, settings, mutableShelf, mutableQuery) { list, settings, shelf, query ->
        list?.let { ProjectFilter.apply(it, settings, shelf, query) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun selectShelf(shelf: ProjectShelf) {
        mutableShelf.value = shelf
    }

    fun search(query: String) {
        mutableQuery.value = query
    }

    fun toggleStar(id: String) {
        viewModelScope.launch { settingsRepository.update { it.toggleStar(id) } }
    }

    fun moveToFolder(id: String, folder: String) {
        viewModelScope.launch {
            settingsRepository.update { it.moveToFolder(id, folder) }
            // A folder left empty disappears, so stop showing it.
            val shelf = mutableShelf.value
            if (shelf is ProjectShelf.Folder && shelf.name !in settingsRepository.settings.first().folders) {
                mutableShelf.value = ProjectShelf.All
            }
        }
    }

    /** Writes every project into one file, which the user can keep anywhere, Google Drive included. */
    fun backupTo(uri: Uri) {
        viewModelScope.launch {
            mutableMessage.value = try {
                val list = projects.observeProjects().first()
                var written = 0
                withContext(Dispatchers.IO) {
                    val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot open $uri")
                    ZipOutputStream(output).use { zip ->
                        list.forEach { project ->
                            val document = projects.exportDocument(project.id) ?: return@forEach
                            zip.putNextEntry(ZipEntry("${project.id}.montaj"))
                            zip.write(document.toByteArray(Charsets.UTF_8))
                            zip.closeEntry()
                            written++
                        }
                    }
                }
                messageCount = written
                HomeMessage.BACKED_UP
            } catch (e: IOException) {
                fileError(e)
            } catch (e: SecurityException) {
                fileError(e)
            }
        }
    }

    /** Adds every project of a backup file as a new project; nothing already here is replaced. */
    fun restoreFrom(uri: Uri) {
        viewModelScope.launch {
            mutableMessage.value = try {
                val documents = withContext(Dispatchers.IO) {
                    val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open $uri")
                    ZipInputStream(input).use { zip ->
                        val found = mutableListOf<String>()
                        while (true) {
                            val entry = zip.nextEntry ?: break
                            if (!entry.isDirectory && entry.name.endsWith(".montaj")) found += readLimited(zip)
                            if (found.size > MAX_BACKUP_PROJECTS) throw ProjectFormatException("Too many projects")
                        }
                        found
                    }
                }
                var restored = 0
                documents.forEach { document ->
                    try {
                        projects.importDocument(document)
                        restored++
                    } catch (e: ProjectFormatException) {
                        Log.w(TAG, "Skipped a damaged project in the backup", e)
                    }
                }
                messageCount = restored
                if (restored == 0) HomeMessage.BAD_FILE else HomeMessage.RESTORED
            } catch (e: ProjectFormatException) {
                Log.w(TAG, "Not a backup file", e)
                HomeMessage.BAD_FILE
            } catch (e: IOException) {
                fileError(e)
            } catch (e: SecurityException) {
                fileError(e)
            }
        }
    }

    fun rename(id: String, name: String) {
        readingStored { projects.rename(id, name) }
    }

    fun duplicate(id: String, newName: String) {
        readingStored { projects.duplicate(id, newName) }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            projects.delete(id)
            settingsRepository.update { it.moveToFolder(id, "").copy(starredProjects = it.starredProjects - id) }
        }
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
