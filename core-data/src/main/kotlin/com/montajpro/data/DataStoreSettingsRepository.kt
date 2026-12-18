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
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.montajpro.core.domain.AppSettings
import com.montajpro.core.domain.AppTheme
import com.montajpro.core.domain.PreviewQuality
import com.montajpro.core.domain.SettingsRepository
import com.montajpro.core.engine.BRAND_OPACITY_RANGE
import com.montajpro.core.engine.BRAND_SIZE_RANGE
import com.montajpro.core.engine.BrandKit
import com.montajpro.core.export.ExportSettings
import com.montajpro.core.export.Quality
import com.montajpro.core.export.Resolution
import com.montajpro.core.export.VideoCodecChoice
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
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
                targetMegabytes = preferences[TARGET_MB] ?: export.targetMegabytes,
                partSeconds = preferences[PART_SECONDS] ?: export.partSeconds,
            ),
            safeZones = preferences[SAFE_ZONES] ?: defaults.safeZones,
            rippleEdit = preferences[RIPPLE] ?: defaults.rippleEdit,
            snapping = preferences[SNAPPING] ?: defaults.snapping,
            theme = named(preferences[THEME], defaults.theme),
            favorites = preferences[FAVORITES] ?: emptySet(),
            starredProjects = preferences[STARRED] ?: emptySet(),
            projectFolders = (preferences[FOLDERS] ?: emptySet()).mapNotNull { entry ->
                val split = entry.indexOf(FOLDER_SEPARATOR)
                if (split <= 0) null else entry.substring(0, split) to entry.substring(split + 1)
            }.toMap(),
            seenTips = preferences[TIPS] ?: emptySet(),
            brand = readBrand(preferences),
        )
    }

    private fun readBrand(preferences: Preferences): BrandKit {
        val defaults = BrandKit()
        val logo = preferences[BRAND_LOGO]?.takeIf { it.isNotBlank() }?.let { uri ->
            MediaRef(
                uri = uri,
                name = "logo",
                kind = MediaKind.IMAGE,
                durationUs = 0,
                width = preferences[BRAND_LOGO_W] ?: 0,
                height = preferences[BRAND_LOGO_H] ?: 0,
            )
        }
        return BrandKit(
            logo = logo,
            corner = named(preferences[BRAND_CORNER], defaults.corner),
            sizePercent = (preferences[BRAND_SIZE] ?: defaults.sizePercent).coerceIn(BRAND_SIZE_RANGE),
            opacityPercent = (preferences[BRAND_OPACITY] ?: defaults.opacityPercent).coerceIn(BRAND_OPACITY_RANGE),
            font = preferences[BRAND_FONT] ?: defaults.font,
            textArgb = preferences[BRAND_TEXT]?.toLongOrNull() ?: defaults.textArgb,
            accentArgb = preferences[BRAND_ACCENT]?.toLongOrNull() ?: defaults.accentArgb,
            restyleCaptions = preferences[BRAND_RESTYLE] ?: defaults.restyleCaptions,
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
        preferences[TARGET_MB] = settings.export.targetMegabytes
        preferences[PART_SECONDS] = settings.export.partSeconds
        preferences[SAFE_ZONES] = settings.safeZones
        preferences[RIPPLE] = settings.rippleEdit
        preferences[SNAPPING] = settings.snapping
        preferences[THEME] = settings.theme.name
        preferences[FAVORITES] = settings.favorites
        preferences[STARRED] = settings.starredProjects
        preferences[FOLDERS] = settings.projectFolders.map { (id, folder) -> "$id$FOLDER_SEPARATOR$folder" }.toSet()
        preferences[TIPS] = settings.seenTips
        val brand = settings.brand
        preferences[BRAND_LOGO] = brand.logo?.uri.orEmpty()
        preferences[BRAND_LOGO_W] = brand.logo?.width ?: 0
        preferences[BRAND_LOGO_H] = brand.logo?.height ?: 0
        preferences[BRAND_CORNER] = brand.corner.name
        preferences[BRAND_SIZE] = brand.sizePercent
        preferences[BRAND_OPACITY] = brand.opacityPercent
        preferences[BRAND_FONT] = brand.font
        preferences[BRAND_TEXT] = brand.textArgb.toString()
        preferences[BRAND_ACCENT] = brand.accentArgb.toString()
        preferences[BRAND_RESTYLE] = brand.restyleCaptions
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
        val TARGET_MB = intPreferencesKey("export_target_mb")
        val PART_SECONDS = intPreferencesKey("export_part_seconds")
        val SAFE_ZONES = booleanPreferencesKey("safe_zones")
        val RIPPLE = booleanPreferencesKey("ripple_edit")
        val SNAPPING = booleanPreferencesKey("snapping")
        val THEME = stringPreferencesKey("theme")
        val FAVORITES = stringSetPreferencesKey("favorites")
        val STARRED = stringSetPreferencesKey("starred_projects")
        val FOLDERS = stringSetPreferencesKey("project_folders")
        val TIPS = stringSetPreferencesKey("seen_tips")
        val BRAND_LOGO = stringPreferencesKey("brand_logo")
        val BRAND_LOGO_W = intPreferencesKey("brand_logo_width")
        val BRAND_LOGO_H = intPreferencesKey("brand_logo_height")
        val BRAND_CORNER = stringPreferencesKey("brand_corner")
        val BRAND_SIZE = intPreferencesKey("brand_size")
        val BRAND_OPACITY = intPreferencesKey("brand_opacity")
        val BRAND_FONT = stringPreferencesKey("brand_font")
        val BRAND_TEXT = stringPreferencesKey("brand_text_color")
        val BRAND_ACCENT = stringPreferencesKey("brand_accent_color")
        val BRAND_RESTYLE = booleanPreferencesKey("brand_restyle_captions")
        const val FOLDER_SEPARATOR = '\u0001'
    }
}
