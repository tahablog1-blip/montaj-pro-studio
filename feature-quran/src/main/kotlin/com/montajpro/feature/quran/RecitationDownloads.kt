package com.montajpro.feature.quran

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.montajpro.core.quran.Reciter
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Keys of the data passed to and from [RecitationDownloadWorker]. */
internal object DownloadKeys {
    const val RECITER = "reciter"
    const val FROM = "from"
    const val TO = "to"
    const val BASMALA = "basmala"
    const val DONE = "done"
    const val TOTAL = "total"
    const val ERROR = "error"
}

/** One download that is running, waiting or has stopped short. */
data class RecitationJob(
    val reciterId: String,
    val from: Int,
    val to: Int,
    /** False while it waits for its turn or for a connection. */
    val running: Boolean,
    val failed: Boolean,
    val done: Int,
    val total: Int,
)

@Singleton
class RecitationDownloads @Inject constructor(@ApplicationContext private val context: Context) {

    private val manager get() = WorkManager.getInstance(context)

    val jobs: Flow<List<RecitationJob>>
        get() = manager.getWorkInfosByTagFlow(TAG).map { all -> all.mapNotNull(::job) }

    /** Downloads the ayat [from]..[to], counted among all 6236; asking again while it runs does nothing. */
    fun start(reciter: Reciter, from: Int, to: Int, basmala: Boolean) {
        val work = OneTimeWorkRequestBuilder<RecitationDownloadWorker>()
            .setInputData(
                workDataOf(
                    DownloadKeys.RECITER to reciter.id,
                    DownloadKeys.FROM to from,
                    DownloadKeys.TO to to,
                    DownloadKeys.BASMALA to basmala,
                ),
            )
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .addTag(TAG)
            .addTag(reciterTag(reciter.id))
            // A work does not tell its input back, so what it is after is kept in a tag too.
            .addTag("$RANGE${reciter.id}:$from:$to")
            .build()
        manager.enqueueUniqueWork(name(reciter.id, from, to), ExistingWorkPolicy.KEEP, work)
    }

    fun cancel(reciterId: String, from: Int, to: Int) {
        manager.cancelUniqueWork(name(reciterId, from, to))
    }

    /** Stops everything of one reciter, before the files are deleted. */
    fun cancelAll(reciterId: String) {
        manager.cancelAllWorkByTag(reciterTag(reciterId))
    }

    private fun job(info: WorkInfo): RecitationJob? {
        val failed = info.state == WorkInfo.State.FAILED
        val running = info.state == WorkInfo.State.RUNNING
        val waiting = info.state == WorkInfo.State.ENQUEUED || info.state == WorkInfo.State.BLOCKED
        if (!failed && !running && !waiting) return null
        val range = info.tags.firstOrNull { it.startsWith(RANGE) }?.removePrefix(RANGE)?.split(':') ?: return null
        return RecitationJob(
            reciterId = range[0],
            from = range[1].toInt(),
            to = range[2].toInt(),
            running = running,
            failed = failed,
            done = info.progress.getInt(DownloadKeys.DONE, 0),
            total = info.progress.getInt(DownloadKeys.TOTAL, 0),
        )
    }

    private fun name(reciterId: String, from: Int, to: Int) = "$TAG:$reciterId:$from:$to"

    private fun reciterTag(reciterId: String) = "reciter:$reciterId"

    private companion object {
        const val TAG = "quran-download"
        const val RANGE = "range:"
    }
}
