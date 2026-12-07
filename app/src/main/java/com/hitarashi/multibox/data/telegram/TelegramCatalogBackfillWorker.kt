package com.hitarashi.multibox.data.telegram

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.hitarashi.multibox.R
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import timber.log.Timber

@HiltWorker
class TelegramCatalogBackfillWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val backfillCoordinator: TelegramCatalogBackfillCoordinator
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        ensureNotificationChannel()
        val progress = backfillCoordinator.progress.value
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.monochrome_player)
            .setContentTitle(progress.statusHeadline)
            .setContentText(progress.statusSubtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    override suspend fun doWork(): Result {
        runCatching { setForeground(getForegroundInfo()) }
        return backfillCoordinator.runBackfillWork().fold(
            onSuccess = { completedOrPaused ->
                if (completedOrPaused || isStopped) {
                    Result.success()
                } else if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                    Result.retry()
                } else {
                    Result.success()
                }
            },
            onFailure = { err ->
                Timber.w(err, "Telegram catalog backfill worker attempt=%d failed", runAttemptCount)
                if (!isStopped && runAttemptCount < MAX_RETRY_ATTEMPTS) {
                    Result.retry()
                } else {
                    Result.success()
                }
            }
        )
    }

    private fun ensureNotificationChannel() {
        val manager = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Telegram Catalog Sync",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Background indexing and metadata enrichment for linked Telegram channels"
                setShowBadge(false)
            }
        )
    }

    companion object {
        const val WORK_NAME = "telegram_catalog_backfill"
        private const val CHANNEL_ID = "telegram_catalog_backfill"
        private const val NOTIFICATION_ID = 42081
        private const val MAX_RETRY_ATTEMPTS = 4
    }
}
