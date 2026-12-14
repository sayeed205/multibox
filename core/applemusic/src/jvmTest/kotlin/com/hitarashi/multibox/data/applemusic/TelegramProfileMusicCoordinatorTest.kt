package com.hitarashi.multibox.data.applemusic

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.telegram.TelegramAuthState
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamGateway
import com.hitarashi.multibox.core.model.telegram.TelegramProfileAudioGateway
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TelegramProfileMusicCoordinatorTest {

    private val readyAuth = TelegramAuthState.Ready

    @Test
    fun `parseTelegramAudioUri extracts chat message and fileId`() {
        val parsed = TelegramProfileMusicCoordinator.parseTelegramAudioUri("tg://chat/-100123456/msg/789?file=42")
        assertThat(parsed).isEqualTo(TelegramAudioTrackRef(chatId = -100123456L, messageId = 789L, fileId = 42))
        assertThat(TelegramProfileMusicCoordinator.parseTelegramAudioUri("content://media/external/audio/media/1")).isNull()
        assertThat(TelegramProfileMusicCoordinator.parseTelegramAudioUri(null)).isNull()
    }

    @Test
    fun `pins track while playing, swaps on next track, and removes on stop or local track`() = runTest {
        val fileStreamGateway = mockk<TelegramFileStreamGateway>(relaxed = true)
        val profileAudioGateway = mockk<TelegramProfileAudioGateway>(relaxed = true)
        coEvery { fileStreamGateway.resolvePlayableFileId(10, -100L, 1L) } returns Result.success(101)
        coEvery { fileStreamGateway.resolvePlayableFileId(20, -100L, 2L) } returns Result.success(202)
        coEvery { profileAudioGateway.addProfileAudio(any()) } returns Result.success(Unit)
        coEvery { profileAudioGateway.removeProfileAudio(any()) } returns Result.success(Unit)

        val authFlow = MutableStateFlow<TelegramAuthState>(readyAuth)
        val enabledFlow = MutableStateFlow(true)
        val coordinator = TelegramProfileMusicCoordinator(
            fileStreamGateway = fileStreamGateway,
            profileAudioGateway = profileAudioGateway,
            authStateFlow = authFlow,
            liveSyncEnabledFlow = enabledFlow,
            ioDispatcher = UnconfinedTestDispatcher(testScheduler),
            debounceMs = 0L
        )
        coordinator.attach()

        coordinator.onPlaybackChanged(TelegramAudioTrackRef(-100L, 1L, 10), isPlaying = true)
        coordinator.reconcileNow()

        coordinator.onPlaybackChanged(TelegramAudioTrackRef(-100L, 2L, 20), isPlaying = true)
        coordinator.reconcileNow()

        coordinator.onPlaybackChanged(null, isPlaying = true)
        coordinator.reconcileNow()

        coVerifyOrder {
            profileAudioGateway.addProfileAudio(101)
            profileAudioGateway.removeProfileAudio(101)
            profileAudioGateway.addProfileAudio(202)
            profileAudioGateway.removeProfileAudio(202)
        }
    }

    @Test
    fun `does not pin when disabled and unpins when turned off`() = runTest {
        val fileStreamGateway = mockk<TelegramFileStreamGateway>(relaxed = true)
        val profileAudioGateway = mockk<TelegramProfileAudioGateway>(relaxed = true)
        coEvery { fileStreamGateway.resolvePlayableFileId(10, -100L, 1L) } returns Result.success(101)
        coEvery { profileAudioGateway.addProfileAudio(101) } returns Result.success(Unit)
        coEvery { profileAudioGateway.removeProfileAudio(101) } returns Result.success(Unit)

        val authFlow = MutableStateFlow<TelegramAuthState>(readyAuth)
        val enabledFlow = MutableStateFlow(false)
        val coordinator = TelegramProfileMusicCoordinator(
            fileStreamGateway = fileStreamGateway,
            profileAudioGateway = profileAudioGateway,
            authStateFlow = authFlow,
            liveSyncEnabledFlow = enabledFlow,
            ioDispatcher = UnconfinedTestDispatcher(testScheduler),
            debounceMs = 0L
        )
        coordinator.attach()

        coordinator.onPlaybackChanged(TelegramAudioTrackRef(-100L, 1L, 10), isPlaying = true)
        coordinator.reconcileNow()
        coVerify(exactly = 0) { profileAudioGateway.addProfileAudio(any()) }

        enabledFlow.value = true
        coordinator.reconcileNow()
        coVerify(exactly = 1) { profileAudioGateway.addProfileAudio(101) }

        enabledFlow.value = false
        coordinator.reconcileNow()
        coVerify(exactly = 1) { profileAudioGateway.removeProfileAudio(101) }
    }
}
