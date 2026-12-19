package com.montajpro.feature.tactics

import android.util.Log
import com.montajpro.core.tactics.SavedTactic
import com.montajpro.core.tactics.TacticLibrary
import java.io.File

/** The user's own tactics, one file each, kept on the phone with the app's files. */
internal class TacticLibraryStore(filesDir: File) {
    private val folder = File(filesDir, "tactic-library")

    /** Newest first. A file that cannot be read is skipped. */
    fun list(): List<SavedTactic> =
        folder.listFiles { file -> file.extension == "json" }.orEmpty()
            .mapNotNull { file -> runCatching { TacticLibrary.read(file.readText()) }.getOrNull() }
            .sortedByDescending { it.savedAtMs }

    fun save(tactic: SavedTactic): Boolean = runCatching {
        folder.mkdirs()
        val target = File(folder, "${tactic.id}.json")
        val temporary = File(folder, "${tactic.id}.json.part")
        temporary.writeText(TacticLibrary.write(tactic))
        check(temporary.renameTo(target) || (target.delete() && temporary.renameTo(target)))
    }.onFailure { Log.e("TacticLibrary", "Could not keep ${tactic.id}", it) }.isSuccess

    fun delete(id: String): Boolean = File(folder, "$id.json").delete()
}
