package com.hitarashi.multibox.di

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.hitarashi.multibox.data.playlist.M3uSyncWorker
import com.hitarashi.multibox.data.telegram.TelegramCatalogBackfillWorker
import com.hitarashi.multibox.data.update.UpdateCheckWorker
import com.hitarashi.multibox.data.worker.ScrobbleFlushWorker
import com.hitarashi.multibox.data.worker.SyncWorker
import org.koin.core.Koin

/**
 * WorkManager [WorkerFactory] backed by Koin instead of Hilt.
 */
class MultiboxKoinWorkerFactory(
    private val koin: Koin
) : WorkerFactory() {

    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters
    ): ListenableWorker? = when (workerClassName) {
        SyncWorker::class.java.name -> SyncWorker(
            appContext = appContext,
            workerParams = workerParameters,
            musicDao = koin.get(),
            appleCatalogDao = koin.get(),
            userPreferencesRepository = koin.get(),
            lyricsRepository = koin.get(),
            artistImageRepository = koin.get(),
            localLibraryChangeTracker = koin.get()
        )
        ScrobbleFlushWorker::class.java.name -> ScrobbleFlushWorker(
            appContext = appContext,
            workerParams = workerParameters,
            listenBrainzDao = koin.get(),
            repository = koin.get()
        )
        M3uSyncWorker::class.java.name -> M3uSyncWorker(
            appContext = appContext,
            workerParams = workerParameters,
            repository = koin.get()
        )
        UpdateCheckWorker::class.java.name -> UpdateCheckWorker(
            appContext = appContext,
            workerParams = workerParameters,
            updateManager = koin.get(),
            preferences = koin.get()
        )
        TelegramCatalogBackfillWorker::class.java.name -> TelegramCatalogBackfillWorker(
            appContext = appContext,
            workerParams = workerParameters,
            backfillCoordinator = koin.get()
        )
        else -> null
    }
}
