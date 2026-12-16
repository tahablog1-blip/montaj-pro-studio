package com.montajpro.data

import android.content.Context
import com.montajpro.core.domain.TemplateLibrary
import com.montajpro.core.model.Project
import com.montajpro.core.templates.MontageTemplate
import com.montajpro.core.templates.UserTemplates
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Keeps each of the user's templates as one small file in the app's own storage. */
class FileTemplateLibrary(context: Context) : TemplateLibrary {
    private val folder = File(context.filesDir, "user_templates")
    private val lock = Mutex()
    private val state = MutableStateFlow(readAll())

    override val templates: StateFlow<List<MontageTemplate>> = state

    override fun byId(id: String): MontageTemplate? = state.value.firstOrNull { it.id == id }

    override suspend fun saveFrom(project: Project, name: String): MontageTemplate? {
        val template = UserTemplates.fromProject(project, newId(), name) ?: return null
        keep(template)
        return template
    }

    override suspend fun import(text: String): MontageTemplate {
        require(text.length <= MOST_FILE_CHARS) { "The file is too large" }
        val template = UserTemplates.decode(text, newId())
        keep(template)
        return template
    }

    override suspend fun delete(id: String) = lock.withLock {
        withContext(Dispatchers.IO) { fileOf(id).delete() }
        state.value = state.value.filterNot { it.id == id }
    }

    override fun fileText(id: String): String? = byId(id)?.let(UserTemplates::encode)

    private suspend fun keep(template: MontageTemplate) = lock.withLock {
        withContext(Dispatchers.IO) {
            folder.mkdirs()
            val target = fileOf(template.id)
            val temp = File(folder, "${template.id}.tmp")
            temp.writeText(UserTemplates.encode(template))
            if (!temp.renameTo(target)) {
                target.writeText(temp.readText())
                temp.delete()
            }
        }
        state.value = listOf(template) + state.value.filterNot { it.id == template.id }
    }

    private fun readAll(): List<MontageTemplate> =
        folder.listFiles { f -> f.name.endsWith(SUFFIX) }.orEmpty()
            .sortedByDescending { it.lastModified() }
            .mapNotNull { file ->
                runCatching { UserTemplates.decode(file.readText(), file.name.removeSuffix(SUFFIX)) }.getOrNull()
            }

    private fun fileOf(id: String) = File(folder, "$id$SUFFIX")

    private fun newId() = UserTemplates.ID_PREFIX + UUID.randomUUID().toString().take(12)

    private companion object {
        const val SUFFIX = ".json"
        const val MOST_FILE_CHARS = 2_000_000
    }
}
