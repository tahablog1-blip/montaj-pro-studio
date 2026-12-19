package com.montajpro.core

import com.montajpro.core.domain.AppSettings
import com.montajpro.core.domain.ProjectFilter
import com.montajpro.core.domain.ProjectShelf
import com.montajpro.core.domain.ProjectSummary
import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectFilterTest {
    private fun project(id: String, name: String) = ProjectSummary(id, name, 0L, 0L, null, false)

    private val list = listOf(project("a", "Match Day Ahly"), project("b", "Quran Yasin"), project("c", "Ahly goals"))

    @Test
    fun searchMatchesEveryWord() {
        val found = ProjectFilter.apply(list, AppSettings(), ProjectShelf.All, "  ahly  GOALS ")
        assertEquals(listOf("c"), found.map { it.id })
    }

    @Test
    fun starredComeFirstAndHaveTheirShelf() {
        val settings = AppSettings().toggleStar("c")
        assertEquals(listOf("c", "a", "b"), ProjectFilter.apply(list, settings, ProjectShelf.All, "").map { it.id })
        assertEquals(listOf("c"), ProjectFilter.apply(list, settings, ProjectShelf.Starred, "").map { it.id })
        assertEquals(emptySet<String>(), settings.toggleStar("c").starredProjects)
    }

    @Test
    fun foldersHoldTheirProjects() {
        val settings = AppSettings().moveToFolder("a", " Football ").moveToFolder("c", "Football").moveToFolder("b", "Quran")
        assertEquals(listOf("Football", "Quran"), settings.folders)
        assertEquals(listOf("a", "c"), ProjectFilter.apply(list, settings, ProjectShelf.Folder("Football"), "").map { it.id })
        val out = settings.moveToFolder("b", "  ")
        assertEquals(listOf("Football"), out.folders)
    }

    @Test
    fun favoritesToggle() {
        val settings = AppSettings().toggleFavorite("effect:GLITCH")
        assertEquals(true, settings.isFavorite("effect:GLITCH"))
        assertEquals(false, settings.toggleFavorite("effect:GLITCH").isFavorite("effect:GLITCH"))
    }
}
