package com.montajpro.feature.editor

import android.util.Log
import com.montajpro.core.domain.ProjectRepository
import com.montajpro.core.model.Project
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Writes projects in order, on a scope that outlives the editor screen so that the last edit is
 * not lost when the screen closes.
 */
@Singleton
class ProjectSaver @Inject constructor(private val projects: ProjectRepository) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    /** Completes with false when the write failed. */
    fun save(project: Project): Deferred<Boolean> = scope.async(start = CoroutineStart.UNDISPATCHED) {
        // Started at once on the caller's thread, so callers queue on the mutex in call order.
        mutex.withLock {
            runCatching { projects.save(project) }
                .onFailure { Log.e("ProjectSaver", "Could not save ${project.id}", it) }
                .isSuccess
        }
    }
}
