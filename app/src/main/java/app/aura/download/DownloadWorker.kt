package app.aura.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.aura.R
import app.aura.aura
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/** Drains the download queue. Android restarts it after the app is killed or the network returns. */
class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val core = applicationContext.aura
        core.downloads.requeueInterrupted()
        while (true) {
            val entry = core.downloads.takeNext() ?: return Result.success()
            // Android refuses a foreground start from the background; the work still runs without it.
            runCatching { setForeground(notification(entry)) }
            try {
                core.downloader.run(entry, lastAttempt = runAttemptCount >= MAX_ATTEMPTS)
            } catch (_: IOException) {
                return Result.retry()
            }
        }
    }

    private fun notification(entry: DownloadEntry): ForegroundInfo {
        if (Build.VERSION.SDK_INT >= 26) {
            applicationContext.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "下载", NotificationManager.IMPORTANCE_LOW),
            )
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle("正在下载 ${entry.comicTitle}")
            .setContentText(entry.chapterTitle)
            .setOngoing(true)
            .build()
        return if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val NAME = "downloads"
        private const val CHANNEL = "downloads"
        private const val NOTIFICATION_ID = 1
        private const val MAX_ATTEMPTS = 5

        suspend fun start(context: Context) {
            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()
            val manager = WorkManager.getInstance(context)
            val running = manager.getWorkInfosForUniqueWorkFlow(NAME).first().any { it.state == WorkInfo.State.RUNNING }
            // Appending covers a running worker that has already seen an empty queue; replacing skips a retry delay.
            manager.enqueueUniqueWork(
                NAME,
                if (running) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }
}

/** Sends reading progress that could not reach the server earlier. */
class HistorySyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        if (applicationContext.aura.flushHistory()) Result.success() else Result.retry()

    companion object {
        fun start(context: Context) {
            val request = OneTimeWorkRequestBuilder<HistorySyncWorker>()
                .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork("history-sync", ExistingWorkPolicy.KEEP, request)
        }
    }
}
