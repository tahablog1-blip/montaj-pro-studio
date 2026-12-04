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

enum class PreviewQuality(val shortSide: Int) { PERFORMANCE(360), BALANCED(540), HIGH(720) }

data class AppSettings(
    val previewQuality: PreviewQuality = PreviewQuality.BALANCED,
    val export: ExportSettings = ExportSettings(),
    val rippleEdit: Boolean = false,
    val snapping: Boolean = true,
)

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
