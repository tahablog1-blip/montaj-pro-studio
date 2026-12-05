package com.montajpro.feature.quran

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.montajpro.core.quran.RECITERS
import com.montajpro.core.quran.Reciter
import com.montajpro.core.quran.TOTAL_AYAT
import com.montajpro.media.quran.RecitationStore
import com.montajpro.media.stock.StockException
import com.montajpro.media.stock.StockFailure
import com.montajpro.ui.R
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Downloads a run of ayat of one reciter, up to the whole Quran, and carries on after the screen is
 * left. Files already there are passed over, so a download that was cut off resumes.
 */
@HiltWorker
class RecitationDownloadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val store: RecitationStore,
) : CoroutineWorker(context, parameters) {

    private val reporting = Mutex()
    private var shownPercent = -1
    private var shownAt = 0L

    override suspend fun doWork(): Result {
        val id = inputData.getString(DownloadKeys.RECITER)
        val reciter = RECITERS.firstOrNull { it.id == id } ?: return Result.failure()
        val from = inputData.getInt(DownloadKeys.FROM, 0)
        val to = inputData.getInt(DownloadKeys.TO, 0)
        if (from !in 1..to || to > TOTAL_AYAT) return Result.failure()
        // The basmala that opens a surah is the first ayah of the first surah.
        val basmala = if (inputData.getBoolean(DownloadKeys.BASMALA, false)) listOf(1) else emptyList()
        val wanted = basmala + (from..to)

        enterForeground(reciter)
        return try {
            store.fetchAll(reciter, wanted) { done, total -> report(reciter, done, total) }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: StockException) {
            Log.w(TAG, "Download of $id stopped", e)
            val passing = e.failure == StockFailure.OFFLINE || e.failure == StockFailure.RATE_LIMITED
            if (passing && runAttemptCount < MAX_RUNS) {
                Result.retry()
            } else {
                Result.failure(workDataOf(DownloadKeys.ERROR to e.failure.name))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Download of $id failed", e)
            Result.failure(workDataOf(DownloadKeys.ERROR to StockFailure.STORAGE.name))
        }
    }

    /** Tells the screen and the notification, but not for every one of thousands of files. */
    private suspend fun report(reciter: Reciter, done: Int, total: Int) = reporting.withLock {
        val percent = done * 100 / total
        val now = SystemClock.elapsedRealtime()
        if (done < total && percent == shownPercent && now - shownAt < REPORT_EVERY_MS) return@withLock
        shownPercent = percent
        shownAt = now
        setProgress(workDataOf(DownloadKeys.DONE to done, DownloadKeys.TOTAL to total))
        notifications().notify(notificationId(), notification(reciter, done, total))
    }

    private fun notificationId() = NOTIFICATION_BASE + (id.hashCode() and 0xFFFF)

    private suspend fun enterForeground(reciter: Reciter) {
        val notification = notification(reciter, 0, 0)
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notificationId(), notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId(), notification)
        }
        try {
            setForeground(info)
        } catch (e: IllegalStateException) {
            // Android refuses a foreground service to an app in the background; the work still runs,
            // in shorter turns, and picks up where it left off.
            Log.w(TAG, "Downloading without a foreground service", e)
        }
    }

    private fun notifications(): NotificationManager =
        applicationContext.getSystemService(NotificationManager::class.java)

    private fun notification(reciter: Reciter, done: Int, total: Int): Notification {
        val context = applicationContext
        notifications().createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.quran_channel), NotificationManager.IMPORTANCE_LOW),
        )
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
        val arabic = context.resources.configuration.locales[0].language == "ar"
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.quran_notification, reciter.name.of(arabic)))
            .setContentText(if (total > 0) context.getString(R.string.quran_progress, done, total) else null)
            .setProgress(total, done, total == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(
                0,
                context.getString(R.string.common_cancel),
                WorkManager.getInstance(context).createCancelPendingIntent(id),
            )
            .build()
    }

    private companion object {
        const val TAG = "Recitations"
        const val CHANNEL_ID = "recitations"
        const val NOTIFICATION_BASE = 1000
        const val REPORT_EVERY_MS = 1000L

        /** Waits between runs grow, so this many cover a long time without a connection. */
        const val MAX_RUNS = 8
    }
}
