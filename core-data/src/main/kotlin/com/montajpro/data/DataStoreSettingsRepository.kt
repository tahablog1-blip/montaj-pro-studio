package com.montajpro.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.montajpro.core.domain.AppSettings
import com.montajpro.core.domain.AppTheme
import com.montajpro.core.domain.PreviewQuality
import com.montajpro.core.domain.SettingsRepository
import com.montajpro.core.export.ExportSettings
import com.montajpro.core.export.Quality
import com.montajpro.core.export.Resolution
import com.montajpro.core.export.VideoCodecChoice
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class DataStoreSettingsRepository(private val context: Context) : SettingsRepository {

    override val settings: Flow<AppSettings> = context.settingsStore.data
        .catch { error ->
            if (error !is IOException) throw error
            Log.e("Settings", "Could not read settings, using defaults", error)
            emit(emptyPreferences())
        }
        .map(::read)

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.settingsStore.edit { preferences -> write(preferences, transform(read(preferences))) }
    }

    private fun read(preferences: Preferences): AppSettings {
        val defaults = AppSettings()
        val export = ExportSettings()
        return AppSettings(
            previewQuality = named(preferences[PREVIEW], defaults.previewQuality),
            export = ExportSettings(
                resolution = named(preferences[RESOLUTION], export.resolution),
                frameRate = preferences[FRAME_RATE] ?: export.frameRate,
                codec = named(preferences[CODEC], export.codec),
                quality = named(preferences[QUALITY], export.quality),
                audioBitrate = preferences[AUDIO_BITRATE] ?: export.audioBitrate,
                sampleRate = preferences[SAMPLE_RATE] ?: export.sampleRate,
                format = named(preferences[FORMAT], export.format),
            ),
            rippleEdit = preferences[RIPPLE] ?: defaults.rippleEdit,
            snapping = preferences[SNAPPING] ?: defaults.snapping,
            theme = named(preferences[THEME], defaults.theme),
        )
    }

    private fun write(preferences: MutablePreferences, settings: AppSettings) {
        preferences[PREVIEW] = settings.previewQuality.name
        preferences[RESOLUTION] = settings.export.resolution.name
        preferences[FRAME_RATE] = settings.export.frameRate
        preferences[CODEC] = settings.export.codec.name
        preferences[QUALITY] = settings.export.quality.name
        preferences[AUDIO_BITRATE] = settings.export.audioBitrate
        preferences[SAMPLE_RATE] = settings.export.sampleRate
        preferences[FORMAT] = settings.export.format.name
        preferences[RIPPLE] = settings.rippleEdit
        preferences[SNAPPING] = settings.snapping
        preferences[THEME] = settings.theme.name
    }

    private inline fun <reified T : Enum<T>> named(name: String?, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: fallback

    private companion object {
        val PREVIEW = stringPreferencesKey("preview_quality")
        val RESOLUTION = stringPreferencesKey("export_resolution")
        val FRAME_RATE = intPreferencesKey("export_frame_rate")
        val CODEC = stringPreferencesKey("export_codec")
        val QUALITY = stringPreferencesKey("export_quality")
        val AUDIO_BITRATE = intPreferencesKey("export_audio_bitrate")
        val SAMPLE_RATE = intPreferencesKey("export_sample_rate")
        val FORMAT = stringPreferencesKey("export_format")
        val RIPPLE = booleanPreferencesKey("ripple_edit")
        val SNAPPING = booleanPreferencesKey("snapping")
        val THEME = stringPreferencesKey("theme")
    }
}
