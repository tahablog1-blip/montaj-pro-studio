package com.montajpro.feature.editor

import android.content.Context
import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.model.Project
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/** A copy of a project the user kept under a name, to go back to or compare with. */
data class ProjectVersion(val file: String, val name: String, val savedAtMs: Long, val durationUs: Long)

/** Named copies of each project, kept in the app's own storage beside the project. */
class ProjectVersions(context: Context) {
    private val root = File(context.filesDir, "versions")

    private fun dir(projectId: String) = File(root, projectId.filter { it.isLetterOrDigit() || it == '-' }.ifEmpty { "x" })

    suspend fun list(projectId: String): List<ProjectVersion> = withContext(Dispatchers.IO) {
        dir(projectId).listFiles { f -> f.extension == "json" }.orEmpty().mapNotNull { f ->
            runCatching {
                val o = JSONObject(f.readText())
                ProjectVersion(f.name, o.optString("name"), o.optLong("at"), o.optLong("length"))
            }.getOrNull()
        }.sortedByDescending { it.savedAtMs }
    }

    suspend fun save(project: Project, name: String, nowMs: Long): List<ProjectVersion> = withContext(Dispatchers.IO) {
        val folder = dir(project.id).apply { mkdirs() }
        val o = JSONObject()
            .put("name", name)
            .put("at", nowMs)
            .put("length", project.durationUs)
            .put("project", ProjectCodec.encode(project))
        val file = File(folder, "$nowMs.json")
        val temp = File(folder, "$nowMs.part")
        temp.writeText(o.toString())
        temp.renameTo(file)
        // The oldest go first once there are too many.
        val all = folder.listFiles { f -> f.extension == "json" }.orEmpty().sortedByDescending { it.name }
        all.drop(MOST).forEach { it.delete() }
        list(project.id)
    }

    suspend fun load(projectId: String, version: ProjectVersion): Project? = withContext(Dispatchers.IO) {
        runCatching {
            val o = JSONObject(File(dir(projectId), version.file).readText())
            ProjectCodec.decode(o.getString("project"))
        }.getOrNull()
    }

    suspend fun delete(projectId: String, version: ProjectVersion): List<ProjectVersion> = withContext(Dispatchers.IO) {
        File(dir(projectId), version.file).delete()
        list(projectId)
    }

    companion object {
        const val MOST = 20
    }
}
