package com.montajpro.feature.export

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.montajpro.core.export.AUDIO_BITRATES
import com.montajpro.core.export.DirectShare
import com.montajpro.core.export.FRAME_RATES
import com.montajpro.core.export.FileFormat
import com.montajpro.core.export.GifLimits
import com.montajpro.core.export.PART_LENGTHS_S
import com.montajpro.core.export.PLATFORM_PRESETS
import com.montajpro.core.export.TARGET_SIZES_MB
import com.montajpro.core.export.Quality
import com.montajpro.core.export.Resolution
import com.montajpro.core.export.SAMPLE_RATES
import com.montajpro.core.export.ShareTarget
import com.montajpro.core.export.VideoCodecChoice
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.time.TimeFormat
import com.montajpro.ui.MpActionButton
import com.montajpro.ui.MpActionRow
import com.montajpro.ui.MpBanner
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpSection
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpEmptyState
import com.montajpro.ui.MpIconAction
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.R
import com.montajpro.ui.formatBytes
import com.montajpro.ui.ltr


@Composable
fun ExportScreen(onBack: () -> Unit, viewModel: ExportViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Surface(Modifier.fillMaxSize(), color = MpColors.Background) {
        Column(Modifier.systemBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MpIconButton(MpIcons.Back, stringResource(R.string.common_back), onBack)
                Text(stringResource(R.string.export_title), style = MaterialTheme.typography.titleLarge)
            }
            when {
                state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

                state.missing -> MpEmptyState(
                    icon = MpIcons.Warning,
                    title = stringResource(R.string.editor_missing_title),
                    body = stringResource(R.string.editor_missing_body),
                )

                else -> when (val job = state.job) {
                    is ExportJob.Running -> Progress(job, viewModel::cancel)
                    is ExportJob.Done -> Finished(job, state.credits, viewModel::dismissResult)
                    else -> Options(state, viewModel)
                }
            }
        }
    }
}

@Composable
private fun Options(state: ExportUiState, viewModel: ExportViewModel) {
    val context = LocalContext.current
    var permissionDenied by remember { mutableStateOf(false) }
    // Several presets share the same values, so remember which one was tapped.
    var presetId by rememberSaveable { mutableStateOf<String?>(null) }

    // Whether the next start saves the three shapes, kept across the permission prompts.
    var series by rememberSaveable { mutableStateOf(false) }
    // Other projects to export after this one, with the same settings.
    var queue by rememberSaveable { mutableStateOf(listOf<String>()) }
    val begin = {
        when {
            series -> viewModel.startSeries()
            queue.isNotEmpty() -> viewModel.startQueue(queue.filter { id -> state.others.any { it.first == id } })
            else -> viewModel.start()
        }
    }
    // Notifications only show progress, so refusing them does not block the export.
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        begin()
    }
    // Android 9 and older need this to write the video into the shared Movies folder.
    val storage = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionDenied = !granted
        if (granted) begin()
    }
    val go: (Boolean) -> Unit = { all ->
        series = all
        when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                !context.has(Manifest.permission.WRITE_EXTERNAL_STORAGE) ->
                storage.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)

            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !context.has(Manifest.permission.POST_NOTIFICATIONS) ->
                notifications.launch(Manifest.permission.POST_NOTIFICATIONS)

            else -> begin()
        }
    }
    val start: () -> Unit = { go(false) }

    val settings = state.settings
    val lowSpace = state.freeBytes < state.estimateBytes * 2

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = MpDimens.SpaceL),
            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceM),
        ) {
            val job = state.job
            if (state.credits.isNotEmpty()) Credits(state.credits)
            if (job is ExportJob.Failed) {
                MpBanner(
                    message = stringResource(ExportFailure.from(job.reason).message),
                    onDismiss = viewModel::dismissResult,
                    isError = true,
                    modifier = Modifier.testTag("export-error"),
                )
            }
            if (job == ExportJob.Cancelled) {
                MpBanner(stringResource(R.string.export_cancelled), viewModel::dismissResult)
            }
            if (permissionDenied) {
                MpBanner(
                    message = stringResource(R.string.export_permission_denied),
                    onDismiss = { permissionDenied = false },
                    isError = true,
                )
            }

            MpSection(stringResource(R.string.export_section_basic), icon = MpIcons.Export, tag = "export-section-file") {
                MpChoiceRow(
                    options = FileFormat.entries,
                    selected = settings.format,
                    label = {
                        when (it) {
                            FileFormat.M4A -> stringResource(R.string.export_format_m4a)
                            FileFormat.WAV -> stringResource(R.string.export_format_wav)
                            FileFormat.FRAMES -> stringResource(R.string.export_format_frames)
                            else -> ltr(it.name)
                        }
                    },
                    onSelect = { value -> viewModel.setSettings { it.copy(format = value) } },
                    tag = { "export-format-${it.name.lowercase()}" },
                    title = stringResource(R.string.export_format),
                )
                when (settings.format) {
                    FileFormat.GIF -> Hint(stringResource(R.string.export_gif_hint, GifLimits.MOST_SECONDS))
                    FileFormat.MOV -> Hint(stringResource(R.string.export_mov_hint))
                    FileFormat.MP4 -> Unit
                    FileFormat.M4A, FileFormat.WAV -> Hint(stringResource(R.string.export_sound_hint))
                    FileFormat.FRAMES -> {
                        Hint(stringResource(R.string.export_frames_hint, com.montajpro.ai.FrameSequenceMaker.MOST_FRAMES.toInt()))
                        MpChoiceRow(
                            options = com.montajpro.core.export.FRAME_SEQUENCE_RATES,
                            selected = settings.sequenceFps,
                            label = { stringResource(R.string.export_frames_rate, it) },
                            onSelect = { value -> viewModel.setSettings { it.copy(sequenceFps = value) } },
                            tag = { "export-frames-fps-$it" },
                            title = stringResource(R.string.export_frames_rate_title),
                        )
                    }
                }
                MpChoiceRow(
                    options = PLATFORM_PRESETS,
                    selected = PLATFORM_PRESETS.firstOrNull {
                        it.id == presetId && it.aspect == state.aspect &&
                            it.resolution == settings.resolution && it.frameRate == settings.frameRate
                    },
                    label = { ltr(it.label) },
                    onSelect = {
                        presetId = it.id
                        viewModel.applyPreset(it)
                    },
                    title = stringResource(R.string.export_presets),
                    menu = true,
                    tag = { "export-preset-${it.id}" },
                )
                MpChoiceRow<AspectRatio?>(
                    options = listOf<AspectRatio?>(null) + AspectRatio.entries.filter { it != AspectRatio.ORIGINAL },
                    selected = state.aspect,
                    label = { if (it == null) stringResource(R.string.export_aspect_project) else ltr("${it.w}:${it.h}") },
                    onSelect = viewModel::setAspect,
                    title = stringResource(R.string.editor_aspect),
                    menu = true,
                    tag = { "export-aspect-${it?.name ?: "project"}" },
                )
                if (state.aspect != null) Hint(stringResource(R.string.export_aspect_hint))
                // Three shapes in one go sits with the shape it replaces, not under the main button.
                if (settings.format.isVideo && settings.partSeconds == 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceM)) {
                        MpActionButton(
                            MpIcons.Aspect,
                            stringResource(R.string.export_series),
                            { go(true) },
                            Modifier.testTag("export-series"),
                            enabled = state.durationUs > 0 && state.supported && !state.busyElsewhere,
                        )
                        Hint(stringResource(R.string.export_series_hint), Modifier.weight(1f))
                    }
                }
            }
            MpSection(stringResource(R.string.export_section_picture), icon = MpIcons.Video, tag = "export-section-picture") {
                MpChoiceRow(
                    options = Resolution.entries,
                    selected = settings.resolution,
                    label = { ltr(it.label) },
                    onSelect = { value -> viewModel.setSettings { it.copy(resolution = value) } },
                    enabled = { it !in state.unsupportedResolutions },
                    modifier = Modifier.testTag("export-resolution"),
                    tag = { "export-resolution-${it.name}" },
                    title = stringResource(R.string.export_resolution),
                    menu = true,
                )
                MpChoiceRow(
                    options = FRAME_RATES,
                    selected = settings.frameRate,
                    label = { ltr("$it") },
                    onSelect = { value -> viewModel.setSettings { it.copy(frameRate = value) } },
                    enabled = { it !in state.unsupportedFrameRates },
                    tag = { "export-fps-$it" },
                    title = stringResource(R.string.export_frame_rate),
                    menu = true,
                )
                Hint(stringResource(R.string.export_frame_rate_hint))
                MpChoiceRow(
                    options = VideoCodecChoice.entries,
                    selected = settings.codec,
                    label = { ltr(it.label) },
                    onSelect = { value -> viewModel.setSettings { it.copy(codec = value) } },
                    enabled = { it == VideoCodecChoice.H264 || state.h265Supported },
                    title = stringResource(R.string.export_codec),
                    menu = false,
                )
                if (!state.h265Supported) Hint(stringResource(R.string.export_h265_unavailable))
                MpChoiceRow(
                    options = Quality.entries,
                    selected = settings.quality,
                    label = {
                        stringResource(
                            when (it) {
                                Quality.LOW -> R.string.quality_low
                                Quality.MEDIUM -> R.string.quality_medium
                                Quality.HIGH -> R.string.quality_high
                            },
                        )
                    },
                    onSelect = { value -> viewModel.setSettings { it.copy(quality = value) } },
                    title = stringResource(R.string.export_quality),
                    menu = false,
                )
            }
            val sizeSummary = buildList {
                add(if (settings.targetMegabytes == 0) stringResource(R.string.export_size_free) else ltr("${settings.targetMegabytes} MB"))
                if (settings.partSeconds > 0) add(stringResource(R.string.export_parts_seconds, settings.partSeconds))
            }.joinToString(" · ")
            MpSection(
                stringResource(R.string.export_section_size),
                icon = MpIcons.Split,
                startOpen = settings.targetMegabytes > 0 || settings.partSeconds > 0,
                summary = sizeSummary,
                tag = "export-section-size",
            ) {
                MpChoiceRow(
                    options = TARGET_SIZES_MB,
                    selected = settings.targetMegabytes,
                    label = { if (it == 0) stringResource(R.string.export_size_free) else ltr("$it MB") },
                    onSelect = { value -> viewModel.setSettings { it.copy(targetMegabytes = value) } },
                    modifier = Modifier.testTag("export-target-size"),
                    tag = { "export-target-size-$it" },
                    title = stringResource(R.string.export_target_size),
                    menu = true,
                )
                if (settings.targetMegabytes > 0) Hint(stringResource(R.string.export_target_size_hint))
                if (settings.format.isVideo) {
                    MpChoiceRow(
                        options = PART_LENGTHS_S,
                        selected = settings.partSeconds,
                        label = {
                            if (it == 0) stringResource(R.string.export_parts_none) else stringResource(R.string.export_parts_seconds, it)
                        },
                        onSelect = { value -> viewModel.setSettings { it.copy(partSeconds = value) } },
                        modifier = Modifier.testTag("export-parts"),
                        tag = { "export-parts-$it" },
                        title = stringResource(R.string.export_parts),
                        menu = true,
                    )
                    if (settings.partSeconds > 0) Hint(stringResource(R.string.export_parts_hint))
                }
            }
            MpSection(
                stringResource(R.string.export_section_sound),
                icon = MpIcons.Music,
                startOpen = false,
                summary = ltr("${settings.audioBitrate / 1000} kbps · ${if (settings.sampleRate == 44_100) "44.1" else "48"} kHz"),
                tag = "export-section-sound",
            ) {
                MpChoiceRow(
                    options = AUDIO_BITRATES,
                    selected = settings.audioBitrate,
                    label = { ltr("${it / 1000} kbps") },
                    onSelect = { value -> viewModel.setSettings { it.copy(audioBitrate = value) } },
                    title = stringResource(R.string.export_audio_bitrate),
                    menu = true,
                    tag = { "export-bitrate-$it" },
                )
                MpChoiceRow(
                    options = SAMPLE_RATES,
                    selected = settings.sampleRate,
                    label = { ltr(if (it == 44_100) "44.1 kHz" else "48 kHz") },
                    onSelect = { value -> viewModel.setSettings { it.copy(sampleRate = value) } },
                    title = stringResource(R.string.export_sample_rate),
                    menu = false,
                )
            }
            if (state.others.isNotEmpty()) {
                MpSection(
                    stringResource(R.string.export_queue_title),
                    icon = MpIcons.Projects,
                    startOpen = queue.isNotEmpty(),
                    summary = if (queue.isEmpty()) null else stringResource(R.string.export_queue_count, queue.size + 1),
                    tag = "export-section-queue",
                ) {
                    Hint(stringResource(R.string.export_queue_hint))
                    state.others.forEachIndexed { i, (id, name) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { queue = if (id in queue) queue - id else queue + id }.testTag("export-queue-$i"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.Checkbox(checked = id in queue, onCheckedChange = null)
                            Text(name, maxLines = 1, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            Spacer(Modifier.height(MpDimens.SpaceS))
        }

        Surface(color = MpColors.Surface) {
            Column(Modifier.fillMaxWidth().padding(MpDimens.SpaceL), verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                Text(
                    ltr(
                        "${settings.format.name} · ${state.size.width}×${state.size.height} · " +
                            "${TimeFormat.short(state.durationUs)} · ≈ ${formatBytes(state.estimateBytes)}",
                    ),
                    style = MaterialTheme.typography.titleSmall,
                )
                Hint(stringResource(R.string.export_free_note))
                val problem = when {
                    state.durationUs <= 0 -> R.string.export_empty
                    state.busyElsewhere -> R.string.export_busy
                    !state.supported -> R.string.export_unsupported
                    lowSpace -> R.string.export_low_space
                    else -> null
                }
                if (problem != null) {
                    Text(stringResource(problem), color = MpColors.Warning, style = MaterialTheme.typography.bodySmall)
                }
                MpPrimaryButton(
                    text = stringResource(R.string.export_start),
                    onClick = start,
                    icon = MpIcons.Export,
                    enabled = state.durationUs > 0 && state.supported && !state.busyElsewhere,
                    modifier = Modifier.fillMaxWidth().testTag("export-start"),
                )
            }
        }
    }
}

/** Licenses that require credit are only honoured if the person publishing knows the words. */
@Composable
private fun Credits(text: String) {
    val context = LocalContext.current
    var copied by remember(text) { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .background(MpColors.SurfaceHigh, MaterialTheme.shapes.medium)
            .padding(MpDimens.SpaceM)
            .testTag("export-credits"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
    ) {
        Text(stringResource(R.string.export_credits_title), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.export_credits_body), style = MaterialTheme.typography.bodySmall)
        // Credits are pasted as they are, so they are shown as they will read.
        Text(
            text,
            style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
            color = MpColors.Muted,
            textAlign = TextAlign.Left,
            modifier = Modifier.fillMaxWidth(),
        )
        MpIconAction(
            MpIcons.Copy,
            stringResource(if (copied) R.string.stock_credits_copied else R.string.stock_credits_copy),
            {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("credits", text))
                copied = true
            },
        )
    }
}

@Composable
private fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MpColors.Muted, modifier = modifier)
}

@Composable
private fun Progress(job: ExportJob.Running, onCancel: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(MpDimens.SpaceXl),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceL, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(if (job.queued) R.string.export_queued else R.string.export_running),
            style = MaterialTheme.typography.titleMedium,
        )
        if (job.steps > 1) Text(stringResource(R.string.export_series_step, job.step, job.steps))
        Text(ltr("${job.percent}%"), style = MaterialTheme.typography.displaySmall)
        LinearProgressIndicator(
            progress = { job.percent / 100f },
            modifier = Modifier.fillMaxWidth().testTag("export-progress"),
            color = MpColors.VioletLight,
        )
        Hint(stringResource(R.string.export_background_hint))
        MpActionButton(
            MpIcons.Close,
            stringResource(R.string.common_cancel),
            onCancel,
            Modifier.testTag("export-cancel"),
        )
    }
}

@Composable
private fun Finished(job: ExportJob.Done, credits: String, onAgain: () -> Unit) {
    val context = LocalContext.current
    var noApp by remember { mutableStateOf(false) }
    var missing by remember { mutableStateOf<ShareTarget?>(null) }
    val uri = Uri.parse(job.uri)
    val shareTitle = stringResource(R.string.export_share)
    val send = {
        Intent(Intent.ACTION_SEND)
            .setType(job.mime)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    // Opens the app's own posting screen with the video in it; the user posts it there.
    val sendTo = { target: ShareTarget ->
        val app = DirectShare.installed(target) { context.isInstalled(it) }
        if (app == null || !context.tryStart(send().setPackage(app))) {
            missing = target
            noApp = !context.tryStart(Intent.createChooser(send(), shareTitle))
        } else {
            missing = null
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(MpDimens.SpaceXl)
            .testTag("export-done"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceM),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.background(MpColors.SurfaceHigh, MaterialTheme.shapes.large).padding(MpDimens.SpaceL),
        ) {
            MpEmptyState(
                icon = MpIcons.Check,
                title = stringResource(R.string.export_done),
                body = stringResource(
                    R.string.export_saved_to,
                    ltr(
                        when {
                            job.mime == FileFormat.GIF.mimeType -> "Pictures/MontajPro"
                            job.mime.startsWith("audio/") -> "Music/MontajPro"
                            job.mime == FileFormat.FRAMES.mimeType -> "Download/MontajPro"
                            else -> "Movies/MontajPro"
                        },
                    ),
                ),
            )
        }
        Text(
            ltr(
                "${job.width}×${job.height} · ${TimeFormat.precise(job.durationMs * 1000)} · " +
                    formatBytes(job.sizeBytes),
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (job.parts > 1) Hint(stringResource(R.string.export_parts_saved, job.parts))
        if (job.projects > 1) Hint(stringResource(R.string.export_queue_saved, job.projects))
        if (job.series > 1 && job.projects <= 1) Hint(stringResource(R.string.export_series_saved, job.series))
        if (credits.isNotEmpty()) Credits(credits)
        if (noApp) {
            MpBanner(stringResource(R.string.export_no_player), { noApp = false }, isError = true)
        }
        missing?.let {
            MpBanner(
                stringResource(if (it == ShareTarget.TIKTOK) R.string.export_no_tiktok else R.string.export_no_youtube),
                { missing = null },
            )
        }
        MpPrimaryButton(
            text = stringResource(R.string.export_open),
            onClick = {
                val view = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, job.mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                noApp = !context.tryStart(view)
            },
            icon = MpIcons.Play,
            modifier = Modifier.fillMaxWidth(),
        )
        // TikTok and YouTube take videos, not GIFs or sounds, so those are only shared the ordinary way.
        val video = job.mime.startsWith("video/")
        if (video) {
            MpPrimaryButton(
                text = stringResource(R.string.export_share_tiktok),
                onClick = { sendTo(ShareTarget.TIKTOK) },
                icon = MpIcons.Share,
                modifier = Modifier.fillMaxWidth().testTag("export-share-tiktok"),
            )
        }
        MpActionRow(Modifier.fillMaxWidth()) {
            if (video) {
                MpActionButton(
                    MpIcons.YouTube,
                    stringResource(R.string.export_share_youtube),
                    { sendTo(ShareTarget.YOUTUBE) },
                    Modifier.testTag("export-share-youtube"),
                )
            }
            MpActionButton(
                MpIcons.Share,
                shareTitle,
                { noApp = !context.tryStart(Intent.createChooser(send(), shareTitle)) },
            )
            MpActionButton(MpIcons.Retry, stringResource(R.string.export_again), onAgain)
        }
    }
}

private fun Context.has(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

/** Needs the app's package listed under <queries> in the manifest on Android 11 and newer. */
private fun Context.isInstalled(app: String): Boolean = try {
    packageManager.getPackageInfo(app, 0)
    true
} catch (_: PackageManager.NameNotFoundException) {
    false
}

private fun Context.tryStart(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
}
