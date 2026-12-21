package com.montajpro.core.domain

import com.montajpro.core.export.ExportSettings
import com.montajpro.core.graphics.StudioLibrary
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.EffectPreset
import com.montajpro.core.model.Project
import kotlinx.coroutines.flow.Flow

data class ProjectSummary(
    val id: String,
    val name: String,
    val updatedAtMs: Long,
    val durationUs: Long,
    /** Media uri of the first clip, used to draw the thumbnail. */
    val coverUri: String?,
    val coverIsImage: Boolean,
)

interface ProjectRepository {
    fun observeProjects(): Flow<List<ProjectSummary>>

    suspend fun create(name: String, aspect: AspectRatio): Project

    suspend fun load(id: String): Project?

    /** Stores the document and keeps a rolling set of earlier versions as backups. */
    suspend fun save(project: Project)

    suspend fun rename(id: String, name: String)

    suspend fun duplicate(id: String, newName: String): String?

    suspend fun delete(id: String)

    suspend fun exportDocument(id: String): String?

    /** @throws com.montajpro.core.codec.ProjectFormatException when the file is not a valid project. */
    suspend fun importDocument(document: String): String

    suspend fun restoreLatestBackup(id: String): Project?
}

enum class PreviewQuality(val shortSide: Int) { LIGHT(240), PERFORMANCE(360), BALANCED(540), HIGH(720) }

/** How the browsing screens look. Editing screens stay dark whatever is chosen here. */
enum class AppTheme { DARK, LIGHT, SYSTEM }

data class AppSettings(
    val previewQuality: PreviewQuality = PreviewQuality.BALANCED,
    val export: ExportSettings = ExportSettings(),
    val rippleEdit: Boolean = false,
    val snapping: Boolean = true,
    val theme: AppTheme = AppTheme.DARK,
    /** Lines over the preview that show where TikTok and Shorts buttons cover the picture. */
    val safeZones: Boolean = false,
    /** Effects, filters, transitions and templates the user starred, as "kind:name" keys. */
    val favorites: Set<String> = emptySet(),
    /** Projects starred on the home screen, by id. */
    val starredProjects: Set<String> = emptySet(),
    /** Folder name of each project that was put in one, by project id. */
    val projectFolders: Map<String, String> = emptyMap(),
    /** Tools whose first-use tip was already shown. */
    val seenTips: Set<String> = emptySet(),
    /** The channel's logo, font and colours, put on a film with one press. */
    val brand: com.montajpro.core.engine.BrandKit = com.montajpro.core.engine.BrandKit(),
) {
    fun isFavorite(key: String) = key in favorites

    fun toggleFavorite(key: String) = copy(favorites = if (key in favorites) favorites - key else favorites + key)

    fun toggleStar(projectId: String) =
        copy(starredProjects = if (projectId in starredProjects) starredProjects - projectId else starredProjects + projectId)

    /** Puts a project in [folder], or takes it out of any folder when [folder] is blank. */
    fun moveToFolder(projectId: String, folder: String): AppSettings {
        val name = folder.trim().take(MAX_FOLDER_NAME)
        return copy(projectFolders = if (name.isEmpty()) projectFolders - projectId else projectFolders + (projectId to name))
    }

    /** Folder names in use, sorted. */
    val folders: List<String> get() = projectFolders.values.toSortedSet().toList()

    companion object {
        const val MAX_FOLDER_NAME = 40

        /** The favorites key of a sound file, so starred music shows first in the picker. */
        fun musicKey(uri: String) = "music:$uri"
    }
}

/** Stacks of effects the user saved by name, newest last. */
interface PresetRepository {
    val presets: Flow<List<EffectPreset>>

    suspend fun update(transform: (List<EffectPreset>) -> List<EffectPreset>)
}

/** Favourite and saved match graphics, kept between projects. */
interface StudioRepository {
    val library: Flow<StudioLibrary>

    suspend fun update(transform: (StudioLibrary) -> StudioLibrary)
}

interface SettingsRepository {
    val settings: Flow<AppSettings>

    suspend fun update(transform: (AppSettings) -> AppSettings)
}

/** Templates the user made from their own projects or opened from a template file. */
interface TemplateLibrary {
    /** Newest first. */
    val templates: kotlinx.coroutines.flow.StateFlow<List<com.montajpro.core.templates.MontageTemplate>>

    fun byId(id: String): com.montajpro.core.templates.MontageTemplate?

    /** Makes a template of [project] and keeps it. Null when the project has no shots. */
    suspend fun saveFrom(project: Project, name: String): com.montajpro.core.templates.MontageTemplate?

    /** @throws IllegalArgumentException when the text is not a template file. */
    suspend fun import(text: String): com.montajpro.core.templates.MontageTemplate

    suspend fun delete(id: String)

    /** The file's text, to be saved wherever the user chooses. */
    fun fileText(id: String): String?
}
