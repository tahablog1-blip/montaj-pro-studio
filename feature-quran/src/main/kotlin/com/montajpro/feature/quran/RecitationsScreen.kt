package com.montajpro.feature.quran

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.montajpro.core.quran.RECITERS
import com.montajpro.core.quran.SURAHS
import com.montajpro.core.quran.TOTAL_AYAT
import com.montajpro.ui.MpActionButton
import com.montajpro.ui.MpActionStyle
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpConfirmDialog
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconAction
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.R
import com.montajpro.ui.formatBytes
import com.montajpro.ui.ltr

private const val ASK_ALL = -1
private const val ASK_DELETE_ALL = -2

/** Room left free beyond a whole recitation before it is started. */
private const val SPARE_BYTES = 300L * 1024 * 1024

/** Which recitations are on the device; fetching a surah or the whole Quran ahead of time. */
@Composable
fun RecitationsScreen(
    reciterId: String,
    onBack: () -> Unit,
    viewModel: RecitationsViewModel = hiltViewModel(),
) {
    val arabic = inArabic()
    LaunchedEffect(reciterId) { viewModel.start(reciterId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    // The question being asked: a surah to delete, or one of the whole-reciter questions.
    var asking by rememberSaveable { mutableStateOf<Int?>(null) }

    Surface(Modifier.fillMaxSize(), color = MpColors.Background) {
        Box(Modifier.systemBarsPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MpIconButton(MpIcons.Back, stringResource(R.string.common_back), onBack)
                    Text(stringResource(R.string.quran_recitations), style = MaterialTheme.typography.titleMedium)
                }
                val current = state
                if (current == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    return@Column
                }
                MpChoiceRow(
                    options = RECITERS,
                    selected = current.reciter,
                    label = { it.name.of(arabic) },
                    onSelect = viewModel::choose,
                    tag = { "recitations-reciter-${it.id}" },
                    modifier = Modifier.padding(horizontal = MpDimens.SpaceL),
                )
                LazyColumn(
                    modifier = Modifier.fillMaxSize().testTag("recitations-list"),
                    contentPadding = PaddingValues(MpDimens.SpaceL),
                    verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
                ) {
                    item(key = "all") { Whole(current, viewModel) { asking = it } }
                    items(SurahFiles.all, key = { it.surah }) { files ->
                        SurahRow(files, current, arabic, viewModel) { asking = files.surah }
                    }
                }
            }
        }
    }

    val current = state ?: return
    val question = asking ?: return
    val dismiss = { asking = null }
    when (question) {
        ASK_ALL -> MpConfirmDialog(
            title = stringResource(R.string.quran_whole_title),
            body = stringResource(R.string.quran_whole_body, ltr(formatBytes(current.reciter.approximateBytes))),
            confirmLabel = stringResource(R.string.quran_download),
            onConfirm = {
                viewModel.downloadAll()
                dismiss()
            },
            onDismiss = dismiss,
        )

        else -> MpConfirmDialog(
            title = stringResource(R.string.quran_delete_title),
            body = stringResource(R.string.quran_delete_body),
            confirmLabel = stringResource(R.string.tool_delete),
            onConfirm = {
                if (question == ASK_DELETE_ALL) viewModel.deleteAll() else viewModel.delete(SurahFiles.all[question - 1])
                dismiss()
            },
            onDismiss = dismiss,
        )
    }
}

@Composable
private fun Whole(state: RecitationsState, viewModel: RecitationsViewModel, ask: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs)) {
        Text(
            stringResource(R.string.quran_have, state.have.size, TOTAL_AYAT, ltr(formatBytes(state.bytes))),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("recitations-have"),
        )
        val job = state.job(1, TOTAL_AYAT)
        val needed = (state.reciter.approximateBytes - state.bytes).coerceAtLeast(0)
        when {
            job != null && !job.failed -> Running(job, "recitations-all") { viewModel.stop(1, TOTAL_AYAT) }

            state.have.size >= TOTAL_AYAT -> Text(
                stringResource(R.string.quran_surah_done),
                color = MpColors.Success,
                style = MaterialTheme.typography.bodyMedium,
            )

            else -> {
                val room = state.free >= needed + SPARE_BYTES
                MpActionButton(
                    MpIcons.Download,
                    stringResource(R.string.quran_whole),
                    { ask(ASK_ALL) },
                    Modifier.testTag("recitations-all"),
                    enabled = room,
                )
                Text(
                    if (room) {
                        stringResource(
                            R.string.quran_whole_size,
                            ltr(formatBytes(needed)),
                            ltr(formatBytes(state.free)),
                        )
                    } else {
                        stringResource(R.string.quran_no_space, ltr(formatBytes(needed)))
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (room) MpColors.Muted else MpColors.Warning,
                )
                if (job != null) Failed()
            }
        }
        if (state.have.isNotEmpty()) {
            MpIconAction(
                MpIcons.Trash,
                stringResource(R.string.quran_delete_all),
                { ask(ASK_DELETE_ALL) },
                Modifier.testTag("recitations-delete-all"),
                style = MpActionStyle.DANGER,
            )
        }
    }
}

@Composable
private fun SurahRow(
    files: SurahFiles,
    state: RecitationsState,
    arabic: Boolean,
    viewModel: RecitationsViewModel,
    delete: () -> Unit,
) {
    val surah = SURAHS[files.surah - 1]
    val count = files.onDevice(state.have)
    val complete = files.complete(state.have)
    val job = state.job(files.from, files.to)
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(ltr("${surah.number}"), color = MpColors.Muted, modifier = Modifier.width(44.dp))
            Column(Modifier.weight(1f)) {
                Text(if (arabic) surah.arabic else surah.english, style = MaterialTheme.typography.titleSmall)
                Text(
                    when {
                        complete -> stringResource(R.string.quran_surah_done)
                        count > 0 -> stringResource(R.string.quran_progress, count, surah.ayat)
                        else -> stringResource(R.string.quran_ayat_count, surah.ayat)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (complete) MpColors.Success else MpColors.Muted,
                    modifier = Modifier.testTag("recitations-state-${surah.number}"),
                )
            }
            if (count > 0) {
                MpIconButton(
                    MpIcons.Trash,
                    stringResource(R.string.tool_delete),
                    delete,
                    Modifier.testTag("recitations-delete-${surah.number}"),
                )
            }
            if (!complete && (job == null || job.failed)) {
                MpIconButton(
                    MpIcons.Import,
                    stringResource(R.string.quran_download),
                    { viewModel.download(files) },
                    Modifier.testTag("recitations-download-${surah.number}"),
                )
            }
        }
        if (job != null && !job.failed) Running(job, "recitations-${surah.number}") { viewModel.stop(files.from, files.to) }
        if (job != null && job.failed && !complete) Failed()
    }
}

@Composable
private fun Running(job: RecitationJob, tag: String, stop: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                when {
                    !job.running -> stringResource(R.string.quran_waiting)
                    job.total > 0 -> stringResource(R.string.quran_progress, job.done, job.total)
                    else -> stringResource(R.string.quran_waiting)
                },
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.testTag("$tag-progress"),
            )
            LinearProgressIndicator(
                progress = { if (job.total > 0) job.done.toFloat() / job.total else 0f },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        MpIconAction(MpIcons.Stop, stringResource(R.string.quran_stop), stop, Modifier.testTag("$tag-stop"))
    }
}

@Composable
private fun Failed() {
    Text(stringResource(R.string.quran_job_failed), style = MaterialTheme.typography.labelSmall, color = MpColors.Danger)
}
