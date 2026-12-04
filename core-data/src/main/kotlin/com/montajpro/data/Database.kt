package com.montajpro.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** The summary columns are copies of values in [document], so the home screen never parses JSON. */
@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val durationUs: Long,
    val coverUri: String?,
    val coverIsImage: Boolean,
    val schemaVersion: Int,
    val document: String,
)

@Entity(
    tableName = "project_backups",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("projectId")],
)
data class BackupEntity(
    @PrimaryKey(autoGenerate = true) val backupId: Long = 0,
    val projectId: String,
    val savedAtMs: Long,
    val document: String,
)

data class SummaryRow(
    val id: String,
    val name: String,
    val updatedAtMs: Long,
    val durationUs: Long,
    val coverUri: String?,
    val coverIsImage: Boolean,
)

@Dao
interface ProjectDao {
    @Query("SELECT id, name, updatedAtMs, durationUs, coverUri, coverIsImage FROM projects ORDER BY updatedAtMs DESC")
    fun observeSummaries(): Flow<List<SummaryRow>>

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun find(id: String): ProjectEntity?

    // Upsert updates in place; a REPLACE insert would cascade-delete the backups.
    @Upsert
    suspend fun upsert(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun delete(id: String)

    @Insert
    suspend fun insertBackup(backup: BackupEntity)

    @Query("SELECT * FROM project_backups WHERE projectId = :projectId ORDER BY backupId DESC LIMIT 1")
    suspend fun latestBackup(projectId: String): BackupEntity?

    @Query("DELETE FROM project_backups WHERE backupId = :backupId")
    suspend fun deleteBackup(backupId: Long)

    @Query(
        "DELETE FROM project_backups WHERE projectId = :projectId AND backupId NOT IN " +
            "(SELECT backupId FROM project_backups WHERE projectId = :projectId ORDER BY backupId DESC LIMIT :keep)",
    )
    suspend fun trimBackups(projectId: String, keep: Int)
}

@Database(entities = [ProjectEntity::class, BackupEntity::class], version = 1, exportSchema = true)
abstract class MontajDatabase : RoomDatabase() {
    abstract fun projects(): ProjectDao
}
