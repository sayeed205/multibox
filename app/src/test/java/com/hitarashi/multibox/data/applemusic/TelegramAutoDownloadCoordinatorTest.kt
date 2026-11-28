package com.hitarashi.multibox.data.applemusic

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.repository.MusicRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class TelegramAutoDownloadCoordinatorTest {

    private val userPreferencesRepository: UserPreferencesRepository = mockk(relaxed = true)
    private val telegramDownloadManager: TelegramDownloadManager = mockk(relaxed = true)
    private val musicRepository: MusicRepository = mockk(relaxed = true)

    private fun buildCoordinator(
        autoLiked: Boolean = true,
        wifiOnly: Boolean = true,
        offlineMode: Boolean = false,
        unmeteredNetwork: Boolean = true,
        dispatcher: kotlinx.coroutines.CoroutineDispatcher
    ): TelegramAutoDownloadCoordinator {
        every { userPreferencesRepository.autoDownloadLikedEnabledFlow } returns flowOf(autoLiked)
        every { userPreferencesRepository.autoDownloadWifiOnlyFlow } returns flowOf(wifiOnly)
        every { userPreferencesRepository.offlineModeEnabledFlow } returns flowOf(offlineMode)
        return TelegramAutoDownloadCoordinator(
            userPreferencesRepository = userPreferencesRepository,
            telegramDownloadManager = telegramDownloadManager,
            musicRepository = musicRepository,
            isUnmeteredNetwork = { unmeteredNetwork },
            ioDispatcher = dispatcher
        )
    }

    @Test
    fun `onSongLiked queues negative Telegram song id when enabled and on Wi-Fi`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        coEvery { telegramDownloadManager.enqueueBatchDownloadBySongIds(listOf(-42L)) } returns 1
        val coordinator = buildCoordinator(dispatcher = dispatcher)

        val queued = coordinator.onSongLiked("-42")

        assertThat(queued).isEqualTo(1)
        coVerify(exactly = 1) { telegramDownloadManager.enqueueBatchDownloadBySongIds(listOf(-42L)) }
    }

    @Test
    fun `onSongLiked skips local positive song ids and skips on metered network when wifiOnly is true`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val meteredCoordinator = buildCoordinator(wifiOnly = true, unmeteredNetwork = false, dispatcher = dispatcher)

        assertThat(meteredCoordinator.onSongLiked("123")).isEqualTo(0)
        assertThat(meteredCoordinator.onSongLiked("-42")).isEqualTo(0)
        coVerify(exactly = 0) { telegramDownloadManager.enqueueBatchDownloadBySongIds(any()) }
    }

    @Test
    fun `onSongLiked allows cellular download when wifiOnly is disabled`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        coEvery { telegramDownloadManager.enqueueBatchDownloadBySongIds(listOf(-99L)) } returns 1
        val coordinator = buildCoordinator(wifiOnly = false, unmeteredNetwork = false, dispatcher = dispatcher)

        val queued = coordinator.onSongLiked("-99")

        assertThat(queued).isEqualTo(1)
        coVerify(exactly = 1) { telegramDownloadManager.enqueueBatchDownloadBySongIds(listOf(-99L)) }
    }

    @Test
    fun `syncAllLikedIfEnabled filters out positive ids and respects offline mode`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        coEvery { musicRepository.getFavoriteSongIdsOnce() } returns setOf("10", "-50", "-60", "abc")
        coEvery { telegramDownloadManager.enqueueBatchDownloadBySongIds(listOf(-50L, -60L)) } returns 2

        val offlineCoordinator = buildCoordinator(offlineMode = true, dispatcher = dispatcher)
        assertThat(offlineCoordinator.syncAllLikedIfEnabled()).isEqualTo(0)

        val onlineCoordinator = buildCoordinator(offlineMode = false, dispatcher = dispatcher)
        assertThat(onlineCoordinator.syncAllLikedIfEnabled()).isEqualTo(2)
        coVerify(exactly = 1) { telegramDownloadManager.enqueueBatchDownloadBySongIds(listOf(-50L, -60L)) }
    }
}
