package com.hitarashi.multibox.data.applemusic

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.repository.MusicRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates automatic offline downloads for Telegram songs when marked as Liked or when
 * auto-download preferences change, respecting the Wi-Fi-only guardrail by default.
 */
@Singleton
class TelegramAutoDownloadCoordinator internal constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val telegramDownloadManager: TelegramDownloadManager,
    private val musicRepository: MusicRepository,
    private val isUnmeteredNetwork: () -> Boolean,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        userPreferencesRepository: UserPreferencesRepository,
        telegramDownloadManager: TelegramDownloadManager,
        musicRepository: MusicRepository
    ) : this(
        userPreferencesRepository = userPreferencesRepository,
        telegramDownloadManager = telegramDownloadManager,
        musicRepository = musicRepository,
        isUnmeteredNetwork = { hasUnmeteredInternet(context) },
        ioDispatcher = Dispatchers.IO
    )

    suspend fun onSongLiked(songId: String): Int = withContext(ioDispatcher) {
        val numericId = songId.toLongOrNull()?.takeIf { it < 0L } ?: return@withContext 0
        if (!canAutoDownloadNow()) return@withContext 0
        telegramDownloadManager.enqueueBatchDownloadBySongIds(listOf(numericId))
    }

    suspend fun syncAllLikedIfEnabled(): Int = withContext(ioDispatcher) {
        if (!canAutoDownloadNow()) return@withContext 0
        val likedTelegramIds = musicRepository.getFavoriteSongIdsOnce()
            .asSequence()
            .mapNotNull { it.toLongOrNull() }
            .filter { it < 0L }
            .distinct()
            .toList()
        if (likedTelegramIds.isEmpty()) return@withContext 0
        telegramDownloadManager.enqueueBatchDownloadBySongIds(likedTelegramIds)
    }

    private suspend fun canAutoDownloadNow(): Boolean {
        if (!userPreferencesRepository.autoDownloadLikedEnabledFlow.first()) return false
        if (userPreferencesRepository.offlineModeEnabledFlow.first()) return false
        val wifiOnly = userPreferencesRepository.autoDownloadWifiOnlyFlow.first()
        if (wifiOnly && !isUnmeteredNetwork()) {
            Timber.d("Skipping auto-download of Liked Telegram track: waiting for unmetered Wi-Fi")
            return false
        }
        return true
    }

    private companion object {
        fun hasUnmeteredInternet(context: Context): Boolean {
            val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE)
                as? ConnectivityManager ?: return false
            val network = connectivityManager.activeNetwork ?: return false
            val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
            return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        }
    }
}
