package com.montajpro.core.domain

/** Which projects the home screen shows: all of them, the starred ones, or one folder's. */
sealed interface ProjectShelf {
    data object All : ProjectShelf
    data object Starred : ProjectShelf
    data class Folder(val name: String) : ProjectShelf
}

object ProjectFilter {
    /**
     * The projects on [shelf] whose name holds every word of [query], starred ones first,
     * the rest in the order given (newest first).
     */
    fun apply(
        projects: List<ProjectSummary>,
        settings: AppSettings,
        shelf: ProjectShelf,
        query: String,
    ): List<ProjectSummary> {
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return projects
            .filter { project ->
                when (shelf) {
                    ProjectShelf.All -> true
                    ProjectShelf.Starred -> project.id in settings.starredProjects
                    is ProjectShelf.Folder -> settings.projectFolders[project.id] == shelf.name
                }
            }
            .filter { project ->
                val name = project.name.lowercase()
                words.all { it in name }
            }
            .sortedByDescending { it.id in settings.starredProjects }
    }
}
