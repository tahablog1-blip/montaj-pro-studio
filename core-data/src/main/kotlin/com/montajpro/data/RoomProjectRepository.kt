package com.montajpro.data

import androidx.room.withTransaction
import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.domain.ProjectRepository
import com.montajpro.core.domain.ProjectSummary
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.Project
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class RoomProjectRepository(
    private val database: MontajDatabase,
    private val newId: () -> String,
    private val now: () -> Long = System::currentTimeMillis,
) : ProjectRepository {

    private val dao = database.projects()

    override fun observeProjects(): Flow<List<ProjectSummary>> = dao.observeSummaries().map { rows ->
        rows.map { ProjectSummary(it.id, it.name, it.updatedAtMs, it.durationUs, it.coverUri, it.coverIsImage) }
    }

    override suspend fun create(name: String, aspect: AspectRatio): Project {
        val time = now()
        val project = Project(id = newId(), name = name, aspect = aspect, createdAtMs = time, updatedAtMs = time)
        dao.upsert(project.toEntity())
        return project
    }

    override suspend fun load(id: String): Project? = withContext(Dispatchers.Default) {
        dao.find(id)?.let { ProjectCodec.decode(it.document) }
    }

    override suspend fun save(project: Project) = withContext(Dispatchers.Default) {
        val entity = project.copy(updatedAtMs = now()).toEntity()
        database.withTransaction {
            val previous = dao.find(project.id)
            if (previous != null) {
                val lastBackup = dao.latestBackup(project.id)
                if (lastBackup == null || entity.updatedAtMs - lastBackup.savedAtMs >= BACKUP_INTERVAL_MS) {
                    dao.insertBackup(
                        BackupEntity(projectId = project.id, savedAtMs = entity.updatedAtMs, document = previous.document),
                    )
                    dao.trimBackups(project.id, BACKUPS_KEPT)
                }
            }
            dao.upsert(entity)
        }
    }

    override suspend fun rename(id: String, name: String) {
        val project = load(id) ?: return
        save(project.copy(name = name))
    }

    override suspend fun duplicate(id: String, newName: String): String? {
        val source = load(id) ?: return null
        val time = now()
        val copy = source.copy(id = newId(), name = newName, createdAtMs = time, updatedAtMs = time)
        dao.upsert(copy.toEntity())
        return copy.id
    }

    override suspend fun delete(id: String) = dao.delete(id)

    override suspend fun exportDocument(id: String): String? = dao.find(id)?.document

    override suspend fun importDocument(document: String): String {
        val imported = withContext(Dispatchers.Default) { ProjectCodec.decode(document) }
        // A new id: importing must never overwrite an existing project.
        val copy = imported.copy(id = newId(), updatedAtMs = now())
        dao.upsert(copy.toEntity())
        return copy.id
    }

    override suspend fun restoreLatestBackup(id: String): Project? = database.withTransaction {
        val backup = dao.latestBackup(id) ?: return@withTransaction null
        val restored = ProjectCodec.decode(backup.document).copy(updatedAtMs = now())
        dao.upsert(restored.toEntity())
        // Consumed, so restoring again steps further back.
        dao.deleteBackup(backup.backupId)
        restored
    }

    private fun Project.toEntity(): ProjectEntity {
        val cover = mainTrack.clips.firstOrNull()?.media
        return ProjectEntity(
            id = id,
            name = name,
            createdAtMs = createdAtMs,
            updatedAtMs = updatedAtMs,
            durationUs = durationUs,
            coverUri = cover?.uri,
            coverIsImage = cover?.kind == MediaKind.IMAGE,
            schemaVersion = ProjectCodec.SCHEMA_VERSION,
            document = ProjectCodec.encode(this),
        )
    }

    private companion object {
        const val BACKUPS_KEPT = 10
        const val BACKUP_INTERVAL_MS = 60_000L
    }
}
