package com.hitarashi.multibox.data.applemusic

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.repository.MusicRepository
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Coordinates automatic offline downloads for Telegram songs when marked as Liked or when
 * auto-download preferences change, respecting the Wi-Fi-only guardrail by default.
 */
class TelegramAutoDownloadCoordinator(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val telegramDownloadManager: TelegramDownloadManager,
    private val musicRepository: MusicRepository,
    private val isUnmeteredNetwork: () -> Boolean,
    private val ioDispatcher: CoroutineDispatcher = platformIoDispatcher
) {
    private val log = Logger.withTag("TelegramAutoDownload")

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
            log.d { "Skipping auto-download of Liked Telegram track: waiting for unmetered Wi-Fi" }
            return false
        }
        return true
    }
}
