package com.montajpro.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.montajpro.core.codec.GraphicCodec
import com.montajpro.core.domain.StudioRepository
import com.montajpro.core.graphics.StudioLibrary
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.studioStore: DataStore<Preferences> by preferencesDataStore(name = "football_studio")
private val LIBRARY = stringPreferencesKey("library")

class DataStoreStudioRepository(private val context: Context) : StudioRepository {

    override val library: Flow<StudioLibrary> = context.studioStore.data
        .catch { error ->
            if (error !is IOException) throw error
            Log.e("Studio", "Could not read the studio library", error)
            emit(emptyPreferences())
        }
        .map(::read)

    override suspend fun update(transform: (StudioLibrary) -> StudioLibrary) {
        context.studioStore.edit { it[LIBRARY] = GraphicCodec.encodeLibrary(transform(read(it))) }
    }

    private fun read(preferences: Preferences): StudioLibrary =
        preferences[LIBRARY]?.let(GraphicCodec::decodeLibrary) ?: StudioLibrary()
}
