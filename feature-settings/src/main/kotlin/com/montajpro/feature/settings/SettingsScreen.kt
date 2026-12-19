package com.montajpro.feature.settings

import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.montajpro.core.domain.AppSettings
import com.montajpro.core.domain.AppTheme
import com.montajpro.core.domain.PreviewQuality
import com.montajpro.core.export.FRAME_RATES
import com.montajpro.core.export.Quality
import com.montajpro.core.export.Resolution
import com.montajpro.core.export.VideoCodecChoice
import com.montajpro.ui.MpActionButton
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpSection
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.R
import com.montajpro.ui.formatBytes
import com.montajpro.ui.ltr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class Page { MAIN, PRIVACY, LICENSES }

private enum class Language(val tag: String) { SYSTEM(""), ARABIC("ar"), ENGLISH("en") }

/** Third-party components shipped in the app, with their licences. */
private val LIBRARIES = listOf(
    "AndroidX (Core, Activity, AppCompat, Lifecycle, Navigation)" to "Apache-2.0",
    "Jetpack Compose & Material 3" to "Apache-2.0",
    "AndroidX Media3 (ExoPlayer, Transformer, Effect)" to "Apache-2.0",
    "AndroidX Room, DataStore, WorkManager" to "Apache-2.0",
    "Dagger Hilt" to "Apache-2.0",
    "Kotlin & kotlinx.coroutines" to "Apache-2.0",
    "Cairo, Tajawal, Amiri, Reem Kufi, Lalezar and the other caption fonts" to "OFL-1.1",
    "Quran text: Tanzil Project, tanzil.net (Uthmani 1.1, unchanged)" to "CC-BY-3.0",
)

@Composable
fun SettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    var page by rememberSaveable { mutableStateOf(Page.MAIN) }
    val up: () -> Unit = { if (page == Page.MAIN) onBack() else page = Page.MAIN }
    BackHandler(enabled = page != Page.MAIN) { page = Page.MAIN }

    Surface(Modifier.fillMaxSize(), color = MpColors.Background) {
        Box(Modifier.systemBarsPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MpIconButton(MpIcons.Back, stringResource(R.string.common_back), up)
                    Text(
                        stringResource(
                            when (page) {
                                Page.MAIN -> R.string.settings_title
                                Page.PRIVACY -> R.string.settings_privacy
                                Page.LICENSES -> R.string.settings_licenses
                            },
                        ),
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(MpDimens.SpaceL),
                    verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceL),
                ) {
                    when (page) {
                        Page.MAIN -> MainPage(viewModel) { page = it }
                        Page.PRIVACY -> Text(
                            stringResource(R.string.privacy_policy_text),
                            style = MaterialTheme.typography.bodyMedium,
                        )

                        Page.LICENSES -> Licenses()
                    }
                }
            }
        }
    }
}

@Composable
private fun MainPage(viewModel: SettingsViewModel, open: (Page) -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val storage by viewModel.storage.collectAsStateWithLifecycle()
    val current = settings ?: return

    val context = LocalContext.current
    val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    MpSection(stringResource(R.string.settings_section_general), icon = MpIcons.Settings, tag = "settings-general") {
        val tag = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        val selected = Language.entries.firstOrNull { it.tag.isNotEmpty() && tag.startsWith(it.tag) } ?: Language.SYSTEM
        MpChoiceRow(
            options = Language.entries,
            selected = selected,
            label = {
                when (it) {
                    Language.SYSTEM -> stringResource(R.string.language_system)
                    Language.ARABIC -> "العربية"
                    Language.ENGLISH -> "English"
                }
            },
            onSelect = {
                AppCompatDelegate.setApplicationLocales(
                    if (it == Language.SYSTEM) {
                        LocaleListCompat.getEmptyLocaleList()
                    } else {
                        LocaleListCompat.forLanguageTags(it.tag)
                    },
                )
            },
            title = stringResource(R.string.settings_language),
            menu = true,
            tag = { "settings-language-${it.name.lowercase()}" },
        )
        MpChoiceRow(
            options = AppTheme.entries,
            selected = current.theme,
            label = {
                stringResource(
                    when (it) {
                        AppTheme.DARK -> R.string.theme_dark
                        AppTheme.LIGHT -> R.string.theme_light
                        AppTheme.SYSTEM -> R.string.theme_system
                    },
                )
            },
            onSelect = { value -> viewModel.update { it.copy(theme = value) } },
            tag = { "settings-theme-${it.name.lowercase()}" },
            title = stringResource(R.string.settings_theme),
            menu = false,
        )
        Note(stringResource(R.string.settings_theme_hint))
    }

    MpSection(stringResource(R.string.settings_section_editing), icon = MpIcons.Adjust, tag = "settings-editing") {
        MpChoiceRow(
            options = PreviewQuality.entries,
            selected = current.previewQuality,
            label = {
                stringResource(
                    when (it) {
                        PreviewQuality.LIGHT -> R.string.preview_light
                        PreviewQuality.PERFORMANCE -> R.string.preview_performance
                        PreviewQuality.BALANCED -> R.string.preview_balanced
                        PreviewQuality.HIGH -> R.string.preview_high
                    },
                )
            },
            onSelect = { value -> viewModel.update { it.copy(previewQuality = value) } },
            title = stringResource(R.string.settings_preview_quality),
            menu = true,
            tag = { "settings-preview-${it.name.lowercase()}" },
        )
        Note(stringResource(R.string.settings_preview_hint))
        Toggle(R.string.settings_ripple, current.rippleEdit) { value -> viewModel.update { it.copy(rippleEdit = value) } }
        Toggle(R.string.settings_snapping, current.snapping) { value -> viewModel.update { it.copy(snapping = value) } }
    }

    ExportDefaults(current, viewModel)

    MpSection(
        stringResource(R.string.settings_section_storage),
        icon = MpIcons.Folder,
        startOpen = false,
        summary = storage?.let { stringResource(R.string.settings_free_space, ltr(formatBytes(it.freeBytes))) },
        tag = "settings-storage",
    ) {
        val info = storage
        if (info != null) {
            Note(stringResource(R.string.settings_cache_size, ltr(formatBytes(info.cacheBytes))))
            Note(stringResource(R.string.settings_free_space, ltr(formatBytes(info.freeBytes))))
        }
        MpActionButton(MpIcons.Clean, stringResource(R.string.settings_clear_cache), viewModel::clearCache)
        Text(stringResource(R.string.settings_projects), style = MaterialTheme.typography.labelMedium, color = MpColors.Muted)
        Note(stringResource(R.string.settings_backup_note))
    }

    MpSection(
        stringResource(R.string.settings_section_about),
        icon = MpIcons.Info,
        startOpen = false,
        summary = stringResource(R.string.settings_version, ltr(version)),
        tag = "settings-about",
    ) {
        Link(R.string.settings_privacy) { open(Page.PRIVACY) }
        Link(R.string.settings_licenses) { open(Page.LICENSES) }
        Note(stringResource(R.string.settings_version, ltr(version)))
        Note(stringResource(R.string.export_free_note))
    }
}

@Composable
private fun ExportDefaults(current: AppSettings, viewModel: SettingsViewModel) {
    val export = current.export
    MpSection(
        stringResource(R.string.settings_default_export),
        icon = MpIcons.Export,
        startOpen = false,
        summary = ltr("${export.resolution.label} · ${export.frameRate} · ${export.codec.label}"),
        tag = "settings-export",
    ) {
        MpChoiceRow(
            options = Resolution.entries,
            selected = export.resolution,
            label = { ltr(it.label) },
            onSelect = { value -> viewModel.update { it.copy(export = it.export.copy(resolution = value)) } },
            title = stringResource(R.string.export_resolution),
            menu = true,
            tag = { "settings-resolution-${it.name.lowercase()}" },
        )
        MpChoiceRow(
            options = FRAME_RATES,
            selected = export.frameRate,
            label = { ltr("$it") },
            onSelect = { value -> viewModel.update { it.copy(export = it.export.copy(frameRate = value)) } },
            title = stringResource(R.string.export_frame_rate),
            menu = true,
            tag = { "settings-fps-$it" },
        )
        MpChoiceRow(
            options = VideoCodecChoice.entries,
            selected = export.codec,
            label = { ltr(it.label) },
            onSelect = { value -> viewModel.update { it.copy(export = it.export.copy(codec = value)) } },
            title = stringResource(R.string.export_codec),
            menu = false,
        )
        MpChoiceRow(
            options = Quality.entries,
            selected = export.quality,
            label = {
                stringResource(
                    when (it) {
                        Quality.LOW -> R.string.quality_low
                        Quality.MEDIUM -> R.string.quality_medium
                        Quality.HIGH -> R.string.quality_high
                    },
                )
            },
            onSelect = { value -> viewModel.update { it.copy(export = it.export.copy(quality = value)) } },
            title = stringResource(R.string.export_quality),
            menu = false,
        )
    }
}

@Composable
private fun Licenses() {
    val context = LocalContext.current
    val texts by produceState(initialValue = emptyList<Pair<String, String>>()) {
        value = withContext(Dispatchers.IO) {
            val assets = context.assets
            assets.list("licenses").orEmpty().sorted().map { name ->
                name.removeSuffix(".txt") to assets.open("licenses/$name").bufferedReader().use { it.readText() }
            }
        }
    }
    LIBRARIES.forEach { (name, license) ->
        Text(ltr("$name — $license"), style = MaterialTheme.typography.bodySmall)
    }
    texts.forEach { (name, text) ->
        Text(ltr(name), style = MaterialTheme.typography.titleSmall)
        // Licence texts are English and read left to right.
        Text(
            text,
            style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
            color = MpColors.Muted,
        )
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
}

@Composable
private fun Toggle(label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = MpDimens.Touch),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun Link(label: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = MpDimens.Touch),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), color = MpColors.VioletLight, style = MaterialTheme.typography.bodyMedium)
    }
}
