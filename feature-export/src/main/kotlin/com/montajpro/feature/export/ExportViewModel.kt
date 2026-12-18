package com.montajpro.feature.export

import android.content.Context
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import com.montajpro.core.codec.ProjectFormatException
import com.montajpro.core.domain.ProjectRepository
import com.montajpro.core.domain.SettingsRepository
import com.montajpro.core.export.ExportMath
import com.montajpro.core.export.ExportSettings
import com.montajpro.core.export.FRAME_RATES
import com.montajpro.core.export.FrameSize
import com.montajpro.core.export.PlatformPreset
import com.montajpro.core.export.Resolution
import com.montajpro.core.export.VideoCodecChoice
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.library.StockCredits
import com.montajpro.core.model.Project
import com.montajpro.media.stock.CreditStore
import com.montajpro.rendering.EncoderSupport
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ExportJob {
    data object Idle : ExportJob

    data class Running(val percent: Int, val queued: Boolean) : ExportJob

    data class Done(
        val uri: String,
        val width: Int,
        val height: Int,
        val durationMs: Long,
        val sizeBytes: Long,
        val mime: String = "video/mp4",
        /** How many parts were saved beside the whole video; 1 when it was not split. */
        val parts: Int = 1,
    ) : ExportJob

    data class Failed(val reason: String) : ExportJob

    data object Cancelled : ExportJob
}

data class ExportUiState(
    val loading: Boolean = true,
    val missing: Boolean = false,
    val projectName: String = "",
    val durationUs: Long = 0,
    val settings: ExportSettings = ExportSettings(),
    val aspect: AspectRatio? = null,
    val size: FrameSize = FrameSize(0, 0),
    val estimateBytes: Long = 0,
    val freeBytes: Long = Long.MAX_VALUE,
    val supported: Boolean = false,
    val h265Supported: Boolean = false,
    val unsupportedResolutions: Set<Resolution> = emptySet(),
    val unsupportedFrameRates: Set<Int> = emptySet(),
    val job: ExportJob = ExportJob.Idle,
    val busyElsewhere: Boolean = false,
    /** The credits owed for downloaded files used in this project; empty when there are none. */
    val credits: String = "",
)

private data class Choices(val aspect: String, val startedId: String)

@HiltViewModel
class ExportViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val projects: ProjectRepository,
    private val settingsRepository: SettingsRepository,
    private val scheduler: ExportScheduler,
    private val creditStore: CreditStore,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val projectId: String = checkNotNull(savedState[PROJECT_ARG])

    private class Loaded(val project: Project?, val credits: String = "")

    private val loaded = MutableStateFlow<Loaded?>(null)

    val state: StateFlow<ExportUiState> = combine(
        loaded,
        settingsRepository.settings.map { it.export }.distinctUntilChanged(),
        combine(
            savedState.getStateFlow(KEY_ASPECT, ""),
            savedState.getStateFlow(KEY_STARTED, ""),
        ) { aspect, startedId -> Choices(aspect, startedId) },
        scheduler.jobs,
    ) { loaded, settings, choices, jobs -> describe(loaded, settings, choices, jobs) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExportUiState())

    init {
        viewModelScope.launch {
            val project = try {
                projects.load(projectId)
            } catch (e: ProjectFormatException) {
                Log.e("MontajExport", "Project $projectId is damaged", e)
                null
            }
            val used = project?.tracks.orEmpty().flatMap { it.clips }.mapNotNull { it.media?.uri }
            loaded.value = Loaded(project, StockCredits.textFor(used, creditStore.all()))
        }
        // Adopt an export already running for this project so its result is shown here.
        viewModelScope.launch {
            scheduler.jobs.collect { jobs ->
                jobs.firstOrNull { isMine(it) && !it.state.isFinished }?.let {
                    savedState[KEY_STARTED] = it.id.toString()
                }
            }
        }
    }

    fun setSettings(change: (ExportSettings) -> ExportSettings) {
        viewModelScope.launch { settingsRepository.update { it.copy(export = change(it.export)) } }
    }

    fun setAspect(aspect: AspectRatio?) {
        savedState[KEY_ASPECT] = aspect?.name.orEmpty()
    }

    fun applyPreset(preset: PlatformPreset) {
        setAspect(preset.aspect)
        setSettings { it.copy(resolution = preset.resolution, frameRate = preset.frameRate) }
    }

    fun start() {
        val current = state.value
        if (current.loading || current.missing || !current.supported || current.busyElsewhere) return
        val id = scheduler.start(ExportRequest(projectId, current.settings, current.aspect))
        savedState[KEY_STARTED] = id.toString()
    }

    fun cancel() = scheduler.cancel()

    /** Returns from a finished export to the settings. */
    fun dismissResult() {
        savedState[KEY_STARTED] = ""
    }

    private fun isMine(info: WorkInfo) = ExportScheduler.tag(projectId) in info.tags

    private fun describe(
        loaded: Loaded?,
        settings: ExportSettings,
        choices: Choices,
        jobs: List<WorkInfo>,
    ): ExportUiState {
        if (loaded == null) return ExportUiState()
        val stored = loaded.project ?: return ExportUiState(loading = false, missing = true)
        val aspect = AspectRatio.entries.firstOrNull { it.name == choices.aspect }
        val project = aspect?.let { stored.copy(aspect = it) } ?: stored

        fun supports(resolution: Resolution, frameRate: Int, codec: VideoCodecChoice) =
            EncoderSupport.isSupported(codec, ExportMath.frameSize(project, resolution), frameRate)

        val size = ExportMath.frameSize(project, settings.resolution)
        val videoBitrate = ExportMath.chosenBitrate(size, settings, project.durationUs)
        return ExportUiState(
            loading = false,
            projectName = stored.name,
            durationUs = project.durationUs,
            settings = settings,
            aspect = aspect,
            size = size,
            estimateBytes = ExportMath.estimateBytes(project.durationUs, videoBitrate, settings.audioBitrate),
            freeBytes = context.cacheDir.usableSpace,
            supported = supports(settings.resolution, settings.frameRate, settings.codec),
            h265Supported = supports(settings.resolution, settings.frameRate, VideoCodecChoice.H265),
            unsupportedResolutions = Resolution.entries
                .filterNot { supports(it, settings.frameRate, settings.codec) }
                .toSet(),
            unsupportedFrameRates = FRAME_RATES
                .filterNot { supports(settings.resolution, it, settings.codec) }
                .toSet(),
            job = jobFor(jobs, choices.startedId),
            busyElsewhere = jobs.any { !it.state.isFinished && !isMine(it) },
            credits = loaded.credits,
        )
    }

    private fun jobFor(jobs: List<WorkInfo>, startedId: String): ExportJob {
        val info = jobs.firstOrNull(::isMine) ?: return ExportJob.Idle
        if (!info.state.isFinished) {
            return ExportJob.Running(
                percent = info.progress.getInt(ExportKeys.PERCENT, 0),
                queued = info.state != WorkInfo.State.RUNNING,
            )
        }
        if (info.id.toString() != startedId) return ExportJob.Idle
        val data = info.outputData
        return when (info.state) {
            WorkInfo.State.SUCCEEDED -> ExportJob.Done(
                uri = data.getString(ExportKeys.URI).orEmpty(),
                width = data.getInt(ExportKeys.WIDTH, 0),
                height = data.getInt(ExportKeys.HEIGHT, 0),
                durationMs = data.getLong(ExportKeys.DURATION_MS, 0),
                sizeBytes = data.getLong(ExportKeys.SIZE_BYTES, 0),
                mime = data.getString(ExportKeys.MIME) ?: "video/mp4",
                parts = data.getInt(ExportKeys.PARTS, 1),
            )

            WorkInfo.State.FAILED -> ExportJob.Failed(data.getString(ExportKeys.ERROR).orEmpty())
            else -> ExportJob.Cancelled
        }
    }

    companion object {
        /** Navigation argument holding the project id. */
        const val PROJECT_ARG = "projectId"
        private const val KEY_ASPECT = "exportAspect"
        private const val KEY_STARTED = "exportStarted"
    }
}
