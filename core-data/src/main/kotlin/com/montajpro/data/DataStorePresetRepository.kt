package com.montajpro.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.domain.PresetRepository
import com.montajpro.core.model.EffectPreset
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.presetStore: DataStore<Preferences> by preferencesDataStore(name = "presets")
private val DOCUMENT = stringPreferencesKey("effect_presets")

class DataStorePresetRepository(private val context: Context) : PresetRepository {

    override val presets: Flow<List<EffectPreset>> = context.presetStore.data
        .catch { error ->
            if (error !is IOException) throw error
            Log.e("Presets", "Could not read presets", error)
            emit(emptyPreferences())
        }
        .map(::read)

    override suspend fun update(transform: (List<EffectPreset>) -> List<EffectPreset>) {
        context.presetStore.edit { it[DOCUMENT] = ProjectCodec.encodePresets(transform(read(it))) }
    }

    private fun read(preferences: Preferences): List<EffectPreset> =
        preferences[DOCUMENT]?.let(ProjectCodec::decodePresets).orEmpty()
}
