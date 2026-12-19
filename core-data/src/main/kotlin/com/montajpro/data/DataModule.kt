package com.montajpro.data

import android.content.Context
import androidx.room.Room
import com.montajpro.core.domain.AddMedia
import com.montajpro.core.domain.CreateProjectFromTemplate
import com.montajpro.core.domain.CreateProjectWithMedia
import com.montajpro.core.domain.PresetRepository
import com.montajpro.core.domain.ProjectRepository
import com.montajpro.core.domain.SettingsRepository
import com.montajpro.core.domain.StudioRepository
import com.montajpro.core.domain.SubtitleExchange
import com.montajpro.core.domain.TemplateLibrary
import com.montajpro.core.engine.TimelineEditor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.UUID
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    private val newId: () -> String = { UUID.randomUUID().toString() }

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): MontajDatabase =
        Room.databaseBuilder(context, MontajDatabase::class.java, "montaj.db").build()

    @Provides
    @Singleton
    fun projectRepository(database: MontajDatabase): ProjectRepository = RoomProjectRepository(database, newId)

    @Provides
    @Singleton
    fun settingsRepository(@ApplicationContext context: Context): SettingsRepository =
        DataStoreSettingsRepository(context)

    @Provides
    @Singleton
    fun presetRepository(@ApplicationContext context: Context): PresetRepository =
        DataStorePresetRepository(context)

    @Provides
    @Singleton
    fun studioRepository(@ApplicationContext context: Context): StudioRepository =
        DataStoreStudioRepository(context)

    @Provides
    @Singleton
    fun templateLibrary(@ApplicationContext context: Context): TemplateLibrary = FileTemplateLibrary(context)

    @Provides
    @Singleton
    fun timelineEditor(): TimelineEditor = TimelineEditor(newId)

    @Provides
    fun createProjectWithMedia(repository: ProjectRepository, editor: TimelineEditor): CreateProjectWithMedia =
        CreateProjectWithMedia(repository, editor)

    @Provides
    fun addMedia(editor: TimelineEditor): AddMedia = AddMedia(editor)

    @Provides
    fun createProjectFromTemplate(repository: ProjectRepository, editor: TimelineEditor): CreateProjectFromTemplate =
        CreateProjectFromTemplate(repository, editor)

    @Provides
    fun subtitleExchange(editor: TimelineEditor): SubtitleExchange = SubtitleExchange(editor)
}
