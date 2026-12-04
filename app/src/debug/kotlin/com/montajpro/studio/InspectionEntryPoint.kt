package com.montajpro.studio

import com.montajpro.core.domain.ProjectRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Lets the instrumented tests read what was really saved. Present in debug builds only. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface InspectionEntryPoint {
    fun projects(): ProjectRepository
}
